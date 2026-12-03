package com.anikuro.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.fragment.app.FragmentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.browser.customtabs.CustomTabsIntent
import androidx.core.content.ContextCompat
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.Coil
import coil.ImageLoader
import coil.decode.GifDecoder
import coil.decode.ImageDecoderDecoder
import com.anikuro.app.data.local.AiringNotificationScheduler
import com.anikuro.app.data.local.AppLockHelper
import com.anikuro.app.data.local.AppReleaseInfo
import com.anikuro.app.data.local.AppUpdater
import com.anikuro.app.ui.modals.AiSuggestionsSheet
import com.anikuro.app.ui.modals.MediaDetailSheet
import com.anikuro.app.ui.modals.SettingsSheet
import com.anikuro.app.ui.modals.UpdateAvailableDialog
import com.anikuro.app.ui.modals.UserProfileSheet
import com.anikuro.app.ui.screens.*
import com.anikuro.app.ui.state.AniKuroViewModel
import com.anikuro.app.ui.theme.AniKuroTheme

private enum class MainTab(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    DISCOVER("Discover", Icons.Rounded.Explore, Icons.Outlined.Explore),
    MY_LIST("My List", Icons.Rounded.VideoLibrary, Icons.Outlined.VideoLibrary),
    CALENDAR("Schedule", Icons.Rounded.CalendarMonth, Icons.Outlined.CalendarMonth),
    FEED("Feed", Icons.Rounded.DynamicFeed, Icons.Outlined.DynamicFeed),
    PROFILE("Profile", Icons.Rounded.Person, Icons.Outlined.Person)
}

class MainActivity : FragmentActivity() {
    private val viewModel: AniKuroViewModel by viewModels()
    private val requestNotificationPermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            AiringNotificationScheduler.rescheduleFromCache(this)
            AiringNotificationScheduler.ensureBackgroundWorker(this)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        Coil.setImageLoader(
            ImageLoader.Builder(this)
                .components {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                        add(ImageDecoderDecoder.Factory())
                    } else {
                        add(GifDecoder.Factory())
                    }
                }
                .crossfade(true)
                .build()
        )
        AiringNotificationScheduler.ensureChannel(this)
        AiringNotificationScheduler.rescheduleFromCache(this)
        AiringNotificationScheduler.ensureBackgroundWorker(this)
        requestNotificationPermissionOnFirstOpen()
        handleOAuthIntent(intent)

        setContent {
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()
            val snackbarHostState = remember { SnackbarHostState() }
            var currentTab by remember { mutableStateOf(MainTab.DISCOVER) }
            var showSettings by remember { mutableStateOf(false) }
            var showAiSuggestions by remember { mutableStateOf(false) }
            var pendingUpdate by remember { mutableStateOf<AppReleaseInfo?>(null) }
            var isUnlocked by remember { mutableStateOf(!uiState.settings.appLockEnabled) }
            var lockError by remember { mutableStateOf<String?>(null) }

            LaunchedEffect(Unit) {
                if (uiState.settings.appLockEnabled && !isUnlocked) {
                    AppLockHelper.authenticate(
                        activity = this@MainActivity,
                        onSuccess = {
                            isUnlocked = true
                            lockError = null
                        },
                        onError = { err ->
                            lockError = err
                        }
                    )
                }
            }

            LaunchedEffect(Unit) {
                try {
                    val release = AppUpdater.checkForUpdates(this@MainActivity)
                    if (release.isUpdateAvailable) {
                        pendingUpdate = release
                    }
                } catch (_: Exception) {
                }
            }

            LaunchedEffect(Unit) {
                viewModel.messages.collect { msg ->
                    snackbarHostState.showSnackbar(msg)
                }
            }

            LaunchedEffect(Unit) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    !AiringNotificationScheduler.areNotificationsEnabled(this@MainActivity)
                ) {
                    val res = snackbarHostState.showSnackbar(
                        message = "Notifications are disabled for AniKuro",
                        actionLabel = "Enable",
                        duration = SnackbarDuration.Long
                    )
                    if (res == SnackbarResult.ActionPerformed) {
                        val settingsIntent = Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                            putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, packageName)
                        }
                        startActivity(settingsIntent)
                    }
                }
            }

            AniKuroTheme(
                themeMode = uiState.settings.themeMode,
                themeStyle = uiState.settings.themeStyle,
                pureBlackDarkMode = uiState.settings.pureBlackDarkMode
            ) {
                if (uiState.settings.appLockEnabled && !isUnlocked) {
                    Surface(
                        color = MaterialTheme.colorScheme.background,
                        modifier = Modifier.fillMaxSize()
                    ) {
                        Column(
                            horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(32.dp)
                        ) {
                            Surface(
                                color = MaterialTheme.colorScheme.primaryContainer,
                                shape = androidx.compose.foundation.shape.CircleShape,
                                modifier = Modifier.size(72.dp)
                            ) {
                                Box(contentAlignment = androidx.compose.ui.Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Rounded.Fingerprint,
                                        contentDescription = "Locked",
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.size(38.dp)
                                    )
                                }
                            }
                            Spacer(Modifier.height(20.dp))
                            Text(
                                text = "AniKuro is Locked",
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = lockError ?: "Unlock with your fingerprint or device password",
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (lockError != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center
                            )
                            Spacer(Modifier.height(24.dp))
                            Button(
                                onClick = {
                                    lockError = null
                                    AppLockHelper.authenticate(
                                        activity = this@MainActivity,
                                        onSuccess = {
                                            isUnlocked = true
                                            lockError = null
                                        },
                                        onError = { err ->
                                            lockError = err
                                        }
                                    )
                                }
                            ) {
                                Icon(Icons.Rounded.LockOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Unlock")
                            }
                        }
                    }
                } else {
                Scaffold(
                    containerColor = MaterialTheme.colorScheme.background,
                    snackbarHost = { SnackbarHost(snackbarHostState) },
                    topBar = {
                        AniKuroTopBar()
                    },
                    bottomBar = {
                        NavigationBar(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                        ) {
                            MainTab.entries.forEach { tab ->
                                val selected = currentTab == tab
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { currentTab = tab },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                            contentDescription = tab.label
                                        )
                                    },
                                    label = {
                                        Text(
                                            text = tab.label,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                            maxLines = 1
                                        )
                                    }
                                )
                            }
                        }
                    }
                ) { innerPadding ->
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                    ) {
                        Crossfade(targetState = currentTab, label = "tab_crossfade") { tab ->
                            when (tab) {
                                MainTab.DISCOVER -> DiscoverScreen(
                                    uiState = uiState,
                                    onUpdateFilters = viewModel::updateFilters,
                                    onResetFilters = viewModel::resetFilters,
                                    onRefresh = viewModel::refreshDiscover,
                                    onLoadMore = { viewModel.loadDiscover(reset = false) },
                                    onOpenMedia = viewModel::openMediaDetail,
                                    onOpenUser = { user -> viewModel.openUserProfile(userId = user.id) },
                                    onOpenAi = { showAiSuggestions = true }
                                )
                                MainTab.MY_LIST -> MyListScreen(
                                    uiState = uiState,
                                    onSelectType = viewModel::setMyListType,
                                    onSelectStatus = viewModel::setMyListStatusFilter,
                                    onQueryChange = viewModel::setMyListQuery,
                                    onSync = viewModel::syncWithAniList,
                                    onSignInClick = ::launchAniListOAuth,
                                    onIncrementProgress = viewModel::incrementProgress,
                                    onOpenMedia = viewModel::openMediaDetail
                                )
                                MainTab.CALENDAR -> CalendarScreen(
                                    uiState = uiState,
                                    onRefresh = viewModel::loadCalendar,
                                    onOpenMedia = viewModel::openMediaDetail
                                )
                                MainTab.FEED -> FeedScreen(
                                    uiState = uiState,
                                    onToggleFollowing = viewModel::setFeedFollowingOnly,
                                    onRefresh = viewModel::loadFeed,
                                    onToggleLike = viewModel::toggleLikeActivity,
                                    onOpenComments = viewModel::openActivityComments,
                                    onCloseComments = viewModel::closeActivityComments,
                                    onPostReply = viewModel::postActivityReply,
                                    onCreatePost = viewModel::createFeedPost,
                                    onOpenMedia = viewModel::openMediaDetail,
                                    onOpenUser = { id, name -> viewModel.openUserProfile(userId = id, userName = name) },
                                    onRequireLogin = ::launchAniListOAuth
                                )
                                MainTab.PROFILE -> ProfileScreen(
                                    uiState = uiState,
                                    onSignInClick = ::launchAniListOAuth,
                                    onSignOutClick = viewModel::logout,
                                    onSyncClick = viewModel::syncWithAniList,
                                    onOpenSettings = { showSettings = true },
                                    onOpenMedia = viewModel::openMediaDetail
                                )
                            }
                        }
                    }

                    val selectedMedia = uiState.selectedMedia
                    if (selectedMedia != null) {
                        MediaDetailSheet(
                            media = selectedMedia,
                            detail = uiState.mediaDetail,
                            isLoading = uiState.isDetailLoading,
                            userEntry = uiState.allEntriesMap[selectedMedia.id],
                            isLoggedIn = !uiState.token.isNullOrBlank(),
                            canGoBack = uiState.mediaHistory.isNotEmpty(),
                            onBack = viewModel::navigateBackMediaDetail,
                            onDismiss = viewModel::closeMediaDetail,
                            onOpenMedia = viewModel::openMediaDetail,
                            onSaveEntry = { status, progress, score, notes ->
                                viewModel.saveMediaEntry(selectedMedia, status, progress, score, notes)
                            },
                            onDeleteEntry = viewModel::deleteMediaEntry,
                            onToggleFavourite = { viewModel.toggleMediaFavourite(selectedMedia) },
                            onFilterBy = { nextFilters ->
                                viewModel.closeMediaDetail()
                                viewModel.updateFilters({ nextFilters }, false)
                                currentTab = MainTab.DISCOVER
                            },
                            onSubmitReview = { summary, body, score, isPrivate, onComplete ->
                                viewModel.submitReview(selectedMedia.id, summary, body, score, isPrivate, onComplete)
                            },
                            onRequireLogin = ::launchAniListOAuth
                        )
                    }

                    if (uiState.viewedUser != null || uiState.isViewedUserLoading) {
                        UserProfileSheet(
                            user = uiState.viewedUser,
                            isLoading = uiState.isViewedUserLoading,
                            onDismiss = viewModel::closeUserProfile,
                            onOpenMedia = { media ->
                                viewModel.closeUserProfile()
                                viewModel.openMediaDetail(media)
                            }
                        )
                    }

                    if (showSettings) {
                        SettingsSheet(
                            settings = uiState.settings,
                            onUpdateSettings = viewModel::updateSettings,
                            onDismiss = { showSettings = false }
                        )
                    }

                    if (showAiSuggestions) {
                        AiSuggestionsSheet(
                            uiState = uiState,
                            onSelectMood = { mood -> viewModel.loadAiSuggestions(mood = mood) },
                            onAskPrompt = { prompt -> viewModel.loadAiSuggestions(customPrompt = prompt) },
                            onOpenMedia = { media ->
                                showAiSuggestions = false
                                viewModel.openMediaDetail(media)
                            },
                            onDismiss = { showAiSuggestions = false }
                        )
                    }

                    pendingUpdate?.let { rel ->
                        UpdateAvailableDialog(
                            release = rel,
                            onDismiss = { pendingUpdate = null }
                        )
                    }
                }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        AiringNotificationScheduler.checkAndNotifyDueEpisodes(this)
        viewModel.autoSyncIfNeeded()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleOAuthIntent(intent)
    }

    private fun requestNotificationPermissionOnFirstOpen() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val prefs = getSharedPreferences("anikuro_notif_prefs", MODE_PRIVATE)
            val alreadyPrompted = prefs.getBoolean("asked_notif_permission", false)
            val granted = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted && !alreadyPrompted) {
                prefs.edit().putBoolean("asked_notif_permission", true).apply()
                requestNotificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    private fun handleOAuthIntent(intent: Intent?) {
        val data = intent?.data ?: return
        if (data.scheme == "anikuro") {
            viewModel.handleOAuthRedirect(data.toString())
        }
    }

    private fun launchAniListOAuth() {
        val customTabs = CustomTabsIntent.Builder()
            .setShowTitle(true)
            .build()
        customTabs.launchUrl(this, Uri.parse(AniKuroViewModel.ANILIST_OAUTH_URL))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AniKuroTopBar() {
    TopAppBar(
        title = {
            Text(
                text = "AniKuro",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.primary
            )
        },
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.background
        )
    )
}
