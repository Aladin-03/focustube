package dev.aladins.focustube.data.remote.captions

import dev.aladins.focustube.data.settings.AppPreferences
import javax.inject.Inject
import kotlin.time.Instant

/**
 * Where [CaptionBudget] keeps the caption block across restarts (stop 3 fix): app-wide, not per
 * persona. A restart then never spends downloads finding the block again.
 */
interface CaptionBlockStore {
    /** Blocked [since] the first failure, and the [lastProbe] that failed (null: none yet). */
    data class Block(val since: Instant, val lastProbe: Instant?)

    /** The saved block, or null when captions weren't blocked. */
    suspend fun load(): Block?

    /** Saves [block]; null clears it (captions work again). */
    suspend fun save(block: Block?)
}

/** [CaptionBlockStore] in [AppPreferences] (`caption_block_since`, `caption_block_last_probe`). */
class PreferencesCaptionBlockStore @Inject constructor(private val preferences: AppPreferences) : CaptionBlockStore {
    override suspend fun load(): CaptionBlockStore.Block? {
        val (since, lastProbe) = preferences.captionBlock() ?: return null
        return CaptionBlockStore.Block(
            Instant.fromEpochMilliseconds(since),
            lastProbe?.let(Instant::fromEpochMilliseconds)
        )
    }

    override suspend fun save(block: CaptionBlockStore.Block?) =
        preferences.setCaptionBlock(block?.since?.toEpochMilliseconds(), block?.lastProbe?.toEpochMilliseconds())
}
