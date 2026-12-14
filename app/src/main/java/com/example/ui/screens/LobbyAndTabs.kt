package com.example.ui.screens

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RocketLaunch
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.LeaderboardEntry
import com.example.data.PilotProfile
import com.example.data.RunRecord
import com.example.data.ShipCatalog
import com.example.data.ShipSkin
import com.example.data.UiState
import com.example.game.drawSpacecraft
import com.example.ui.theme.CosmicBorder
import com.example.ui.theme.CosmicSlate
import com.example.ui.theme.DeepSpaceBlack
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldShield
import com.example.ui.theme.MidnightIndigo
import com.example.ui.theme.NovaMagenta
import com.example.ui.theme.SolarGold
import com.google.firebase.Timestamp
import java.text.SimpleDateFormat
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun LaunchBaseTab(
    profileState: UiState<PilotProfile>,
    onLaunchGame: () -> Unit,
    onEditCallsign: () -> Unit,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier
) {
    val profile = (profileState as? UiState.Success)?.data ?: PilotProfile()
    val equippedSkin = remember(profile.equippedSkinId) {
        ShipCatalog.findById(profile.equippedSkinId)
    }

    val infiniteTransition = rememberInfiniteTransition(label = "orbit_preview")
    val orbitAngle by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 5600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "orbit_angle"
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(DeepSpaceBlack)
    ) {
        Image(
            painter = painterResource(id = R.drawable.img_cosmic_hero_1797278318772),
            contentDescription = stringResource(R.string.cd_cosmic_hero),
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.0f to DeepSpaceBlack.copy(alpha = 0.35f),
                        0.5f to DeepSpaceBlack.copy(alpha = 0.72f),
                        0.85f to DeepSpaceBlack.copy(alpha = 0.96f),
                        1.0f to DeepSpaceBlack
                    )
                )
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp)
                .widthIn(max = 580.dp)
                .align(Alignment.TopCenter),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            // Pilot header bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(
                        color = CosmicSlate.copy(alpha = 0.85f),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, CosmicBorder)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = profile.callsign,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            IconButton(
                                onClick = onEditCallsign,
                                modifier = Modifier
                                    .size(32.dp)
                                    .testTag("edit_callsign_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Edit,
                                    contentDescription = stringResource(R.string.action_edit_callsign),
                                    tint = ElectricCyan,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        color = SolarGold.copy(alpha = 0.16f),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, SolarGold.copy(alpha = 0.65f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = stringResource(R.string.cd_stardust_icon),
                                tint = SolarGold,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "%,d".format(profile.stardust),
                                style = MaterialTheme.typography.labelMedium,
                                color = SolarGold
                            )
                        }
                    }

                    Surface(
                        color = CosmicSlate.copy(alpha = 0.85f),
                        shape = CircleShape,
                        border = BorderStroke(1.dp, CosmicBorder)
                    ) {
                        IconButton(
                            onClick = onSignOut,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("sign_out_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Logout,
                                contentDescription = stringResource(R.string.action_sign_out),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }

            // Title & live orbiting spacecraft preview
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = stringResource(R.string.app_name).uppercase(),
                    style = MaterialTheme.typography.displayMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "${equippedSkin.name.uppercase()} READY",
                    style = MaterialTheme.typography.labelMedium,
                    color = equippedSkin.primaryColor
                )

                Box(
                    modifier = Modifier
                        .size(210.dp)
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val center = Offset(size.width * 0.5f, size.height * 0.5f)
                        val planetR = size.minDimension * 0.19f
                        val orbitR = size.minDimension * 0.37f

                        // Orbit path
                        drawCircle(
                            color = equippedSkin.primaryColor.copy(alpha = 0.25f),
                            radius = orbitR,
                            center = center,
                            style = Stroke(width = 2.dp.toPx())
                        )

                        // Center glowing planet
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    ElectricCyan.copy(alpha = 0.55f),
                                    NovaMagenta.copy(alpha = 0.12f),
                                    Color.Transparent
                                ),
                                center = center,
                                radius = planetR * 2.1f
                            ),
                            radius = planetR * 2.1f,
                            center = center
                        )
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(Color.White.copy(alpha = 0.8f), ElectricCyan, Color(0xFF0A1432)),
                                center = Offset(center.x - planetR * 0.28f, center.y - planetR * 0.28f),
                                radius = planetR * 1.25f
                            ),
                            radius = planetR,
                            center = center
                        )

                        val shipCenter = Offset(
                            x = center.x + cos(orbitAngle) * orbitR,
                            y = center.y + sin(orbitAngle) * orbitR
                        )
                        drawLine(
                            color = equippedSkin.primaryColor.copy(alpha = 0.5f),
                            start = center,
                            end = shipCenter,
                            strokeWidth = 2.dp.toPx()
                        )
                        drawSpacecraft(
                            center = shipCenter,
                            angleRad = orbitAngle + (PI.toFloat() / 2f),
                            sizePx = 18.dp.toPx(),
                            skin = equippedSkin
                        )
                    }
                }
            }

            // Telemetry cards
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                LobbyMetricCard(
                    label = stringResource(R.string.label_best),
                    value = "%,d".format(profile.bestScore),
                    accent = ElectricCyan,
                    modifier = Modifier.weight(1f)
                )
                LobbyMetricCard(
                    label = stringResource(R.string.label_sector),
                    value = "S${profile.bestSector}",
                    accent = NovaMagenta,
                    modifier = Modifier.weight(1f)
                )
                LobbyMetricCard(
                    label = stringResource(R.string.label_runs),
                    value = "${profile.totalRuns}",
                    accent = SolarGold,
                    modifier = Modifier.weight(1f)
                )
            }

            // Primary Launch CTA
            Button(
                onClick = onLaunchGame,
                shape = RoundedCornerShape(20.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = ElectricCyan,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(60.dp)
                    .testTag("launch_drift_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = null,
                    modifier = Modifier.size(26.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.action_launch),
                    style = MaterialTheme.typography.headlineMedium
                )
            }

            // Quick controls card
            Surface(
                color = CosmicSlate.copy(alpha = 0.8f),
                shape = RoundedCornerShape(20.dp),
                border = BorderStroke(1.dp, CosmicBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    TipItem(Icons.Rounded.TouchApp, "Hold", "Tether orbit", ElectricCyan)
                    TipItem(Icons.Rounded.Bolt, "Release", "Slingshot fast", NovaMagenta)
                    TipItem(Icons.Rounded.AutoAwesome, "Chain", "Stack combos", SolarGold)
                }
            }
        }
    }
}

@Composable
private fun LobbyMetricCard(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        color = CosmicSlate.copy(alpha = 0.85f),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, CosmicBorder),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(vertical = 12.dp, horizontal = 10.dp),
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
                color = accent,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun TipItem(
    icon: ImageVector,
    title: String,
    subtitle: String,
    tint: Color
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(imageVector = icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
        Text(text = title, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurface)
        Text(text = subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun HangarTab(
    profileState: UiState<PilotProfile>,
    onSelectOrUnlock: (ShipSkin) -> Unit,
    modifier: Modifier = Modifier
) {
    val profile = (profileState as? UiState.Success)?.data ?: PilotProfile()

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(DeepSpaceBlack)
            .padding(horizontal = 20.dp)
    ) {
        Spacer(modifier = Modifier.height(16.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.hangar_title),
                    style = MaterialTheme.typography.headlineLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.hangar_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Surface(
                color = SolarGold.copy(alpha = 0.16f),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, SolarGold)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = stringResource(R.string.cd_stardust_icon),
                        tint = SolarGold,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "%,d".format(profile.stardust),
                        style = MaterialTheme.typography.labelMedium,
                        color = SolarGold
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        LazyColumn(
            contentPadding = PaddingValues(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            items(ShipCatalog.allSkins, key = { it.id }) { skin ->
                val isUnlocked = skin.id in profile.unlockedSkinIds
                val isEquipped = skin.id == profile.equippedSkinId
                val canAfford = profile.stardust >= skin.cost

                Surface(
                    color = if (isEquipped) CosmicSlate else MidnightIndigo,
                    shape = RoundedCornerShape(20.dp),
                    border = BorderStroke(
                        width = if (isEquipped) 1.6.dp else 1.dp,
                        color = if (isEquipped) skin.primaryColor else CosmicBorder
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("hangar_skin_${skin.id}")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(68.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(DeepSpaceBlack),
                            contentAlignment = Alignment.Center
                        ) {
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                drawSpacecraft(
                                    center = Offset(size.width * 0.5f, size.height * 0.5f),
                                    angleRad = -PI.toFloat() / 4f,
                                    sizePx = 19.dp.toPx(),
                                    skin = skin
                                )
                            }
                        }

                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = skin.name,
                                style = MaterialTheme.typography.titleLarge,
                                color = skin.primaryColor
                            )
                            Text(
                                text = skin.tagline,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Button(
                            onClick = { onSelectOrUnlock(skin) },
                            enabled = !isEquipped && (isUnlocked || canAfford),
                            shape = RoundedCornerShape(14.dp),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = when {
                                    isEquipped -> EmeraldShield.copy(alpha = 0.2f)
                                    isUnlocked -> ElectricCyan
                                    else -> SolarGold
                                },
                                contentColor = when {
                                    isEquipped -> EmeraldShield
                                    else -> DeepSpaceBlack
                                },
                                disabledContainerColor = CosmicSlate,
                                disabledContentColor = if (isEquipped) EmeraldShield else MaterialTheme.colorScheme.onSurfaceVariant
                            ),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("skin_action_${skin.id}")
                        ) {
                            when {
                                isEquipped -> {
                                    Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text(stringResource(R.string.action_equipped), style = MaterialTheme.typography.labelSmall)
                                }
                                isUnlocked -> {
                                    Text(stringResource(R.string.action_equip), style = MaterialTheme.typography.labelMedium)
                                }
                                else -> {
                                    Icon(Icons.Rounded.Lock, contentDescription = null, modifier = Modifier.size(14.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("${skin.cost}", style = MaterialTheme.typography.labelMedium)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun LeaderboardTab(
    leaderboardState: UiState<List<LeaderboardEntry>>,
    currentUserId: String,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(DeepSpaceBlack)
            .padding(horizontal = 20.dp)
    ) {
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = stringResource(R.string.leaderboard_title),
            style = MaterialTheme.typography.headlineLarge,
            color = MaterialTheme.colorScheme.onBackground
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = stringResource(R.string.leaderboard_subtitle),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(16.dp))

        when (leaderboardState) {
            is UiState.Loading -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = ElectricCyan)
                }
            }
            is UiState.Error -> {
                EmptyOrErrorCard(
                    icon = Icons.Rounded.EmojiEvents,
                    message = leaderboardState.message,
                    accent = MaterialTheme.colorScheme.error
                )
            }
            is UiState.Success -> {
                val entries = leaderboardState.data
                if (entries.isEmpty()) {
                    EmptyOrErrorCard(
                        icon = Icons.Rounded.EmojiEvents,
                        message = stringResource(R.string.leaderboard_empty),
                        accent = SolarGold
                    )
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(bottom = 24.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        itemsIndexed(entries, key = { _, item -> item.userId.ifEmpty { item.id } }) { index, entry ->
                            val rank = index + 1
                            val isMe = entry.userId == currentUserId
                            val rankColor = when (rank) {
                                1 -> SolarGold
                                2 -> Color(0xFFDCE7FF)
                                3 -> Color(0xFFFF9F68)
                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                            }
                            val skin = ShipCatalog.findById(entry.skinId)

                            Surface(
                                color = if (isMe) CosmicSlate else MidnightIndigo,
                                shape = RoundedCornerShape(18.dp),
                                border = BorderStroke(
                                    width = if (isMe) 1.5.dp else 1.dp,
                                    color = if (isMe) ElectricCyan else CosmicBorder
                                ),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Text(
                                        text = "#$rank",
                                        style = MaterialTheme.typography.headlineMedium,
                                        color = rankColor,
                                        modifier = Modifier.width(42.dp)
                                    )

                                    Box(
                                        modifier = Modifier
                                            .size(38.dp)
                                            .clip(CircleShape)
                                            .background(DeepSpaceBlack),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Canvas(modifier = Modifier.fillMaxSize()) {
                                            drawSpacecraft(
                                                center = Offset(size.width * 0.5f, size.height * 0.5f),
                                                angleRad = -PI.toFloat() / 2f,
                                                sizePx = 11.dp.toPx(),
                                                skin = skin
                                            )
                                        }
                                    }

                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = if (isMe) "${entry.callsign} (You)" else entry.callsign,
                                            style = MaterialTheme.typography.titleMedium,
                                            color = if (isMe) ElectricCyan else MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "Sector ${entry.bestSector} • Max x${entry.bestCombo}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }

                                    Text(
                                        text = "%,d".format(entry.bestScore),
                                        style = MaterialTheme.typography.headlineMedium,
                                        color = if (rank == 1) SolarGold else MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun FlightLogsTab(
    runsState: UiState<List<RunRecord>>,
    modifier: Modifier = Modifier
) {
    val dateFormatter = remember { SimpleDateFormat("MMM d • h:mm a", Locale.getDefault()) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(DeepSpaceBlack)
            .padding(horizontal = 20.dp)
    ) {
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = stringResource(R.string.logs_title),
            style = MaterialTheme.typography.headlineLarge,
            color = MaterialTheme.colorScheme.onBackground
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = stringResource(R.string.logs_subtitle),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(16.dp))

        when (runsState) {
            is UiState.Loading -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = ElectricCyan)
                }
            }
            is UiState.Error -> {
                EmptyOrErrorCard(
                    icon = Icons.Rounded.History,
                    message = runsState.message,
                    accent = MaterialTheme.colorScheme.error
                )
            }
            is UiState.Success -> {
                val runs = runsState.data
                if (runs.isEmpty()) {
                    EmptyOrErrorCard(
                        icon = Icons.Rounded.RocketLaunch,
                        message = stringResource(R.string.logs_empty),
                        accent = ElectricCyan
                    )
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(bottom = 24.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(runs, key = { it.id.ifEmpty { "${it.score}_${it.createdAt?.seconds ?: 0L}" } }) { run ->
                            val ts = run.createdAt ?: Timestamp.now()
                            val skin = ShipCatalog.findById(run.skinId)
                            Surface(
                                color = MidnightIndigo,
                                shape = RoundedCornerShape(18.dp),
                                border = BorderStroke(1.dp, CosmicBorder),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text(
                                            text = "%,d PTS".format(run.score),
                                            style = MaterialTheme.typography.headlineMedium,
                                            color = ElectricCyan
                                        )
                                        Text(
                                            text = "${skin.name} • ${dateFormatter.format(ts.toDate())}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }

                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        LogBadge("S${run.sector}", ElectricCyan)
                                        LogBadge("x${run.maxCombo}", NovaMagenta)
                                        LogBadge("+${run.stardustEarned}", SolarGold)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LogBadge(text: String, tint: Color) {
    Surface(
        color = tint.copy(alpha = 0.14f),
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, tint.copy(alpha = 0.55f))
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = tint,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

@Composable
private fun EmptyOrErrorCard(
    icon: ImageVector,
    message: String,
    accent: Color
) {
    Surface(
        color = MidnightIndigo,
        shape = RoundedCornerShape(22.dp),
        border = BorderStroke(1.dp, CosmicBorder),
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 24.dp)
    ) {
        Column(
            modifier = Modifier.padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(38.dp)
            )
            Text(
                text = message,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
    }
}
