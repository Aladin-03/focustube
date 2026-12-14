package dev.aladins.focustube.data.local

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.aladins.focustube.data.local.database.FocusTubeDatabase
import dev.aladins.focustube.data.local.entity.ChannelEntity
import dev.aladins.focustube.data.local.entity.FeedbackEntity
import dev.aladins.focustube.data.local.entity.HiddenChannelEntity
import dev.aladins.focustube.data.local.entity.PersonaEntity
import dev.aladins.focustube.data.local.entity.PickBatchEntity
import dev.aladins.focustube.data.local.entity.PickEntity
import dev.aladins.focustube.data.local.entity.VideoEntity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** The real SQL of the picks, feedback and hidden-channel tables, and what cleanup keeps for them. */
@RunWith(AndroidJUnit4::class)
class PicksDaosTest {
    private lateinit var db: FocusTubeDatabase
    private var guitar = 0L

    @Before
    fun setUp() = runTest {
        db =
            Room.inMemoryDatabaseBuilder(
                ApplicationProvider.getApplicationContext(),
                FocusTubeDatabase::class.java
            ).build()
        guitar = db.personaDao().insert(PersonaEntity(name = "Guitar", goal = "Learn", regions = "US", createdAt = 1))
    }

    @After
    fun tearDown() = db.close()

    private fun video(id: String, fetchedAt: Long = 1_000) =
        VideoEntity(id, "Video $id", "UC_x", "X", 600, 0, 10, false, "", null, fetchedAt)

    private suspend fun batch(createdAt: Long, vararg ids: String): Long {
        val id = db.picksDao().insertBatch(
            PickBatchEntity(personaId = guitar, createdAt = createdAt, regions = "US", goalHash = "g", phrases = "[]")
        )
        db.picksDao().insertPicks(
            ids.mapIndexed { i, v ->
                PickEntity(id, v, rank = i, page = i / 12, reason = "r$v", level = "BEGINNER", isNewVoice = false)
            }
        )
        return id
    }

    @Test
    fun latestBatchAndPicksInPageOrder_onlyTheNewestThreeKept() = runTest {
        db.videoDao().upsertAll((1..5).map { video("v$it") })
        batch(10, "v1")
        batch(20, "v2")
        batch(30, "v3")
        val newest = batch(40, "v4", "v5")
        val dao = db.picksDao()
        assertEquals(newest, dao.observeLatest(guitar, "en").first()?.id)
        assertEquals(listOf("v4", "v5"), dao.observePicks(newest).first().map { it.video.youtubeId })
        assertEquals("rv4", dao.observePicks(newest).first().first().reason)

        assertEquals(1, dao.keepNewest(guitar, keep = 3))
        assertEquals(setOf("v2", "v3", "v4", "v5"), dao.recentVideoIds(guitar, batches = 3).toSet())
        assertEquals(setOf("v4", "v5"), dao.recentVideoIds(guitar, batches = 1).toSet())

        assertEquals(2, dao.deleteOlderThan(31))
        assertEquals(newest, dao.observeLatest(guitar, "en").first()?.id)
        dao.deleteOlderThan(1_000)
        assertNull(dao.latest(guitar))
    }

    @Test
    fun cleanupKeepsPickedVideosAndTheLast20ThumbsOfEachKind() = runTest {
        db.videoDao().upsertAll(
            listOf(video("picked"), video("loose")) + (0..20).map {
                video("up$it")
            } + video("down")
        )
        batch(10, "picked")
        // 21 thumbs up: the oldest (up0) is no longer among the last 20.
        (0..20).forEach { db.feedbackDao().upsert(FeedbackEntity(guitar, "up$it", "UC_x", "UP", at = 100L + it)) }
        db.feedbackDao().upsert(FeedbackEntity(guitar, "down", "UC_x", "DOWN", at = 50))

        db.videoDao().deleteUnusedOlderThan(cutoff = 2_000)
        val left = (
            listOf("picked", "loose", "down") + (0..20).map {
                "up$it"
            }
            ).filter { db.videoDao().get(it) != null }
        assertEquals(listOf("picked", "down") + (1..20).map { "up$it" }, left)

        // The thumb on up0 stays (it still hides nothing and teaches nothing, but keeps its id).
        assertEquals("UP", db.feedbackDao().get(guitar, "up0")?.type)
        assertEquals(20, db.feedbackDao().recentVideos(guitar, "UP", 20).size)
        assertEquals(listOf("up20", "up19"), db.feedbackDao().recentVideos(guitar, "UP", 2).map { it.youtubeId })
    }

    @Test
    fun thumbedVideosNeedingNewDetailsAreRefreshed_pickedOnesAreNot() = runTest {
        db.videoDao().upsertAll(listOf(video("picked", fetchedAt = 1), video("liked", fetchedAt = 1)))
        batch(10, "picked")
        db.feedbackDao().upsert(FeedbackEntity(guitar, "liked", "UC_x", "UP", at = 5))
        assertEquals(listOf("liked"), db.videoDao().keptIdsFetchedBefore(cutoff = 100, uploadsSince = 0))
    }

    @Test
    fun hiddenChannelsKeepTheirChannelRowAndName() = runTest {
        db.channelDao().upsertDetails(
            listOf(
                ChannelEntity("UC_hidden", "Hidden", null, null, 900, 1, "UU_h", fetchedAt = 1),
                ChannelEntity("UC_other", "Other", null, null, 900, 1, "UU_o", fetchedAt = 1)
            )
        )
        db.hiddenChannelDao().upsert(HiddenChannelEntity(guitar, "UC_hidden", 5))
        db.channelDao().deleteUnfollowedOlderThan(cutoff = 100)
        assertEquals("Hidden", db.channelDao().get("UC_hidden")?.title)
        assertNull(db.channelDao().get("UC_other"))
        assertEquals(listOf("UC_hidden"), db.hiddenChannelDao().observeIds(guitar).first())
        assertEquals("Hidden", db.hiddenChannelDao().observe(guitar).first().single().title)

        db.hiddenChannelDao().delete(guitar, "UC_hidden")
        assertEquals(emptyList<String>(), db.hiddenChannelDao().observeIds(guitar).first())
    }
}
