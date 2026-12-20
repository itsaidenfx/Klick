package com.unimoteclone.presentation.screen.discovery

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.unimoteclone.domain.model.DiscoveredTv
import com.unimoteclone.domain.model.DiscoveryState
import com.unimoteclone.domain.model.Result
import com.unimoteclone.domain.repository.TvRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class DiscoveryViewModel @Inject constructor(
    private val repository: TvRepository
) : ViewModel() {

    var discoveryState by mutableStateOf<DiscoveryState>(DiscoveryState.Loading)
        private set

    // Default effect: the first TV found is pre-selected, so one tap on
    // Connect is enough.
    var selectedTv by mutableStateOf<DiscoveredTv?>(null)
        private set

    private var scanJob: Job? = null

    init {
        scan()
    }

    fun scan() {
        scanJob?.cancel()
        discoveryState = DiscoveryState.Loading
        selectedTv = null
        scanJob = viewModelScope.launch {
            when (val result = repository.discoverWifiTvs()) {
                is Result.Success -> {
                    val tvs = result.value
                    if (tvs.isEmpty()) {
                        discoveryState = DiscoveryState.Empty
                        selectedTv = null
                    } else {
                        discoveryState = DiscoveryState.Success(tvs)
                        selectedTv = tvs.first()
                    }
                }

                is Result.Error -> {
                    discoveryState = DiscoveryState.Error(result.message)
                    selectedTv = null
                }
            }
        }
    }

    fun selectTv(tv: DiscoveredTv) {
        selectedTv = tv
    }
}
