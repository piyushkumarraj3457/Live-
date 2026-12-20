package com.example.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.outlined.PeopleOutline
import androidx.compose.material.icons.outlined.PersonOutline
import androidx.compose.material.icons.outlined.ShareLocation
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.People
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.ShareLocation
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.R
import com.example.auth.signOutUser
import com.example.data.AppTab
import com.example.data.LocationService
import com.example.data.MapRepository
import com.example.data.SecondaryScreen
import com.example.ui.components.AuthScreen
import com.example.ui.components.MapBrandLogo
import com.example.ui.screens.AboutScreen
import com.example.ui.screens.FriendsScreen
import com.example.ui.screens.HelpScreen
import com.example.ui.screens.HistoryScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.PrivacyPolicyScreen
import com.example.ui.screens.ProfileScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SharingScreen
import com.example.ui.theme.MapBlue
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

@Composable
fun MapApp(
    deepLinkCode: String?,
    onDeepLinkConsumed: () -> Unit
) {
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    val user = currentUser
    if (user == null) {
        AuthScreen(onAuthSuccess = { currentUser = Firebase.auth.currentUser })
    } else {
        key(user.uid) {
            AuthenticatedMapShell(
                currentUserId = user.uid,
                authDisplayName = user.displayName ?: "MAP User",
                authEmail = user.email,
                authPhotoUrl = user.photoUrl?.toString(),
                deepLinkCode = deepLinkCode,
                onDeepLinkConsumed = onDeepLinkConsumed
            )
        }
    }
}

@Composable
private fun AuthenticatedMapShell(
    currentUserId: String,
    authDisplayName: String,
    authEmail: String?,
    authPhotoUrl: String?,
    deepLinkCode: String?,
    onDeepLinkConsumed: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val snackbarHostState = remember { SnackbarHostState() }

    val viewModel: MainViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                MainViewModel(
                    repository = MapRepository(db),
                    locationService = LocationService(app),
                    currentUserId = currentUserId,
                    initialDisplayName = authDisplayName,
                    initialEmail = authEmail,
                    initialPhotoUrl = authPhotoUrl
                )
            }
        }
    )

    var currentTab by remember { mutableStateOf(AppTab.HOME) }
    var secondaryScreen by remember { mutableStateOf(SecondaryScreen.NONE) }

    LaunchedEffect(Unit) {
        viewModel.snackbarMessage.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    LaunchedEffect(deepLinkCode) {
        if (!deepLinkCode.isNullOrBlank()) {
            viewModel.setPendingInviteCode(deepLinkCode)
            secondaryScreen = SecondaryScreen.NONE
            currentTab = AppTab.FRIENDS
            onDeepLinkConsumed()
        }
    }

    val performLogout: () -> Unit = {
        signOutUser(credentialManager = credentialManager, scope = scope)
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 840.dp

        val mainContent: @Composable (Modifier) -> Unit = { contentModifier ->
            AnimatedContent(
                targetState = Pair(currentTab, secondaryScreen),
                transitionSpec = {
                    fadeIn(tween(180)) togetherWith fadeOut(tween(140))
                },
                label = "map_screen_transition",
                modifier = contentModifier
            ) { (tab, secondary) ->
                when (secondary) {
                    SecondaryScreen.HISTORY -> HistoryScreen(
                        viewModel = viewModel,
                        onBack = { secondaryScreen = SecondaryScreen.NONE }
                    )
                    SecondaryScreen.SETTINGS -> SettingsScreen(
                        viewModel = viewModel,
                        authEmail = authEmail,
                        onBack = { secondaryScreen = SecondaryScreen.NONE },
                        onLogout = performLogout
                    )
                    SecondaryScreen.HELP -> HelpScreen(
                        onBack = { secondaryScreen = SecondaryScreen.NONE }
                    )
                    SecondaryScreen.ABOUT -> AboutScreen(
                        onBack = { secondaryScreen = SecondaryScreen.NONE }
                    )
                    SecondaryScreen.PRIVACY -> PrivacyPolicyScreen(
                        onBack = { secondaryScreen = SecondaryScreen.NONE }
                    )
                    SecondaryScreen.NONE -> when (tab) {
                        AppTab.HOME -> HomeScreen(
                            viewModel = viewModel,
                            onOpenSharing = { currentTab = AppTab.SHARING }
                        )
                        AppTab.SHARING -> SharingScreen(viewModel = viewModel)
                        AppTab.FRIENDS -> FriendsScreen(
                            viewModel = viewModel,
                            onViewFriendOnMap = { status ->
                                viewModel.focusFriendOnMap(status)
                                currentTab = AppTab.HOME
                            }
                        )
                        AppTab.PROFILE -> ProfileScreen(
                            viewModel = viewModel,
                            authEmail = authEmail,
                            authPhotoUrl = authPhotoUrl,
                            onNavigateSecondary = { dest -> secondaryScreen = dest },
                            onLogout = performLogout
                        )
                    }
                }
            }
        }

        if (useRail) {
            Scaffold(
                snackbarHost = { SnackbarHost(snackbarHostState) },
                contentWindowInsets = WindowInsets.safeDrawing
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    if (secondaryScreen == SecondaryScreen.NONE) {
                        NavigationRail(
                            header = {
                                MapBrandLogo(
                                    size = 38.dp,
                                    modifier = Modifier.padding(vertical = 12.dp)
                                )
                            },
                            containerColor = MaterialTheme.colorScheme.surface
                        ) {
                            AppTab.entries.forEach { tab ->
                                val selected = tab == currentTab
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = { currentTab = tab },
                                    icon = {
                                        Icon(
                                            imageVector = tabIcon(tab, selected),
                                            contentDescription = tab.label
                                        )
                                    },
                                    label = { Text(tab.label) },
                                    colors = NavigationRailItemDefaults.colors(
                                        selectedIconColor = MapBlue,
                                        selectedTextColor = MapBlue,
                                        indicatorColor = MaterialTheme.colorScheme.primaryContainer
                                    ),
                                    modifier = Modifier.testTag("nav_${tab.route}")
                                )
                            }
                        }
                    }
                    mainContent(Modifier.weight(1f))
                }
            }
        } else {
            Scaffold(
                snackbarHost = { SnackbarHost(snackbarHostState) },
                contentWindowInsets = WindowInsets(0, 0, 0, 0),
                bottomBar = {
                    if (secondaryScreen == SecondaryScreen.NONE) {
                        // STRICTLY FOUR bottom navigation options: Home, Sharing, Friends, Profile
                        NavigationBar(
                            containerColor = MaterialTheme.colorScheme.surface,
                            tonalElevation = 2.dp,
                            windowInsets = WindowInsets.navigationBars
                        ) {
                            AppTab.entries.forEach { tab ->
                                val selected = tab == currentTab
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { currentTab = tab },
                                    icon = {
                                        Icon(
                                            imageVector = tabIcon(tab, selected),
                                            contentDescription = tab.label
                                        )
                                    },
                                    label = {
                                        Text(
                                            text = tab.label,
                                            style = MaterialTheme.typography.labelMedium
                                        )
                                    },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = MapBlue,
                                        selectedTextColor = MapBlue,
                                        indicatorColor = MaterialTheme.colorScheme.primaryContainer
                                    ),
                                    modifier = Modifier.testTag("nav_${tab.route}")
                                )
                            }
                        }
                    }
                }
            ) { innerPadding ->
                mainContent(
                    Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                )
            }
        }
    }
}

private fun tabIcon(tab: AppTab, selected: Boolean): ImageVector = when (tab) {
    AppTab.HOME -> if (selected) Icons.Rounded.Map else Icons.Outlined.Map
    AppTab.SHARING -> if (selected) Icons.Rounded.ShareLocation else Icons.Outlined.ShareLocation
    AppTab.FRIENDS -> if (selected) Icons.Rounded.People else Icons.Outlined.PeopleOutline
    AppTab.PROFILE -> if (selected) Icons.Rounded.Person else Icons.Outlined.PersonOutline
}
