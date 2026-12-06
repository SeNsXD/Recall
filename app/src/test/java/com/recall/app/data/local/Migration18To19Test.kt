package com.recall.app.data.local

import androidx.sqlite.db.SupportSQLiteDatabase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.lang.reflect.Proxy

class Migration18To19Test {

    @Test
    fun migration18To19VersionsAreCorrect() {
        assertEquals(18, MIGRATION_18_19.startVersion)
        assertEquals(19, MIGRATION_18_19.endVersion)
    }

    @Test
    fun migration18To19AddsPinnedColumnWithDefaultZero() {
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

        MIGRATION_18_19.migrate(db)

        assertTrue(
            "Expected ALTER TABLE memories ADD COLUMN pinned statement, got: $executedSql",
            executedSql.any { sql ->
                sql.contains("ALTER TABLE `memories` ADD COLUMN `pinned`", ignoreCase = true) &&
                    sql.contains("INTEGER NOT NULL DEFAULT 0", ignoreCase = true)
            }
        )
    }
}
