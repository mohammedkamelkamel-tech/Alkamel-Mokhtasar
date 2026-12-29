package com.example.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Room Entity storing saved site metadata alongside AES-GCM encrypted credentials.
 * Plaintext usernames and passwords must never be stored in this entity.
 */
@Entity(
    tableName = "saved_sites",
    indices = [
        Index(value = ["name"]),
        Index(value = ["category"]),
        Index(value = ["createdAt"]),
    ],
)
data class SavedSite(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "id")
    val id: Long = 0L,
    @ColumnInfo(name = "name")
    val name: String,
    @ColumnInfo(name = "url")
    val url: String,
    @ColumnInfo(name = "encryptedUsername")
    val encryptedUsername: String,
    @ColumnInfo(name = "encryptedPassword")
    val encryptedPassword: String,
    @ColumnInfo(name = "category")
    val category: String,
    @ColumnInfo(name = "notes")
    val notes: String = "",
    @ColumnInfo(name = "createdAt")
    val createdAt: Long = System.currentTimeMillis(),
)
