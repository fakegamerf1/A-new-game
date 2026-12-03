package com.example.game

import com.example.data.MapTheme
import com.example.data.MatchPlayerState
import com.example.data.WeaponType
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

data class KillFeedEntry(
  val id: Long,
  val killer: String,
  val victim: String,
  val weapon: String,
  val headshot: Boolean,
  val timestampMs: Long,
)

data class BulletTracer(
  val x0: Float,
  val y0: Float,
  val z0: Float,
  val x1: Float,
  val y1: Float,
  val z1: Float,
  val ttlSec: Float,
  val r: Float,
  val g: Float,
  val b: Float,
)

data class CombatantRenderData(
  val id: String,
  val callsign: String,
  val x: Float,
  val y: Float,
  val z: Float,
  val yaw: Float,
  val pitch: Float,
  val hp: Int,
  val alive: Boolean,
  val crouching: Boolean,
  val firing: Boolean,
  val parachuting: Boolean,
  val stridePhase: Float,
  val weapon: WeaponType,
  val isBot: Boolean,
  val isLocal: Boolean,
)

data class RenderSnapshot(
  val camX: Float,
  val camY: Float,
  val camZ: Float,
  val camYaw: Float,
  val camPitch: Float,
  val fovDeg: Float,
  val zoneCenterX: Float,
  val zoneCenterZ: Float,
  val zoneRadius: Float,
  val planeX: Float,
  val planeY: Float,
  val planeZ: Float,
  val combatants: List<CombatantRenderData>,
  val tracers: List<BulletTracer>,
  val pickups: List<LootPickup>,
  val elapsedSec: Float,
)

data class MinimapBlip(
  val x: Float,
  val z: Float,
  val isEnemyFiring: Boolean,
  val isLootDrop: Boolean,
)

data class HudSnapshot(
  val hp: Int = 100,
  val armor: Int = 50,
  val medkits: Int = 2,
  val aliveCount: Int = 16,
  val totalCombatants: Int = 16,
  val humanCount: Int = 1,
  val botCount: Int = 15,
  val kills: Int = 0,
  val damageDealt: Int = 0,
  val primaryWeapon: WeaponType = WeaponType.M416,
  val secondaryWeapon: WeaponType = WeaponType.UMP45,
  val usingPrimary: Boolean = true,
  val ammoInMag: Int = 30,
  val reserveAmmo: Int = 120,
  val reloading: Boolean = false,
  val reloadProgress: Float = 0f,
  val healing: Boolean = false,
  val healProgress: Float = 0f,
  val adsActive: Boolean = false,
  val crouching: Boolean = false,
  val parachuting: Boolean = false,
  val autoSprinting: Boolean = false,
  val zonePhase: Int = 1,
  val zoneTimerSec: Int = 20,
  val zoneShrinking: Boolean = false,
  val outsideZone: Boolean = false,
  val playerX: Float = 0f,
  val playerZ: Float = 0f,
  val playerYaw: Float = 0f,
  val zoneCenterX: Float = 0f,
  val zoneCenterZ: Float = 0f,
  val zoneRadius: Float = 155f,
  val minimapBlips: List<MinimapBlip> = emptyList(),
  val hitMarkerAlpha: Float = 0f,
  val hitMarkerHeadshot: Boolean = false,
  val damageFlashAlpha: Float = 0f,
  val killFeed: List<KillFeedEntry> = emptyList(),
  val nearbyLootLabel: String? = null,
  val matchOver: Boolean = false,
  val victory: Boolean = false,
  val placement: Int = 16,
  val winnerName: String = "",
)

private class BotAgent(
  val id: String,
  val callsign: String,
  var x: Float,
  var y: Float,
  var z: Float,
  var yaw: Float,
  var hp: Int = 100,
  var armor: Int = 40,
  var alive: Boolean = true,
  var parachuting: Boolean = true,
  var weapon: WeaponType = WeaponType.M416,
  var stridePhase: Float = 0f,
  var firingTimer: Float = 0f,
  var shootCooldown: Float = 0f,
  var waypointIndex: Int = 0,
  var strafeDir: Float = 1f,
  var strafeTimer: Float = 1.5f,
  var kills: Int = 0,
)

private class RemoteHumanAgent(
  val userId: String,
  var callsign: String,
  var targetX: Float,
  var targetY: Float,
  var targetZ: Float,
  var x: Float,
  var y: Float,
  var z: Float,
  var yaw: Float,
  var pitch: Float,
  var hp: Int,
  var alive: Boolean,
  var firing: Boolean,
  var crouching: Boolean,
  var weapon: WeaponType,
  var stridePhase: Float = 0f,
)

class CombatSimulator(
  val localUid: String,
  val localCallsign: String,
  val mapTheme: MapTheme,
  val seed: Long,
  initialWeapon: WeaponType,
  private var sensitivity: Float,
  private val humanCount: Int,
  private val botCount: Int,
  private val onHitRemoteHuman: (targetUid: String, damage: Int, weapon: WeaponType, headshot: Boolean) -> Unit,
  private val onSyncLocalState: (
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
  ) -> Unit,
  private val onMatchFinished: (victory: Boolean, placement: Int, kills: Int, damage: Int, winnerId: String, winnerName: String) -> Unit,
) {
  val world = BattleWorld(mapTheme, seed)
  private val rng = Random(seed + localUid.hashCode())

  // Local player state
  private var px = (rng.nextFloat() * 2f - 1f) * 32f
  private var pz = (rng.nextFloat() * 2f - 1f) * 32f
  private var py = 68f
  private var vy = 0f
  private var yaw = rng.nextFloat() * 360f
  private var pitch = 14f
  private var hp = 100
  private var armor = 50
  private var medkits = 2
  private var alive = true
  private var parachuting = true
  private var crouching = false
  private var adsActive = false
  private var stridePhase = 0f

  private var primaryWeapon = initialWeapon
  private var secondaryWeapon = if (initialWeapon == WeaponType.UMP45) WeaponType.M416 else WeaponType.UMP45
  private var usingPrimary = true
  private var primaryAmmo = initialWeapon.magSize
  private var secondaryAmmo = secondaryWeapon.magSize
  private var reserveAmmo = 150
  private var reloadRemainingMs = 0L
  private var healRemainingMs = 0L

  private var moveX = 0f
  private var moveY = 0f
  private var wantFire = false
  private var fireCooldownMs = 0L
  private var localFiringFlash = 0f
  private var recoilOffset = 0f

  private var kills = 0
  private var damageDealt = 0
  private var hitMarkerAlpha = 0f
  private var hitMarkerHeadshot = false
  private var damageFlashAlpha = 0f

  // Zone state
  private var zoneCenterX = ((seed % 37L) - 18L).toFloat()
  private var zoneCenterZ = (((seed / 13L) % 37L) - 18L).toFloat()
  private var zoneRadius = 158f
  private var zonePhase = 1
  private var zoneTimer = 18f
  private var zoneShrinking = false
  private var zoneTickDamageAccum = 0f

  // Match lifecycle
  private var elapsedSec = 0f
  private var syncTimerSec = 0f
  private var matchOver = false
  private var finalPlacement = 1 + botCount + (humanCount - 1).coerceAtLeast(0)
  private var winnerId = ""
  private var winnerName = ""
  private var killFeedSeq = 1L

  private val bots = mutableListOf<BotAgent>()
  private val remoteHumans = mutableMapOf<String, RemoteHumanAgent>()
  private val tracers = mutableListOf<BulletTracer>()
  private val killFeed = ArrayDeque<KillFeedEntry>(6)
  private val lock = Any()

  init {
    spawnBots()
  }

  private fun spawnBots() {
    val botNames =
      listOf(
        "Viper_AI", "Kestrel_07", "PhantomBot", "Raptor_X", "Titan_99",
        "Nova_Actual", "Cobalt_Six", "Jackal_AI", "Specter_42", "StrikerBot",
        "Apex_Sentinel", "Valkyrie_Bot", "Nomad_Zero", "Orion_AI", "Blitz_77",
      )
    val botRng = Random(seed)
    val botWeapons = listOf(WeaponType.M416, WeaponType.AKM, WeaponType.UMP45)
    for (i in 0 until botCount) {
      val angle = (i.toFloat() / max(1, botCount)) * (2f * PI.toFloat()) + botRng.nextFloat() * 0.4f
      val dist = 35f + botRng.nextFloat() * 90f
      val bx = (cos(angle) * dist).coerceIn(-140f, 140f)
      val bz = (sin(angle) * dist).coerceIn(-140f, 140f)
      val by = 52f + botRng.nextFloat() * 22f
      bots.add(
        BotAgent(
          id = "bot_$i",
          callsign = botNames[i % botNames.size],
          x = bx,
          y = by,
          z = bz,
          yaw = botRng.nextFloat() * 360f,
          weapon = botWeapons[i % botWeapons.size],
          waypointIndex = botRng.nextInt(max(1, world.patrolPoints.size)),
          strafeDir = if (i % 2 == 0) 1f else -1f,
        )
      )
    }
  }

  fun setSensitivity(sens: Float) {
    synchronized(lock) {
      sensitivity = sens.coerceIn(0.2f, 3.0f)
    }
  }

  fun setMoveInput(x: Float, y: Float) {
    synchronized(lock) {
      moveX = x.coerceIn(-1f, 1f)
      moveY = y.coerceIn(-1f, 1f)
    }
  }

  fun addLookDelta(dx: Float, dy: Float) {
    synchronized(lock) {
      val zoomScale = if (adsActive) 0.45f else 1f
      val scale = 0.22f * sensitivity * zoomScale
      yaw = (yaw + dx * scale) % 360f
      if (yaw < 0f) yaw += 360f
      pitch = (pitch + dy * scale).coerceIn(-68f, 72f)
    }
  }

  fun setFiring(active: Boolean) {
    synchronized(lock) {
      wantFire = active
    }
  }

  fun toggleAds() {
    synchronized(lock) {
      if (!parachuting && alive) adsActive = !adsActive
    }
  }

  fun toggleCrouch() {
    synchronized(lock) {
      if (!parachuting && alive) crouching = !crouching
    }
  }

  fun jump() {
    synchronized(lock) {
      if (!alive) return
      if (parachuting) {
        // Cut chute early if close to ground
        val ground = world.getTerrainHeight(px, pz)
        if (py - ground < 12f) {
          parachuting = false
          py = ground
        }
        return
      }
      val ground = world.getTerrainHeight(px, pz)
      if (abs(py - ground) < 0.15f) {
        vy = 7.4f
        crouching = false
      }
    }
  }

  fun switchWeapon() {
    synchronized(lock) {
      if (!alive || reloadRemainingMs > 0L) return
      usingPrimary = !usingPrimary
      adsActive = false
    }
  }

  fun reload() {
    synchronized(lock) {
      if (!alive || reloadRemainingMs > 0L || reserveAmmo <= 0) return
      val w = activeWeapon()
      val cur = activeAmmo()
      if (cur >= w.magSize) return
      reloadRemainingMs = w.reloadMs
      healRemainingMs = 0L
    }
  }

  fun useMedkit() {
    synchronized(lock) {
      if (!alive || parachuting || medkits <= 0 || hp >= 100 || healRemainingMs > 0L) return
      healRemainingMs = 2400L
      reloadRemainingMs = 0L
      adsActive = false
    }
  }

  fun updateRemotePlayers(players: List<MatchPlayerState>) {
    synchronized(lock) {
      val seen = mutableSetOf<String>()
      for (p in players) {
        if (p.userId == localUid || p.userId.isBlank()) continue
        seen.add(p.userId)
        val existing = remoteHumans[p.userId]
        if (existing == null) {
          remoteHumans[p.userId] =
            RemoteHumanAgent(
              userId = p.userId,
              callsign = p.callsign,
              targetX = p.x.toFloat(),
              targetY = p.y.toFloat(),
              targetZ = p.z.toFloat(),
              x = p.x.toFloat(),
              y = p.y.toFloat(),
              z = p.z.toFloat(),
              yaw = p.yaw.toFloat(),
              pitch = p.pitch.toFloat(),
              hp = p.hp.toInt(),
              alive = p.alive,
              firing = p.firing,
              crouching = p.crouching,
              weapon = WeaponType.fromCode(p.weapon),
            )
        } else {
          existing.callsign = p.callsign
          existing.targetX = p.x.toFloat()
          existing.targetY = p.y.toFloat()
          existing.targetZ = p.z.toFloat()
          existing.yaw = p.yaw.toFloat()
          existing.pitch = p.pitch.toFloat()
          existing.hp = p.hp.toInt()
          existing.alive = p.alive
          existing.firing = p.firing
          existing.crouching = p.crouching
          existing.weapon = WeaponType.fromCode(p.weapon)
        }
      }
    }
  }

  fun applyIncomingHit(attackerName: String, damage: Int, weapon: WeaponType, headshot: Boolean) {
    synchronized(lock) {
      if (!alive || matchOver) return
      val absorbed = min(armor, (damage * 0.45f).toInt())
      armor -= absorbed
      val hpDmg = (damage - absorbed).coerceAtLeast(1)
      hp = (hp - hpDmg).coerceAtLeast(0)
      damageFlashAlpha = 0.85f
      healRemainingMs = 0L
      if (hp <= 0) {
        handleLocalEliminated(attackerName, weapon.code, headshot)
      }
    }
  }

  private fun activeWeapon(): WeaponType = if (usingPrimary) primaryWeapon else secondaryWeapon

  private fun activeAmmo(): Int = if (usingPrimary) primaryAmmo else secondaryAmmo

  private fun setActiveAmmo(value: Int) {
    if (usingPrimary) primaryAmmo = value else secondaryAmmo = value
  }

  fun step(dtRaw: Float) {
    val dt = dtRaw.coerceIn(0.001f, 0.05f)
    var shouldSync = false
    var matchEndPayload: (() -> Unit)? = null

    synchronized(lock) {
      elapsedSec += dt
      hitMarkerAlpha = max(0f, hitMarkerAlpha - dt * 3.5f)
      damageFlashAlpha = max(0f, damageFlashAlpha - dt * 2.2f)
      localFiringFlash = max(0f, localFiringFlash - dt * 10f)
      recoilOffset = max(0f, recoilOffset - dt * 7f)

      // Update tracers
      for (i in tracers.indices.reversed()) {
        val tr = tracers[i]
        val nextTtl = tr.ttlSec - dt
        if (nextTtl <= 0f) tracers.removeAt(i)
        else tracers[i] = tr.copy(ttlSec = nextTtl)
      }

      updateZone(dt)
      updateLocalPlayer(dt)
      updateRemoteHumanInterpolation(dt)
      updateBots(dt)

      // Check win / match completion
      if (!matchOver) {
        val aliveBots = bots.count { it.alive }
        val aliveRemotes = remoteHumans.values.count { it.alive }
        val totalAlive = (if (alive) 1 else 0) + aliveBots + aliveRemotes
        if (alive && totalAlive <= 1 && (bots.isNotEmpty() || remoteHumans.isNotEmpty())) {
          matchOver = true
          finalPlacement = 1
          winnerId = localUid
          winnerName = localCallsign
          val capturedKills = kills
          val capturedDmg = damageDealt
          matchEndPayload = {
            onMatchFinished(true, 1, capturedKills, capturedDmg, localUid, localCallsign)
          }
        }
      }

      syncTimerSec += dt
      if (syncTimerSec >= 0.14f) {
        syncTimerSec = 0f
        shouldSync = true
      }
    }

    if (shouldSync) {
      synchronized(lock) {
        onSyncLocalState(
          px, py, pz, yaw, pitch, hp, armor, kills, alive,
          localFiringFlash > 0f, crouching, activeWeapon(),
        )
      }
    }
    matchEndPayload?.invoke()
  }

  private fun updateZone(dt: Float) {
    zoneTimer -= dt
    if (zoneTimer <= 0f) {
      if (!zoneShrinking) {
        zoneShrinking = true
        zoneTimer = 18f
      } else {
        zoneShrinking = false
        zonePhase = min(5, zonePhase + 1)
        zoneTimer = 16f
      }
    }
    if (zoneShrinking && zoneRadius > 14f) {
      zoneRadius = max(14f, zoneRadius - dt * 2.4f)
    }

    // Apply blue zone tick damage once per second
    zoneTickDamageAccum += dt
    if (zoneTickDamageAccum >= 1f) {
      zoneTickDamageAccum -= 1f
      val zoneDmg = 2 + zonePhase
      if (alive && !parachuting) {
        val d = sqrt((px - zoneCenterX) * (px - zoneCenterX) + (pz - zoneCenterZ) * (pz - zoneCenterZ))
        if (d > zoneRadius) {
          hp = (hp - zoneDmg).coerceAtLeast(0)
          damageFlashAlpha = 0.45f
          if (hp <= 0) {
            handleLocalEliminated("Blue Zone", "ZONE", false)
          }
        }
      }
      for (bot in bots) {
        if (!bot.alive || bot.parachuting) continue
        val d = sqrt((bot.x - zoneCenterX) * (bot.x - zoneCenterX) + (bot.z - zoneCenterZ) * (bot.z - zoneCenterZ))
        if (d > zoneRadius) {
          bot.hp -= zoneDmg
          if (bot.hp <= 0) {
            eliminateBot(bot, "Blue Zone", "ZONE", false, awardedToLocal = false)
          }
        }
      }
    }
  }

  private fun updateLocalPlayer(dt: Float) {
    if (!alive) return

    val dtMs = (dt * 1000f).toLong().coerceAtLeast(1L)
    if (fireCooldownMs > 0L) fireCooldownMs = (fireCooldownMs - dtMs).coerceAtLeast(0L)

    // Reload timer
    if (reloadRemainingMs > 0L) {
      reloadRemainingMs = (reloadRemainingMs - dtMs).coerceAtLeast(0L)
      if (reloadRemainingMs == 0L) {
        val w = activeWeapon()
        val needed = (w.magSize - activeAmmo()).coerceAtLeast(0)
        val take = min(needed, reserveAmmo)
        setActiveAmmo(activeAmmo() + take)
        reserveAmmo -= take
      }
    }

    // Heal timer
    if (healRemainingMs > 0L) {
      healRemainingMs = (healRemainingMs - dtMs).coerceAtLeast(0L)
      if (healRemainingMs == 0L && medkits > 0) {
        medkits -= 1
        hp = min(100, hp + 65)
      }
    }

    // Movement vector in world XZ from yaw
    val yawRad = Math.toRadians(yaw.toDouble()).toFloat()
    val fwdX = sin(yawRad)
    val fwdZ = -cos(yawRad)
    val rightX = cos(yawRad)
    val rightZ = sin(yawRad)

    val inputLen = sqrt(moveX * moveX + moveY * moveY)
    val normMoveX = if (inputLen > 1f) moveX / inputLen else moveX
    val normMoveY = if (inputLen > 1f) moveY / inputLen else moveY

    val sprinting = !parachuting && !adsActive && !crouching && normMoveY > 0.85f
    val speed =
      when {
        parachuting -> 16f
        crouching -> 4.2f
        adsActive -> 4.5f
        sprinting -> 11.4f
        else -> 8.2f
      }

    val wishX = (fwdX * normMoveY + rightX * normMoveX) * speed * dt
    val wishZ = (fwdZ * normMoveY + rightZ * normMoveX) * speed * dt

    if (parachuting) {
      px = (px + wishX).coerceIn(-155f, 155f)
      pz = (pz + wishZ).coerceIn(-155f, 155f)
      val diveSpeed = if (normMoveY > 0.5f) 21f else 11.5f
      py -= diveSpeed * dt
      val ground = world.getTerrainHeight(px, pz)
      if (py <= ground) {
        py = ground
        parachuting = false
        pitch = 4f
      }
    } else {
      val (nx, nz) = world.resolveHorizontalCollision(px + wishX, py, pz + wishZ)
      px = nx
      pz = nz
      if (inputLen > 0.1f) {
        stridePhase += dt * (if (sprinting) 13f else 9f)
      }
      val ground = world.getTerrainHeight(px, pz)
      if (py > ground || vy > 0f) {
        vy -= 21f * dt
        py += vy * dt
        if (py <= ground) {
          py = ground
          vy = 0f
        }
      } else {
        py = ground
      }

      // Auto-collect nearby loot pickups
      for (item in world.lootPickups) {
        if (item.collected) continue
        val dx = item.x - px
        val dz = item.z - pz
        if (dx * dx + dz * dz < 4.4f) {
          collectLoot(item)
        }
      }

      // Firing
      if (wantFire && fireCooldownMs == 0L && reloadRemainingMs == 0L) {
        fireLocalWeapon()
      }
    }
  }

  private fun collectLoot(item: LootPickup) {
    when (item.kind) {
      LootKind.MEDKIT -> {
        medkits = min(5, medkits + 1)
        item.collected = true
      }
      LootKind.ARMOR_VEST -> {
        if (armor < 100) {
          armor = min(100, armor + 60)
          item.collected = true
        }
      }
      LootKind.AMMO_CRATE -> {
        reserveAmmo = min(300, reserveAmmo + 60)
        item.collected = true
      }
      LootKind.WEAPON_AWM -> {
        primaryWeapon = WeaponType.AWM
        primaryAmmo = WeaponType.AWM.magSize
        usingPrimary = true
        item.collected = true
      }
      LootKind.WEAPON_AKM -> {
        primaryWeapon = WeaponType.AKM
        primaryAmmo = WeaponType.AKM.magSize
        usingPrimary = true
        item.collected = true
      }
      LootKind.WEAPON_UMP45 -> {
        secondaryWeapon = WeaponType.UMP45
        secondaryAmmo = WeaponType.UMP45.magSize
        item.collected = true
      }
    }
  }

  private fun fireLocalWeapon() {
    val w = activeWeapon()
    val ammo = activeAmmo()
    if (ammo <= 0) {
      reload()
      return
    }
    setActiveAmmo(ammo - 1)
    fireCooldownMs = w.fireRateMs
    localFiringFlash = 0.08f
    healRemainingMs = 0L

    val spread = if (adsActive) w.adsSpread else w.baseSpread * (if (crouching) 0.7f else 1.25f)
    val yawWithSpread = yaw + (rng.nextFloat() * 2f - 1f) * spread * 55f
    val pitchWithSpread = (pitch - recoilOffset) + (rng.nextFloat() * 2f - 1f) * spread * 55f
    recoilOffset = min(6f, recoilOffset + w.recoilKick)
    pitch = (pitch - w.recoilKick * 0.45f).coerceIn(-68f, 72f)

    val yawRad = Math.toRadians(yawWithSpread.toDouble()).toFloat()
    val pitchRad = Math.toRadians(pitchWithSpread.toDouble()).toFloat()
    val dir =
      Vec3(
        sin(yawRad) * cos(pitchRad),
        -sin(pitchRad),
        -cos(yawRad) * cos(pitchRad),
      ).normalized()

    val eyeY = py + (if (crouching) 1.15f else 1.58f)
    val muzzleOrigin = Vec3(px + cos(yawRad) * 0.25f, eyeY - 0.1f, pz + sin(yawRad) * 0.25f)
    val worldHitDist = world.raycastWorldDistance(Vec3(px, eyeY, pz), dir, w.rangeMeters)

    var bestDist = worldHitDist
    var hitBot: BotAgent? = null
    var hitHuman: RemoteHumanAgent? = null
    var isHeadshot = false

    for (bot in bots) {
      if (!bot.alive) continue
      val hitResult = raycastCharacter(Vec3(px, eyeY, pz), dir, bot.x, bot.y, bot.z, bestDist)
      if (hitResult != null) {
        bestDist = hitResult.first
        hitBot = bot
        hitHuman = null
        isHeadshot = hitResult.second
      }
    }

    for (human in remoteHumans.values) {
      if (!human.alive) continue
      val hitResult = raycastCharacter(Vec3(px, eyeY, pz), dir, human.x, human.y, human.z, bestDist)
      if (hitResult != null) {
        bestDist = hitResult.first
        hitHuman = human
        hitBot = null
        isHeadshot = hitResult.second
      }
    }

    val endPt = Vec3(px, eyeY, pz) + dir * bestDist
    tracers.add(BulletTracer(muzzleOrigin.x, muzzleOrigin.y, muzzleOrigin.z, endPt.x, endPt.y, endPt.z, 0.08f, 1.0f, 0.85f, 0.3f))

    if (hitBot != null) {
      val mult = if (isHeadshot) 1.75f else 1f
      val rawDmg = (w.damage * mult).toInt()
      val absorbed = min(hitBot.armor, (rawDmg * 0.35f).toInt())
      hitBot.armor -= absorbed
      val dmg = (rawDmg - absorbed).coerceAtLeast(1)
      hitBot.hp = (hitBot.hp - dmg).coerceAtLeast(0)
      damageDealt += dmg
      hitMarkerAlpha = 1f
      hitMarkerHeadshot = isHeadshot
      if (hitBot.hp <= 0) {
        eliminateBot(hitBot, localCallsign, w.code, isHeadshot, awardedToLocal = true)
      }
    } else if (hitHuman != null) {
      val mult = if (isHeadshot) 1.75f else 1f
      val dmg = (w.damage * mult).toInt().coerceIn(1, 150)
      damageDealt += dmg
      hitMarkerAlpha = 1f
      hitMarkerHeadshot = isHeadshot
      onHitRemoteHuman(hitHuman.userId, dmg, w, isHeadshot)
    }

    if (activeAmmo() == 0 && reserveAmmo > 0) {
      reload()
    }
  }

  private fun raycastCharacter(
    origin: Vec3,
    dir: Vec3,
    cx: Float,
    cy: Float,
    cz: Float,
    maxDist: Float,
  ): Pair<Float, Boolean>? {
    // Check torso sphere + head sphere along ray
    val torsoCenter = Vec3(cx, cy + 1.0f, cz)
    val headCenter = Vec3(cx, cy + 1.68f, cz)

    val headT = intersectRaySphere(origin, dir, headCenter, 0.40f)
    if (headT != null && headT in 0.5f..maxDist) {
      return headT to true
    }
    val torsoT = intersectRaySphere(origin, dir, torsoCenter, 0.68f)
    if (torsoT != null && torsoT in 0.5f..maxDist) {
      return torsoT to false
    }
    return null
  }

  private fun intersectRaySphere(origin: Vec3, dir: Vec3, center: Vec3, radius: Float): Float? {
    val oc = origin - center
    val b = oc.x * dir.x + oc.y * dir.y + oc.z * dir.z
    val c = oc.lengthSq() - radius * radius
    val disc = b * b - c
    if (disc < 0f) return null
    val t = -b - sqrt(disc)
    return if (t >= 0f) t else null
  }

  private fun updateRemoteHumanInterpolation(dt: Float) {
    val factor = (dt * 12f).coerceIn(0f, 1f)
    for (h in remoteHumans.values) {
      val dx = h.targetX - h.x
      val dz = h.targetZ - h.z
      if (dx * dx + dz * dz > 0.001f) {
        h.stridePhase += dt * 10f
      }
      h.x += dx * factor
      h.y += (h.targetY - h.y) * factor
      h.z += dz * factor
    }
  }

  private fun updateBots(dt: Float) {
    for (bot in bots) {
      if (!bot.alive) continue
      bot.firingTimer = max(0f, bot.firingTimer - dt)
      bot.shootCooldown = max(0f, bot.shootCooldown - dt)
      bot.strafeTimer -= dt
      if (bot.strafeTimer <= 0f) {
        bot.strafeDir *= -1f
        bot.strafeTimer = 1.2f + rng.nextFloat() * 1.4f
      }

      if (bot.parachuting) {
        bot.y -= 13.5f * dt
        val ground = world.getTerrainHeight(bot.x, bot.z)
        if (bot.y <= ground) {
          bot.y = ground
          bot.parachuting = false
        }
        continue
      }

      // Find nearest visible target (local player, remote human, or another bot)
      var targetX = 0f
      var targetY = 0f
      var targetZ = 0f
      var targetDistSq = 72f * 72f
      var targetId: String? = null
      var targetBot: BotAgent? = null
      var targetIsLocal = false

      if (alive && !parachuting) {
        val dx = px - bot.x
        val dz = pz - bot.z
        val dSq = dx * dx + dz * dz
        if (dSq < targetDistSq) {
          val eyeBot = Vec3(bot.x, bot.y + 1.5f, bot.z)
          val eyeTarget = Vec3(px, py + 1.3f, pz)
          val d = sqrt(dSq).coerceAtLeast(0.1f)
          val dir = (eyeTarget - eyeBot).normalized()
          if (world.raycastWorldDistance(eyeBot, dir, d) >= d - 1.2f) {
            targetDistSq = dSq
            targetX = px; targetY = py; targetZ = pz
            targetId = localUid
            targetIsLocal = true
          }
        }
      }

      // Check rival bots (so bots fight each other for natural BR pacing)
      for (other in bots) {
        if (!other.alive || other.parachuting || other.id == bot.id) continue
        val dx = other.x - bot.x
        val dz = other.z - bot.z
        val dSq = dx * dx + dz * dz
        if (dSq < targetDistSq) {
          val eyeBot = Vec3(bot.x, bot.y + 1.5f, bot.z)
          val eyeOther = Vec3(other.x, other.y + 1.3f, other.z)
          val d = sqrt(dSq).coerceAtLeast(0.1f)
          val dir = (eyeOther - eyeBot).normalized()
          if (world.raycastWorldDistance(eyeBot, dir, d) >= d - 1.2f) {
            targetDistSq = dSq
            targetX = other.x; targetY = other.y; targetZ = other.z
            targetId = other.id
            targetBot = other
            targetIsLocal = false
          }
        }
      }

      val distToZoneCenter = sqrt((bot.x - zoneCenterX) * (bot.x - zoneCenterX) + (bot.z - zoneCenterZ) * (bot.z - zoneCenterZ))
      val mustRotateZone = distToZoneCenter > zoneRadius * 0.82f

      if (targetId != null && !mustRotateZone) {
        // Combat strafe & engage
        val dx = targetX - bot.x
        val dz = targetZ - bot.z
        val desiredYaw = Math.toDegrees(atan2(dx.toDouble(), (-dz).toDouble())).toFloat()
        bot.yaw = desiredYaw

        val dist = sqrt(targetDistSq)
        val moveForward = if (dist > 26f) 1f else if (dist < 11f) -0.5f else 0f
        val yawRad = Math.toRadians(bot.yaw.toDouble()).toFloat()
        val vx = (sin(yawRad) * moveForward + cos(yawRad) * bot.strafeDir * 0.7f) * 5.2f * dt
        val vz = (-cos(yawRad) * moveForward + sin(yawRad) * bot.strafeDir * 0.7f) * 5.2f * dt
        val (nx, nz) = world.resolveHorizontalCollision(bot.x + vx, bot.y, bot.z + vz)
        bot.x = nx; bot.z = nz
        bot.y = world.getTerrainHeight(bot.x, bot.z)
        bot.stridePhase += dt * 8f

        if (bot.shootCooldown <= 0f) {
          bot.shootCooldown = (bot.weapon.fireRateMs / 1000f) * 2.6f + rng.nextFloat() * 0.25f
          bot.firingTimer = 0.1f

          // Bot fires with realistic accuracy spread
          val inaccuracy = if (targetIsLocal) 0.11f else 0.08f
          val aimOrigin = Vec3(bot.x, bot.y + 1.48f, bot.z)
          val aimDir =
            Vec3(
              targetX - bot.x + (rng.nextFloat() * 2f - 1f) * dist * inaccuracy,
              (targetY + 1.1f) - (bot.y + 1.48f) + (rng.nextFloat() * 2f - 1f) * dist * inaccuracy * 0.4f,
              targetZ - bot.z + (rng.nextFloat() * 2f - 1f) * dist * inaccuracy,
            ).normalized()
          val hitDist = world.raycastWorldDistance(aimOrigin, aimDir, dist + 2f)
          val endPt = aimOrigin + aimDir * min(dist + 1f, hitDist)
          tracers.add(BulletTracer(aimOrigin.x, aimOrigin.y, aimOrigin.z, endPt.x, endPt.y, endPt.z, 0.07f, 1.0f, 0.45f, 0.2f))

          if (hitDist >= dist - 1.0f && rng.nextFloat() < (if (targetIsLocal) 0.34f else 0.45f)) {
            val dmg = (bot.weapon.damage * 0.48f).toInt().coerceAtLeast(6)
            if (targetIsLocal && alive) {
              val absorbed = min(armor, (dmg * 0.45f).toInt())
              armor -= absorbed
              hp = (hp - (dmg - absorbed).coerceAtLeast(1)).coerceAtLeast(0)
              damageFlashAlpha = 0.7f
              if (hp <= 0) {
                handleLocalEliminated(bot.callsign, bot.weapon.code, false)
              }
            } else if (targetBot != null && targetBot.alive) {
              targetBot.hp -= dmg
              if (targetBot.hp <= 0) {
                bot.kills += 1
                eliminateBot(targetBot, bot.callsign, bot.weapon.code, false, awardedToLocal = false)
              }
            }
          }
        }
      } else {
        // Navigate toward safe zone or next compound waypoint
        val goal =
          if (mustRotateZone || world.patrolPoints.isEmpty()) {
            Vec3(zoneCenterX, 0f, zoneCenterZ)
          } else {
            world.patrolPoints[bot.waypointIndex % world.patrolPoints.size]
          }
        val dx = goal.x - bot.x
        val dz = goal.z - bot.z
        val dist = sqrt(dx * dx + dz * dz)
        if (dist < 5f && !mustRotateZone && world.patrolPoints.isNotEmpty()) {
          bot.waypointIndex = (bot.waypointIndex + 1 + rng.nextInt(3)) % world.patrolPoints.size
        } else if (dist > 0.5f) {
          bot.yaw = Math.toDegrees(atan2(dx.toDouble(), (-dz).toDouble())).toFloat()
          val speed = if (mustRotateZone) 7.4f else 5.2f
          val vx = (dx / dist) * speed * dt
          val vz = (dz / dist) * speed * dt
          val (nx, nz) = world.resolveHorizontalCollision(bot.x + vx, bot.y, bot.z + vz)
          bot.x = nx; bot.z = nz
          bot.y = world.getTerrainHeight(bot.x, bot.z)
          bot.stridePhase += dt * 8f
        }
      }
    }
  }

  private fun eliminateBot(
    bot: BotAgent,
    killerName: String,
    weaponCode: String,
    headshot: Boolean,
    awardedToLocal: Boolean,
  ) {
    if (!bot.alive) return
    bot.alive = false
    bot.hp = 0
    if (awardedToLocal) {
      kills += 1
    }
    pushKillFeed(killerName, bot.callsign, weaponCode, headshot)
    // Drop medkit loot crate at eliminated bot location
    world.lootPickups.add(
      LootPickup(
        id = "drop_${bot.id}_${killFeedSeq}",
        x = bot.x,
        y = world.getTerrainHeight(bot.x, bot.z) + 0.5f,
        z = bot.z,
        kind = if (killFeedSeq % 2L == 0L) LootKind.MEDKIT else LootKind.ARMOR_VEST,
      )
    )
  }

  private fun handleLocalEliminated(killerName: String, weaponCode: String, headshot: Boolean) {
    if (!alive) return
    alive = false
    hp = 0
    wantFire = false
    adsActive = false
    val aliveOthers = bots.count { it.alive } + remoteHumans.values.count { it.alive }
    finalPlacement = (aliveOthers + 1).coerceAtLeast(2)
    winnerId = ""
    winnerName = killerName
    matchOver = true
    pushKillFeed(killerName, localCallsign, weaponCode, headshot)
    val capturedKills = kills
    val capturedDmg = damageDealt
    val placementSnapshot = finalPlacement
    onMatchFinished(false, placementSnapshot, capturedKills, capturedDmg, "", killerName)
  }

  private fun pushKillFeed(killer: String, victim: String, weapon: String, headshot: Boolean) {
    if (killFeed.size >= 4) killFeed.removeFirst()
    killFeed.addLast(
      KillFeedEntry(
        id = killFeedSeq++,
        killer = killer,
        victim = victim,
        weapon = weapon,
        headshot = headshot,
        timestampMs = System.currentTimeMillis(),
      )
    )
  }

  fun snapshotForRender(): RenderSnapshot = synchronized(lock) {
    val yawRad = Math.toRadians(yaw.toDouble()).toFloat()
    val pitchRad = Math.toRadians(pitch.toDouble()).toFloat()
    val eyeY = py + (if (crouching) 1.15f else 1.58f)

    // Third-person over-the-shoulder offset (pulls closer & right-shoulder in ADS)
    val backDist = if (parachuting) 6.5f else if (adsActive) 1.15f else 3.8f
    val rightOffset = if (parachuting) 0f else if (adsActive) 0.52f else 0.72f
    val upOffset = if (parachuting) 1.8f else if (adsActive) 0.22f else 0.55f

    val fwdX = sin(yawRad) * cos(pitchRad)
    val fwdY = -sin(pitchRad)
    val fwdZ = -cos(yawRad) * cos(pitchRad)
    val rightX = cos(yawRad)
    val rightZ = sin(yawRad)

    var camX = px - fwdX * backDist + rightX * rightOffset
    var camY = eyeY - fwdY * backDist + upOffset
    var camZ = pz - fwdZ * backDist + rightZ * rightOffset

    val camGround = world.getTerrainHeight(camX, camZ) + 0.45f
    if (camY < camGround) camY = camGround

    val combatants = ArrayList<CombatantRenderData>(1 + bots.size + remoteHumans.size)
    combatants.add(
      CombatantRenderData(
        id = localUid,
        callsign = localCallsign,
        x = px,
        y = py,
        z = pz,
        yaw = yaw,
        pitch = pitch,
        hp = hp,
        alive = alive,
        crouching = crouching,
        firing = localFiringFlash > 0f,
        parachuting = parachuting,
        stridePhase = stridePhase,
        weapon = activeWeapon(),
        isBot = false,
        isLocal = true,
      )
    )
    for (b in bots) {
      if (!b.alive) continue
      combatants.add(
        CombatantRenderData(
          id = b.id,
          callsign = b.callsign,
          x = b.x,
          y = b.y,
          z = b.z,
          yaw = b.yaw,
          pitch = 0f,
          hp = b.hp,
          alive = b.alive,
          crouching = false,
          firing = b.firingTimer > 0f,
          parachuting = b.parachuting,
          stridePhase = b.stridePhase,
          weapon = b.weapon,
          isBot = true,
          isLocal = false,
        )
      )
    }
    for (h in remoteHumans.values) {
      if (!h.alive) continue
      combatants.add(
        CombatantRenderData(
          id = h.userId,
          callsign = h.callsign,
          x = h.x,
          y = h.y,
          z = h.z,
          yaw = h.yaw,
          pitch = h.pitch,
          hp = h.hp,
          alive = h.alive,
          crouching = h.crouching,
          firing = h.firing,
          parachuting = h.y > world.getTerrainHeight(h.x, h.z) + 4f,
          stridePhase = h.stridePhase,
          weapon = h.weapon,
          isBot = false,
          isLocal = false,
        )
      )
    }

    val planeZ = -180f + (elapsedSec * 24f) % 380f
    RenderSnapshot(
      camX = camX,
      camY = camY,
      camZ = camZ,
      camYaw = yaw,
      camPitch = pitch,
      fovDeg = if (adsActive) activeWeapon().zoomFovDeg else 62f,
      zoneCenterX = zoneCenterX,
      zoneCenterZ = zoneCenterZ,
      zoneRadius = zoneRadius,
      planeX = -15f,
      planeY = 92f,
      planeZ = planeZ,
      combatants = combatants,
      tracers = tracers.toList(),
      pickups = world.lootPickups.filter { !it.collected },
      elapsedSec = elapsedSec,
    )
  }

  fun snapshotForHud(): HudSnapshot = synchronized(lock) {
    val aliveBots = bots.count { it.alive }
    val aliveRemotes = remoteHumans.values.count { it.alive }
    val totalAlive = (if (alive) 1 else 0) + aliveBots + aliveRemotes
    val totalCombatants = 1 + bots.size + remoteHumans.size

    val blips = mutableListOf<MinimapBlip>()
    for (b in bots) {
      if (b.alive && b.firingTimer > 0f) {
        blips.add(MinimapBlip(b.x, b.z, isEnemyFiring = true, isLootDrop = false))
      }
    }
    for (h in remoteHumans.values) {
      if (h.alive && h.firing) {
        blips.add(MinimapBlip(h.x, h.z, isEnemyFiring = true, isLootDrop = false))
      }
    }
    var nearLabel: String? = null
    for (item in world.lootPickups) {
      if (item.collected) continue
      val dx = item.x - px
      val dz = item.z - pz
      val dSq = dx * dx + dz * dz
      if (dSq < 42f * 42f) {
        blips.add(MinimapBlip(item.x, item.z, isEnemyFiring = false, isLootDrop = true))
      }
      if (dSq < 18f) {
        nearLabel =
          when (item.kind) {
            LootKind.MEDKIT -> "Medkit Nearby"
            LootKind.ARMOR_VEST -> "Lv.2 Tactical Vest"
            LootKind.AMMO_CRATE -> "Ammo Crate"
            LootKind.WEAPON_AWM -> "AWM .300 Sniper"
            LootKind.WEAPON_AKM -> "AKM 7.62mm"
            LootKind.WEAPON_UMP45 -> "UMP-45 SMG"
          }
      }
    }

    val dZone = sqrt((px - zoneCenterX) * (px - zoneCenterX) + (pz - zoneCenterZ) * (pz - zoneCenterZ))
    val inputLen = sqrt(moveX * moveX + moveY * moveY)

    HudSnapshot(
      hp = hp,
      armor = armor,
      medkits = medkits,
      aliveCount = totalAlive,
      totalCombatants = totalCombatants,
      humanCount = 1 + remoteHumans.size,
      botCount = bots.size,
      kills = kills,
      damageDealt = damageDealt,
      primaryWeapon = primaryWeapon,
      secondaryWeapon = secondaryWeapon,
      usingPrimary = usingPrimary,
      ammoInMag = activeAmmo(),
      reserveAmmo = reserveAmmo,
      reloading = reloadRemainingMs > 0L,
      reloadProgress =
        if (reloadRemainingMs > 0L) 1f - (reloadRemainingMs.toFloat() / activeWeapon().reloadMs) else 0f,
      healing = healRemainingMs > 0L,
      healProgress = if (healRemainingMs > 0L) 1f - (healRemainingMs.toFloat() / 2400f) else 0f,
      adsActive = adsActive,
      crouching = crouching,
      parachuting = parachuting,
      autoSprinting = !parachuting && !adsActive && !crouching && moveY > 0.85f && inputLen > 0.85f,
      zonePhase = zonePhase,
      zoneTimerSec = zoneTimer.toInt().coerceAtLeast(0),
      zoneShrinking = zoneShrinking,
      outsideZone = !parachuting && dZone > zoneRadius,
      playerX = px,
      playerZ = pz,
      playerYaw = yaw,
      zoneCenterX = zoneCenterX,
      zoneCenterZ = zoneCenterZ,
      zoneRadius = zoneRadius,
      minimapBlips = blips,
      hitMarkerAlpha = hitMarkerAlpha,
      hitMarkerHeadshot = hitMarkerHeadshot,
      damageFlashAlpha = damageFlashAlpha,
      killFeed = killFeed.toList(),
      nearbyLootLabel = nearLabel,
      matchOver = matchOver,
      victory = finalPlacement == 1 && alive,
      placement = finalPlacement,
      winnerName = winnerName,
    )
  }
}
