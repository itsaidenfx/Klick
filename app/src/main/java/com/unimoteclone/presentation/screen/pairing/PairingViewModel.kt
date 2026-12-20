package com.unimoteclone.presentation.screen.pairing

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.unimoteclone.data.network.AndroidTvProtocol
import com.unimoteclone.data.network.TvPairingCodeException
import com.unimoteclone.data.network.TvPairingRejectedException
import com.unimoteclone.data.network.TvPairingTimeoutException
import com.unimoteclone.data.network.TvProtocol
import com.unimoteclone.data.network.protocolForBrand
import com.unimoteclone.domain.model.DiscoveredTv
import com.unimoteclone.domain.model.PairingState
import com.unimoteclone.domain.model.Result
import com.unimoteclone.domain.repository.TvRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class PairingViewModel @Inject constructor(
    private val savedStateHandle: SavedStateHandle,
    private val repository: TvRepository
) : ViewModel() {

    private fun arg(key: String): String {
        val value = savedStateHandle.get<String>(key).orEmpty()
        // Empty path segments can't travel through a nav route, so the
        // discovery screen encodes blank values as "-".
        return if (value == "-") "" else value
    }

    val tvName: String = arg("tvName")
    val tvIp: String = arg("tvIp")
    val tvBrand: String = arg("tvBrand")
    val tvMac: String = arg("tvMac")
    val tvService: String = arg("tvService")
    val tvPort: Int = savedStateHandle.get<Int>("tvPort")?.takeIf { it > 0 } ?: defaultPort(tvBrand)

    /** True for Android TV / Google TV, which pairs with an on-screen code. */
    val needsCode: Boolean = protocolForBrand(tvBrand) == TvProtocol.ANDROID_TV

    private val discoveredTv = DiscoveredTv(
        name = tvName,
        brand = tvBrand,
        ipAddress = tvIp,
        macAddress = tvMac,
        port = tvPort,
        serviceType = tvService
    )

    var state by mutableStateOf<PairingState>(PairingState.Waiting(null, tvName))
        private set

    var pairedTvId by mutableStateOf<Long?>(null)
        private set

    /** True while the code typed for Android TV is being checked on the TV. */
    var isSubmittingCode by mutableStateOf(false)
        private set

    private var pairingJob: Job? = null

    init {
        startPairing()
    }

    fun startPairing() {
        pairingJob?.cancel()
        pairedTvId = null
        isSubmittingCode = false
        state = PairingState.Waiting(null, tvName)
        pairingJob = viewModelScope.launch {
            if (needsCode) {
                // Android TV: handshake until the TV displays its code.
                when (val result = repository.beginAndroidTvPairing(discoveredTv)) {
                    is Result.Success -> state = PairingState.EnterCode(tvName)
                    is Result.Error -> state = toFailureState(result)
                }
            } else {
                // Samsung/LG show an Allow prompt; Roku just checks reachability.
                when (val result = repository.pairWithTv(discoveredTv)) {
                    is Result.Success -> {
                        pairedTvId = result.value.id
                        state = PairingState.Confirmed
                    }

                    is Result.Error -> state = toFailureState(result)
                }
            }
        }
    }

    /** Called with the 6-character code shown on an Android TV / Google TV. */
    fun submitCode(code: String) {
        val normalized = code.trim().uppercase()
        if (isSubmittingCode || normalized.length != 6 || normalized.any { it !in HEX_DIGITS }) return

        pairingJob?.cancel()
        isSubmittingCode = true
        pairingJob = viewModelScope.launch {
            when (val result = repository.completeAndroidTvPairing(discoveredTv, normalized)) {
                is Result.Success -> {
                    isSubmittingCode = false
                    pairedTvId = result.value.id
                    state = PairingState.Confirmed
                }

                is Result.Error -> {
                    if (result.cause is TvPairingCodeException) {
                        // A wrong code closes that pairing attempt on the TV, so
                        // start a fresh handshake and keep the hint inline.
                        val message = result.message
                            ?: "That code didn't match. Check the code on your TV and try again."
                        when (val restarted = repository.beginAndroidTvPairing(discoveredTv)) {
                            is Result.Success -> {
                                isSubmittingCode = false
                                state = PairingState.EnterCode(tvName, message)
                            }

                            is Result.Error -> {
                                isSubmittingCode = false
                                state = toFailureState(restarted)
                            }
                        }
                    } else {
                        isSubmittingCode = false
                        state = toFailureState(result)
                    }
                }
            }
        }
    }

    fun cancel() {
        pairingJob?.cancel()
        isSubmittingCode = false
        // Close any open pairing socket so the TV drops its prompt.
        repository.cancelAndroidTvPairing()
    }

    override fun onCleared() {
        // Leaving the screen with the system back button also closes the
        // pairing socket, so the TV's code prompt disappears.
        pairingJob?.cancel()
        repository.cancelAndroidTvPairing()
        super.onCleared()
    }

    private fun toFailureState(result: Result.Error): PairingState = when (result.cause) {
        is TvPairingTimeoutException -> PairingState.Timeout
        is TvPairingRejectedException -> PairingState.Rejected
        else -> PairingState.Error(result.message)
    }

    private fun defaultPort(brand: String): Int = when (protocolForBrand(brand)) {
        TvProtocol.SAMSUNG -> 8002
        TvProtocol.LG -> 3000
        TvProtocol.ROKU -> 8060
        TvProtocol.ANDROID_TV -> AndroidTvProtocol.REMOTE_PORT
    }

    private companion object {
        const val HEX_DIGITS = "0123456789ABCDEF"
    }
}
