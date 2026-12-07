package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.core.configureAppCheck
import com.example.ui.auth.AuthScreen
import com.example.ui.screens.ConferenceScreen
import com.example.ui.screens.MarketsTerminalScreen
import com.example.ui.screens.PrivateAgentRoomScreen
import com.example.ui.screens.VaultScreen
import com.example.ui.theme.*
import com.example.ui.viewmodel.TradexViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

enum class TradexTab(val labelRes: Int, val icon: ImageVector, val testTag: String) {
    BOARDROOM(R.string.tab_boardroom, Icons.Rounded.Groups, "nav_boardroom"),
    MARKETS(R.string.tab_markets, Icons.Rounded.CandlestickChart, "nav_markets"),
    PRIVATE_AGENT(R.string.tab_agents, Icons.Rounded.RecordVoiceOver, "nav_agent_call"),
    VAULT(R.string.tab_vault, Icons.Rounded.Inventory2, "nav_vault")
}

internal fun FirebaseAuth.authStateFlow(): Flow<FirebaseUser?> = callbackFlow {
    val listener = FirebaseAuth.AuthStateListener { auth ->
        trySend(auth.currentUser)
    }
    addAuthStateListener(listener)
    awaitClose { removeAuthStateListener(listener) }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Configure App Check with launch intent before any UI or Firebase operations
        configureAppCheck(this, intent)

        enableEdgeToEdge()

        setContent {
            TradexTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = ObsidianDeep
                ) {
                    AppNavigation()
                }
            }
        }
    }
}

@Composable
fun AppNavigation(auth: FirebaseAuth = Firebase.auth) {
    val currentUser by auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)
    val user = currentUser

    if (user == null) {
        AuthScreen(onAuthSuccess = { /* authStateFlow updates automatically */ })
    } else {
        key(user.uid) {
            TradexAuthenticatedShell(currentUserId = user.uid)
        }
    }
}

@Composable
fun TradexAuthenticatedShell(currentUserId: String) {
    val viewModel: TradexViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                TradexViewModel.create(app, currentUserId)
            }
        }
    )

    var activeTab by remember { mutableStateOf(TradexTab.BOARDROOM) }
    val toastBanner by viewModel.toastBanner.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(toastBanner) {
        toastBanner?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearBanner()
        }
    }

    if (activeTab != TradexTab.BOARDROOM) {
        BackHandler {
            activeTab = TradexTab.BOARDROOM
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize().background(ObsidianDeep)) {
        val useRail = maxWidth >= 720.dp

        Scaffold(
            containerColor = ObsidianDeep,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            bottomBar = {
                if (!useRail) {
                    NavigationBar(
                        containerColor = ObsidianSurface,
                        contentColor = TextPrimary,
                        windowInsets = WindowInsets.navigationBars
                    ) {
                        TradexTab.entries.forEach { tab ->
                            val selected = activeTab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { activeTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = tab.icon,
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
                                    indicatorColor = ObsidianElevated,
                                    unselectedIconColor = TextSecondary,
                                    unselectedTextColor = TextSecondary
                                ),
                                modifier = Modifier.testTag(tab.testTag)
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
                        containerColor = ObsidianSurface,
                        contentColor = TextPrimary
                    ) {
                        Spacer(Modifier.height(12.dp))
                        TradexTab.entries.forEach { tab ->
                            val selected = activeTab == tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { activeTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = tab.icon,
                                        contentDescription = stringResource(tab.labelRes)
                                    )
                                },
                                label = { Text(stringResource(tab.labelRes)) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = ElectricCyan,
                                    selectedTextColor = ElectricCyan,
                                    indicatorColor = ObsidianElevated,
                                    unselectedIconColor = TextSecondary,
                                    unselectedTextColor = TextSecondary
                                ),
                                modifier = Modifier.testTag(tab.testTag)
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                ) {
                    when (activeTab) {
                        TradexTab.BOARDROOM -> ConferenceScreen(
                            viewModel = viewModel,
                            onOpenAgentPrivateRoom = { agentNum ->
                                viewModel.selectPrivateAgent(agentNum)
                                activeTab = TradexTab.PRIVATE_AGENT
                            }
                        )
                        TradexTab.MARKETS -> MarketsTerminalScreen(viewModel = viewModel)
                        TradexTab.PRIVATE_AGENT -> PrivateAgentRoomScreen(viewModel = viewModel)
                        TradexTab.VAULT -> VaultScreen(
                            viewModel = viewModel,
                            onSignedOut = { /* authStateFlow switches to AuthScreen */ }
                        )
                    }
                }
            }
        }
    }
}
