package com.example.game

import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

class GlMesh(
  val vertexBuffer: FloatBuffer,
  val vertexCount: Int,
) {
  companion object {
    const val FLOATS_PER_VERTEX = 9 // pos(3) + normal(3) + color(3)
    const val STRIDE_BYTES = FLOATS_PER_VERTEX * 4
  }
}

object MeshBuilder {

  fun buildTerrainMesh(world: BattleWorld, gridSteps: Int = 88): GlMesh {
    val half = world.worldHalfSize + 15f
    val step = (half * 2f) / gridSteps
    val quadCount = gridSteps * gridSteps
    val floats = FloatArray(quadCount * 6 * GlMesh.FLOATS_PER_VERTEX)
    var idx = 0

    fun emitVertex(x: Float, z: Float) {
      val y = world.getTerrainHeight(x, z)
      val n = world.getTerrainNormal(x, z)
      val c = world.getTerrainColor(x, z, y, n.y)
      floats[idx++] = x
      floats[idx++] = y
      floats[idx++] = z
      floats[idx++] = n.x
      floats[idx++] = n.y
      floats[idx++] = n.z
      floats[idx++] = c[0]
      floats[idx++] = c[1]
      floats[idx++] = c[2]
    }

    for (gz in 0 until gridSteps) {
      val z0 = -half + gz * step
      val z1 = z0 + step
      for (gx in 0 until gridSteps) {
        val x0 = -half + gx * step
        val x1 = x0 + step

        // Tri 1
        emitVertex(x0, z0)
        emitVertex(x0, z1)
        emitVertex(x1, z1)
        // Tri 2
        emitVertex(x0, z0)
        emitVertex(x1, z1)
        emitVertex(x1, z0)
      }
    }

    return toGlMesh(floats)
  }

  fun buildStructuresMesh(world: BattleWorld): GlMesh {
    val list = ArrayList<Float>(world.structures.size * 36 * GlMesh.FLOATS_PER_VERTEX)
    for (box in world.structures) {
      if (box.kind == StructureKind.TREE_CANOPY) {
        appendPyramid(
          list,
          (box.minX + box.maxX) * 0.5f,
          box.minY,
          (box.minZ + box.maxZ) * 0.5f,
          (box.maxX - box.minX) * 0.52f,
          box.maxY - box.minY,
          box.r,
          box.g,
          box.b,
        )
      } else {
        appendBox(
          list,
          box.minX,
          box.minY,
          box.minZ,
          box.maxX,
          box.maxY,
          box.maxZ,
          box.r,
          box.g,
          box.b,
        )
      }
    }
    return toGlMesh(list.toFloatArray())
  }

  fun buildUnitCubeMesh(): GlMesh {
    val list = ArrayList<Float>(36 * GlMesh.FLOATS_PER_VERTEX)
    appendBox(list, -0.5f, -0.5f, -0.5f, 0.5f, 0.5f, 0.5f, 1f, 1f, 1f)
    return toGlMesh(list.toFloatArray())
  }

  fun buildZoneCylinderMesh(segments: Int = 64): GlMesh {
    val floats = FloatArray(segments * 6 * GlMesh.FLOATS_PER_VERTEX)
    var idx = 0
    fun push(x: Float, y: Float, z: Float, nx: Float, nz: Float) {
      floats[idx++] = x
      floats[idx++] = y
      floats[idx++] = z
      floats[idx++] = nx
      floats[idx++] = 0f
      floats[idx++] = nz
      floats[idx++] = 0f
      floats[idx++] = 0.83f
      floats[idx++] = 1f
    }
    for (i in 0 until segments) {
      val a0 = (i.toFloat() / segments) * (2f * PI.toFloat())
      val a1 = ((i + 1).toFloat() / segments) * (2f * PI.toFloat())
      val x0 = cos(a0)
      val z0 = sin(a0)
      val x1 = cos(a1)
      val z1 = sin(a1)
      push(x0, -20f, z0, x0, z0)
      push(x0, 90f, z0, x0, z0)
      push(x1, 90f, z1, x1, z1)

      push(x0, -20f, z0, x0, z0)
      push(x1, 90f, z1, x1, z1)
      push(x1, -20f, z1, x1, z1)
    }
    return toGlMesh(floats)
  }

  private fun appendBox(
    out: MutableList<Float>,
    x0: Float,
    y0: Float,
    z0: Float,
    x1: Float,
    y1: Float,
    z1: Float,
    r: Float,
    g: Float,
    b: Float,
  ) {
    fun v(x: Float, y: Float, z: Float, nx: Float, ny: Float, nz: Float) {
      out.add(x); out.add(y); out.add(z)
      out.add(nx); out.add(ny); out.add(nz)
      out.add(r); out.add(g); out.add(b)
    }

    // Front (+Z)
    v(x0, y0, z1, 0f, 0f, 1f); v(x1, y0, z1, 0f, 0f, 1f); v(x1, y1, z1, 0f, 0f, 1f)
    v(x0, y0, z1, 0f, 0f, 1f); v(x1, y1, z1, 0f, 0f, 1f); v(x0, y1, z1, 0f, 0f, 1f)
    // Back (-Z)
    v(x1, y0, z0, 0f, 0f, -1f); v(x0, y0, z0, 0f, 0f, -1f); v(x0, y1, z0, 0f, 0f, -1f)
    v(x1, y0, z0, 0f, 0f, -1f); v(x0, y1, z0, 0f, 0f, -1f); v(x1, y1, z0, 0f, 0f, -1f)
    // Left (-X)
    v(x0, y0, z0, -1f, 0f, 0f); v(x0, y0, z1, -1f, 0f, 0f); v(x0, y1, z1, -1f, 0f, 0f)
    v(x0, y0, z0, -1f, 0f, 0f); v(x0, y1, z1, -1f, 0f, 0f); v(x0, y1, z0, -1f, 0f, 0f)
    // Right (+X)
    v(x1, y0, z1, 1f, 0f, 0f); v(x1, y0, z0, 1f, 0f, 0f); v(x1, y1, z0, 1f, 0f, 0f)
    v(x1, y0, z1, 1f, 0f, 0f); v(x1, y1, z0, 1f, 0f, 0f); v(x1, y1, z1, 1f, 0f, 0f)
    // Top (+Y)
    v(x0, y1, z1, 0f, 1f, 0f); v(x1, y1, z1, 0f, 1f, 0f); v(x1, y1, z0, 0f, 1f, 0f)
    v(x0, y1, z1, 0f, 1f, 0f); v(x1, y1, z0, 0f, 1f, 0f); v(x0, y1, z0, 0f, 1f, 0f)
    // Bottom (-Y)
    v(x0, y0, z0, 0f, -1f, 0f); v(x1, y0, z0, 0f, -1f, 0f); v(x1, y0, z1, 0f, -1f, 0f)
    v(x0, y0, z0, 0f, -1f, 0f); v(x1, y0, z1, 0f, -1f, 0f); v(x0, y0, z1, 0f, -1f, 0f)
  }

  private fun appendPyramid(
    out: MutableList<Float>,
    cx: Float,
    baseY: Float,
    cz: Float,
    halfW: Float,
    height: Float,
    r: Float,
    g: Float,
    b: Float,
  ) {
    val apex = Vec3(cx, baseY + height, cz)
    val c0 = Vec3(cx - halfW, baseY, cz - halfW)
    val c1 = Vec3(cx + halfW, baseY, cz - halfW)
    val c2 = Vec3(cx + halfW, baseY, cz + halfW)
    val c3 = Vec3(cx - halfW, baseY, cz + halfW)

    fun tri(a: Vec3, bPt: Vec3, cPt: Vec3) {
      val e1 = bPt - a
      val e2 = cPt - a
      val n = Vec3(
        e1.y * e2.z - e1.z * e2.y,
        e1.z * e2.x - e1.x * e2.z,
        e1.x * e2.y - e1.y * e2.x,
      ).normalized()
      for (pt in arrayOf(a, bPt, cPt)) {
        out.add(pt.x); out.add(pt.y); out.add(pt.z)
        out.add(n.x); out.add(n.y); out.add(n.z)
        out.add(r); out.add(g); out.add(b)
      }
    }

    tri(c0, c1, apex)
    tri(c1, c2, apex)
    tri(c2, c3, apex)
    tri(c3, c0, apex)
  }

  private fun toGlMesh(data: FloatArray): GlMesh {
    val bb = ByteBuffer.allocateDirect(data.size * 4).order(ByteOrder.nativeOrder())
    val fb = bb.asFloatBuffer()
    fb.put(data)
    fb.position(0)
    return GlMesh(fb, data.size / GlMesh.FLOATS_PER_VERTEX)
  }
}
