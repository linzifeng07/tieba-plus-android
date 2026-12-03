package com.huanchengfly.tieba.post.ui.widgets.compose

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Icon
import androidx.compose.material.Surface
import androidx.compose.material.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CropSquare
import androidx.compose.material.icons.outlined.ViewSidebar
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.HasDefaultViewModelProviderFactory
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.viewmodel.CreationExtras
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import com.huanchengfly.tieba.post.api.models.protos.ThreadInfo
import com.huanchengfly.tieba.post.arch.BaseComposeActivity.Companion.LocalWindowSizeClass
import com.huanchengfly.tieba.post.ui.common.theme.compose.ExtendedTheme
import com.huanchengfly.tieba.post.ui.common.windowsizeclass.WindowSizeClass
import com.huanchengfly.tieba.post.ui.page.LocalNavigator
import com.huanchengfly.tieba.post.ui.page.thread.ThreadPageContent

object WideScreenSplitDefaults {
    const val PREF_KEY = "wideScreenSplitEnabled"

    /** 贴吧页（无左侧导航栏）启用左右分栏的最小画布宽度，与 iOS 660pt 完全对齐。 */
    val ForumSplitMinWidth: Dp = 660.dp

    /** 动态页（左侧已有 72dp NavigationRail）启用左右分栏的最小内容区宽度。 */
    val ExploreSplitMinWidth: Dp = 600.dp

    /** 防止直板手机横屏（高度通常 360-410dp）误触发平板分栏。 */
    val SplitMinHeight: Dp = 480.dp

    /** 参考 IT 之家与 iOS 端排布：左栏占 42%，限制在 310–420dp（窄平板竖屏下按 44% 上限平滑收窄）。 */
    fun computeLeftWidth(totalWidth: Dp): Dp {
        val minLeft = minOf(310.dp, totalWidth * 0.44f)
        return (totalWidth * 0.42f).coerceIn(minLeft, 420.dp)
    }
}

@Immutable
data class SplitThreadTarget(
    val threadId: Long,
    val forumId: Long? = null,
    val postId: Long = 0L,
    val threadInfo: ThreadInfo? = null,
    val scrollToReply: Boolean = false,
    val forumName: String? = null,
) {
    val sessionKey: String
        get() = "${threadId}_${postId}_${scrollToReply}"
}

/**
 * 由外层分栏容器提供给内部列表（推荐/关注/热榜/吧内列表）的稳定回调。
 * 使用 `staticCompositionLocalOf` 避免右侧帖子切换时触发左侧整棵列表树重组。
 */
val LocalSplitThreadOpener = staticCompositionLocalOf<((SplitThreadTarget) -> Boolean)?> { null }

/**
 * 当前右侧分栏正在阅读的帖子 ID，供左侧列表卡片做轻量化选中态标记。
 */
val LocalActiveSplitThreadId = compositionLocalOf<Long?> { null }

/**
 * 独立绘制的左栏选中态高亮叠加层：
 * 将 `LocalActiveSplitThreadId` 的读取完全隔离在此轻量 Composable 内，
 * 切换右侧帖子时不会触发左侧 `FeedCard` 的任何重组，兼顾大屏双栏视觉反馈与 0 卡顿性能。
 */
@Composable
fun SplitSelectionOverlay(
    threadId: Long,
    modifier: Modifier = Modifier,
) {
    val activeId = LocalActiveSplitThreadId.current
    if (activeId == null || activeId != threadId) return
    val accent = ExtendedTheme.colors.primary
    Box(
        modifier = modifier
            .background(accent.copy(alpha = if (ExtendedTheme.colors.isNightMode) 0.10f else 0.06f))
    ) {
        Box(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .width(3.dp)
                .fillMaxHeight()
                .background(accent)
        )
    }
}

/**
 * 独立 ViewModelStoreOwner：让分栏右侧内嵌的 `ThreadPage` 拥有专属 ViewModelStore，
 * 切帖或关闭分栏时通过 `DisposableEffect` 立即 `clear()`，彻底杜绝长时间刷帖引起的内存堆积与 GC 卡顿。
 */
class SplitDetailViewModelStoreOwner(
    private val parent: ViewModelStoreOwner?,
) : ViewModelStoreOwner, HasDefaultViewModelProviderFactory {
    override val viewModelStore: ViewModelStore = ViewModelStore()

    override val defaultViewModelProviderFactory: ViewModelProvider.Factory
        get() = (parent as? HasDefaultViewModelProviderFactory)?.defaultViewModelProviderFactory
            ?: ViewModelProvider.NewInstanceFactory()

    override val defaultViewModelCreationExtras: CreationExtras
        get() = (parent as? HasDefaultViewModelProviderFactory)?.defaultViewModelCreationExtras
            ?: CreationExtras.Empty
}

/**
 * 宽屏「自动双列 ↔ 点击单列」切换胶囊（对齐 iOS v2.2.0-plus.6 动态页顶栏胶囊）。
 * 宽屏单栏态显示图标 + 文字；进入左右分栏后左栏自动收敛为紧凑图标胶囊；窄屏不渲染。
 */
@Composable
fun SplitModeToggleChip(
    splitEnabled: Boolean,
    compact: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isNight = ExtendedTheme.colors.isNightMode
    val activeTint = ExtendedTheme.colors.primary
    val inactiveTint = ExtendedTheme.colors.onTopBar.copy(alpha = 0.72f)
    val contentColor = if (splitEnabled) activeTint else inactiveTint
    val surfaceBg = if (splitEnabled) {
        activeTint.copy(alpha = if (isNight) 0.18f else 0.12f)
    } else {
        ExtendedTheme.colors.onTopBar.copy(alpha = if (isNight) 0.10f else 0.06f)
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
        modifier = modifier
            .height(30.dp)
            .clip(RoundedCornerShape(100))
            .background(surfaceBg)
            .border(
                width = 0.5.dp,
                color = contentColor.copy(alpha = 0.24f),
                shape = RoundedCornerShape(100),
            )
            .debounceClickable(onClick = onClick)
            .padding(
                start = if (compact) 8.dp else 10.dp,
                end = if (compact) 8.dp else 11.dp,
            ),
    ) {
        Icon(
            imageVector = if (splitEnabled) Icons.Outlined.ViewSidebar else Icons.Outlined.CropSquare,
            contentDescription = if (splitEnabled) {
                "当前为自动双列分栏（新版），点击切换为点击单列（旧版）"
            } else {
                "当前为点击单列（旧版），点击切换为自动双列分栏（新版）"
            },
            tint = contentColor,
            modifier = Modifier.size(15.dp),
        )
        if (!compact) {
            Spacer(modifier = Modifier.width(5.dp))
            Text(
                text = if (splitEnabled) "自动双列" else "点击单列",
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = contentColor,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

/**
 * 右侧分栏帖子顶部操作条（对齐 iOS `TiebaExploreSplitViewController` & `TiebaForumSplitViewController`）：
 * - 左侧（动态分栏时显示）：所属贴吧快捷胶囊 `{forumName}吧 >`，点击直达该吧；
 * - 右侧：两个 36dp 圆形胶囊按钮——「全屏阅读 / 恢复左右分栏」与「关闭帖子」。
 */
@Composable
fun SplitThreadTopBar(
    forumName: String?,
    forumAvatar: String?,
    showForumChip: Boolean,
    canShowSplit: Boolean,
    isExpanded: Boolean,
    onForumClick: () -> Unit,
    onToggleExpanded: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isNight = ExtendedTheme.colors.isNightMode
    val pillBg = ExtendedTheme.colors.onTopBar.copy(alpha = if (isNight) 0.12f else 0.06f)
    val pillBorder = ExtendedTheme.colors.divider.copy(alpha = 0.45f)
    val iconTint = ExtendedTheme.colors.onTopBar
    val normalizedForum = remember(forumName) {
        val trimmed = forumName.orEmpty().trim()
        if (trimmed.endsWith("吧") && trimmed.length > 1) trimmed.dropLast(1) else trimmed
    }

    Surface(
        color = ExtendedTheme.colors.topBar,
        elevation = 0.dp,
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .height(52.dp)
                .padding(horizontal = 14.dp),
        ) {
            if (showForumChip && normalizedForum.isNotEmpty()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .height(34.dp)
                        .widthIn(max = 220.dp)
                        .clip(RoundedCornerShape(100))
                        .background(pillBg)
                        .border(0.5.dp, pillBorder, RoundedCornerShape(100))
                        .debounceClickable(onClick = onForumClick)
                        .padding(start = if (!forumAvatar.isNullOrBlank()) 5.dp else 12.dp, end = 8.dp),
                ) {
                    if (!forumAvatar.isNullOrBlank()) {
                        Avatar(
                            data = forumAvatar,
                            size = 24.dp,
                            contentDescription = normalizedForum,
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                    }
                    Text(
                        text = "${normalizedForum}吧",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = iconTint,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(modifier = Modifier.width(2.dp))
                    Icon(
                        imageVector = Icons.Rounded.ChevronRight,
                        contentDescription = null,
                        tint = iconTint.copy(alpha = 0.72f),
                        modifier = Modifier.size(16.dp),
                    )
                }
            }

            Spacer(modifier = Modifier.weight(1f))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (canShowSplit) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(pillBg)
                            .border(0.5.dp, pillBorder, CircleShape)
                            .debounceClickable(onClick = onToggleExpanded),
                    ) {
                        Icon(
                            imageVector = if (isExpanded) Icons.Outlined.ViewSidebar else Icons.Rounded.OpenInFull,
                            contentDescription = if (isExpanded) "恢复左右分栏" else "全屏阅读",
                            tint = iconTint,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(pillBg)
                        .border(0.5.dp, pillBorder, CircleShape)
                        .debounceClickable(onClick = onClose),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "关闭帖子",
                        tint = iconTint,
                        modifier = Modifier.size(19.dp),
                    )
                }
            }
        }
    }
}

/**
 * 防卡顿大屏左右分栏布局：
 * 1. 左栏宽度一步切换（不做逐帧宽度动画），避免 `LazyColumn` 在动画期间每帧全量重新测量和文字折行导致掉帧；
 * 2. 右栏入场与切帖仅在 GPU `graphicsLayer` 层执行轻量平移动画与淡入；
 * 3. 全屏阅读或中途折叠窄屏时，左栏保活于不透明右栏底层（零重建、零丢滚动位置）；
 * 4. 为左栏与右栏各自注入精准的 `LocalWindowSizeClass`，确保左栏卡片贴边满宽、右栏图片按实际右栏宽度自适应；
 * 5. 原生处理返回键与平板外接键盘 `ESC` 键关闭右侧帖子。
 */
@Composable
fun WideScreenSplitLayout(
    activeTarget: SplitThreadTarget?,
    splitMinWidth: Dp,
    isDetailExpanded: Boolean,
    showForumChipInDetail: Boolean,
    scrollToTopTrigger: Int,
    onCanShowSplitChanged: (Boolean) -> Unit,
    onToggleExpanded: () -> Unit,
    onCloseDetail: (refreshParent: Boolean) -> Unit,
    onForumInfoResolved: ((forumName: String, forumId: Long) -> Unit)? = null,
    masterContent: @Composable (canShowSplit: Boolean, isSplitActive: Boolean) -> Unit,
) {
    val navigator = LocalNavigator.current
    val parentViewModelStoreOwner = LocalViewModelStoreOwner.current
    val density = LocalDensity.current

    BackHandler(enabled = activeTarget != null) {
        onCloseDetail(false)
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .onPreviewKeyEvent { keyEvent ->
                if (activeTarget != null &&
                    keyEvent.type == KeyEventType.KeyUp &&
                    keyEvent.key == Key.Escape
                ) {
                    onCloseDetail(false)
                    true
                } else {
                    false
                }
            }
    ) {
        val totalWidth = maxWidth
        val totalHeight = maxHeight
        val canShowSplit = totalWidth >= splitMinWidth && totalHeight >= WideScreenSplitDefaults.SplitMinHeight

        LaunchedEffect(canShowSplit) {
            onCanShowSplitChanged(canShowSplit)
        }

        val hasDetail = activeTarget != null
        val isSplitActive = hasDetail && canShowSplit && !isDetailExpanded
        val isDetailFullScreen = hasDetail && (!canShowSplit || isDetailExpanded)

        val leftWidth = remember(totalWidth) {
            WideScreenSplitDefaults.computeLeftWidth(totalWidth)
        }
        val dividerWidth = 1.dp

        // 记录左栏在非全屏覆盖时的宽度：进入全屏阅读时保持左栏原宽不变，避免无意义的后台重测
        var rememberedLeftWidth by remember { mutableStateOf(totalWidth) }
        val targetMasterWidth = when {
            isSplitActive -> leftWidth
            isDetailFullScreen -> rememberedLeftWidth.coerceAtMost(totalWidth)
            else -> totalWidth
        }
        if (!isDetailFullScreen) {
            rememberedLeftWidth = targetMasterWidth
        }

        val masterWindowSizeClass = remember(targetMasterWidth, totalHeight) {
            WindowSizeClass.fromSize(DpSize(targetMasterWidth, totalHeight))
        }

        val detailWidth = if (isDetailFullScreen) {
            totalWidth
        } else {
            (totalWidth - leftWidth - dividerWidth).coerceAtLeast(0.dp)
        }
        val detailWindowSizeClass = remember(detailWidth, totalHeight) {
            WindowSizeClass.fromSize(DpSize(detailWidth, totalHeight))
        }

        // 仅 GPU 层入场与切帖淡入动画，绝不触发布局重测
        val enterProgress = remember { Animatable(1f) }
        val slideOffsetPx = with(density) { 42.dp.toPx() }
        var previousHasDetail by remember { mutableStateOf(false) }

        LaunchedEffect(activeTarget?.sessionKey, hasDetail) {
            if (!hasDetail) {
                previousHasDetail = false
                enterProgress.snapTo(1f)
            } else if (!previousHasDetail) {
                previousHasDetail = true
                enterProgress.snapTo(0f)
                enterProgress.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing)
                )
            } else {
                enterProgress.snapTo(0.35f)
                enterProgress.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = 140, easing = FastOutSlowInEasing)
                )
            }
        }

        // 左侧列表容器：始终留在同一组合槽位，不销毁、不丢滚动位置
        Box(
            modifier = Modifier
                .width(targetMasterWidth)
                .fillMaxHeight()
                .align(Alignment.TopStart)
        ) {
            CompositionLocalProvider(
                LocalWindowSizeClass provides masterWindowSizeClass,
                LocalActiveSplitThreadId provides activeTarget?.threadId,
            ) {
                masterContent(canShowSplit, isSplitActive)
            }
        }

        // 中缝发丝分割线（仅左右分栏同显时绘制）
        if (isSplitActive) {
            Box(
                modifier = Modifier
                    .padding(start = leftWidth)
                    .width(dividerWidth)
                    .fillMaxHeight()
                    .background(ExtendedTheme.colors.divider)
                    .align(Alignment.TopStart)
            )
        }

        // 右侧帖子详情容器
        if (activeTarget != null) {
            Box(
                modifier = Modifier
                    .padding(start = if (isDetailFullScreen) 0.dp else leftWidth + dividerWidth)
                    .width(detailWidth)
                    .fillMaxHeight()
                    .align(Alignment.TopStart)
                    .graphicsLayer {
                        val p = enterProgress.value
                        alpha = p
                        translationX = if (isDetailFullScreen) 0f else (1f - p) * slideOffsetPx
                    }
                    .background(ExtendedTheme.colors.background)
                    // 全屏覆盖态拦截底层触摸，防止事件穿透到左栏
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {}
                    )
            ) {
                val sessionKey = activeTarget.sessionKey
                key(sessionKey) {
                    val detailOwner = remember(sessionKey, parentViewModelStoreOwner) {
                        SplitDetailViewModelStoreOwner(parentViewModelStoreOwner)
                    }
                    DisposableEffect(detailOwner) {
                        onDispose {
                            detailOwner.viewModelStore.clear()
                        }
                    }
                    CompositionLocalProvider(
                        LocalViewModelStoreOwner provides detailOwner,
                        LocalWindowSizeClass provides detailWindowSizeClass,
                    ) {
                        ThreadPageContent(
                            threadId = activeTarget.threadId,
                            navigator = navigator,
                            forumId = activeTarget.forumId,
                            postId = activeTarget.postId,
                            threadInfo = activeTarget.threadInfo,
                            scrollToReply = activeTarget.scrollToReply,
                            embeddedInSplit = true,
                            showForumChipInSplit = showForumChipInDetail,
                            initialForumNameInSplit = activeTarget.forumName,
                            isSplitExpanded = isDetailExpanded,
                            canShowSplit = canShowSplit,
                            scrollToTopTrigger = scrollToTopTrigger,
                            onToggleSplitExpanded = onToggleExpanded,
                            onCloseSplit = onCloseDetail,
                            onForumInfoResolved = onForumInfoResolved,
                        )
                    }
                }
            }
        }
    }
}
