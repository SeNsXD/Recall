package com.recall.app.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

/**
 * The single on-device database. Add new entities here as features arrive and bump
 * [version] with a real Migration (never destructive: this is the user's data).
 */
@Database(
    entities = [
        MemoryEntity::class, ThingEntity::class, ReplayEventEntity::class, ReminderEntity::class,
        DropItemEntity::class, FileItemEntity::class, FileFolderEntity::class, KnowledgeEntity::class,
        CustomLibraryCardEntity::class, CustomLibraryEntryEntity::class, AskMessageEntity::class,
        BinEntity::class, ScreenshotHashEntity::class, RecordLinkEntity::class, DocumentIndexEntity::class,
        SmartNoteEntity::class, SmartFolderEntity::class, SmartNoteVersionEntity::class, SmartNoteAnnotationEntity::class
    ],
    version = 25,
    exportSchema = true,
)
abstract class RecallDatabase : RoomDatabase() {
    abstract fun askMessageDao(): AskMessageDao
    abstract fun memoryDao(): MemoryDao
    abstract fun thingDao(): ThingDao
    abstract fun replayDao(): ReplayDao
    abstract fun reminderDao(): ReminderDao
    abstract fun dropDao(): DropDao
    abstract fun fileDao(): FileDao
    abstract fun fileFolderDao(): FileFolderDao
    abstract fun knowledgeDao(): KnowledgeDao
    abstract fun customLibraryDao(): CustomLibraryDao
    abstract fun binDao(): BinDao
    abstract fun screenshotHashDao(): ScreenshotHashDao
    abstract fun recordLinkDao(): RecordLinkDao
    abstract fun documentIndexDao(): DocumentIndexDao
    abstract fun smartNoteDao(): SmartNoteDao
    abstract fun smartFolderDao(): SmartFolderDao
    abstract fun smartNoteVersionDao(): SmartNoteVersionDao
    abstract fun smartNoteAnnotationDao(): SmartNoteAnnotationDao

    companion object {
        fun create(context: Context): RecallDatabase =
            Room.databaseBuilder(context.applicationContext, RecallDatabase::class.java, "recall.db")
                .addMigrations(
                    MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5,
                    MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8, MIGRATION_8_9,
                    MIGRATION_9_10, MIGRATION_10_11, MIGRATION_11_12, MIGRATION_12_13,
                    MIGRATION_13_14, MIGRATION_14_15, MIGRATION_15_16, MIGRATION_16_17,
                    MIGRATION_17_18, MIGRATION_16_18, MIGRATION_18_19, MIGRATION_19_20,
                    MIGRATION_20_21, MIGRATION_21_22, MIGRATION_22_23, MIGRATION_23_24,
                    MIGRATION_24_25
                )
                .build()
    }
}
