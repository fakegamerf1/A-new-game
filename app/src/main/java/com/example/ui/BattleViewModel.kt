package com.example.ui

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.GameRepository
import com.example.data.MapTheme
import com.example.data.MatchRoom
import com.example.data.WeaponType
import com.example.game.CombatSimulator
import com.example.game.HudSnapshot
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch

class BattleViewModel(
  private val repository: GameRepository,
  private val currentUserId: String,
  private val room: MatchRoom,
  private val callsign: String,
  initialWeapon: WeaponType,
  sensitivity: Float,
) : ViewModel() {

  private var hasCreatedPlayerDoc = false
  private val processedHitIds = mutableSetOf<String>()
  private var resultRecorded = false

  val simulator: CombatSimulator =
    CombatSimulator(
      localUid = currentUserId,
      localCallsign = callsign,
      mapTheme = MapTheme.fromCode(room.mapName),
      seed = room.zoneSeed,
      initialWeapon = initialWeapon,
      sensitivity = sensitivity,
      humanCount = room.memberUids.size.coerceAtLeast(1),
      botCount = room.botCount.toInt().coerceAtLeast(1),
      onHitRemoteHuman = { targetUid, damage, weapon, headshot ->
        viewModelScope.launch {
          repository.sendHitEvent(
            roomId = room.id,
            targetId = targetUid,
            memberUids = room.memberUids,
            damage = damage,
            weapon = weapon,
            headshot = headshot,
          )
        }
      },
      onSyncLocalState = { x, y, z, yaw, pitch, hp, armor, kills, alive, firing, crouching, weapon ->
        val initialCreate = !hasCreatedPlayerDoc
        hasCreatedPlayerDoc = true
        viewModelScope.launch {
          val res =
            repository.upsertPlayerState(
              roomId = room.id,
              memberUids = room.memberUids,
              callsign = callsign,
              x = x,
              y = y,
              z = z,
              yaw = yaw,
              pitch = pitch,
              hp = hp,
              armor = armor,
              kills = kills,
              alive = alive,
              firing = firing,
              crouching = crouching,
              weapon = weapon,
              isInitialCreate = initialCreate,
            )
          if (res.isFailure && !initialCreate) {
            // Reset flag in case document didn't exist yet
            hasCreatedPlayerDoc = false
          }
        }
      },
      onMatchFinished = { victory, placement, kills, damage, winnerId, winnerName ->
        if (!resultRecorded) {
          resultRecorded = true
          viewModelScope.launch {
            repository.recordMatchResult(kills, damage, victory, placement)
            if (victory) {
              repository.finishMatchRoom(room.id, winnerId, winnerName)
            }
          }
        }
      },
    )

  private val _hudState = MutableStateFlow(simulator.snapshotForHud())
  val hudState: StateFlow<HudSnapshot> = _hudState.asStateFlow()

  init {
    startHudPolling()
    observeRemoteHumanStates()
    observeIncomingCombatHits()
  }

  private fun startHudPolling() {
    viewModelScope.launch {
      while (true) {
        _hudState.value = simulator.snapshotForHud()
        delay(40L)
      }
    }
  }

  private fun observeRemoteHumanStates() {
    if (room.memberUids.size <= 1) return
    viewModelScope.launch {
      repository
        .observeMatchPlayers(room.id)
        .catch { error ->
          val firestoreError =
            generateSequence(error) { it.cause }
              .filterIsInstance<FirebaseFirestoreException>()
              .firstOrNull()
          if (firestoreError == null && error is CancellationException) throw error
          Log.w(TAG, "Error observing match players", firestoreError ?: error)
        }
        .collect { players ->
          simulator.updateRemotePlayers(players)
        }
    }
  }

  private fun observeIncomingCombatHits() {
    if (room.memberUids.size <= 1) return
    viewModelScope.launch {
      repository
        .observeIncomingHits(room.id)
        .catch { error ->
          val firestoreError =
            generateSequence(error) { it.cause }
              .filterIsInstance<FirebaseFirestoreException>()
              .firstOrNull()
          if (firestoreError == null && error is CancellationException) throw error
          Log.w(TAG, "Error observing combat hits", firestoreError ?: error)
        }
        .collect { hits ->
          for (hit in hits) {
            if (hit.id.isNotBlank() && processedHitIds.add(hit.id)) {
              simulator.applyIncomingHit(
                attackerName = "Operator",
                damage = hit.damage.toInt(),
                weapon = WeaponType.fromCode(hit.weapon),
                headshot = hit.headshot,
              )
            }
          }
        }
    }
  }

  fun onExitEarly() {
    if (!resultRecorded) {
      resultRecorded = true
      val snap = simulator.snapshotForHud()
      viewModelScope.launch {
        repository.recordMatchResult(
          killsEarned = snap.kills,
          damageDealt = snap.damageDealt,
          won = false,
          placement = snap.aliveCount.coerceAtLeast(2),
        )
      }
    }
  }

  private companion object {
    const val TAG = "BattleVM"
  }
}
