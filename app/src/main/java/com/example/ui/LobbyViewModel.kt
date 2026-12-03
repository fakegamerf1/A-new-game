package com.example.ui

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.GameMode
import com.example.data.GameRepository
import com.example.data.LeaderboardEntry
import com.example.data.MapTheme
import com.example.data.MatchRoom
import com.example.data.UiState
import com.example.data.UserProfile
import com.example.data.WeaponType
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface MatchmakingUiState {
  data object Idle : MatchmakingUiState
  data object Searching : MatchmakingUiState
  data class WaitingLobby(val room: MatchRoom, val countdownSec: Int) : MatchmakingUiState
  data class ReadyToDeploy(val room: MatchRoom) : MatchmakingUiState
  data class Error(val message: String) : MatchmakingUiState
}

class LobbyViewModel(
  private val repository: GameRepository,
  val currentUserId: String,
  private val defaultDisplayName: String?,
) : ViewModel() {

  val profileState: StateFlow<UiState<UserProfile?>> =
    repository
      .observeUserProfile(currentUserId)
      .map<UserProfile?, UiState<UserProfile?>> { UiState.Success(it) }
      .catch { error ->
        val firestoreError =
          generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val rootError = firestoreError ?: error
        Log.w(TAG, "Error observing user profile", rootError)
        emit(UiState.Error(rootError.message ?: "Failed to load profile"))
      }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = UiState.Loading,
      )

  val leaderboardState: StateFlow<UiState<List<LeaderboardEntry>>> =
    repository
      .observeLeaderboard()
      .map<List<LeaderboardEntry>, UiState<List<LeaderboardEntry>>> { UiState.Success(it) }
      .catch { error ->
        val firestoreError =
          generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val rootError = firestoreError ?: error
        Log.w(TAG, "Error observing leaderboard", rootError)
        emit(UiState.Error(rootError.message ?: "Failed to load leaderboard"))
      }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = UiState.Loading,
      )

  private val _selectedMode = MutableStateFlow(GameMode.SOLO)
  val selectedMode: StateFlow<GameMode> = _selectedMode.asStateFlow()

  private val _selectedMap = MutableStateFlow(MapTheme.ERANGEL_OUTPOST)
  val selectedMap: StateFlow<MapTheme> = _selectedMap.asStateFlow()

  private val _matchmakingState = MutableStateFlow<MatchmakingUiState>(MatchmakingUiState.Idle)
  val matchmakingState: StateFlow<MatchmakingUiState> = _matchmakingState.asStateFlow()

  private val _feedbackMessage = MutableStateFlow<String?>(null)
  val feedbackMessage: StateFlow<String?> = _feedbackMessage.asStateFlow()

  private var roomObserverJob: Job? = null
  private var countdownJob: Job? = null

  init {
    viewModelScope.launch {
      repository.ensureUserProfile(defaultDisplayName)
    }
  }

  fun selectMode(mode: GameMode) {
    _selectedMode.value = mode
  }

  fun selectMap(mapTheme: MapTheme) {
    _selectedMap.value = mapTheme
  }

  fun clearFeedback() {
    _feedbackMessage.value = null
  }

  fun saveLoadoutPreferences(callsign: String, weapon: WeaponType, sensitivity: Double) {
    val trimmed = callsign.trim()
    if (trimmed.length !in 3..20) {
      _feedbackMessage.value = "Callsign must be 3 to 20 characters."
      return
    }
    viewModelScope.launch {
      val result = repository.updatePreferences(trimmed, weapon, sensitivity)
      _feedbackMessage.value =
        if (result.isSuccess) "Loadout & sensitivity synced."
        else result.exceptionOrNull()?.localizedMessage ?: "Failed to save preferences."
    }
  }

  fun startMatchmaking() {
    if (_matchmakingState.value is MatchmakingUiState.Searching ||
      _matchmakingState.value is MatchmakingUiState.WaitingLobby
    ) {
      return
    }
    _matchmakingState.value = MatchmakingUiState.Searching
    viewModelScope.launch {
      val res = repository.findOrCreateMatchRoom(_selectedMode.value, _selectedMap.value)
      res.fold(
        onSuccess = { room ->
          observeWaitingRoom(room)
        },
        onFailure = { err ->
          _matchmakingState.value =
            MatchmakingUiState.Error(err.localizedMessage ?: "Matchmaking failed")
        },
      )
    }
  }

  private fun observeWaitingRoom(initialRoom: MatchRoom) {
    roomObserverJob?.cancel()
    countdownJob?.cancel()

    var currentSeconds = 6
    _matchmakingState.value = MatchmakingUiState.WaitingLobby(initialRoom, currentSeconds)

    roomObserverJob =
      viewModelScope.launch {
        repository
          .observeMatchRoom(initialRoom.id)
          .catch { error ->
            val firestoreError =
              generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            _matchmakingState.value =
              MatchmakingUiState.Error((firestoreError ?: error).message ?: "Room lost")
          }
          .collect { room ->
            if (room == null) {
              _matchmakingState.value = MatchmakingUiState.Idle
              countdownJob?.cancel()
              return@collect
            }
            if (room.status == "active") {
              countdownJob?.cancel()
              _matchmakingState.value = MatchmakingUiState.ReadyToDeploy(room)
            } else if (room.status == "waiting") {
              _matchmakingState.value = MatchmakingUiState.WaitingLobby(room, currentSeconds)
              if (room.humanCount >= room.maxPlayers) {
                deployNowWithBots(room)
              }
            }
          }
      }

    countdownJob =
      viewModelScope.launch {
        while (currentSeconds > 0) {
          delay(1000L)
          currentSeconds -= 1
          val state = _matchmakingState.value
          if (state is MatchmakingUiState.WaitingLobby) {
            _matchmakingState.value = state.copy(countdownSec = currentSeconds)
            if (currentSeconds == 0) {
              deployNowWithBots(state.room)
            }
          } else {
            break
          }
        }
      }
  }

  fun deployNowWithBots(room: MatchRoom) {
    countdownJob?.cancel()
    viewModelScope.launch {
      val res = repository.startMatchWithBots(room)
      res.fold(
        onSuccess = { activeRoom ->
          _matchmakingState.value = MatchmakingUiState.ReadyToDeploy(activeRoom)
        },
        onFailure = { err ->
          _matchmakingState.value =
            MatchmakingUiState.Error(err.localizedMessage ?: "Failed to launch match")
        },
      )
    }
  }

  fun cancelMatchmaking() {
    val state = _matchmakingState.value
    roomObserverJob?.cancel()
    countdownJob?.cancel()
    _matchmakingState.value = MatchmakingUiState.Idle
    if (state is MatchmakingUiState.WaitingLobby) {
      viewModelScope.launch {
        repository.leaveWaitingRoom(state.room)
      }
    }
  }

  fun resetMatchmakingAfterBattle() {
    roomObserverJob?.cancel()
    countdownJob?.cancel()
    _matchmakingState.value = MatchmakingUiState.Idle
  }

  override fun onCleared() {
    super.onCleared()
    roomObserverJob?.cancel()
    countdownJob?.cancel()
  }

  private companion object {
    const val TAG = "LobbyVM"
  }
}
