package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material.icons.filled.Leaderboard
import androidx.compose.material.icons.filled.MilitaryTech
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.RocketLaunch
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.GameMode
import com.example.data.LeaderboardEntry
import com.example.data.MapTheme
import com.example.data.MatchRoom
import com.example.data.UiState
import com.example.data.UserProfile
import com.example.data.WeaponType
import com.example.data.signOutUser
import com.example.ui.theme.ApexAmber
import com.example.ui.theme.CombatCrimson
import com.example.ui.theme.SquadEmerald
import com.example.ui.theme.TacticalBorder
import com.example.ui.theme.TacticalObsidian
import com.example.ui.theme.TacticalSlate
import com.example.ui.theme.TacticalSteel
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.ZoneCyan

@Composable
fun LobbyScreen(
  viewModel: LobbyViewModel,
  onLaunchMatch: (room: MatchRoom, profile: UserProfile) -> Unit,
) {
  val profileState by viewModel.profileState.collectAsStateWithLifecycle()
  val leaderboardState by viewModel.leaderboardState.collectAsStateWithLifecycle()
  val selectedMode by viewModel.selectedMode.collectAsStateWithLifecycle()
  val selectedMap by viewModel.selectedMap.collectAsStateWithLifecycle()
  val matchmakingState by viewModel.matchmakingState.collectAsStateWithLifecycle()
  val feedbackMessage by viewModel.feedbackMessage.collectAsStateWithLifecycle()

  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val credentialManager = remember(context) { CredentialManager.create(context) }
  val snackbarHostState = remember { SnackbarHostState() }

  var selectedTab by remember { mutableIntStateOf(0) }

  val currentProfile =
    (profileState as? UiState.Success)?.data ?: UserProfile(userId = viewModel.currentUserId)

  LaunchedEffect(matchmakingState) {
    val state = matchmakingState
    if (state is MatchmakingUiState.ReadyToDeploy) {
      onLaunchMatch(state.room, currentProfile)
      viewModel.resetMatchmakingAfterBattle()
    }
  }

  LaunchedEffect(feedbackMessage) {
    val msg = feedbackMessage
    if (msg != null) {
      snackbarHostState.showSnackbar(msg)
      viewModel.clearFeedback()
    }
  }

  BoxWithConstraints(modifier = Modifier.fillMaxSize().background(TacticalObsidian)) {
    val useRail = maxWidth >= 660.dp

    Scaffold(
      containerColor = TacticalObsidian,
      snackbarHost = { SnackbarHost(snackbarHostState) },
      contentWindowInsets = WindowInsets(0, 0, 0, 0),
      bottomBar = {
        if (!useRail) {
          NavigationBar(
            containerColor = TacticalSlate,
            contentColor = TextPrimary,
            modifier = Modifier.navigationBarsPadding(),
          ) {
            LobbyBottomBarItems(
              selectedTab = selectedTab,
              onSelectTab = { selectedTab = it },
            )
          }
        }
      },
    ) { innerPadding ->
      Row(
        modifier =
          Modifier.fillMaxSize()
            .padding(innerPadding)
            .statusBarsPadding(),
      ) {
        if (useRail) {
          NavigationRail(
            containerColor = TacticalSlate,
            contentColor = TextPrimary,
            modifier = Modifier.fillMaxHeight().navigationBarsPadding(),
          ) {
            Spacer(modifier = Modifier.height(16.dp))
            LobbyRailItems(
              selectedTab = selectedTab,
              onSelectTab = { selectedTab = it },
            )
          }
        }

        Column(
          modifier =
            Modifier.weight(1f)
              .fillMaxHeight()
              .padding(horizontal = 16.dp),
        ) {
          LobbyTopBar(
            profile = currentProfile,
            onSignOut = {
              signOutUser(credentialManager, scope)
            },
          )

          Box(
            modifier =
              Modifier.weight(1f)
                .fillMaxWidth()
                .widthIn(max = 1040.dp)
                .align(Alignment.CenterHorizontally),
          ) {
            when (selectedTab) {
              0 ->
                DeployTab(
                  profileState = profileState,
                  selectedMode = selectedMode,
                  selectedMap = selectedMap,
                  onSelectMode = viewModel::selectMode,
                  onSelectMap = viewModel::selectMap,
                  onFindMatch = viewModel::startMatchmaking,
                )
              1 ->
                ArmoryTab(
                  profile = currentProfile,
                  onSave = viewModel::saveLoadoutPreferences,
                )
              else ->
                RankingsTab(
                  leaderboardState = leaderboardState,
                  currentUserId = viewModel.currentUserId,
                )
            }
          }
        }
      }

      // Matchmaking Searching / Waiting Room Modal
      if (matchmakingState !is MatchmakingUiState.Idle &&
        matchmakingState !is MatchmakingUiState.ReadyToDeploy
      ) {
        MatchmakingOverlay(
          state = matchmakingState,
          onDeployNow = { room -> viewModel.deployNowWithBots(room) },
          onCancel = viewModel::cancelMatchmaking,
        )
      }
    }
  }
}

@Composable
private fun LobbyRailItems(
  selectedTab: Int,
  onSelectTab: (Int) -> Unit,
) {
  val items =
    listOf(
      Triple(0, stringResource(R.string.nav_deploy), Icons.Filled.RocketLaunch),
      Triple(1, stringResource(R.string.nav_armory), Icons.Filled.Tune),
      Triple(2, stringResource(R.string.nav_rankings), Icons.Filled.Leaderboard),
    )

  items.forEach { (idx, label, icon) ->
    NavigationRailItem(
      selected = selectedTab == idx,
      onClick = { onSelectTab(idx) },
      icon = { Icon(icon, contentDescription = label) },
      label = { Text(label, style = MaterialTheme.typography.labelSmall) },
      colors =
        NavigationRailItemDefaults.colors(
          selectedIconColor = TacticalObsidian,
          selectedTextColor = ApexAmber,
          indicatorColor = ApexAmber,
          unselectedIconColor = TextSecondary,
          unselectedTextColor = TextSecondary,
        ),
      modifier = Modifier.testTag("nav_rail_$idx"),
    )
  }
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.LobbyBottomBarItems(
  selectedTab: Int,
  onSelectTab: (Int) -> Unit,
) {
  val items =
    listOf(
      Triple(0, stringResource(R.string.nav_deploy), Icons.Filled.RocketLaunch),
      Triple(1, stringResource(R.string.nav_armory), Icons.Filled.Tune),
      Triple(2, stringResource(R.string.nav_rankings), Icons.Filled.Leaderboard),
    )
  items.forEach { (idx, label, icon) ->
    NavigationBarItem(
      selected = selectedTab == idx,
      onClick = { onSelectTab(idx) },
      icon = { Icon(icon, contentDescription = label) },
      label = { Text(label, style = MaterialTheme.typography.labelSmall) },
      colors =
        NavigationBarItemDefaults.colors(
          selectedIconColor = TacticalObsidian,
          selectedTextColor = ApexAmber,
          indicatorColor = ApexAmber,
          unselectedIconColor = TextSecondary,
          unselectedTextColor = TextSecondary,
        ),
      modifier = Modifier.testTag("nav_tab_$idx"),
    )
  }
}

@Composable
private fun LobbyTopBar(
  profile: UserProfile,
  onSignOut: () -> Unit,
) {
  val tier =
    when {
      profile.rankPoints >= 2000L -> "ACE"
      profile.rankPoints >= 1600L -> "CROWN"
      profile.rankPoints >= 1350L -> "DIAMOND"
      else -> "PLATINUM"
    }

  Row(
    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.SpaceBetween,
  ) {
    Row(verticalAlignment = Alignment.CenterVertically) {
      Surface(
        color = ApexAmber.copy(alpha = 0.16f),
        shape = CircleShape,
        border = BorderStroke(1.5.dp, ApexAmber),
        modifier = Modifier.size(38.dp),
      ) {
        Box(contentAlignment = Alignment.Center) {
          Icon(
            imageVector = Icons.Filled.MilitaryTech,
            contentDescription = null,
            tint = ApexAmber,
            modifier = Modifier.size(20.dp),
          )
        }
      }
      Spacer(modifier = Modifier.width(10.dp))
      Column {
        Text(
          text = profile.callsign.uppercase(),
          style = MaterialTheme.typography.titleLarge,
          color = TextPrimary,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          text = "$tier • ${profile.rankPoints} RP",
          style = MaterialTheme.typography.labelMedium,
          color = ApexAmber,
        )
      }
    }

    IconButton(
      onClick = onSignOut,
      modifier = Modifier.size(48.dp).testTag("sign_out_button"),
    ) {
      Icon(
        imageVector = Icons.AutoMirrored.Filled.Logout,
        contentDescription = stringResource(R.string.cd_sign_out),
        tint = TextSecondary,
      )
    }
  }
}

@Composable
private fun DeployTab(
  profileState: UiState<UserProfile?>,
  selectedMode: GameMode,
  selectedMap: MapTheme,
  onSelectMode: (GameMode) -> Unit,
  onSelectMap: (MapTheme) -> Unit,
  onFindMatch: () -> Unit,
) {
  val profile = (profileState as? UiState.Success)?.data

  Row(
    modifier = Modifier.fillMaxSize().padding(bottom = 12.dp),
    horizontalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    // Left Column: Hero Banner + Career Stats
    Column(
      modifier = Modifier.weight(1.05f).fillMaxHeight(),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Card(
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, TacticalBorder),
        colors = CardDefaults.cardColors(containerColor = TacticalSlate),
        modifier = Modifier.fillMaxWidth().weight(1f),
      ) {
        Box(modifier = Modifier.fillMaxSize()) {
          Image(
            painter = painterResource(id = R.drawable.img_lobby_hero_1796294536952),
            contentDescription = stringResource(R.string.cd_hero_banner),
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
          )
          Box(
            modifier =
              Modifier.fillMaxSize()
                .background(
                  Brush.verticalGradient(
                    colors =
                      listOf(
                        TacticalObsidian.copy(alpha = 0.25f),
                        TacticalObsidian.copy(alpha = 0.92f),
                      )
                  )
                )
          )
          Column(
            modifier = Modifier.fillMaxSize().padding(14.dp),
            verticalArrangement = Arrangement.SpaceBetween,
          ) {
            Surface(
              color = ZoneCyan.copy(alpha = 0.22f),
              shape = RoundedCornerShape(6.dp),
              border = BorderStroke(1.dp, ZoneCyan.copy(alpha = 0.6f)),
            ) {
              Text(
                text = "LIVE MATCHMAKING + AI BACKFILL",
                style = MaterialTheme.typography.labelSmall,
                color = ZoneCyan,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
              )
            }

            Column {
              Text(
                text = selectedMap.label.uppercase(),
                style = MaterialTheme.typography.headlineMedium,
                color = TextPrimary,
              )
              Text(
                text = selectedMap.subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary,
              )
            }
          }
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        StatMiniCard(
          label = "MATCHES",
          value = "${profile?.matchesPlayed ?: 0}",
          accent = TextPrimary,
          modifier = Modifier.weight(1f),
        )
        StatMiniCard(
          label = "VICTORIES",
          value = "${profile?.wins ?: 0}",
          accent = ApexAmber,
          modifier = Modifier.weight(1f),
        )
        StatMiniCard(
          label = "ELIMS",
          value = "${profile?.kills ?: 0}",
          accent = SquadEmerald,
          modifier = Modifier.weight(1f),
        )
      }
    }

    // Right Column: Map, Mode, & Primary Find Match CTA
    Column(
      modifier = Modifier.weight(0.95f).fillMaxHeight().verticalScroll(rememberScrollState()),
      verticalArrangement = Arrangement.SpaceBetween,
    ) {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
          text = "DROP ZONE",
          style = MaterialTheme.typography.labelLarge,
          color = TextSecondary,
        )
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          MapTheme.entries.forEach { map ->
            val active = selectedMap == map
            Surface(
              color = if (active) TacticalSteel else TacticalSlate,
              shape = RoundedCornerShape(10.dp),
              border = BorderStroke(1.5.dp, if (active) ApexAmber else TacticalBorder),
              modifier =
                Modifier.weight(1f)
                  .clickable { onSelectMap(map) }
                  .testTag("map_select_${map.code}"),
            ) {
              Column(modifier = Modifier.padding(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                  Icon(
                    imageVector = Icons.Filled.Explore,
                    contentDescription = null,
                    tint = if (active) ApexAmber else TextSecondary,
                    modifier = Modifier.size(16.dp),
                  )
                  Spacer(modifier = Modifier.width(6.dp))
                  Text(
                    text = map.label,
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                }
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                  text = map.subtitle,
                  style = MaterialTheme.typography.labelSmall,
                  color = TextSecondary,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
            }
          }
        }

        Text(
          text = "COMBAT MODE",
          style = MaterialTheme.typography.labelLarge,
          color = TextSecondary,
        )
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          GameMode.entries.forEach { mode ->
            val active = selectedMode == mode
            Surface(
              color = if (active) TacticalSteel else TacticalSlate,
              shape = RoundedCornerShape(10.dp),
              border = BorderStroke(1.5.dp, if (active) ZoneCyan else TacticalBorder),
              modifier =
                Modifier.weight(1f)
                  .clickable { onSelectMode(mode) }
                  .testTag("mode_select_${mode.code}"),
            ) {
              Column(modifier = Modifier.padding(10.dp)) {
                Text(
                  text = mode.label,
                  style = MaterialTheme.typography.titleMedium,
                  color = TextPrimary,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                  text = "${mode.maxPlayers}P • Bot Auto-Fill",
                  style = MaterialTheme.typography.labelSmall,
                  color = if (active) ZoneCyan else TextSecondary,
                )
              }
            }
          }
        }
      }

      Spacer(modifier = Modifier.height(8.dp))

      Button(
        onClick = onFindMatch,
        colors =
          ButtonDefaults.buttonColors(
            containerColor = ApexAmber,
            contentColor = TacticalObsidian,
          ),
        shape = RoundedCornerShape(12.dp),
        modifier =
          Modifier.fillMaxWidth()
            .height(54.dp)
            .testTag("find_match_button"),
      ) {
        Icon(
          imageVector = Icons.Filled.RocketLaunch,
          contentDescription = null,
          modifier = Modifier.size(22.dp),
        )
        Spacer(modifier = Modifier.width(10.dp))
        Text(
          text = stringResource(R.string.find_match),
          style = MaterialTheme.typography.titleLarge,
          fontWeight = FontWeight.Bold,
        )
      }
    }
  }
}

@Composable
private fun StatMiniCard(
  label: String,
  value: String,
  accent: Color,
  modifier: Modifier = Modifier,
) {
  Surface(
    color = TacticalSlate,
    shape = RoundedCornerShape(12.dp),
    border = BorderStroke(1.dp, TacticalBorder),
    modifier = modifier,
  ) {
    Column(
      modifier = Modifier.padding(vertical = 12.dp, horizontal = 10.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      Text(
        text = value,
        style = MaterialTheme.typography.headlineMedium,
        color = accent,
      )
      Text(
        text = label,
        style = MaterialTheme.typography.labelSmall,
        color = TextSecondary,
      )
    }
  }
}

@Composable
private fun ArmoryTab(
  profile: UserProfile,
  onSave: (String, WeaponType, Double) -> Unit,
) {
  var callsign by remember(profile.callsign) { mutableStateOf(profile.callsign) }
  var selectedWeapon by remember(profile.preferredWeapon) {
    mutableStateOf(WeaponType.fromCode(profile.preferredWeapon))
  }
  var sensitivity by remember(profile.sensitivity) {
    mutableFloatStateOf(profile.sensitivity.toFloat().coerceIn(0.4f, 2.5f))
  }

  Column(
    modifier =
      Modifier.fillMaxSize()
        .verticalScroll(rememberScrollState())
        .padding(bottom = 24.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    Text(
      text = "OPERATOR IDENTITY & SENSITIVITY",
      style = MaterialTheme.typography.labelLarge,
      color = TextSecondary,
    )

    Surface(
      color = TacticalSlate,
      shape = RoundedCornerShape(14.dp),
      border = BorderStroke(1.dp, TacticalBorder),
    ) {
      Column(
        modifier = Modifier.padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        OutlinedTextField(
          value = callsign,
          onValueChange = { if (it.length <= 20) callsign = it },
          label = { Text("Tactical Callsign (3-20 chars)") },
          singleLine = true,
          colors =
            OutlinedTextFieldDefaults.colors(
              focusedBorderColor = ApexAmber,
              unfocusedBorderColor = TacticalBorder,
              focusedTextColor = TextPrimary,
              unfocusedTextColor = TextPrimary,
              focusedLabelColor = ApexAmber,
              unfocusedLabelColor = TextSecondary,
            ),
          modifier = Modifier.fillMaxWidth().testTag("callsign_input"),
        )

        Column {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Text(
              text = "Touch Look Sensitivity",
              style = MaterialTheme.typography.bodyMedium,
              color = TextPrimary,
            )
            Text(
              text = String.format("%.2fx", sensitivity),
              style = MaterialTheme.typography.labelMedium,
              color = ZoneCyan,
            )
          }
          Slider(
            value = sensitivity,
            onValueChange = { sensitivity = it },
            valueRange = 0.4f..2.5f,
            colors =
              SliderDefaults.colors(
                thumbColor = ApexAmber,
                activeTrackColor = ApexAmber,
                inactiveTrackColor = TacticalSteel,
              ),
            modifier = Modifier.testTag("sensitivity_slider"),
          )
        }
      }
    }

    Text(
      text = "PRIMARY DROP WEAPON",
      style = MaterialTheme.typography.labelLarge,
      color = TextSecondary,
    )

    WeaponType.entries.forEach { weapon ->
      val active = selectedWeapon == weapon
      Surface(
        color = if (active) TacticalSteel else TacticalSlate,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.5.dp, if (active) ApexAmber else TacticalBorder),
        modifier =
          Modifier.fillMaxWidth()
            .clickable { selectedWeapon = weapon }
            .testTag("weapon_card_${weapon.code}"),
      ) {
        Column(modifier = Modifier.padding(14.dp)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column {
              Text(
                text = weapon.displayName,
                style = MaterialTheme.typography.titleMedium,
                color = if (active) ApexAmber else TextPrimary,
              )
              Text(
                text = weapon.category,
                style = MaterialTheme.typography.labelSmall,
                color = ZoneCyan,
              )
            }
            Text(
              text = "DMG ${weapon.damage} • MAG ${weapon.magSize}",
              style = MaterialTheme.typography.labelMedium,
              color = TextPrimary,
            )
          }
          Spacer(modifier = Modifier.height(6.dp))
          Text(
            text = weapon.description,
            style = MaterialTheme.typography.bodyMedium,
            color = TextSecondary,
          )
          Spacer(modifier = Modifier.height(8.dp))
          LinearProgressIndicator(
            progress = { (weapon.damage / 100f).coerceIn(0.15f, 1f) },
            color = if (active) ApexAmber else ZoneCyan,
            trackColor = TacticalObsidian,
            modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp)),
          )
        }
      }
    }

    Button(
      onClick = { onSave(callsign, selectedWeapon, sensitivity.toDouble()) },
      colors =
        ButtonDefaults.buttonColors(
          containerColor = ApexAmber,
          contentColor = TacticalObsidian,
        ),
      shape = RoundedCornerShape(12.dp),
      modifier = Modifier.fillMaxWidth().height(52.dp).testTag("save_loadout_button"),
    ) {
      Text(
        text = stringResource(R.string.save_loadout),
        style = MaterialTheme.typography.labelLarge,
      )
    }
  }
}

@Composable
private fun RankingsTab(
  leaderboardState: UiState<List<LeaderboardEntry>>,
  currentUserId: String,
) {
  when (leaderboardState) {
    is UiState.Loading -> {
      Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        CircularProgressIndicator(color = ApexAmber)
      }
    }
    is UiState.Error -> {
      Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(
          text = leaderboardState.message,
          style = MaterialTheme.typography.bodyMedium,
          color = CombatCrimson,
        )
      }
    }
    is UiState.Success -> {
      val entries = leaderboardState.data
      if (entries.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
          Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
              imageVector = Icons.Filled.EmojiEvents,
              contentDescription = null,
              tint = ApexAmber,
              modifier = Modifier.size(48.dp),
            )
            Spacer(modifier = Modifier.height(10.dp))
            Text(
              text = "No ranked matches yet. Deploy to claim #1!",
              style = MaterialTheme.typography.bodyLarge,
              color = TextSecondary,
            )
          }
        }
      } else {
        LazyColumn(
          modifier = Modifier.fillMaxSize(),
          contentPadding = PaddingValues(bottom = 24.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          itemsIndexed(entries, key = { _, item -> item.userId }) { index, entry ->
            val isSelf = entry.userId == currentUserId
            Surface(
              color = if (isSelf) TacticalSteel else TacticalSlate,
              shape = RoundedCornerShape(12.dp),
              border = BorderStroke(1.dp, if (isSelf) ApexAmber else TacticalBorder),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
              ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                  Text(
                    text = "#${index + 1}",
                    style = MaterialTheme.typography.titleLarge,
                    color = if (index == 0) ApexAmber else TextSecondary,
                    modifier = Modifier.width(38.dp),
                  )
                  Column {
                    Text(
                      text = entry.callsign + if (isSelf) " (YOU)" else "",
                      style = MaterialTheme.typography.titleMedium,
                      color = TextPrimary,
                    )
                    Text(
                      text = "${entry.wins} Wins • ${entry.kills} Kills • ${entry.matchesPlayed} Matches",
                      style = MaterialTheme.typography.labelSmall,
                      color = TextSecondary,
                    )
                  }
                }
                Text(
                  text = "${entry.rankPoints} RP",
                  style = MaterialTheme.typography.labelLarge,
                  color = ApexAmber,
                )
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun MatchmakingOverlay(
  state: MatchmakingUiState,
  onDeployNow: (MatchRoom) -> Unit,
  onCancel: () -> Unit,
) {
  Box(
    modifier =
      Modifier.fillMaxSize()
        .background(TacticalObsidian.copy(alpha = 0.88f))
        .padding(24.dp),
    contentAlignment = Alignment.Center,
  ) {
    Surface(
      color = TacticalSlate,
      shape = RoundedCornerShape(18.dp),
      border = BorderStroke(1.5.dp, ZoneCyan.copy(alpha = 0.65f)),
      modifier = Modifier.fillMaxWidth().widthIn(max = 540.dp),
    ) {
      Column(
        modifier = Modifier.padding(20.dp).verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        when (state) {
          is MatchmakingUiState.Searching -> {
            CircularProgressIndicator(color = ApexAmber)
            Text(
              text = "SCANNING REGIONAL SERVERS...",
              style = MaterialTheme.typography.titleLarge,
              color = TextPrimary,
            )
            Text(
              text = "Matching players & calibrating AI combat bots",
              style = MaterialTheme.typography.bodyMedium,
              color = TextSecondary,
            )
            OutlinedButton(
              onClick = onCancel,
              border = BorderStroke(1.dp, TacticalBorder),
              modifier = Modifier.fillMaxWidth().height(48.dp).testTag("cancel_matchmaking_button"),
            ) {
              Text(stringResource(R.string.cancel_matchmaking), color = TextPrimary)
            }
          }
          is MatchmakingUiState.WaitingLobby -> {
            val humans = state.room.memberUids.size
            val maxP = state.room.maxPlayers.toInt()
            val pendingBots = (maxP - humans).coerceAtLeast(0)

            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Icon(
                imageVector = Icons.Filled.GpsFixed,
                contentDescription = null,
                tint = ZoneCyan,
                modifier = Modifier.size(28.dp),
              )
              Text(
                text = "LOBBY FOUND • DROPPING IN ${state.countdownSec}s",
                style = MaterialTheme.typography.titleLarge,
                color = ApexAmber,
              )
            }

            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              Surface(
                color = TacticalSteel,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.weight(1f),
              ) {
                Row(
                  modifier = Modifier.padding(10.dp),
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Icon(Icons.Filled.Person, contentDescription = null, tint = SquadEmerald)
                  Spacer(Modifier.width(8.dp))
                  Column {
                    Text("$humans", style = MaterialTheme.typography.titleLarge, color = TextPrimary)
                    Text("Live Humans", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                  }
                }
              }
              Surface(
                color = TacticalSteel,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.weight(1f),
              ) {
                Row(
                  modifier = Modifier.padding(10.dp),
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Icon(Icons.Filled.SmartToy, contentDescription = null, tint = ZoneCyan)
                  Spacer(Modifier.width(8.dp))
                  Column {
                    Text("$pendingBots", style = MaterialTheme.typography.titleLarge, color = TextPrimary)
                    Text("AI Bots Ready", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                  }
                }
              }
            }

            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              OutlinedButton(
                onClick = onCancel,
                border = BorderStroke(1.dp, TacticalBorder),
                modifier = Modifier.weight(0.42f).height(50.dp).testTag("cancel_lobby_button"),
              ) {
                Text(stringResource(R.string.cancel_matchmaking), color = TextSecondary)
              }
              Button(
                onClick = { onDeployNow(state.room) },
                colors = ButtonDefaults.buttonColors(containerColor = ApexAmber, contentColor = TacticalObsidian),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.weight(0.58f).height(50.dp).testTag("deploy_now_button"),
              ) {
                Text(stringResource(R.string.deploy_now), style = MaterialTheme.typography.labelLarge)
              }
            }
          }
          is MatchmakingUiState.Error -> {
            Text(
              text = "MATCHMAKING ERROR",
              style = MaterialTheme.typography.titleLarge,
              color = CombatCrimson,
            )
            Text(
              text = state.message,
              style = MaterialTheme.typography.bodyMedium,
              color = TextSecondary,
            )
            Button(
              onClick = onCancel,
              colors = ButtonDefaults.buttonColors(containerColor = TacticalSteel, contentColor = TextPrimary),
              modifier = Modifier.fillMaxWidth().height(48.dp),
            ) {
              Text("DISMISS")
            }
          }
          else -> Unit
        }
      }
    }
  }
}
