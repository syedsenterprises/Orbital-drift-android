package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.EmojiEvents
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.PlayCircle
import androidx.compose.material.icons.outlined.RocketLaunch
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.RocketLaunch
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.auth.authStateFlow
import com.example.auth.signOut
import com.example.data.OrbitalRepository
import com.example.data.ShipCatalog
import com.example.data.UiState
import com.example.ui.OrbitalViewModel
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.FlightLogsTab
import com.example.ui.screens.GamePlayScreen
import com.example.ui.screens.HangarTab
import com.example.ui.screens.LaunchBaseTab
import com.example.ui.screens.LeaderboardTab
import com.example.ui.theme.CosmicSlate
import com.example.ui.theme.DeepSpaceBlack
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.MidnightIndigo
import com.example.ui.theme.OrbitalDriftTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        setContent {
            OrbitalDriftTheme {
                AppRoot()
            }
        }
    }
}

private enum class OrbitalTab(
    val routeId: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    PLAY("launch_base", R.string.nav_play, Icons.Rounded.PlayCircle, Icons.Outlined.PlayCircle),
    HANGAR("hangar", R.string.nav_hangar, Icons.Rounded.RocketLaunch, Icons.Outlined.RocketLaunch),
    RANKS("leaderboard", R.string.nav_ranks, Icons.Rounded.EmojiEvents, Icons.Outlined.EmojiEvents),
    LOGS("flight_logs", R.string.nav_logs, Icons.Rounded.History, Icons.Outlined.History)
}

@Composable
private fun AppRoot() {
    val auth = remember { Firebase.auth }
    val currentUser by auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)

    val user = currentUser
    if (user == null) {
        AuthScreen(onAuthSuccess = { })
    } else {
        key(user.uid) {
            AuthenticatedOrbitalApp(
                currentUserId = user.uid,
                defaultDisplayName = user.displayName
            )
        }
    }
}

@Composable
private fun AuthenticatedOrbitalApp(
    currentUserId: String,
    defaultDisplayName: String?
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val viewModel: OrbitalViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                OrbitalViewModel(
                    repository = OrbitalRepository(db),
                    currentUserId = currentUserId,
                    defaultDisplayName = defaultDisplayName
                )
            }
        }
    )

    val profileState by viewModel.profileState.collectAsStateWithLifecycle()
    val leaderboardState by viewModel.leaderboardState.collectAsStateWithLifecycle()
    val recentRunsState by viewModel.recentRunsState.collectAsStateWithLifecycle()
    val statusMessage by viewModel.statusMessage.collectAsStateWithLifecycle()
    val isSavingRun by viewModel.isSavingRun.collectAsStateWithLifecycle()

    var selectedTab by rememberSaveable { mutableStateOf(OrbitalTab.PLAY) }
    var isInGame by rememberSaveable { mutableStateOf(false) }
    var showCallsignDialog by rememberSaveable { mutableStateOf(false) }
    var callsignDraft by rememberSaveable { mutableStateOf("") }

    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(statusMessage) {
        val msg = statusMessage
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearStatusMessage()
        }
    }

    if (!isInGame && selectedTab != OrbitalTab.PLAY) {
        BackHandler {
            selectedTab = OrbitalTab.PLAY
        }
    }

    if (isInGame) {
        val currentProfile = (profileState as? UiState.Success)?.data
        val equippedSkin = ShipCatalog.findById(currentProfile?.equippedSkinId ?: "nova_dart")
        GamePlayScreen(
            skin = equippedSkin,
            previousBestScore = currentProfile?.bestScore ?: 0L,
            isSavingRun = isSavingRun,
            onRunFinished = { score, sector, maxCombo, stardustEarned, durationSec ->
                viewModel.saveCompletedRun(
                    score = score,
                    sector = sector,
                    maxCombo = maxCombo,
                    stardustEarned = stardustEarned,
                    skinId = equippedSkin.id,
                    durationSec = durationSec
                )
            },
            onExitToBase = {
                isInGame = false
                selectedTab = OrbitalTab.PLAY
            },
            onOpenHangar = {
                isInGame = false
                selectedTab = OrbitalTab.HANGAR
            }
        )
        return
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 680.dp

        Scaffold(
            containerColor = DeepSpaceBlack,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            bottomBar = {
                if (!useRail) {
                    NavigationBar(
                        containerColor = MidnightIndigo,
                        tonalElevation = 0.dp
                    ) {
                        OrbitalTab.entries.forEach { tab ->
                            val selected = selectedTab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { selectedTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.labelRes)
                                    )
                                },
                                label = {
                                    Text(
                                        text = stringResource(tab.labelRes),
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = ElectricCyan,
                                    selectedTextColor = ElectricCyan,
                                    indicatorColor = CosmicSlate,
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                ),
                                modifier = Modifier.testTag("nav_${tab.routeId}")
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail) {
                    NavigationRail(
                        containerColor = MidnightIndigo
                    ) {
                        OrbitalTab.entries.forEach { tab ->
                            val selected = selectedTab == tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { selectedTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.labelRes)
                                    )
                                },
                                label = {
                                    Text(
                                        text = stringResource(tab.labelRes),
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = ElectricCyan,
                                    selectedTextColor = ElectricCyan,
                                    indicatorColor = CosmicSlate,
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                ),
                                modifier = Modifier.testTag("rail_${tab.routeId}")
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f)) {
                    when (selectedTab) {
                        OrbitalTab.PLAY -> LaunchBaseTab(
                            profileState = profileState,
                            onLaunchGame = { isInGame = true },
                            onEditCallsign = {
                                callsignDraft = viewModel.currentProfileOrDefault().callsign
                                showCallsignDialog = true
                            },
                            onSignOut = {
                                signOut(credentialManager = credentialManager, scope = scope)
                            }
                        )
                        OrbitalTab.HANGAR -> HangarTab(
                            profileState = profileState,
                            onSelectOrUnlock = { skin -> viewModel.selectOrUnlockSkin(skin) }
                        )
                        OrbitalTab.RANKS -> LeaderboardTab(
                            leaderboardState = leaderboardState,
                            currentUserId = currentUserId
                        )
                        OrbitalTab.LOGS -> FlightLogsTab(
                            runsState = recentRunsState
                        )
                    }
                }
            }
        }
    }

    if (showCallsignDialog) {
        AlertDialog(
            onDismissRequest = { showCallsignDialog = false },
            containerColor = MidnightIndigo,
            title = {
                Text(
                    text = stringResource(R.string.callsign_dialog_title),
                    style = MaterialTheme.typography.headlineMedium,
                    color = ElectricCyan
                )
            },
            text = {
                OutlinedTextField(
                    value = callsignDraft,
                    onValueChange = { if (it.length <= 24) callsignDraft = it },
                    singleLine = true,
                    placeholder = { Text(stringResource(R.string.callsign_hint)) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("callsign_input")
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.updateCallsign(callsignDraft)
                        showCallsignDialog = false
                    },
                    enabled = callsignDraft.trim().length in 1..24,
                    modifier = Modifier.testTag("save_callsign_button")
                ) {
                    Text(stringResource(R.string.action_save), color = ElectricCyan)
                }
            },
            dismissButton = {
                TextButton(onClick = { showCallsignDialog = false }) {
                    Text(stringResource(R.string.action_cancel), color = Color.Gray)
                }
            }
        )
    }
}
