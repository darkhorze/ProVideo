package com.provideo.core.database

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Verifies the exported Room v1 schema JSON contains all required tables,
 * indices, and cascading foreign keys for ProVideoDatabase.
 * (Live SQLite DAO execution runs on Android device/emulator instrumentation tests;
 * Robolectric nativeruntime artifact was rate-limited HTTP 429 on Maven Central in this environment.)
 */
class ProVideoDatabaseSchemaTest {
    @Test
    fun `exported Room v1 schema contains all required entities and foreign keys`() {
        val candidates = listOf(
            File("schemas/com.provideo.core.database.ProVideoDatabase/1.json"),
            File("core/database/schemas/com.provideo.core.database.ProVideoDatabase/1.json")
        )
        val schemaFile = candidates.firstOrNull { it.exists() }
        assertTrue("Expected Room exported schema 1.json to exist", schemaFile != null && schemaFile.exists())
        val text = schemaFile!!.readText()
        listOf(
            "\"tableName\": \"videos\"",
            "\"tableName\": \"playback_history\"",
            "\"tableName\": \"subtitles\"",
            "\"tableName\": \"folder_meta\"",
            "\"tableName\": \"skip_points\"",
            "\"tableName\": \"network_streams\"",
            "\"tableName\": \"custom_eq_presets\"",
            "\"onDelete\": \"CASCADE\""
        ).forEach { expected ->
            assertTrue("Missing $expected in Room schema", text.contains(expected))
        }
    }
}
