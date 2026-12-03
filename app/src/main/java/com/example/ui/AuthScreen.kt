package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import com.example.R
import com.example.data.onGoogleSignInClicked
import com.example.ui.theme.ApexAmber
import com.example.ui.theme.CombatCrimson
import com.example.ui.theme.TacticalBorder
import com.example.ui.theme.TacticalObsidian
import com.example.ui.theme.TacticalSlate
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.ZoneCyan

@Composable
fun AuthScreen(
  onAuthSuccess: () -> Unit,
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val credentialManager = remember(context) { CredentialManager.create(context) }
  var isLoading by remember { mutableStateOf(false) }
  var errorMessage by remember { mutableStateOf<String?>(null) }

  Box(modifier = Modifier.fillMaxSize().background(TacticalObsidian)) {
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
            Brush.horizontalGradient(
              colorStops =
                arrayOf(
                  0.0f to TacticalObsidian.copy(alpha = 0.88f),
                  0.5f to TacticalObsidian.copy(alpha = 0.62f),
                  1.0f to TacticalObsidian.copy(alpha = 0.92f),
                )
            )
          )
    )

    BoxWithConstraints(
      modifier =
        Modifier.fillMaxSize()
          .windowInsetsPadding(WindowInsets.safeDrawing)
          .padding(horizontal = 24.dp, vertical = 16.dp),
    ) {
      val isWideLandscape = maxWidth >= 560.dp

      if (isWideLandscape) {
        Row(
          modifier = Modifier.fillMaxSize(),
          horizontalArrangement = Arrangement.spacedBy(24.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          // Left Column: Brand & Tactical Subtitle
          Column(
            modifier = Modifier.weight(1.1f).fillMaxHeight().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.Center,
          ) {
            Surface(
              color = TacticalSlate.copy(alpha = 0.88f),
              shape = RoundedCornerShape(20.dp),
              border = BorderStroke(1.dp, ApexAmber.copy(alpha = 0.6f)),
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Icon(
                  imageVector = Icons.Filled.GpsFixed,
                  contentDescription = null,
                  tint = ApexAmber,
                  modifier = Modifier.size(16.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                  text = stringResource(R.string.season_badge),
                  style = MaterialTheme.typography.labelMedium,
                  color = ApexAmber,
                )
              }
            }

            Spacer(modifier = Modifier.height(14.dp))

            Text(
              text = stringResource(R.string.app_title_caps),
              style = MaterialTheme.typography.displayLarge,
              color = TextPrimary,
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
              text = stringResource(R.string.auth_subtitle),
              style = MaterialTheme.typography.bodyLarge,
              color = TextSecondary,
            )
          }

          // Right Column: Features + Google Sign-In Card
          Surface(
            color = TacticalSlate.copy(alpha = 0.86f),
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, TacticalBorder),
            modifier = Modifier.weight(0.95f),
          ) {
            Column(
              modifier = Modifier.padding(18.dp).verticalScroll(rememberScrollState()),
              verticalArrangement = Arrangement.spacedBy(14.dp),
              horizontalAlignment = Alignment.CenterHorizontally,
            ) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                FeatureChip(
                  icon = Icons.Filled.SportsEsports,
                  label = stringResource(R.string.feature_3d_combat),
                  accent = ApexAmber,
                  modifier = Modifier.weight(1f),
                )
                FeatureChip(
                  icon = Icons.Filled.Groups,
                  label = stringResource(R.string.feature_matchmaking),
                  accent = ZoneCyan,
                  modifier = Modifier.weight(1f),
                )
                FeatureChip(
                  icon = Icons.Filled.Security,
                  label = stringResource(R.string.feature_ai_bots),
                  accent = ApexAmber,
                  modifier = Modifier.weight(1f),
                )
              }

              if (errorMessage != null) {
                Surface(
                  color = CombatCrimson.copy(alpha = 0.18f),
                  shape = RoundedCornerShape(10.dp),
                  border = BorderStroke(1.dp, CombatCrimson.copy(alpha = 0.6f)),
                  modifier = Modifier.fillMaxWidth(),
                ) {
                  Text(
                    text = errorMessage ?: "",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextPrimary,
                    modifier = Modifier.padding(10.dp),
                    textAlign = TextAlign.Center,
                  )
                }
              }

              Button(
                onClick = {
                  errorMessage = null
                  isLoading = true
                  onGoogleSignInClicked(
                    context = context,
                    credentialManager = credentialManager,
                    onAuthSuccess = {
                      isLoading = false
                      onAuthSuccess()
                    },
                    onAuthError = { msg ->
                      isLoading = false
                      errorMessage = msg
                    },
                    scope = scope,
                    onAuthCancelled = { isLoading = false },
                  )
                },
                enabled = !isLoading,
                colors =
                  ButtonDefaults.buttonColors(
                    containerColor = ApexAmber,
                    contentColor = TacticalObsidian,
                  ),
                shape = RoundedCornerShape(12.dp),
                modifier =
                  Modifier.fillMaxWidth()
                    .height(54.dp)
                    .testTag("google_sign_in_button"),
              ) {
                if (isLoading) {
                  CircularProgressIndicator(
                    modifier = Modifier.size(24.dp),
                    color = TacticalObsidian,
                    strokeWidth = 2.5.dp,
                  )
                } else {
                  Text(
                    text = stringResource(R.string.sign_in_with_google),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                  )
                }
              }
            }
          }
        }
      } else {
        Column(
          modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.Center,
        ) {
          Text(
            text = stringResource(R.string.app_title_caps),
            style = MaterialTheme.typography.displayLarge,
            color = TextPrimary,
          )
          Spacer(modifier = Modifier.height(12.dp))
          Button(
            onClick = {
              errorMessage = null
              isLoading = true
              onGoogleSignInClicked(
                context = context,
                credentialManager = credentialManager,
                onAuthSuccess = {
                  isLoading = false
                  onAuthSuccess()
                },
                onAuthError = { msg ->
                  isLoading = false
                  errorMessage = msg
                },
                scope = scope,
                onAuthCancelled = { isLoading = false },
              )
            },
            enabled = !isLoading,
            colors =
              ButtonDefaults.buttonColors(
                containerColor = ApexAmber,
                contentColor = TacticalObsidian,
              ),
            shape = RoundedCornerShape(12.dp),
            modifier =
              Modifier.fillMaxWidth()
                .height(54.dp)
                .testTag("google_sign_in_button"),
          ) {
            Text(stringResource(R.string.sign_in_with_google))
          }
        }
      }
    }
  }
}

@Composable
private fun FeatureChip(
  icon: ImageVector,
  label: String,
  accent: Color,
  modifier: Modifier = Modifier,
) {
  Surface(
    color = TacticalObsidian.copy(alpha = 0.72f),
    shape = RoundedCornerShape(10.dp),
    border = BorderStroke(1.dp, TacticalBorder),
    modifier = modifier,
  ) {
    Column(
      modifier = Modifier.padding(vertical = 10.dp, horizontal = 6.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      Icon(
        imageVector = icon,
        contentDescription = null,
        tint = accent,
        modifier = Modifier.size(20.dp),
      )
      Spacer(modifier = Modifier.height(4.dp))
      Text(
        text = label,
        style = MaterialTheme.typography.labelSmall,
        color = TextPrimary,
        textAlign = TextAlign.Center,
        maxLines = 2,
      )
    }
  }
}
