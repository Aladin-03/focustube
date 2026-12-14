package dev.aladins.focustube.domain.repository

import dev.aladins.focustube.domain.model.ContentLanguages
import dev.aladins.focustube.domain.model.LanguageView
import dev.aladins.focustube.domain.model.Persona
import dev.aladins.focustube.domain.model.Region
import kotlinx.coroutines.flow.Flow

/** Personas and which one is current. Nothing here ever deletes a persona. */
interface PersonaRepository {
    /** Active personas, in creation order. */
    fun observeActive(): Flow<List<Persona>>

    /** Archived personas, most recently archived first. */
    fun observeArchived(): Flow<List<Persona>>

    /** One persona, active or archived; null if there is no such id. */
    fun observe(id: Long): Flow<Persona?>

    /**
     * The current persona. If the saved choice is missing or archived, this is the oldest active
     * persona. Null only when there are no active personas (first launch).
     */
    fun observeCurrent(): Flow<Persona?>

    /** Saves a new active persona and returns its id. Inputs must already be validated. */
    suspend fun create(name: String, goal: String?, regions: List<Region>): Long

    /** Changes name and goal. Inputs must already be validated. */
    suspend fun update(id: Long, name: String, goal: String?)

    /** Replaces the persona's regions (at least one, in the user's order). */
    suspend fun setRegions(id: Long, regions: List<Region>)

    /** The content languages the persona last chose in [view] (v1.1); English at first. */
    fun observeLanguages(id: Long, view: LanguageView): Flow<ContentLanguages>

    suspend fun setLanguages(id: Long, view: LanguageView, languages: ContentLanguages)

    suspend fun archive(id: Long)

    suspend fun restore(id: Long)

    /**
     * Deletes the persona and every row that carries its id in one transaction (all or nothing),
     * then its preference keys. Callers check it is archived ([dev.aladins.focustube.domain.usecase.DeletePersonaUseCase]).
     */
    suspend fun delete(id: Long)

    /** Remembers [id] as the current persona across restarts. */
    suspend fun setCurrent(id: Long)
}
