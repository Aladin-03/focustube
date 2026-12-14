package dev.aladins.focustube.debug

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import dagger.hilt.android.AndroidEntryPoint
import dev.aladins.focustube.data.remote.captions.CaptionDebugSwitch
import dev.aladins.focustube.data.remote.captions.CaptionReader
import dev.aladins.focustube.data.remote.captions.CaptionRestRule
import dev.aladins.focustube.data.remote.captions.CaptionRoute
import dev.aladins.focustube.di.ApplicationScope
import dev.aladins.focustube.domain.model.CaptionResult
import dev.aladins.focustube.domain.model.CaptionSource
import dev.aladins.focustube.domain.model.VideoCaptions
import dev.aladins.focustube.domain.usecase.PickCaptionTrackUseCase
import dev.aladins.focustube.domain.usecase.TrimCaptionsUseCase
import javax.inject.Inject
import kotlin.time.Clock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

/**
 * Debug builds only (not in the release APK): the caption reader proof (Milestone 10, stop 1).
 * Reads each video's captions straight from YouTube (no saved copy, nothing saved) and logs one
 * table row per video under the tag FocusTubeCaptions: result, manual or auto, languages, words and
 * milliseconds. Never the caption text, cookies or keys. Only callers with the DUMP permission (the
 * adb shell) may send it. Keep FocusTube open while it runs.
 *
 *   adb shell am broadcast -n dev.aladins.focustube.debug/dev.aladins.focustube.debug.DebugCaptionsReceiver \
 *     --es ids "en-manual:VIDEO_ID,hi:VIDEO_ID" [--es route full|cachedkey] [--ei parallel 1|4]
 *   ... --es force fail    (every read in the app gives Blocked(ForcedOff): the fallback test)
 *   ... --es force off
 */
@AndroidEntryPoint
class DebugCaptionsReceiver : BroadcastReceiver() {
    @Inject lateinit var reader: CaptionReader

    @Inject lateinit var pickTrack: PickCaptionTrackUseCase

    @Inject lateinit var trim: TrimCaptionsUseCase

    @Inject lateinit var debugSwitch: CaptionDebugSwitch

    @Inject lateinit var clock: Clock

    @Inject @ApplicationScope
    lateinit var appScope: CoroutineScope

    override fun onReceive(context: Context, intent: Intent) {
        intent.getStringExtra("force")?.let { force ->
            debugSwitch.forceFail = force == "fail"
            Log.i(TAG, "Caption reading forced off: ${debugSwitch.forceFail}")
            return
        }
        val videos = intent.getStringExtra("ids").orEmpty().split(',').map { it.trim() }.filter { it.isNotEmpty() }
            .map { entry -> entry.substringBeforeLast(':', "-") to entry.substringAfterLast(':') }
        if (videos.isEmpty()) {
            Log.w(TAG, "Nothing to read: use --es ids \"kind:id,kind:id\" or --es force fail|off")
            return
        }
        val route = if (intent.getStringExtra("route") == "cachedkey") CaptionRoute.CachedKey else CaptionRoute.Full
        val parallel = intent.getIntExtra("parallel", 1).coerceIn(1, MAX_PARALLEL)
        appScope.launch { walk(videos, route, parallel) }
    }

    /** One row per video, then the totals. The reader's own route setting is put back afterwards. */
    private suspend fun walk(videos: List<Pair<String, String>>, route: CaptionRoute, parallel: Int) {
        val before = reader.route
        reader.route = route
        reader.reset()
        val rest = CaptionRestRule(clock)
        val gate = Semaphore(parallel)
        Log.i(TAG, "RUN route=$route parallel=$parallel videos=${videos.size}")
        Log.i(TAG, "ROW|#|kind|id|result|reason|track|trackLang|spoken|tracks|words|trimmedWords|ms|listMs|textMs|page")
        val start = System.nanoTime()
        val rows = coroutineScope {
            videos.mapIndexed { i, (kind, id) -> async { gate.withPermit { read(i + 1, kind, id) } } }.awaitAll()
        }
        val wall = (System.nanoTime() - start) / NANOS_PER_MS
        var restsStarted = 0
        rows.forEach { row ->
            if (rest.record(row.result)) restsStarted++
            Log.i(TAG, row.line())
        }
        val counted = rows.filter { it.counts }
        val read = counted.count { it.result is CaptionResult.Found }
        val ms = rows.filter { it.result is CaptionResult.Found }.map { it.ms }
        Log.i(
            TAG,
            "SUMMARY route=$route parallel=$parallel videos=${rows.size} withTracks=${counted.size} read=$read " +
                "noTracks=${rows.count { it.result == CaptionResult.None }} " +
                "blocked=${rows.count { it.result is CaptionResult.Blocked }} " +
                "network=${rows.count { it.result == CaptionResult.Network }} " +
                "avgMs=${ms.average().takeIf { !it.isNaN() }?.toLong()} maxMs=${ms.maxOrNull()} " +
                "maxAnyMs=${rows.maxOfOrNull { it.ms }} wallMs=$wall restsStarted=$restsStarted"
        )
        reader.route = before
    }

    private suspend fun read(n: Int, kind: String, id: String): Row {
        val start = System.nanoTime()
        val listing = reader.listTracks(id)
        val listMs = (System.nanoTime() - start) / NANOS_PER_MS
        val tracks = (listing as? CaptionReader.Listing.Tracks)?.tracks.orEmpty()
        // "*" marks the auto track of the original speech.
        val trackList = tracks.joinToString(" ") {
            (if (it.isAuto) "a." else "m.") + it.languageCode + (if (it.isOriginalSpeech) "*" else "")
        }
        val page = (listing as? CaptionReader.Listing.Tracks)?.pageFetched
        if (listing is CaptionReader.Listing.Failed) {
            return Row(n, kind, id, listing.result, null, null, null, trackList, 0, 0, listMs, listMs, 0, page)
        }
        val choice = pickTrack(tracks)
            ?: return Row(n, kind, id, CaptionResult.None, null, null, null, trackList, 0, 0, listMs, listMs, 0, page)
        val textStart = System.nanoTime()
        val text = reader.readText(choice.track)
        val textMs = (System.nanoTime() - textStart) / NANOS_PER_MS
        val total = (System.nanoTime() - start) / NANOS_PER_MS
        val kindOf = if (choice.track.isAuto) "auto" else "manual"
        return when (text) {
            is CaptionReader.Text.Failed ->
                Row(
                    n, kind, id, text.result, kindOf, choice.track.languageCode, choice.spokenLanguage, trackList,
                    words = 0, trimmedWords = 0, ms = total, listMs = listMs, textMs = textMs, page = page
                )

            is CaptionReader.Text.Lines -> {
                val words = text.lines.sumOf { line -> line.split(WHITESPACE).count { it.isNotEmpty() } }
                val trimmedText = trim.captions(text.lines)
                val trimmed = trimmedText.split(WHITESPACE).count { it.isNotEmpty() && it != "[…]" }
                val source = if (choice.track.isAuto) CaptionSource.Auto else CaptionSource.Manual
                // The text stays in memory: only its counts are logged.
                val captions = VideoCaptions(id, source, choice.track.languageCode, choice.spokenLanguage, trimmedText)
                Row(
                    n, kind, id,
                    CaptionResult.Found(
                        captions
                    ),
                    kindOf, choice.track.languageCode, choice.spokenLanguage,
                    trackList, words, trimmed, ms = total, listMs = listMs, textMs = textMs, page = page
                )
            }
        }
    }

    /** One table row. [counts]: YouTube listed a track, so the gate counts it (decided 14 Dec 2026). */
    private data class Row(
        val n: Int,
        val kind: String,
        val id: String,
        val result: CaptionResult,
        val track: String?,
        val trackLanguage: String?,
        val spoken: String?,
        val tracks: String,
        val words: Int,
        val trimmedWords: Int,
        val ms: Long,
        val listMs: Long,
        val textMs: Long,
        val page: Boolean?
    ) {
        val counts: Boolean get() = tracks.isNotEmpty() || result is CaptionResult.Blocked

        fun line(): String {
            val (name, reason) = when (result) {
                is CaptionResult.Found -> "found" to "-"
                CaptionResult.None -> "none" to "-"
                is CaptionResult.Blocked -> "blocked" to result.reason.name
                CaptionResult.Network -> "network" to "-"
            }
            val pageText = when (page) {
                true -> "y"
                false -> "n"
                null -> "-"
            }
            return listOf(
                "ROW", n, kind, id, name, reason, track ?: "-", trackLanguage ?: "-", spoken ?: "-",
                tracks.ifEmpty { "-" }, words, trimmedWords, ms, listMs, textMs, pageText
            ).joinToString("|")
        }
    }

    private companion object {
        const val TAG = "FocusTubeCaptions"
        const val MAX_PARALLEL = 8
        const val NANOS_PER_MS = 1_000_000L
        val WHITESPACE = Regex("\\s+")
    }
}
