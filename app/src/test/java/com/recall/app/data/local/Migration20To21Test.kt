package com.recall.app.data.local

import androidx.sqlite.db.SupportSQLiteDatabase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.lang.reflect.Proxy

class Migration20To21Test {

    @Test
    fun migration20To21VersionsAreCorrect() {
        assertEquals(20, MIGRATION_20_21.startVersion)
        assertEquals(21, MIGRATION_20_21.endVersion)
    }

    @Test
    fun migration20To21AddsPinnedOrderAndLockedColumns() {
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

        MIGRATION_20_21.migrate(db)

        assertTrue(
            "Expected ALTER TABLE memories ADD COLUMN pinnedOrder statement, got: $executedSql",
            executedSql.any { sql ->
                sql.contains("ALTER TABLE `memories` ADD COLUMN `pinnedOrder`", ignoreCase = true) &&
                    sql.contains("INTEGER", ignoreCase = true)
            }
        )

        assertTrue(
            "Expected ALTER TABLE memories ADD COLUMN locked statement, got: $executedSql",
            executedSql.any { sql ->
                sql.contains("ALTER TABLE `memories` ADD COLUMN `locked`", ignoreCase = true) &&
                    sql.contains("INTEGER", ignoreCase = true)
            }
        )
    }
}
