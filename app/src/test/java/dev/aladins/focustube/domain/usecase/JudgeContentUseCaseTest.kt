package dev.aladins.focustube.domain.usecase

import dev.aladins.focustube.domain.model.Candidate
import dev.aladins.focustube.domain.model.CaptionSource
import dev.aladins.focustube.domain.model.ContentLanguages
import dev.aladins.focustube.domain.model.FeedbackSummary
import dev.aladins.focustube.domain.model.JudgeContext
import dev.aladins.focustube.domain.model.LanguageGroup
import dev.aladins.focustube.domain.model.Level
import dev.aladins.focustube.domain.model.RankedPick
import dev.aladins.focustube.testing.FakeCaptionRepository
import dev.aladins.focustube.testing.FakeContentScoreRepository
import dev.aladins.focustube.testing.FakeContentScoreRepository.Companion.ok
import dev.aladins.focustube.testing.video
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Captions vs description input, groups of 8, the clickbait cap, the under-40 drop, the order, a failed group and saved scores. */
class JudgeContentUseCaseTest {
    private val captions = FakeCaptionRepository()
    private val scores = FakeContentScoreRepository()
    private val judge = JudgeContentUseCase(captions, scores, TrimCaptionsUseCase(ParseChaptersUseCase()))
    private val context = JudgeContext.ForYou("Learn guitar")

    private fun ranked(vararg ids: String) = ids.map {
        RankedPick(Candidate(video(it).copy(description = "About $it"), 1_000, null), "Title $it", Level.Beginner)
    }

    private suspend fun run(picks: List<RankedPick>, downloads: Int): List<RankedPick> {
        val reading = judge.read(picks.map { it.candidate.video }, downloads)
        val verdicts = judge.judge(1, context, FeedbackSummary(), picks.map { it.candidate }, reading)
        return JudgeContentUseCase.merge(picks, verdicts)
    }

    @Test
    fun theFirstVideosAreJudgedFromCaptions_theRestFromTheirDescription() = runTest {
        run(ranked("a", "b", "c"), downloads = 2)

        val inputs = scores.calls.single().second
        assertEquals(
            listOf(CaptionSource.Auto, CaptionSource.Auto, CaptionSource.Description),
            inputs.map {
                it.source
            }
        )
        assertEquals("said in a", inputs[0].text)
        assertEquals("About c", inputs[2].text)
    }

    @Test
    fun videosGoInGroupsOf8() = runTest {
        run(ranked(*(1..20).map { "v$it" }.toTypedArray()), downloads = 15)

        assertEquals(listOf(8, 8, 4), scores.calls.map { it.second.size })
    }

    @Test
    fun orderedByContentScore_tiesKeepTitleOrder_clickbaitCappedAt30_under40Dropped() = runTest {
        val fits = mapOf("a" to 60, "b" to 90, "c" to 60, "d" to 95, "e" to 39)
        scores.verdict = { _, input ->
            val id = input.candidate.video.id
            // "d" fits well but doesn't deliver what its title promises.
            ok(id, fit = fits.getValue(id), delivers = if (id == "d") 20 else 80)
        }

        val result = run(ranked("a", "b", "c", "d", "e"), downloads = 5)

        assertEquals(listOf("b", "a", "c"), result.map { it.candidate.video.id })
        assertTrue(result.all { it.contentChecked == true })
        assertEquals("Judged b", result.first().reason)
        // No level in the verdict: the title ranking's stays.
        assertEquals(Level.Beginner, result.first().level)
    }

    @Test
    fun aFailedGroup_staysInTitleOrder_afterTheJudgedOnes_markedRankedByTitle() = runTest {
        scores.failWhen = { inputs -> inputs.first().candidate.video.id == "v1" }
        val picks = ranked(*(1..10).map { "v$it" }.toTypedArray())

        val result = run(picks, downloads = 10)

        assertEquals(listOf("v9", "v10") + (1..8).map { "v$it" }, result.map { it.candidate.video.id })
        assertEquals(listOf(true, true) + List(8) { false }, result.map { it.contentChecked })
        assertEquals("Title v1", result[2].reason)
    }

    @Test
    fun savedScoresForTheSameContext_areReused_neverAskedAgain() = runTest {
        run(ranked("a", "b"), downloads = 2)
        run(ranked("a", "b", "c"), downloads = 3)

        assertEquals(
            listOf(listOf("a", "b"), listOf("c")),
            scores.calls.map { call ->
                call.second.map { it.candidate.video.id }
            }
        )
        // Another context is judged afresh.
        judge.judge(
            1,
            JudgeContext.Search("chords", null),
            FeedbackSummary(),
            ranked("a").map {
                it.candidate
            },
            judge.read(emptyList(), 0)
        )
        assertEquals(3, scores.calls.size)
    }

    @Test
    fun captionsPaused_everythingIsStillJudged_fromDescriptions() = runTest {
        captions.paused = true

        val result = run(ranked("a", "b"), downloads = 2)

        assertTrue(scores.calls.single().second.all { it.source == CaptionSource.Description })
        assertTrue(result.all { it.contentChecked == true })
        assertNull(result.firstOrNull { it.contentChecked == false })
    }

    @Test
    fun aJudgedVideoInALanguageNotChosenIsDropped_andEachKeepsItsTag() {
        val picks = ranked("en1", "hi1", "hing", "es1", "none")
        val verdicts =
            mapOf(
                "en1" to ok("en1").copy(languages = listOf("en")),
                "hi1" to ok("hi1").copy(languages = listOf("hi")),
                "hing" to ok("hing").copy(languages = listOf("hi", "en")),
                "es1" to ok("es1").copy(languages = listOf("es"))
            )
        val both = ContentLanguages.of(listOf(LanguageGroup.ENGLISH, LanguageGroup.HI_UR))

        val merged = JudgeContentUseCase.merge(picks, verdicts, reading = null, languages = both)
        assertEquals(listOf("en1", "hi1", "hing", "none"), merged.map { it.candidate.video.id })
        assertEquals(listOf("en", "hi", "hi,en", null), merged.map { it.lang })

        val hindiOnly = ContentLanguages.of(listOf(LanguageGroup.HI_UR))
        val hindi = JudgeContentUseCase.merge(picks, verdicts, reading = null, languages = hindiOnly)
        // Hinglish counts as Hindi · Urdu; an unjudged video with no signal is kept.
        assertEquals(listOf("hi1", "hing", "none"), hindi.map { it.candidate.video.id })
    }

    @Test
    fun weakFitsAreTheDroppedLowFits_bestFirst_neverClickbait() {
        val picks = ranked("pass", "weak30", "weak35", "bait", "low10")
        val verdicts =
            mapOf(
                "pass" to ok("pass", fit = 80),
                "weak30" to ok("weak30", fit = 30),
                "weak35" to ok("weak35", fit = 35),
                "bait" to ok("bait", fit = 90, delivers = 20),
                "low10" to ok("low10", fit = 10)
            )
        val weak = JudgeContentUseCase.weakFits(picks, verdicts)
        assertEquals(listOf("weak35", "weak30", "low10"), weak.map { it.candidate.video.id })
        assertTrue(weak.all { it.contentChecked == true })
        assertEquals("Judged weak35", weak.first().reason)
    }

    @Test
    fun englishOnly_theDefault_neverDropsAVideoByLanguage() {
        val picks = ranked("en1", "es1", "hi1")
        val verdicts =
            mapOf(
                "en1" to ok("en1").copy(languages = listOf("en")),
                "es1" to ok("es1").copy(languages = listOf("es")),
                "hi1" to ok("hi1").copy(languages = listOf("hi"))
            )
        val merged = JudgeContentUseCase.merge(picks, verdicts, reading = null, languages = ContentLanguages.ENGLISH)
        assertEquals(listOf("en1", "es1", "hi1"), merged.map { it.candidate.video.id })
        val weak = verdicts.mapValues { (id, v) -> v.copy(fit = 20).also { assertEquals(id, it.videoId) } }
        assertEquals(3, JudgeContentUseCase.weakFits(picks, weak, languages = ContentLanguages.ENGLISH).size)
    }

    @Test
    fun withoutEnglish_noSignalVideosRankAfterConfirmedOnes_withEnglishTheScoreDecides() {
        val picks = ranked("unknownTop", "hi1", "unknown2", "ur1", "unjudgedHi", "unjudgedNone")
        val verdicts =
            mapOf(
                "unknownTop" to ok("unknownTop", fit = 95).copy(languages = emptyList()),
                "hi1" to ok("hi1", fit = 60).copy(languages = listOf("hi")),
                "unknown2" to ok("unknown2", fit = 90).copy(languages = emptyList()),
                "ur1" to ok("ur1", fit = 50).copy(languages = listOf("ur"))
            )
        val picksWithAudio =
            picks.map {
                if (it.candidate.video.id == "unjudgedHi") {
                    it.copy(candidate = it.candidate.copy(video = it.candidate.video.copy(audioLanguage = "hi")))
                } else {
                    it
                }
            }
        val hindi = ContentLanguages.of(listOf(LanguageGroup.HI_UR))
        assertEquals(
            listOf("hi1", "ur1", "unjudgedHi", "unknownTop", "unknown2", "unjudgedNone"),
            JudgeContentUseCase.merge(picksWithAudio, verdicts, reading = null, languages = hindi).map {
                it.candidate.video.id
            }
        )
        val both = ContentLanguages.of(listOf(LanguageGroup.ENGLISH, LanguageGroup.HI_UR))
        assertEquals(
            listOf("unknownTop", "unknown2", "hi1", "ur1", "unjudgedHi", "unjudgedNone"),
            JudgeContentUseCase.merge(picksWithAudio, verdicts, reading = null, languages = both).map {
                it.candidate.video.id
            }
        )
    }
}
