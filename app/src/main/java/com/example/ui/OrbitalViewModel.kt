package com.example.ui

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.LeaderboardEntry
import com.example.data.OrbitalRepository
import com.example.data.PilotProfile
import com.example.data.RunRecord
import com.example.data.ShipCatalog
import com.example.data.ShipSkin
import com.example.data.UiState
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class OrbitalViewModel(
    private val repository: OrbitalRepository,
    private val currentUserId: String,
    private val defaultDisplayName: String?
) : ViewModel() {

    val profileState: StateFlow<UiState<PilotProfile>> = repository.observeProfile(currentUserId)
        .map<PilotProfile?, UiState<PilotProfile>> { profile ->
            UiState.Success(
                profile ?: PilotProfile(
                    id = currentUserId,
                    userId = currentUserId,
                    callsign = defaultDisplayName?.trim()?.take(24)?.ifEmpty { "NovaPilot" } ?: "NovaPilot"
                )
            )
        }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            Log.w(TAG, "Error observing pilot profile", rootError)
            emit(UiState.Error(rootError.message ?: "Failed to load pilot profile"))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = UiState.Loading
        )

    val leaderboardState: StateFlow<UiState<List<LeaderboardEntry>>> = repository.observeLeaderboard()
        .map<List<LeaderboardEntry>, UiState<List<LeaderboardEntry>>> { UiState.Success(it) }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            Log.w(TAG, "Error observing leaderboard", rootError)
            emit(UiState.Error(rootError.message ?: "Failed to load leaderboard"))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = UiState.Loading
        )

    val recentRunsState: StateFlow<UiState<List<RunRecord>>> = repository.observeRecentRuns(currentUserId)
        .map<List<RunRecord>, UiState<List<RunRecord>>> { UiState.Success(it) }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            Log.w(TAG, "Error observing recent runs", rootError)
            emit(UiState.Error(rootError.message ?: "Failed to load flight logs"))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = UiState.Loading
        )

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    private val _isSavingRun = MutableStateFlow(false)
    val isSavingRun: StateFlow<Boolean> = _isSavingRun.asStateFlow()

    init {
        viewModelScope.launch {
            repository.ensureProfileExists(currentUserId, defaultDisplayName)
                .onFailure { err ->
                    Log.w(TAG, "Initial profile bootstrap warning: ${err.message}")
                }
        }
    }

    fun currentProfileOrDefault(): PilotProfile {
        return (profileState.value as? UiState.Success)?.data ?: PilotProfile(
            id = currentUserId,
            userId = currentUserId,
            callsign = defaultDisplayName?.trim()?.take(24)?.ifEmpty { "NovaPilot" } ?: "NovaPilot"
        )
    }

    fun currentEquippedSkin(): ShipSkin {
        val id = currentProfileOrDefault().equippedSkinId
        return ShipCatalog.findById(id)
    }

    fun saveCompletedRun(
        score: Long,
        sector: Int,
        maxCombo: Int,
        stardustEarned: Long,
        skinId: String,
        durationSec: Long
    ) {
        viewModelScope.launch {
            _isSavingRun.value = true
            val current = (profileState.value as? UiState.Success)?.data
            val result = repository.recordRun(
                userId = currentUserId,
                currentProfile = current,
                score = score,
                sector = sector.toLong(),
                maxCombo = maxCombo.toLong(),
                stardustEarned = stardustEarned,
                skinId = skinId,
                durationSec = durationSec
            )
            _isSavingRun.value = false
            result.onFailure { err ->
                _statusMessage.value = err.localizedMessage ?: "Could not sync flight to cloud"
            }
        }
    }

    fun selectOrUnlockSkin(skin: ShipSkin) {
        val profile = (profileState.value as? UiState.Success)?.data ?: return
        val unlocked = skin.id in profile.unlockedSkinIds
        if (!unlocked && profile.stardust < skin.cost) {
            _statusMessage.value = "Need ${skin.cost - profile.stardust} more stardust to unlock ${skin.name}"
            return
        }
        viewModelScope.launch {
            repository.unlockOrEquipSkin(currentUserId, profile, skin)
                .onSuccess {
                    _statusMessage.value = if (unlocked) {
                        "${skin.name} equipped"
                    } else {
                        "${skin.name} unlocked and equipped!"
                    }
                }
                .onFailure { err ->
                    _statusMessage.value = err.localizedMessage ?: "Failed to update hangar"
                }
        }
    }

    fun updateCallsign(newCallsign: String) {
        val trimmed = newCallsign.trim()
        if (trimmed.isEmpty() || trimmed.length > 24) {
            _statusMessage.value = "Callsign must be 1 to 24 characters"
            return
        }
        viewModelScope.launch {
            repository.updateCallsign(currentUserId, trimmed)
                .onSuccess {
                    _statusMessage.value = "Callsign updated to $trimmed"
                }
                .onFailure { err ->
                    _statusMessage.value = err.localizedMessage ?: "Failed to update callsign"
                }
        }
    }

    fun clearStatusMessage() {
        _statusMessage.value = null
    }

    private companion object {
        const val TAG = "OrbitalVM"
        const val STOP_TIMEOUT_MILLIS = 5000L
    }
}
