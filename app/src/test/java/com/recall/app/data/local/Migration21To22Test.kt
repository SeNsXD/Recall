package com.recall.app.data.local

import androidx.sqlite.db.SupportSQLiteDatabase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.lang.reflect.Proxy

class Migration21To22Test {

    @Test
    fun migration21To22VersionsAreCorrect() {
        assertEquals(21, MIGRATION_21_22.startVersion)
        assertEquals(22, MIGRATION_21_22.endVersion)
    }

    @Test
    fun migration21To22CreatesRecordLinksAndDocumentIndexTables() {
        val executedSql = mutableListOf<String>()
        val db = Proxy.newProxyInstance(
            SupportSQLiteDatabase::class.java.classLoader,
            arrayOf(SupportSQLiteDatabase::class.java)
        ) { _, method, args ->
            if (method.name == "execSQL") {
                executedSql.add(args[0] as String)
            }
            null
        } as SupportSQLiteDatabase

        MIGRATION_21_22.migrate(db)

        assertTrue(
            "Expected CREATE TABLE record_links statement, got: $executedSql",
            executedSql.any { sql ->
                sql.contains("CREATE TABLE IF NOT EXISTS `record_links`", ignoreCase = true)
            }
        )

        assertTrue(
            "Expected CREATE TABLE document_index statement, got: $executedSql",
            executedSql.any { sql ->
                sql.contains("CREATE TABLE IF NOT EXISTS `document_index`", ignoreCase = true)
            }
        )

        assertTrue(
            "Expected index on record_links, got: $executedSql",
            executedSql.any { sql ->
                sql.contains("index_record_links_source", ignoreCase = true)
            }
        )

        assertTrue(
            "Expected index on document_index, got: $executedSql",
            executedSql.any { sql ->
                sql.contains("index_document_index_fileId", ignoreCase = true)
            }
        )
    }
}
