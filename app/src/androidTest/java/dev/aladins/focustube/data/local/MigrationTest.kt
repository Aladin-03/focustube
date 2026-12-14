package dev.aladins.focustube.data.local

import android.database.sqlite.SQLiteConstraintException
import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dev.aladins.focustube.HangWatchRule
import dev.aladins.focustube.data.local.database.FocusTubeDatabase
import dev.aladins.focustube.data.local.entity.FeedbackEntity
import dev.aladins.focustube.data.local.entity.HiddenChannelEntity
import dev.aladins.focustube.data.local.entity.PickBatchEntity
import dev.aladins.focustube.data.local.entity.PickEntity
import dev.aladins.focustube.data.local.entity.RoadmapEntity
import dev.aladins.focustube.data.local.entity.RoadmapStageEntity
import dev.aladins.focustube.data.local.entity.RoadmapVideoEntity
import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.runner.RunWith

/**
 * Data must survive every database upgrade. Each new version adds a case here: create the old
 * version from its committed schema JSON, insert rows, open with the current code, check the rows.
 */
@RunWith(AndroidJUnit4::class)
class MigrationTest {
    private val dbName = "migration-test.db"

    /** Outermost: a test that blocks fails after a minute with every thread's stack in logcat. */
    @get:Rule(order = 0)
    val hangWatch = HangWatchRule()

    /** Outside the helper: once it has deleted the test database, Room's empty lock files go too. */
    @get:Rule(order = 1)
    val lockFiles = object : ExternalResource() {
        override fun after() {
            val context = InstrumentationRegistry.getInstrumentation().targetContext
            listOf(context.getDatabasePath("$dbName.lck"), File(context.cacheDir, "$dbName.lck")).forEach {
                it.delete()
            }
        }
    }

    @get:Rule(order = 2)
    val helper = MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), FocusTubeDatabase::class.java)

    @Test
    fun version1SchemaFileMatchesCode_andKeepsPersonas() = runTest {
        helper.createDatabase(dbName, 1).apply {
            execSQL(
                "INSERT INTO persona (id, name, goal, regions, created_at, archived_at) VALUES " +
                    "(1, 'Guitar', 'Learn', 'US,GB', 100, NULL), (2, 'Cooking', NULL, 'NL', 200, 500)"
            )
            close()
        }

        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val database = Room.databaseBuilder(context, FocusTubeDatabase::class.java, dbName).build()
        try {
            val dao = database.personaDao()
            assertEquals(listOf("Guitar"), dao.observeActive().first().map { it.name })
            assertEquals(listOf("Cooking"), dao.observeArchived().first().map { it.name })
        } finally {
            database.close()
            context.deleteDatabase(dbName)
        }
    }

    @Test
    fun version1To2KeepsPersonas_andAddsTheSearchTables() = runTest {
        helper.createDatabase(dbName, 1).apply {
            execSQL(
                "INSERT INTO persona (id, name, goal, regions, created_at, archived_at) VALUES (1, 'Guitar', 'Learn', 'US,GB', 100, NULL)"
            )
            close()
        }
        helper.runMigrationsAndValidate(dbName, 2, true).apply {
            query(
                "SELECT name FROM sqlite_master WHERE type = 'table' AND name IN ('video', 'search_cache', 'search_result', 'quota_log')"
            ).use {
                assertEquals(4, it.count)
            }
            close()
        }

        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val database = Room.databaseBuilder(context, FocusTubeDatabase::class.java, dbName).build()
        try {
            val guitar = database.personaDao().observeActive().first().single()
            assertEquals("Guitar", guitar.name)
            assertEquals("Learn", guitar.goal)
            assertEquals("US,GB", guitar.regions)
            assertEquals(0L, database.quotaDao().unitsBlocking("2026-11-27"))
        } finally {
            database.close()
            context.deleteDatabase(dbName)
        }
    }

    @Test
    fun version2To3KeepsEverything_andAddsTheLibraryTables() = runTest {
        helper.createDatabase(dbName, 2).apply {
            execSQL(
                "INSERT INTO persona (id, name, goal, regions, created_at, archived_at) VALUES (1, 'Guitar', 'Learn', 'US', 100, NULL)"
            )
            execSQL(
                "INSERT INTO video (youtube_id, title, channel_id, channel_title, duration_sec, published_at, " +
                    "view_count, is_short, description, thumbnail_url, fetched_at) " +
                    "VALUES ('v1', 'Video', 'c1', 'Fred', 664, 0, 10, 0, '', NULL, 5)"
            )
            execSQL(
                "INSERT INTO search_cache (id, persona_id, query, query_normalized, mode, regions, region_order, " +
                    "pages_loaded, page_tokens, created_at, last_used_at) " +
                    "VALUES (1, 1, 'guitar', 'guitar', 'CLASSIC', 'US', 'US', 1, '{}', 5, 5)"
            )
            execSQL(
                "INSERT INTO search_result (cache_id, video_id, rank, reason, level) VALUES (1, 'v1', 0, NULL, NULL)"
            )
            execSQL("INSERT INTO quota_log (pacific_date, units_used) VALUES ('2026-11-27', 505)")
            close()
        }
        helper.runMigrationsAndValidate(dbName, 3, true).apply {
            query("SELECT COUNT(*) FROM watch_later").use {
                it.moveToFirst()
                assertEquals(0, it.getInt(0))
            }
            query("SELECT COUNT(*) FROM history").use {
                it.moveToFirst()
                assertEquals(0, it.getInt(0))
            }
            close()
        }
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val database = Room.databaseBuilder(context, FocusTubeDatabase::class.java, dbName).build()
        try {
            assertEquals("Guitar", database.personaDao().observeActive().first().single().name)
            assertEquals("Video", database.videoDao().get("v1")?.title)
            assertEquals(listOf("v1"), database.searchDao().resultVideoIds(1))
            assertEquals(505L, database.quotaDao().unitsBlocking("2026-11-27"))
        } finally {
            database.close()
            context.deleteDatabase(dbName)
        }
    }

    @Test
    fun version3To4KeepsEverything_andAddsTheChannelTables() = runTest {
        helper.createDatabase(dbName, 3).apply {
            execSQL(
                "INSERT INTO persona (id, name, goal, regions, created_at, archived_at) VALUES (1, 'Guitar', 'Learn', 'US', 100, NULL)"
            )
            execSQL(
                "INSERT INTO video (youtube_id, title, channel_id, channel_title, duration_sec, published_at, " +
                    "view_count, is_short, description, thumbnail_url, fetched_at) " +
                    "VALUES ('v1', 'Video', 'c1', 'Fred', 664, 0, 10, 0, '', NULL, 5)"
            )
            execSQL("INSERT INTO watch_later (persona_id, video_id, added_at) VALUES (1, 'v1', 7)")
            execSQL(
                "INSERT INTO history (persona_id, video_id, last_watched_at, position_sec, duration_sec, is_watched, " +
                    "watched_at) VALUES (1, 'v1', 8, 400, 664, 1, 8)"
            )
            execSQL("INSERT INTO quota_log (pacific_date, units_used) VALUES ('2026-11-27', 202)")
            close()
        }
        helper.runMigrationsAndValidate(dbName, 4, true).apply {
            listOf("channel", "persona_channel", "channel_upload", "channel_search").forEach { table ->
                query("SELECT COUNT(*) FROM $table").use {
                    it.moveToFirst()
                    assertEquals(0, it.getInt(0))
                }
            }
            close()
        }
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val database = Room.databaseBuilder(context, FocusTubeDatabase::class.java, dbName).build()
        try {
            assertEquals(listOf("v1"), database.watchLaterDao().observeIds(1).first())
            assertEquals(true, database.historyDao().get(1, "v1")?.isWatched)
            assertEquals(202L, database.quotaDao().unitsBlocking("2026-11-27"))
        } finally {
            database.close()
            context.deleteDatabase(dbName)
        }
    }

    /**
     * The M5 -> M5.1 upgrade: two personas sharing a channel, their uploads, Watch later and
     * History all survive; the new columns start empty and nothing is scored yet.
     */
    @Test
    fun version4To5KeepsEverything_andAddsCompletedBackCatalogAndRelevance() = runTest {
        helper.createDatabase(dbName, 4).apply {
            execSQL(
                "INSERT INTO persona (id, name, goal, regions, created_at, archived_at) VALUES " +
                    "(1, 'Guitar', 'Learn', 'US', 100, NULL), (2, 'General', NULL, 'US', 200, NULL)"
            )
            execSQL(
                "INSERT INTO video (youtube_id, title, channel_id, channel_title, duration_sec, published_at, " +
                    "view_count, is_short, description, thumbnail_url, fetched_at) VALUES " +
                    "('v1', 'Video', 'c1', 'Fred', 664, 0, 10, 0, '', NULL, 5), " +
                    "('v2', 'Other', 'c2', 'Ana', 300, 0, 10, 0, '', NULL, 5)"
            )
            execSQL(
                "INSERT INTO channel (youtube_id, title, handle, avatar_url, subscriber_count, video_count, " +
                    "uploads_playlist_id, uploads_next_token, last_checked_at, fetched_at) VALUES " +
                    "('c1', 'Fred', '@fred', NULL, 1000, 2, 'UU1', 'tok', 9, 5), " +
                    "('c2', 'Ana', NULL, NULL, NULL, NULL, 'UU2', NULL, NULL, 5)"
            )
            execSQL(
                "INSERT INTO persona_channel (persona_id, channel_id, added_at) VALUES (1, 'c1', 6), (2, 'c1', 7), (2, 'c2', 8)"
            )
            execSQL(
                "INSERT INTO channel_upload (channel_id, video_id, published_at) VALUES ('c1', 'v1', 0), ('c2', 'v2', 0)"
            )
            execSQL("INSERT INTO channel_search (query_normalized, channel_ids, created_at) VALUES ('fred', 'c1', 5)")
            execSQL("INSERT INTO watch_later (persona_id, video_id, added_at) VALUES (1, 'v1', 7), (2, 'v2', 8)")
            execSQL(
                "INSERT INTO history (persona_id, video_id, last_watched_at, position_sec, duration_sec, is_watched, " +
                    "watched_at) VALUES (1, 'v1', 8, 400, 664, 1, 8), (2, 'v2', 9, 20, 300, 0, NULL)"
            )
            execSQL("INSERT INTO quota_log (pacific_date, units_used) VALUES ('2026-11-28', 13)")
            close()
        }
        helper.runMigrationsAndValidate(dbName, 5, true).apply {
            query("SELECT COUNT(*) FROM video_relevance").use {
                it.moveToFirst()
                assertEquals(0, it.getInt(0))
            }
            close()
        }
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val database = Room.databaseBuilder(context, FocusTubeDatabase::class.java, dbName).build()
        try {
            val personas = database.personaDao().observeActive().first()
            assertEquals(listOf("Guitar", "General"), personas.map { it.name })
            val channels = database.channelDao()
            assertEquals(listOf("c1"), channels.followedIds(1))
            assertEquals(setOf("c1", "c2"), channels.followedIds(2).toSet())
            assertEquals(setOf("v1"), channels.uploadIds("c1").toSet())
            val fred = channels.get("c1")
            assertEquals("tok", fred?.uploadsNextToken)
            assertEquals(9L, fred?.lastCheckedAt)
            assertEquals(null, fred?.backCatalogAt)
            assertEquals(listOf("v1"), database.watchLaterDao().observeIds(1).first())
            assertEquals(listOf("v2"), database.watchLaterDao().observeIds(2).first())
            val watched = database.historyDao().get(1, "v1")
            assertEquals(true, watched?.isWatched)
            assertEquals(null, watched?.completedAt)
            assertEquals(20L, database.historyDao().get(2, "v2")?.positionSec)
            assertEquals(13L, database.quotaDao().unitsBlocking("2026-11-28"))
        } finally {
            database.close()
            context.deleteDatabase(dbName)
        }
    }

    /**
     * The M5.1 -> M6 upgrade: channels, scores, completed marks, Watch later and History survive;
     * the four picks tables start empty and work (a batch's picks go with it).
     */
    @Test
    fun version5To6KeepsEverything_andAddsPicksFeedbackAndHiddenChannels() = runTest {
        helper.createDatabase(dbName, 5).apply {
            execSQL(
                "INSERT INTO persona (id, name, goal, regions, created_at, archived_at) VALUES " +
                    "(1, 'Guitar', 'Learn', 'US', 100, NULL), (2, 'General', NULL, 'US', 200, NULL)"
            )
            execSQL(
                "INSERT INTO video (youtube_id, title, channel_id, channel_title, duration_sec, published_at, " +
                    "view_count, is_short, description, thumbnail_url, fetched_at) VALUES " +
                    "('v1', 'Video', 'c1', 'Fred', 664, 0, 10, 0, '', NULL, 5), " +
                    "('v2', 'Other', 'c2', 'Ana', 300, 0, 10, 0, '', NULL, 5)"
            )
            execSQL(
                "INSERT INTO channel (youtube_id, title, handle, avatar_url, subscriber_count, video_count, " +
                    "uploads_playlist_id, uploads_next_token, last_checked_at, fetched_at, back_catalog_at) VALUES " +
                    "('c1', 'Fred', '@fred', NULL, 1000, 2, 'UU1', NULL, 9, 5, 11), " +
                    "('c2', 'Ana', NULL, NULL, NULL, NULL, 'UU2', NULL, NULL, 5, NULL)"
            )
            execSQL(
                "INSERT INTO persona_channel (persona_id, channel_id, added_at) VALUES (1, 'c1', 6), (2, 'c1', 7), (2, 'c2', 8)"
            )
            execSQL(
                "INSERT INTO channel_upload (channel_id, video_id, published_at) VALUES ('c1', 'v1', 0), ('c2', 'v2', 0)"
            )
            execSQL(
                "INSERT INTO video_relevance (persona_id, video_id, goal_hash, score, level, scored_at) VALUES " +
                    "(1, 'v1', 'abc', 85, 'BEGINNER', 12)"
            )
            execSQL("INSERT INTO watch_later (persona_id, video_id, added_at) VALUES (1, 'v1', 7), (2, 'v2', 8)")
            execSQL(
                "INSERT INTO history (persona_id, video_id, last_watched_at, position_sec, duration_sec, is_watched, " +
                    "watched_at, completed_at) VALUES (1, 'v1', 8, 400, 664, 1, 8, NULL), (2, 'v2', 9, 0, 300, 0, NULL, 10)"
            )
            close()
        }
        helper.runMigrationsAndValidate(dbName, 6, true).apply {
            for (table in listOf("pick_batch", "pick", "feedback", "hidden_channel")) {
                query("SELECT COUNT(*) FROM $table").use {
                    it.moveToFirst()
                    assertEquals(table, 0, it.getInt(0))
                }
            }
            close()
        }
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val database = Room.databaseBuilder(context, FocusTubeDatabase::class.java, dbName).build()
        try {
            assertEquals(listOf("Guitar", "General"), database.personaDao().observeActive().first().map { it.name })
            val channels = database.channelDao()
            assertEquals(listOf("c1"), channels.followedIds(1))
            assertEquals(setOf("c1", "c2"), channels.followedIds(2).toSet())
            assertEquals(11L, channels.get("c1")?.backCatalogAt)
            val score = database.relevanceDao().observe(1).first().single()
            assertEquals(85, score.score)
            assertEquals("abc", score.goalHash)
            assertEquals(listOf("v1"), database.watchLaterDao().observeIds(1).first())
            assertEquals(true, database.historyDao().get(1, "v1")?.isWatched)
            assertEquals(10L, database.historyDao().get(2, "v2")?.completedAt)

            val picks = database.picksDao()
            val batchId = picks.insertBatch(
                PickBatchEntity(personaId = 1, createdAt = 20, regions = "US", goalHash = "g", phrases = "[]")
            )
            picks.insertPicks(
                listOf(PickEntity(batchId, "v1", rank = 0, page = 0, reason = "Fits", level = null, isNewVoice = true))
            )
            assertEquals(listOf("v1"), picks.observePicks(batchId).first().map { it.video.youtubeId })
            database.feedbackDao().upsert(FeedbackEntity(1, "v2", "c2", "DOWN", 21))
            database.hiddenChannelDao().upsert(HiddenChannelEntity(1, "c2", 22))
            assertEquals("Ana", database.hiddenChannelDao().observe(1).first().single().title)
            assertEquals(1, picks.keepNewest(1, keep = 0))
            assertEquals(emptyList<String>(), picks.recentVideoIds(1, batches = 3))
        } finally {
            database.close()
            context.deleteDatabase(dbName)
        }
    }

    /**
     * The M6 -> M6.1 upgrade: picks, feedback, hidden channels, scores, completed marks, Watch later
     * and History survive; the roadmap tables start empty and work (stages and videos go with it).
     */
    @Test
    fun version6To7KeepsEverything_andAddsRoadmaps() = runTest {
        helper.createDatabase(dbName, 6).apply {
            execSQL(
                "INSERT INTO persona (id, name, goal, regions, created_at, archived_at) VALUES " +
                    "(1, 'Guitar', 'Learn', 'US', 100, NULL), (2, 'General', NULL, 'US', 200, NULL)"
            )
            execSQL(
                "INSERT INTO video (youtube_id, title, channel_id, channel_title, duration_sec, published_at, " +
                    "view_count, is_short, description, thumbnail_url, fetched_at) VALUES " +
                    "('v1', 'Video', 'c1', 'Fred', 664, 0, 10, 0, '', NULL, 5), " +
                    "('v2', 'Other', 'c2', 'Ana', 300, 0, 10, 0, '', NULL, 5)"
            )
            execSQL(
                "INSERT INTO channel (youtube_id, title, handle, avatar_url, subscriber_count, video_count, " +
                    "uploads_playlist_id, uploads_next_token, last_checked_at, fetched_at, back_catalog_at) VALUES " +
                    "('c1', 'Fred', '@fred', NULL, 1000, 2, 'UU1', NULL, 9, 5, 11)"
            )
            execSQL("INSERT INTO persona_channel (persona_id, channel_id, added_at) VALUES (1, 'c1', 6)")
            execSQL(
                "INSERT INTO video_relevance (persona_id, video_id, goal_hash, score, level, scored_at) VALUES " +
                    "(1, 'v1', 'abc', 85, 'BEGINNER', 12)"
            )
            execSQL("INSERT INTO watch_later (persona_id, video_id, added_at) VALUES (1, 'v1', 7)")
            execSQL(
                "INSERT INTO history (persona_id, video_id, last_watched_at, position_sec, duration_sec, is_watched, " +
                    "watched_at, completed_at) VALUES (1, 'v1', 8, 400, 664, 1, 8, 9)"
            )
            execSQL(
                "INSERT INTO pick_batch (id, persona_id, created_at, regions, goal_hash, phrases) VALUES " +
                    "(1, 1, 20, 'US', 'g', '[\"a\"]')"
            )
            execSQL(
                "INSERT INTO pick (batch_id, video_id, rank, page, reason, level, is_new_voice) VALUES " +
                    "(1, 'v2', 0, 0, 'Fits', 'BEGINNER', 1)"
            )
            execSQL(
                "INSERT INTO feedback (persona_id, video_id, channel_id, type, at) VALUES (1, 'v2', 'c2', 'UP', 21)"
            )
            execSQL("INSERT INTO hidden_channel (persona_id, channel_id, at) VALUES (1, 'c9', 22)")
            close()
        }
        helper.runMigrationsAndValidate(dbName, 7, true).apply {
            for (table in listOf("roadmap", "roadmap_stage", "roadmap_video")) {
                query("SELECT COUNT(*) FROM $table").use {
                    it.moveToFirst()
                    assertEquals(table, 0, it.getInt(0))
                }
            }
            close()
        }
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val database = Room.databaseBuilder(context, FocusTubeDatabase::class.java, dbName).build()
        try {
            assertEquals(listOf("Guitar", "General"), database.personaDao().observeActive().first().map { it.name })
            assertEquals(listOf("c1"), database.channelDao().followedIds(1))
            assertEquals(85, database.relevanceDao().observe(1).first().single().score)
            assertEquals(listOf("v1"), database.watchLaterDao().observeIds(1).first())
            assertEquals(9L, database.historyDao().get(1, "v1")?.completedAt)
            assertEquals(listOf("v2"), database.picksDao().observePicks(1).first().map { it.video.youtubeId })
            assertEquals("UP", database.feedbackDao().get(1, "v2")?.type)
            assertEquals(listOf("c9"), database.hiddenChannelDao().observeIds(1).first())

            val roadmaps = database.roadmapDao()
            val id = roadmaps.insert(
                RoadmapEntity(
                    personaId = 1,
                    topic = "Learn",
                    topicNormalized = "learn",
                    regions = "US",
                    createdAt = 1,
                    builtAt = 1
                )
            )
            roadmaps.insertStages(listOf(RoadmapStageEntity(id, 0, "BEGINNER", "Basics", doneAt = null)))
            roadmaps.insertVideos(listOf(RoadmapVideoEntity(id, "v1", 0, 0, "Fits", isNewVoice = true)))
            assertEquals(listOf("v1"), roadmaps.observeVideos(id).first().map { it.video.youtubeId })
            roadmaps.delete(id)
            assertEquals(emptyList<RoadmapStageEntity>(), roadmaps.stages(id))
        } finally {
            database.close()
            context.deleteDatabase(dbName)
        }
    }

    /**
     * The M6.1 -> M7 upgrade: a saved Classic search reopens as before (no goal hash, no New voice),
     * and roadmaps, picks, feedback, hidden channels, channels, Watch later and History survive.
     */
    @Test
    fun version7To8KeepsClassicSearchesAndEverythingElse() = runTest {
        helper.createDatabase(dbName, 7).apply {
            execSQL(
                "INSERT INTO persona (id, name, goal, regions, created_at, archived_at) VALUES " +
                    "(1, 'Guitar', 'Learn', 'US', 100, NULL), (2, 'General', NULL, 'US', 200, NULL)"
            )
            execSQL(
                "INSERT INTO video (youtube_id, title, channel_id, channel_title, duration_sec, published_at, " +
                    "view_count, is_short, description, thumbnail_url, fetched_at) VALUES " +
                    "('v1', 'Video', 'c1', 'Fred', 664, 0, 10, 0, '', NULL, 5), " +
                    "('v2', 'Other', 'c2', 'Ana', 300, 0, 10, 0, '', NULL, 5)"
            )
            execSQL(
                "INSERT INTO search_cache (id, persona_id, query, query_normalized, mode, regions, region_order, " +
                    "pages_loaded, page_tokens, created_at, last_used_at) VALUES " +
                    "(1, 2, 'Fingerstyle', 'fingerstyle', 'CLASSIC', 'US', 'US', 1, '{\"US\":\"t2\"}', 30, 31)"
            )
            execSQL(
                "INSERT INTO search_result (cache_id, video_id, rank, reason, level) VALUES (1, 'v1', 0, NULL, NULL), (1, 'v2', 1, NULL, NULL)"
            )
            execSQL(
                "INSERT INTO channel (youtube_id, title, handle, avatar_url, subscriber_count, video_count, " +
                    "uploads_playlist_id, uploads_next_token, last_checked_at, fetched_at, back_catalog_at) VALUES " +
                    "('c1', 'Fred', '@fred', NULL, 1000, 2, 'UU1', NULL, 9, 5, 11)"
            )
            execSQL("INSERT INTO persona_channel (persona_id, channel_id, added_at) VALUES (1, 'c1', 6)")
            execSQL("INSERT INTO watch_later (persona_id, video_id, added_at) VALUES (1, 'v1', 7)")
            execSQL(
                "INSERT INTO history (persona_id, video_id, last_watched_at, position_sec, duration_sec, is_watched, " +
                    "watched_at, completed_at) VALUES (1, 'v1', 8, 400, 664, 1, 8, NULL)"
            )
            execSQL(
                "INSERT INTO pick_batch (id, persona_id, created_at, regions, goal_hash, phrases) VALUES (1, 1, 20, 'US', 'g', '[]')"
            )
            execSQL(
                "INSERT INTO pick (batch_id, video_id, rank, page, reason, level, is_new_voice) VALUES (1, 'v2', 0, 0, 'r', NULL, 1)"
            )
            execSQL(
                "INSERT INTO feedback (persona_id, video_id, channel_id, type, at) VALUES (1, 'v2', 'c2', 'DOWN', 21)"
            )
            execSQL("INSERT INTO hidden_channel (persona_id, channel_id, at) VALUES (1, 'c9', 22)")
            execSQL(
                "INSERT INTO roadmap (id, persona_id, topic, topic_normalized, regions, created_at, built_at) VALUES " +
                    "(1, 1, 'Learn', 'learn', 'US', 1, 1)"
            )
            execSQL(
                "INSERT INTO roadmap_stage (roadmap_id, position, name, learn_line, done_at) VALUES (1, 0, 'BEGINNER', 'b', 4)"
            )
            execSQL(
                "INSERT INTO roadmap_video (roadmap_id, video_id, stage_position, rank, reason, is_new_voice) VALUES " +
                    "(1, 'v1', 0, 0, 'r', 0)"
            )
            close()
        }
        helper.runMigrationsAndValidate(dbName, 8, true).close()
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val database = Room.databaseBuilder(context, FocusTubeDatabase::class.java, dbName).build()
        try {
            val search = database.searchDao()
            val cache = search.getCache(2, "fingerstyle", "CLASSIC", "US", "en")!!
            assertEquals(null, cache.goalHash)
            assertEquals(1, cache.pagesLoaded)
            val results = search.observeResults(cache.id).first()
            assertEquals(listOf("v1", "v2"), results.map { it.video.youtubeId })
            assertEquals(listOf(false, false), results.map { it.isNewVoice })
            assertEquals(listOf("c1"), database.channelDao().followedIds(1))
            assertEquals(listOf("v1"), database.watchLaterDao().observeIds(1).first())
            assertEquals(true, database.historyDao().get(1, "v1")?.isWatched)
            assertEquals(listOf("v2"), database.picksDao().observePicks(1).first().map { it.video.youtubeId })
            assertEquals("DOWN", database.feedbackDao().get(1, "v2")?.type)
            assertEquals(listOf("c9"), database.hiddenChannelDao().observeIds(1).first())
            assertEquals(4L, database.roadmapDao().stages(1).single().doneAt)
            assertEquals(listOf("v1"), database.roadmapDao().observeVideos(1).first().map { it.video.youtubeId })
        } finally {
            database.close()
            context.deleteDatabase(dbName)
        }
    }

    @Test
    fun version8To9KeepsEveryRow_addsTheV11TablesEmpty_andMarksOldRowsAsBeforeV11() = runTest {
        val before = helper.createDatabase(dbName, 8).use { db ->
            db.execSQL(
                "INSERT INTO persona (id, name, goal, regions, created_at, archived_at) VALUES " +
                    "(1, 'Guitar', 'Learn', 'US', 100, NULL), (2, 'General', NULL, 'US', 200, NULL), (3, 'Data', NULL, 'US', 300, 400)"
            )
            db.execSQL(
                "INSERT INTO video (youtube_id, title, channel_id, channel_title, duration_sec, published_at, " +
                    "view_count, is_short, description, thumbnail_url, fetched_at) VALUES " +
                    "('v1', 'Video', 'c1', 'Fred', 664, 0, 10, 0, 'd', NULL, 5), " +
                    "('v2', 'Other', 'c2', 'Ana', 45, 0, 10, 1, '', 'https://i.ytimg.com/x.jpg', 5)"
            )
            db.execSQL(
                "INSERT INTO search_cache (id, persona_id, query, query_normalized, mode, regions, region_order, " +
                    "pages_loaded, page_tokens, created_at, last_used_at, goal_hash) VALUES " +
                    "(1, 2, 'Fingerstyle', 'fingerstyle', 'CLASSIC', 'US', 'US', 1, '{}', 30, 31, NULL), " +
                    "(2, 1, 'chords', 'chords', 'AI', 'US', 'US', 1, '{}', 32, 33, 'g')"
            )
            db.execSQL(
                "INSERT INTO search_result (cache_id, video_id, rank, reason, level, is_new_voice) VALUES " +
                    "(1, 'v1', 0, NULL, NULL, 0), (2, 'v2', 0, 'Fits', 'BEGINNER', 1)"
            )
            db.execSQL("INSERT INTO quota_log (pacific_date, units_used) VALUES ('2026-12-13', 408)")
            db.execSQL(
                "INSERT INTO channel (youtube_id, title, handle, avatar_url, subscriber_count, video_count, " +
                    "uploads_playlist_id, uploads_next_token, last_checked_at, fetched_at, back_catalog_at) VALUES " +
                    "('c1', 'Fred', '@fred', NULL, 1000, 2, 'UU1', NULL, 9, 5, 11)"
            )
            db.execSQL("INSERT INTO persona_channel (persona_id, channel_id, added_at) VALUES (1, 'c1', 6)")
            db.execSQL("INSERT INTO channel_upload (channel_id, video_id, published_at) VALUES ('c1', 'v1', 1)")
            db.execSQL(
                "INSERT INTO channel_search (query_normalized, channel_ids, created_at) VALUES ('fred', 'c1', 2)"
            )
            db.execSQL(
                "INSERT INTO video_relevance (persona_id, video_id, goal_hash, score, level, scored_at) VALUES (1, 'v1', 'g', 80, NULL, 3)"
            )
            db.execSQL("INSERT INTO watch_later (persona_id, video_id, added_at) VALUES (1, 'v1', 7)")
            db.execSQL(
                "INSERT INTO history (persona_id, video_id, last_watched_at, position_sec, duration_sec, is_watched, " +
                    "watched_at, completed_at) VALUES (1, 'v1', 8, 400, 664, 1, 8, 9)"
            )
            db.execSQL(
                "INSERT INTO pick_batch (id, persona_id, created_at, regions, goal_hash, phrases) VALUES (1, 1, 20, 'US', 'g', '[]')"
            )
            db.execSQL(
                "INSERT INTO pick (batch_id, video_id, rank, page, reason, level, is_new_voice) VALUES (1, 'v2', 0, 0, 'r', 'ADVANCED', 1)"
            )
            db.execSQL(
                "INSERT INTO feedback (persona_id, video_id, channel_id, type, at) VALUES (1, 'v2', 'c2', 'UP', 21)"
            )
            db.execSQL("INSERT INTO hidden_channel (persona_id, channel_id, at) VALUES (1, 'c9', 22)")
            db.execSQL(
                "INSERT INTO roadmap (id, persona_id, topic, topic_normalized, regions, created_at, built_at) VALUES " +
                    "(1, 1, 'Learn', 'learn', 'US', 1, 1)"
            )
            db.execSQL(
                "INSERT INTO roadmap_stage (roadmap_id, position, name, learn_line, done_at) VALUES (1, 0, 'BEGINNER', 'b', 4)"
            )
            db.execSQL(
                "INSERT INTO roadmap_video (roadmap_id, video_id, stage_position, rank, reason, is_new_voice) VALUES " +
                    "(1, 'v1', 0, 0, 'r', 0)"
            )
            V8_TABLES.associateWith { db.count(it) }
        }

        helper.runMigrationsAndValidate(dbName, 9, true).use { db ->
            assertEquals(before, V8_TABLES.associateWith { db.count(it) })
            assertTrue(before.values.all { it > 0 })
            listOf("video_caption", "content_score", "video_summary").forEach { assertEquals(it, 0, db.count(it)) }
            listOf("pick_batch", "roadmap", "search_cache").forEach {
                assertEquals(it, listOf("en"), db.strings("SELECT DISTINCT languages FROM $it"))
            }
            listOf("pick", "roadmap_video", "search_result").forEach {
                // Null: saved before v1.1, so no "Ranked by title" note and no language tag.
                assertEquals(it, 0, db.count(it, "lang IS NOT NULL OR content_checked IS NOT NULL"))
            }
            assertEquals(0, db.count("video", "audio_language IS NOT NULL"))
            // The search key now includes the languages: the same search in other languages is a new row.
            db.execSQL(
                "INSERT INTO search_cache (persona_id, query, query_normalized, mode, regions, region_order, " +
                    "pages_loaded, page_tokens, created_at, last_used_at, languages) VALUES " +
                    "(1, 'chords', 'chords', 'AI', 'US', 'US', 1, '{}', 40, 40, 'en,hi,ur')"
            )
            assertThrows(SQLiteConstraintException::class.java) {
                db.execSQL(
                    "INSERT INTO search_cache (persona_id, query, query_normalized, mode, regions, region_order, " +
                        "pages_loaded, page_tokens, created_at, last_used_at) VALUES " +
                        "(1, 'chords', 'chords', 'AI', 'US', 'US', 1, '{}', 41, 41)"
                )
            }
        }

        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val database = Room.databaseBuilder(context, FocusTubeDatabase::class.java, dbName).build()
        try {
            assertEquals(listOf("Guitar", "General"), database.personaDao().observeActive().first().map { it.name })
            assertEquals(listOf("Data"), database.personaDao().observeArchived().first().map { it.name })
            assertEquals(listOf("v1"), database.watchLaterDao().observeIds(1).first())
            assertEquals(9L, database.historyDao().get(1, "v1")?.completedAt)
            assertEquals(listOf("v2"), database.picksDao().observePicks(1).first().map { it.video.youtubeId })
            assertEquals(listOf("v1"), database.roadmapDao().observeVideos(1).first().map { it.video.youtubeId })
            assertEquals(null, database.captionDao().get("v1"))
        } finally {
            database.close()
            context.deleteDatabase(dbName)
        }
    }

    private fun SupportSQLiteDatabase.count(table: String, where: String = "1"): Int =
        query("SELECT COUNT(*) FROM `$table` WHERE $where").use {
            it.moveToFirst()
            it.getInt(0)
        }

    private fun SupportSQLiteDatabase.strings(sql: String): List<String> = query(sql).use { c ->
        buildList { while (c.moveToNext()) add(c.getString(0)) }
    }

    private companion object {
        /** Every table of version 8. */
        val V8_TABLES = listOf(
            "persona", "video", "search_cache", "search_result", "quota_log", "watch_later", "history", "channel",
            "persona_channel", "channel_upload", "channel_search", "video_relevance", "pick_batch", "pick", "feedback",
            "hidden_channel", "roadmap", "roadmap_stage", "roadmap_video"
        )
    }
}
