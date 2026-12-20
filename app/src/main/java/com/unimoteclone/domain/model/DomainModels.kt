package com.unimoteclone.domain.model

import kotlinx.serialization.Serializable

@Serializable
data class SavedTv(
    val id: Long = 0,
    val name: String,
    val brand: String,
    val model: String?,
    val connectionType: ConnectionType,
    // Wi-Fi fields
    val ipAddress: String?,
    val macAddress: String?,
    val port: Int = 8001,
    val pairingToken: String?,
    // IR fields
    val irBrandCode: String?,
    val irModelIndex: Int?,
    // Common
    val lastConnectedAt: Long?,
    val autoReconnect: Boolean = true,
    val sortOrder: Int = 0,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
) {
    enum class ConnectionType { WIFI, IR }
}

@Serializable
data class DiscoveredTv(
    val name: String,
    val brand: String,
    val ipAddress: String,
    val macAddress: String,
    val port: Int = 8001,
    val serviceType: String // "_googlecast._tcp." | "_samsung-remote._tcp." etc.
)

@Serializable
data class IrCodeSet(
    val id: Long = 0,
    val brand: String,
    val codes: Map<String, List<IrCodeVariant>>, // command -> list of variants
    val source: Source = Source.BUILTIN,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
) {
    enum class Source { BUILTIN, USER_LEARNED, IMPORTED }
}

@Serializable
data class IrCodeVariant(
    val hexCode: String, // e.g., "0x20DF10EF"
    val bits: Int = 32,  // protocol bits
    val protocol: String = "NEC" // NEC, RC5, RC6, etc.
)

@Serializable
data class CastingSession(
    val id: Long = 0,
    val tvId: Long,
    val mediaType: MediaType,
    val sourceUri: String,
    val quality: String?,
    val startedAt: Long,
    val endedAt: Long?,
    val status: Status = Status.ACTIVE,
    val errorMessage: String?,
    val createdAt: Long = System.currentTimeMillis()
) {
    enum class MediaType { SCREEN, PHOTO, VIDEO, MUSIC }
    enum class Status { ACTIVE, BUFFERING, ENDED, ERROR }
}

@Serializable
data class AppSettings(
    val theme: Theme = Theme.SYSTEM,
    val hapticFeedback: Boolean = true,
    val vibrationOnClick: Boolean = true,
    val analyticsOptIn: Boolean = false,
    val irDatabaseVersion: String = "1.0",
    val lastDiscoveryScan: Long = 0
) {
    enum class Theme { SYSTEM, LIGHT, DARK, DEFAULT, ADAM, DINCY }

    // Theme name strings for storage and UI
    val themeName: String
        get() = when (theme) {
            Theme.SYSTEM -> "system"
            Theme.LIGHT -> "light"
            Theme.DARK -> "dark"
            Theme.DEFAULT -> "default"
            Theme.ADAM -> "adam"
            Theme.DINCY -> "dincy"
        }
}

sealed class RemoteCommand {
    data class KeyPress(val key: Key) : RemoteCommand()
    data class TextInput(val text: String) : RemoteCommand()
    data class Volume(val direction: VolumeDirection) : RemoteCommand()
    data class Channel(val direction: ChannelDirection) : RemoteCommand()

    enum class Key {
        POWER, HOME, BACK, MENU, SETTINGS, INPUT,
        UP, DOWN, LEFT, RIGHT, OK,
        PLAY, PAUSE, STOP, REWIND, FAST_FORWARD,
        NETFLIX, YOUTUBE, PRIME, DISNEY
    }
    enum class VolumeDirection { UP, DOWN, MUTE }
    enum class ChannelDirection { UP, DOWN }
}

sealed class IrTestState {
    data class Testing(val brand: String, val codeIndex: Int, val totalCodes: Int) : IrTestState()
    data class Success(val brand: String, val modelIndex: Int) : IrTestState()
    data class Failed(val brand: String, val codeIndex: Int) : IrTestState()
    data class Exhausted(val brand: String) : IrTestState()
}

sealed class IrTestResult {
    data class Works(val modelIndex: Int) : IrTestResult()
    data object Next : IrTestResult()
    data object Exhausted : IrTestResult()
}

sealed class Result<out T> {
    data class Success<out T>(val value: T) : Result<T>()
    data class Error(val message: String, val cause: Throwable? = null) : Result<Nothing>()
}

sealed class DiscoveryState {
    data object Loading : DiscoveryState()
    data class Success(val tvs: List<DiscoveredTv>) : DiscoveryState()
    data object Empty : DiscoveryState()
    data class Error(val message: String) : DiscoveryState()
}

sealed class PairingState {
    data class Waiting(val pairingCode: String?, val tvName: String) : PairingState()
    /** The TV is showing a code (Android TV / Google TV); the user types it in. */
    data class EnterCode(val tvName: String, val error: String? = null) : PairingState()
    data object Confirmed : PairingState()
    data object Timeout : PairingState()
    data object Rejected : PairingState()
    data class Error(val message: String) : PairingState()
}