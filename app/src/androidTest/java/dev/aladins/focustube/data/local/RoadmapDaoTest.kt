package dev.aladins.focustube.data.local

import android.database.sqlite.SQLiteConstraintException
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.aladins.focustube.data.local.database.FocusTubeDatabase
import dev.aladins.focustube.data.local.entity.PersonaEntity
import dev.aladins.focustube.data.local.entity.RoadmapEntity
import dev.aladins.focustube.data.local.entity.RoadmapStageEntity
import dev.aladins.focustube.data.local.entity.RoadmapVideoEntity
import dev.aladins.focustube.data.local.entity.VideoEntity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** The real SQL of the roadmap tables, and what cleanup keeps for them. */
@RunWith(AndroidJUnit4::class)
class RoadmapDaoTest {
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

    private fun video(id: String, fetchedAt: Long = 1) =
        VideoEntity(id, "Video $id", "UC_x", "X", 600, 0, 10, false, "", null, fetchedAt)

    private suspend fun roadmap(topic: String, createdAt: Long): Long {
        val id = db.roadmapDao().insert(
            RoadmapEntity(
                personaId = guitar,
                topic = topic,
                topicNormalized = topic.lowercase(),
                regions = "US",
                createdAt = createdAt,
                builtAt = createdAt
            )
        )
        db.roadmapDao().insertStages(
            listOf(
                RoadmapStageEntity(id, 0, "BEGINNER", "Basics", doneAt = 5),
                RoadmapStageEntity(id, 1, "INTERMEDIATE", "More", doneAt = null)
            )
        )
        return id
    }

    @Test
    fun listNewestFirstWithStageCounts_oneRoadmapPerTopic() = runTest {
        roadmap("Old", 1)
        val new = roadmap("New", 2)
        val list = db.roadmapDao().observeSummaries(guitar).first()
        assertEquals(listOf("New", "Old"), list.map { it.roadmap.topic })
        assertEquals(2, list.first().stageCount)
        assertEquals(1, list.first().doneCount)
        assertEquals(new, db.roadmapDao().findByTopic(guitar, "new")?.id)
        try {
            roadmap("New", 3)
            fail("a second roadmap with the same topic must be refused")
        } catch (_: SQLiteConstraintException) {
        }
    }

    @Test
    fun videosInStageOrder_doneTicks_andDeleteTakesEverything() = runTest {
        db.videoDao().upsertAll(listOf(video("a"), video("b"), video("c")))
        val id = roadmap("Learn", 1)
        db.roadmapDao().insertVideos(
            listOf(
                RoadmapVideoEntity(id, "c", 1, 0, "r", false),
                RoadmapVideoEntity(id, "b", 0, 1, "r", true),
                RoadmapVideoEntity(id, "a", 0, 0, "r", false)
            )
        )
        assertEquals(listOf("a", "b", "c"), db.roadmapDao().observeVideos(id).first().map { it.video.youtubeId })
        db.roadmapDao().setDone(id, 1, 9)
        assertEquals(listOf(5L, 9L), db.roadmapDao().stages(id).map { it.doneAt })
        db.roadmapDao().delete(id)
        assertNull(db.roadmapDao().get(id))
        assertEquals(emptyList<Any>(), db.roadmapDao().observeVideos(id).first())
    }

    @Test
    fun roadmapVideosAreKeptByCleanup_andRefreshedWhenStale() = runTest {
        db.videoDao().upsertAll(listOf(video("kept"), video("loose")))
        val id = roadmap("Learn", 1)
        db.roadmapDao().insertVideos(listOf(RoadmapVideoEntity(id, "kept", 0, 0, "r", false)))
        assertEquals(listOf("kept"), db.videoDao().keptIdsFetchedBefore(cutoff = 100, uploadsSince = 0))
        db.videoDao().deleteUnusedOlderThan(cutoff = 100)
        assertEquals("kept", db.videoDao().get("kept")?.youtubeId)
        assertNull(db.videoDao().get("loose"))
    }
}
