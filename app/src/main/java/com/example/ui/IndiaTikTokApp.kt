package com.example.ui

import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.TextButton
import androidx.compose.ui.window.DialogProperties
import com.example.ui.devpanel.DevControlPanelScreen
import com.example.ui.util.AppUpdateAndRoleHelper
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.toMutableStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.R
import com.example.auth.attemptAutoSignIn
import com.example.auth.signOutUser
import com.example.data.IndiaTikTokRepository
import com.example.data.PreferencesManager
import com.example.data.SeedCatalog
import com.example.ui.components.AppBottomNavigation
import com.example.ui.components.AppTopBar
import com.example.ui.components.AuthenticationScreen
import com.example.ui.components.IndiaTikTokLogo
import com.example.ui.components.IndiaTikTokLogoHeader
import com.example.ui.components.IndiaTikTokLogoSize
import com.example.ui.components.IndiaTikTokSplashScreen
import com.example.ui.navigation.AppRoute
import com.example.ui.navigation.NavDestinationState
import com.example.ui.navigation.RouteCategory
import com.example.ui.screens.AdvertiseIntroScreen
import com.example.ui.screens.AdvertiserDashboardScreen
import com.example.ui.screens.CampaignAnalyticsScreen
import com.example.ui.screens.CreatorDirectoryScreen
import com.example.ui.screens.CreatorStudioScreen
import com.example.ui.screens.DocumentationScreen
import com.example.ui.screens.DownloadGuideScreen
import com.example.ui.screens.ExploreScreen
import com.example.ui.screens.HashtagDirectoryScreen
import com.example.ui.screens.HelpScreen
import com.example.ui.screens.LegalDocScreen
import com.example.ui.screens.MusicLibraryScreen
import com.example.ui.screens.NewCampaignScreen
import com.example.ui.screens.NotificationsScreen
import com.example.ui.screens.OwnerControlScreen
import com.example.ui.screens.ProfileScreen
import com.example.ui.screens.SearchScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SetupProfileScreen
import com.example.ui.screens.StudioMonetizationScreen
import com.example.ui.screens.UploadVideoScreen
import com.example.ui.screens.VerticalFeedScreen
import com.example.ui.screens.WatchVideoScreen
import com.example.ui.theme.CrimsonPrimary
import com.example.ui.theme.NoirBackground
import com.example.ui.theme.NoirBorder
import com.example.ui.theme.NoirSurface
import com.example.ui.theme.NoirSurfaceElevated
import com.example.ui.theme.NoirTextPrimary
import com.example.ui.theme.NoirTextSecondary
import com.example.ui.theme.SuccessGreen
import com.example.ui.theme.WarningAmber
import com.example.ui.viewmodel.AppViewModel
import com.example.ui.viewmodel.UploadState
import com.example.ui.viewmodel.canNavigateHomeAfterUpload
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

@Composable
fun IndiaTikTokApp(
    pendingVideoId: String? = null,
    onDeepLinkConsumed: () -> Unit = {},
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }
    var ownerLoginMode by remember { mutableStateOf(false) }
    var pendingOwnerRedirect by remember { mutableStateOf(false) }
    var showSplash by remember { mutableStateOf(pendingVideoId.isNullOrBlank()) }
    var activeUploadLock by remember { mutableStateOf(false) }
    var pendingAuthSyncAfterUpload by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            val signedInUser = auth.currentUser
            if (activeUploadLock && (signedInUser == null || signedInUser.uid != currentUser?.uid)) {
                // Do NOT tear down AuthenticatedShell/UploadVideoScreen mid-upload; defer swap
                // so Step 1 / the red error box stays visible instead of resetting to Home.
                pendingAuthSyncAfterUpload = true
                return@AuthStateListener
            }
            pendingAuthSyncAfterUpload = false
            currentUser = signedInUser
            if (signedInUser != null) {
                val isOwner = signedInUser.email.equals(SeedCatalog.OWNER_EMAIL, ignoreCase = true) &&
                    signedInUser.isEmailVerified
                if (!isOwner) {
                    ownerLoginMode = false
                    pendingOwnerRedirect = false
                }
            }
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    LaunchedEffect(activeUploadLock, pendingAuthSyncAfterUpload) {
        if (!activeUploadLock && pendingAuthSyncAfterUpload) {
            pendingAuthSyncAfterUpload = false
            currentUser = Firebase.auth.currentUser
        }
    }

    LaunchedEffect(showSplash) {
        if (!showSplash && currentUser == null) {
            attemptAutoSignIn(
                context = context,
                credentialManager = credentialManager,
                onAuthSuccess = { currentUser = Firebase.auth.currentUser },
                onUnauthenticated = {},
                scope = scope,
            )
        }
    }

    if (showSplash) {
        IndiaTikTokSplashScreen(onFinished = { showSplash = false })
        return
    }

    val user = currentUser
    if (user == null) {
        AuthenticationScreen(
            ownerMode = ownerLoginMode,
            pendingVideoId = pendingVideoId,
            onToggleOwnerMode = { ownerLoginMode = it },
            onAuthSuccess = {
                val signedIn = Firebase.auth.currentUser
                if (signedIn != null) {
                    val isOwner = signedIn.email.equals(SeedCatalog.OWNER_EMAIL, ignoreCase = true) &&
                        signedIn.isEmailVerified
                    if (!isOwner) {
                        ownerLoginMode = false
                        pendingOwnerRedirect = false
                    }
                    currentUser = signedIn
                }
            },
            onAuthSuccessUser = { signedIn ->
                val isOwner = signedIn.email.equals(SeedCatalog.OWNER_EMAIL, ignoreCase = true) &&
                    signedIn.isEmailVerified
                if (!isOwner) {
                    ownerLoginMode = false
                    pendingOwnerRedirect = false
                }
                currentUser = signedIn
            },
        )
    } else {
        val uid = user.uid
        val isVerifiedOwner = user.email.equals(SeedCatalog.OWNER_EMAIL, ignoreCase = true) && user.isEmailVerified
        key(uid) {
            val vm: AppViewModel = viewModel(
                key = uid,
                factory = viewModelFactory {
                    initializer {
                        val app = checkNotNull(this[APPLICATION_KEY])
                        val db = FirebaseFirestore.getInstance(app.getString(R.string.firestore_database_id))
                        AppViewModel(
                            repository = IndiaTikTokRepository(db),
                            preferences = PreferencesManager(app),
                            currentUserId = uid,
                            currentUserEmail = user.email.orEmpty(),
                            currentUserDisplayName = user.displayName.orEmpty().ifBlank { "Creator" },
                            isVerifiedOwner = isVerifiedOwner,
                        )
                    }
                },
            )
            AuthenticatedShell(
                vm = vm,
                initialRoute = when {
                    !pendingVideoId.isNullOrBlank() -> AppRoute.WATCH
                    (ownerLoginMode || pendingOwnerRedirect) && isVerifiedOwner -> AppRoute.OWNER
                    else -> AppRoute.HOME
                },
                initialParam = pendingVideoId.orEmpty(),
                pendingVideoId = pendingVideoId,
                onDeepLinkConsumed = onDeepLinkConsumed,
                onOwnerLoginAttempt = {
                    val fresh = Firebase.auth.currentUser
                    val freshIsOwner = fresh?.email.equals(SeedCatalog.OWNER_EMAIL, ignoreCase = true) && fresh?.isEmailVerified == true
                    if (freshIsOwner) {
                        ownerLoginMode = true
                        pendingOwnerRedirect = true
                        currentUser = fresh
                    } else {
                        ownerLoginMode = false
                        pendingOwnerRedirect = false
                    }
                    freshIsOwner
                },
                onOwnerRedirectConsumed = { pendingOwnerRedirect = false },
                authLostDuringUpload = activeUploadLock && pendingAuthSyncAfterUpload,
                onUploadLockChanged = { locked -> activeUploadLock = locked },
                onSignOut = {
                    activeUploadLock = false
                    pendingAuthSyncAfterUpload = false
                    ownerLoginMode = false
                    pendingOwnerRedirect = false
                    onDeepLinkConsumed()
                    signOutUser(credentialManager, scope) { currentUser = null }
                },
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AuthenticatedShell(
    vm: AppViewModel,
    initialRoute: AppRoute,
    initialParam: String = "",
    pendingVideoId: String? = null,
    onDeepLinkConsumed: () -> Unit = {},
    onOwnerLoginAttempt: () -> Boolean = { false },
    onOwnerRedirectConsumed: () -> Unit = {},
    authLostDuringUpload: Boolean = false,
    onUploadLockChanged: (Boolean) -> Unit = {},
    onSignOut: () -> Unit,
) {
    val backStack = rememberSaveable(
        saver = listSaver(
            save = { list -> list.flatMap { listOf(it.route.name, it.param) } },
            restore = { saved ->
                val restored = saved.chunked(2).mapNotNull { pair ->
                    val routeName = pair.getOrNull(0) ?: return@mapNotNull null
                    val route = AppRoute.entries.firstOrNull { it.name == routeName } ?: return@mapNotNull null
                    NavDestinationState(route, pair.getOrNull(1).orEmpty())
                }
                (if (restored.isNotEmpty()) restored else listOf(NavDestinationState(initialRoute, initialParam)))
                    .toMutableStateList()
            },
        )
    ) {
        mutableStateListOf(NavDestinationState(initialRoute, initialParam))
    }
    val current = backStack.last()
    var showDirectorySheet by remember { mutableStateOf(false) }
    var showMusicLibrary by remember { mutableStateOf(false) }
    var showDeveloperPanel by remember { mutableStateOf(false) }
    var musicLibraryQuery by remember { mutableStateOf("") }
    val appContext = LocalContext.current
    val appUpdateConfig by vm.appUpdateConfig.collectAsState()
    val ownerControlConfig by vm.ownerControlConfig.collectAsState()
    val optionalUpdateDismissed by vm.optionalUpdateDismissedThisSession.collectAsState()
    val isPermittedDeveloper by vm.isPermittedDeveloper.collectAsState()

    val (currentVersionCode, currentVersionName) = remember(appContext) {
        runCatching {
            val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                appContext.packageManager.getPackageInfo(
                    appContext.packageName,
                    PackageManager.PackageInfoFlags.of(0),
                )
            } else {
                @Suppress("DEPRECATION")
                appContext.packageManager.getPackageInfo(appContext.packageName, 0)
            }
            val code = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) info.longVersionCode
            else {
                @Suppress("DEPRECATION")
                info.versionCode.toLong()
            }
            code to (info.versionName.orEmpty().ifBlank { "1.0.0" })
        }.getOrDefault(1L to "1.0.0")
    }

    LaunchedEffect(isPermittedDeveloper) {
        if (!isPermittedDeveloper && !vm.isVerifiedOwner && showDeveloperPanel) {
            showDeveloperPanel = false
        }
    }

    val uploadState by vm.uploadState.collectAsState()

    // Keep auth-swap protection active while any background upload runs, regardless of current screen.
    LaunchedEffect(uploadState) {
        onUploadLockChanged(uploadState is UploadState.Uploading)
    }
    DisposableEffect(Unit) {
        onDispose { onUploadLockChanged(false) }
    }

    LaunchedEffect(authLostDuringUpload) {
        if (authLostDuringUpload) {
            vm.reportAuthLostDuringUpload()
        }
    }

    LaunchedEffect(initialRoute) {
        if (initialRoute == AppRoute.OWNER) {
            onOwnerRedirectConsumed()
        }
    }

    LaunchedEffect(pendingVideoId) {
        if (!pendingVideoId.isNullOrBlank()) {
            val top = backStack.lastOrNull()
            if (top?.route != AppRoute.WATCH || top.param != pendingVideoId) {
                backStack.add(NavDestinationState(AppRoute.WATCH, pendingVideoId))
            }
            onDeepLinkConsumed()
        }
    }

    val toast by vm.toastMessage.collectAsState()
    val notifications by vm.notifications.collectAsState()
    val paginatedSlice by vm.paginatedFeedSlice.collectAsState()
    val isFeedLoading by vm.isFeedLoading.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(toast) {
        toast?.let {
            snackbarHostState.showSnackbar(it)
            vm.consumeToast()
        }
    }

    LaunchedEffect(uploadState, current.route) {
        val st = uploadState
        if (st is UploadState.Success && st.storageSynced && !st.copyrightFlagged && current.route != AppRoute.UPLOAD) {
            delay(4000L)
            if (vm.uploadState.value == st) {
                vm.resetUploadState()
            }
        }
    }

    fun navigate(route: AppRoute, param: String = "") {
        showDirectorySheet = false
        showMusicLibrary = false
        if (route.category == RouteCategory.OWNER && !vm.isVerifiedOwner) {
            vm.showFeedbackMessage("Access denied: Owner authentication required.")
            return
        }
        if (current.route == route && current.param == param) return
        if (route == AppRoute.HOME) {
            backStack.clear()
            backStack.add(NavDestinationState(AppRoute.HOME))
        } else {
            backStack.add(NavDestinationState(route, param))
        }
    }

    fun popBack() {
        if (showMusicLibrary) {
            showMusicLibrary = false
            return
        }
        if (backStack.size > 1) backStack.removeAt(backStack.lastIndex)
    }

    BackHandler(enabled = showMusicLibrary || backStack.size > 1) { popBack() }

    val isFullScreenFeed = current.route == AppRoute.HOME || current.route == AppRoute.WATCH
    val isAuthSubRoute = current.route in setOf(AppRoute.LOGIN, AppRoute.SIGNUP, AppRoute.OWNER_LOGIN)

    BoxWithConstraints(modifier = Modifier.fillMaxSize().background(NoirBackground)) {
        val useRail = maxWidth >= 600.dp

        Row(modifier = Modifier.fillMaxSize()) {
            if (useRail && !isAuthSubRoute) {
                NavigationRail(
                    containerColor = NoirSurface,
                    contentColor = NoirTextPrimary,
                    header = {
                        IndiaTikTokLogo(
                            size = IndiaTikTokLogoSize.SMALL,
                            showBorder = true,
                            modifier = Modifier.padding(vertical = 8.dp),
                            testTag = "rail_logo",
                        )
                    },
                ) {
                    val railItems = buildList {
                        add(Triple(AppRoute.HOME, "Home", Icons.Filled.Home))
                        add(Triple(AppRoute.EXPLORE, "Explore", Icons.Filled.Explore))
                        add(Triple(AppRoute.UPLOAD, "Create", Icons.Filled.AddCircle))
                        add(Triple(AppRoute.NOTIFICATIONS, "Alerts", Icons.Filled.Notifications))
                        add(Triple(AppRoute.PROFILE, "Profile", Icons.Filled.Person))
                        if (vm.isVerifiedOwner) {
                            add(Triple(AppRoute.OWNER, "Owner", Icons.Filled.AdminPanelSettings))
                        }
                    }
                    railItems.forEach { (route, label, icon) ->
                        NavigationRailItem(
                            selected = current.route == route,
                            onClick = { navigate(route) },
                            icon = { Icon(icon, contentDescription = label) },
                            label = { Text(label) },
                            colors = NavigationRailItemDefaults.colors(
                                selectedIconColor = CrimsonPrimary,
                                selectedTextColor = CrimsonPrimary,
                                indicatorColor = NoirSurfaceElevated,
                                unselectedIconColor = NoirTextSecondary,
                                unselectedTextColor = NoirTextSecondary,
                            ),
                        )
                    }
                }
            }

            Scaffold(
                containerColor = NoirBackground,
                snackbarHost = {
                    SnackbarHost(snackbarHostState) { data ->
                        Snackbar(snackbarData = data, containerColor = NoirSurfaceElevated, contentColor = NoirTextPrimary, actionColor = CrimsonPrimary)
                    }
                },
                bottomBar = {
                    if (!useRail && !isAuthSubRoute) {
                        AppBottomNavigation(
                            currentRoute = current.route,
                            unreadCount = notifications.count { !it.read },
                            onNavigate = { navigate(it) },
                        )
                    }
                },
                modifier = Modifier.weight(1f),
            ) { innerPadding ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(if (isFullScreenFeed) PaddingValues(bottom = innerPadding.calculateBottomPadding()) else innerPadding)
                        .imePadding(),
                ) {
                    Column(modifier = Modifier.fillMaxSize()) {
                        if (!isFullScreenFeed && !isAuthSubRoute && !showMusicLibrary) {
                            AppTopBar(
                                title = current.route.title,
                                showBack = backStack.size > 1,
                                onBack = { popBack() },
                                onSearchClick = { navigate(AppRoute.SEARCH) },
                                onMenuClick = { showDirectorySheet = true },
                                onOwnerClick = { navigate(if (vm.isVerifiedOwner) AppRoute.OWNER else AppRoute.OWNER_LOGIN) },
                                showOwnerBadge = vm.isVerifiedOwner,
                            )
                        }

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth(),
                            contentAlignment = Alignment.TopCenter,
                        ) {
                            if (showDeveloperPanel && isPermittedDeveloper) {
                                DevControlPanelScreen(
                                    vm = vm,
                                    onNavigate = ::navigate,
                                    onClose = { showDeveloperPanel = false },
                                )
                            } else if (showMusicLibrary) {
                                MusicLibraryScreen(
                                    vm = vm,
                                    initialQuery = musicLibraryQuery,
                                    onBack = { showMusicLibrary = false },
                                    onUseTrack = { track ->
                                        vm.selectMusicForUpload(track)
                                        showMusicLibrary = false
                                        navigate(AppRoute.UPLOAD)
                                    },
                                    onOpenOwnerMusic = if (vm.isVerifiedOwner) {
                                        {
                                            showMusicLibrary = false
                                            navigate(AppRoute.OWNER)
                                        }
                                    } else null,
                                )
                            } else when (current.route) {
                                AppRoute.HOME -> VerticalFeedScreen(
                                    vm = vm,
                                    videos = paginatedSlice.items,
                                    onNavigate = ::navigate,
                                    hasMorePages = paginatedSlice.hasMore,
                                    isLoading = isFeedLoading,
                                    onLoadMore = { vm.loadNextFeedPage() },
                                )
                                AppRoute.EXPLORE -> ExploreScreen(vm, ::navigate)
                                AppRoute.SEARCH -> SearchScreen(
                                    vm = vm,
                                    onNavigate = ::navigate,
                                    onOpenMusicLibrary = { q ->
                                        musicLibraryQuery = q
                                        showMusicLibrary = true
                                    },
                                )
                                AppRoute.TRENDING -> ExploreScreen(vm, ::navigate, trendingOnly = true)
                                AppRoute.FITNESS -> ExploreScreen(vm, ::navigate, filterCategory = "Fitness")
                                AppRoute.WATCH -> WatchVideoScreen(vm, current.param, ::navigate)
                                AppRoute.PROFILE -> ProfileScreen(
                                    vm = vm,
                                    onNavigate = ::navigate,
                                    onOpenDevPanel = if (isPermittedDeveloper) { { showDeveloperPanel = true } } else null,
                                    onSignOut = onSignOut,
                                )
                                AppRoute.UPLOAD -> UploadVideoScreen(
                                    vm = vm,
                                    onUploadLockChanged = onUploadLockChanged,
                                    onBackgroundUploadStarted = { navigate(AppRoute.HOME) },
                                    onDone = {
                                        if (canNavigateHomeAfterUpload(vm.uploadState.value, vm.uploadStepLog.value)) {
                                            vm.resetUploadState()
                                            navigate(AppRoute.HOME)
                                        }
                                    },
                                )
                                AppRoute.NOTIFICATIONS -> NotificationsScreen(vm)
                                AppRoute.SETTINGS -> SettingsScreen(vm, ::navigate, onSignOut)
                                AppRoute.SETUP -> SetupProfileScreen(vm) { navigate(AppRoute.PROFILE) }
                                AppRoute.HASHTAGS -> HashtagDirectoryScreen(vm, "", ::navigate)
                                AppRoute.HASHTAG_DETAIL -> HashtagDirectoryScreen(vm, current.param, ::navigate)
                                AppRoute.CREATORS -> CreatorDirectoryScreen(vm, "", false, ::navigate)
                                AppRoute.CREATOR_PROFILE -> CreatorDirectoryScreen(vm, current.param, false, ::navigate)
                                AppRoute.CREATOR_CONNECTIONS -> CreatorDirectoryScreen(vm, current.param, true, ::navigate)
                                AppRoute.STUDIO -> CreatorStudioScreen(vm, ::navigate)
                                AppRoute.STUDIO_MONETIZATION -> StudioMonetizationScreen(vm)
                                AppRoute.ADVERTISE -> AdvertiseIntroScreen(::navigate)
                                AppRoute.ADVERTISER_DASHBOARD -> AdvertiserDashboardScreen(vm, ::navigate)
                                AppRoute.ADVERTISER_NEW_CAMPAIGN -> NewCampaignScreen(vm) { navigate(AppRoute.ADVERTISER_DASHBOARD) }
                                AppRoute.ADVERTISER_CAMPAIGN_ANALYTICS -> CampaignAnalyticsScreen(vm, current.param)
                                AppRoute.OWNER,
                                AppRoute.OWNER_ADS,
                                AppRoute.OWNER_VIDEOS,
                                AppRoute.OWNER_LANGUAGES,
                                AppRoute.OWNER_FEATURES,
                                AppRoute.OWNER_RELEASES,
                                AppRoute.OWNER_MONETIZATION,
                                AppRoute.OWNER_UPDATES,
                                AppRoute.OWNER_MAINTENANCE,
                                -> OwnerControlScreen(vm, current.route, ::navigate, onSignOut = onSignOut)
                                AppRoute.DOWNLOAD -> DownloadGuideScreen(vm, false, ::navigate)
                                AppRoute.DOWNLOAD_GO -> DownloadGuideScreen(vm, true, ::navigate)
                                AppRoute.HELP -> HelpScreen(vm, ::navigate)
                                AppRoute.PRIVACY -> LegalDocScreen(true, ::navigate)
                                AppRoute.TERMS -> LegalDocScreen(false, ::navigate)
                                AppRoute.DOCUMENTATION -> DocumentationScreen(::navigate)
                                AppRoute.LOGIN, AppRoute.SIGNUP -> AuthenticationScreen(
                                    ownerMode = false,
                                    onToggleOwnerMode = { navigate(AppRoute.OWNER_LOGIN) },
                                    onAuthSuccess = { navigate(AppRoute.HOME) },
                                )
                                AppRoute.OWNER_LOGIN -> AuthenticationScreen(
                                    ownerMode = true,
                                    onToggleOwnerMode = { navigate(AppRoute.LOGIN) },
                                    onAuthSuccess = {
                                        val isOwnerNow = onOwnerLoginAttempt()
                                        if (isOwnerNow && vm.isVerifiedOwner) {
                                            navigate(AppRoute.OWNER)
                                        } else {
                                            navigate(AppRoute.HOME)
                                        }
                                    },
                                )
                            }
                        }
                    }

                    if (isFullScreenFeed) {
                        AppTopBar(
                            title = "KABRAZO",
                            showBack = current.route == AppRoute.WATCH,
                            onBack = { popBack() },
                            onSearchClick = { navigate(AppRoute.SEARCH) },
                            onMenuClick = { showDirectorySheet = true },
                            onOwnerClick = { navigate(if (vm.isVerifiedOwner) AppRoute.OWNER else AppRoute.OWNER_LOGIN) },
                            showOwnerBadge = vm.isVerifiedOwner,
                            transparentOverlay = true,
                        )
                    }

                    if (!isAuthSubRoute && current.route != AppRoute.UPLOAD && uploadState !is UploadState.Idle) {
                        BackgroundUploadPill(
                            uploadState = uploadState,
                            onRetry = { vm.retryLastUpload() },
                            onDismiss = { vm.resetUploadState() },
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .then(if (isFullScreenFeed) Modifier.statusBarsPadding() else Modifier)
                                .padding(top = if (isFullScreenFeed) 64.dp else 62.dp, end = 12.dp),
                        )
                    }
                }
            }
        }
    }

    if (showDirectorySheet) {
        ModalBottomSheet(
            onDismissRequest = { showDirectorySheet = false },
            containerColor = NoirSurface,
            contentColor = NoirTextPrimary,
        ) {
            Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                val visibleRoutes = remember(vm.isVerifiedOwner) {
                    if (vm.isVerifiedOwner) AppRoute.entries.toList()
                    else AppRoute.entries.filter { it.category != RouteCategory.OWNER }
                }
                IndiaTikTokLogoHeader(
                    title = if (vm.isVerifiedOwner) "All 40 Routes" else "Pages (${visibleRoutes.size})",
                    subtitle = "KABRAZO · Trending Videos · Short Video Platform",
                    logoSize = IndiaTikTokLogoSize.SMALL,
                    modifier = Modifier.padding(bottom = 10.dp),
                )
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().height(420.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(bottom = 24.dp),
                ) {
                    item {
                        Surface(
                            onClick = {
                                showDirectorySheet = false
                                musicLibraryQuery = ""
                                showMusicLibrary = true
                            },
                            color = if (showMusicLibrary) CrimsonPrimary.copy(alpha = 0.2f) else NoirSurfaceElevated,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, CrimsonPrimary),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Icon(Icons.Filled.MusicNote, contentDescription = null, tint = CrimsonPrimary)
                                    Text("Music Library", style = MaterialTheme.typography.titleSmall, color = NoirTextPrimary)
                                }
                                Text("Authorized Songs", style = MaterialTheme.typography.labelSmall, color = CrimsonPrimary)
                            }
                        }
                    }
                    items(visibleRoutes) { route ->
                        Surface(
                            onClick = { navigate(route) },
                            color = if (current.route == route) CrimsonPrimary.copy(alpha = 0.2f) else NoirSurfaceElevated,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, if (current.route == route) CrimsonPrimary else NoirBorder),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(route.title, style = MaterialTheme.typography.titleSmall, color = NoirTextPrimary)
                                Text(route.path, style = MaterialTheme.typography.labelSmall, color = CrimsonPrimary)
                            }
                        }
                    }
                }
            }
        }
    }

    val updateToShow = appUpdateConfig
    if (updateToShow != null && AppUpdateAndRoleHelper.shouldShowUpdateDialog(
            config = updateToShow,
            currentVersionCode = currentVersionCode,
            currentVersionName = currentVersionName,
            optionalDismissedThisSession = optionalUpdateDismissed,
            appUpdatesGloballyEnabled = ownerControlConfig.appUpdatesEnabled,
        )
    ) {
        AlertDialog(
            onDismissRequest = {
                if (!updateToShow.mandatory) vm.dismissOptionalUpdateDialog()
            },
            properties = DialogProperties(
                dismissOnBackPress = !updateToShow.mandatory,
                dismissOnClickOutside = !updateToShow.mandatory,
            ),
            containerColor = NoirSurfaceElevated,
            title = {
                Text(
                    text = if (updateToShow.mandatory) {
                        "Update Required (v${updateToShow.latestVersionName})"
                    } else {
                        "New Update Available (v${updateToShow.latestVersionName})"
                    },
                    color = NoirTextPrimary,
                )
            },
            text = {
                Text(
                    text = updateToShow.updateMessage.ifBlank {
                        if (updateToShow.mandatory) {
                            "A required update is available. Please update KABRAZO to continue."
                        } else {
                            "A new version of KABRAZO is available with improvements and fixes."
                        }
                    },
                    color = NoirTextSecondary,
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val url = AppUpdateAndRoleHelper.resolveDownloadUrl(updateToShow.downloadUrl)
                        runCatching {
                            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            appContext.startActivity(intent)
                        }.onFailure { err ->
                            vm.showFeedbackMessage("Could not open update link: ${err.localizedMessage ?: "No browser app found."}")
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonPrimary),
                ) { Text("Update") }
            },
            dismissButton = if (!updateToShow.mandatory) {
                {
                    TextButton(onClick = { vm.dismissOptionalUpdateDialog() }) {
                        Text("Later", color = NoirTextSecondary)
                    }
                }
            } else null,
        )
    }
}

@Composable
private fun BackgroundUploadPill(
    uploadState: UploadState,
    onRetry: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    when (uploadState) {
        is UploadState.Uploading -> {
            val pct = uploadState.progress?.coerceIn(0f, 1f)
            val pctInt = pct?.let { (it * 100f).toInt() }
            val isCompressing = uploadState.stage.startsWith("Compressing", ignoreCase = true)
            val label = when {
                isCompressing && pctInt != null -> "Compressing… $pctInt%"
                isCompressing -> "Compressing…"
                pctInt != null -> "Uploading… $pctInt%"
                else -> "Uploading…"
            }
            Surface(
                color = NoirSurfaceElevated.copy(alpha = 0.94f),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, WarningAmber.copy(alpha = 0.8f)),
                shadowElevation = 6.dp,
                modifier = modifier
                    .widthIn(min = 160.dp, max = 230.dp)
                    .testTag("background_upload_pill"),
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        CircularProgressIndicator(
                            color = CrimsonPrimary,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = NoirTextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (pct != null) {
                        LinearProgressIndicator(
                            progress = { pct },
                            color = CrimsonPrimary,
                            trackColor = NoirBackground,
                            modifier = Modifier.fillMaxWidth().height(3.dp),
                        )
                    } else {
                        LinearProgressIndicator(
                            color = CrimsonPrimary,
                            trackColor = NoirBackground,
                            modifier = Modifier.fillMaxWidth().height(3.dp),
                        )
                    }
                }
            }
        }
        is UploadState.Success -> {
            val isOk = uploadState.storageSynced && !uploadState.copyrightFlagged
            val accent = if (isOk) SuccessGreen else WarningAmber
            val label = when {
                uploadState.copyrightFlagged -> "Under Review"
                isOk -> "Video uploaded"
                else -> "Saved locally only"
            }
            Surface(
                color = NoirSurfaceElevated.copy(alpha = 0.96f),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, accent),
                shadowElevation = 6.dp,
                modifier = modifier
                    .widthIn(max = 260.dp)
                    .testTag("background_upload_success_pill"),
            ) {
                Row(
                    modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = if (isOk) Icons.Filled.CheckCircle else Icons.Filled.ErrorOutline,
                        contentDescription = label,
                        tint = accent,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = NoirTextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("background_upload_dismiss_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "Dismiss upload status",
                            tint = NoirTextSecondary,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }
        }
        is UploadState.Error -> {
            Surface(
                color = NoirSurfaceElevated.copy(alpha = 0.96f),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, CrimsonPrimary),
                shadowElevation = 6.dp,
                modifier = modifier
                    .widthIn(max = 290.dp)
                    .testTag("background_upload_error_pill"),
            ) {
                Row(
                    modifier = Modifier.padding(start = 12.dp, end = 2.dp, top = 2.dp, bottom = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Filled.ErrorOutline,
                        contentDescription = "Upload failed",
                        tint = CrimsonPrimary,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "Upload failed",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = NoirTextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    TextButton(
                        onClick = onRetry,
                        modifier = Modifier.testTag("background_upload_retry_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Refresh,
                            contentDescription = null,
                            tint = CrimsonPrimary,
                            modifier = Modifier.size(14.dp),
                        )
                        Spacer(Modifier.width(4.dp))
                        Text("Retry", color = CrimsonPrimary, style = MaterialTheme.typography.labelMedium)
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("background_upload_dismiss_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "Dismiss failed upload",
                            tint = NoirTextSecondary,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }
        }
        UploadState.Idle -> Unit
    }
}

