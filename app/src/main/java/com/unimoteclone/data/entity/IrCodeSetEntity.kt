package com.unimoteclone.data.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

@Entity(
    tableName = "ir_code_set",
    indices = [Index(value = ["brand"], unique = true)]
)
@Serializable
data class IrCodeSetEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val brand: String,
    @ColumnInfo(name = "codes_json") val codesJson: String, // JSON map: command -> list of [hexCode, bits] arrays
    val source: String = "builtin", // "builtin" | "user_learned" | "imported"
    @ColumnInfo(name = "created_at") val createdAt: Long = System.currentTimeMillis(),
    @ColumnInfo(name = "updated_at") val updatedAt: Long = System.currentTimeMillis()
)
