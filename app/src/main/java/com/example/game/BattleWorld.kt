package com.example.game

import com.example.data.MapTheme
import com.example.data.WeaponType
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

data class Vec3(val x: Float, val y: Float, val z: Float) {
  operator fun plus(o: Vec3) = Vec3(x + o.x, y + o.y, z + o.z)
  operator fun minus(o: Vec3) = Vec3(x - o.x, y - o.y, z - o.z)
  operator fun times(s: Float) = Vec3(x * s, y * s, z * s)
  fun length(): Float = sqrt(x * x + y * y + z * z)
  fun lengthSq(): Float = x * x + y * y + z * z
  fun normalized(): Vec3 {
    val len = length()
    return if (len > 1e-5f) Vec3(x / len, y / len, z / len) else Vec3(0f, 1f, 0f)
  }
}

enum class StructureKind {
  WAREHOUSE,
  BUNKER,
  WATCHTOWER,
  CONTAINER,
  CRATE,
  ROCK,
  TREE_TRUNK,
  TREE_CANOPY,
}

data class WorldBox(
  val minX: Float,
  val minY: Float,
  val minZ: Float,
  val maxX: Float,
  val maxY: Float,
  val maxZ: Float,
  val r: Float,
  val g: Float,
  val b: Float,
  val kind: StructureKind,
  val blocksMovement: Boolean = true,
  val blocksBullets: Boolean = true,
) {
  val centerX: Float get() = (minX + maxX) * 0.5f
  val centerZ: Float get() = (minZ + maxZ) * 0.5f
}

enum class LootKind {
  MEDKIT,
  ARMOR_VEST,
  AMMO_CRATE,
  WEAPON_AWM,
  WEAPON_AKM,
  WEAPON_UMP45,
}

data class LootPickup(
  val id: String,
  val x: Float,
  val y: Float,
  val z: Float,
  val kind: LootKind,
  var collected: Boolean = false,
)

class BattleWorld(
  val mapTheme: MapTheme,
  val seed: Long,
) {
  val worldHalfSize = 165f
  val structures = mutableListOf<WorldBox>()
  val lootPickups = mutableListOf<LootPickup>()
  val patrolPoints = mutableListOf<Vec3>()

  private val seedPhaseA = ((seed % 1000L) / 1000f) * 6.28f
  private val seedPhaseB = (((seed / 7L) % 1000L) / 1000f) * 6.28f

  init {
    generateCompoundsAndProps()
  }

  fun getTerrainHeight(x: Float, z: Float): Float {
    val distFromCenter = sqrt(x * x + z * z)
    // Flatten central military compound & several outer compound zones
    val base =
      when (mapTheme) {
        MapTheme.ERANGEL_OUTPOST -> {
          val rolling =
            sin(x * 0.032f + seedPhaseA) * cos(z * 0.029f + seedPhaseB) * 4.2f +
              sin(x * 0.075f - z * 0.062f) * 1.4f +
              cos((x + z) * 0.018f) * 2.1f
          val ridge = max(0f, (distFromCenter - 115f) * 0.14f)
          rolling + ridge
        }
        MapTheme.MIRAMAR_RUINS -> {
          val mesa =
            sin(x * 0.028f + seedPhaseB) * cos(z * 0.034f + seedPhaseA) * 5.0f +
              abs(sin(x * 0.055f)) * 2.2f
          val canyonRim = max(0f, (distFromCenter - 110f) * 0.17f)
          mesa + canyonRim
        }
      }

    // Smooth compound plateaus at (0,0), (62,48), (-64,52), (55,-60), (-58,-56)
    var blend = 1f
    val centers =
      arrayOf(
        0f to 0f,
        62f to 48f,
        -64f to 52f,
        55f to -60f,
        -58f to -56f,
      )
    for ((cx, cz) in centers) {
      val d = sqrt((x - cx) * (x - cx) + (z - cz) * (z - cz))
      if (d < 22f) {
        val t = ((d - 12f) / 10f).coerceIn(0f, 1f)
        blend = min(blend, t)
      }
    }
    return base * blend + 1.2f
  }

  fun getTerrainNormal(x: Float, z: Float): Vec3 {
    val eps = 0.8f
    val hL = getTerrainHeight(x - eps, z)
    val hR = getTerrainHeight(x + eps, z)
    val hD = getTerrainHeight(x, z - eps)
    val hU = getTerrainHeight(x, z + eps)
    return Vec3(hL - hR, 2f * eps, hD - hU).normalized()
  }

  fun getTerrainColor(x: Float, z: Float, y: Float, ny: Float): FloatArray {
    // Check compound concrete pads
    val centers =
      arrayOf(
        0f to 0f,
        62f to 48f,
        -64f to 52f,
        55f to -60f,
        -58f to -56f,
      )
    for ((cx, cz) in centers) {
      val dx = abs(x - cx)
      val dz = abs(z - cz)
      if (dx < 14f && dz < 14f) {
        return if (mapTheme == MapTheme.ERANGEL_OUTPOST) {
          floatArrayOf(0.32f, 0.35f, 0.37f)
        } else {
          floatArrayOf(0.56f, 0.49f, 0.39f)
        }
      }
    }

    // Dirt road crossways
    val onRoad = abs(x) < 3.6f || abs(z) < 3.6f
    if (onRoad) {
      return if (mapTheme == MapTheme.ERANGEL_OUTPOST) {
        floatArrayOf(0.45f, 0.38f, 0.28f)
      } else {
        floatArrayOf(0.62f, 0.47f, 0.31f)
      }
    }

    return when (mapTheme) {
      MapTheme.ERANGEL_OUTPOST -> {
        if (ny < 0.84f || y > 7.5f) {
          floatArrayOf(0.38f, 0.39f, 0.36f) // Rocky slope
        } else {
          val patch = (sin(x * 0.11f) * cos(z * 0.11f) + 1f) * 0.5f
          floatArrayOf(
            0.16f + patch * 0.08f,
            0.36f + patch * 0.11f,
            0.14f + patch * 0.04f,
          )
        }
      }
      MapTheme.MIRAMAR_RUINS -> {
        if (ny < 0.84f || y > 8.0f) {
          floatArrayOf(0.54f, 0.36f, 0.24f) // Canyon rock
        } else {
          val dune = (sin(x * 0.09f) * cos(z * 0.09f) + 1f) * 0.5f
          floatArrayOf(
            0.68f + dune * 0.09f,
            0.53f + dune * 0.07f,
            0.34f + dune * 0.05f,
          )
        }
      }
    }
  }

  private fun addCompound(cx: Float, cz: Float, rng: Random, primaryLoot: LootKind) {
    val baseY = getTerrainHeight(cx, cz)
    patrolPoints.add(Vec3(cx, baseY, cz))

    // Military warehouse / bunker walls (open-courtyard layout with cover)
    val wallColor =
      if (mapTheme == MapTheme.ERANGEL_OUTPOST) floatArrayOf(0.42f, 0.45f, 0.44f)
      else floatArrayOf(0.70f, 0.60f, 0.47f)
    val roofColor =
      if (mapTheme == MapTheme.ERANGEL_OUTPOST) floatArrayOf(0.24f, 0.30f, 0.36f)
      else floatArrayOf(0.58f, 0.34f, 0.23f)

    // North & South cover walls with center doorways
    structures.add(
      WorldBox(cx - 8f, baseY, cz - 8f, cx - 2.2f, baseY + 4.2f, cz - 7f, wallColor[0], wallColor[1], wallColor[2], StructureKind.WAREHOUSE)
    )
    structures.add(
      WorldBox(cx + 2.2f, baseY, cz - 8f, cx + 8f, baseY + 4.2f, cz - 7f, wallColor[0], wallColor[1], wallColor[2], StructureKind.WAREHOUSE)
    )
    structures.add(
      WorldBox(cx - 8f, baseY, cz + 7f, cx - 2.2f, baseY + 4.2f, cz + 8f, wallColor[0], wallColor[1], wallColor[2], StructureKind.WAREHOUSE)
    )
    structures.add(
      WorldBox(cx + 2.2f, baseY, cz + 7f, cx + 8f, baseY + 4.2f, cz + 8f, wallColor[0], wallColor[1], wallColor[2], StructureKind.WAREHOUSE)
    )
    // West wall & East shipping container
    structures.add(
      WorldBox(cx - 8f, baseY, cz - 7f, cx - 7f, baseY + 4.2f, cz + 7f, wallColor[0], wallColor[1], wallColor[2], StructureKind.WAREHOUSE)
    )
    // Roof overhang
    structures.add(
      WorldBox(cx - 8.4f, baseY + 4.2f, cz - 8.4f, cx + 8.4f, baseY + 4.9f, cz + 8.4f, roofColor[0], roofColor[1], roofColor[2], StructureKind.WAREHOUSE, blocksMovement = false)
    )

    // Shipping containers & supply crates inside/outside
    val contColor =
      when (rng.nextInt(3)) {
        0 -> floatArrayOf(0.18f, 0.35f, 0.52f)
        1 -> floatArrayOf(0.58f, 0.22f, 0.18f)
        else -> floatArrayOf(0.28f, 0.38f, 0.24f)
      }
    structures.add(
      WorldBox(cx + 11f, baseY, cz - 3f, cx + 14.5f, baseY + 3.2f, cz + 4.5f, contColor[0], contColor[1], contColor[2], StructureKind.CONTAINER)
    )
    structures.add(
      WorldBox(cx - 3f, baseY, cz - 2f, cx - 1f, baseY + 1.5f, cz + 0.5f, 0.55f, 0.40f, 0.22f, StructureKind.CRATE)
    )
    structures.add(
      WorldBox(cx + 2f, baseY, cz + 1.5f, cx + 3.8f, baseY + 1.5f, cz + 3.3f, 0.55f, 0.40f, 0.22f, StructureKind.CRATE)
    )

    // Watchtower nearby
    val tx = cx - 13f
    val tz = cz - 11f
    val ty = getTerrainHeight(tx, tz)
    structures.add(
      WorldBox(tx - 1.6f, ty, tz - 1.6f, tx + 1.6f, ty + 5.5f, tz + 1.6f, 0.35f, 0.34f, 0.32f, StructureKind.WATCHTOWER)
    )

    // Compound loot drops
    lootPickups.add(LootPickup("loot_${cx}_${cz}_1", cx, baseY + 0.5f, cz, primaryLoot))
    lootPickups.add(LootPickup("loot_${cx}_${cz}_2", cx + 4.5f, baseY + 0.5f, cz - 3.5f, LootKind.MEDKIT))
    lootPickups.add(LootPickup("loot_${cx}_${cz}_3", cx - 4.2f, baseY + 0.5f, cz + 3.8f, LootKind.ARMOR_VEST))
  }

  private fun generateCompoundsAndProps() {
    val rng = Random(seed)
    addCompound(0f, 0f, rng, LootKind.WEAPON_AWM)
    addCompound(62f, 48f, rng, LootKind.WEAPON_AKM)
    addCompound(-64f, 52f, rng, LootKind.WEAPON_UMP45)
    addCompound(55f, -60f, rng, LootKind.WEAPON_AKM)
    addCompound(-58f, -56f, rng, LootKind.MEDKIT)

    // Outer bunkers, shipping containers & patrol waypoints
    val containerCoords =
      listOf(
        26f to -18f,
        -28f to 22f,
        34f to 30f,
        -32f to -30f,
        88f to -10f,
        -90f to 14f,
        12f to 92f,
        -15f to -94f,
      )
    containerCoords.forEachIndexed { idx, (bx, bz) ->
      val by = getTerrainHeight(bx, bz)
      patrolPoints.add(Vec3(bx, by, bz))
      val col =
        if (idx % 2 == 0) floatArrayOf(0.24f, 0.36f, 0.45f)
        else floatArrayOf(0.50f, 0.28f, 0.20f)
      structures.add(
        WorldBox(bx - 2.2f, by, bz - 3.5f, bx + 2.2f, by + 2.9f, bz + 3.5f, col[0], col[1], col[2], StructureKind.CONTAINER)
      )
      lootPickups.add(
        LootPickup(
          "outer_loot_$idx",
          bx + 3.4f,
          by + 0.5f,
          bz,
          if (idx % 2 == 0) LootKind.AMMO_CRATE else LootKind.MEDKIT,
        )
      )
    }

    // Scatter trees & boulders for natural tactical cover
    for (i in 0 until 75) {
      val px = (rng.nextFloat() * 2f - 1f) * 145f
      val pz = (rng.nextFloat() * 2f - 1f) * 145f
      // Keep roads and compound centers clear
      if (abs(px) < 6f || abs(pz) < 6f) continue
      if (sqrt(px * px + pz * pz) < 20f) continue
      val py = getTerrainHeight(px, pz)
      if (i % 3 == 0) {
        // Boulder cover
        val r = 1.4f + rng.nextFloat() * 1.4f
        val rc = if (mapTheme == MapTheme.ERANGEL_OUTPOST) floatArrayOf(0.42f, 0.43f, 0.41f) else floatArrayOf(0.58f, 0.41f, 0.29f)
        structures.add(WorldBox(px - r, py - 0.3f, pz - r, px + r, py + r * 1.3f, pz + r, rc[0], rc[1], rc[2], StructureKind.ROCK))
      } else {
        // Tree trunk + canopy
        val trunkH = 3.2f + rng.nextFloat() * 1.5f
        structures.add(WorldBox(px - 0.42f, py, pz - 0.42f, px + 0.42f, py + trunkH, pz + 0.42f, 0.36f, 0.24f, 0.14f, StructureKind.TREE_TRUNK))
        val leafColor =
          if (mapTheme == MapTheme.ERANGEL_OUTPOST) floatArrayOf(0.13f, 0.38f, 0.15f)
          else floatArrayOf(0.28f, 0.42f, 0.19f)
        structures.add(
          WorldBox(px - 2.1f, py + trunkH - 0.5f, pz - 2.1f, px + 2.1f, py + trunkH + 3.1f, pz + 2.1f, leafColor[0], leafColor[1], leafColor[2], StructureKind.TREE_CANOPY, blocksMovement = false, blocksBullets = false)
        )
      }
    }
  }

  fun resolveHorizontalCollision(x: Float, y: Float, z: Float, radius: Float = 0.55f): Pair<Float, Float> {
    var nx = x.coerceIn(-worldHalfSize, worldHalfSize)
    var nz = z.coerceIn(-worldHalfSize, worldHalfSize)

    for (box in structures) {
      if (!box.blocksMovement) continue
      if (y + 1.6f < box.minY || y > box.maxY - 0.1f) continue

      val closestX = nx.coerceIn(box.minX, box.maxX)
      val closestZ = nz.coerceIn(box.minZ, box.maxZ)
      val dx = nx - closestX
      val dz = nz - closestZ
      val distSq = dx * dx + dz * dz
      if (distSq < radius * radius) {
        val dist = sqrt(distSq)
        if (dist > 1e-4f) {
          val push = radius - dist
          nx += (dx / dist) * push
          nz += (dz / dist) * push
        } else {
          // Push out along shallowest axis
          val penLeft = abs(nx - box.minX)
          val penRight = abs(box.maxX - nx)
          val penFront = abs(nz - box.minZ)
          val penBack = abs(box.maxZ - nz)
          val minPen = min(min(penLeft, penRight), min(penFront, penBack))
          when (minPen) {
            penLeft -> nx = box.minX - radius
            penRight -> nx = box.maxX + radius
            penFront -> nz = box.minZ - radius
            else -> nz = box.maxZ + radius
          }
        }
      }
    }
    return nx to nz
  }

  fun raycastWorldDistance(origin: Vec3, dir: Vec3, maxDist: Float): Float {
    var closest = maxDist

    // Ray vs structure AABBs
    for (box in structures) {
      if (!box.blocksBullets) continue
      val hitT = intersectRayAabb(origin, dir, box)
      if (hitT != null && hitT in 0.2f..closest) {
        closest = hitT
      }
    }

    // Raymarch terrain height check
    val step = 1.6f
    var t = 1.2f
    while (t < closest) {
      val px = origin.x + dir.x * t
      val py = origin.y + dir.y * t
      val pz = origin.z + dir.z * t
      val th = getTerrainHeight(px, pz)
      if (py <= th) {
        closest = t
        break
      }
      t += step
    }

    return closest
  }

  private fun intersectRayAabb(origin: Vec3, dir: Vec3, box: WorldBox): Float? {
    var tMin = 0f
    var tMax = 1000f

    val axes =
      arrayOf(
        Triple(origin.x, dir.x, box.minX to box.maxX),
        Triple(origin.y, dir.y, box.minY to box.maxY),
        Triple(origin.z, dir.z, box.minZ to box.maxZ),
      )

    for ((orig, d, bounds) in axes) {
      if (abs(d) < 1e-6f) {
        if (orig < bounds.first || orig > bounds.second) return null
      } else {
        val invD = 1f / d
        var t1 = (bounds.first - orig) * invD
        var t2 = (bounds.second - orig) * invD
        if (t1 > t2) {
          val tmp = t1
          t1 = t2
          t2 = tmp
        }
        tMin = max(tMin, t1)
        tMax = min(tMax, t2)
        if (tMin > tMax) return null
      }
    }
    return if (tMin >= 0f) tMin else null
  }
}
