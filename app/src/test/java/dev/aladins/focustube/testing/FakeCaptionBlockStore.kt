package dev.aladins.focustube.testing

import dev.aladins.focustube.data.remote.captions.CaptionBlockStore

/** In-memory [CaptionBlockStore]: [saved] is what a restart would load. */
class FakeCaptionBlockStore(var saved: CaptionBlockStore.Block? = null) : CaptionBlockStore {
    override suspend fun load(): CaptionBlockStore.Block? = saved

    override suspend fun save(block: CaptionBlockStore.Block?) {
        saved = block
    }
}
