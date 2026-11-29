package dev.aladins.focustube.data.repository

import dev.aladins.focustube.core.common.result.AppError
import dev.aladins.focustube.core.common.result.AppResult
import dev.aladins.focustube.domain.model.ChannelQuery
import dev.aladins.focustube.testing.ChannelTestRig
import dev.aladins.focustube.testing.FakeYouTubeApi
import java.io.IOException
import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

/** The back catalog: newest uploads up to 300 per channel, once, shared by every persona. */
class BackCatalogTest {
    private val now = Instant.parse("2026-11-29T12:00:00Z")
    private val clock = object : Clock {
        override fun now() = this@BackCatalogTest.now
    }

    /** A busy channel: 8 pages of 50 uploads (400). */
    private val api = FakeYouTubeApi(clock = clock).apply {
        uploadsPerPage = 50
        uploadPages = 8
    }
    private val rig = ChannelTestRig(api = api, clock = clock)
    private val repo = rig.repository

    @Test
    fun loadsUpTo300UploadsFor12Units_onceForEveryPersona() = runTest {
        repo.find(ChannelQuery.Handle("fred"))
        repo.follow(1, "UC_fred") // first page: 2 units
        val before = api.unitsSpent
        assertEquals(AppResult.Success(Unit), repo.loadBackCatalog("UC_fred"))
        assertEquals(300, repo.observeUploads("UC_fred").first().size)
        assertEquals(before + 10, api.unitsSpent) // 5 more pages, 2 units each: 12 with the first
        assertNotNull(rig.dao.get("UC_fred")!!.backCatalogAt)

        repo.follow(2, "UC_fred")
        repo.loadBackCatalog("UC_fred")
        assertEquals(before + 10, api.unitsSpent) // shared: nothing more
        assertEquals(listOf<String>(), repo.withoutBackCatalog(2))
    }

    @Test
    fun twoPersonasAddingAtOnceLoadItOnce() = runTest {
        repo.find(ChannelQuery.Handle("fred"))
        val before = api.unitsSpent
        listOf(1L, 2L).map { p ->
            async { repo.follow(p, "UC_fred").also { repo.loadBackCatalog("UC_fred") } }
        }.awaitAll()
        assertEquals(before + 12, api.unitsSpent)
        assertEquals(300, repo.observeUploads("UC_fred").first().size)
    }

    @Test
    fun stopsAtAnErrorWithWhatItHas_andTheNextCallCarriesOn() = runTest {
        repo.find(ChannelQuery.Handle("fred"))
        repo.follow(1, "UC_fred")
        api.failWith = IOException("offline")
        assertEquals(AppResult.Failure(AppError.Network), repo.loadBackCatalog("UC_fred"))
        assertNull(rig.dao.get("UC_fred")!!.backCatalogAt)
        assertEquals(listOf("UC_fred"), repo.withoutBackCatalog(1))

        api.failWith = null
        val before = api.unitsSpent
        assertEquals(AppResult.Success(Unit), repo.loadBackCatalog("UC_fred"))
        assertEquals(before + 10, api.unitsSpent) // pages 2-6 only: page 1 isn't fetched again
        assertEquals(300, repo.observeUploads("UC_fred").first().size)
    }

    @Test
    fun aSmallChannelEndsWhenThePlaylistDoes() = runTest {
        api.uploadPages = 2
        repo.find(ChannelQuery.Handle("ana"))
        repo.follow(1, "UC_ana")
        repo.loadBackCatalog("UC_ana")
        assertEquals(100, repo.observeUploads("UC_ana").first().size)
        assertNotNull(rig.dao.get("UC_ana")!!.backCatalogAt)
    }
}
