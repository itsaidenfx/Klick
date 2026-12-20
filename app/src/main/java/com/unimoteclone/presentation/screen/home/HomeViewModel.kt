package com.unimoteclone.presentation.screen.home

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.unimoteclone.domain.model.Result
import com.unimoteclone.domain.model.SavedTv
import com.unimoteclone.domain.repository.TvRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.InetSocketAddress
import java.net.Socket
import javax.inject.Inject

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val tvRepository: TvRepository
) : ViewModel() {

    val savedTvs: StateFlow<List<SavedTv>> = tvRepository.getSavedTvs()
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /**
     * Whether each saved TV answers on its saved address right now. A TV in
     * standby doesn't answer, which is exactly what the status is for.
     */
    var reachable by mutableStateOf<Map<Long, Boolean>>(emptyMap())
        private set

    var isChecking by mutableStateOf(false)
        private set

    /** The TV currently being woken with Wake-on-LAN, if any. */
    var wakingId by mutableStateOf<Long?>(null)
        private set

    /** One-line result of the last Wake attempt, shown under the header. */
    var wakeMessage by mutableStateOf<String?>(null)
        private set

    private var lastSignature: List<String> = emptyList()

    init {
        viewModelScope.launch {
            savedTvs.collect { tvs ->
                // Only probe when the set of TVs or their addresses changed;
                // renames and auto-connect toggles shouldn't re-ping the LAN.
                val signature = tvs.map { "${it.id}:${it.ipAddress}:${it.port}" }
                if (signature != lastSignature) {
                    lastSignature = signature
                    refreshReachability(tvs)
                }
            }
        }
    }

    /** Probes every saved TV with a short TCP connect so the list shows online/offline. */
    fun refreshReachability(tvs: List<SavedTv> = savedTvs.value) {
        if (tvs.isEmpty()) {
            reachable = emptyMap()
            return
        }
        viewModelScope.launch {
            isChecking = true
            val result = withContext(Dispatchers.IO) {
                tvs.map { tv -> tv.id to isReachable(tv) }.toMap()
            }
            reachable = result
            isChecking = false
        }
    }

    private fun isReachable(tv: SavedTv): Boolean {
        val ip = tv.ipAddress?.takeIf { it.isNotBlank() } ?: return false
        val port = tv.port.takeIf { it in 1..65535 } ?: return false
        return try {
            Socket().use { socket ->
                socket.connect(InetSocketAddress(ip, port), 700)
                true
            }
        } catch (_: Exception) {
            false
        }
    }

    fun renameTv(tv: SavedTv, newName: String) {
        val name = newName.trim()
        if (name.isEmpty() || name == tv.name) return
        viewModelScope.launch {
            tvRepository.updateTv(tv.copy(name = name))
        }
    }

    fun setAutoReconnect(tv: SavedTv, enabled: Boolean) {
        if (tv.autoReconnect == enabled) return
        viewModelScope.launch {
            tvRepository.updateTv(tv.copy(autoReconnect = enabled))
        }
    }

    fun forgetTv(tv: SavedTv) {
        if (tv.id == 0L) return
        viewModelScope.launch {
            tvRepository.deleteTv(tv.id)
            reachable = reachable - tv.id
        }
    }

    /**
     * Sends Wake-on-LAN to a TV in standby. [onDone] runs on the main thread
     * with whether the TV answered, so the caller can open the remote.
     */
    fun wakeTv(tv: SavedTv, onDone: (Boolean) -> Unit) {
        if (wakingId != null) return
        wakingId = tv.id
        wakeMessage = null
        viewModelScope.launch {
            val ok = when (val result = tvRepository.wakeTv(tv)) {
                is Result.Success -> true
                is Result.Error -> {
                    wakeMessage = result.message
                    false
                }
            }
            wakingId = null
            refreshReachability()
            onDone(ok)
        }
    }

    fun clearWakeMessage() {
        wakeMessage = null
    }
}
