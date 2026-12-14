package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RocketLaunch
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.ShipSkin
import com.example.game.GameEventType
import com.example.game.GamePhase
import com.example.game.OrbitalEngine
import com.example.game.OrbitalGameCanvas
import com.example.game.WORLD_WIDTH
import com.example.ui.theme.CosmicBorder
import com.example.ui.theme.CosmicSlate
import com.example.ui.theme.DangerCoral
import com.example.ui.theme.DeepSpaceBlack
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldShield
import com.example.ui.theme.MidnightIndigo
import com.example.ui.theme.NovaMagenta
import com.example.ui.theme.SolarGold

@Composable
fun GamePlayScreen(
    skin: ShipSkin,
    previousBestScore: Long,
    isSavingRun: Boolean,
    onRunFinished: (score: Long, sector: Int, maxCombo: Int, stardustEarned: Long, durationSec: Long) -> Unit,
    onExitToBase: () -> Unit,
    onOpenHangar: () -> Unit,
    modifier: Modifier = Modifier
) {
    val engine = remember { OrbitalEngine() }
    var snapshot by remember { mutableStateOf(engine.state) }
    var reportedRunFinish by remember { mutableStateOf(false) }
    val haptics = LocalHapticFeedback.current

    fun handleGameEvent(event: GameEventType) {
        when (event) {
            GameEventType.ORBIT_LOCK, GameEventType.SLINGSHOT -> {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            }
            GameEventType.SHIELD_BREAK, GameEventType.CRASH -> {
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            }
            else -> Unit
        }
    }

    BackHandler {
        when (snapshot.phase) {
            GamePhase.PLAYING -> snapshot = engine.setPaused(true)
            GamePhase.PAUSED -> snapshot = engine.setPaused(false)
            else -> onExitToBase()
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(DeepSpaceBlack)
    ) {
        val aspectRatio = if (constraints.maxWidth > 0) {
            constraints.maxHeight.toFloat() / constraints.maxWidth.toFloat()
        } else {
            1.9f
        }
        val worldHeight = (WORLD_WIDTH * aspectRatio).coerceIn(1100f, 2800f)

        // 60fps Compose frame loop
        LaunchedEffect(snapshot.phase, worldHeight, skin.id) {
            if (snapshot.phase != GamePhase.PLAYING) return@LaunchedEffect
            var lastNanos = 0L
            while (snapshot.phase == GamePhase.PLAYING) {
                withFrameNanos { frameNanos ->
                    if (lastNanos != 0L) {
                        val dt = ((frameNanos - lastNanos) / 1_000_000_000f).coerceIn(0.001f, 0.033f)
                        val updated = engine.step(
                            dtRaw = dt,
                            worldHeight = worldHeight,
                            trailColor = skin.trailColor,
                            onEvent = ::handleGameEvent
                        )
                        snapshot = updated
                        if (updated.phase == GamePhase.GAME_OVER && !reportedRunFinish) {
                            reportedRunFinish = true
                            onRunFinished(
                                updated.score,
                                updated.sector,
                                updated.maxCombo,
                                updated.stardustEarned,
                                updated.durationSec
                            )
                        }
                    }
                    lastNanos = frameNanos
                }
            }
        }

        // Full-screen zero-latency touch canvas (raw pointer events without touch-slop cancellation)
        OrbitalGameCanvas(
            snapshot = snapshot,
            stars = engine.stars,
            skin = skin,
            modifier = Modifier
                .fillMaxSize()
                .testTag("orbital_game_canvas")
                .pointerInput(skin.id) {
                    awaitPointerEventScope {
                        var wasPressed = false
                        while (true) {
                            val event = awaitPointerEvent()
                            val anyPressed = event.changes.any { it.pressed }
                            if (anyPressed && !wasPressed) {
                                wasPressed = true
                                snapshot = engine.onPointerDown(
                                    trailColor = skin.trailColor,
                                    onEvent = ::handleGameEvent
                                )
                            } else if (!anyPressed && wasPressed) {
                                wasPressed = false
                                snapshot = engine.onPointerUp(
                                    trailColor = skin.trailColor,
                                    onEvent = ::handleGameEvent
                                )
                            }
                            event.changes.forEach { it.consume() }
                        }
                    }
                }
        )

        // Top HUD Overlay
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp)
                .align(Alignment.TopCenter),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top
        ) {
            // Score & Combo column
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Surface(
                    color = MidnightIndigo.copy(alpha = 0.78f),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, CosmicBorder.copy(alpha = 0.85f))
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.label_score),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "%,d".format(snapshot.score),
                            style = MaterialTheme.typography.headlineLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.testTag("hud_score")
                        )
                    }
                }

                AnimatedVisibility(visible = snapshot.combo > 1) {
                    Surface(
                        color = NovaMagenta.copy(alpha = 0.22f),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, NovaMagenta)
                    ) {
                        Text(
                            text = "COMBO x${snapshot.combo}",
                            style = MaterialTheme.typography.labelLarge,
                            color = NovaMagenta,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            // Sector, Stardust, Shield & Pause
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    color = MidnightIndigo.copy(alpha = 0.78f),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, CosmicBorder.copy(alpha = 0.85f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "S${snapshot.sector}",
                            style = MaterialTheme.typography.labelLarge,
                            color = ElectricCyan
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = stringResource(R.string.cd_stardust_icon),
                                tint = SolarGold,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "${snapshot.stardustEarned}",
                                style = MaterialTheme.typography.labelMedium,
                                color = SolarGold
                            )
                        }
                        if (snapshot.shieldActive) {
                            Icon(
                                imageVector = Icons.Rounded.Shield,
                                contentDescription = stringResource(R.string.label_shield_ready),
                                tint = EmeraldShield,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }

                Surface(
                    color = MidnightIndigo.copy(alpha = 0.82f),
                    shape = CircleShape,
                    border = BorderStroke(1.dp, CosmicBorder)
                ) {
                    IconButton(
                        onClick = {
                            if (snapshot.phase == GamePhase.PLAYING) {
                                snapshot = engine.setPaused(true)
                            }
                        },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("pause_game_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Pause,
                            contentDescription = stringResource(R.string.action_pause),
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }

        // Sector Up Banner
        val banner = snapshot.sectorBannerText
        if (banner != null && snapshot.sectorBannerAlpha > 0.05f) {
            Surface(
                color = MidnightIndigo.copy(alpha = (snapshot.sectorBannerAlpha.coerceAtMost(1f)) * 0.88f),
                shape = RoundedCornerShape(20.dp),
                border = BorderStroke(1.5.dp, ElectricCyan.copy(alpha = snapshot.sectorBannerAlpha.coerceAtMost(1f))),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(top = 96.dp)
            ) {
                Text(
                    text = banner,
                    style = MaterialTheme.typography.labelLarge,
                    color = ElectricCyan.copy(alpha = snapshot.sectorBannerAlpha.coerceAtMost(1f)),
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp)
                )
            }
        }

        // First-launch one-thumb control hint
        AnimatedVisibility(
            visible = snapshot.phase == GamePhase.PLAYING && !snapshot.hasLaunchedOnce,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 32.dp, start = 20.dp, end = 20.dp)
        ) {
            Surface(
                color = MidnightIndigo.copy(alpha = 0.85f),
                shape = RoundedCornerShape(20.dp),
                border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.65f))
            ) {
                Text(
                    text = stringResource(R.string.hint_hold_to_orbit),
                    style = MaterialTheme.typography.labelMedium,
                    color = ElectricCyan,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp)
                )
            }
        }

        // Pause Overlay
        AnimatedVisibility(
            visible = snapshot.phase == GamePhase.PAUSED,
            enter = fadeIn() + scaleIn(initialScale = 0.94f),
            exit = fadeOut()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(DeepSpaceBlack.copy(alpha = 0.72f)),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    color = MidnightIndigo,
                    shape = RoundedCornerShape(28.dp),
                    border = BorderStroke(1.dp, CosmicBorder),
                    modifier = Modifier
                        .padding(24.dp)
                        .widthIn(max = 380.dp)
                        .fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.paused_title),
                            style = MaterialTheme.typography.headlineLarge,
                            color = ElectricCyan
                        )

                        Button(
                            onClick = { snapshot = engine.setPaused(false) },
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .testTag("resume_game_button")
                        ) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.action_resume), style = MaterialTheme.typography.labelLarge)
                        }

                        OutlinedButton(
                            onClick = {
                                reportedRunFinish = false
                                snapshot = engine.reset()
                            },
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(1.dp, CosmicBorder),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("restart_from_pause_button")
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.action_retry), style = MaterialTheme.typography.labelLarge)
                        }

                        OutlinedButton(
                            onClick = onExitToBase,
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(1.dp, CosmicBorder),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("exit_to_base_button")
                        ) {
                            Icon(Icons.Rounded.Home, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.action_home), style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }
        }

        // Game Over Overlay
        AnimatedVisibility(
            visible = snapshot.phase == GamePhase.GAME_OVER,
            enter = fadeIn() + scaleIn(initialScale = 0.92f),
            exit = fadeOut()
        ) {
            val isNewRecord = snapshot.score > previousBestScore && snapshot.score > 0L
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(DeepSpaceBlack.copy(alpha = 0.78f)),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    color = MidnightIndigo,
                    shape = RoundedCornerShape(28.dp),
                    border = BorderStroke(1.5.dp, if (isNewRecord) SolarGold else DangerCoral.copy(alpha = 0.7f)),
                    modifier = Modifier
                        .padding(24.dp)
                        .widthIn(max = 420.dp)
                        .fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.game_over_title),
                            style = MaterialTheme.typography.displayMedium,
                            color = DangerCoral
                        )

                        if (isNewRecord) {
                            Surface(
                                color = SolarGold.copy(alpha = 0.18f),
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, SolarGold)
                            ) {
                                Text(
                                    text = stringResource(R.string.new_record_badge),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = SolarGold,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                )
                            }
                        }

                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = stringResource(R.string.label_score),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "%,d".format(snapshot.score),
                                style = MaterialTheme.typography.displayLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            SummaryStatTile(
                                label = stringResource(R.string.label_sector),
                                value = "S${snapshot.sector}",
                                accent = ElectricCyan,
                                modifier = Modifier.weight(1f)
                            )
                            SummaryStatTile(
                                label = stringResource(R.string.label_combo),
                                value = "x${snapshot.maxCombo}",
                                accent = NovaMagenta,
                                modifier = Modifier.weight(1f)
                            )
                            SummaryStatTile(
                                label = stringResource(R.string.label_stardust),
                                value = "+${snapshot.stardustEarned}",
                                accent = SolarGold,
                                modifier = Modifier.weight(1f)
                            )
                        }

                        if (isSavingRun) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    color = ElectricCyan,
                                    strokeWidth = 2.dp
                                )
                                Text(
                                    text = "Syncing flight to cloud…",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        Button(
                            onClick = {
                                reportedRunFinish = false
                                snapshot = engine.reset()
                            },
                            shape = RoundedCornerShape(18.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = ElectricCyan,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(54.dp)
                                .testTag("instant_retry_button")
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.action_retry), style = MaterialTheme.typography.labelLarge)
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(
                                onClick = onOpenHangar,
                                shape = RoundedCornerShape(16.dp),
                                border = BorderStroke(1.dp, CosmicBorder),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("gameover_hangar_button")
                            ) {
                                Icon(Icons.Rounded.RocketLaunch, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(stringResource(R.string.action_hangar), style = MaterialTheme.typography.labelMedium)
                            }

                            OutlinedButton(
                                onClick = onExitToBase,
                                shape = RoundedCornerShape(16.dp),
                                border = BorderStroke(1.dp, CosmicBorder),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("gameover_base_button")
                            ) {
                                Icon(Icons.Rounded.Home, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(stringResource(R.string.action_home), style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SummaryStatTile(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        color = CosmicSlate,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, CosmicBorder),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(vertical = 10.dp, horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = value,
                style = MaterialTheme.typography.headlineMedium,
                color = accent
            )
        }
    }
}
