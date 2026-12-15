package com.cleantube.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cleantube.app.R
import com.cleantube.app.data.VideoItem
import com.cleantube.app.ui.theme.*
import kotlinx.coroutines.flow.StateFlow

@Composable
fun CleanTubeTopBar(
    isSignedIn: Boolean,
    accountName: String?,
    accountAvatarUrl: String?,
    onLogoClick: () -> Unit,
    onSearchClick: () -> Unit,
    onAccountClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(CreamBar)
            .statusBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier.clickable(onClick = onLogoClick),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(AccentTerracotta),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painter = painterResource(id = R.drawable.ic_cleantube_mark_small),
                    contentDescription = null,
                    tint = CreamOnAccent,
                    modifier = Modifier.size(20.dp)
                )
            }
            Text(
                text = "CleanTube",
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = InkPrimary
            )
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(CreamCard)
                    .clickable(onClick = onSearchClick),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Search,
                    contentDescription = "Поиск",
                    tint = InkPrimary,
                    modifier = Modifier.size(18.dp)
                )
            }

            Row(
                modifier = Modifier
                    .height(36.dp)
                    .clip(CircleShape)
                    .background(CreamCard)
                    .border(1.dp, CreamBorder, CircleShape)
                    .clickable(onClick = onAccountClick)
                    .padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (isSignedIn && !accountAvatarUrl.isNullOrBlank()) {
                    NetworkImage(
                        url = accountAvatarUrl,
                        contentDescription = accountName,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(22.dp)
                            .clip(CircleShape)
                            .background(CreamPillActive)
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .size(22.dp)
                            .clip(CircleShape)
                            .background(if (isSignedIn) AccentTerracotta else CreamPillActive),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (isSignedIn) (accountName?.firstOrNull()?.uppercase() ?: "Я") else "?",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (isSignedIn) CreamOnAccent else InkPrimary
                        )
                    }
                }
                Text(
                    text = if (isSignedIn) "Профиль" else "Войти",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = InkPrimary
                )
            }
            }
        }
        HorizontalDivider(color = CreamBorder, thickness = 1.dp)
    }
}

private val avatarPalette = listOf(
    androidx.compose.ui.graphics.Color(0xFFC84B31),
    androidx.compose.ui.graphics.Color(0xFF8C5E47),
    androidx.compose.ui.graphics.Color(0xFF5B6E58),
    androidx.compose.ui.graphics.Color(0xFF3D5A80),
    androidx.compose.ui.graphics.Color(0xFF7A5E53)
)

@Composable
fun ChannelAvatar(
    avatarUrl: String,
    channelName: String,
    size: androidx.compose.ui.unit.Dp = 36.dp
) {
    if (avatarUrl.isNotBlank()) {
        NetworkImage(
            url = avatarUrl,
            contentDescription = channelName,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(size)
                .clip(CircleShape)
                .background(CreamCard)
                .border(1.dp, CreamBorder, CircleShape)
        )
    } else {
        val words = channelName.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
        val initials = when {
            words.size >= 2 -> "${words[0].first().uppercase()}${words[1].first().uppercase()}"
            words.size == 1 -> words[0].take(2).uppercase()
            else -> "▶"
        }
        val bg = avatarPalette[kotlin.math.abs(channelName.hashCode()) % avatarPalette.size]
        Box(
            modifier = Modifier
                .size(size)
                .clip(CircleShape)
                .background(bg),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = initials,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = CreamOnAccent
            )
        }
    }
}

@Composable
fun VideoCard(
    video: VideoItem,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(16.dp))
                .background(CreamCard)
                .border(1.dp, CreamBorder, RoundedCornerShape(16.dp))
        ) {
            NetworkImage(
                url = video.thumbnailUrl,
                contentDescription = video.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            if (video.durationText.isNotEmpty()) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(8.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(PlayerDark.copy(alpha = 0.84f))
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = video.durationText,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = CreamCard
                    )
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.Top
        ) {
            ChannelAvatar(
                avatarUrl = video.channelAvatarUrl,
                channelName = video.channelName,
                size = 36.dp
            )

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = video.title,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = InkPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    lineHeight = 19.sp
                )
                val meta = listOf(video.channelName, video.viewsText, video.dateText)
                    .filter { it.isNotBlank() }
                    .joinToString(" · ")
                if (meta.isNotEmpty()) {
                    Text(
                        text = meta,
                        fontSize = 12.sp,
                        color = InkSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 2.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun MiniPlayerBar(
    video: VideoItem,
    isPlaying: Boolean,
    positionMsFlow: StateFlow<Long>,
    durationMsFlow: StateFlow<Long>,
    onExpand: () -> Unit,
    onTogglePlay: () -> Unit,
    onClose: () -> Unit
) {
    val positionMs by positionMsFlow.collectAsState()
    val durationMs by durationMsFlow.collectAsState()
    val progress = if (durationMs > 0L) positionMs.toFloat() / durationMs.toFloat() else 0f

    Column(modifier = Modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(2.dp)
                .background(CreamBorder)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(progress.coerceIn(0f, 1f))
                    .fillMaxHeight()
                    .background(AccentTerracotta)
            )
        }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(CreamCard)
            .clickable(onClick = onExpand)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        NetworkImage(
            url = video.thumbnailUrl,
            contentDescription = video.title,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .width(56.dp)
                .height(34.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(PlayerDark)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = video.title,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = InkPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = video.channelName,
                fontSize = 12.sp,
                color = InkSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Box(
            modifier = Modifier
                .size(32.dp)
                .clip(CircleShape)
                .background(CreamPillActive)
                .clickable(onClick = onTogglePlay),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                contentDescription = "Play/Pause",
                tint = InkPrimary,
                modifier = Modifier.size(18.dp)
            )
        }
            IconButton(
                onClick = onClose,
                modifier = Modifier.size(36.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = "Закрыть",
                    tint = InkSecondary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}
