package com.recall.app.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/** Only user-created cards live here. Built-in feature definitions are never rows in this table. */
@Entity(tableName = "custom_library_cards", indices = [Index(value = ["normalizedName"], unique = true)])
data class CustomLibraryCardEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val normalizedName: String,
    val description: String?,
    val iconId: String,
    val accentId: String,
    val createdAt: Long,
)

@Entity(tableName = "custom_library_entries",
    foreignKeys = [ForeignKey(entity = CustomLibraryCardEntity::class, parentColumns = ["id"],
        childColumns = ["cardId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index(value = ["cardId"])])
data class CustomLibraryEntryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val cardId: Long,
    val title: String,
    val note: String?,
    val attachmentPath: String?,
    val attachmentType: String?,
    val attachmentName: String?,
    val createdAt: Long,
    val updatedAt: Long,
    /** SecureCardKind name for a scanned card, otherwise null. */
    val cardKind: String? = null,
    /** AES-GCM ciphertext of the card's private details (see CardSecrets). Null for ordinary entries. */
    val secureData: String? = null,
)
