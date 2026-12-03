package dev.aladins.focustube.testing

import dev.aladins.focustube.data.local.dao.PersonaDao
import dev.aladins.focustube.data.local.entity.PersonaEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

/** In-memory PersonaDao with the same ordering as the SQL queries. */
class FakePersonaDao : PersonaDao {
    val rows = MutableStateFlow(emptyList<PersonaEntity>())
    private var nextId = 1L

    override fun observeActive(): Flow<List<PersonaEntity>> = rows.map { list ->
        list.filter { it.archivedAt == null }.sortedWith(compareBy({ it.createdAt }, { it.id }))
    }

    override fun observeArchived(): Flow<List<PersonaEntity>> = rows.map { list ->
        list.filter {
            it.archivedAt != null
        }.sortedWith(compareByDescending<PersonaEntity> { it.archivedAt }.thenByDescending { it.id })
    }

    override fun observe(id: Long): Flow<PersonaEntity?> = rows.map { list -> list.firstOrNull { it.id == id } }

    override suspend fun insert(persona: PersonaEntity): Long {
        val id = nextId++
        rows.update { it + persona.copy(id = id) }
        return id
    }

    override suspend fun updateDetails(id: Long, name: String, goal: String?) {
        rows.update { list -> list.map { if (it.id == id) it.copy(name = name, goal = goal) else it } }
    }

    override suspend fun updateRegions(id: Long, regions: String) {
        rows.update { list -> list.map { if (it.id == id) it.copy(regions = regions) else it } }
    }

    override suspend fun setArchivedAt(id: Long, archivedAt: Long?) {
        rows.update { list -> list.map { if (it.id == id) it.copy(archivedAt = archivedAt) else it } }
    }

    override suspend fun delete(id: Long) = rows.update { list -> list.filterNot { it.id == id } }
}
