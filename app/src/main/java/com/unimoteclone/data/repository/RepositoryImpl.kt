package com.unimoteclone.data.repository

import com.unimoteclone.data.dao.AppSettingsDao
import com.unimoteclone.data.dao.CastingSessionDao
import com.unimoteclone.data.dao.IrCodeSetDao
import com.unimoteclone.data.dao.SavedTvDao
import com.unimoteclone.data.database.AppDatabase
import com.unimoteclone.data.entity.AppSettingsEntity
import com.unimoteclone.data.entity.CastingSessionEntity
import com.unimoteclone.data.entity.IrCodeSetEntity
import com.unimoteclone.data.entity.SavedTvEntity
import com.unimoteclone.data.network.TvDiscovery
import com.unimoteclone.data.network.TvProtocol
import com.unimoteclone.data.network.TvRemoteClient
import com.unimoteclone.data.network.protocolForBrand
import com.unimoteclone.domain.model.AppSettings
import com.unimoteclone.domain.model.CastingSession
import com.unimoteclone.domain.model.DiscoveredTv
import com.unimoteclone.domain.model.IrCodeSet
import com.unimoteclone.domain.model.IrCodeVariant
import com.unimoteclone.domain.model.IrTestResult
import com.unimoteclone.domain.model.IrTestState
import com.unimoteclone.domain.model.RemoteCommand
import com.unimoteclone.domain.model.Result
import com.unimoteclone.domain.model.SavedTv
import com.unimoteclone.domain.repository.CastingRepository
import com.unimoteclone.domain.repository.IrRepository
import com.unimoteclone.domain.repository.SettingsRepository
import com.unimoteclone.domain.repository.TvRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class TvRepositoryImpl @Inject constructor(
    private val db: AppDatabase,
    private val savedTvDao: SavedTvDao,
    private val discovery: TvDiscovery,
    private val remoteClient: TvRemoteClient,
) : TvRepository {

    override suspend fun discoverWifiTvs(timeoutMs: Long): Result<List<DiscoveredTv>> {
        return try {
            Result.Success(discovery.discover(timeoutMs))
        } catch (e: Exception) {
            Result.Error("Couldn't scan the network. Check that Wi-Fi is on and try again.", e)
        }
    }

    override suspend fun pairWithTv(tv: DiscoveredTv): Result<SavedTv> {
        return try {
            // Shows the Allow prompt on Samsung/LG TVs and returns the key the
            // TV issues; Roku doesn't need a token, just a reachability check.
            val token = remoteClient.pair(tv)
            persistPairedTv(tv, token)
        } catch (e: Exception) {
            Result.Error(e.message ?: "Pairing failed", e)
        }
    }

    override suspend fun beginAndroidTvPairing(tv: DiscoveredTv): Result<Unit> {
        return try {
            remoteClient.beginAndroidTvPairing(tv)
            Result.Success(Unit)
        } catch (e: Exception) {
            Result.Error(e.message ?: "Pairing failed", e)
        }
    }

    override suspend fun completeAndroidTvPairing(tv: DiscoveredTv, pairingCode: String): Result<SavedTv> {
        return try {
            remoteClient.completeAndroidTvPairing(tv, pairingCode)
            // The TV now trusts the certificate stored on this phone, so no
            // token needs saving with the TV.
            persistPairedTv(tv, token = null)
        } catch (e: Exception) {
            Result.Error(e.message ?: "Pairing failed", e)
        }
    }

    override fun cancelAndroidTvPairing() {
        remoteClient.cancelAndroidTvPairing()
    }

    /**
     * Saves a successfully paired TV, updating the existing entry when the
     * same address was paired before instead of leaving duplicates behind.
     */
    private suspend fun persistPairedTv(tv: DiscoveredTv, token: String?): Result<SavedTv> {
        val existing = savedTvDao.getAll().first().firstOrNull {
            it.ipAddress == tv.ipAddress && it.port == tv.port
        }

        val savedTv = SavedTv(
            id = existing?.id ?: 0L,
            name = tv.name,
            brand = tv.brand,
            model = tv.serviceType.takeIf { it.isNotBlank() && !it.startsWith("_") },
            connectionType = SavedTv.ConnectionType.WIFI,
            ipAddress = tv.ipAddress,
            macAddress = tv.macAddress.takeIf { it.isNotBlank() },
            port = tv.port,
            pairingToken = token,
            irBrandCode = null,
            irModelIndex = null,
            lastConnectedAt = System.currentTimeMillis(),
            autoReconnect = true,
            sortOrder = existing?.sortOrder ?: 0,
            createdAt = existing?.createdAt ?: System.currentTimeMillis()
        )
        return saveTv(savedTv)
    }

    override suspend fun saveTv(tv: SavedTv): Result<SavedTv> {
        return try {
            val entity = toEntity(tv)
            val id = savedTvDao.insert(entity)
            Result.Success(tv.copy(id = id))
        } catch (e: Exception) {
            Result.Error("Failed to save TV", e)
        }
    }

    override suspend fun autoReconnect(): Result<SavedTv?> {
        return try {
            val candidate = savedTvDao.getAutoReconnectCandidate().first()
            candidate?.let { entity ->
                Result.Success(toDomain(entity))
            } ?: Result.Success(null)
        } catch (e: Exception) {
            Result.Error("Auto-reconnect failed", e)
        }
    }

    override suspend fun connect(tv: SavedTv): Result<Unit> {
        return try {
            remoteClient.connect(tv)
            refreshAndroidTvIdentity(tv)
            Result.Success(Unit)
        } catch (e: Exception) {
            Result.Error(e.message ?: "Couldn't reach the TV", e)
        }
    }

    /**
     * Android TV / Google TV: make sure the saved entry carries the TV's real
     * name, maker and model instead of a generic label.
     *
     *  - DIAL on port 8008 has the friendly name ("Living room TV") and the
     *    manufacturer (TCL, Skyworth, ...).
     *  - The remote connection reports vendor and model once connected.
     *
     * Existing entries saved before this information was read are repaired
     * here, as long as the user hasn't given the TV a custom name of their own.
     */
    private suspend fun refreshAndroidTvIdentity(tv: SavedTv) {
        if (protocolForBrand(tv.brand) != TvProtocol.ANDROID_TV) return

        val dial = try {
            remoteClient.dialInfo(tv)
        } catch (_: Exception) {
            null
        }
        val identity = remoteClient.deviceIdentity(tv)
        val vendor = identity?.first?.trim().orEmpty()
        val connectedModel = identity?.second?.trim().orEmpty()

        val maker = dial?.manufacturer?.trim().orEmpty().ifBlank { vendor }
        val genericBrand = tv.brand.isBlank() || tv.brand.equals("Android TV", ignoreCase = true)
        val newBrand = when {
            !genericBrand -> tv.brand
            maker.isBlank() -> tv.brand
            maker.equals("Google", ignoreCase = true) -> "Google TV"
            else -> maker
        }

        val newModel = tv.model?.takeIf { it.isNotBlank() }
            ?: dial?.model?.trim()?.takeIf { it.isNotBlank() }
            ?: connectedModel.takeIf { it.isNotBlank() }

        // Only replace names that are clearly placeholders or old model strings.
        val currentName = tv.name.trim()
        val nameLooksAutomatic = currentName.isBlank() ||
            currentName.equals("Android TV", ignoreCase = true) ||
            currentName.equals("ATV remote", ignoreCase = true) ||
            currentName.equals("atvremote", ignoreCase = true) ||
            currentName.equals(tv.model.orEmpty(), ignoreCase = true) ||
            currentName.equals(dial?.model?.trim().orEmpty(), ignoreCase = true)
        val dialName = dial?.name?.trim().orEmpty()
        val newName = if (nameLooksAutomatic && dialName.isNotBlank()) dialName else tv.name

        if (newBrand == tv.brand && newModel == tv.model && newName == tv.name) return
        try {
            savedTvDao.update(
                toEntity(
                    tv.copy(
                        name = newName,
                        brand = newBrand,
                        model = newModel,
                        updatedAt = System.currentTimeMillis()
                    )
                )
            )
        } catch (_: Exception) {
            // The TV still works; the label just stays generic.
        }
    }

    override suspend fun sendRemoteCommand(tv: SavedTv, cmd: RemoteCommand): Result<Unit> {
        return try {
            remoteClient.send(tv, cmd)
            Result.Success(Unit)
        } catch (e: Exception) {
            Result.Error(e.message ?: "Couldn't send the command", e)
        }
    }

    override suspend fun startTextInput(tv: SavedTv, text: String): Result<Unit> {
        return sendRemoteCommand(tv, RemoteCommand.TextInput(text))
    }

    override fun getSavedTvs(): Flow<List<SavedTv>> {
        return savedTvDao.getAll().map { entities ->
            entities.map { toDomain(it) }
        }
    }

    override suspend fun updateTv(tv: SavedTv): Result<SavedTv> {
        return try {
            val entity = toEntity(tv.copy(updatedAt = System.currentTimeMillis()))
            savedTvDao.update(entity)
            Result.Success(tv)
        } catch (e: Exception) {
            Result.Error("Failed to update TV", e)
        }
    }

    override suspend fun deleteTv(tvId: Long): Result<Unit> {
        return try {
            savedTvDao.deleteById(tvId)
            Result.Success(Unit)
        } catch (e: Exception) {
            Result.Error("Failed to delete TV", e)
        }
    }

    override suspend fun updateLastConnected(tvId: Long): Result<Unit> {
        return try {
            savedTvDao.updateLastConnected(tvId, System.currentTimeMillis())
            Result.Success(Unit)
        } catch (e: Exception) {
            Result.Error("Failed to update last connected", e)
        }
    }

    private fun toEntity(tv: SavedTv): SavedTvEntity {
        return SavedTvEntity(
            id = tv.id,
            name = tv.name,
            brand = tv.brand,
            model = tv.model,
            connectionType = tv.connectionType.name.lowercase(),
            ipAddress = tv.ipAddress,
            macAddress = tv.macAddress,
            port = tv.port,
            pairingToken = tv.pairingToken,
            irBrandCode = tv.irBrandCode,
            irModelIndex = tv.irModelIndex,
            lastConnectedAt = tv.lastConnectedAt,
            autoReconnect = tv.autoReconnect,
            sortOrder = tv.sortOrder,
            createdAt = tv.createdAt,
            updatedAt = tv.updatedAt
        )
    }

    private fun toDomain(entity: SavedTvEntity): SavedTv {
        return SavedTv(
            id = entity.id,
            name = entity.name,
            brand = entity.brand,
            model = entity.model,
            connectionType = SavedTv.ConnectionType.valueOf(entity.connectionType.uppercase()),
            ipAddress = entity.ipAddress,
            macAddress = entity.macAddress,
            port = entity.port,
            pairingToken = entity.pairingToken,
            irBrandCode = entity.irBrandCode,
            irModelIndex = entity.irModelIndex,
            lastConnectedAt = entity.lastConnectedAt,
            autoReconnect = entity.autoReconnect,
            sortOrder = entity.sortOrder,
            createdAt = entity.createdAt,
            updatedAt = entity.updatedAt
        )
    }
}

@Singleton
class IrRepositoryImpl @Inject constructor(
    private val db: AppDatabase,
    private val irCodeSetDao: IrCodeSetDao,
) : IrRepository {

    private val json = Json { ignoreUnknownKeys = true }

    override fun getCodeSet(brand: String): Flow<IrCodeSet?> {
        return irCodeSetDao.getByBrand(brand).map { entity ->
            entity?.let { toDomain(it) }
        }
    }

    override fun getAllBrands(): Flow<List<String>> {
        return irCodeSetDao.getAllBrands()
    }

    override suspend fun saveCodeSet(codeSet: IrCodeSet): Result<IrCodeSet> {
        return try {
            val entity = toEntity(codeSet)
            val id = irCodeSetDao.insert(entity)
            Result.Success(codeSet.copy(id = id))
        } catch (e: Exception) {
            Result.Error("Failed to save IR code set", e)
        }
    }

    override suspend fun testIrCode(tv: SavedTv, codeIndex: Int): IrTestResult {
        // TODO: Implement actual IR transmission via ConsumerIrManager
        return IrTestResult.Next
    }

    override fun observeIrTestState(brand: String): Flow<IrTestState> {
        // TODO: Implement state observation during IR testing
        return flowOf(IrTestState.Exhausted(brand))
    }

    private fun toEntity(codeSet: IrCodeSet): IrCodeSetEntity {
        return IrCodeSetEntity(
            id = codeSet.id,
            brand = codeSet.brand,
            codesJson = json.encodeToString(codeSet.codes),
            source = codeSet.source.name.lowercase(),
            createdAt = codeSet.createdAt,
            updatedAt = codeSet.updatedAt
        )
    }

    private fun toDomain(entity: IrCodeSetEntity): IrCodeSet {
        return IrCodeSet(
            id = entity.id,
            brand = entity.brand,
            codes = json.decodeFromString(entity.codesJson),
            source = IrCodeSet.Source.valueOf(entity.source.uppercase()),
            createdAt = entity.createdAt,
            updatedAt = entity.updatedAt
        )
    }
}

@Singleton
class CastingRepositoryImpl @Inject constructor(
    private val db: AppDatabase,
    private val castingSessionDao: CastingSessionDao,
) : CastingRepository {

    override suspend fun startCasting(
        tv: SavedTv,
        mediaType: CastingSession.MediaType,
        sourceUri: String,
        quality: String?
    ): Result<CastingSession> {
        return try {
            val session = CastingSession(
                tvId = tv.id,
                mediaType = mediaType,
                sourceUri = sourceUri,
                quality = quality,
                startedAt = System.currentTimeMillis(),
                endedAt = null,
                status = CastingSession.Status.ACTIVE,
                errorMessage = null
            )
            val entity = toEntity(session)
            val id = castingSessionDao.insert(entity)
            Result.Success(session.copy(id = id))
        } catch (e: Exception) {
            Result.Error("Failed to start casting", e)
        }
    }

    override suspend fun stopCasting(sessionId: Long): Result<Unit> {
        return try {
            val session = castingSessionDao.getById(sessionId).first()
            session?.let {
                val updated = it.copy(
                    endedAt = System.currentTimeMillis(),
                    status = CastingSession.Status.ENDED.name.lowercase()
                )
                castingSessionDao.update(updated)
            }
            Result.Success(Unit)
        } catch (e: Exception) {
            Result.Error("Failed to stop casting", e)
        }
    }

    override fun getActiveSessions(): Flow<List<CastingSession>> {
        return castingSessionDao.getActiveSessions().map { entities ->
            entities.map { toDomain(it) }
        }
    }

    override fun getSessionsForTv(tvId: Long): Flow<List<CastingSession>> {
        return castingSessionDao.getByTvId(tvId).map { entities ->
            entities.map { toDomain(it) }
        }
    }

    private fun toEntity(session: CastingSession): CastingSessionEntity {
        return CastingSessionEntity(
            id = session.id,
            tvId = session.tvId,
            mediaType = session.mediaType.name.lowercase(),
            sourceUri = session.sourceUri,
            quality = session.quality,
            startedAt = session.startedAt,
            endedAt = session.endedAt,
            status = session.status.name.lowercase(),
            errorMessage = session.errorMessage,
            createdAt = session.createdAt
        )
    }

    private fun toDomain(entity: CastingSessionEntity): CastingSession {
        return CastingSession(
            id = entity.id,
            tvId = entity.tvId,
            mediaType = CastingSession.MediaType.valueOf(entity.mediaType.uppercase()),
            sourceUri = entity.sourceUri,
            quality = entity.quality,
            startedAt = entity.startedAt,
            endedAt = entity.endedAt,
            status = CastingSession.Status.valueOf(entity.status.uppercase()),
            errorMessage = entity.errorMessage,
            createdAt = entity.createdAt
        )
    }
}

@Singleton
class SettingsRepositoryImpl @Inject constructor(
    private val db: AppDatabase,
    private val appSettingsDao: AppSettingsDao,
) : SettingsRepository {

    private val json = Json { ignoreUnknownKeys = true }

    override fun getSettings(): Flow<AppSettings> {
        return appSettingsDao.getAll().map { entities ->
            val map = entities.associate { it.key to it.value }
            AppSettings(
                theme = parseTheme(map["theme"] ?: "system"),
                hapticFeedback = map["haptic_feedback"]?.toBoolean() ?: true,
                vibrationOnClick = map["vibration_on_click"]?.toBoolean() ?: true,
                analyticsOptIn = map["analytics_opt_in"]?.toBoolean() ?: false,
                irDatabaseVersion = map["ir_database_version"] ?: "1.0",
                lastDiscoveryScan = map["last_discovery_scan"]?.toLong() ?: 0
            )
        }
    }

    override suspend fun updateSetting(key: String, value: Any): Result<Unit> {
        return try {
            val jsonValue = when (value) {
                is String -> "\"$value\""
                is Boolean -> value.toString()
                is Number -> value.toString()
                else -> json.encodeToString(value)
            }
            appSettingsDao.insert(AppSettingsEntity(key, jsonValue))
            Result.Success(Unit)
        } catch (e: Exception) {
            Result.Error("Failed to update setting", e)
        }
    }

    override suspend fun resetToDefaults(): Result<Unit> {
        return try {
            val defaults = AppSettings()
            updateSetting("theme", defaults.theme.name.lowercase())
            updateSetting("haptic_feedback", defaults.hapticFeedback)
            updateSetting("vibration_on_click", defaults.vibrationOnClick)
            updateSetting("analytics_opt_in", defaults.analyticsOptIn)
            updateSetting("ir_database_version", defaults.irDatabaseVersion)
            updateSetting("last_discovery_scan", defaults.lastDiscoveryScan)
            Result.Success(Unit)
        } catch (e: Exception) {
            Result.Error("Failed to reset settings", e)
        }
    }

    private fun parseTheme(value: String): AppSettings.Theme {
        return AppSettings.Theme.values().firstOrNull { it.name.lowercase() == value.lowercase() }
            ?: when (value.lowercase()) {
                "adam" -> AppSettings.Theme.ADAM
                "dincy" -> AppSettings.Theme.DINCY
                else -> AppSettings.Theme.SYSTEM
            }
    }
}