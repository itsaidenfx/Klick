package com.unimoteclone.data.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

@Entity(
    tableName = "casting_session",
    foreignKeys = [
        ForeignKey(
            entity = SavedTvEntity::class,
            parentColumns = ["id"],
            childColumns = ["tv_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["tv_id"]),
        Index(value = ["status"])
    ]
)
@Serializable
data class CastingSessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "tv_id") val tvId: Long,
    @ColumnInfo(name = "media_type") val mediaType: String, // "screen" | "photo" | "video" | "music"
    @ColumnInfo(name = "source_uri") val sourceUri: String, // content:// or file:// or "screen:"
    val quality: String?, // "720p", "1080p", "4k", "auto"
    @ColumnInfo(name = "started_at") val startedAt: Long,
    @ColumnInfo(name = "ended_at") val endedAt: Long?,
    val status: String = "active", // "active" | "buffering" | "ended" | "error"
    @ColumnInfo(name = "error_message") val errorMessage: String?,
    @ColumnInfo(name = "created_at") val createdAt: Long = System.currentTimeMillis()
)
