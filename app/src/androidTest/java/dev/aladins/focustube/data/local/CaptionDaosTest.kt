package dev.aladins.focustube.data.local

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.aladins.focustube.data.local.database.FocusTubeDatabase
import dev.aladins.focustube.data.local.entity.ContentScoreEntity
import dev.aladins.focustube.data.local.entity.PersonaEntity
import dev.aladins.focustube.data.local.entity.VideoCaptionEntity
import dev.aladins.focustube.data.local.entity.VideoEntity
import dev.aladins.focustube.data.local.entity.VideoSummaryEntity
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** The real SQL of the v1.1 tables (`video_caption`, `content_score`, `video_summary`) and their 30-day rules. */
@RunWith(AndroidJUnit4::class)
class CaptionDaosTest {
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

    @Test
    fun captions_savedReplacedAndDroppedAfter30Days() = runTest {
        val dao = db.captionDao()
        dao.upsert(VideoCaptionEntity("old", "AUTO", "hi", "purana", 100))
        dao.upsert(VideoCaptionEntity("new", "MANUAL", "en", "first", 300))
        dao.upsert(VideoCaptionEntity("new", "NONE", null, "", 400))

        assertEquals(1, dao.deleteOlderThan(cutoff = 200))

        assertNull(dao.get("old"))
        assertEquals(VideoCaptionEntity("new", "NONE", null, "", 400), dao.get("new"))
    }

    @Test
    fun contentScores_perContext_droppedWhenOld() = runTest {
        val dao = db.contentScoreDao()
        dao.upsert(
            listOf(
                ContentScoreEntity(guitar, "v1", "goal", 80, 90, "BEGINNER", "Teaches G", "en", 100),
                ContentScoreEntity(guitar, "v1", "stage", 30, 20, null, "Clickbait", "", 300)
            )
        )

        assertEquals(listOf("Teaches G"), dao.forContext(guitar, "goal").map { it.reason })
        assertEquals(1, dao.deleteOlderThan(cutoff = 200))
        assertEquals(emptyList<ContentScoreEntity>(), dao.forContext(guitar, "goal"))
        assertEquals(1, dao.forContext(guitar, "stage").size)
    }

    @Test
    fun aSummarisedVideoIsKept_untilItsSummaryGoes() = runTest {
        db.videoDao().upsertAll(listOf(video("summed"), video("plain")))
        db.summaryDao().upsert(
            VideoSummaryEntity("summed", 1, "CAPTIONS", "[\"a\",\"b\",\"c\",\"d\"]", "BEGINNER", 100)
        )

        db.videoDao().deleteUnusedOlderThan(cutoff = 2_000)
        assertNotNull(db.videoDao().get("summed"))
        assertNull(db.videoDao().get("plain"))

        assertEquals(1, db.summaryDao().deleteOlderThan(cutoff = 200))
        db.videoDao().deleteUnusedOlderThan(cutoff = 2_000)
        assertNull(db.videoDao().get("summed"))
    }

    private fun video(id: String) = VideoEntity(id, "Video $id", "UC_x", "X", 600, 0, 10, false, "", null, 1)
}
