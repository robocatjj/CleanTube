package com.cleantube.app.ui

import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PersistableBundle
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshContainer
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cleantube.app.BuildConfig
import com.cleantube.app.data.VideoItem
import com.cleantube.app.ui.theme.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    state: CleanTubeUiState,
    onSelectCategory: (String) -> Unit,
    onVideoClick: (VideoItem) -> Unit,
    onRetry: () -> Unit,
    onLoadMore: () -> Unit,
    scrollToTopTrigger: Int = 0
) {
    val videos = if (state.selectedCategory == "Все") {
        state.allHomeVideos
    } else {
        state.videosByCategory[state.selectedCategory].orEmpty()
    }

    val pullState = rememberPullToRefreshState()
    if (pullState.isRefreshing) {
        LaunchedEffect(true) {
            onRetry()
        }
    }
    LaunchedEffect(state.isLoadingHome) {
        if (!state.isLoadingHome) pullState.endRefresh()
    }

    val listState = rememberLazyListState()
    LaunchedEffect(scrollToTopTrigger) {
        if (scrollToTopTrigger > 0) listState.animateScrollToItem(0)
    }
    val shouldLoadMore by remember {
        derivedStateOf {
            val info = listState.layoutInfo
            val total = info.totalItemsCount
            val lastVisible = info.visibleItemsInfo.lastOrNull()?.index ?: 0
            total > 2 && lastVisible >= total - 3
        }
    }
    LaunchedEffect(shouldLoadMore, videos.size) {
        if (shouldLoadMore && !state.isLoadingHome && !state.isLoadingMoreHome) {
            onLoadMore()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .clipToBounds()
            .background(CreamBg)
            .nestedScroll(pullState.nestedScrollConnection)
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(14.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
        if (state.isLoadingHome) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 48.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = AccentTerracotta)
                }
            }
        } else if (state.homeError != null) {
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(CreamCard)
                        .border(1.dp, CreamBorder, RoundedCornerShape(16.dp))
                        .padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(state.homeError, fontSize = 13.sp, color = InkSecondary, textAlign = TextAlign.Center)
                    Button(
                        onClick = onRetry,
                        colors = ButtonDefaults.buttonColors(containerColor = AccentTerracotta, contentColor = CreamCard)
                    ) {
                        Text("Повторить", fontSize = 12.sp)
                    }
                }
            }
        } else {
            items(videos, key = { it.id }) { video ->
                VideoCard(video = video, onClick = { onVideoClick(video) })
            }
            if (state.isLoadingMoreHome) {
                item {
                    Box(modifier = Modifier.fillMaxWidth().padding(12.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = AccentTerracotta, modifier = Modifier.size(24.dp))
                    }
                }
            }
        }
        }
        if (pullState.isRefreshing || pullState.progress > 0.01f) {
            PullToRefreshContainer(
                state = pullState,
                modifier = Modifier.align(Alignment.TopCenter),
                containerColor = CreamCard,
                contentColor = AccentTerracotta
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SubscriptionsScreen(
    state: CleanTubeUiState,
    onSelectChannel: (String) -> Unit,
    onVideoClick: (VideoItem) -> Unit,
    onOpenAuth: () -> Unit,
    onRefresh: () -> Unit
) {
    if (!state.isSignedIn) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(CreamBg)
                .padding(16.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(CreamCard)
                    .border(1.dp, CreamBorder, RoundedCornerShape(20.dp))
                    .padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Подписки", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = InkPrimary)
                Text(
                    "Войдите через TV-код, чтобы видеть ленту ваших подписок без рекламы и Shorts.",
                    fontSize = 13.sp,
                    color = InkSecondary,
                    textAlign = TextAlign.Center
                )
                Button(
                    onClick = onOpenAuth,
                    colors = ButtonDefaults.buttonColors(containerColor = AccentTerracotta, contentColor = CreamCard),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("Войти по TV-коду", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
        return
    }

    val isAll = state.selectedChannelId == "ALL"
    val filtered = if (isAll) state.subscriptionVideos else state.channelVideos
    val isLoadingList = if (isAll) state.isLoadingSubs else state.isLoadingChannelVideos

    val pullState = rememberPullToRefreshState()
    if (pullState.isRefreshing) {
        LaunchedEffect(true) {
            onRefresh()
        }
    }
    LaunchedEffect(state.isLoadingSubs) {
        if (!state.isLoadingSubs) pullState.endRefresh()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .clipToBounds()
            .background(CreamBg)
            .nestedScroll(pullState.nestedScrollConnection)
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(14.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
        if (state.subscribedChannels.isNotEmpty()) {
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    item {
                        val active = state.selectedChannelId == "ALL"
                        Column(
                            modifier = Modifier
                                .width(60.dp)
                                .clickable { onSelectChannel("ALL") },
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .background(CreamCard)
                                    .border(2.dp, if (active) AccentTerracotta else CreamBorder, CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Text("Все", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = InkPrimary)
                            }
                            Text(
                                text = "Все",
                                fontSize = 12.sp,
                                color = if (active) AccentTerracotta else InkSecondary,
                                maxLines = 1
                            )
                        }
                    }
                    items(state.subscribedChannels, key = { it.id }) { ch ->
                        val active = state.selectedChannelId == ch.id
                        Column(
                            modifier = Modifier
                                .width(64.dp)
                                .clickable { onSelectChannel(ch.id) },
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            NetworkImage(
                                url = ch.avatarUrl,
                                contentDescription = ch.name,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .background(CreamCard)
                                    .border(2.dp, if (active) AccentTerracotta else CreamBorder, CircleShape)
                            )
                            Text(
                                text = ch.name,
                                fontSize = 12.sp,
                                color = if (active) AccentTerracotta else InkSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        if (isLoadingList) {
            item {
                Box(modifier = Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = AccentTerracotta)
                }
            }
        } else if (filtered.isEmpty()) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(CreamCard)
                        .border(1.dp, CreamBorder, RoundedCornerShape(16.dp))
                        .padding(20.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("Видео канала не найдены", fontSize = 13.sp, color = InkSecondary)
                }
            }
        } else {
            items(filtered, key = { it.id }) { video ->
                VideoCard(video = video, onClick = { onVideoClick(video) })
            }
        }
        }

        PullToRefreshContainer(
            state = pullState,
            modifier = Modifier.align(Alignment.TopCenter),
            containerColor = CreamCard,
            contentColor = AccentTerracotta
        )
    }
}

@Composable
fun SearchScreen(
    state: CleanTubeUiState,
    onQueryChange: (String) -> Unit,
    onSubmit: (String) -> Unit,
    onVideoClick: (VideoItem) -> Unit
) {
    val focusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current

    LaunchedEffect(Unit) {
        focusRequester.requestFocus()
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(CreamBg),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(CircleShape)
                    .background(CreamCard)
                    .border(1.dp, CreamBorder, CircleShape)
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Default.Search, contentDescription = null, tint = InkSecondary, modifier = Modifier.size(18.dp))
                BasicTextField(
                    value = state.searchQuery,
                    onValueChange = onQueryChange,
                    singleLine = true,
                    textStyle = TextStyle(color = InkPrimary, fontSize = 14.sp),
                    cursorBrush = SolidColor(AccentTerracotta),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = {
                        keyboardController?.hide()
                        focusManager.clearFocus()
                        onSubmit(state.searchQuery)
                    }),
                    modifier = Modifier
                        .weight(1f)
                        .focusRequester(focusRequester),
                    decorationBox = { inner ->
                        if (state.searchQuery.isEmpty()) {
                            Text("Поиск видео и каналов...", fontSize = 14.sp, color = InkSecondary)
                        }
                        inner()
                    }
                )
                if (state.searchQuery.isNotEmpty()) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Очистить",
                        tint = InkSecondary,
                        modifier = Modifier
                            .size(18.dp)
                            .clickable { onQueryChange("") }
                    )
                }
            }
        }

        if (state.recentSearches.isNotEmpty()) {
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(state.recentSearches) { term ->
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(CreamCard)
                                .border(1.dp, CreamBorder, CircleShape)
                                .clickable {
                                    keyboardController?.hide()
                                    focusManager.clearFocus()
                                    onSubmit(term)
                                }
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Text(term, fontSize = 12.sp, color = InkSecondary)
                        }
                    }
                }
            }
        }

        if (state.isSearching) {
            item {
                Box(modifier = Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = AccentTerracotta)
                }
            }
        } else {
            items(state.searchResults, key = { it.id }) { video ->
                VideoCard(video = video, onClick = { onVideoClick(video) })
            }
        }
    }
}

@Composable
fun TvAuthScreen(
    state: CleanTubeUiState,
    onRetryCode: () -> Unit,
    onSignOut: () -> Unit,
    onToast: (String) -> Unit
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(CreamBg)
            .padding(16.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(CreamCard)
                .border(1.dp, CreamBorder, RoundedCornerShape(20.dp))
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(AccentTerracotta),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.Tv, contentDescription = null, tint = CreamCard)
                }
                Column {
                    Text("Вход по TV-коду", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = InkPrimary)
                    Text("Как в SmartTube — без MicroG", fontSize = 12.sp, color = InkSecondary)
                }
            }

            if (state.isSignedIn) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(CreamBg)
                        .border(1.dp, CreamBorder, RoundedCornerShape(14.dp))
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("✓ Аккаунт подключён", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = InkPrimary)
                    Text(
                        "Профиль: ${state.accountName ?: "YouTube TV"}. Подписки и история синхронизируются.",
                        fontSize = 12.sp,
                        color = InkSecondary
                    )
                    OutlinedButton(
                        onClick = onSignOut,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("Выйти из аккаунта", fontSize = 13.sp, color = AccentTerracotta)
                    }
                }
            } else {
                Text(
                    "Откройте страницу активации Google в обычном браузере и введите код ниже. Пароль в CleanTube вводить не нужно.",
                    fontSize = 13.sp,
                    color = InkSecondary,
                    lineHeight = 18.sp
                )

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(CreamBg)
                        .border(1.dp, CreamBorder, RoundedCornerShape(14.dp))
                        .padding(16.dp),
                    contentAlignment = Alignment.Center
                ) {
                    when {
                        state.tvAuthLoading -> CircularProgressIndicator(color = AccentTerracotta)
                        state.tvAuthError != null -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(state.tvAuthError, fontSize = 12.sp, color = AccentTerracotta, textAlign = TextAlign.Center)
                            TextButton(onClick = onRetryCode) {
                                Text("Запросить снова", color = AccentTerracotta)
                            }
                        }
                        state.tvCode != null -> Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text("Ваш код активации", fontSize = 12.sp, color = InkSecondary)
                            Text(
                                text = state.tvCode,
                                fontSize = 26.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 2.sp,
                                color = InkPrimary
                            )
                            Text(
                                text = "Скопировать код",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = AccentTerracotta,
                                modifier = Modifier.clickable {
                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                    val clip = ClipData.newPlainText("TV Code", state.tvCode).apply {
                                        if (Build.VERSION.SDK_INT >= 33) {
                                            description.extras = PersistableBundle().apply {
                                                putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true)
                                            }
                                        }
                                    }
                                    cm.setPrimaryClip(clip)
                                    onToast("Код скопирован")
                                }
                            )
                        }
                    }
                }

                Button(
                    onClick = {
                        state.tvCode?.let { clipboard.setText(AnnotatedString(it)) }
                        val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/activate"))
                        context.startActivity(intent)
                    },
                    enabled = state.tvCode != null,
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = AccentTerracotta, contentColor = CreamCard),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("Открыть youtube.com/activate", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(
    state: CleanTubeUiState,
    onVideoClick: (VideoItem) -> Unit,
    onToggleBgAudio: (Boolean) -> Unit,
    onTogglePip: (Boolean) -> Unit,
    onToggleHideShorts: (Boolean) -> Unit,
    onToggleSponsorBlock: (Boolean) -> Unit,
    onSelectDefaultQuality: (String) -> Unit,
    onSelectTheme: (AppThemeMode) -> Unit,
    onClearHistory: () -> Unit,
    onCheckUpdates: () -> Unit
) {
    var showQualitySheet by remember { mutableStateOf(false) }
    var showThemeSheet by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(CreamBg),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "ИСТОРИЯ ПРОСМОТРОВ",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = InkSecondary
                )
                if (state.historyVideos.isNotEmpty()) {
                    Text(
                        text = "Очистить",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = AccentTerracotta,
                        modifier = Modifier.clickable(onClick = onClearHistory)
                    )
                }
            }
        }

        item {
            if (state.historyVideos.isEmpty()) {
                Text("История пока пуста", fontSize = 13.sp, color = InkSecondary)
            } else {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(state.historyVideos, key = { it.id }) { v ->
                        Column(
                            modifier = Modifier
                                .width(150.dp)
                                .clickable { onVideoClick(v) },
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            NetworkImage(
                                url = v.thumbnailUrl,
                                contentDescription = v.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(16f / 9f)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(CreamCard)
                                    .border(1.dp, CreamBorder, RoundedCornerShape(12.dp))
                            )
                            Text(
                                text = v.title,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                color = InkPrimary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                lineHeight = 16.sp
                            )
                        }
                    }
                }
            }
        }

        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(CreamCard)
                    .border(1.dp, CreamBorder, RoundedCornerShape(18.dp))
                    .padding(horizontal = 14.dp, vertical = 6.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showThemeSheet = true }
                        .padding(vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                        Text("Тема оформления", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = InkPrimary)
                        Text("Кремовая, светлая или тёмная", fontSize = 12.sp, color = InkSecondary, lineHeight = 16.sp)
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(12.dp)
                                .clip(CircleShape)
                                .background(paletteFor(state.themeMode).bg)
                                .border(1.dp, CreamBorder, CircleShape)
                        )
                        Text(
                            text = state.themeMode.label,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = AccentTerracotta
                        )
                    }
                }
                HorizontalDivider(color = CreamBorder)
                SettingToggleRow("Фоновое воспроизведение", "Играть звук при сворачивании", state.bgAudioEnabled, onToggleBgAudio)
                HorizontalDivider(color = CreamBorder)
                SettingToggleRow("Картинка в картинке (PiP)", "Автоматически при выходе", state.pipEnabled, onTogglePip)
                HorizontalDivider(color = CreamBorder)
                SettingToggleRow("Скрывать Shorts", "Чистая лента без коротких видео", state.hideShorts, onToggleHideShorts)
                HorizontalDivider(color = CreamBorder)
                SettingToggleRow("SponsorBlock", "Автопропуск рекламных интеграций", state.sponsorBlockEnabled, onToggleSponsorBlock)
                HorizontalDivider(color = CreamBorder)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showQualitySheet = true }
                        .padding(vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                        Text("Качество по умолчанию", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = InkPrimary)
                        Text("Выбирается при открытии видео", fontSize = 12.sp, color = InkSecondary, lineHeight = 16.sp)
                    }
                    Text(
                        text = state.defaultQuality,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = AccentTerracotta
                    )
                }
                HorizontalDivider(color = CreamBorder)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(enabled = !state.isCheckingUpdate, onClick = onCheckUpdates)
                        .padding(vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                        Text("Обновление приложения", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = InkPrimary)
                        Text("Текущая версия v${BuildConfig.VERSION_NAME}", fontSize = 12.sp, color = InkSecondary, lineHeight = 16.sp)
                    }
                    Text(
                        text = when {
                            state.isCheckingUpdate -> "Проверка..."
                            state.availableUpdate != null -> "Доступна v${state.availableUpdate.versionName}"
                            else -> "Проверить"
                        },
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = AccentTerracotta
                    )
                }
            }
        }
    }

    if (showQualitySheet) {
        val qualities = listOf("1080p", "720p", "480p", "360p", "Только аудио")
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
                Text("Качество по умолчанию", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = InkPrimary)
                Spacer(Modifier.height(6.dp))
                qualities.forEach { q ->
                    val selected = q == state.defaultQuality
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (selected) CreamPillActive else CreamCard)
                            .clickable {
                                onSelectDefaultQuality(q)
                                showQualitySheet = false
                            }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(q, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = InkPrimary)
                        if (selected) Text("✓", fontSize = 14.sp, color = AccentTerracotta, fontWeight = FontWeight.Bold)
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }

    if (showThemeSheet) {
        ModalBottomSheet(
            onDismissRequest = { showThemeSheet = false },
            containerColor = CreamCard
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text("Тема оформления", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = InkPrimary)
                Spacer(Modifier.height(6.dp))
                AppThemeMode.entries.forEach { mode ->
                    val selected = mode == state.themeMode
                    val pal = paletteFor(mode)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (selected) CreamPillActive else CreamCard)
                            .clickable {
                                onSelectTheme(mode)
                                showThemeSheet = false
                            }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(18.dp)
                                    .clip(CircleShape)
                                    .background(pal.bg)
                                    .border(1.dp, pal.border, CircleShape)
                            )
                            Text(mode.label, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = InkPrimary)
                        }
                        if (selected) Text("✓", fontSize = 14.sp, color = AccentTerracotta, fontWeight = FontWeight.Bold)
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun SettingToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = InkPrimary)
            Text(subtitle, fontSize = 12.sp, color = InkSecondary, lineHeight = 16.sp)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = CreamOnAccent,
                checkedTrackColor = AccentTerracotta,
                uncheckedThumbColor = CreamOnAccent,
                uncheckedTrackColor = CreamBorder
            )
        )
    }
}

@Composable
fun ChannelScreen(
    state: CleanTubeUiState,
    onBack: () -> Unit,
    onVideoClick: (VideoItem) -> Unit
) {
    val channel = state.viewingChannel
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(CreamBg)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(CreamBar)
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(CreamCard)
                    .clickable(onClick = onBack),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Назад",
                    tint = InkPrimary,
                    modifier = Modifier.size(18.dp)
                )
            }
            if (channel != null) {
                ChannelAvatar(
                    avatarUrl = channel.avatarUrl,
                    channelName = channel.name,
                    size = 34.dp
                )
                Text(
                    text = channel.name,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = InkPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
            }
        }
        HorizontalDivider(color = CreamBorder, thickness = 1.dp)

        if (state.isLoadingViewingChannel) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(color = AccentTerracotta)
            }
        } else if (state.viewingChannelVideos.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxSize().padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Text("Видео канала не найдены", fontSize = 13.sp, color = InkSecondary)
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(14.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                items(state.viewingChannelVideos, key = { it.id }) { video ->
                    VideoCard(video = video, onClick = { onVideoClick(video) })
                }
            }
        }
    }
}
