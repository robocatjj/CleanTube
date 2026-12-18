package com.cleantube.app.ui

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.Bedtime
import androidx.compose.material.icons.outlined.PictureInPictureAlt
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.Player
import androidx.media3.ui.PlayerView
import com.cleantube.app.data.StreamOption
import com.cleantube.app.data.VideoItem
import com.cleantube.app.ui.theme.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WatchScreen(
    state: CleanTubeUiState,
    player: Player?,
    isPlaying: Boolean,
    positionMsFlow: StateFlow<Long>,
    durationMsFlow: StateFlow<Long>,
    isInPipMode: Boolean,
    onCollapse: () -> Unit,
    onTogglePlay: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onSeekBy: (Long) -> Unit,
    onToggleFullscreen: () -> Unit,
    onEnterPip: () -> Unit,
    onToggleLike: () -> Unit,
    onToggleSubscribe: () -> Unit,
    onSelectQuality: (StreamOption) -> Unit,
    onSelectSpeed: (Float) -> Unit,
    onSelectSleepTimer: (Int?) -> Unit,
    onRelatedClick: (VideoItem) -> Unit,
    onChannelClick: (String, String, String) -> Unit,
    onOpenAuth: () -> Unit,
    onRetry: () -> Unit
) {
    val video = state.currentVideo ?: return
    val context = LocalContext.current

    var showControls by remember { mutableStateOf(true) }
    var descExpanded by remember(video.id) { mutableStateOf(false) }
    var showQualitySheet by remember { mutableStateOf(false) }
    var showSpeedSheet by remember { mutableStateOf(false) }
    var showSleepSheet by remember { mutableStateOf(false) }
    var doubleTapHint by remember { mutableStateOf<String?>(null) }
    var gestureHud by remember { mutableStateOf<String?>(null) }

    val dragOffsetY = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val collapseThresholdPx = with(density) { 100.dp.toPx() }
    val screenHeightPx = with(density) { LocalConfiguration.current.screenHeightDp.dp.toPx() }

    LaunchedEffect(state.screen) {
        if (state.screen == AppScreen.WATCH) {
            dragOffsetY.snapTo(0f)
        }
    }

    LaunchedEffect(showControls, isPlaying) {
        if (showControls && isPlaying) {
            delay(3500L)
            showControls = false
        }
    }

    LaunchedEffect(doubleTapHint) {
        if (doubleTapHint != null) {
            delay(700L)
            doubleTapHint = null
        }
    }

    val fullOrPip = isInPipMode || state.isFullscreen

    Column(
        modifier = Modifier
            .fillMaxSize()
            .then(
                if (fullOrPip) Modifier
                else Modifier.graphicsLayer {
                    val p = (dragOffsetY.value / 500f).coerceIn(0f, 1f)
                    translationY = dragOffsetY.value
                    scaleX = 1f - p * 0.04f
                    scaleY = 1f - p * 0.04f
                    clip = true
                    shape = RoundedCornerShape((p * 24f).dp)
                }
            )
            .background(if (fullOrPip) PlayerDark else CreamBg)
            .then(if (fullOrPip) Modifier else Modifier.navigationBarsPadding())
    ) {
        if (!fullOrPip) {
            Spacer(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(PlayerDark)
                    .statusBarsPadding()
            )
        }
        // Single Player Box (reused across normal, fullscreen, and PiP without recreating Surface)
        Box(
            modifier = Modifier
                .then(
                    if (fullOrPip) Modifier.fillMaxSize()
                    else Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 9f)
                )
                .background(PlayerDark)
                .pointerInput(isInPipMode) {
                    if (!isInPipMode) {
                        detectTapGestures(
                            onTap = { showControls = !showControls },
                            onDoubleTap = { offset ->
                                val isLeft = offset.x < size.width / 2f
                                if (isLeft) {
                                    onSeekBy(-10_000L)
                                    doubleTapHint = "-10с"
                                } else {
                                    onSeekBy(10_000L)
                                    doubleTapHint = "+10с"
                                }
                            }
                        )
                    }
                }
                .pointerInput(state.isFullscreen, isInPipMode) {
                    if (isInPipMode) return@pointerInput
                    detectVerticalDragGestures(
                        onVerticalDrag = { change, dragAmount ->
                            if (state.isFullscreen) {
                                val isLeft = change.position.x < size.width / 2f
                                if (isLeft) {
                                    val act = context as? Activity
                                    if (act != null) {
                                        val lp = act.window.attributes
                                        val cur = if (lp.screenBrightness < 0f) 0.5f else lp.screenBrightness
                                        val next = (cur - dragAmount / 600f).coerceIn(0.05f, 1.0f)
                                        lp.screenBrightness = next
                                        act.window.attributes = lp
                                        gestureHud = "Яркость ${(next * 100).toInt()}%"
                                    }
                                } else {
                                    val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
                                    val maxVol = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
                                    val curVol = am.getStreamVolume(AudioManager.STREAM_MUSIC)
                                    val delta = if (dragAmount < -18f) 1 else if (dragAmount > 18f) -1 else 0
                                    if (delta != 0) {
                                        val nextVol = (curVol + delta).coerceIn(0, maxVol)
                                        am.setStreamVolume(AudioManager.STREAM_MUSIC, nextVol, 0)
                                        gestureHud = "Громкость ${(nextVol * 100) / maxVol}%"
                                    }
                                }
                            } else {
                                val next = (dragOffsetY.value + dragAmount).coerceAtLeast(0f)
                                scope.launch { dragOffsetY.snapTo(next) }
                            }
                        },
                        onDragEnd = {
                            gestureHud = null
                            if (!state.isFullscreen) {
                                scope.launch {
                                    if (dragOffsetY.value >= collapseThresholdPx) {
                                        dragOffsetY.animateTo(
                                            targetValue = screenHeightPx,
                                            animationSpec = tween(durationMillis = 190, easing = FastOutSlowInEasing)
                                        )
                                        onCollapse()
                                    } else {
                                        dragOffsetY.animateTo(
                                            0f,
                                            spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMediumLow)
                                        )
                                    }
                                }
                            }
                        },
                        onDragCancel = {
                            gestureHud = null
                            if (!state.isFullscreen) {
                                scope.launch {
                                    dragOffsetY.animateTo(0f, spring(stiffness = Spring.StiffnessMediumLow))
                                }
                            }
                        }
                    )
                }
        ) {
            PlayerSurface(player = player, modifier = Modifier.fillMaxSize())

            doubleTapHint?.let { hint ->
                Box(
                    modifier = Modifier
                        .align(if (hint.startsWith("-")) Alignment.CenterStart else Alignment.CenterEnd)
                        .padding(horizontal = 28.dp)
                        .clip(CircleShape)
                        .background(PlayerDark.copy(alpha = 0.75f))
                        .padding(horizontal = 14.dp, vertical = 8.dp)
                ) {
                    Text(hint, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = CreamOnAccent)
                }
            }

            gestureHud?.let { hud ->
                Box(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .clip(RoundedCornerShape(12.dp))
                        .background(PlayerDark.copy(alpha = 0.8f))
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                ) {
                    Text(hud, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = CreamOnAccent)
                }
            }

            if (!isInPipMode && state.isLoadingVideo) {
                CircularProgressIndicator(
                    color = AccentTerracotta,
                    modifier = Modifier.align(Alignment.Center)
                )
            } else if (!isInPipMode && showControls) {
                PlayerOverlayControls(
                    isPlaying = isPlaying,
                    positionMsFlow = positionMsFlow,
                    durationMsFlow = durationMsFlow,
                    isFullscreen = state.isFullscreen,
                    qualityLabel = state.selectedStream?.label ?: state.defaultQuality,
                    onCollapse = if (state.isFullscreen) onToggleFullscreen else onCollapse,
                    onTogglePlay = onTogglePlay,
                    onSeekTo = onSeekTo,
                    onSeekBy = onSeekBy,
                    onToggleFullscreen = onToggleFullscreen,
                    onQualityClick = { showQualitySheet = true }
                )
            }
        }

        if (!fullOrPip) {

        // Scrollable Details & Related
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = video.title,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = InkPrimary,
                        lineHeight = 22.sp
                    )
                    val meta = listOf(video.viewsText, video.dateText)
                        .filter { it.isNotBlank() }
                        .joinToString(" · ")
                    if (meta.isNotEmpty()) {
                        Text(text = meta, fontSize = 12.sp, color = InkSecondary)
                    }
                }
            }

            if (state.videoError != null) {
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(CreamCard)
                            .border(1.dp, CreamBorder, RoundedCornerShape(16.dp))
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = state.videoError,
                            fontSize = 13.sp,
                            color = AccentTerracotta,
                            fontWeight = FontWeight.Medium
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = onOpenAuth,
                                colors = ButtonDefaults.buttonColors(containerColor = AccentTerracotta, contentColor = CreamCard),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text("Войти по TV-коду", fontSize = 12.sp)
                            }
                            OutlinedButton(
                                onClick = onRetry,
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text("Повторить", fontSize = 12.sp, color = InkPrimary)
                            }
                        }
                    }
                }
            }

            // Channel Row
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable {
                                onChannelClick(video.channelId, video.channelName, video.channelAvatarUrl)
                            }
                            .padding(vertical = 2.dp)
                    ) {
                        ChannelAvatar(
                            avatarUrl = video.channelAvatarUrl,
                            channelName = video.channelName,
                            size = 38.dp
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = video.channelName,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = InkPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = state.playbackData?.subscriberCount?.ifBlank { "Без рекламы" } ?: "Без рекламы",
                                fontSize = 12.sp,
                                color = InkSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                lineHeight = 16.sp
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(if (state.isSubscribed) CreamPillActive else AccentTerracotta)
                            .clickable(onClick = onToggleSubscribe)
                            .padding(horizontal = 14.dp, vertical = 7.dp)
                    ) {
                        Text(
                            text = if (state.isSubscribed) "Вы подписаны" else "Подписаться",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (state.isSubscribed) InkPrimary else CreamCard
                        )
                    }
                }
            }

            // Action Pills
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    item {
                        ActionPill(
                            icon = if (state.isLiked) Icons.Filled.ThumbUp else Icons.Outlined.ThumbUp,
                            label = if (state.isLiked) "Нравится" else "Лайк",
                            active = state.isLiked,
                            onClick = onToggleLike
                        )
                    }
                    item {
                        ActionPill(
                            icon = Icons.Outlined.PictureInPictureAlt,
                            label = "PiP",
                            active = false,
                            onClick = onEnterPip
                        )
                    }
                    item {
                        ActionPill(
                            icon = Icons.Outlined.Tune,
                            label = state.selectedStream?.label ?: state.defaultQuality,
                            active = false,
                            onClick = { showQualitySheet = true }
                        )
                    }
                    item {
                        ActionPill(
                            icon = Icons.Outlined.Speed,
                            label = "${state.selectedSpeed}x",
                            active = state.selectedSpeed != 1.0f,
                            onClick = { showSpeedSheet = true }
                        )
                    }
                    item {
                        ActionPill(
                            icon = Icons.Outlined.Bedtime,
                            label = if (state.sleepTimerMinutes != null) "${state.sleepTimerMinutes} мин" else "Таймер",
                            active = state.sleepTimerMinutes != null,
                            onClick = { showSleepSheet = true }
                        )
                    }
                    item {
                        ActionPill(
                            icon = Icons.Outlined.Share,
                            label = "Поделиться",
                            active = false,
                            onClick = {
                                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_SUBJECT, video.title)
                                    putExtra(Intent.EXTRA_TEXT, "https://youtu.be/${video.id}")
                                }
                                context.startActivity(Intent.createChooser(sendIntent, "Поделиться видео"))
                            }
                        )
                    }
                }
            }

            // Description
            val desc = state.playbackData?.description.orEmpty()
            if (desc.isNotBlank()) {
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(CreamCard)
                            .border(1.dp, CreamBorder, RoundedCornerShape(16.dp))
                            .clickable { descExpanded = !descExpanded }
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Описание", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = InkPrimary)
                            Text(
                                text = if (descExpanded) "Свернуть" else "Развернуть",
                                fontSize = 12.sp,
                                color = InkSecondary
                            )
                        }
                        Text(
                            text = desc,
                            fontSize = 12.sp,
                            color = InkSecondary,
                            maxLines = if (descExpanded) Int.MAX_VALUE else 2,
                            overflow = TextOverflow.Ellipsis,
                            lineHeight = 17.sp
                        )
                    }
                }
            }

            // Related Videos
            val related = state.playbackData?.relatedVideos.orEmpty()
            if (related.isNotEmpty()) {
                item {
                    Text(
                        text = "ПОХОЖИЕ ВИДЕО",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = InkSecondary
                    )
                }
                items(related, key = { it.id }) { rel ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onRelatedClick(rel) },
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .width(136.dp)
                                .aspectRatio(16f / 9f)
                                .clip(RoundedCornerShape(12.dp))
                                .background(CreamCard)
                                .border(1.dp, CreamBorder, RoundedCornerShape(12.dp))
                        ) {
                            NetworkImage(
                                url = rel.thumbnailUrl,
                                contentDescription = rel.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                            if (rel.durationText.isNotEmpty()) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.BottomEnd)
                                        .padding(4.dp)
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(PlayerDark.copy(alpha = 0.8f))
                                        .padding(horizontal = 4.dp, vertical = 1.dp)
                                ) {
                                    Text(rel.durationText, fontSize = 11.sp, color = CreamCard)
                                }
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = rel.title,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = InkPrimary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                lineHeight = 16.sp
                            )
                            Text(
                                text = rel.channelName,
                                fontSize = 12.sp,
                                color = InkSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(top = 4.dp)
                            )
                        }
                    }
                }
            }
        }
        }
    }

    if (showQualitySheet) {
        ModalBottomSheet(
            onDismissRequest = { showQualitySheet = false },
            containerColor = CreamCard
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text("Качество видео", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = InkPrimary)
                Spacer(Modifier.height(6.dp))
                val options = state.playbackData?.streamOptions.orEmpty()
                options.forEach { opt ->
                    val selected = opt.label == state.selectedStream?.label
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (selected) CreamPillActive else CreamCard)
                            .clickable {
                                onSelectQuality(opt)
                                showQualitySheet = false
                            }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(opt.label, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = InkPrimary)
                        if (selected) Text("✓", fontSize = 14.sp, color = AccentTerracotta, fontWeight = FontWeight.Bold)
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }

    if (showSpeedSheet) {
        val speeds = listOf(0.75f, 1.0f, 1.25f, 1.5f, 2.0f)
        ModalBottomSheet(
            onDismissRequest = { showSpeedSheet = false },
            containerColor = CreamCard
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text("Скорость воспроизведения", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = InkPrimary)
                Spacer(Modifier.height(6.dp))
                speeds.forEach { sp ->
                    val selected = sp == state.selectedSpeed
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (selected) CreamPillActive else CreamCard)
                            .clickable {
                                onSelectSpeed(sp)
                                showSpeedSheet = false
                            }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("${sp}x", fontSize = 14.sp, fontWeight = FontWeight.Medium, color = InkPrimary)
                        if (selected) Text("✓", fontSize = 14.sp, color = AccentTerracotta, fontWeight = FontWeight.Bold)
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }

    if (showSleepSheet) {
        val options = listOf<Int?>(null, 15, 30, 60)
        ModalBottomSheet(
            onDismissRequest = { showSleepSheet = false },
            containerColor = CreamCard
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text("Таймер сна", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = InkPrimary)
                Spacer(Modifier.height(6.dp))
                options.forEach { mins ->
                    val selected = mins == state.sleepTimerMinutes
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (selected) CreamPillActive else CreamCard)
                            .clickable {
                                onSelectSleepTimer(mins)
                                showSleepSheet = false
                            }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = if (mins == null) "Выключить" else "$mins минут",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                            color = InkPrimary
                        )
                        if (selected) Text("✓", fontSize = 14.sp, color = AccentTerracotta, fontWeight = FontWeight.Bold)
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun PlayerSurface(player: Player?, modifier: Modifier = Modifier) {
    AndroidView(
        factory = { ctx ->
            PlayerView(ctx).apply {
                useController = false
                layoutParams = FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
            }
        },
        update = { view ->
            if (view.player !== player) {
                view.player = player
            }
        },
        onRelease = { view ->
            view.player = null
        },
        modifier = modifier
    )
}

@Composable
private fun PlayerOverlayControls(
    isPlaying: Boolean,
    positionMsFlow: StateFlow<Long>,
    durationMsFlow: StateFlow<Long>,
    isFullscreen: Boolean,
    qualityLabel: String,
    onCollapse: () -> Unit,
    onTogglePlay: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onSeekBy: (Long) -> Unit,
    onToggleFullscreen: () -> Unit,
    onQualityClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(PlayerDark.copy(alpha = 0.45f))
            .padding(10.dp)
    ) {
        // Top drag handle pill
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 2.dp)
                .width(36.dp)
                .height(4.dp)
                .clip(CircleShape)
                .background(CreamOnAccent.copy(alpha = 0.45f))
        )

        // Top row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onCollapse, modifier = Modifier.size(32.dp)) {
                Icon(
                    imageVector = Icons.Default.KeyboardArrowDown,
                    contentDescription = "Свернуть",
                    tint = CreamOnAccent
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(PlayerDark.copy(alpha = 0.65f))
                        .clickable(onClick = onQualityClick)
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                ) {
                    Text(qualityLabel, fontSize = 11.sp, color = CreamOnAccent)
                }
                IconButton(onClick = onToggleFullscreen, modifier = Modifier.size(32.dp)) {
                    Icon(
                        imageVector = if (isFullscreen) Icons.Default.FullscreenExit else Icons.Default.Fullscreen,
                        contentDescription = "Полный экран",
                        tint = CreamOnAccent
                    )
                }
            }
        }

        // Center controls
        Row(
            modifier = Modifier.align(Alignment.Center),
            horizontalArrangement = Arrangement.spacedBy(24.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(PlayerDark.copy(alpha = 0.6f))
                    .clickable { onSeekBy(-10_000L) },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.Replay10,
                    contentDescription = "-10с",
                    tint = CreamOnAccent,
                    modifier = Modifier.size(24.dp)
                )
            }

            Box(
                modifier = Modifier
                    .size(52.dp)
                    .clip(CircleShape)
                    .background(AccentTerracotta)
                    .clickable(onClick = onTogglePlay),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                    contentDescription = "Play/Pause",
                    tint = CreamOnAccent,
                    modifier = Modifier.size(28.dp)
                )
            }

            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(PlayerDark.copy(alpha = 0.6f))
                    .clickable { onSeekBy(10_000L) },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.Forward10,
                    contentDescription = "+10с",
                    tint = CreamOnAccent,
                    modifier = Modifier.size(24.dp)
                )
            }
        }

        // Bottom progress bar
        val positionMs by positionMsFlow.collectAsState()
        val durationMs by durationMsFlow.collectAsState()
        var scrubbingFraction by remember { mutableStateOf<Float?>(null) }
        val maxDur = durationMs.coerceAtLeast(1L).toFloat()
        val currentFraction = scrubbingFraction ?: (positionMs.toFloat() / maxDur).coerceIn(0f, 1f)

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
        ) {
            Slider(
                value = currentFraction,
                onValueChange = { frac -> scrubbingFraction = frac },
                onValueChangeFinished = {
                    scrubbingFraction?.let { frac ->
                        onSeekTo((frac * maxDur).toLong())
                    }
                    scrubbingFraction = null
                },
                colors = SliderDefaults.colors(
                    thumbColor = AccentTerracotta,
                    activeTrackColor = AccentTerracotta,
                    inactiveTrackColor = CreamOnAccent.copy(alpha = 0.35f)
                ),
                modifier = Modifier.height(24.dp)
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(formatMs((currentFraction * maxDur).toLong()), fontSize = 11.sp, color = CreamOnAccent)
                Text(formatMs(durationMs), fontSize = 11.sp, color = CreamOnAccent)
            }
        }
    }
}

@Composable
private fun ActionPill(icon: ImageVector, label: String, active: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .clip(CircleShape)
            .background(if (active) AccentTerracotta else CreamCard)
            .border(1.dp, if (active) AccentTerracotta else CreamBorder, CircleShape)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (active) CreamOnAccent else InkPrimary,
            modifier = Modifier.size(15.dp)
        )
        Text(
            text = label,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            color = if (active) CreamOnAccent else InkPrimary
        )
    }
}

private fun formatMs(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val h = totalSec / 3600
    val m = (totalSec % 3600) / 60
    val s = totalSec % 60
    return if (h > 0) String.format("%d:%02d:%02d", h, m, s) else String.format("%d:%02d", m, s)
}
