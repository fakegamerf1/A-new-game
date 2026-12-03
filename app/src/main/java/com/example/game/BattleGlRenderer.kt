package com.example.game

import android.opengl.GLES30
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import com.example.data.MapTheme
import com.example.data.WeaponType
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.cos
import kotlin.math.sin

class BattleGlRenderer(
  private val simulator: CombatSimulator,
) : GLSurfaceView.Renderer {

  private var worldProgram = 0
  private var zoneProgram = 0

  private lateinit var terrainMesh: GlMesh
  private lateinit var structuresMesh: GlMesh
  private lateinit var cubeMesh: GlMesh
  private lateinit var zoneMesh: GlMesh

  private val projMatrix = FloatArray(16)
  private val viewMatrix = FloatArray(16)
  private val modelMatrix = FloatArray(16)
  private val mvpMatrix = FloatArray(16)
  private val tmpMatrix = FloatArray(16)

  private var aspectRatio = 16f / 9f
  private var lastFrameNs = System.nanoTime()

  // World shader locations
  private var uMvpLoc = 0
  private var uModelLoc = 0
  private var uCamPosLoc = 0
  private var uTintLoc = 0
  private var uFogColorLoc = 0
  private var uSunDirLoc = 0
  private var uGridDetailLoc = 0

  // Zone shader locations
  private var uZoneMvpLoc = 0
  private var uZoneTimeLoc = 0

  override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
    val isDesert = simulator.mapTheme == MapTheme.MIRAMAR_RUINS
    if (isDesert) {
      GLES30.glClearColor(0.84f, 0.67f, 0.48f, 1f)
    } else {
      GLES30.glClearColor(0.42f, 0.65f, 0.85f, 1f)
    }
    GLES30.glEnable(GLES30.GL_DEPTH_TEST)
    GLES30.glEnable(GLES30.GL_CULL_FACE)
    GLES30.glCullFace(GLES30.GL_BACK)

    worldProgram = createProgram(WORLD_VERTEX_SHADER, WORLD_FRAGMENT_SHADER)
    zoneProgram = createProgram(ZONE_VERTEX_SHADER, ZONE_FRAGMENT_SHADER)

    uMvpLoc = GLES30.glGetUniformLocation(worldProgram, "uMvp")
    uModelLoc = GLES30.glGetUniformLocation(worldProgram, "uModel")
    uCamPosLoc = GLES30.glGetUniformLocation(worldProgram, "uCamPos")
    uTintLoc = GLES30.glGetUniformLocation(worldProgram, "uTint")
    uFogColorLoc = GLES30.glGetUniformLocation(worldProgram, "uFogColor")
    uSunDirLoc = GLES30.glGetUniformLocation(worldProgram, "uSunDir")
    uGridDetailLoc = GLES30.glGetUniformLocation(worldProgram, "uGridDetail")

    uZoneMvpLoc = GLES30.glGetUniformLocation(zoneProgram, "uMvp")
    uZoneTimeLoc = GLES30.glGetUniformLocation(zoneProgram, "uTime")

    terrainMesh = MeshBuilder.buildTerrainMesh(simulator.world)
    structuresMesh = MeshBuilder.buildStructuresMesh(simulator.world)
    cubeMesh = MeshBuilder.buildUnitCubeMesh()
    zoneMesh = MeshBuilder.buildZoneCylinderMesh()
    lastFrameNs = System.nanoTime()
  }

  override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
    GLES30.glViewport(0, 0, width, height)
    aspectRatio = width.toFloat() / height.coerceAtLeast(1).toFloat()
  }

  override fun onDrawFrame(gl: GL10?) {
    val nowNs = System.nanoTime()
    val dt = ((nowNs - lastFrameNs) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
    lastFrameNs = nowNs

    simulator.step(dt)
    val snap = simulator.snapshotForRender()

    GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT)

    Matrix.perspectiveM(projMatrix, 0, snap.fovDeg, aspectRatio, 0.25f, 450f)

    val yawRad = Math.toRadians(snap.camYaw.toDouble()).toFloat()
    val pitchRad = Math.toRadians(snap.camPitch.toDouble()).toFloat()
    val lookX = snap.camX + sin(yawRad) * cos(pitchRad) * 10f
    val lookY = snap.camY - sin(pitchRad) * 10f
    val lookZ = snap.camZ - cos(yawRad) * cos(pitchRad) * 10f
    Matrix.setLookAtM(
      viewMatrix,
      0,
      snap.camX,
      snap.camY,
      snap.camZ,
      lookX,
      lookY,
      lookZ,
      0f,
      1f,
      0f,
    )

    GLES30.glUseProgram(worldProgram)
    GLES30.glUniform3f(uCamPosLoc, snap.camX, snap.camY, snap.camZ)
    if (simulator.mapTheme == MapTheme.MIRAMAR_RUINS) {
      GLES30.glUniform3f(uFogColorLoc, 0.84f, 0.67f, 0.48f)
      GLES30.glUniform3f(uSunDirLoc, 0.55f, 0.72f, 0.42f)
    } else {
      GLES30.glUniform3f(uFogColorLoc, 0.48f, 0.68f, 0.84f)
      GLES30.glUniform3f(uSunDirLoc, 0.52f, 0.78f, 0.35f)
    }

    // 1. Draw Terrain
    Matrix.setIdentityM(modelMatrix, 0)
    GLES30.glUniform3f(uTintLoc, 1f, 1f, 1f)
    GLES30.glUniform1f(uGridDetailLoc, 1f)
    drawMesh(terrainMesh)

    // 2. Draw Structures
    Matrix.setIdentityM(modelMatrix, 0)
    GLES30.glUniform3f(uTintLoc, 1f, 1f, 1f)
    GLES30.glUniform1f(uGridDetailLoc, 0.4f)
    drawMesh(structuresMesh)

    // 3. Draw Transport Plane overhead
    GLES30.glUniform1f(uGridDetailLoc, 0f)
    drawBox(snap.planeX, snap.planeY, snap.planeZ, 0f, 3.2f, 2.4f, 14f, 0.35f, 0.38f, 0.42f)
    drawBox(snap.planeX, snap.planeY + 0.5f, snap.planeZ - 1.2f, 0f, 18f, 0.45f, 2.8f, 0.42f, 0.45f, 0.48f)

    // 4. Draw Loot Pickups (bobbing + rotating)
    for ((idx, item) in snap.pickups.withIndex()) {
      val bob = sin(snap.elapsedSec * 3.5f + idx) * 0.16f
      val rot = (snap.elapsedSec * 70f + idx * 40f) % 360f
      val (r, g, b) =
        when (item.kind) {
          LootKind.MEDKIT -> Triple(0.18f, 0.92f, 0.42f)
          LootKind.ARMOR_VEST -> Triple(0.22f, 0.72f, 0.98f)
          LootKind.AMMO_CRATE -> Triple(0.95f, 0.72f, 0.18f)
          LootKind.WEAPON_AWM -> Triple(0.96f, 0.28f, 0.36f)
          LootKind.WEAPON_AKM, LootKind.WEAPON_UMP45 -> Triple(0.98f, 0.56f, 0.16f)
        }
      drawBox(item.x, item.y + bob, item.z, rot, 0.72f, 0.52f, 0.72f, r, g, b)
    }

    // 5. Draw Articulated 3D Combatants
    for (c in snap.combatants) {
      drawOperator(c)
    }

    // 6. Draw Bullet Tracers
    for (tr in snap.tracers) {
      val mx = (tr.x0 + tr.x1) * 0.5f
      val my = (tr.y0 + tr.y1) * 0.5f
      val mz = (tr.z0 + tr.z1) * 0.5f
      val dx = tr.x1 - tr.x0
      val dy = tr.y1 - tr.y0
      val dz = tr.z1 - tr.z0
      val len = kotlin.math.sqrt(dx * dx + dy * dy + dz * dz).coerceAtLeast(0.2f)
      val tYaw = Math.toDegrees(kotlin.math.atan2(dx.toDouble(), (-dz).toDouble())).toFloat()
      val horiz = kotlin.math.sqrt(dx * dx + dz * dz).coerceAtLeast(0.01f)
      val tPitch = -Math.toDegrees(kotlin.math.atan2(dy.toDouble(), horiz.toDouble())).toFloat()
      drawOrientedBox(mx, my, mz, tYaw, tPitch, 0.06f, 0.06f, len, tr.r, tr.g, tr.b)
    }

    // 7. Draw Translucent Shrinking Blue Zone Wall
    GLES30.glEnable(GLES30.GL_BLEND)
    GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
    GLES30.glDisable(GLES30.GL_CULL_FACE)
    GLES30.glDepthMask(false)

    GLES30.glUseProgram(zoneProgram)
    Matrix.setIdentityM(modelMatrix, 0)
    Matrix.translateM(modelMatrix, 0, snap.zoneCenterX, 0f, snap.zoneCenterZ)
    Matrix.scaleM(modelMatrix, 0, snap.zoneRadius, 1f, snap.zoneRadius)
    Matrix.multiplyMM(tmpMatrix, 0, viewMatrix, 0, modelMatrix, 0)
    Matrix.multiplyMM(mvpMatrix, 0, projMatrix, 0, tmpMatrix, 0)
    GLES30.glUniformMatrix4fv(uZoneMvpLoc, 1, false, mvpMatrix, 0)
    GLES30.glUniform1f(uZoneTimeLoc, snap.elapsedSec)
    drawMeshAttributesOnly(zoneMesh)

    GLES30.glDepthMask(true)
    GLES30.glEnable(GLES30.GL_CULL_FACE)
    GLES30.glDisable(GLES30.GL_BLEND)
  }

  private fun drawOperator(c: CombatantRenderData) {
    val yawRad = Math.toRadians(c.yaw.toDouble()).toFloat()
    val fwdX = sin(yawRad)
    val fwdZ = -cos(yawRad)
    val rightX = cos(yawRad)
    val rightZ = sin(yawRad)

    val crouchDrop = if (c.crouching) 0.35f else 0f
    val legSwing = sin(c.stridePhase) * 0.25f

    // Team/Enemy Tactical Palette
    val (vestR, vestG, vestB) =
      when {
        c.isLocal -> Triple(0.20f, 0.32f, 0.24f)
        c.isBot -> Triple(0.45f, 0.24f, 0.22f)
        else -> Triple(0.24f, 0.34f, 0.48f)
      }
    val (helmetR, helmetG, helmetB) =
      when {
        c.isLocal -> Triple(0.86f, 0.65f, 0.18f)
        c.isBot -> Triple(0.75f, 0.22f, 0.24f)
        else -> Triple(0.20f, 0.72f, 0.92f)
      }

    // Parachute canopy when airborne
    if (c.parachuting) {
      drawBox(c.x, c.y + 3.8f, c.z, c.yaw, 2.8f, 0.45f, 1.9f, 0.95f, 0.65f, 0.15f)
      drawBox(c.x - rightX * 0.8f, c.y + 2.4f, c.z - rightZ * 0.8f, c.yaw, 0.05f, 2.2f, 0.05f, 0.85f, 0.85f, 0.85f)
      drawBox(c.x + rightX * 0.8f, c.y + 2.4f, c.z + rightZ * 0.8f, c.yaw, 0.05f, 2.2f, 0.05f, 0.85f, 0.85f, 0.85f)
    }

    // Left & Right Legs
    val legH = 0.75f - crouchDrop * 0.5f
    drawBox(
      c.x - rightX * 0.17f + fwdX * legSwing,
      c.y + legH * 0.5f,
      c.z - rightZ * 0.17f + fwdZ * legSwing,
      c.yaw,
      0.24f,
      legH,
      0.26f,
      0.16f,
      0.18f,
      0.21f,
    )
    drawBox(
      c.x + rightX * 0.17f - fwdX * legSwing,
      c.y + legH * 0.5f,
      c.z + rightZ * 0.17f - fwdZ * legSwing,
      c.yaw,
      0.24f,
      legH,
      0.26f,
      0.16f,
      0.18f,
      0.21f,
    )

    // Tactical Vest Torso + Backpack
    val torsoY = c.y + legH + 0.36f
    drawBox(c.x, torsoY, c.z, c.yaw, 0.56f, 0.68f, 0.34f, vestR, vestG, vestB)
    drawBox(c.x - fwdX * 0.24f, torsoY + 0.04f, c.z - fwdZ * 0.24f, c.yaw, 0.38f, 0.48f, 0.18f, 0.25f, 0.24f, 0.20f)

    // Helmet + Visor
    val headY = torsoY + 0.54f
    drawBox(c.x, headY, c.z, c.yaw, 0.38f, 0.38f, 0.38f, helmetR, helmetG, helmetB)
    drawBox(c.x + fwdX * 0.17f, headY + 0.02f, c.z + fwdZ * 0.17f, c.yaw, 0.32f, 0.12f, 0.08f, 0.05f, 0.85f, 0.95f)

    // Right Arm & Weapon
    val gunLen = if (c.weapon == WeaponType.AWM) 1.15f else 0.85f
    val gunX = c.x + rightX * 0.33f + fwdX * 0.42f
    val gunY = torsoY + 0.12f
    val gunZ = c.z + rightZ * 0.33f + fwdZ * 0.42f
    drawBox(gunX, gunY, gunZ, c.yaw, 0.10f, 0.14f, gunLen, 0.15f, 0.16f, 0.18f)

    // Muzzle flash star
    if (c.firing) {
      val mx = gunX + fwdX * (gunLen * 0.58f)
      val mz = gunZ + fwdZ * (gunLen * 0.58f)
      drawBox(mx, gunY, mz, c.yaw + 45f, 0.28f, 0.28f, 0.28f, 1.0f, 0.85f, 0.25f)
    }
  }

  private fun drawBox(
    x: Float,
    y: Float,
    z: Float,
    yawDeg: Float,
    sx: Float,
    sy: Float,
    sz: Float,
    r: Float,
    g: Float,
    b: Float,
  ) {
    Matrix.setIdentityM(modelMatrix, 0)
    Matrix.translateM(modelMatrix, 0, x, y, z)
    Matrix.rotateM(modelMatrix, 0, -yawDeg, 0f, 1f, 0f)
    Matrix.scaleM(modelMatrix, 0, sx, sy, sz)
    GLES30.glUniform3f(uTintLoc, r, g, b)
    drawMesh(cubeMesh)
  }

  private fun drawOrientedBox(
    x: Float,
    y: Float,
    z: Float,
    yawDeg: Float,
    pitchDeg: Float,
    sx: Float,
    sy: Float,
    sz: Float,
    r: Float,
    g: Float,
    b: Float,
  ) {
    Matrix.setIdentityM(modelMatrix, 0)
    Matrix.translateM(modelMatrix, 0, x, y, z)
    Matrix.rotateM(modelMatrix, 0, -yawDeg, 0f, 1f, 0f)
    Matrix.rotateM(modelMatrix, 0, -pitchDeg, 1f, 0f, 0f)
    Matrix.scaleM(modelMatrix, 0, sx, sy, sz)
    GLES30.glUniform3f(uTintLoc, r, g, b)
    drawMesh(cubeMesh)
  }

  private fun drawMesh(mesh: GlMesh) {
    Matrix.multiplyMM(tmpMatrix, 0, viewMatrix, 0, modelMatrix, 0)
    Matrix.multiplyMM(mvpMatrix, 0, projMatrix, 0, tmpMatrix, 0)
    GLES30.glUniformMatrix4fv(uMvpLoc, 1, false, mvpMatrix, 0)
    GLES30.glUniformMatrix4fv(uModelLoc, 1, false, modelMatrix, 0)
    drawMeshAttributesOnly(mesh)
  }

  private fun drawMeshAttributesOnly(mesh: GlMesh) {
    mesh.vertexBuffer.position(0)
    GLES30.glEnableVertexAttribArray(0)
    GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, GlMesh.STRIDE_BYTES, mesh.vertexBuffer)

    mesh.vertexBuffer.position(3)
    GLES30.glEnableVertexAttribArray(1)
    GLES30.glVertexAttribPointer(1, 3, GLES30.GL_FLOAT, false, GlMesh.STRIDE_BYTES, mesh.vertexBuffer)

    mesh.vertexBuffer.position(6)
    GLES30.glEnableVertexAttribArray(2)
    GLES30.glVertexAttribPointer(2, 3, GLES30.GL_FLOAT, false, GlMesh.STRIDE_BYTES, mesh.vertexBuffer)

    GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, mesh.vertexCount)

    GLES30.glDisableVertexAttribArray(0)
    GLES30.glDisableVertexAttribArray(1)
    GLES30.glDisableVertexAttribArray(2)
  }

  private fun createProgram(vsCode: String, fsCode: String): Int {
    val vs = compileShader(GLES30.GL_VERTEX_SHADER, vsCode)
    val fs = compileShader(GLES30.GL_FRAGMENT_SHADER, fsCode)
    val prog = GLES30.glCreateProgram()
    GLES30.glAttachShader(prog, vs)
    GLES30.glAttachShader(prog, fs)
    GLES30.glLinkProgram(prog)
    return prog
  }

  private fun compileShader(type: Int, code: String): Int {
    val shader = GLES30.glCreateShader(type)
    GLES30.glShaderSource(shader, code)
    GLES30.glCompileShader(shader)
    return shader
  }

  companion object {
    private const val WORLD_VERTEX_SHADER = """#version 300 es
      layout(location = 0) in vec3 aPos;
      layout(location = 1) in vec3 aNormal;
      layout(location = 2) in vec3 aColor;

      uniform mat4 uMvp;
      uniform mat4 uModel;

      out vec3 vWorldPos;
      out vec3 vNormal;
      out vec3 vColor;

      void main() {
        vec4 worldPos = uModel * vec4(aPos, 1.0);
        vWorldPos = worldPos.xyz;
        vNormal = normalize(mat3(uModel) * aNormal);
        vColor = aColor;
        gl_Position = uMvp * vec4(aPos, 1.0);
      }
    """

    private const val WORLD_FRAGMENT_SHADER = """#version 300 es
      precision highp float;

      in vec3 vWorldPos;
      in vec3 vNormal;
      in vec3 vColor;

      uniform vec3 uCamPos;
      uniform vec3 uTint;
      uniform vec3 uFogColor;
      uniform vec3 uSunDir;
      uniform float uGridDetail;

      out vec4 fragColor;

      void main() {
        vec3 baseColor = vColor * uTint;

        // Procedural micro-detail grain for crisp ground & tactical surfaces
        if (uGridDetail > 0.1) {
          float gx = abs(fract(vWorldPos.x * 0.5) - 0.5);
          float gz = abs(fract(vWorldPos.z * 0.5) - 0.5);
          float detail = smoothstep(0.46, 0.50, max(gx, gz)) * 0.06 * uGridDetail;
          float checker = sin(vWorldPos.x * 1.9) * cos(vWorldPos.z * 1.9) * 0.035 * uGridDetail;
          baseColor *= (1.0 - detail + checker);
        }

        vec3 N = normalize(vNormal);
        vec3 L = normalize(uSunDir);
        vec3 V = normalize(uCamPos - vWorldPos);
        vec3 H = normalize(L + V);

        float ndotl = max(dot(N, L), 0.0);
        float hemi = 0.5 + 0.5 * N.y;
        vec3 ambient = mix(vec3(0.22, 0.24, 0.28), vec3(0.42, 0.52, 0.64), hemi);
        float spec = pow(max(dot(N, H), 0.0), 28.0) * 0.22;

        vec3 lit = baseColor * (ambient * 0.82 + vec3(1.0, 0.95, 0.86) * ndotl * 0.92) + vec3(spec);

        float dist = length(uCamPos - vWorldPos);
        float fog = clamp((dist - 85.0) / 185.0, 0.0, 0.88);
        vec3 finalCol = mix(lit, uFogColor, fog);

        fragColor = vec4(finalCol, 1.0);
      }
    """

    private const val ZONE_VERTEX_SHADER = """#version 300 es
      layout(location = 0) in vec3 aPos;
      layout(location = 1) in vec3 aNormal;
      layout(location = 2) in vec3 aColor;

      uniform mat4 uMvp;

      out vec3 vLocalPos;

      void main() {
        vLocalPos = aPos;
        gl_Position = uMvp * vec4(aPos, 1.0);
      }
    """

    private const val ZONE_FRAGMENT_SHADER = """#version 300 es
      precision mediump float;

      in vec3 vLocalPos;
      uniform float uTime;

      out vec4 fragColor;

      void main() {
        float scan = 0.5 + 0.5 * sin(vLocalPos.y * 0.85 - uTime * 4.5);
        float pulse = 0.22 + 0.14 * scan;
        vec3 col = mix(vec3(0.0, 0.65, 1.0), vec3(0.35, 0.92, 1.0), scan);
        fragColor = vec4(col, pulse);
      }
    """
  }
}
