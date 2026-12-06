package com.recall.app.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Priority levels for Smart Notes.
 */
enum class SmartNotePriority {
    HIGH,
    MEDIUM,
    LOW,
    NONE
}

/**
 * Permanent, rich Smart Note entity.
 * Supports mixed content (headings, paragraphs, checklists, bullet lists, tables),
 * tags, priorities, smart folder organization, attachments, and encryption at rest when locked.
 */
@Entity(
    tableName = "smart_notes",
    indices = [
        Index(value = ["folderId"], name = "index_smart_notes_folderId"),
        Index(value = ["priority"], name = "index_smart_notes_priority"),
        Index(value = ["isPinned"], name = "index_smart_notes_isPinned"),
        Index(value = ["isLocked"], name = "index_smart_notes_isLocked"),
        Index(value = ["updatedAt"], name = "index_smart_notes_updatedAt")
    ]
)
data class SmartNoteEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val content: String,
    val priority: String = SmartNotePriority.NONE.name,
    val folderId: Long? = null,
    val isLocked: Boolean = false,
    val isPinned: Boolean = false,
    val colorTag: String? = null,
    val tagsJson: String = "[]",
    val encryptedContent: String? = null,
    val attachmentsJson: String = "[]",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

/**
 * Standard or Smart Folder for organizing notes.
 * When [isSmart] is true, [rulesJson] defines dynamic filtering conditions
 * (priority, tags, modification date, attachments, with AND/OR logic).
 */
@Entity(
    tableName = "smart_folders",
    indices = [
        Index(value = ["isSmart"], name = "index_smart_folders_isSmart"),
        Index(value = ["createdAt"], name = "index_smart_folders_createdAt")
    ]
)
data class SmartFolderEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val isSmart: Boolean = false,
    val rulesJson: String = "{}",
    val iconName: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

/**
 * Note revision snapshot for automatic version history.
 */
@Entity(
    tableName = "smart_note_versions",
    indices = [
        Index(value = ["noteId"], name = "index_smart_note_versions_noteId"),
        Index(value = ["timestamp"], name = "index_smart_note_versions_timestamp")
    ]
)
data class SmartNoteVersionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val noteId: Long,
    val title: String,
    val content: String,
    val versionNumber: Int,
    val timestamp: Long = System.currentTimeMillis(),
    val summary: String? = null
)

/**
 * Annotation linked to a PDF file inside Recall's Files module.
 */
@Entity(
    tableName = "smart_note_annotations",
    indices = [
        Index(value = ["noteId"], name = "index_smart_note_annotations_noteId"),
        Index(value = ["fileId"], name = "index_smart_note_annotations_fileId")
    ]
)
data class SmartNoteAnnotationEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val noteId: Long?,
    val fileId: Long,
    val pageIndex: Int,
    val selectedText: String,
    val comment: String? = null,
    val rectJson: String? = null,
    val createdAt: Long = System.currentTimeMillis()
)
