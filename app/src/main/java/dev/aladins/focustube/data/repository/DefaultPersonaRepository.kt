package dev.aladins.focustube.data.repository

import dev.aladins.focustube.data.local.dao.PersonaDao
import dev.aladins.focustube.data.local.database.TransactionRunner
import dev.aladins.focustube.data.local.entity.PersonaEntity
import dev.aladins.focustube.data.mapper.toDomain
import dev.aladins.focustube.data.mapper.toStoredRegions
import dev.aladins.focustube.data.settings.AppPreferences
import dev.aladins.focustube.domain.model.ContentLanguages
import dev.aladins.focustube.domain.model.LanguageView
import dev.aladins.focustube.domain.model.Persona
import dev.aladins.focustube.domain.model.Region
import dev.aladins.focustube.domain.repository.PersonaRepository
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Clock
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/** [PersonaRepository] backed by Room (personas) and [AppPreferences] (current persona). */
@Singleton
class DefaultPersonaRepository @Inject constructor(
    private val dao: PersonaDao,
    private val preferences: AppPreferences,
    private val clock: Clock,
    private val transaction: TransactionRunner,
    private val rows: PersonaRowDaos
) : PersonaRepository {
    /** One delete-by-persona step per table in [DELETE_ORDER]. */
    private val deleteSteps: Map<String, suspend (Long) -> Unit> = mapOf(
        "search_cache" to rows.search::deleteForPersona,
        "pick_batch" to rows.picks::deleteForPersona,
        "roadmap" to rows.roadmaps::deleteForPersona,
        "persona_channel" to rows.channels::deleteForPersona,
        "video_relevance" to rows.relevance::deleteForPersona,
        "feedback" to rows.feedback::deleteForPersona,
        "hidden_channel" to rows.hiddenChannels::deleteForPersona,
        "watch_later" to rows.watchLater::deleteForPersona,
        "history" to rows.history::clear,
        "content_score" to rows.contentScores::deleteForPersona
    )

    init {
        check(deleteSteps.keys == DELETE_ORDER.toSet()) { "Every persona table needs a delete step" }
    }

    override fun observeActive(): Flow<List<Persona>> = dao.observeActive().map { rows -> rows.map { it.toDomain() } }

    override fun observeArchived(): Flow<List<Persona>> = dao.observeArchived().map { rows ->
        rows.map { it.toDomain() }
    }

    override fun observe(id: Long): Flow<Persona?> = dao.observe(id).map { it?.toDomain() }

    override fun observeCurrent(): Flow<Persona?> = combine(preferences.currentPersonaId, observeActive()) {
            savedId,
            active
        ->
        active.firstOrNull { it.id == savedId } ?: active.firstOrNull()
    }.distinctUntilChanged()

    override suspend fun create(name: String, goal: String?, regions: List<Region>): Long = dao.insert(
        PersonaEntity(
            name = name,
            goal = goal,
            regions = regions.toStoredRegions(),
            createdAt = clock.now().toEpochMilliseconds()
        )
    )

    override suspend fun update(id: Long, name: String, goal: String?) = dao.updateDetails(id, name, goal)

    override suspend fun setRegions(id: Long, regions: List<Region>) {
        require(regions.isNotEmpty()) { "A persona needs at least one region" }
        dao.updateRegions(id, regions.toStoredRegions())
    }

    override fun observeLanguages(id: Long, view: LanguageView): Flow<ContentLanguages> =
        preferences.contentLanguages(id, view).map(ContentLanguages::fromStored).distinctUntilChanged()

    override suspend fun setLanguages(id: Long, view: LanguageView, languages: ContentLanguages) =
        preferences.setContentLanguages(id, view, languages.stored)

    override suspend fun archive(id: Long) = dao.setArchivedAt(id, clock.now().toEpochMilliseconds())

    override suspend fun restore(id: Long) = dao.setArchivedAt(id, null)

    override suspend fun setCurrent(id: Long) = preferences.setCurrentPersonaId(id)

    override suspend fun delete(id: Long) {
        val roadmapIds = transaction {
            val roadmapIds = rows.roadmaps.roadmapIds(id)
            DELETE_ORDER.forEach { table -> deleteSteps.getValue(table)(id) }
            // Last: fails (and rolls everything back) if any table still holds the persona's rows.
            dao.delete(id)
            roadmapIds
        }
        preferences.clearPersona(id, roadmapIds)
    }

    companion object {
        /**
         * Every table with a `persona_id` column, in the order the persona delete empties them (the
         * persona row goes after). Children go with their parents: `search_result`, `pick`,
         * `roadmap_stage` and `roadmap_video` cascade. A test checks this against the schema.
         */
        val DELETE_ORDER = listOf(
            "search_cache",
            "pick_batch",
            "roadmap",
            "persona_channel",
            "video_relevance",
            "feedback",
            "hidden_channel",
            "watch_later",
            "history",
            "content_score"
        )
    }
}
