package com.unimoteclone.presentation.screen.remote

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.unimoteclone.domain.model.RemoteCommand
import com.unimoteclone.domain.model.Result
import com.unimoteclone.domain.model.SavedTv
import com.unimoteclone.domain.repository.TvRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class RemoteViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val repository: TvRepository
) : ViewModel() {

    val tvId: Long = savedStateHandle.get<Long>("tvId") ?: 0L

    var tv by mutableStateOf<SavedTv?>(null)
        private set

    var isConnected by mutableStateOf(false)
        private set

    var isConnecting by mutableStateOf(true)
        private set

    var errorMessage by mutableStateOf<String?>(null)
        private set

    /** True while typed text is on its way to the TV. */
    var isSendingText by mutableStateOf(false)
        private set

    /** Last text-send failure, shown inside the phone-keyboard sheet. */
    var textError by mutableStateOf<String?>(null)
        private set

    private var connectJob: Job? = null

    init {
        viewModelScope.launch {
            val found = repository.getSavedTvs().first().firstOrNull { it.id == tvId }
            tv = found
            if (found == null) {
                isConnecting = false
                errorMessage = "This TV is no longer saved. Pair it again from the scan screen."
            } else {
                repository.updateLastConnected(tvId)
                connect()
            }
        }
    }

    /** Opens (or re-opens) the live connection to the TV. */
    fun connect() {
        val target = tv ?: return
        connectJob?.cancel()
        isConnecting = true
        connectJob = viewModelScope.launch {
            when (val result = repository.connect(target)) {
                is Result.Success -> {
                    isConnected = true
                    isConnecting = false
                    errorMessage = null
                }

                is Result.Error -> {
                    isConnected = false
                    isConnecting = false
                    errorMessage = result.message
                }
            }
        }
    }

    /** Sends one remote key over the TV's local protocol. */
    fun sendCommand(command: RemoteCommand) {
        val target = tv ?: return
        viewModelScope.launch {
            when (val result = repository.sendRemoteCommand(target, command)) {
                is Result.Success -> {
                    isConnected = true
                    isConnecting = false
                    errorMessage = null
                }

                is Result.Error -> {
                    isConnected = false
                    isConnecting = false
                    errorMessage = result.message
                }
            }
        }
    }

    fun clearTextError() {
        textError = null
    }

    /**
     * Types [text] into the field that is focused on the TV, optionally
     * pressing OK afterwards to submit it (like the Done key on the TV's
     * on-screen keyboard). [onResult] reports whether everything was sent.
     */
    fun sendText(
        text: String,
        pressEnter: Boolean = false,
        onResult: (Boolean) -> Unit = {}
    ) {
        val target = tv ?: return
        if (text.isEmpty() && !pressEnter) return
        if (isSendingText) return
        viewModelScope.launch {
            isSendingText = true
            textError = null
            var failure: String? = null

            if (text.isNotEmpty()) {
                when (val result = repository.sendRemoteCommand(target, RemoteCommand.TextInput(text))) {
                    is Result.Success -> {
                        isConnected = true
                        isConnecting = false
                        errorMessage = null
                    }

                    is Result.Error -> {
                        failure = result.message
                        isConnected = false
                        isConnecting = false
                        errorMessage = result.message
                    }
                }
            }

            if (failure == null && pressEnter) {
                when (val result = repository.sendRemoteCommand(target, RemoteCommand.KeyPress(RemoteCommand.Key.OK))) {
                    is Result.Success -> {
                        isConnected = true
                        isConnecting = false
                        errorMessage = null
                    }

                    is Result.Error -> {
                        failure = result.message
                        isConnected = false
                        isConnecting = false
                        errorMessage = result.message
                    }
                }
            }

            textError = failure
            isSendingText = false
            onResult(failure == null)
        }
    }
}
