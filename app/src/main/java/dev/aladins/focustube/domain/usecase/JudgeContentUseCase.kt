package dev.aladins.focustube.domain.usecase

import dev.aladins.focustube.core.common.result.AppResult
import dev.aladins.focustube.domain.model.Candidate
import dev.aladins.focustube.domain.model.CaptionReading
import dev.aladins.focustube.domain.model.CaptionSource
import dev.aladins.focustube.domain.model.ContentLanguages
import dev.aladins.focustube.domain.model.ContentVerdict
import dev.aladins.focustube.domain.model.FeedbackSummary
import dev.aladins.focustube.domain.model.JudgeContext
import dev.aladins.focustube.domain.model.JudgeInput
import dev.aladins.focustube.domain.model.RankedPick
import dev.aladins.focustube.domain.model.Video
import dev.aladins.focustube.domain.repository.CaptionRepository
import dev.aladins.focustube.domain.repository.ContentScoreRepository
import javax.inject.Inject
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope

/**
 * The one judge path of v1.1 (ARCHITECTURE "Content judging"), shared by For you, Show more,
 * roadmaps and AI search:
 * 1. [read]: captions for the first few videos within the caption budget (saved ones are free);
 * 2. [judge]: saved verdicts for the same context are reused; the rest go to OpenAI in groups of
 *    [GROUP] in parallel, each from its captions, else its description and chapters;
 * 3. [merge]: judged videos that pass, best content score first (ties: title order), then the
 *    videos that couldn't be judged in title order, marked "Ranked by title". Videos under 40 are dropped.
 *
 * Nothing here fails a build: a failed group only leaves its videos unjudged.
 */
class JudgeContentUseCase @Inject constructor(
    private val captions: CaptionRepository,
    private val scores: ContentScoreRepository,
    private val trim: TrimCaptionsUseCase
) {
    /** Step 1: captions for [videos], downloading for the first [downloads] at most. */
    suspend fun read(
        videos: List<Video>,
        downloads: Int,
        onProgress: (done: Int, total: Int, paused: Boolean) -> Unit = { _, _, _ -> }
    ): CaptionReading = captions.read(videos, downloads, onProgress)

    /**
     * Step 2: verdicts for [candidates] against [context] (saved, or judged now). A video missing
     * from the result couldn't be judged. [onGroup] gets groups done and the number of groups sent.
     */
    suspend fun judge(
        personaId: Long,
        context: JudgeContext,
        feedback: FeedbackSummary,
        candidates: List<Candidate>,
        reading: CaptionReading,
        onGroup: (done: Int, total: Int) -> Unit = { _, _ -> }
    ): Map<String, ContentVerdict> {
        val unique = candidates.distinctBy { it.video.id }
        val saved = scores.saved(personaId, context, unique.map { it.video.id })
        val groups = unique.filterNot { it.video.id in saved }.map { input(it, reading) }.chunked(GROUP)
        var done = 0
        onGroup(0, groups.size)
        val judged =
            coroutineScope {
                groups.map { group ->
                    async {
                        val result = scores.judge(personaId, context, feedback, group)
                        synchronized(this@JudgeContentUseCase) { onGroup(++done, groups.size) }
                        (result as? AppResult.Success)?.value.orEmpty()
                    }
                }.awaitAll().flatten()
            }
        return saved + judged.associateBy { it.videoId }
    }

    /** What the judge reads for [candidate]: its captions when read, else its description and chapters. */
    fun input(candidate: Candidate, reading: CaptionReading): JudgeInput {
        val captions = reading.captions[candidate.video.id]
        return if (captions != null) {
            JudgeInput(candidate, captions.source, captions.text)
        } else {
            JudgeInput(candidate, CaptionSource.Description, trim.description(candidate.video.description))
        }
    }

    companion object {
        /** Videos per OpenAI call. */
        const val GROUP = 8

        private val detect = DetectLanguageUseCase()

        /**
         * Step 3: [ranked] (title order) after judging: those with a passing verdict by content score
         * (ties keep title order), with the verdict's reason and level and `contentChecked = true`;
         * then those with no verdict in title order with `contentChecked = false`. Videos judged
         * under 40 are left out. v1.1: each keeps its detected language tag ([DetectLanguageUseCase]
         * from [reading]'s captions, the audio language and the verdict), and with [languages] a
         * video in a language not chosen is left out.
         */
        fun merge(
            ranked: List<RankedPick>,
            verdicts: Map<String, ContentVerdict>,
            reading: CaptionReading? = null,
            languages: ContentLanguages? = null
        ): List<RankedPick> {
            val tagged = tag(ranked, verdicts, reading, languages)
            val (judged, unjudged) = tagged.withIndex().partition { it.value.candidate.video.id in verdicts }
            val kept =
                judged
                    .map { it to verdicts.getValue(it.value.candidate.video.id) }
                    .filter { (_, verdict) -> verdict.passes }
                    .sortedWith(byScore())
                    .map { (pick, verdict) -> pick.value.judgedBy(verdict) }
            return confirmedFirst(kept + unjudged.map { it.value.copy(contentChecked = false) }, languages)
        }

        /**
         * With a choice without English, videos confirmed in a chosen language (they carry a tag)
         * go before the ones with no language signal, each keeping its order; otherwise [picks]
         * as they are.
         */
        fun confirmedFirst(picks: List<RankedPick>, languages: ContentLanguages?): List<RankedPick> =
            if (languages == null || languages.hasEnglish) {
                picks
            } else {
                picks.partition { it.lang != null }.let { (confirmed, unknown) -> confirmed + unknown }
            }

        /**
         * The weak fits a thin For you Refresh is topped up with (ARCHITECTURE "Thin For you
         * Refresh"): videos judged under 40 only because they fit the goal less (never clickbait:
         * `delivers` under 40 never comes back), in a chosen language, highest score first (ties:
         * title order), with their verdicts' reasons.
         */
        fun weakFits(
            ranked: List<RankedPick>,
            verdicts: Map<String, ContentVerdict>,
            reading: CaptionReading? = null,
            languages: ContentLanguages? = null
        ): List<RankedPick> = tag(ranked, verdicts, reading, languages).withIndex()
            .mapNotNull { pick -> verdicts[pick.value.candidate.video.id]?.let { pick to it } }
            .filter { (_, verdict) -> !verdict.passes && verdict.delivers >= ContentVerdict.DELIVERS_MIN }
            .sortedWith(byScore())
            .map { (pick, verdict) -> pick.value.judgedBy(verdict) }

        /** [ranked] with language tags, without the videos in a language not in [languages]. */
        private fun tag(
            ranked: List<RankedPick>,
            verdicts: Map<String, ContentVerdict>,
            reading: CaptionReading?,
            languages: ContentLanguages?
        ): List<RankedPick> = ranked.mapNotNull { pick ->
            val video = pick.candidate.video
            val codes =
                detect(
                    reading?.captions?.get(video.id)?.spokenLanguage,
                    video.audioLanguage,
                    verdicts[video.id]?.languages.orEmpty()
                )
            if (languages != null && !detect.allowed(codes, languages)) return@mapNotNull null
            pick.copy(lang = detect.tag(codes)?.stored ?: pick.lang)
        }

        private fun byScore() = compareByDescending<Pair<IndexedValue<RankedPick>, ContentVerdict>> {
            it.second.score
        }.thenBy { it.first.index }

        private fun RankedPick.judgedBy(verdict: ContentVerdict) =
            copy(reason = verdict.reason, level = verdict.level ?: level, contentChecked = true)
    }
}
