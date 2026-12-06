package com.recall.app.data.local

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/** v14 -> v15: local Bin snapshots. Existing content and attachments remain untouched. */
val MIGRATION_14_15 = object : Migration(14, 15) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("CREATE TABLE IF NOT EXISTS `bin_items` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `itemType` TEXT NOT NULL, `originalId` INTEGER NOT NULL, `title` TEXT NOT NULL, `payload` TEXT NOT NULL, `deletedAt` INTEGER NOT NULL)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_bin_items_deletedAt` ON `bin_items` (`deletedAt`)")
    }
}

/** v8 -> v9: user-created cards and their entries only. All existing tables/IDs remain untouched. */
val MIGRATION_8_9 = object : Migration(8, 9) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("CREATE TABLE IF NOT EXISTS `custom_library_cards` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, `normalizedName` TEXT NOT NULL, `description` TEXT, `iconId` TEXT NOT NULL, `accentId` TEXT NOT NULL, `createdAt` INTEGER NOT NULL)")
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_custom_library_cards_normalizedName` ON `custom_library_cards` (`normalizedName`)")
        db.execSQL("CREATE TABLE IF NOT EXISTS `custom_library_entries` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `cardId` INTEGER NOT NULL, `title` TEXT NOT NULL, `note` TEXT, `attachmentPath` TEXT, `attachmentType` TEXT, `attachmentName` TEXT, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, FOREIGN KEY(`cardId`) REFERENCES `custom_library_cards`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_custom_library_entries_cardId` ON `custom_library_entries` (`cardId`)")
    }
}

/** v1 -> v2: adds the Things table. The memories table and its rows are not touched. */
val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `things` (" +
                "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`name` TEXT NOT NULL, " +
                "`location` TEXT NOT NULL, " +
                "`note` TEXT, " +
                "`createdAt` INTEGER NOT NULL, " +
                "`updatedAt` INTEGER NOT NULL)"
        )
    }
}

/** v2 -> v3: adds the optional photo reference to Things. Existing rows get NULL (no photo). */
val MIGRATION_2_3 = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `things` ADD COLUMN `photoPath` TEXT")
    }
}

/**
 * v3 -> v4: adds the Replay event log. Memories, Things and photo paths are not touched, and no
 * events are invented for actions Recall never recorded: Replay simply starts out empty.
 */
val MIGRATION_3_4 = object : Migration(3, 4) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `replay_events` (" +
                "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`eventType` TEXT NOT NULL, " +
                "`entityType` TEXT NOT NULL, " +
                "`entityId` INTEGER NOT NULL, " +
                "`title` TEXT NOT NULL, " +
                "`details` TEXT, " +
                "`timestamp` INTEGER NOT NULL)"
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_replay_events_timestamp` ON `replay_events` (`timestamp`)")
    }
}

/**
 * v4 -> v5: adds the Reminders table. Memories, Things, photo paths and Replay events are not
 * touched. No reminders are invented: the table starts out empty.
 */
val MIGRATION_4_5 = object : Migration(4, 5) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `reminders` (" +
                "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`title` TEXT NOT NULL, " +
                "`note` TEXT, " +
                "`scheduledAt` INTEGER NOT NULL, " +
                "`enabled` INTEGER NOT NULL, " +
                "`createdAt` INTEGER NOT NULL, " +
                "`updatedAt` INTEGER NOT NULL)"
        )
    }
}

/**
 * v5 -> v6: adds the Drop table. Existing tables and rows are not touched; Drop starts out empty.
 */
val MIGRATION_5_6 = object : Migration(5, 6) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `drop_items` (" +
                "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`displayName` TEXT NOT NULL, " +
                "`mimeType` TEXT, " +
                "`filePath` TEXT NOT NULL, " +
                "`sizeBytes` INTEGER NOT NULL, " +
                "`createdAt` INTEGER NOT NULL)"
        )
    }
}

/** v6 -> v7: permanent Files backend (Feature #12). */
val MIGRATION_6_7 = object : Migration(6, 7) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("CREATE TABLE IF NOT EXISTS `files` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `displayName` TEXT NOT NULL, `mimeType` TEXT, `filePath` TEXT NOT NULL, `sizeBytes` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_files_createdAt` ON `files` (`createdAt`)")
    }
}

/** v7 -> v8: screenshots, receipts, warranties, subscriptions and voice-note metadata. */
val MIGRATION_7_8 = object : Migration(7, 8) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("CREATE TABLE IF NOT EXISTS `knowledge_items` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `type` TEXT NOT NULL, `title` TEXT NOT NULL, `note` TEXT, `extractedText` TEXT, `filePath` TEXT, `mimeType` TEXT, `amount` REAL, `renewsAt` INTEGER, `expiresAt` INTEGER, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_knowledge_items_type` ON `knowledge_items` (`type`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_knowledge_items_createdAt` ON `knowledge_items` (`createdAt`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_knowledge_items_expiresAt` ON `knowledge_items` (`expiresAt`)")
    }
}

/** Keep all v9 data; add optional temporary-image expiry and sanitized Ask history. */
val MIGRATION_9_10 = object : Migration(9, 10) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE drop_items ADD COLUMN expiresAt INTEGER")
        db.execSQL("ALTER TABLE drop_items ADD COLUMN trashClick INTEGER NOT NULL DEFAULT 0")
        db.execSQL("CREATE TABLE IF NOT EXISTS ask_messages (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, conversationId TEXT NOT NULL, role TEXT NOT NULL, displayText TEXT NOT NULL, timestamp INTEGER NOT NULL)")
        db.execSQL("CREATE INDEX IF NOT EXISTS index_ask_messages_conversationId ON ask_messages(conversationId)")
    }
}

/** v11 -> v12: optional picture on sticky notes. Existing notes get NULL (no picture). */
val MIGRATION_11_12 = object : Migration(11, 12) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `memories` ADD COLUMN `imagePath` TEXT")
    }
}

/** v10 -> v11: add title and description to files for better organization. */
val MIGRATION_10_11 = object : Migration(10, 11) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE files ADD COLUMN title TEXT")
        db.execSQL("ALTER TABLE files ADD COLUMN description TEXT")
    }
}

/** v12 -> v13: repeating reminders (null = one-time). */
val MIGRATION_12_13 = object : Migration(12, 13) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `reminders` ADD COLUMN `repeatRule` TEXT")
    }
}

/** v13 -> v14: scanned cards in "Your Cards" (type and encrypted details). */
val MIGRATION_13_14 = object : Migration(13, 14) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `custom_library_entries` ADD COLUMN `cardKind` TEXT")
        db.execSQL("ALTER TABLE `custom_library_entries` ADD COLUMN `secureData` TEXT")
    }
}

/** v15 -> v16: high priority reminders (full-screen alarm). Existing reminders stay normal. */
val MIGRATION_15_16 = object : Migration(15, 16) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `reminders` ADD COLUMN `highPriority` INTEGER NOT NULL DEFAULT 0")
    }
}

/** v16 -> v17: duplicate screenshot perceptual hashes and cleanup of any pending screenshots table. */
val MIGRATION_16_17 = object : Migration(16, 17) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("DROP TABLE IF EXISTS `pending_screenshots`")
        db.execSQL("""
            CREATE TABLE IF NOT EXISTS `screenshot_hashes` (
                `uri` TEXT NOT NULL,
                `mediaStoreId` INTEGER NOT NULL,
                `displayName` TEXT NOT NULL,
                `width` INTEGER NOT NULL,
                `height` INTEGER NOT NULL,
                `dateAdded` INTEGER NOT NULL,
                `sizeBytes` INTEGER NOT NULL,
                `dHash` INTEGER NOT NULL,
                PRIMARY KEY(`uri`)
            )
        """.trimIndent())
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_screenshot_hashes_dHash` ON `screenshot_hashes` (`dHash`)")
    }
}

/** v17 -> v18: ensures pending_screenshots table is dropped and screenshot_hashes exists. */
val MIGRATION_17_18 = object : Migration(17, 18) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("DROP TABLE IF EXISTS `pending_screenshots`")
        db.execSQL("""
            CREATE TABLE IF NOT EXISTS `screenshot_hashes` (
                `uri` TEXT NOT NULL,
                `mediaStoreId` INTEGER NOT NULL,
                `displayName` TEXT NOT NULL,
                `width` INTEGER NOT NULL,
                `height` INTEGER NOT NULL,
                `dateAdded` INTEGER NOT NULL,
                `sizeBytes` INTEGER NOT NULL,
                `dHash` INTEGER NOT NULL,
                PRIMARY KEY(`uri`)
            )
        """.trimIndent())
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_screenshot_hashes_dHash` ON `screenshot_hashes` (`dHash`)")
    }
}

/** v16 -> v18 direct jump if Room chooses to migrate directly. */
val MIGRATION_16_18 = object : Migration(16, 18) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("DROP TABLE IF EXISTS `pending_screenshots`")
        db.execSQL("""
            CREATE TABLE IF NOT EXISTS `screenshot_hashes` (
                `uri` TEXT NOT NULL,
                `mediaStoreId` INTEGER NOT NULL,
                `displayName` TEXT NOT NULL,
                `width` INTEGER NOT NULL,
                `height` INTEGER NOT NULL,
                `dateAdded` INTEGER NOT NULL,
                `sizeBytes` INTEGER NOT NULL,
                `dHash` INTEGER NOT NULL,
                PRIMARY KEY(`uri`)
            )
        """.trimIndent())
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_screenshot_hashes_dHash` ON `screenshot_hashes` (`dHash`)")
    }
}

/** v18 -> v19: pinned sticky notes. */
val MIGRATION_18_19 = object : Migration(18, 19) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `memories` ADD COLUMN `pinned` INTEGER NOT NULL DEFAULT 0")
    }
}

/** v19 -> v20: multiple images on sticky notes. */
val MIGRATION_19_20 = object : Migration(19, 20) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `memories` ADD COLUMN `imagePaths` TEXT DEFAULT NULL")
    }
}

/** v20 -> v21: pinnedOrder and locked on sticky notes. */
val MIGRATION_20_21 = object : Migration(20, 21) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `memories` ADD COLUMN `pinnedOrder` INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE `memories` ADD COLUMN `locked` INTEGER NOT NULL DEFAULT 0")
    }
}

/** v21 -> v22: Connected memories (record_links) and on-device document indexing (document_index). */
val MIGRATION_21_22 = object : Migration(21, 22) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("""
            CREATE TABLE IF NOT EXISTS `record_links` (
                `sourceType` TEXT NOT NULL,
                `sourceId` INTEGER NOT NULL,
                `targetType` TEXT NOT NULL,
                `targetId` INTEGER NOT NULL,
                `createdAt` INTEGER NOT NULL,
                PRIMARY KEY(`sourceType`, `sourceId`, `targetType`, `targetId`)
            )
        """.trimIndent())
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_record_links_source` ON `record_links` (`sourceType`, `sourceId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_record_links_target` ON `record_links` (`targetType`, `targetId`)")

        db.execSQL("""
            CREATE TABLE IF NOT EXISTS `document_index` (
                `fileId` INTEGER NOT NULL,
                `pageNumber` INTEGER NOT NULL,
                `extractedText` TEXT NOT NULL,
                `indexedAt` INTEGER NOT NULL,
                PRIMARY KEY(`fileId`, `pageNumber`)
            )
        """.trimIndent())
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_document_index_fileId` ON `document_index` (`fileId`)")
    }
}

/** v22 -> v23: folders for saved files. Existing files remain at the Files root. */
val MIGRATION_22_23 = object : Migration(22, 23) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `files` ADD COLUMN `folderId` INTEGER DEFAULT NULL")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_files_folderId` ON `files` (`folderId`)")
        db.execSQL("""
            CREATE TABLE IF NOT EXISTS `file_folders` (
                `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                `name` TEXT NOT NULL,
                `createdAt` INTEGER NOT NULL
            )
        """.trimIndent())
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_file_folders_createdAt` ON `file_folders` (`createdAt`)")
    }
}






/** v23 -> v24: card metadata and attachment info for rich, persistent Echo chat cards. */
val MIGRATION_23_24 = object : Migration(23, 24) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `ask_messages` ADD COLUMN `cardType` TEXT DEFAULT NULL")
        db.execSQL("ALTER TABLE `ask_messages` ADD COLUMN `cardTitle` TEXT DEFAULT NULL")
        db.execSQL("ALTER TABLE `ask_messages` ADD COLUMN `cardDetail` TEXT DEFAULT NULL")
        db.execSQL("ALTER TABLE `ask_messages` ADD COLUMN `cardAction` TEXT DEFAULT NULL")
        db.execSQL("ALTER TABLE `ask_messages` ADD COLUMN `cardTarget` TEXT DEFAULT NULL")
        db.execSQL("ALTER TABLE `ask_messages` ADD COLUMN `attachmentUri` TEXT DEFAULT NULL")
        db.execSQL("ALTER TABLE `ask_messages` ADD COLUMN `attachmentName` TEXT DEFAULT NULL")
    }
}

/** v24 -> v25: Smart Notes system with smart folders, version history, and PDF annotations. */
val MIGRATION_24_25 = object : Migration(24, 25) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("""
            CREATE TABLE IF NOT EXISTS `smart_notes` (
                `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                `title` TEXT NOT NULL,
                `content` TEXT NOT NULL,
                `priority` TEXT NOT NULL,
                `folderId` INTEGER,
                `isLocked` INTEGER NOT NULL,
                `isPinned` INTEGER NOT NULL,
                `colorTag` TEXT,
                `tagsJson` TEXT NOT NULL,
                `encryptedContent` TEXT,
                `attachmentsJson` TEXT NOT NULL,
                `createdAt` INTEGER NOT NULL,
                `updatedAt` INTEGER NOT NULL
            )
        """.trimIndent())
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_smart_notes_folderId` ON `smart_notes` (`folderId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_smart_notes_priority` ON `smart_notes` (`priority`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_smart_notes_isPinned` ON `smart_notes` (`isPinned`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_smart_notes_isLocked` ON `smart_notes` (`isLocked`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_smart_notes_updatedAt` ON `smart_notes` (`updatedAt`)")

        db.execSQL("""
            CREATE TABLE IF NOT EXISTS `smart_folders` (
                `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                `name` TEXT NOT NULL,
                `isSmart` INTEGER NOT NULL,
                `rulesJson` TEXT NOT NULL,
                `iconName` TEXT,
                `createdAt` INTEGER NOT NULL,
                `updatedAt` INTEGER NOT NULL
            )
        """.trimIndent())
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_smart_folders_isSmart` ON `smart_folders` (`isSmart`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_smart_folders_createdAt` ON `smart_folders` (`createdAt`)")

        db.execSQL("""
            CREATE TABLE IF NOT EXISTS `smart_note_versions` (
                `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                `noteId` INTEGER NOT NULL,
                `title` TEXT NOT NULL,
                `content` TEXT NOT NULL,
                `versionNumber` INTEGER NOT NULL,
                `timestamp` INTEGER NOT NULL,
                `summary` TEXT
            )
        """.trimIndent())
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_smart_note_versions_noteId` ON `smart_note_versions` (`noteId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_smart_note_versions_timestamp` ON `smart_note_versions` (`timestamp`)")

        db.execSQL("""
            CREATE TABLE IF NOT EXISTS `smart_note_annotations` (
                `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                `noteId` INTEGER,
                `fileId` INTEGER NOT NULL,
                `pageIndex` INTEGER NOT NULL,
                `selectedText` TEXT NOT NULL,
                `comment` TEXT,
                `rectJson` TEXT,
                `createdAt` INTEGER NOT NULL
            )
        """.trimIndent())
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_smart_note_annotations_noteId` ON `smart_note_annotations` (`noteId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_smart_note_annotations_fileId` ON `smart_note_annotations` (`fileId`)")
    }
}
