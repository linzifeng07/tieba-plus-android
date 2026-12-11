package com.huanchengfly.tieba.post.ui.page.im

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.AlertDialog
import androidx.compose.material.CircularProgressIndicator
import androidx.compose.material.ExperimentalMaterialApi
import androidx.compose.material.Icon
import androidx.compose.material.MaterialTheme
import androidx.compose.material.Surface
import androidx.compose.material.Text
import androidx.compose.material.TextButton
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.pullrefresh.PullRefreshIndicator
import androidx.compose.material.pullrefresh.pullRefresh
import androidx.compose.material.pullrefresh.rememberPullRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.huanchengfly.tieba.post.im.TiebaDMConversation
import com.huanchengfly.tieba.post.im.TiebaIMClient
import com.huanchengfly.tieba.post.im.TiebaIMConnectionState
import com.huanchengfly.tieba.post.toastShort
import com.huanchengfly.tieba.post.ui.common.theme.compose.ExtendedTheme
import com.huanchengfly.tieba.post.ui.common.theme.compose.cardBorderColor
import com.huanchengfly.tieba.post.ui.common.theme.compose.pullRefreshIndicator
import com.huanchengfly.tieba.post.ui.common.theme.compose.subtleCardSurface
import com.huanchengfly.tieba.post.ui.page.LocalNavigator
import com.huanchengfly.tieba.post.ui.page.destinations.ChatPageDestination
import com.huanchengfly.tieba.post.ui.widgets.compose.Avatar
import com.huanchengfly.tieba.post.ui.widgets.compose.Sizes
import com.huanchengfly.tieba.post.utils.AccountUtil.LocalAccount
import com.huanchengfly.tieba.post.utils.StringUtil
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private val BadgeRed = Color(0xFFFF3B30)

@OptIn(ExperimentalMaterialApi::class, ExperimentalFoundationApi::class)
@Composable
fun DMListPage(
    locateUnreadFlow: SharedFlow<Unit>? = null,
) {
    val context = LocalContext.current
    val navigator = LocalNavigator.current
    val account = LocalAccount.current
    val scope = rememberCoroutineScope()

    val conversations by TiebaIMClient.conversations.collectAsState()
    val connectionState by TiebaIMClient.connectionState.collectAsState()
    var isRefreshing by remember { mutableStateOf(false) }
    var deleteTarget by remember { mutableStateOf<TiebaDMConversation?>(null) }
    var lastUnreadCursor by remember { mutableIntStateOf(-1) }
    val listState = rememberLazyListState()

    LaunchedEffect(account?.uid) {
        TiebaIMClient.refreshSnapshots()
        if (account != null) {
            TiebaIMClient.connectAndSyncIfNeeded(forceSync = true)
        }
    }

    LaunchedEffect(locateUnreadFlow) {
        locateUnreadFlow?.collect {
            val unreadIndices = conversations.indices.filter { conversations[it].unreadCount > 0 }
            if (unreadIndices.isEmpty()) {
                lastUnreadCursor = -1
                context.toastShort("当前分类无未读消息")
            } else {
                val target = unreadIndices.firstOrNull { it > lastUnreadCursor } ?: unreadIndices.first()
                lastUnreadCursor = target
                listState.animateScrollToItem(target)
            }
        }
    }

    val pullRefreshState = rememberPullRefreshState(
        refreshing = isRefreshing,
        onRefresh = {
            if (account == null) return@rememberPullRefreshState
            scope.launch {
                isRefreshing = true
                runCatching { TiebaIMClient.syncNow() }
                    .onFailure { context.toastShort(it.message ?: "私信同步失败") }
                isRefreshing = false
            }
        }
    )

    deleteTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text(text = "删除本地会话") },
            text = { Text(text = "确定删除与「${target.displayName}」的本地聊天记录吗？") },
            confirmButton = {
                TextButton(
                    onClick = {
                        TiebaIMClient.deleteConversation(target.peerUid)
                        deleteTarget = null
                    }
                ) {
                    Text(text = "删除", color = BadgeRed)
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) {
                    Text(text = "取消")
                }
            }
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .pullRefresh(pullRefreshState)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            when (val state = connectionState) {
                is TiebaIMConnectionState.Connecting -> {
                    Surface(
                        color = ExtendedTheme.colors.chip,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 6.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(14.dp),
                                strokeWidth = 2.dp,
                                color = ExtendedTheme.colors.primary,
                            )
                            Text(
                                text = "正在连接贴吧私信服务…",
                                fontSize = 12.sp,
                                color = ExtendedTheme.colors.textSecondary,
                            )
                        }
                    }
                }
                is TiebaIMConnectionState.Failed -> {
                    Surface(
                        color = ExtendedTheme.colors.chip,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 6.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = state.message,
                                fontSize = 12.sp,
                                color = ExtendedTheme.colors.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            TextButton(
                                onClick = {
                                    scope.launch {
                                        isRefreshing = true
                                        runCatching { TiebaIMClient.syncNow() }
                                        isRefreshing = false
                                    }
                                }
                            ) {
                                Text(text = "重试", fontSize = 12.sp)
                            }
                        }
                    }
                }
                else -> Unit
            }

            if (account == null) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "请先登录后查看私信",
                        color = ExtendedTheme.colors.textSecondary,
                        fontSize = 14.sp,
                    )
                }
            } else if (conversations.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.padding(24.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.ChatBubbleOutline,
                            contentDescription = null,
                            tint = ExtendedTheme.colors.textSecondary,
                            modifier = Modifier.size(44.dp),
                        )
                        Text(
                            text = "暂无私信会话",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Medium,
                            color = ExtendedTheme.colors.text,
                        )
                        Text(
                            text = "可在用户主页点击「私信」发起聊天，或下拉同步新私信",
                            fontSize = 13.sp,
                            color = ExtendedTheme.colors.textSecondary,
                        )
                        TextButton(
                            onClick = {
                                scope.launch {
                                    isRefreshing = true
                                    runCatching { TiebaIMClient.syncNow() }
                                        .onFailure { context.toastShort(it.message ?: "同步失败") }
                                    isRefreshing = false
                                }
                            }
                        ) {
                            Text(text = "立即同步")
                        }
                    }
                }
            } else {
                LazyColumn(
                    state = listState,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    items(
                        items = conversations,
                        key = { "${it.ownerUid}_${it.peerUid}" },
                    ) { conv ->
                        Surface(
                            color = ExtendedTheme.colors.subtleCardSurface,
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(0.5.dp, ExtendedTheme.colors.cardBorderColor),
                            elevation = 0.dp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .combinedClickable(
                                    onClick = {
                                        navigator.navigate(
                                            ChatPageDestination(
                                                peerUid = conv.peerUid,
                                                peerName = conv.displayName,
                                                peerPortrait = conv.peerPortrait,
                                            )
                                        )
                                    },
                                    onLongClick = { deleteTarget = conv },
                                )
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 12.dp)
                            ) {
                                Avatar(
                                    data = StringUtil.getAvatarUrl(conv.peerPortrait),
                                    size = Sizes.Medium,
                                    contentDescription = conv.displayName,
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(
                                            text = conv.displayName,
                                            fontSize = 15.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = ExtendedTheme.colors.text,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f),
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = formatDMTime(conv.lastTime),
                                            fontSize = 11.sp,
                                            color = ExtendedTheme.colors.textSecondary,
                                        )
                                    }
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(
                                            text = conv.lastPreview.ifEmpty { "开始聊天" },
                                            fontSize = 13.sp,
                                            color = ExtendedTheme.colors.textSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f),
                                        )
                                        if (conv.unreadCount > 0) {
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Box(
                                                contentAlignment = Alignment.Center,
                                                modifier = Modifier
                                                    .widthIn(min = 19.dp)
                                                    .height(19.dp)
                                                    .clip(CircleShape)
                                                    .background(BadgeRed)
                                                    .padding(horizontal = 5.dp)
                                            ) {
                                                Text(
                                                    text = if (conv.unreadCount > 99) "99+" else conv.unreadCount.toString(),
                                                    color = Color.White,
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.Bold,
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        PullRefreshIndicator(
            refreshing = isRefreshing,
            state = pullRefreshState,
            modifier = Modifier.align(Alignment.TopCenter),
            backgroundColor = ExtendedTheme.colors.pullRefreshIndicator,
            contentColor = ExtendedTheme.colors.primary,
        )
    }
}

private fun formatDMTime(seconds: Long): String {
    if (seconds <= 0L) return ""
    val now = System.currentTimeMillis()
    val ms = if (seconds > 100_000_000_000L) seconds else seconds * 1000L
    val diffSec = (now - ms) / 1000L
    if (diffSec < 60L) return "刚刚"
    val cal = Calendar.getInstance()
    val todayYear = cal.get(Calendar.YEAR)
    val todayDay = cal.get(Calendar.DAY_OF_YEAR)
    cal.timeInMillis = ms
    val msgYear = cal.get(Calendar.YEAR)
    val msgDay = cal.get(Calendar.DAY_OF_YEAR)
    return when {
        msgYear == todayYear && msgDay == todayDay ->
            SimpleDateFormat("HH:mm", Locale.CHINA).format(Date(ms))
        msgYear == todayYear && todayDay - msgDay == 1 ->
            "昨天"
        msgYear == todayYear ->
            SimpleDateFormat("MM-dd", Locale.CHINA).format(Date(ms))
        else ->
            SimpleDateFormat("yy/MM/dd", Locale.CHINA).format(Date(ms))
    }
}
