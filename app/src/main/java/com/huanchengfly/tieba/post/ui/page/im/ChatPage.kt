package com.huanchengfly.tieba.post.ui.page.im

import android.content.Context
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.CircularProgressIndicator
import androidx.compose.material.ExperimentalMaterialApi
import androidx.compose.material.Icon
import androidx.compose.material.IconButton
import androidx.compose.material.MaterialTheme
import androidx.compose.material.Surface
import androidx.compose.material.Text
import androidx.compose.material.TextField
import androidx.compose.material.TextFieldDefaults
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.outlined.EmojiEmotions
import androidx.compose.material.icons.outlined.GppMaybe
import androidx.compose.material.icons.outlined.InsertPhoto
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Person
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.github.panpf.sketch.compose.AsyncImage
import com.github.panpf.sketch.fetch.newFileUri
import com.google.accompanist.drawablepainter.rememberDrawablePainter
import com.huanchengfly.tieba.post.arch.GlobalEvent
import com.huanchengfly.tieba.post.arch.emitGlobalEvent
import com.huanchengfly.tieba.post.arch.onGlobalEvent
import com.huanchengfly.tieba.post.im.TiebaDMMessage
import com.huanchengfly.tieba.post.im.TiebaDMSendState
import com.huanchengfly.tieba.post.im.TiebaIMClient
import com.huanchengfly.tieba.post.models.PhotoViewData
import com.huanchengfly.tieba.post.models.PicItem
import com.huanchengfly.tieba.post.toastShort
import com.huanchengfly.tieba.post.ui.common.theme.compose.ExtendedTheme
import com.huanchengfly.tieba.post.ui.page.ProvideNavigator
import com.huanchengfly.tieba.post.ui.page.destinations.UserProfilePageDestination
import com.huanchengfly.tieba.post.ui.widgets.compose.ActionItem
import com.huanchengfly.tieba.post.ui.widgets.compose.Avatar
import com.huanchengfly.tieba.post.ui.widgets.compose.BackNavigationIcon
import com.huanchengfly.tieba.post.ui.widgets.compose.EmoticonText
import com.huanchengfly.tieba.post.ui.widgets.compose.InteractionDisclaimerDialog
import com.huanchengfly.tieba.post.ui.widgets.compose.MyScaffold
import com.huanchengfly.tieba.post.ui.widgets.compose.NetworkImage
import com.huanchengfly.tieba.post.ui.widgets.compose.Sizes
import com.huanchengfly.tieba.post.ui.widgets.compose.TiebaInteractionDisclaimer
import com.huanchengfly.tieba.post.ui.widgets.compose.TitleCentredToolbar
import com.huanchengfly.tieba.post.utils.AccountUtil.LocalAccount
import com.huanchengfly.tieba.post.utils.EmoticonManager
import com.huanchengfly.tieba.post.utils.PickMediasRequest
import com.huanchengfly.tieba.post.utils.StringUtil
import com.ramcosta.composedestinations.annotation.Destination
import com.ramcosta.composedestinations.navigation.DestinationsNavigator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

@OptIn(ExperimentalMaterialApi::class)
@Destination
@Composable
fun ChatPage(
    peerUid: Long,
    peerName: String = "",
    peerPortrait: String = "",
    navigator: DestinationsNavigator,
) {
    val context = LocalContext.current
    val account = LocalAccount.current
    val scope = rememberCoroutineScope()
    val pickerId = remember { "dm_img_${UUID.randomUUID()}" }

    var messages by remember { mutableStateOf(TiebaIMClient.messages(peerUid)) }
    var conv by remember { mutableStateOf(TiebaIMClient.conversation(peerUid)) }
    var inputText by remember { mutableStateOf("") }
    var showEmoticonPanel by remember { mutableStateOf(false) }
    var showReadOnlyDisclaimer by remember { mutableStateOf(false) }
    var pendingActionAfterDisclaimer by remember { mutableStateOf<(() -> Unit)?>(null) }
    val listState = rememberLazyListState()

    if (showReadOnlyDisclaimer) {
        InteractionDisclaimerDialog(
            mandatory = false,
            onDismiss = { showReadOnlyDisclaimer = false },
        )
    }

    pendingActionAfterDisclaimer?.let { pending ->
        InteractionDisclaimerDialog(
            mandatory = true,
            onDismiss = { pendingActionAfterDisclaimer = null },
            onAccepted = {
                pendingActionAfterDisclaimer = null
                pending()
            },
        )
    }

    val resolvedName = remember(conv, peerName, peerUid) {
        conv?.displayName?.takeIf { it.isNotBlank() && it != "用户 $peerUid" }
            ?: peerName.trim().ifEmpty { "用户 $peerUid" }
    }
    val resolvedPortrait = remember(conv, peerPortrait) {
        conv?.peerPortrait?.takeIf { it.isNotBlank() } ?: peerPortrait
    }

    DisposableEffect(peerUid) {
        TiebaIMClient.activeChatPeerUid = peerUid
        TiebaIMClient.ensureConversationMetadata(peerUid, peerName, peerPortrait)
        TiebaIMClient.markConversationRead(peerUid)
        TiebaIMClient.connectAndSyncIfNeeded(forceSync = true)
        onDispose {
            if (TiebaIMClient.activeChatPeerUid == peerUid) {
                TiebaIMClient.activeChatPeerUid = null
            }
        }
    }

    LaunchedEffect(peerUid) {
        messages = TiebaIMClient.messages(peerUid)
        conv = TiebaIMClient.conversation(peerUid)
        if (messages.isNotEmpty()) {
            listState.scrollToItem(messages.lastIndex)
        }
        TiebaIMClient.messageUpdates.collect { changedPeer ->
            if (changedPeer == null || changedPeer == peerUid) {
                val updated = TiebaIMClient.messages(peerUid)
                val grew = updated.size > messages.size
                messages = updated
                conv = TiebaIMClient.conversation(peerUid)
                if (grew && updated.isNotEmpty()) {
                    listState.animateScrollToItem(updated.lastIndex)
                }
            }
        }
    }

    onGlobalEvent<GlobalEvent.SelectedImages>(
        coroutineScope = scope,
        filter = { it.id == pickerId }
    ) { event ->
        val uri = event.images.firstOrNull() ?: return@onGlobalEvent
        scope.launch {
            val filePath = copyUriToTempFile(context, uri)
            if (filePath == null) {
                context.toastShort("读取所选图片失败")
                return@launch
            }
            runCatching {
                TiebaIMClient.sendImage(
                    toUid = peerUid,
                    peerName = resolvedName,
                    peerPortrait = resolvedPortrait,
                    localFilePath = filePath,
                )
            }.onFailure {
                context.toastShort(it.message ?: "发送图片失败")
            }
        }
    }

    ProvideNavigator(navigator = navigator) {
        MyScaffold(
            backgroundColor = Color.Transparent,
            topBar = {
                TitleCentredToolbar(
                    title = {
                        Text(
                            text = resolvedName,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.h6,
                        )
                    },
                    navigationIcon = {
                        BackNavigationIcon(onBackPressed = { navigator.navigateUp() })
                    },
                    actions = {
                        ActionItem(
                            icon = Icons.Outlined.GppMaybe,
                            contentDescription = "发帖、回复与私信免责声明"
                        ) {
                            showEmoticonPanel = false
                            showReadOnlyDisclaimer = true
                        }
                        ActionItem(
                            icon = Icons.Rounded.Person,
                            contentDescription = "用户主页"
                        ) {
                            navigator.navigate(UserProfilePageDestination(peerUid))
                        }
                    }
                )
            },
            modifier = Modifier
                .fillMaxSize()
                .imePadding()
                .navigationBarsPadding(),
        ) { paddingValues ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues)
            ) {
                LazyColumn(
                    state = listState,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                ) {
                    items(
                        items = messages,
                        key = { it.localId },
                    ) { msg ->
                        val isPeerRead = msg.isOutgoing &&
                            msg.sendState == TiebaDMSendState.SENT &&
                            msg.msgId > 0L &&
                            (conv?.peerReadMsgId ?: 0L) >= msg.msgId
                        ChatMessageRow(
                            message = msg,
                            myPortrait = account?.portrait.orEmpty(),
                            peerPortrait = resolvedPortrait,
                            isPeerRead = isPeerRead,
                            onPeerAvatarClick = {
                                navigator.navigate(UserProfilePageDestination(peerUid))
                            },
                            onRetry = {
                                scope.launch {
                                    runCatching { TiebaIMClient.retryFailedMessage(msg) }
                                        .onFailure { context.toastShort(it.message ?: "重发失败") }
                                }
                            },
                        )
                    }
                }

                // 底部输入条
                Surface(
                    color = ExtendedTheme.colors.bottomBar,
                    elevation = 4.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp, vertical = 6.dp)
                        ) {
                            val triggerPickImage = {
                                showEmoticonPanel = false
                                scope.emitGlobalEvent(
                                    GlobalEvent.StartSelectImages(
                                        id = pickerId,
                                        maxCount = 1,
                                        mediaType = PickMediasRequest.ImageOnly,
                                    )
                                )
                            }
                            IconButton(
                                onClick = {
                                    if (TiebaInteractionDisclaimer.isAccepted(context)) {
                                        triggerPickImage()
                                    } else {
                                        showEmoticonPanel = false
                                        pendingActionAfterDisclaimer = triggerPickImage
                                    }
                                }
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.InsertPhoto,
                                    contentDescription = "发送图片",
                                    tint = ExtendedTheme.colors.textSecondary,
                                )
                            }
                            IconButton(onClick = { showEmoticonPanel = !showEmoticonPanel }) {
                                Icon(
                                    imageVector = Icons.Outlined.EmojiEmotions,
                                    contentDescription = "贴吧表情",
                                    tint = if (showEmoticonPanel) ExtendedTheme.colors.primary else ExtendedTheme.colors.textSecondary,
                                )
                            }
                            TextField(
                                value = inputText,
                                onValueChange = { inputText = it },
                                placeholder = {
                                    Text(
                                        text = "发私信…",
                                        fontSize = 14.sp,
                                        color = ExtendedTheme.colors.textSecondary,
                                    )
                                },
                                maxLines = 4,
                                colors = TextFieldDefaults.textFieldColors(
                                    textColor = ExtendedTheme.colors.text,
                                    backgroundColor = ExtendedTheme.colors.chip,
                                    focusedIndicatorColor = Color.Transparent,
                                    unfocusedIndicatorColor = Color.Transparent,
                                ),
                                shape = RoundedCornerShape(20.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(horizontal = 4.dp)
                            )
                            val triggerSendText = {
                                val content = inputText.trim()
                                if (content.isNotEmpty()) {
                                    inputText = ""
                                    showEmoticonPanel = false
                                    scope.launch {
                                        runCatching {
                                            TiebaIMClient.sendText(
                                                toUid = peerUid,
                                                peerName = resolvedName,
                                                peerPortrait = resolvedPortrait,
                                                text = content,
                                            )
                                        }.onFailure {
                                            context.toastShort(it.message ?: "发送失败")
                                        }
                                    }
                                }
                            }
                            IconButton(
                                enabled = inputText.isNotBlank(),
                                onClick = {
                                    if (TiebaInteractionDisclaimer.isAccepted(context)) {
                                        triggerSendText()
                                    } else {
                                        showEmoticonPanel = false
                                        pendingActionAfterDisclaimer = triggerSendText
                                    }
                                }
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.Send,
                                    contentDescription = "发送",
                                    tint = if (inputText.isNotBlank()) ExtendedTheme.colors.primary else ExtendedTheme.colors.textSecondary,
                                )
                            }
                        }

                        AnimatedVisibility(visible = showEmoticonPanel) {
                            val emoticons = remember { EmoticonManager.getAllEmoticon() }
                            LazyVerticalGrid(
                                columns = GridCells.Adaptive(44.dp),
                                contentPadding = PaddingValues(8.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(210.dp)
                                    .background(ExtendedTheme.colors.background)
                            ) {
                                items(emoticons, key = { it.id }) { emo ->
                                    val drawable = remember(emo.id) {
                                        EmoticonManager.getEmoticonDrawable(context, emo.id)
                                    }
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .size(44.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .clickable {
                                                inputText += "#(${emo.name})"
                                            }
                                            .padding(6.dp)
                                    ) {
                                        if (drawable != null) {
                                            Image(
                                                painter = rememberDrawablePainter(drawable = drawable),
                                                contentDescription = emo.name,
                                                modifier = Modifier.size(30.dp),
                                            )
                                        } else {
                                            Text(text = emo.name, fontSize = 11.sp, maxLines = 1)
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
}

@Composable
private fun ChatMessageRow(
    message: TiebaDMMessage,
    myPortrait: String,
    peerPortrait: String,
    isPeerRead: Boolean,
    onPeerAvatarClick: () -> Unit,
    onRetry: () -> Unit,
) {
    val isOut = message.isOutgoing
    val bubbleColor = if (isOut) ExtendedTheme.colors.primary else ExtendedTheme.colors.card
    val textColor = if (isOut) Color.White else ExtendedTheme.colors.text
    val timeText = remember(message.createTime) { formatBubbleTime(message.createTime) }

    Column(
        horizontalAlignment = if (isOut) Alignment.End else Alignment.Start,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            verticalAlignment = Alignment.Top,
            horizontalArrangement = if (isOut) Arrangement.End else Arrangement.Start,
            modifier = Modifier.fillMaxWidth()
        ) {
            if (!isOut) {
                Avatar(
                    data = StringUtil.getAvatarUrl(peerPortrait),
                    size = Sizes.Small,
                    contentDescription = null,
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable(onClick = onPeerAvatarClick)
                )
                Spacer(modifier = Modifier.width(8.dp))
            }

            if (isOut) {
                when (message.sendState) {
                    TiebaDMSendState.SENDING -> {
                        CircularProgressIndicator(
                            modifier = Modifier
                                .padding(end = 6.dp, top = 8.dp)
                                .size(16.dp),
                            strokeWidth = 2.dp,
                            color = ExtendedTheme.colors.primary,
                        )
                    }
                    TiebaDMSendState.FAILED -> {
                        IconButton(
                            onClick = onRetry,
                            modifier = Modifier.size(30.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ErrorOutline,
                                contentDescription = "重试发送",
                                tint = Color(0xFFFF3B30),
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                    TiebaDMSendState.SENT -> Unit
                }
            }

            if (message.isImage) {
                val remotePreview = message.imageUrl.ifEmpty { message.bigImageUrl }
                val remoteOrigin = message.bigImageUrl.ifEmpty { message.imageUrl }
                val imageModifier = Modifier
                    .widthIn(min = 120.dp, max = 220.dp)
                    .height(180.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(ExtendedTheme.colors.chip)
                if (remotePreview.isNotEmpty()) {
                    NetworkImage(
                        imageUri = remotePreview,
                        contentDescription = "私信图片",
                        contentScale = ContentScale.Crop,
                        modifier = imageModifier,
                        photoViewData = PhotoViewData(
                            picItems = listOf(
                                PicItem(
                                    picId = message.localId,
                                    picIndex = 0,
                                    url = remotePreview,
                                    originUrl = remoteOrigin,
                                    showOriginBtn = false,
                                    originSize = 0,
                                )
                            ),
                            index = 0,
                        ),
                        enablePreview = true,
                    )
                } else if (message.localImagePath.isNotEmpty()) {
                    AsyncImage(
                        imageUri = newFileUri(message.localImagePath),
                        contentDescription = "正在发送图片",
                        contentScale = ContentScale.Crop,
                        modifier = imageModifier,
                    )
                }
            } else {
                Surface(
                    color = bubbleColor,
                    shape = RoundedCornerShape(
                        topStart = if (isOut) 16.dp else 4.dp,
                        topEnd = if (isOut) 4.dp else 16.dp,
                        bottomStart = 16.dp,
                        bottomEnd = 16.dp,
                    ),
                    modifier = Modifier.widthIn(max = 260.dp)
                ) {
                    EmoticonText(
                        text = message.displayText.ifEmpty { message.previewSummary },
                        color = textColor,
                        fontSize = 15.sp,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)
                    )
                }
            }

            if (isOut) {
                Spacer(modifier = Modifier.width(8.dp))
                Avatar(
                    data = StringUtil.getAvatarUrl(myPortrait),
                    size = Sizes.Small,
                    contentDescription = null,
                )
            }
        }

        val statusSuffix = when {
            isOut && message.sendState == TiebaDMSendState.FAILED -> " · 发送失败，点感叹号重试"
            isOut && isPeerRead -> " · 已读"
            else -> ""
        }
        if (timeText.isNotEmpty() || statusSuffix.isNotEmpty()) {
            Text(
                text = "$timeText$statusSuffix",
                fontSize = 10.sp,
                color = if (message.sendState == TiebaDMSendState.FAILED) Color(0xFFFF3B30) else ExtendedTheme.colors.textSecondary,
                modifier = Modifier.padding(
                    start = if (isOut) 0.dp else 44.dp,
                    end = if (isOut) 44.dp else 0.dp,
                    top = 3.dp,
                )
            )
        }
    }
}

private fun formatBubbleTime(seconds: Long): String {
    if (seconds <= 0L) return ""
    val ms = if (seconds > 100_000_000_000L) seconds else seconds * 1000L
    return SimpleDateFormat("MM-dd HH:mm", Locale.CHINA).format(Date(ms))
}

private suspend fun copyUriToTempFile(context: Context, uri: Uri): String? = withContext(Dispatchers.IO) {
    runCatching {
        val dir = File(context.cacheDir, "dm_uploads").apply { mkdirs() }
        val target = File(dir, "dm_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(6)}.jpg")
        context.contentResolver.openInputStream(uri)?.use { input ->
            target.outputStream().use { output -> input.copyTo(output) }
        } ?: return@withContext null
        target.absolutePath
    }.getOrNull()
}
