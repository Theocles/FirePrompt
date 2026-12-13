package com.example.ui

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Bookmarks
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.AutoFixHigh
import androidx.compose.material.icons.outlined.Bookmarks
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.R
import com.example.data.ai.FirebaseAiPromptRepository
import com.example.data.firebase.FirestoreVaultRepository
import com.example.firebase.authStateFlow
import com.example.firebase.signOutFromGoogle
import com.example.ui.screens.AtelierScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.CodexScreen
import com.example.ui.screens.SculptStudioScreen
import com.example.ui.screens.VaultScreen
import com.example.ui.theme.PromptcraftTheme
import com.example.ui.viewmodel.PromptcraftViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

const val ROUTE_ATELIER = "atelier"
const val ROUTE_SCULPT = "sculpt"
const val ROUTE_VAULT = "vault"
const val ROUTE_CODEX = "codex"

private data class NavDestination(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

private val TopLevelDestinations = listOf(
    NavDestination(
        route = ROUTE_ATELIER,
        label = "Atelier",
        selectedIcon = Icons.Filled.AutoAwesome,
        unselectedIcon = Icons.Outlined.AutoAwesome
    ),
    NavDestination(
        route = ROUTE_SCULPT,
        label = "Studio",
        selectedIcon = Icons.Filled.AutoFixHigh,
        unselectedIcon = Icons.Outlined.AutoFixHigh
    ),
    NavDestination(
        route = ROUTE_VAULT,
        label = "Vault",
        selectedIcon = Icons.Filled.Bookmarks,
        unselectedIcon = Icons.Outlined.Bookmarks
    ),
    NavDestination(
        route = ROUTE_CODEX,
        label = "Codex",
        selectedIcon = Icons.AutoMirrored.Filled.MenuBook,
        unselectedIcon = Icons.AutoMirrored.Outlined.MenuBook
    )
)

@Composable
fun PromptcraftRoot(
    auth: FirebaseAuth = Firebase.auth
) {
    val currentUser by auth.authStateFlow()
        .collectAsStateWithLifecycle(initialValue = auth.currentUser)

    val user = currentUser
    if (user == null) {
        PromptcraftTheme(darkTheme = true) {
            AuthScreen(
                onAuthSuccess = { /* AuthStateListener updates currentUser reactively */ }
            )
        }
    } else {
        val uid = user.uid
        key(uid) {
            AuthenticatedPromptcraftApp(currentUserId = uid)
        }
    }
}

@Composable
private fun AuthenticatedPromptcraftApp(
    currentUserId: String
) {
    val viewModel: PromptcraftViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                PromptcraftViewModel(
                    aiRepository = FirebaseAiPromptRepository(),
                    vaultRepository = FirestoreVaultRepository(db),
                    currentUserId = currentUserId
                )
            }
        }
    )

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val isDarkTheme by viewModel.isDarkTheme.collectAsStateWithLifecycle()
    val homeSelectedPlatform by viewModel.homeSelectedPlatform.collectAsStateWithLifecycle()
    val sculptState by viewModel.sculptState.collectAsStateWithLifecycle()
    val vaultState by viewModel.vaultState.collectAsStateWithLifecycle()

    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route ?: ROUTE_ATELIER
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(Unit) {
        viewModel.snackbarEvents.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    fun navigateTopLevel(route: String) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    PromptcraftTheme(darkTheme = isDarkTheme) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useNavigationRail = maxWidth >= 700.dp

            Scaffold(
                modifier = Modifier.fillMaxSize(),
                containerColor = MaterialTheme.colorScheme.background,
                contentWindowInsets = WindowInsets.safeDrawing,
                snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
                bottomBar = {
                    if (!useNavigationRail) {
                        NavigationBar(
                            containerColor = MaterialTheme.colorScheme.surface,
                            tonalElevation = 2.dp
                        ) {
                            TopLevelDestinations.forEach { dest ->
                                val selected = currentRoute == dest.route
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { navigateTopLevel(dest.route) },
                                    modifier = Modifier.testTag("nav_${dest.route}"),
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                            contentDescription = dest.label
                                        )
                                    },
                                    label = { Text(dest.label) }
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
                    if (useNavigationRail) {
                        NavigationRail(
                            containerColor = MaterialTheme.colorScheme.surface
                        ) {
                            TopLevelDestinations.forEach { dest ->
                                val selected = currentRoute == dest.route
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = { navigateTopLevel(dest.route) },
                                    modifier = Modifier.testTag("rail_${dest.route}"),
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                            contentDescription = dest.label
                                        )
                                    },
                                    label = { Text(dest.label) }
                                )
                            }
                        }
                    }

                    NavHost(
                        navController = navController,
                        startDestination = ROUTE_ATELIER,
                        modifier = Modifier.weight(1f)
                    ) {
                        composable(ROUTE_ATELIER) {
                            AtelierScreen(
                                selectedPlatform = homeSelectedPlatform,
                                savedPromptCount = vaultState.allPrompts.size,
                                isDarkTheme = isDarkTheme,
                                isLiveAiEnabled = sculptState.isLiveAiEnabled,
                                onToggleTheme = viewModel::toggleTheme,
                                onSignOut = {
                                    signOutFromGoogle(
                                        credentialManager = credentialManager,
                                        scope = scope
                                    )
                                },
                                onSelectPlatform = viewModel::selectHomePlatform,
                                onStartSession = { platform, goal ->
                                    viewModel.startNewSession(platform, goal)
                                    navigateTopLevel(ROUTE_SCULPT)
                                },
                                onSelectStarter = { starter ->
                                    viewModel.startFromStarter(starter)
                                    navigateTopLevel(ROUTE_SCULPT)
                                },
                                onOpenVault = { navigateTopLevel(ROUTE_VAULT) }
                            )
                        }

                        composable(ROUTE_SCULPT) {
                            SculptStudioScreen(
                                uiState = sculptState,
                                onSwitchPlatform = viewModel::switchSessionPlatform,
                                onUpdateInput = viewModel::updateInputText,
                                onSendMessage = viewModel::sendUserMessage,
                                onForgePrompt = viewModel::forgeMasterPrompt,
                                onToggleRefinement = viewModel::toggleRefinement,
                                onAdaptPlatform = viewModel::adaptForgedPrompt,
                                onSaveToVault = viewModel::saveForgedPromptToVault,
                                onContinueSculpting = viewModel::dismissBlueprintToContinueSculpting,
                                onNewSession = {
                                    viewModel.startNewSession(sculptState.selectedPlatform, null)
                                },
                                onShowMessage = viewModel::notifyMessage
                            )
                        }

                        composable(ROUTE_VAULT) {
                            VaultScreen(
                                uiState = vaultState,
                                onSearchChange = viewModel::updateVaultSearch,
                                onSelectPlatformFilter = viewModel::selectVaultPlatformFilter,
                                onToggleFavoritesOnly = viewModel::toggleVaultFavoritesFilter,
                                onToggleFavorite = viewModel::toggleFavoritePrompt,
                                onDeletePrompt = viewModel::deleteSavedPrompt,
                                onRemixPrompt = { item ->
                                    viewModel.remixSavedPromptInStudio(item)
                                    navigateTopLevel(ROUTE_SCULPT)
                                },
                                onStartCrafting = { navigateTopLevel(ROUTE_SCULPT) },
                                onShowMessage = viewModel::notifyMessage
                            )
                        }

                        composable(ROUTE_CODEX) {
                            CodexScreen(
                                onLaunchStudioForPlatform = { platform ->
                                    viewModel.startNewSession(platform, null)
                                    navigateTopLevel(ROUTE_SCULPT)
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}
