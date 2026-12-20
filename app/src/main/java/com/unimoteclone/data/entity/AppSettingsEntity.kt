package com.unimoteclone.data.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

@Entity(tableName = "app_settings")
@Serializable
data class AppSettingsEntity(
    @PrimaryKey val key: String,
    val value: String, // JSON-encoded
    @ColumnInfo(name = "updated_at") val updatedAt: Long = System.currentTimeMillis()
)
