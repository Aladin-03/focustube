package dev.aladins.focustube.data.repository

import java.io.File
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Every table with a `persona_id` column in the newest schema must be in the persona delete's list,
 * so a table added later fails here until the delete handles it.
 */
class PersonaTablesGuardTest {
    @Test
    fun everyPersonaTableIsDeletedWithThePersona() {
        val dir = File("schemas/dev.aladins.focustube.data.local.database.FocusTubeDatabase")
        val newest = dir.listFiles { f -> f.name.endsWith(".json") }!!.maxBy { it.nameWithoutExtension.toInt() }
        val entities = Json.parseToJsonElement(newest.readText()).jsonObject.getValue("database").jsonObject
            .getValue("entities").jsonArray.map { it.jsonObject }
        val withPersona = entities.filter { entity ->
            entity.getValue("fields").jsonArray.any {
                it.jsonObject.getValue("columnName").jsonPrimitive.content ==
                    "persona_id"
            }
        }.map { it.getValue("tableName").jsonPrimitive.content }.toSet()
        assertEquals(withPersona, DefaultPersonaRepository.DELETE_ORDER.toSet())
        assertEquals(10, withPersona.size)
    }
}
