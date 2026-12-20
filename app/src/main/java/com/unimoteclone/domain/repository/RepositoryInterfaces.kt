package com.unimoteclone.domain.repository

import com.unimoteclone.domain.model.DiscoveredTv
import com.unimoteclone.domain.model.IrCodeSet
import com.unimoteclone.domain.model.IrTestResult
import com.unimoteclone.domain.model.IrTestState
import com.unimoteclone.domain.model.SavedTv
import com.unimoteclone.domain.model.CastingSession
import com.unimoteclone.domain.model.AppSettings
import com.unimoteclone.domain.model.RemoteCommand
import com.unimoteclone.domain.model.Result
import kotlinx.coroutines.flow.Flow

interface TvRepository {
    suspend fun discoverWifiTvs(timeoutMs: Long = 5000): Result<List<DiscoveredTv>>
    suspend fun pairWithTv(tv: DiscoveredTv): Result<SavedTv>
    /** Android TV / Google TV: starts pairing until the TV shows a code. */
    suspend fun beginAndroidTvPairing(tv: DiscoveredTv): Result<Unit>
    /** Android TV / Google TV: finishes pairing with the code shown on the TV. */
    suspend fun completeAndroidTvPairing(tv: DiscoveredTv, pairingCode: String): Result<SavedTv>
    fun cancelAndroidTvPairing()
    suspend fun saveTv(tv: SavedTv): Result<SavedTv>
    suspend fun autoReconnect(): Result<SavedTv?>
    suspend fun connect(tv: SavedTv): Result<Unit>
    suspend fun sendRemoteCommand(tv: SavedTv, cmd: RemoteCommand): Result<Unit>
    suspend fun startTextInput(tv: SavedTv, text: String): Result<Unit>
    fun getSavedTvs(): Flow<List<SavedTv>>
    suspend fun updateTv(tv: SavedTv): Result<SavedTv>
    suspend fun deleteTv(tvId: Long): Result<Unit>
    suspend fun updateLastConnected(tvId: Long): Result<Unit>
}

interface IrRepository {
    fun getCodeSet(brand: String): Flow<IrCodeSet?>
    fun getAllBrands(): Flow<List<String>>
    suspend fun saveCodeSet(codeSet: IrCodeSet): Result<IrCodeSet>
    suspend fun testIrCode(tv: SavedTv, codeIndex: Int): IrTestResult
    fun observeIrTestState(brand: String): Flow<IrTestState>
}

interface CastingRepository {
    suspend fun startCasting(tv: SavedTv, mediaType: CastingSession.MediaType, sourceUri: String, quality: String?): Result<CastingSession>
    suspend fun stopCasting(sessionId: Long): Result<Unit>
    fun getActiveSessions(): Flow<List<CastingSession>>
    fun getSessionsForTv(tvId: Long): Flow<List<CastingSession>>
}

interface SettingsRepository {
    fun getSettings(): Flow<AppSettings>
    suspend fun updateSetting(key: String, value: Any): Result<Unit>
    suspend fun resetToDefaults(): Result<Unit>
}