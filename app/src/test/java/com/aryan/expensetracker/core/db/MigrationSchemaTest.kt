package com.aryan.expensetracker.core.db

import java.io.File
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

private const val DATABASE_SCHEMA_NAME: String = "com.aryan.expensetracker.core.db.AppDatabase"
private const val TABLE_PLACEHOLDER: String = "\${TABLE_NAME}"
private const val ADD_COLUMN_PREFIX: String = "ALTER TABLE `transactions` ADD COLUMN "

// tried in order so the test runs from the module directory (gradle) or the project root (ide)
private val SCHEMA_DIRS = listOf("schemas/$DATABASE_SCHEMA_NAME", "app/schemas/$DATABASE_SCHEMA_NAME")

// the "entities" array of one exported schema, keyed by table name
private fun readEntities(version: Int): Map<String, JsonObject> {
    val file = SCHEMA_DIRS.map { File("$it/$version.json") }.firstOrNull { it.exists() }
    assertTrue("missing $version.json under $SCHEMA_DIRS: build once so room exports it", file != null)
    val database = Json.parseToJsonElement(file!!.readText()).jsonObject.getValue("database").jsonObject
    val entities = LinkedHashMap<String, JsonObject>()
    for (element in database.getValue("entities").jsonArray) {
        val entity = element.jsonObject
        entities[entity.getValue("tableName").jsonPrimitive.content] = entity
    }
    return entities
}

// room leaves the key out for a table with no index, so a missing key reads as empty
private fun indicesOf(entity: JsonObject): JsonArray = entity["indices"]?.jsonArray ?: JsonArray(emptyList())

private fun createSqlOf(entity: JsonObject, tableName: String): String =
    entity.getValue("createSql").jsonPrimitive.content.replace(TABLE_PLACEHOLDER, tableName)

private fun newTableNames(): List<String> {
    val oldTables = readEntities(2).keys
    return readEntities(3).keys.filter { it !in oldTables }
}

private fun newTransactionColumns(): List<String> {
    val columns = mutableListOf<String>()
    val oldNames = fieldNames(readEntities(2).getValue("transactions"))
    for (name in fieldNames(readEntities(3).getValue("transactions"))) {
        if (name !in oldNames) columns.add(name)
    }
    return columns
}

private fun fieldNames(entity: JsonObject): List<String> =
    entity.getValue("fields").jsonArray.map { it.jsonObject.getValue("columnName").jsonPrimitive.content }

class MigrationSchemaTest {

    @Test
    fun everyNewTableIsCreatedExactlyAsRoomExportsIt() {
        val entities = readEntities(3)
        assertTrue(newTableNames().isNotEmpty())
        for (tableName in newTableNames()) {
            val expected = createSqlOf(entities.getValue(tableName), tableName)
            assertTrue("table $tableName not created as exported", expected in MIGRATION_2_3_STATEMENTS)
        }
    }

    @Test
    fun everyIndexOnANewTableIsCreated() {
        val entities = readEntities(3)
        for (tableName in newTableNames()) {
            for (index in indicesOf(entities.getValue(tableName))) {
                val expected = createSqlOf(index.jsonObject, tableName)
                assertTrue("index not created: $expected", expected in MIGRATION_2_3_STATEMENTS)
            }
        }
    }

    @Test
    fun everyNewTransactionsColumnIsAddedWithRoomsExactDefinition() {
        val tableSql = createSqlOf(readEntities(3).getValue("transactions"), "transactions")
        assertTrue(newTransactionColumns().isNotEmpty())
        for (name in newTransactionColumns()) {
            val prefix = "$ADD_COLUMN_PREFIX`$name` "
            val matches = MIGRATION_2_3_STATEMENTS.filter { it.startsWith(prefix) }
            assertEquals("statements for $name", 1, matches.size)
            val definition = matches.single().removePrefix(ADD_COLUMN_PREFIX)
            assertTrue("$name differs from room: $definition", isDefinitionInTable(definition, tableSql))
        }
    }

    @Test
    fun addColumnCountEqualsNewColumnCount() {
        val addColumnCount = MIGRATION_2_3_STATEMENTS.count { it.startsWith(ADD_COLUMN_PREFIX) }
        assertEquals(newTransactionColumns().size, addColumnCount)
    }

    @Test
    fun tablesThatAlreadyExistedAreUntouched() {
        val before = readEntities(2)
        val after = readEntities(3)
        for (tableName in listOf("payee_rules", "pending_messages", "processed_messages")) {
            assertEquals(tableName, before.getValue(tableName).getValue("createSql"), after.getValue(tableName).getValue("createSql"))
            assertEquals(tableName, indicesOf(before.getValue(tableName)), indicesOf(after.getValue(tableName)))
        }
        assertEquals(indicesOf(before.getValue("transactions")), indicesOf(after.getValue("transactions")))
    }
}

// the definition must sit in the create statement followed by a comma or the closing bracket
private fun isDefinitionInTable(definition: String, tableSql: String): Boolean =
    tableSql.contains("$definition,") || tableSql.contains("$definition)")
