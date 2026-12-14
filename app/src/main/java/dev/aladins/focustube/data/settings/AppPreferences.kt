package dev.aladins.focustube.data.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import dev.aladins.focustube.domain.model.LanguageView
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

/**
 * Small, non-secret app preferences in a plain DataStore. (Secrets such as the YouTube and OpenAI
 * keys go in the encrypted SettingsStore instead.)
 */
@Singleton
class AppPreferences @Inject constructor(private val dataStore: DataStore<Preferences>) {
    /** Id of the persona the user last chose, or null if none was chosen yet. */
    val currentPersonaId: Flow<Long?> = dataStore.data.map { it[CURRENT_PERSONA_ID] }

    suspend fun setCurrentPersonaId(id: Long) {
        dataStore.edit { it[CURRENT_PERSONA_ID] = id }
    }

    /** Whether the keys welcome (22) was closed or passed. It shows once, only before the first persona. */
    val keysIntroSeen: Flow<Boolean> = dataStore.data.map { it[KEYS_INTRO_SEEN] == true }

    suspend fun setKeysIntroSeen() {
        dataStore.edit { it[KEYS_INTRO_SEEN] = true }
    }

    /**
     * Debug builds only: the developer YouTube key is switched off (set when the YouTube key is
     * removed in Settings, so the no-key screens can be seen; cleared by DebugKeysReceiver).
     */
    val devKeyOff: Flow<Boolean> = dataStore.data.map { it[DEV_KEY_OFF] == true }

    suspend fun setDevKeyOff(off: Boolean) {
        dataStore.edit { it[DEV_KEY_OFF] = off }
    }

    /** Default regions as stored ("US,GB,DE"), or null if never changed. */
    val defaultRegions: Flow<String?> = dataStore.data.map { it[DEFAULT_REGIONS] }

    suspend fun setDefaultRegions(stored: String) {
        dataStore.edit { it[DEFAULT_REGIONS] = stored }
    }

    /** When stale Watch later / History details were last refreshed (epoch ms), or null. */
    val libraryRefreshedAt: Flow<Long?> = dataStore.data.map { it[LIBRARY_REFRESHED_AT] }

    suspend fun setLibraryRefreshedAt(epochMillis: Long) {
        dataStore.edit { it[LIBRARY_REFRESHED_AT] = epochMillis }
    }

    /** Whether the player's Chapters card is collapsed (app-wide, v1.1). */
    val chaptersCollapsed: Flow<Boolean> = dataStore.data.map { it[CHAPTERS_COLLAPSED] ?: false }

    suspend fun setChaptersCollapsed(collapsed: Boolean) {
        dataStore.edit { it[CHAPTERS_COLLAPSED] = collapsed }
    }

    /** Keys of the Channels feed sections the persona collapsed. */
    fun collapsedSections(personaId: Long): Flow<Set<String>> =
        dataStore.data.map { it[collapsedKey(personaId)].orEmpty() }

    /**
     * How many pages of For you batch [batchId] the persona opened with "Show more" (1 at first).
     * Stored as "batchId:pages", so a new batch starts again at 1.
     */
    fun picksPagesShown(personaId: Long, batchId: Long): Flow<Int> = dataStore.data.map { prefs ->
        val (storedBatch, pages) = prefs[picksPagesKey(personaId)]?.split(':')?.takeIf { it.size == 2 } ?: return@map 1
        if (storedBatch.toLongOrNull() == batchId) pages.toIntOrNull()?.coerceAtLeast(1) ?: 1 else 1
    }

    suspend fun setPicksPagesShown(personaId: Long, batchId: Long, pages: Int) {
        dataStore.edit { it[picksPagesKey(personaId)] = "$batchId:$pages" }
    }

    /** Where the next For you Refresh starts in the persona's region list (regions take turns). */
    suspend fun picksRegionStart(personaId: Long): Int = dataStore.data.first()[picksRegionStartKey(personaId)] ?: 0

    suspend fun setPicksRegionStart(personaId: Long, start: Int) {
        dataStore.edit { it[picksRegionStartKey(personaId)] = start }
    }

    /** The Search mode (AI / Classic) the persona used last; null at first. */
    fun searchMode(personaId: Long): Flow<String?> = dataStore.data.map { it[searchModeKey(personaId)] }

    suspend fun setSearchMode(personaId: Long, mode: String) {
        dataStore.edit { it[searchModeKey(personaId)] = mode }
    }

    /** Where the persona's next AI search starts in its regions (regions take turns). */
    suspend fun searchRegionStart(personaId: Long): Int = dataStore.data.first()[searchRegionStartKey(personaId)] ?: 0

    suspend fun setSearchRegionStart(personaId: Long, start: Int) {
        dataStore.edit { it[searchRegionStartKey(personaId)] = start }
    }

    /** The Picks view (For you / Roadmap) the persona had open last; null at first. */
    fun picksView(personaId: Long): Flow<String?> = dataStore.data.map { it[picksViewKey(personaId)] }

    suspend fun setPicksView(personaId: Long, view: String) {
        dataStore.edit { it[picksViewKey(personaId)] = view }
    }

    /** Names of the stages collapsed on roadmap [roadmapId]. */
    fun roadmapCollapsed(roadmapId: Long): Flow<Set<String>> =
        dataStore.data.map { it[roadmapCollapsedKey(roadmapId)].orEmpty() }

    suspend fun setRoadmapStageCollapsed(roadmapId: Long, stage: String, collapsed: Boolean) {
        dataStore.edit { prefs ->
            val now = prefs[roadmapCollapsedKey(roadmapId)].orEmpty()
            prefs[roadmapCollapsedKey(roadmapId)] = if (collapsed) now + stage else now - stage
        }
    }

    /** Where roadmap [roadmapId]'s next build starts in its regions (regions take turns). */
    suspend fun roadmapRegionStart(roadmapId: Long): Int = dataStore.data.first()[roadmapRegionStartKey(roadmapId)] ?: 0

    suspend fun setRoadmapRegionStart(roadmapId: Long, start: Int) {
        dataStore.edit { it[roadmapRegionStartKey(roadmapId)] = start }
    }

    /**
     * The content languages the persona last chose in [view] (sorted codes, "en,hi,ur"); null at
     * first (English). Remembered per persona and per view (v1.1).
     */
    fun contentLanguages(personaId: Long, view: LanguageView): Flow<String?> =
        dataStore.data.map { it[languagesKey(personaId, view)] }

    suspend fun setContentLanguages(personaId: Long, view: LanguageView, codes: String) {
        dataStore.edit { it[languagesKey(personaId, view)] = codes }
    }

    /**
     * The caption block (v1.1, app-wide, not per persona): blocked since (epoch ms) and the last
     * failed probe (epoch ms, null: none yet); null when captions aren't blocked.
     */
    suspend fun captionBlock(): Pair<Long, Long?>? {
        val prefs = dataStore.data.first()
        val since = prefs[CAPTION_BLOCK_SINCE] ?: return null
        return since to prefs[CAPTION_BLOCK_LAST_PROBE]
    }

    /** Saves the caption block; a null [since] clears it. */
    suspend fun setCaptionBlock(since: Long?, lastProbe: Long?) {
        dataStore.edit {
            if (since == null) it.remove(CAPTION_BLOCK_SINCE) else it[CAPTION_BLOCK_SINCE] = since
            if (since == null ||
                lastProbe == null
            ) {
                it.remove(CAPTION_BLOCK_LAST_PROBE)
            } else {
                it[CAPTION_BLOCK_LAST_PROBE] = lastProbe
            }
        }
    }

    /**
     * Forgets everything kept for a deleted persona: its 9 keys and, through [clearRoadmap], the 2
     * keys of each of its roadmaps. A new per-persona key must be added here.
     */
    suspend fun clearPersona(personaId: Long, roadmapIds: List<Long>) {
        dataStore.edit {
            it.remove(collapsedKey(personaId))
            it.remove(picksPagesKey(personaId))
            it.remove(picksRegionStartKey(personaId))
            it.remove(picksViewKey(personaId))
            it.remove(searchModeKey(personaId))
            it.remove(searchRegionStartKey(personaId))
            LanguageView.entries.forEach { view -> it.remove(languagesKey(personaId, view)) }
        }
        roadmapIds.forEach { clearRoadmap(it) }
    }

    /** Forgets what was remembered for a deleted roadmap. */
    suspend fun clearRoadmap(roadmapId: Long) {
        dataStore.edit {
            it.remove(roadmapCollapsedKey(roadmapId))
            it.remove(roadmapRegionStartKey(roadmapId))
        }
    }

    suspend fun setSectionCollapsed(personaId: Long, key: String, collapsed: Boolean) {
        dataStore.edit { prefs ->
            val now = prefs[collapsedKey(personaId)].orEmpty()
            prefs[collapsedKey(personaId)] = if (collapsed) now + key else now - key
        }
    }

    private companion object {
        fun collapsedKey(personaId: Long) = stringSetPreferencesKey("collapsed_sections_$personaId")

        fun picksPagesKey(personaId: Long) = stringPreferencesKey("picks_pages_$personaId")

        fun picksRegionStartKey(personaId: Long) = intPreferencesKey("picks_region_start_$personaId")

        fun picksViewKey(personaId: Long) = stringPreferencesKey("picks_view_$personaId")

        fun searchModeKey(personaId: Long) = stringPreferencesKey("search_mode_$personaId")

        fun searchRegionStartKey(personaId: Long) = intPreferencesKey("search_region_start_$personaId")

        fun languagesKey(personaId: Long, view: LanguageView) =
            stringPreferencesKey("${view.keyPrefix}_langs_$personaId")

        fun roadmapCollapsedKey(roadmapId: Long) = stringSetPreferencesKey("roadmap_collapsed_$roadmapId")

        fun roadmapRegionStartKey(roadmapId: Long) = intPreferencesKey("roadmap_region_start_$roadmapId")

        val CURRENT_PERSONA_ID = longPreferencesKey("current_persona_id")
        val DEFAULT_REGIONS = stringPreferencesKey("default_regions")
        val LIBRARY_REFRESHED_AT = longPreferencesKey("library_refreshed_at")
        val KEYS_INTRO_SEEN = booleanPreferencesKey("keys_intro_seen")
        val DEV_KEY_OFF = booleanPreferencesKey("dev_key_off")
        val CHAPTERS_COLLAPSED = booleanPreferencesKey("chapters_collapsed")
        val CAPTION_BLOCK_SINCE = longPreferencesKey("caption_block_since")
        val CAPTION_BLOCK_LAST_PROBE = longPreferencesKey("caption_block_last_probe")
    }
}

/** The key prefix of a view's remembered language choice. */
private val LanguageView.keyPrefix: String
    get() = when (this) {
        LanguageView.Picks -> "picks"
        LanguageView.Roadmap -> "roadmap"
        LanguageView.Search -> "search"
    }
