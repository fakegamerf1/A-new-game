package com.example.data

import android.content.Context
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlin.random.Random

class GameRepository(
  private val db: FirebaseFirestore,
  private val auth: FirebaseAuth = Firebase.auth,
) {
  constructor(context: Context) : this(
    FirebaseFirestore.getInstance(
      context.applicationContext.getString(R.string.firestore_database_id)
    )
  )

  private fun requireUserId(): String {
    return auth.currentUser?.uid
      ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
  }

  private fun sanitizeCallsign(raw: String?): String {
    val clean = (raw ?: "Operator").replace(Regex("[^a-zA-Z0-9_\\- ]"), "").trim()
    return when {
      clean.length < 3 -> "Apex_${Random.nextInt(100, 999)}"
      clean.length > 20 -> clean.take(20)
      else -> clean
    }
  }

  suspend fun ensureUserProfile(defaultDisplayName: String?): Result<UserProfile> {
    val uid = auth.currentUser?.uid
      ?: return Result.failure(IllegalStateException("Not authenticated"))
    val userPath = "users/$uid"
    val lbPath = "leaderboard/$uid"
    return try {
      val userRef = db.collection("users").document(uid)
      val snap = userRef.get().await()
      if (snap.exists()) {
        val profile =
          snap.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            ?: UserProfile(id = uid, userId = uid)
        // Ensure leaderboard doc also exists
        val lbSnap = db.collection("leaderboard").document(uid).get().await()
        if (!lbSnap.exists()) {
          val lbPayload =
            mapOf(
              "userId" to uid,
              "callsign" to sanitizeCallsign(profile.callsign),
              "season" to "S1",
              "wins" to profile.wins,
              "kills" to profile.kills,
              "matchesPlayed" to profile.matchesPlayed,
              "rankPoints" to profile.rankPoints,
              "updatedAt" to FieldValue.serverTimestamp(),
            )
          db.collection("leaderboard").document(uid).set(lbPayload).await()
        }
        Result.success(profile)
      } else {
        val callsign = sanitizeCallsign(defaultDisplayName)
        val userPayload =
          mapOf(
            "userId" to uid,
            "callsign" to callsign,
            "preferredWeapon" to WeaponType.M416.code,
            "sensitivity" to 1.1,
            "matchesPlayed" to 0L,
            "wins" to 0L,
            "kills" to 0L,
            "totalDamage" to 0L,
            "rankPoints" to 1200L,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp(),
          )
        userRef.set(userPayload).await()

        val lbPayload =
          mapOf(
            "userId" to uid,
            "callsign" to callsign,
            "season" to "S1",
            "wins" to 0L,
            "kills" to 0L,
            "matchesPlayed" to 0L,
            "rankPoints" to 1200L,
            "updatedAt" to FieldValue.serverTimestamp(),
          )
        db.collection("leaderboard").document(uid).set(lbPayload).await()

        val fresh =
          userRef.get().await().toObject(
            UserProfile::class.java,
            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
          ) ?: UserProfile(id = uid, userId = uid, callsign = callsign)
        Result.success(fresh)
      }
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.WRITE, "$userPath / $lbPath")
      Result.failure(e)
    }
  }

  fun observeUserProfile(userId: String): Flow<UserProfile?> = flow {
    if (userId.isBlank()) {
      emit(null)
      return@flow
    }
    val path = "users/$userId"
    emitAll(
      db.collection("users")
        .document(userId)
        .snapshots()
        .map { snapshot ->
          if (snapshot.exists()) {
            snapshot.toObject(
              UserProfile::class.java,
              DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
            )
          } else {
            null
          }
        }
        .catch { error ->
          val firestoreError =
            generateSequence(error) { it.cause }
              .filterIsInstance<FirebaseFirestoreException>()
              .firstOrNull()
          if (firestoreError == null && error is CancellationException) throw error
          val exceptionToLog = firestoreError ?: (error as? Exception)
          if (exceptionToLog != null && auth.currentUser?.uid == userId) {
            handleFirestoreError(exceptionToLog, OperationType.GET, path)
          }
          throw error
        }
    )
  }

  suspend fun updatePreferences(
    callsign: String,
    weapon: WeaponType,
    sensitivity: Double,
  ): Result<Unit> {
    val uid = auth.currentUser?.uid
      ?: return Result.failure(IllegalStateException("Not authenticated"))
    val cleanCallsign = sanitizeCallsign(callsign)
    val clampedSens = sensitivity.coerceIn(0.2, 3.0)
    val userPath = "users/$uid"
    return try {
      db.collection("users")
        .document(uid)
        .update(
          mapOf(
            "callsign" to cleanCallsign,
            "preferredWeapon" to weapon.code,
            "sensitivity" to clampedSens,
            "updatedAt" to FieldValue.serverTimestamp(),
          )
        )
        .await()

      db.collection("leaderboard")
        .document(uid)
        .update(
          mapOf(
            "callsign" to cleanCallsign,
            "updatedAt" to FieldValue.serverTimestamp(),
          )
        )
        .await()

      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, userPath)
      Result.failure(e)
    }
  }

  suspend fun recordMatchResult(
    killsEarned: Int,
    damageDealt: Int,
    won: Boolean,
    placement: Int,
  ): Result<Unit> {
    val uid = auth.currentUser?.uid
      ?: return Result.failure(IllegalStateException("Not authenticated"))
    val safeKills = killsEarned.coerceIn(0, 100).toLong()
    val safeDamage = damageDealt.coerceIn(0, 10000).toLong()
    val rpDelta =
      (if (won) 45L else maxOf(-15L, (10 - placement) * 4L)) + safeKills * 8L
    val userPath = "users/$uid"
    return try {
      val userSnap = db.collection("users").document(uid).get().await()
      val currentRp = userSnap.getLong("rankPoints") ?: 1200L
      val nextRp = (currentRp + rpDelta).coerceIn(100L, 999999L)
      val nextWins = (userSnap.getLong("wins") ?: 0L) + if (won) 1L else 0L
      val nextKills = (userSnap.getLong("kills") ?: 0L) + safeKills
      val nextMatches = (userSnap.getLong("matchesPlayed") ?: 0L) + 1L
      val nextDamage = (userSnap.getLong("totalDamage") ?: 0L) + safeDamage

      db.collection("users")
        .document(uid)
        .update(
          mapOf(
            "matchesPlayed" to nextMatches,
            "wins" to nextWins,
            "kills" to nextKills,
            "totalDamage" to nextDamage,
            "rankPoints" to nextRp,
            "updatedAt" to FieldValue.serverTimestamp(),
          )
        )
        .await()

      db.collection("leaderboard")
        .document(uid)
        .update(
          mapOf(
            "matchesPlayed" to nextMatches,
            "wins" to nextWins,
            "kills" to nextKills,
            "rankPoints" to nextRp,
            "updatedAt" to FieldValue.serverTimestamp(),
          )
        )
        .await()

      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, userPath)
      Result.failure(e)
    }
  }

  fun observeLeaderboard(): Flow<List<LeaderboardEntry>> = flow {
    val uid = requireUserId()
    val path = "leaderboard"
    emitAll(
      db.collection("leaderboard")
        .whereEqualTo("season", "S1")
        .snapshots()
        .map { snapshot ->
          snapshot
            .toObjects(
              LeaderboardEntry::class.java,
              DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
            )
            .sortedByDescending { it.rankPoints }
            .take(50)
        }
        .catch { error ->
          val firestoreError =
            generateSequence(error) { it.cause }
              .filterIsInstance<FirebaseFirestoreException>()
              .firstOrNull()
          if (firestoreError == null && error is CancellationException) throw error
          val exceptionToLog = firestoreError ?: (error as? Exception)
          if (exceptionToLog != null && auth.currentUser?.uid == uid) {
            handleFirestoreError(exceptionToLog, OperationType.LIST, path)
          }
          throw error
        }
    )
  }

  suspend fun findOrCreateMatchRoom(mode: GameMode, mapTheme: MapTheme): Result<MatchRoom> {
    val uid = auth.currentUser?.uid
      ?: return Result.failure(IllegalStateException("Not authenticated"))
    val path = "match_rooms"
    return try {
      val openRoomsSnap =
        db.collection("match_rooms")
          .whereEqualTo("status", "waiting")
          .limit(10)
          .get()
          .await()

      val candidate =
        openRoomsSnap
          .toObjects(MatchRoom::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
          .firstOrNull { room ->
            room.mode == mode.code &&
              room.mapName == mapTheme.code &&
              room.memberUids.size < room.maxPlayers.toInt() &&
              !room.memberUids.contains(uid)
          }

      if (candidate != null && candidate.id.isNotBlank()) {
        val roomRef = db.collection("match_rooms").document(candidate.id)
        val joinedRoom =
          db.runTransaction { tx ->
            val snap = tx.get(roomRef)
            val status = snap.getString("status") ?: "finished"
            val maxP = (snap.getLong("maxPlayers") ?: 16L).toInt()
            @Suppress("UNCHECKED_CAST")
            val members = (snap.get("memberUids") as? List<String>) ?: emptyList()
            if (status == "waiting" && members.size < maxP && !members.contains(uid)) {
              val updatedMembers = members + uid
              tx.update(
                roomRef,
                mapOf(
                  "memberUids" to updatedMembers,
                  "humanCount" to updatedMembers.size.toLong(),
                  "updatedAt" to FieldValue.serverTimestamp(),
                ),
              )
              candidate.copy(memberUids = updatedMembers, humanCount = updatedMembers.size.toLong())
            } else {
              null
            }
          }.await()

        if (joinedRoom != null) {
          return Result.success(joinedRoom)
        }
      }

      // Create a fresh matchmaking room
      val newDoc = db.collection("match_rooms").document()
      val seed = Random.nextInt(1000, 999999).toLong()
      val payload =
        mapOf(
          "hostId" to uid,
          "mode" to mode.code,
          "mapName" to mapTheme.code,
          "status" to "waiting",
          "memberUids" to listOf(uid),
          "humanCount" to 1L,
          "botCount" to 0L,
          "maxPlayers" to mode.maxPlayers.toLong(),
          "zoneSeed" to seed,
          "createdAt" to FieldValue.serverTimestamp(),
          "updatedAt" to FieldValue.serverTimestamp(),
        )
      newDoc.set(payload).await()
      val created =
        newDoc.get().await().toObject(
          MatchRoom::class.java,
          DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
        ) ?: MatchRoom(
          id = newDoc.id,
          hostId = uid,
          mode = mode.code,
          mapName = mapTheme.code,
          status = "waiting",
          memberUids = listOf(uid),
          humanCount = 1L,
          botCount = 0L,
          maxPlayers = mode.maxPlayers.toLong(),
          zoneSeed = seed,
        )
      Result.success(created)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.WRITE, path)
      Result.failure(e)
    }
  }

  fun observeMatchRoom(roomId: String): Flow<MatchRoom?> = flow {
    val uid = requireUserId()
    val path = "match_rooms/$roomId"
    emitAll(
      db.collection("match_rooms")
        .document(roomId)
        .snapshots()
        .map { snapshot ->
          if (snapshot.exists()) {
            snapshot.toObject(
              MatchRoom::class.java,
              DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
            )
          } else {
            null
          }
        }
        .catch { error ->
          val firestoreError =
            generateSequence(error) { it.cause }
              .filterIsInstance<FirebaseFirestoreException>()
              .firstOrNull()
          if (firestoreError == null && error is CancellationException) throw error
          val exceptionToLog = firestoreError ?: (error as? Exception)
          if (exceptionToLog != null && auth.currentUser?.uid == uid) {
            handleFirestoreError(exceptionToLog, OperationType.GET, path)
          }
          throw error
        }
    )
  }

  suspend fun startMatchWithBots(room: MatchRoom): Result<MatchRoom> {
    val uid = auth.currentUser?.uid
      ?: return Result.failure(IllegalStateException("Not authenticated"))
    val path = "match_rooms/${room.id}"
    return try {
      val roomRef = db.collection("match_rooms").document(room.id)
      val snap = roomRef.get().await()
      val currentStatus = snap.getString("status") ?: "waiting"
      if (currentStatus == "active") {
        val activeRoom =
          snap.toObject(MatchRoom::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            ?: room
        return Result.success(activeRoom)
      }
      @Suppress("UNCHECKED_CAST")
      val members = (snap.get("memberUids") as? List<String>) ?: room.memberUids
      if (!members.contains(uid)) {
        return Result.failure(IllegalStateException("Not a member of room"))
      }
      val maxP = (snap.getLong("maxPlayers") ?: room.maxPlayers).toInt()
      val bots = (maxP - members.size).coerceAtLeast(0).toLong()
      roomRef
        .update(
          mapOf(
            "status" to "active",
            "botCount" to bots,
            "updatedAt" to FieldValue.serverTimestamp(),
          )
        )
        .await()
      Result.success(room.copy(status = "active", memberUids = members, humanCount = members.size.toLong(), botCount = bots))
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, path)
      Result.failure(e)
    }
  }

  suspend fun leaveWaitingRoom(room: MatchRoom): Result<Unit> {
    val uid = auth.currentUser?.uid ?: return Result.success(Unit)
    val path = "match_rooms/${room.id}"
    return try {
      val roomRef = db.collection("match_rooms").document(room.id)
      val snap = roomRef.get().await()
      if (!snap.exists()) return Result.success(Unit)
      val status = snap.getString("status") ?: "waiting"
      if (status != "waiting") return Result.success(Unit)
      @Suppress("UNCHECKED_CAST")
      val members = (snap.get("memberUids") as? List<String>) ?: emptyList()
      if (room.hostId == uid && members.size <= 1) {
        roomRef.delete().await()
      } else if (members.contains(uid)) {
        val remaining = members - uid
        roomRef
          .update(
            mapOf(
              "memberUids" to remaining,
              "humanCount" to remaining.size.toLong(),
              "updatedAt" to FieldValue.serverTimestamp(),
            )
          )
          .await()
      }
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, path)
      Result.failure(e)
    }
  }

  suspend fun finishMatchRoom(roomId: String, winnerId: String, winnerName: String): Result<Unit> {
    val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not authenticated"))
    val path = "match_rooms/$roomId"
    return try {
      val roomRef = db.collection("match_rooms").document(roomId)
      val snap = roomRef.get().await()
      val status = snap.getString("status") ?: "finished"
      if (status == "active") {
        roomRef
          .update(
            mapOf(
              "status" to "finished",
              "winnerId" to winnerId.take(128).ifBlank { uid },
              "winnerName" to winnerName.take(30).ifBlank { "Survivor" },
              "updatedAt" to FieldValue.serverTimestamp(),
            )
          )
          .await()
      }
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, path)
      Result.failure(e)
    }
  }

  suspend fun upsertPlayerState(
    roomId: String,
    memberUids: List<String>,
    callsign: String,
    x: Float,
    y: Float,
    z: Float,
    yaw: Float,
    pitch: Float,
    hp: Int,
    armor: Int,
    kills: Int,
    alive: Boolean,
    firing: Boolean,
    crouching: Boolean,
    weapon: WeaponType,
    isInitialCreate: Boolean,
  ): Result<Unit> {
    val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not authenticated"))
    val path = "match_rooms/$roomId/players/$uid"
    return try {
      val docRef = db.collection("match_rooms").document(roomId).collection("players").document(uid)
      val cleanCallsign = sanitizeCallsign(callsign)
      if (isInitialCreate) {
        val payload =
          mapOf(
            "userId" to uid,
            "roomId" to roomId,
            "callsign" to cleanCallsign,
            "memberUids" to memberUids,
            "x" to x.toDouble().coerceIn(-999.0, 999.0),
            "y" to y.toDouble().coerceIn(-99.0, 499.0),
            "z" to z.toDouble().coerceIn(-999.0, 999.0),
            "yaw" to (yaw % 360f).toDouble(),
            "pitch" to pitch.toDouble().coerceIn(-89.0, 89.0),
            "hp" to hp.coerceIn(0, 100).toLong(),
            "armor" to armor.coerceIn(0, 100).toLong(),
            "kills" to kills.coerceIn(0, 100).toLong(),
            "alive" to alive,
            "firing" to firing,
            "crouching" to crouching,
            "weapon" to weapon.code,
            "updatedAt" to FieldValue.serverTimestamp(),
          )
        docRef.set(payload).await()
      } else {
        docRef
          .update(
            mapOf(
              "callsign" to cleanCallsign,
              "x" to x.toDouble().coerceIn(-999.0, 999.0),
              "y" to y.toDouble().coerceIn(-99.0, 499.0),
              "z" to z.toDouble().coerceIn(-999.0, 999.0),
              "yaw" to (yaw % 360f).toDouble(),
              "pitch" to pitch.toDouble().coerceIn(-89.0, 89.0),
              "hp" to hp.coerceIn(0, 100).toLong(),
              "armor" to armor.coerceIn(0, 100).toLong(),
              "kills" to kills.coerceIn(0, 100).toLong(),
              "alive" to alive,
              "firing" to firing,
              "crouching" to crouching,
              "weapon" to weapon.code,
              "updatedAt" to FieldValue.serverTimestamp(),
            )
          )
          .await()
      }
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.WRITE, path)
      Result.failure(e)
    }
  }

  fun observeMatchPlayers(roomId: String): Flow<List<MatchPlayerState>> = flow {
    val uid = requireUserId()
    val path = "match_rooms/$roomId/players"
    emitAll(
      db.collection("match_rooms")
        .document(roomId)
        .collection("players")
        .whereArrayContains("memberUids", uid)
        .snapshots()
        .map { snapshot ->
          snapshot.toObjects(
            MatchPlayerState::class.java,
            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
          )
        }
        .catch { error ->
          val firestoreError =
            generateSequence(error) { it.cause }
              .filterIsInstance<FirebaseFirestoreException>()
              .firstOrNull()
          if (firestoreError == null && error is CancellationException) throw error
          val exceptionToLog = firestoreError ?: (error as? Exception)
          if (exceptionToLog != null && auth.currentUser?.uid == uid) {
            handleFirestoreError(exceptionToLog, OperationType.LIST, path)
          }
          throw error
        }
    )
  }

  suspend fun sendHitEvent(
    roomId: String,
    targetId: String,
    memberUids: List<String>,
    damage: Int,
    weapon: WeaponType,
    headshot: Boolean,
  ): Result<Unit> {
    val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not authenticated"))
    val path = "match_rooms/$roomId/hits"
    return try {
      val hitRef = db.collection("match_rooms").document(roomId).collection("hits").document()
      hitRef
        .set(
          mapOf(
            "attackerId" to uid,
            "targetId" to targetId,
            "roomId" to roomId,
            "memberUids" to memberUids,
            "damage" to damage.coerceIn(1, 150).toLong(),
            "weapon" to weapon.code,
            "headshot" to headshot,
            "createdAt" to FieldValue.serverTimestamp(),
          )
        )
        .await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.CREATE, path)
      Result.failure(e)
    }
  }

  fun observeIncomingHits(roomId: String): Flow<List<MatchHitEvent>> = flow {
    val uid = requireUserId()
    val path = "match_rooms/$roomId/hits"
    emitAll(
      db.collection("match_rooms")
        .document(roomId)
        .collection("hits")
        .whereEqualTo("targetId", uid)
        .snapshots()
        .map { snapshot ->
          snapshot.toObjects(
            MatchHitEvent::class.java,
            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
          )
        }
        .catch { error ->
          val firestoreError =
            generateSequence(error) { it.cause }
              .filterIsInstance<FirebaseFirestoreException>()
              .firstOrNull()
          if (firestoreError == null && error is CancellationException) throw error
          val exceptionToLog = firestoreError ?: (error as? Exception)
          if (exceptionToLog != null && auth.currentUser?.uid == uid) {
            handleFirestoreError(exceptionToLog, OperationType.LIST, path)
          }
          throw error
        }
    )
  }
}
