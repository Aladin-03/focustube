package dev.aladins.focustube.data.local

import android.database.sqlite.SQLiteConstraintException
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.aladins.focustube.data.local.database.FocusTubeDatabase
import dev.aladins.focustube.data.local.database.RoomTransactionRunner
import dev.aladins.focustube.data.repository.DefaultPersonaRepository
import dev.aladins.focustube.data.repository.PersonaRowDaos
import dev.aladins.focustube.data.settings.AppPreferences
import java.io.File
import java.util.UUID
import kotlin.time.Clock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** The persona delete on a real Room database: one transaction, every persona table, shared data kept. */
@RunWith(AndroidJUnit4::class)
class PersonaDeleteDatabaseTest {
    private lateinit var db: FocusTubeDatabase
    private lateinit var repository: DefaultPersonaRepository
    private val context = ApplicationProvider.getApplicationContext<android.content.Context>()

    // Named like the Hilt tests' files, so TestPrefsCleaner also removes it if a run stops early.
    private val prefsFile = File(context.cacheDir, "test-prefs-${UUID.randomUUID()}.preferences_pb")
    private val prefsScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val sql: SupportSQLiteDatabase get() = db.openHelper.writableDatabase

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(context, FocusTubeDatabase::class.java).build()
        repository = DefaultPersonaRepository(
            db.personaDao(),
            AppPreferences(PreferenceDataStoreFactory.create(scope = prefsScope) { prefsFile }),
            Clock.System,
            RoomTransactionRunner(db),
            PersonaRowDaos(
                db.searchDao(),
                db.picksDao(),
                db.roadmapDao(),
                db.channelDao(),
                db.relevanceDao(),
                db.feedbackDao(),
                db.hiddenChannelDao(),
                db.watchLaterDao(),
                db.historyDao(),
                db.contentScoreDao()
            )
        )
        sql.execSQL(
            "INSERT INTO channel (youtube_id, title, uploads_playlist_id, fetched_at) VALUES " +
                "('UC_shared', 'Shared', 'UU_shared', 1), ('UC_x', 'X', 'UU_x', 1)"
        )
        sql.execSQL(
            "INSERT INTO video (youtube_id, title, channel_id, channel_title, duration_sec, published_at, is_short, " +
                "description, fetched_at) VALUES ('v_shared', 'S', 'UC_shared', 'Shared', 600, 1, 0, '', 1), " +
                "('v1', 'A', 'UC_x', 'X', 600, 1, 0, '', 1), ('v2', 'B', 'UC_x', 'X', 600, 1, 0, '', 1)"
        )
        sql.execSQL(
            "INSERT INTO channel_upload (channel_id, video_id, published_at) VALUES ('UC_shared', 'v_shared', 1)"
        )
        persona(1, archived = false)
        persona(2, archived = true)
    }

    @After
    fun tearDown() {
        db.close()
        prefsScope.cancel()
        prefsFile.delete()
    }

    /** Persona [id] with one row in every persona table (ids derived from [id]) and the shared channel. */
    private fun persona(id: Long, archived: Boolean) {
        val v = "v$id"
        val r = id * 10
        sql.execSQL(
            "INSERT INTO persona (id, name, goal, regions, created_at, archived_at) VALUES " +
                "($id, 'P$id', 'Learn', 'US', $id, ${if (archived) 5 else "NULL"})"
        )
        sql.execSQL("INSERT INTO persona_channel (persona_id, channel_id, added_at) VALUES ($id, 'UC_shared', 1)")
        sql.execSQL(
            "INSERT INTO video_relevance (persona_id, video_id, goal_hash, score, scored_at) VALUES ($id, '$v', 'h', 7, 1)"
        )
        sql.execSQL(
            "INSERT INTO search_cache (id, persona_id, query, query_normalized, mode, regions, region_order, " +
                "pages_loaded, page_tokens, created_at, last_used_at) VALUES ($r, $id, 'q', 'q', 'AI', 'US', 'US', 1, '{}', 1, 1)"
        )
        sql.execSQL("INSERT INTO search_result (cache_id, video_id, rank, is_new_voice) VALUES ($r, 'v_shared', 0, 0)")
        sql.execSQL(
            "INSERT INTO pick_batch (id, persona_id, created_at, regions, goal_hash, phrases) VALUES ($r, $id, 1, 'US', 'h', '[]')"
        )
        sql.execSQL(
            "INSERT INTO pick (batch_id, video_id, rank, page, reason, is_new_voice) VALUES ($r, 'v_shared', 0, 0, 'r', 0)"
        )
        sql.execSQL(
            "INSERT INTO feedback (persona_id, video_id, channel_id, type, at) VALUES ($id, '$v', 'UC_x', 'DOWN', 1)"
        )
        sql.execSQL("INSERT INTO hidden_channel (persona_id, channel_id, at) VALUES ($id, 'UC_x', 1)")
        sql.execSQL(
            "INSERT INTO roadmap (id, persona_id, topic, topic_normalized, regions, created_at, built_at) " +
                "VALUES ($r, $id, 't', 't', 'US', 1, 1)"
        )
        sql.execSQL(
            "INSERT INTO roadmap_stage (roadmap_id, position, name, learn_line) VALUES ($r, 0, 'BEGINNER', 'l')"
        )
        sql.execSQL(
            "INSERT INTO roadmap_video (roadmap_id, video_id, stage_position, rank, reason, is_new_voice) " +
                "VALUES ($r, 'v_shared', 0, 0, 'r', 0)"
        )
        sql.execSQL("INSERT INTO watch_later (persona_id, video_id, added_at) VALUES ($id, 'v_shared', 1)")
        sql.execSQL(
            "INSERT INTO history (persona_id, video_id, last_watched_at, position_sec, duration_sec, is_watched) " +
                "VALUES ($id, 'v_shared', 1, 10, 600, 0)"
        )
        sql.execSQL(
            "INSERT INTO content_score (persona_id, video_id, context_hash, fit, delivers, reason, languages, " +
                "scored_at) " +
                "VALUES ($id, 'v_shared', 'h', 80, 90, 'r', 'en', 1)"
        )
    }

    private fun count(query: String): Int = sql.query(query).use {
        it.moveToFirst()
        it.getInt(0)
    }

    /** Every table that has a `persona_id` column, read from the database itself. */
    private fun personaTables(): List<String> {
        val tables = sql.query("SELECT name FROM sqlite_master WHERE type = 'table'").use { c ->
            buildList { while (c.moveToNext()) add(c.getString(0)) }
        }
        return tables.filter { table ->
            sql.query("PRAGMA table_info(`$table`)").use { c ->
                var has = false
                while (c.moveToNext()) if (c.getString(c.getColumnIndexOrThrow("name")) == "persona_id") has = true
                has
            }
        }
    }

    /** Rows per table for persona [id], including the children that hang off its parents. */
    private fun rowsOf(id: Long): Map<String, Int> = personaTables().associateWith {
        count("SELECT COUNT(*) FROM `$it` WHERE persona_id = $id")
    } + mapOf(
        "persona" to count("SELECT COUNT(*) FROM persona WHERE id = $id"),
        "search_result" to
            count(
                "SELECT COUNT(*) FROM search_result WHERE cache_id IN (SELECT id FROM search_cache WHERE persona_id = $id)"
            ),
        "pick" to
            count("SELECT COUNT(*) FROM pick WHERE batch_id IN (SELECT id FROM pick_batch WHERE persona_id = $id)"),
        "roadmap_stage" to
            count(
                "SELECT COUNT(*) FROM roadmap_stage WHERE roadmap_id IN (SELECT id FROM roadmap WHERE persona_id = $id)"
            ),
        "roadmap_video" to
            count(
                "SELECT COUNT(*) FROM roadmap_video WHERE roadmap_id IN (SELECT id FROM roadmap WHERE persona_id = $id)"
            )
    )

    @Test
    fun deletesEveryPersonaRow_noOrphans_otherPersonaAndSharedDataUntouched() = runTest {
        assertEquals(10, personaTables().size)
        val other = rowsOf(1)
        assertTrue(rowsOf(2).values.all { it == 1 })

        repository.delete(2)

        assertTrue(rowsOf(2).toString(), rowsOf(2).values.all { it == 0 })
        assertEquals(other, rowsOf(1))
        // No orphans anywhere (the cascades ran).
        assertEquals(0, count("SELECT COUNT(*) FROM search_result WHERE cache_id NOT IN (SELECT id FROM search_cache)"))
        assertEquals(0, count("SELECT COUNT(*) FROM pick WHERE batch_id NOT IN (SELECT id FROM pick_batch)"))
        assertEquals(0, count("SELECT COUNT(*) FROM roadmap_stage WHERE roadmap_id NOT IN (SELECT id FROM roadmap)"))
        assertEquals(0, count("SELECT COUNT(*) FROM roadmap_video WHERE roadmap_id NOT IN (SELECT id FROM roadmap)"))
        // Shared YouTube data another persona uses stays (and so does what nobody uses, for removeStale).
        assertEquals(3, count("SELECT COUNT(*) FROM video"))
        assertEquals(2, count("SELECT COUNT(*) FROM channel"))
        assertEquals(1, count("SELECT COUNT(*) FROM channel_upload"))
        assertEquals(1, count("SELECT COUNT(*) FROM persona_channel WHERE channel_id = 'UC_shared'"))
    }

    @Test
    fun aFailurePartWayLeavesEverythingInPlace() = runTest {
        // A table the delete doesn't know about, holding a row for persona 2: the persona row can't go.
        sql.execSQL("CREATE TABLE extra_test (persona_id INTEGER NOT NULL REFERENCES persona(id))")
        sql.execSQL("INSERT INTO extra_test (persona_id) VALUES (2)")
        val before = rowsOf(2)
        try {
            repository.delete(2)
            fail("the delete should have failed")
        } catch (_: SQLiteConstraintException) {
            // Expected: the foreign key refuses the persona delete and the transaction rolls back.
        }
        assertEquals(before, rowsOf(2))
        assertTrue(rowsOf(2).values.all { it == 1 })
    }
}
