package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.example.data.GameRepository
import com.example.data.MatchRoom
import com.example.data.UserProfile
import com.example.data.WeaponType
import com.example.data.attemptAutoSignIn
import com.example.data.authStateFlow
import com.example.ui.AuthScreen
import com.example.ui.BattleScreen
import com.example.ui.BattleViewModel
import com.example.ui.LobbyScreen
import com.example.ui.LobbyViewModel
import com.example.ui.theme.ApexDropTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

const val ROUTE_LOBBY = "lobby"
const val ROUTE_BATTLE = "battle"

class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    val controller = WindowCompat.getInsetsController(window, window.decorView)
    controller.systemBarsBehavior =
      WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
    controller.hide(WindowInsetsCompat.Type.systemBars())
    setContent {
      ApexDropTheme {
        AppNavigation()
      }
    }
  }
}

@Composable
fun AppNavigation(auth: FirebaseAuth = Firebase.auth) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val credentialManager = remember(context) { CredentialManager.create(context) }

  val currentUser by auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)

  LaunchedEffect(Unit) {
    if (auth.currentUser == null) {
      attemptAutoSignIn(
        context = context,
        credentialManager = credentialManager,
        onAuthSuccess = {},
        onUnauthenticated = {},
        scope = scope,
      )
    }
  }

  val user = currentUser
  if (user == null) {
    AuthScreen(onAuthSuccess = {})
  } else {
    key(user.uid) {
      AuthenticatedApp(
        currentUserId = user.uid,
        defaultDisplayName = user.displayName,
      )
    }
  }
}

@Composable
private fun AuthenticatedApp(
  currentUserId: String,
  defaultDisplayName: String?,
) {
  val navController = rememberNavController()
  var activeRoom by remember { mutableStateOf<MatchRoom?>(null) }
  var activeProfile by remember { mutableStateOf<UserProfile?>(null) }

  val lobbyViewModel: LobbyViewModel =
    viewModel(
      key = currentUserId,
      factory =
        viewModelFactory {
          initializer {
            val app =
              checkNotNull(this[APPLICATION_KEY]) {
                "APPLICATION_KEY missing from CreationExtras"
              }
            val databaseId = app.getString(R.string.firestore_database_id)
            val db = FirebaseFirestore.getInstance(databaseId)
            LobbyViewModel(
              repository = GameRepository(db),
              currentUserId = currentUserId,
              defaultDisplayName = defaultDisplayName,
            )
          }
        },
    )

  NavHost(navController = navController, startDestination = ROUTE_LOBBY) {
    composable(ROUTE_LOBBY) {
      LobbyScreen(
        viewModel = lobbyViewModel,
        onLaunchMatch = { room, profile ->
          activeRoom = room
          activeProfile = profile
          navController.navigate(ROUTE_BATTLE)
        },
      )
    }
    composable(ROUTE_BATTLE) {
      val room = activeRoom
      val profile = activeProfile
      if (room != null) {
        val battleViewModel: BattleViewModel =
          viewModel(
            key = "${currentUserId}_${room.id}",
            factory =
              viewModelFactory {
                initializer {
                  val app =
                    checkNotNull(this[APPLICATION_KEY]) {
                      "APPLICATION_KEY missing from CreationExtras"
                    }
                  val databaseId = app.getString(R.string.firestore_database_id)
                  val db = FirebaseFirestore.getInstance(databaseId)
                  BattleViewModel(
                    repository = GameRepository(db),
                    currentUserId = currentUserId,
                    room = room,
                    callsign = profile?.callsign ?: "Operator",
                    initialWeapon = WeaponType.fromCode(profile?.preferredWeapon),
                    sensitivity = (profile?.sensitivity ?: 1.1).toFloat(),
                  )
                }
              },
          )

        DisposableEffect(room.id) {
          onDispose {
            // Ensure NavController pops cleanly
          }
        }

        BattleScreen(
          viewModel = battleViewModel,
          onReturnToLobby = {
            navController.popBackStack()
          },
        )
      } else {
        LaunchedEffect(Unit) {
          navController.popBackStack()
        }
      }
    }
  }
}
