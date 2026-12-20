package com.unimoteclone.data.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

@Entity(
    tableName = "saved_tv",
    indices = [
        Index(value = ["connection_type"]),
        Index(value = ["auto_reconnect"]),
        Index(value = ["sort_order"])
    ]
)
@Serializable
data class SavedTvEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val brand: String,
    val model: String?,
    @ColumnInfo(name = "connection_type") val connectionType: String, // "wifi" | "ir"
    // Wi-Fi fields
    @ColumnInfo(name = "ip_address") val ipAddress: String?,
    @ColumnInfo(name = "mac_address") val macAddress: String?,
    val port: Int = 8001,
    @ColumnInfo(name = "pairing_token") val pairingToken: String?,
    // IR fields
    @ColumnInfo(name = "ir_brand_code") val irBrandCode: String?,
    @ColumnInfo(name = "ir_model_index") val irModelIndex: Int?,
    // Common
    @ColumnInfo(name = "last_connected_at") val lastConnectedAt: Long?,
    @ColumnInfo(name = "auto_reconnect") val autoReconnect: Boolean = true,
    @ColumnInfo(name = "sort_order") val sortOrder: Int = 0,
    @ColumnInfo(name = "created_at") val createdAt: Long = System.currentTimeMillis(),
    @ColumnInfo(name = "updated_at") val updatedAt: Long = System.currentTimeMillis()
)
