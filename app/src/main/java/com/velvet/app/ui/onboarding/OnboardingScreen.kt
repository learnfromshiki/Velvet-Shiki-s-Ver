package com.velvet.app.ui.onboarding

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.velvet.app.data.AppContainer
import com.velvet.app.ui.components.VelvetMark
import com.velvet.app.ui.components.screenInsets
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/**
 * First-launch flow. Nothing else in the app is composed until it is dismissed
 * (VelvetApp gates on it).
 *
 * Steps: welcome -> music taste (genres, then artists) -> backup folder ask.
 * Picks are saved locally and drive the Home feed ("From your picks"). The backup
 * folder keeps the library outside the app so a reinstall can restore it; skipping
 * is allowed and can be done later in Settings.
 */
@Composable
fun OnboardingScreen(
    container: AppContainer,
    onChooseBackupFolder: () -> Unit,
    onSkipBackup: () -> Unit,
    backupInProgress: Boolean = false,
    backupMessage: String? = null,
) {
    var step by rememberSaveable { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()

    when (step) {
        0 -> WelcomeStep(onContinue = { step = 1 })
        1 -> PreferencePickerScreen(
            container = container,
            onCancel = { step = 0 },
            onSkip = { step = 2 },
            onSaved = { prefs ->
                scope.launch {
                    try {
                        container.setMusicPreferences(prefs)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        // A failed write only loses the optional picks; setup still finishes.
                    }
                    step = 2
                }
            },
        )
        else -> BackupStep(
            onChooseBackupFolder = onChooseBackupFolder,
            onSkipBackup = onSkipBackup,
            backupInProgress = backupInProgress,
            backupMessage = backupMessage,
        )
    }
}

/** Step 0: premium welcome with the animated Velvet mark and a soft pulsing glow. */
@Composable
private fun WelcomeStep(onContinue: () -> Unit) {
    val glow = rememberInfiniteTransition(label = "welcomeGlow")
    val pulse by glow.animateFloat(
        initialValue = 0.85f,
        targetValue = 1.08f,
        animationSpec = infiniteRepeatable(
            animation = tween(2400, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "welcomePulse",
    )
    Box(
        modifier = Modifier.fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(
                        MaterialTheme.colorScheme.surfaceContainerLow,
                        MaterialTheme.colorScheme.background,
                    )
                )
            )
            .drawBehind {
                // Soft pink glow behind the mark, breathing slowly.
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color(0xFFEC3D86).copy(alpha = 0.26f),
                            Color(0xFFA43BC0).copy(alpha = 0.10f),
                            Color.Transparent,
                        ),
                        center = Offset(size.width / 2f, size.height * 0.34f),
                        radius = size.width * 0.72f * pulse,
                    ),
                    radius = size.width * 0.72f * pulse,
                    center = Offset(size.width / 2f, size.height * 0.34f),
                )
            }
    ) {
        Column(
            modifier = Modifier.fillMaxSize().screenInsets()
                .padding(horizontal = 28.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.weight(1f))
            Box(contentAlignment = Alignment.Center) {
                Box(
                    modifier = Modifier.size(236.dp)
                        .graphicsLayer {
                            scaleX = pulse
                            scaleY = pulse
                        }
                        .background(
                            Brush.radialGradient(
                                listOf(
                                    Color(0xFFEC3D86).copy(alpha = 0.24f),
                                    Color.Transparent,
                                )
                            ),
                            CircleShape,
                        )
                )
                VelvetMark(size = 108.dp, animated = true)
            }
            Spacer(Modifier.height(30.dp))
            Text(
                text = "Welcome to Velvet",
                style = MaterialTheme.typography.headlineLarge,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(12.dp))
            Text(
                text = "Pick the genres and artists you love. Velvet builds your home, Your mix and For you around your taste.",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.weight(1.3f))
            Button(
                onClick = onContinue,
                modifier = Modifier.fillMaxWidth().height(54.dp),
                shape = RoundedCornerShape(50),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                ),
            ) {
                Text("Get started", style = MaterialTheme.typography.labelLarge)
            }
            Spacer(Modifier.height(10.dp))
            Text(
                text = "Takes less than a minute. No account needed.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(8.dp))
        }
    }
}

/** Final step: the backup-folder ask (the one folder this app keeps its data in). */
@Composable
private fun BackupStep(
    onChooseBackupFolder: () -> Unit,
    onSkipBackup: () -> Unit,
    backupInProgress: Boolean,
    backupMessage: String?,
) {
    Box(
        modifier = Modifier.fillMaxSize().background(
            Brush.verticalGradient(
                listOf(
                    MaterialTheme.colorScheme.surfaceContainerLow,
                    MaterialTheme.colorScheme.background,
                )
            )
        )
    ) {
        Column(
            modifier = Modifier.fillMaxSize().screenInsets()
                .padding(horizontal = 28.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.weight(1f))
            Box(contentAlignment = Alignment.Center) {
                Box(
                    modifier = Modifier.size(200.dp).background(
                        Brush.radialGradient(
                            listOf(
                                Color(0xFFA43BC0).copy(alpha = 0.22f),
                                Color.Transparent,
                            )
                        ),
                        CircleShape,
                    )
                )
                VelvetMark(size = 84.dp)
            }
            Spacer(Modifier.height(18.dp))
            Text(
                text = "ALMOST DONE",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
            )
            Spacer(Modifier.height(14.dp))
            Surface(
                shape = MaterialTheme.shapes.extraLarge,
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 22.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = "Keep your library",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = "Choose a folder where Velvet keeps a copy of your library. " +
                            "If you reinstall, your likes, playlists and picks come back. " +
                            "Nothing is uploaded - it stays on this device.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "Reinstalled before? Pick the same folder to restore it. " +
                            "You can change this later in Settings.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
            }
            Spacer(Modifier.weight(1f))
            Button(
                onClick = onChooseBackupFolder,
                enabled = !backupInProgress,
                modifier = Modifier.fillMaxWidth().height(54.dp),
                shape = RoundedCornerShape(50),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                ),
            ) {
                Text(
                    if (backupInProgress) "Working..." else "Choose backup folder",
                    style = MaterialTheme.typography.labelLarge,
                )
            }
            Spacer(Modifier.height(10.dp))
            OutlinedButton(
                onClick = onSkipBackup,
                enabled = !backupInProgress,
                modifier = Modifier.fillMaxWidth().height(48.dp),
                shape = RoundedCornerShape(50),
                colors = ButtonDefaults.outlinedButtonColors(
                    contentColor = MaterialTheme.colorScheme.onSurface,
                ),
            ) {
                Text("Not now", style = MaterialTheme.typography.labelLarge)
            }
            backupMessage?.let { message ->
                Spacer(Modifier.height(8.dp))
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}
