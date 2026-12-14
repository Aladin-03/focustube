package dev.aladins.focustube.data.repository

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import dev.aladins.focustube.data.local.entity.ChannelUploadEntity
import dev.aladins.focustube.data.local.entity.ContentScoreEntity
import dev.aladins.focustube.data.local.entity.FeedbackEntity
import dev.aladins.focustube.data.local.entity.HiddenChannelEntity
import dev.aladins.focustube.data.local.entity.HistoryEntity
import dev.aladins.focustube.data.local.entity.PersonaChannelEntity
import dev.aladins.focustube.data.local.entity.PersonaEntity
import dev.aladins.focustube.data.local.entity.PickBatchEntity
import dev.aladins.focustube.data.local.entity.PickEntity
import dev.aladins.focustube.data.local.entity.RoadmapEntity
import dev.aladins.focustube.data.local.entity.RoadmapStageEntity
import dev.aladins.focustube.data.local.entity.RoadmapVideoEntity
import dev.aladins.focustube.data.local.entity.SearchCacheEntity
import dev.aladins.focustube.data.local.entity.SearchResultEntity
import dev.aladins.focustube.data.local.entity.VideoRelevanceEntity
import dev.aladins.focustube.data.local.entity.WatchLaterEntity
import dev.aladins.focustube.data.settings.AppPreferences
import dev.aladins.focustube.data.settings.LanguageView
import dev.aladins.focustube.testing.DirectTransactionRunner
import dev.aladins.focustube.testing.FakePersonaDao
import dev.aladins.focustube.testing.PersonaRowFakes
import dev.aladins.focustube.testing.videoEntity
import java.io.File
import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** The persona delete over every persona table (fakes; the real transaction is tested on the phone). */
class PersonaDeleteTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val personaDao = FakePersonaDao()
    private val rows = PersonaRowFakes()
    private val dataStore by lazy { PreferenceDataStoreFactory.create { File(folder.root, "prefs.preferences_pb") } }
    private val preferences by lazy { AppPreferences(dataStore) }
    private val repository by lazy {
        DefaultPersonaRepository(
            personaDao,
            preferences,
            object : Clock {
                override fun now() = Instant.fromEpochMilliseconds(1_000)
            },
            DirectTransactionRunner,
            rows.daos
        )
    }

    /** Gives persona [p] a row in every table (and roadmap [roadmapId], batch and search [cacheId]). */
    private suspend fun fill(p: Long, roadmapId: Long, batchId: Long, cacheId: Long) {
        rows.channels.follows.value += PersonaChannelEntity(p, "UC_shared", 1)
        rows.channels.relevance.value += ((p to "v$p") to VideoRelevanceEntity(p, "v$p", "h", 7, null, 1))
        rows.search.caches.value += (
            cacheId to SearchCacheEntity(cacheId, p, "q", "q", "AI", "US", "US", 1, "{}", 1, 1)
            )
        rows.search.results.value += SearchResultEntity(cacheId, "v$p", 0)
        rows.picks.batches.value += PickBatchEntity(batchId, p, 1, "US", "h", "[]")
        rows.picks.picks.value += PickEntity(batchId, "v$p", 0, 0, "r", null, false)
        rows.feedback.rows.value += ((p to "v$p") to FeedbackEntity(p, "v$p", "UC_shared", "DOWN", 1))
        rows.hiddenChannels.rows.value += ((p to "UC_x") to HiddenChannelEntity(p, "UC_x", 1))
        rows.roadmaps.roadmaps.value += (roadmapId to RoadmapEntity(roadmapId, p, "t", "t", "US", 1, 1))
        rows.roadmaps.stages.value += RoadmapStageEntity(roadmapId, 0, "BEGINNER", "l", null)
        rows.roadmaps.roadmapVideos.value += RoadmapVideoEntity(roadmapId, "v$p", 0, 0, "r", false)
        rows.watchLater.rows.value += WatchLaterEntity(p, "v$p", 1)
        rows.history.rows.value += ((p to "v$p") to HistoryEntity(p, "v$p", 1, 10, 100, false, null))
        rows.contentScores.rows.value += ContentScoreEntity(p, "v$p", "h", 80, 90, null, "r", "en", 1)
        preferences.setSearchMode(p, "AI")
        preferences.setSearchRegionStart(p, 1)
        preferences.setPicksRegionStart(p, 1)
        preferences.setPicksView(p, "Roadmap")
        preferences.setPicksPagesShown(p, batchId, 2)
        preferences.setSectionCollapsed(p, "older", true)
        LanguageView.entries.forEach { preferences.setContentLanguages(p, it, "en,hi,ur") }
        preferences.setRoadmapRegionStart(roadmapId, 2)
        preferences.setRoadmapStageCollapsed(roadmapId, "BEGINNER", true)
    }

    /** How many rows persona [p] has in each table. */
    private fun counts(p: Long): Map<String, Int> {
        val caches = rows.search.caches.value.values.filter { it.personaId == p }.map { it.id }
        val batches = rows.picks.batches.value.filter { it.personaId == p }.map { it.id }
        val maps = rows.roadmaps.roadmaps.value.values.filter { it.personaId == p }.map { it.id }
        return mapOf(
            "persona" to personaDao.rows.value.count { it.id == p },
            "persona_channel" to rows.channels.follows.value.count { it.personaId == p },
            "video_relevance" to rows.channels.relevance.value.keys.count { it.first == p },
            "search_cache" to caches.size,
            "search_result" to rows.search.results.value.count { it.cacheId in caches },
            "pick_batch" to batches.size,
            "pick" to rows.picks.picks.value.count { it.batchId in batches },
            "feedback" to rows.feedback.rows.value.keys.count { it.first == p },
            "hidden_channel" to rows.hiddenChannels.rows.value.keys.count { it.first == p },
            "roadmap" to maps.size,
            "roadmap_stage" to rows.roadmaps.stages.value.count { it.roadmapId in maps },
            "roadmap_video" to rows.roadmaps.roadmapVideos.value.count { it.roadmapId in maps },
            "watch_later" to rows.watchLater.rows.value.count { it.personaId == p },
            "history" to rows.history.rows.value.keys.count { it.first == p },
            "content_score" to rows.contentScores.rows.value.count { it.personaId == p }
        )
    }

    @Test
    fun deletesEveryRowAndKeyOfThePersona_leavesTheOtherPersonaAndSharedDataAlone() = runTest {
        personaDao.rows.value = listOf(
            PersonaEntity(1, "Guitar", "Learn", "US", 1, null),
            PersonaEntity(2, "Test", "Learn", "US", 2, 5)
        )
        rows.videos.upsertAll(listOf(videoEntity("v1", "UC_shared"), videoEntity("v2", "UC_shared")))
        rows.channels.uploads.value += ChannelUploadEntity("UC_shared", "v1", 1)
        fill(1, roadmapId = 10, batchId = 100, cacheId = 1000)
        fill(2, roadmapId = 20, batchId = 200, cacheId = 2000)
        preferences.setCurrentPersonaId(1)
        val guitarBefore = counts(1)

        repository.delete(2)

        assertTrue(counts(2).values.all { it == 0 })
        assertEquals(guitarBefore, counts(1))
        assertTrue(guitarBefore.values.all { it == 1 })
        // Shared YouTube data stays (removeStale decides later).
        assertEquals(setOf("v1", "v2"), rows.videos.rows.value.keys)
        assertEquals(1, rows.channels.uploads.value.size)

        val keys = dataStore.data.first().asMap().keys.map { it.name }.toSet()
        assertEquals(
            setOf(
                "search_mode_1",
                "search_region_start_1",
                "picks_region_start_1",
                "picks_view_1",
                "picks_pages_1",
                "collapsed_sections_1",
                "picks_langs_1",
                "roadmap_langs_1",
                "search_langs_1",
                "roadmap_region_start_10",
                "roadmap_collapsed_10",
                "current_persona_id"
            ),
            keys
        )
        assertEquals(1L, dataStore.data.first()[longPreferencesKey("current_persona_id")])
        assertEquals(2, dataStore.data.first()[intPreferencesKey("roadmap_region_start_10")])
    }
}
