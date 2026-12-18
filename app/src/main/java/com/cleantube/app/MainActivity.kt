package com.cleantube.app

import android.app.PictureInPictureParams
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.Bundle
import android.util.Rational
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DynamicFeed
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.cleantube.app.ui.*
import com.cleantube.app.ui.theme.*
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {
    private val viewModel: CleanTubeViewModel by viewModels()
    private val isInPipState = mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        WindowCompat.setDecorFitsSystemWindows(window, true)
        WindowInsetsControllerCompat(window, window.decorView).apply {
            isAppearanceLightStatusBars = true
            isAppearanceLightNavigationBars = true
        }

        setContent {
            val state by viewModel.uiState.collectAsState()
            CleanTubeTheme(themeMode = state.themeMode) {
                val player by viewModel.playerController.activePlayer.collectAsState()
                val isPlaying by viewModel.playerController.isPlaying.collectAsState()
                val isInPip by isInPipState
                var homeScrollTrigger by remember { mutableIntStateOf(0) }

                LaunchedEffect(state.isFullscreen, state.screen, state.themeMode) {
                    requestedOrientation = if (state.isFullscreen) {
                        ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                    } else {
                        ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                    }
                    val controller = WindowInsetsControllerCompat(window, window.decorView)
                    if (state.isFullscreen) {
                        controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                        controller.hide(WindowInsetsCompat.Type.systemBars())
                    } else {
                        controller.show(WindowInsetsCompat.Type.systemBars())
                    }
                    val pal = paletteFor(state.themeMode)
                    val isWatch = state.screen == AppScreen.WATCH
                    window.statusBarColor = if (isWatch) pal.playerBarColorInt else pal.barColorInt
                    window.navigationBarColor = pal.barColorInt
                    controller.isAppearanceLightStatusBars = if (isWatch) false else !pal.isDark
                    controller.isAppearanceLightNavigationBars = !pal.isDark
                }

                LaunchedEffect(state.toastMessage) {
                    if (state.toastMessage != null) {
                        delay(2200)
                        viewModel.clearToast()
                    }
                }

                BackHandler(enabled = state.screen != AppScreen.HOME) {
                    when {
                        state.isFullscreen -> viewModel.toggleFullscreen()
                        state.screen == AppScreen.WATCH -> viewModel.collapseToMini()
                        else -> viewModel.navigateTo(AppScreen.HOME)
                    }
                }

                val mainScreen = if (state.screen == AppScreen.WATCH) state.prevScreen else state.screen

                Box(modifier = Modifier.fillMaxSize().background(CreamBg)) {
                    Column(modifier = Modifier.fillMaxSize()) {
                        if (!isInPip) {
                            CleanTubeTopBar(
                                isSignedIn = state.isSignedIn,
                                accountName = state.accountName,
                                accountAvatarUrl = state.accountAvatarUrl,
                                onLogoClick = {
                                    if (mainScreen == AppScreen.HOME) homeScrollTrigger++
                                    else viewModel.navigateTo(AppScreen.HOME)
                                },
                                onSearchClick = { viewModel.navigateTo(AppScreen.SEARCH) },
                                onAccountClick = { viewModel.navigateTo(AppScreen.AUTH) }
                            )
                        }

                        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                            AnimatedContent(
                                targetState = mainScreen,
                                transitionSpec = {
                                    (fadeIn(tween(200)) + slideInHorizontally(tween(220)) { it / 18 }) togetherWith
                                        fadeOut(tween(150))
                                },
                                label = "mainScreen"
                            ) { target ->
                                when (target) {
                                    AppScreen.HOME -> HomeScreen(
                                        state = state,
                                        onSelectCategory = viewModel::selectCategory,
                                        onVideoClick = viewModel::openVideo,
                                        onRetry = viewModel::loadHome,
                                        onLoadMore = viewModel::loadMoreHome,
                                        scrollToTopTrigger = homeScrollTrigger
                                    )
                                    AppScreen.SUBS -> SubscriptionsScreen(
                                        state = state,
                                        onSelectChannel = viewModel::selectChannel,
                                        onVideoClick = viewModel::openVideo,
                                        onOpenAuth = { viewModel.navigateTo(AppScreen.AUTH) },
                                        onRefresh = viewModel::loadSubscriptions
                                    )
                                    AppScreen.SEARCH -> SearchScreen(
                                        state = state,
                                        onQueryChange = viewModel::updateSearchQuery,
                                        onSubmit = viewModel::submitSearch,
                                        onVideoClick = viewModel::openVideo
                                    )
                                    AppScreen.AUTH -> TvAuthScreen(
                                        state = state,
                                        onRetryCode = viewModel::startTvSignIn,
                                        onSignOut = viewModel::signOut,
                                        onToast = viewModel::showToast
                                    )
                                    AppScreen.LIBRARY -> LibraryScreen(
                                        state = state,
                                        onVideoClick = viewModel::openVideo,
                                        onToggleBgAudio = viewModel::setBgAudio,
                                        onTogglePip = viewModel::setPipEnabled,
                                        onToggleHideShorts = viewModel::setHideShorts,
                                        onToggleSponsorBlock = viewModel::setSponsorBlock,
                                        onSelectDefaultQuality = viewModel::setDefaultQuality,
                                        onSelectTheme = viewModel::setThemeMode,
                                        onClearHistory = viewModel::clearHistory,
                                        onCheckUpdates = { viewModel.checkForUpdates(manual = true) }
                                    )
                                    AppScreen.CHANNEL -> ChannelScreen(
                                        state = state,
                                        onBack = { viewModel.navigateTo(AppScreen.HOME) },
                                        onVideoClick = viewModel::openVideo
                                    )
                                    AppScreen.WATCH -> Unit
                                }
                            }
                        }

                        AnimatedVisibility(
                            visible = !isInPip && state.currentVideo != null,
                            enter = slideInVertically(initialOffsetY = { it }, animationSpec = tween(200)) + fadeIn(tween(150)),
                            exit = slideOutVertically(targetOffsetY = { it }, animationSpec = tween(180)) + fadeOut(tween(120))
                        ) {
                            state.currentVideo?.let { vid ->
                                MiniPlayerBar(
                                    video = vid,
                                    isPlaying = isPlaying,
                                    positionMsFlow = viewModel.playerController.positionMs,
                                    durationMsFlow = viewModel.playerController.durationMs,
                                    onExpand = viewModel::expandFromMini,
                                    onTogglePlay = viewModel.playerController::togglePlayPause,
                                    onClose = viewModel::closeMiniPlayer
                                )
                            }
                        }

                        if (!isInPip) {
                            HorizontalDivider(color = CreamBorder, thickness = 1.dp)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(CreamBar)
                                    .navigationBarsPadding()
                                    .padding(horizontal = 12.dp, vertical = 4.dp),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                BottomNavTab(
                                    label = "Главная",
                                    icon = Icons.Rounded.Home,
                                    selected = mainScreen == AppScreen.HOME,
                                    onClick = {
                                        if (mainScreen == AppScreen.HOME) homeScrollTrigger++
                                        else viewModel.navigateTo(AppScreen.HOME)
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                                BottomNavTab(
                                    label = "Подписки",
                                    icon = Icons.Rounded.DynamicFeed,
                                    selected = mainScreen == AppScreen.SUBS,
                                    onClick = { viewModel.navigateTo(AppScreen.SUBS) },
                                    modifier = Modifier.weight(1f)
                                )
                                BottomNavTab(
                                    label = "Библиотека",
                                    icon = Icons.Rounded.VideoLibrary,
                                    selected = mainScreen == AppScreen.LIBRARY,
                                    onClick = { viewModel.navigateTo(AppScreen.LIBRARY) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }

                    AnimatedVisibility(
                        visible = state.screen == AppScreen.WATCH && state.currentVideo != null,
                        enter = slideInVertically(
                            initialOffsetY = { it },
                            animationSpec = tween(260, easing = FastOutSlowInEasing)
                        ) + fadeIn(tween(160)),
                        exit = slideOutVertically(
                            targetOffsetY = { it },
                            animationSpec = tween(240, easing = FastOutSlowInEasing)
                        ) + fadeOut(tween(150))
                    ) {
                        WatchScreen(
                            state = state,
                            player = player,
                            isPlaying = isPlaying,
                            positionMsFlow = viewModel.playerController.positionMs,
                            durationMsFlow = viewModel.playerController.durationMs,
                            isInPipMode = isInPip,
                            onCollapse = viewModel::collapseToMini,
                            onTogglePlay = viewModel.playerController::togglePlayPause,
                            onSeekTo = viewModel.playerController::seekTo,
                            onSeekBy = viewModel.playerController::seekBy,
                            onToggleFullscreen = viewModel::toggleFullscreen,
                            onEnterPip = { enterPipIfPossible() },
                            onToggleLike = viewModel::toggleLike,
                            onToggleSubscribe = viewModel::toggleSubscribe,
                            onSelectQuality = viewModel::selectStreamQuality,
                            onSelectSpeed = viewModel::selectSpeed,
                            onSelectSleepTimer = viewModel::setSleepTimer,
                            onRelatedClick = viewModel::openVideo,
                            onChannelClick = viewModel::openChannel,
                            onOpenAuth = { viewModel.navigateTo(AppScreen.AUTH) },
                            onRetry = { state.currentVideo?.let { viewModel.openVideo(it) } }
                        )
                    }

                    state.toastMessage?.let { msg ->
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .statusBarsPadding()
                                .padding(top = 64.dp, start = 20.dp, end = 20.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(InkPrimary)
                                .padding(horizontal = 16.dp, vertical = 10.dp)
                        ) {
                            Text(msg, fontSize = 12.sp, color = CreamCard, fontWeight = FontWeight.Medium)
                        }
                    }

                    val pendingUpdate = state.availableUpdate
                    if (state.showUpdateDialog && pendingUpdate != null) {
                        val downloading = state.updateDownloadProgress != null
                        AlertDialog(
                            onDismissRequest = { if (!downloading) viewModel.dismissUpdateDialog() },
                            containerColor = CreamCard,
                            titleContentColor = InkPrimary,
                            textContentColor = InkSecondary,
                            title = {
                                Text(
                                    text = "Доступно обновление v${pendingUpdate.versionName}",
                                    fontSize = 17.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            },
                            text = {
                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Text(
                                        text = pendingUpdate.changelog.ifBlank { "Исправления и улучшения CleanTube." }.take(600),
                                        fontSize = 13.sp,
                                        lineHeight = 18.sp
                                    )
                                    if (downloading) {
                                        val progress = state.updateDownloadProgress ?: 0f
                                        LinearProgressIndicator(
                                            progress = { progress },
                                            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(4.dp)),
                                            color = AccentTerracotta,
                                            trackColor = CreamBorder
                                        )
                                        Text(
                                            text = "Загрузка: ${(progress * 100).toInt()}%",
                                            fontSize = 12.sp,
                                            color = InkPrimary,
                                            fontWeight = FontWeight.Medium
                                        )
                                    }
                                }
                            },
                            confirmButton = {
                                Button(
                                    onClick = viewModel::startUpdateInstall,
                                    enabled = !downloading,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = AccentTerracotta,
                                        contentColor = CreamOnAccent
                                    )
                                ) {
                                    Text(if (downloading) "Загрузка..." else "Обновить")
                                }
                            },
                            dismissButton = {
                                TextButton(
                                    onClick = viewModel::dismissUpdateDialog,
                                    enabled = !downloading
                                ) {
                                    Text("Позже", color = InkSecondary)
                                }
                            }
                        )
                    }
                }
            }
        }
    }

    private fun enterPipIfPossible() {
        val state = viewModel.uiState.value
        if (state.pipEnabled && state.currentVideo != null &&
            packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)
        ) {
            runCatching {
                val params = PictureInPictureParams.Builder()
                    .setAspectRatio(Rational(16, 9))
                    .build()
                enterPictureInPictureMode(params)
            }
        }
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        val state = viewModel.uiState.value
        if (state.screen == AppScreen.WATCH && state.pipEnabled && viewModel.playerController.isPlaying.value) {
            enterPipIfPossible()
        }
    }

    override fun onStop() {
        super.onStop()
        val state = viewModel.uiState.value
        if (!isChangingConfigurations && !isInPictureInPictureMode && !state.bgAudioEnabled) {
            viewModel.playerController.pause()
        }
    }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        isInPipState.value = isInPictureInPictureMode
    }
}

@Composable
private fun BottomNavTab(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) CreamPillActive else CreamBar)
            .clickable(onClick = onClick)
            .padding(vertical = 7.dp),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (selected) AccentTerracotta else InkSecondary,
            modifier = Modifier.size(22.dp)
        )
    }
}
