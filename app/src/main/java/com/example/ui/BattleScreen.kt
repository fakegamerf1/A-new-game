package com.example.ui

import android.opengl.GLSurfaceView
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material.icons.filled.Healing
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.WeaponType
import com.example.game.BattleGlRenderer
import com.example.game.HudSnapshot
import com.example.ui.theme.ApexAmber
import com.example.ui.theme.ArmorBlue
import com.example.ui.theme.CombatCrimson
import com.example.ui.theme.SquadEmerald
import com.example.ui.theme.TacticalBorder
import com.example.ui.theme.TacticalObsidian
import com.example.ui.theme.TacticalSlate
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.ZoneCyan
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

@Composable
fun BattleScreen(
  viewModel: BattleViewModel,
  onReturnToLobby: () -> Unit,
) {
  val hud by viewModel.hudState.collectAsStateWithLifecycle()
  var glViewRef by remember { mutableStateOf<GLSurfaceView?>(null) }

  BackHandler {
    viewModel.onExitEarly()
    onReturnToLobby()
  }

  DisposableEffect(Unit) {
    onDispose {
      glViewRef?.onPause()
    }
  }

  Box(modifier = Modifier.fillMaxSize().background(TacticalObsidian)) {
    // 1. High-Fidelity 3D OpenGL ES 3.0 Surface
    AndroidView(
      factory = { ctx ->
        GLSurfaceView(ctx).apply {
          setEGLContextClientVersion(3)
          setRenderer(BattleGlRenderer(viewModel.simulator))
          renderMode = GLSurfaceView.RENDERMODE_CONTINUOUSLY
          glViewRef = this
        }
      },
      modifier = Modifier.fillMaxSize(),
    )

    // 2. Red Damage Flash Vignette
    if (hud.damageFlashAlpha > 0.02f) {
      Box(
        modifier =
          Modifier.fillMaxSize()
            .border(
              width = 18.dp,
              color = CombatCrimson.copy(alpha = hud.damageFlashAlpha * 0.65f),
            )
      )
    }

    // 3. Right-Half Camera Touch Look Pad (underneath action buttons)
    Box(
      modifier =
        Modifier.align(Alignment.CenterEnd)
          .fillMaxHeight()
          .fillMaxWidth(0.55f)
          .pointerInput(Unit) {
            detectDragGestures { change, dragAmount ->
              change.consume()
              viewModel.simulator.addLookDelta(dragAmount.x, dragAmount.y)
            }
          }
    )

    // 4. Center Crosshair / Scope Reticle & Hit Marker
    CenterReticleOverlay(hud = hud, modifier = Modifier.align(Alignment.Center))

    // 5. Top HUD (Minimap + Kill Feed on Left, Alive / Kills / Zone / Exit on Right)
    Row(
      modifier =
        Modifier.fillMaxWidth()
          .statusBarsPadding()
          .padding(horizontal = 16.dp, vertical = 8.dp),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.Top,
    ) {
      Row(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.Top,
      ) {
        TacticalMinimap(hud = hud)
        if (hud.killFeed.isNotEmpty()) {
          Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            hud.killFeed.forEach { entry ->
              Surface(
                color = TacticalObsidian.copy(alpha = 0.72f),
                shape = RoundedCornerShape(6.dp),
              ) {
                Text(
                  text = "${entry.killer} [${entry.weapon}] ➔ ${entry.victim}",
                  style = MaterialTheme.typography.labelSmall,
                  color = if (entry.headshot) ApexAmber else TextPrimary,
                  modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                )
              }
            }
          }
        }
      }

      Column(
        horizontalAlignment = Alignment.End,
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        Row(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          HudStatPill(label = "ALIVE", value = "${hud.aliveCount}", accent = TextPrimary)
          HudStatPill(label = "KILLS", value = "${hud.kills}", accent = ApexAmber)
          Surface(
            color = TacticalObsidian.copy(alpha = 0.75f),
            shape = CircleShape,
            border = BorderStroke(1.dp, TacticalBorder),
          ) {
            IconButton(
              onClick = {
                viewModel.onExitEarly()
                onReturnToLobby()
              },
              modifier = Modifier.size(48.dp).testTag("exit_battle_button"),
            ) {
              Icon(
                imageVector = Icons.AutoMirrored.Filled.ExitToApp,
                contentDescription = stringResource(R.string.cd_exit_match),
                tint = TextSecondary,
              )
            }
          }
        }

        Surface(
          color =
            if (hud.outsideZone) CombatCrimson.copy(alpha = 0.85f)
            else TacticalObsidian.copy(alpha = 0.75f),
          shape = RoundedCornerShape(8.dp),
          border = BorderStroke(1.dp, if (hud.outsideZone) CombatCrimson else ZoneCyan),
        ) {
          Text(
            text =
              if (hud.outsideZone) "OUTSIDE ZONE! MOVE IN"
              else if (hud.zoneShrinking) "ZONE SHRINKING • P${hud.zonePhase}"
              else "ZONE P${hud.zonePhase} IN ${hud.zoneTimerSec}s",
            style = MaterialTheme.typography.labelSmall,
            color = TextPrimary,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
          )
        }
      }
    }

    // Parachute & Loot Status Banners
    Column(
      modifier = Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 12.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      if (hud.parachuting) {
        Surface(
          color = ApexAmber.copy(alpha = 0.9f),
          shape = RoundedCornerShape(8.dp),
        ) {
          Text(
            text = "PARACHUTING • STEER WITH LEFT STICK • TAP JUMP TO CUT CHUTE",
            style = MaterialTheme.typography.labelSmall,
            color = TacticalObsidian,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
          )
        }
      }
      if (hud.nearbyLootLabel != null) {
        Surface(
          color = SquadEmerald.copy(alpha = 0.88f),
          shape = RoundedCornerShape(8.dp),
        ) {
          Text(
            text = "COLLECTED ${hud.nearbyLootLabel!!.uppercase()}",
            style = MaterialTheme.typography.labelSmall,
            color = TacticalObsidian,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
          )
        }
      }
      if (hud.healing || hud.reloading) {
        val label = if (hud.healing) "APPLYING MEDKIT..." else "RELOADING..."
        val prog = if (hud.healing) hud.healProgress else hud.reloadProgress
        Surface(
          color = TacticalObsidian.copy(alpha = 0.85f),
          shape = RoundedCornerShape(8.dp),
          border = BorderStroke(1.dp, ApexAmber),
        ) {
          Column(
            modifier = Modifier.width(170.dp).padding(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
          ) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = ApexAmber)
            Spacer(Modifier.height(4.dp))
            LinearProgressIndicator(
              progress = { prog.coerceIn(0f, 1f) },
              color = if (hud.healing) SquadEmerald else ApexAmber,
              trackColor = TacticalSlate,
              modifier = Modifier.fillMaxWidth().height(5.dp),
            )
          }
        }
      }
    }

    // 6. Bottom Touch Controls & Vitals HUD
    Box(
      modifier =
        Modifier.align(Alignment.BottomCenter)
          .fillMaxWidth()
          .navigationBarsPadding()
          .padding(horizontal = 18.dp, vertical = 10.dp),
    ) {
      // Left Thumb: Virtual Movement Joystick + Left Quick Fire Button side-by-side
      Row(
        modifier = Modifier.align(Alignment.BottomStart),
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        VirtualJoystick(
          autoSprinting = hud.autoSprinting,
          onMove = viewModel.simulator::setMoveInput,
          modifier = Modifier.testTag("movement_joystick"),
        )
        FireButton(
          sizeDp = 58,
          onFireChanged = viewModel.simulator::setFiring,
          modifier = Modifier.padding(bottom = 14.dp).testTag("left_fire_button"),
        )
      }

      // Bottom Center: HP, Armor, Medkit, & Weapon Switcher
      Column(
        modifier = Modifier.align(Alignment.BottomCenter).width(260.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          // Medkit Button
          Surface(
            color = TacticalObsidian.copy(alpha = 0.8f),
            shape = RoundedCornerShape(8.dp),
            border = BorderStroke(1.dp, if (hud.medkits > 0) SquadEmerald else TacticalBorder),
            modifier =
              Modifier.size(48.dp)
                .clickable(enabled = hud.medkits > 0) { viewModel.simulator.useMedkit() }
                .testTag("medkit_button"),
          ) {
            Column(
              modifier = Modifier.fillMaxSize(),
              horizontalAlignment = Alignment.CenterHorizontally,
              verticalArrangement = Arrangement.Center,
            ) {
              Icon(
                imageVector = Icons.Filled.Healing,
                contentDescription = "Use Medkit",
                tint = if (hud.medkits > 0) SquadEmerald else TextSecondary,
                modifier = Modifier.size(18.dp),
              )
              Text(
                text = "${hud.medkits}",
                style = MaterialTheme.typography.labelSmall,
                color = TextPrimary,
              )
            }
          }

          // HP & Armor Bars
          Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            LinearProgressIndicator(
              progress = { (hud.armor / 100f).coerceIn(0f, 1f) },
              color = ArmorBlue,
              trackColor = TacticalObsidian.copy(alpha = 0.7f),
              modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp)),
            )
            LinearProgressIndicator(
              progress = { (hud.hp / 100f).coerceIn(0f, 1f) },
              color = if (hud.hp > 35) SquadEmerald else CombatCrimson,
              trackColor = TacticalObsidian.copy(alpha = 0.85f),
              modifier = Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(4.dp)),
            )
          }
        }

        // Dual Weapon Cards
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          WeaponSlotPill(
            weapon = hud.primaryWeapon,
            selected = hud.usingPrimary,
            ammo = if (hud.usingPrimary) hud.ammoInMag else null,
            reserve = if (hud.usingPrimary) hud.reserveAmmo else null,
            onClick = { if (!hud.usingPrimary) viewModel.simulator.switchWeapon() },
            modifier = Modifier.weight(1f).testTag("weapon_slot_primary"),
          )
          WeaponSlotPill(
            weapon = hud.secondaryWeapon,
            selected = !hud.usingPrimary,
            ammo = if (!hud.usingPrimary) hud.ammoInMag else null,
            reserve = if (!hud.usingPrimary) hud.reserveAmmo else null,
            onClick = { if (hud.usingPrimary) viewModel.simulator.switchWeapon() },
            modifier = Modifier.weight(1f).testTag("weapon_slot_secondary"),
          )
        }
      }

      // Right Thumb: Tactical Combat Cluster (ADS, Jump, Crouch, Reload, Main Fire)
      Column(
        modifier = Modifier.align(Alignment.BottomEnd),
        horizontalAlignment = Alignment.End,
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
          TacticalActionCircle(
            icon = Icons.Filled.CenterFocusStrong,
            contentDescription = "Toggle ADS Scope",
            active = hud.adsActive,
            accent = ZoneCyan,
            onClick = viewModel.simulator::toggleAds,
            modifier = Modifier.testTag("ads_button"),
          )
          TacticalActionCircle(
            icon = Icons.Filled.ArrowUpward,
            contentDescription = "Jump or Cut Parachute",
            active = false,
            accent = ApexAmber,
            onClick = viewModel.simulator::jump,
            modifier = Modifier.testTag("jump_button"),
          )
        }
        Row(
          horizontalArrangement = Arrangement.spacedBy(10.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            TacticalActionCircle(
              icon = Icons.Filled.KeyboardArrowDown,
              contentDescription = "Toggle Crouch",
              active = hud.crouching,
              accent = ApexAmber,
              onClick = viewModel.simulator::toggleCrouch,
              modifier = Modifier.testTag("crouch_button"),
            )
            TacticalActionCircle(
              icon = Icons.Filled.Refresh,
              contentDescription = "Reload Weapon",
              active = hud.reloading,
              accent = SquadEmerald,
              onClick = viewModel.simulator::reload,
              modifier = Modifier.testTag("reload_button"),
            )
          }
          FireButton(
            sizeDp = 80,
            onFireChanged = viewModel.simulator::setFiring,
            modifier = Modifier.testTag("main_fire_button"),
          )
        }
      }
    }

    // 7. Victory / Eliminated Match Over Overlay
    if (hud.matchOver) {
      MatchOverOverlay(
        hud = hud,
        onReturnToLobby = onReturnToLobby,
      )
    }
  }
}

@Composable
private fun VirtualJoystick(
  autoSprinting: Boolean,
  onMove: (Float, Float) -> Unit,
  modifier: Modifier = Modifier,
) {
  var knobOffset by remember { mutableStateOf(Offset.Zero) }
  val maxRadiusPx = 110f

  Box(
    modifier =
      modifier
        .size(130.dp)
        .pointerInput(Unit) {
          awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            down.consume()
            val center = Offset(size.width / 2f, size.height / 2f)
            fun updatePos(pos: Offset) {
              val dx = pos.x - center.x
              val dy = pos.y - center.y
              val dist = sqrt(dx * dx + dy * dy)
              val clamped =
                if (dist > maxRadiusPx) Offset(dx / dist * maxRadiusPx, dy / dist * maxRadiusPx)
                else Offset(dx, dy)
              knobOffset = clamped
              onMove(clamped.x / maxRadiusPx, -clamped.y / maxRadiusPx)
            }
            updatePos(down.position)
            while (true) {
              val event = awaitPointerEvent()
              val change = event.changes.firstOrNull { it.id == down.id }
              if (change == null || !change.pressed) {
                knobOffset = Offset.Zero
                onMove(0f, 0f)
                break
              }
              change.consume()
              updatePos(change.position)
            }
          }
        },
    contentAlignment = Alignment.Center,
  ) {
    Canvas(modifier = Modifier.fillMaxSize()) {
      val radius = size.minDimension * 0.44f
      drawCircle(
        color = TacticalObsidian.copy(alpha = 0.5f),
        radius = radius,
      )
      drawCircle(
        color = if (autoSprinting) ApexAmber else Color.White.copy(alpha = 0.35f),
        radius = radius,
        style = Stroke(width = 3f),
      )
      drawCircle(
        color = if (autoSprinting) ApexAmber else Color.White.copy(alpha = 0.8f),
        radius = 24.dp.toPx(),
        center = center + knobOffset,
      )
    }
  }
}

@Composable
private fun FireButton(
  sizeDp: Int,
  onFireChanged: (Boolean) -> Unit,
  modifier: Modifier = Modifier,
) {
  var pressed by remember { mutableStateOf(false) }

  Surface(
    color =
      if (pressed) CombatCrimson.copy(alpha = 0.92f)
      else ApexAmber.copy(alpha = 0.82f),
    shape = CircleShape,
    border = BorderStroke(2.5.dp, Color.White.copy(alpha = 0.85f)),
    modifier =
      modifier
        .size(sizeDp.dp)
        .pointerInput(Unit) {
          awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            down.consume()
            pressed = true
            onFireChanged(true)
            while (true) {
              val event = awaitPointerEvent()
              val change = event.changes.firstOrNull { it.id == down.id }
              if (change == null || !change.pressed) {
                pressed = false
                onFireChanged(false)
                break
              }
              change.consume()
            }
          }
        },
  ) {
    Box(contentAlignment = Alignment.Center) {
      Icon(
        imageVector = Icons.Filled.GpsFixed,
        contentDescription = "Fire Weapon",
        tint = TacticalObsidian,
        modifier = Modifier.size((sizeDp * 0.45f).dp),
      )
    }
  }
}

@Composable
private fun TacticalActionCircle(
  icon: androidx.compose.ui.graphics.vector.ImageVector,
  contentDescription: String,
  active: Boolean,
  accent: Color,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Surface(
    color = if (active) accent.copy(alpha = 0.9f) else TacticalObsidian.copy(alpha = 0.72f),
    shape = CircleShape,
    border = BorderStroke(1.5.dp, if (active) accent else Color.White.copy(alpha = 0.45f)),
    modifier = modifier.size(50.dp).clickable(onClick = onClick),
  ) {
    Box(contentAlignment = Alignment.Center) {
      Icon(
        imageVector = icon,
        contentDescription = contentDescription,
        tint = if (active) TacticalObsidian else TextPrimary,
        modifier = Modifier.size(24.dp),
      )
    }
  }
}

@Composable
private fun WeaponSlotPill(
  weapon: WeaponType,
  selected: Boolean,
  ammo: Int?,
  reserve: Int?,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Surface(
    color = if (selected) TacticalSlate.copy(alpha = 0.92f) else TacticalObsidian.copy(alpha = 0.65f),
    shape = RoundedCornerShape(8.dp),
    border = BorderStroke(1.5.dp, if (selected) ApexAmber else TacticalBorder),
    modifier = modifier.height(48.dp).clickable(onClick = onClick),
  ) {
    Row(
      modifier = Modifier.fillMaxSize().padding(horizontal = 8.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Text(
        text = weapon.code,
        style = MaterialTheme.typography.labelMedium,
        color = if (selected) ApexAmber else TextSecondary,
      )
      if (ammo != null && reserve != null) {
        Text(
          text = "$ammo/$reserve",
          style = MaterialTheme.typography.labelSmall,
          color = TextPrimary,
        )
      }
    }
  }
}

@Composable
private fun HudStatPill(label: String, value: String, accent: Color) {
  Surface(
    color = TacticalObsidian.copy(alpha = 0.78f),
    shape = RoundedCornerShape(8.dp),
    border = BorderStroke(1.dp, TacticalBorder),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
      Text(text = value, style = MaterialTheme.typography.titleMedium, color = accent, fontWeight = FontWeight.Bold)
      Text(text = label, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
    }
  }
}

@Composable
private fun TacticalMinimap(hud: HudSnapshot) {
  Surface(
    color = TacticalObsidian.copy(alpha = 0.78f),
    shape = RoundedCornerShape(10.dp),
    border = BorderStroke(1.5.dp, TacticalBorder),
    modifier = Modifier.size(98.dp),
  ) {
    Canvas(modifier = Modifier.fillMaxSize().padding(4.dp)) {
      val mapRange = 175f
      fun toCanvas(wx: Float, wz: Float): Offset {
        val nx = (wx / mapRange) * 0.5f + 0.5f
        val nz = (wz / mapRange) * 0.5f + 0.5f
        return Offset(nx * size.width, nz * size.height)
      }

      // Blue Zone Circle
      val zoneCenter = toCanvas(hud.zoneCenterX, hud.zoneCenterZ)
      val zonePx = (hud.zoneRadius / (mapRange * 2f)) * size.width
      drawCircle(
        color = ZoneCyan.copy(alpha = 0.85f),
        radius = zonePx,
        center = zoneCenter,
        style = Stroke(width = 2.5f),
      )

      // Loot & Gunfire Blips
      for (blip in hud.minimapBlips) {
        val pos = toCanvas(blip.x, blip.z)
        if (pos.x in 0f..size.width && pos.y in 0f..size.height) {
          drawCircle(
            color = if (blip.isEnemyFiring) CombatCrimson else SquadEmerald,
            radius = if (blip.isEnemyFiring) 4.5f else 3.2f,
            center = pos,
          )
        }
      }

      // Player Arrow
      val pPos = toCanvas(hud.playerX, hud.playerZ)
      val yawRad = Math.toRadians(hud.playerYaw.toDouble()).toFloat()
      val tip = Offset(pPos.x + sin(yawRad) * 9f, pPos.y - cos(yawRad) * 9f)
      val left = Offset(pPos.x - cos(yawRad) * 5f - sin(yawRad) * 4f, pPos.y - sin(yawRad) * 5f + cos(yawRad) * 4f)
      val right = Offset(pPos.x + cos(yawRad) * 5f - sin(yawRad) * 4f, pPos.y + sin(yawRad) * 5f + cos(yawRad) * 4f)
      val path =
        Path().apply {
          moveTo(tip.x, tip.y)
          lineTo(left.x, left.y)
          lineTo(right.x, right.y)
          close()
        }
      drawPath(path, color = ApexAmber)
    }
  }
}

@Composable
private fun CenterReticleOverlay(hud: HudSnapshot, modifier: Modifier = Modifier) {
  Canvas(modifier = modifier.size(140.dp)) {
    val cx = size.width / 2f
    val cy = size.height / 2f

    if (hud.adsActive) {
      val scopeRadius = if (hud.primaryWeapon == WeaponType.AWM && hud.usingPrimary) 56.dp.toPx() else 36.dp.toPx()
      drawCircle(color = Color.Black.copy(alpha = 0.7f), radius = scopeRadius, style = Stroke(width = 3f))
      drawLine(Color.Black.copy(alpha = 0.7f), Offset(cx - scopeRadius, cy), Offset(cx + scopeRadius, cy), strokeWidth = 2f)
      drawLine(Color.Black.copy(alpha = 0.7f), Offset(cx, cy - scopeRadius), Offset(cx, cy + scopeRadius), strokeWidth = 2f)
      drawCircle(color = CombatCrimson, radius = 3.5f)
    } else {
      val gap = 10.dp.toPx()
      val len = 8.dp.toPx()
      val col = Color.White.copy(alpha = 0.85f)
      drawLine(col, Offset(cx - gap - len, cy), Offset(cx - gap, cy), strokeWidth = 2.5f, cap = StrokeCap.Round)
      drawLine(col, Offset(cx + gap, cy), Offset(cx + gap + len, cy), strokeWidth = 2.5f, cap = StrokeCap.Round)
      drawLine(col, Offset(cx, cy - gap - len), Offset(cx, cy - gap), strokeWidth = 2.5f, cap = StrokeCap.Round)
      drawLine(col, Offset(cx, cy + gap), Offset(cx, cy + gap + len), strokeWidth = 2.5f, cap = StrokeCap.Round)
    }

    // Hit Marker X
    if (hud.hitMarkerAlpha > 0.05f) {
      val hmCol = (if (hud.hitMarkerHeadshot) CombatCrimson else Color.White).copy(alpha = hud.hitMarkerAlpha)
      val d1 = 7.dp.toPx()
      val d2 = 16.dp.toPx()
      drawLine(hmCol, Offset(cx - d2, cy - d2), Offset(cx - d1, cy - d1), strokeWidth = 3.5f)
      drawLine(hmCol, Offset(cx + d2, cy - d2), Offset(cx + d1, cy - d1), strokeWidth = 3.5f)
      drawLine(hmCol, Offset(cx - d2, cy + d2), Offset(cx - d1, cy + d1), strokeWidth = 3.5f)
      drawLine(hmCol, Offset(cx + d2, cy + d2), Offset(cx + d1, cy + d1), strokeWidth = 3.5f)
    }
  }
}

@Composable
private fun MatchOverOverlay(
  hud: HudSnapshot,
  onReturnToLobby: () -> Unit,
) {
  Box(
    modifier = Modifier.fillMaxSize().background(TacticalObsidian.copy(alpha = 0.88f)).padding(24.dp),
    contentAlignment = Alignment.Center,
  ) {
    Surface(
      color = TacticalSlate,
      shape = RoundedCornerShape(18.dp),
      border = BorderStroke(2.dp, if (hud.victory) ApexAmber else CombatCrimson),
      modifier = Modifier.fillMaxWidth().widthIn(max = 520.dp),
    ) {
      Column(
        modifier = Modifier.padding(20.dp).verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Icon(
          imageVector = Icons.Filled.EmojiEvents,
          contentDescription = null,
          tint = if (hud.victory) ApexAmber else CombatCrimson,
          modifier = Modifier.size(38.dp),
        )
        Text(
          text = if (hud.victory) "WINNER WINNER CHICKEN DINNER!" else "ELIMINATED • #${hud.placement} / ${hud.totalCombatants}",
          style = MaterialTheme.typography.headlineMedium,
          color = if (hud.victory) ApexAmber else TextPrimary,
        )
        Text(
          text = if (hud.victory) "Last operator standing in the Apex Drop arena." else "Eliminated by ${hud.winnerName}",
          style = MaterialTheme.typography.bodyMedium,
          color = TextSecondary,
        )

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          ResultStat("RANK", "#${hud.placement}", Modifier.weight(1f))
          ResultStat("KILLS", "${hud.kills}", Modifier.weight(1f))
          ResultStat("DAMAGE", "${hud.damageDealt}", Modifier.weight(1f))
        }

        Button(
          onClick = onReturnToLobby,
          colors = ButtonDefaults.buttonColors(containerColor = ApexAmber, contentColor = TacticalObsidian),
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier.fillMaxWidth().height(50.dp).testTag("return_lobby_button"),
        ) {
          Text(stringResource(R.string.return_to_lobby), style = MaterialTheme.typography.labelLarge)
        }
      }
    }
  }
}

@Composable
private fun ResultStat(label: String, value: String, modifier: Modifier = Modifier) {
  Surface(
    color = TacticalObsidian,
    shape = RoundedCornerShape(10.dp),
    border = BorderStroke(1.dp, TacticalBorder),
    modifier = modifier,
  ) {
    Column(
      modifier = Modifier.padding(vertical = 10.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      Text(value, style = MaterialTheme.typography.titleLarge, color = ApexAmber)
      Text(label, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
    }
  }
}
