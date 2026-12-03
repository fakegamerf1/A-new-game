package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class WeaponType(
  val code: String,
  val displayName: String,
  val category: String,
  val damage: Int,
  val fireRateMs: Long,
  val magSize: Int,
  val reloadMs: Long,
  val baseSpread: Float,
  val adsSpread: Float,
  val recoilKick: Float,
  val rangeMeters: Float,
  val zoomFovDeg: Float,
  val description: String,
) {
  M416(
    code = "M416",
    displayName = "M416 Tactical",
    category = "5.56mm AR",
    damage = 28,
    fireRateMs = 95L,
    magSize = 30,
    reloadMs = 1700L,
    baseSpread = 0.028f,
    adsSpread = 0.007f,
    recoilKick = 0.65f,
    rangeMeters = 190f,
    zoomFovDeg = 42f,
    description = "Balanced full-auto rifle with crisp recoil control.",
  ),
  AKM(
    code = "AKM",
    displayName = "AKM Heavy",
    category = "7.62mm AR",
    damage = 36,
    fireRateMs = 120L,
    magSize = 30,
    reloadMs = 1900L,
    baseSpread = 0.036f,
    adsSpread = 0.011f,
    recoilKick = 1.05f,
    rangeMeters = 175f,
    zoomFovDeg = 44f,
    description = "High-caliber punch for shattering Level 2 armor.",
  ),
  UMP45(
    code = "UMP45",
    displayName = "UMP-45 CQB",
    category = ".45 ACP SMG",
    damage = 23,
    fireRateMs = 75L,
    magSize = 35,
    reloadMs = 1400L,
    baseSpread = 0.022f,
    adsSpread = 0.009f,
    recoilKick = 0.42f,
    rangeMeters = 120f,
    zoomFovDeg = 48f,
    description = "Ultra-fast fire rate & tight hip-fire for compound rushes.",
  ),
  AWM(
    code = "AWM",
    displayName = "AWM Magnum",
    category = ".300 Sniper",
    damage = 92,
    fireRateMs = 950L,
    magSize = 5,
    reloadMs = 2400L,
    baseSpread = 0.018f,
    adsSpread = 0.001f,
    recoilKick = 2.4f,
    rangeMeters = 280f,
    zoomFovDeg = 22f,
    description = "Bolt-action precision rifle with 4x high-magnification optic.",
  );

  companion object {
    fun fromCode(raw: String?): WeaponType =
      entries.firstOrNull { it.code == raw } ?: M416
  }
}

enum class GameMode(val code: String, val label: String, val maxPlayers: Int) {
  SOLO("SOLO", "Classic Battle Royale", 16),
  SQUAD_ARENA("SQUAD_ARENA", "Tactical Hot-Drop", 12);

  companion object {
    fun fromCode(raw: String?): GameMode =
      entries.firstOrNull { it.code == raw } ?: SOLO
  }
}

enum class MapTheme(val code: String, val label: String, val subtitle: String) {
  ERANGEL_OUTPOST("ERANGEL_OUTPOST", "Erangel Outpost", "Coastal Pines & Military Base"),
  MIRAMAR_RUINS("MIRAMAR_RUINS", "Miramar Ruins", "Arid Canyon & Hacienda Compounds");

  companion object {
    fun fromCode(raw: String?): MapTheme =
      entries.firstOrNull { it.code == raw } ?: ERANGEL_OUTPOST
  }
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
  @DocumentId val id: String = "",
  val userId: String = "",
  val callsign: String = "Striker",
  val preferredWeapon: String = WeaponType.M416.code,
  val sensitivity: Double = 1.1,
  val matchesPlayed: Long = 0L,
  val wins: Long = 0L,
  val kills: Long = 0L,
  val totalDamage: Long = 0L,
  val rankPoints: Long = 1200L,
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class LeaderboardEntry(
  @DocumentId val id: String = "",
  val userId: String = "",
  val callsign: String = "Striker",
  val season: String = "S1",
  val wins: Long = 0L,
  val kills: Long = 0L,
  val matchesPlayed: Long = 0L,
  val rankPoints: Long = 1200L,
  @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class MatchRoom(
  @DocumentId val id: String = "",
  val hostId: String = "",
  val mode: String = GameMode.SOLO.code,
  val mapName: String = MapTheme.ERANGEL_OUTPOST.code,
  val status: String = "waiting",
  val memberUids: List<String> = emptyList(),
  val humanCount: Long = 1L,
  val botCount: Long = 0L,
  val maxPlayers: Long = 16L,
  val zoneSeed: Long = 1001L,
  val winnerId: String? = null,
  val winnerName: String? = null,
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class MatchPlayerState(
  @DocumentId val id: String = "",
  val userId: String = "",
  val roomId: String = "",
  val callsign: String = "Operator",
  val memberUids: List<String> = emptyList(),
  val x: Double = 0.0,
  val y: Double = 0.0,
  val z: Double = 0.0,
  val yaw: Double = 0.0,
  val pitch: Double = 0.0,
  val hp: Long = 100L,
  val armor: Long = 50L,
  val kills: Long = 0L,
  val alive: Boolean = true,
  val firing: Boolean = false,
  val crouching: Boolean = false,
  val weapon: String = WeaponType.M416.code,
  @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class MatchHitEvent(
  @DocumentId val id: String = "",
  val attackerId: String = "",
  val targetId: String = "",
  val roomId: String = "",
  val memberUids: List<String> = emptyList(),
  val damage: Long = 0L,
  val weapon: String = WeaponType.M416.code,
  val headshot: Boolean = false,
  @ServerTimestamp val createdAt: Timestamp? = null,
)

sealed interface UiState<out T> {
  data object Loading : UiState<Nothing>
  data class Success<T>(val data: T) : UiState<T>
  data class Error(val message: String) : UiState<Nothing>
}
