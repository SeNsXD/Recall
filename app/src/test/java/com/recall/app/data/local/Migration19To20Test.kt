package com.recall.app.data.local

import androidx.sqlite.db.SupportSQLiteDatabase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.lang.reflect.Proxy

class Migration19To20Test {

    @Test
    fun migration19To20VersionsAreCorrect() {
        assertEquals(19, MIGRATION_19_20.startVersion)
        assertEquals(20, MIGRATION_19_20.endVersion)
    }

    @Test
    fun migration19To20AddsImagePathsColumn() {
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

        MIGRATION_19_20.migrate(db)

        assertTrue(
            "Expected ALTER TABLE memories ADD COLUMN imagePaths statement, got: $executedSql",
            executedSql.any { sql ->
                sql.contains("ALTER TABLE `memories` ADD COLUMN `imagePaths`", ignoreCase = true) &&
                    sql.contains("TEXT", ignoreCase = true)
            }
        )
    }
}
