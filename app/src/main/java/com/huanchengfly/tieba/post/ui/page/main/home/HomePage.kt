package com.huanchengfly.tieba.post.ui.page.main.home

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.DropdownMenuItem
import androidx.compose.material.ExperimentalMaterialApi
import androidx.compose.material.Icon
import androidx.compose.material.MaterialTheme
import androidx.compose.material.Surface
import androidx.compose.material.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.ViewAgenda
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.pullrefresh.PullRefreshIndicator
import androidx.compose.material.pullrefresh.pullRefresh
import androidx.compose.material.pullrefresh.rememberPullRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Alignment.Companion.Center
import androidx.compose.ui.Alignment.Companion.CenterVertically
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.airbnb.lottie.compose.LottieAnimation
import com.airbnb.lottie.compose.LottieCompositionSpec
import com.airbnb.lottie.compose.LottieConstants
import com.airbnb.lottie.compose.rememberLottieComposition
import com.eygraber.compose.placeholder.material.placeholder
import com.google.accompanist.drawablepainter.rememberDrawablePainter
import com.huanchengfly.tieba.post.R
import com.huanchengfly.tieba.post.arch.GlobalEvent
import com.huanchengfly.tieba.post.arch.collectPartialAsState
import com.huanchengfly.tieba.post.arch.onGlobalEvent
import com.huanchengfly.tieba.post.arch.pageViewModel
import com.huanchengfly.tieba.post.dataStore
import com.huanchengfly.tieba.post.ui.common.theme.compose.ExtendedTheme
import com.huanchengfly.tieba.post.ui.common.theme.compose.cardBorderColor
import com.huanchengfly.tieba.post.ui.common.theme.compose.pillSurface
import com.huanchengfly.tieba.post.ui.common.theme.compose.pullRefreshIndicator
import com.huanchengfly.tieba.post.ui.common.theme.compose.signedBadgeColor
import com.huanchengfly.tieba.post.ui.common.theme.compose.subtleCardSurface
import com.huanchengfly.tieba.post.ui.page.LocalNavigator
import com.huanchengfly.tieba.post.ui.page.destinations.ForumPageDestination
import com.huanchengfly.tieba.post.ui.page.destinations.LoginPageDestination
import com.huanchengfly.tieba.post.ui.page.destinations.SearchPageDestination
import com.huanchengfly.tieba.post.ui.widgets.compose.ActionItem
import com.huanchengfly.tieba.post.ui.widgets.compose.Avatar
import com.huanchengfly.tieba.post.ui.widgets.compose.Button
import com.huanchengfly.tieba.post.ui.widgets.compose.ConfirmDialog
import com.huanchengfly.tieba.post.ui.widgets.compose.ErrorScreen
import com.huanchengfly.tieba.post.ui.widgets.compose.LongClickMenu
import com.huanchengfly.tieba.post.ui.widgets.compose.MenuState
import com.huanchengfly.tieba.post.ui.widgets.compose.MyLazyVerticalGrid
import com.huanchengfly.tieba.post.ui.widgets.compose.MyScaffold
import com.huanchengfly.tieba.post.ui.widgets.compose.TextButton
import com.huanchengfly.tieba.post.ui.widgets.compose.TipScreen
import com.huanchengfly.tieba.post.ui.widgets.compose.Toolbar
import com.huanchengfly.tieba.post.ui.widgets.compose.accountNavIconIfCompact
import com.huanchengfly.tieba.post.ui.widgets.compose.debounceClickable
import com.huanchengfly.tieba.post.ui.widgets.compose.rememberDialogState
import com.huanchengfly.tieba.post.ui.widgets.compose.rememberMenuState
import com.huanchengfly.tieba.post.ui.widgets.compose.states.StateScreen
import com.huanchengfly.tieba.post.utils.AccountUtil.LocalAccount
import com.huanchengfly.tieba.post.utils.AppPreferencesUtils
import com.huanchengfly.tieba.post.utils.ImageUtil
import com.huanchengfly.tieba.post.utils.StringUtil.getShortNumString
import com.huanchengfly.tieba.post.utils.TiebaUtil
import com.huanchengfly.tieba.post.utils.appPreferences
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

@Preview("SearchBoxPreview")
@Composable
fun SearchBoxPreview() {
    SearchBox(
        backgroundColor = Color(0xFFF2F5F9),
        contentColor = Color(0xFF7B818F),
        onClick = {}
    )
}

@Composable
fun SearchBox(
    modifier: Modifier = Modifier,
    backgroundColor: Color = ExtendedTheme.colors.pillSurface,
    contentColor: Color = ExtendedTheme.colors.textSecondary,
    onClick: () -> Unit,
) {
    val context = LocalContext.current
    val useToolbarSurface = context.appPreferences.toolbarPrimaryColor
    val resolvedBg = if (useToolbarSurface) ExtendedTheme.colors.topBarSurface else backgroundColor
    val resolvedContent = if (useToolbarSurface) ExtendedTheme.colors.onTopBarSurface else contentColor
    val borderColor = if (useToolbarSurface) Color.Transparent else ExtendedTheme.colors.cardBorderColor

    Box(
        modifier = modifier
            .background(ExtendedTheme.colors.topBar)
            .padding(horizontal = 14.dp, vertical = 8.dp)
    ) {
        Surface(
            color = resolvedBg,
            contentColor = resolvedContent,
            shape = RoundedCornerShape(100),
            border = if (borderColor != Color.Transparent) BorderStroke(0.5.dp, borderColor) else null,
            elevation = 0.dp,
            modifier = Modifier
                .fillMaxWidth()
                .height(42.dp)
                .clip(RoundedCornerShape(100))
                .debounceClickable(onClick = onClick)
        ) {
            Row(
                verticalAlignment = CenterVertically,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Search,
                    contentDescription = null,
                    tint = resolvedContent.copy(alpha = 0.85f),
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = stringResource(id = R.string.hint_search),
                    fontSize = 14.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun Header(
    text: String,
    modifier: Modifier = Modifier,
    invert: Boolean = false,
    count: Int? = null,
) {
    val barColor = if (invert) {
        ExtendedTheme.colors.accent
    } else {
        ExtendedTheme.colors.textSecondary.copy(alpha = 0.45f)
    }
    Row(
        verticalAlignment = CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier.padding(horizontal = 2.dp)
    ) {
        Box(
            modifier = Modifier
                .width(3.5.dp)
                .height(14.dp)
                .clip(RoundedCornerShape(100))
                .background(barColor)
        )
        Text(
            text = text,
            color = if (invert) ExtendedTheme.colors.text else ExtendedTheme.colors.textSecondary,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
        )
        if (count != null && count > 0) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(100))
                    .background(ExtendedTheme.colors.pillSurface)
                    .padding(horizontal = 7.dp, vertical = 1.dp)
            ) {
                Text(
                    text = stringResource(id = R.string.home_forum_count, count),
                    color = ExtendedTheme.colors.textSecondary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                )
            }
        }
    }
}

@Composable
private fun forumLevelTierColor(levelId: String): Color {
    val level = levelId.toIntOrNull() ?: 0
    val isNight = ExtendedTheme.colors.isNightMode
    return when {
        level in 1..3 -> if (isNight) Color(0xFF2DD4BF) else Color(0xFF0D9488)
        level in 4..9 -> if (isNight) Color(0xFF60A5FA) else Color(0xFF2563EB)
        level in 10..15 -> if (isNight) Color(0xFFFBBF24) else Color(0xFFD97706)
        level >= 16 -> if (isNight) Color(0xFFF87171) else Color(0xFFDC2626)
        else -> ExtendedTheme.colors.textSecondary
    }
}

@Composable
private fun ForumLevelBadge(
    levelId: String,
    isSign: Boolean,
    compact: Boolean,
    modifier: Modifier = Modifier,
) {
    val isNight = ExtendedTheme.colors.isNightMode
    val tierColor = forumLevelTierColor(levelId)
    val bgColor = tierColor.copy(alpha = if (isNight) 0.18f else 0.12f)
    Row(
        verticalAlignment = CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        modifier = modifier
            .clip(RoundedCornerShape(100))
            .background(bgColor)
            .padding(
                horizontal = if (compact) 6.dp else 8.dp,
                vertical = if (compact) 2.dp else 3.5.dp
            )
    ) {
        Text(
            text = "Lv.$levelId",
            color = tierColor,
            fontSize = if (compact) 10.sp else 11.sp,
            lineHeight = if (compact) 12.sp else 13.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            softWrap = false,
        )
        if (isSign) {
            Icon(
                imageVector = Icons.Rounded.Check,
                contentDescription = stringResource(id = R.string.tip_signed),
                modifier = Modifier.size(if (compact) 10.5.dp else 12.dp),
                tint = ExtendedTheme.colors.signedBadgeColor,
            )
        }
    }
}

@Composable
private fun SignedDotBadge(
    modifier: Modifier = Modifier,
    ringColor: Color = ExtendedTheme.colors.subtleCardSurface,
    size: androidx.compose.ui.unit.Dp = 15.dp,
) {
    Box(
        contentAlignment = Center,
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(ringColor)
            .padding(1.5.dp)
            .clip(CircleShape)
            .background(ExtendedTheme.colors.signedBadgeColor)
    ) {
        Icon(
            imageVector = Icons.Rounded.Check,
            contentDescription = stringResource(id = R.string.tip_signed),
            tint = Color.White,
            modifier = Modifier.size(size - 5.dp),
        )
    }
}

@Composable
private fun ForumItemPlaceholder(
    isGrid: Boolean,
    isCompactGrid: Boolean,
    showAvatar: Boolean,
    showLevel: Boolean,
) {
    Surface(
        color = ExtendedTheme.colors.subtleCardSurface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(0.5.dp, ExtendedTheme.colors.cardBorderColor),
        elevation = 0.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            verticalAlignment = CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = if (isCompactGrid) 58.dp else 64.dp)
                .padding(
                    horizontal = if (isCompactGrid) 10.dp else 14.dp,
                    vertical = if (isCompactGrid) 10.dp else 12.dp
                )
        ) {
            if (showAvatar) {
                val avatarSize = when {
                    !isGrid -> 42.dp
                    isCompactGrid -> 36.dp
                    else -> 40.dp
                }
                Image(
                    painter = rememberDrawablePainter(
                        drawable = ImageUtil.getPlaceHolder(LocalContext.current, 0)
                    ),
                    contentDescription = null,
                    modifier = Modifier
                        .clip(CircleShape)
                        .size(avatarSize)
                        .placeholder(visible = true, color = ExtendedTheme.colors.chip),
                )
                Spacer(modifier = Modifier.width(if (isCompactGrid) 8.dp else 12.dp))
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    color = ExtendedTheme.colors.text,
                    text = "贴吧名称",
                    modifier = Modifier
                        .fillMaxWidth(0.75f)
                        .placeholder(visible = true, color = ExtendedTheme.colors.chip),
                    fontSize = if (isCompactGrid) 14.sp else 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                )
                if (showLevel || !isGrid) {
                    Text(
                        text = "Lv.10",
                        modifier = Modifier
                            .width(48.dp)
                            .placeholder(visible = true, color = ExtendedTheme.colors.chip),
                        fontSize = 11.sp,
                        maxLines = 1,
                    )
                }
            }
            if (!isGrid && showLevel) {
                Spacer(modifier = Modifier.width(8.dp))
                Box(
                    modifier = Modifier
                        .width(48.dp)
                        .height(22.dp)
                        .clip(RoundedCornerShape(100))
                        .placeholder(visible = true, color = ExtendedTheme.colors.chip)
                )
            }
        }
    }
}

@Composable
private fun ForumItemMenuContent(
    menuState: MenuState,
    isTopForum: Boolean,
    onDeleteTopForum: () -> Unit,
    onAddTopForum: () -> Unit,
    onCopyName: () -> Unit,
    onUnfollow: () -> Unit,
) {
    DropdownMenuItem(
        onClick = {
            if (isTopForum) {
                onDeleteTopForum()
            } else {
                onAddTopForum()
            }
            menuState.expanded = false
        }
    ) {
        if (isTopForum) {
            Text(text = stringResource(id = R.string.menu_top_del))
        } else {
            Text(text = stringResource(id = R.string.menu_top))
        }
    }
    DropdownMenuItem(
        onClick = {
            onCopyName()
            menuState.expanded = false
        }
    ) {
        Text(text = stringResource(id = R.string.title_copy_forum_name))
    }
    DropdownMenuItem(
        onClick = {
            onUnfollow()
            menuState.expanded = false
        }
    ) {
        Text(text = stringResource(id = R.string.button_unfollow))
    }
}

@Composable
private fun ForumItemContent(
    item: HomeUiState.Forum,
    showAvatar: Boolean,
    showLevel: Boolean,
    isGrid: Boolean,
    isCompactGrid: Boolean,
) {
    val cardSurface = ExtendedTheme.colors.subtleCardSurface
    val borderColor = ExtendedTheme.colors.cardBorderColor
    val avatarSize = when {
        !isGrid -> 42.dp
        isCompactGrid -> 36.dp
        else -> 40.dp
    }

    Surface(
        color = cardSurface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(0.5.dp, borderColor),
        elevation = 0.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = if (isCompactGrid) 58.dp else 64.dp)
                .padding(
                    horizontal = if (isCompactGrid) 10.dp else 14.dp,
                    vertical = if (isCompactGrid) 10.dp else 11.dp
                ),
            verticalAlignment = CenterVertically
        ) {
            if (showAvatar) {
                Box(modifier = Modifier.size(avatarSize)) {
                    Avatar(
                        data = item.avatar,
                        size = avatarSize,
                        contentDescription = stringResource(R.string.forum_portrait),
                        modifier = Modifier.border(0.5.dp, borderColor, CircleShape)
                    )
                    // 隐藏等级且已签到时，在头像右下角叠加零占宽小绿勾徽章
                    if (!showLevel && item.isSign) {
                        SignedDotBadge(
                            ringColor = cardSurface,
                            size = if (isCompactGrid) 14.dp else 15.dp,
                            modifier = Modifier.align(Alignment.BottomEnd)
                        )
                    }
                }
                Spacer(modifier = Modifier.width(if (isCompactGrid) 8.dp else 12.dp))
            }

            if (isGrid) {
                // 双列 / 多列卡片：吧名独占第一行全宽，彻底避免右侧等级挤占导致吞字
                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.Start,
                    verticalArrangement = Arrangement.Center
                ) {
                    if (showLevel) {
                        Text(
                            color = ExtendedTheme.colors.text,
                            text = item.forumName,
                            fontSize = if (isCompactGrid) 14.sp else 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Row(
                            verticalAlignment = CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            ForumLevelBadge(
                                levelId = item.levelId,
                                isSign = item.isSign,
                                compact = true,
                            )
                            if (item.hotNum > 0) {
                                Text(
                                    text = if (isCompactGrid) {
                                        item.hotNum.getShortNumString()
                                    } else {
                                        stringResource(
                                            R.string.hot_num,
                                            item.hotNum.getShortNumString()
                                        )
                                    },
                                    color = ExtendedTheme.colors.textSecondary,
                                    fontSize = 10.5.sp,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false),
                                )
                            }
                        }
                    } else {
                        // 隐藏等级模式：吧名释放全部空间，长吧名支持最多 2 行完整展示
                        Row(
                            verticalAlignment = CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                color = ExtendedTheme.colors.text,
                                text = item.forumName,
                                fontSize = if (isCompactGrid) 14.sp else 15.sp,
                                lineHeight = if (isCompactGrid) 18.sp else 20.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            if (!showAvatar && item.isSign) {
                                Spacer(modifier = Modifier.width(6.dp))
                                SignedDotBadge(
                                    ringColor = cardSurface,
                                    size = 15.dp,
                                )
                            }
                        }
                    }
                }
            } else {
                // 单列列表卡片：左侧吧名 + 热度，右侧彩色等级与签到胶囊
                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.Start,
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(
                        color = ExtendedTheme.colors.text,
                        text = item.forumName,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = stringResource(
                            R.string.hot_num,
                            item.hotNum.getShortNumString()
                        ),
                        color = ExtendedTheme.colors.textSecondary,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                if (showLevel) {
                    Spacer(modifier = Modifier.width(10.dp))
                    ForumLevelBadge(
                        levelId = item.levelId,
                        isSign = item.isSign,
                        compact = false,
                    )
                } else if (item.isSign) {
                    Spacer(modifier = Modifier.width(10.dp))
                    Row(
                        verticalAlignment = CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                        modifier = Modifier
                            .clip(RoundedCornerShape(100))
                            .background(ExtendedTheme.colors.signedBadgeColor.copy(alpha = 0.14f))
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = stringResource(id = R.string.tip_signed),
                            tint = ExtendedTheme.colors.signedBadgeColor,
                            modifier = Modifier.size(12.dp),
                        )
                        Text(
                            text = stringResource(id = R.string.tip_signed),
                            color = ExtendedTheme.colors.signedBadgeColor,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ForumItem(
    item: HomeUiState.Forum,
    showAvatar: Boolean,
    showLevel: Boolean,
    isGrid: Boolean,
    isCompactGrid: Boolean,
    onClick: (HomeUiState.Forum) -> Unit,
    onUnfollow: (HomeUiState.Forum) -> Unit,
    onAddTopForum: (HomeUiState.Forum) -> Unit,
    onDeleteTopForum: (HomeUiState.Forum) -> Unit,
    isTopForum: Boolean = false,
) {
    val context = LocalContext.current
    val menuState = rememberMenuState()
    LongClickMenu(
        menuContent = {
            ForumItemMenuContent(
                menuState = menuState,
                isTopForum = isTopForum,
                onDeleteTopForum = { onDeleteTopForum(item) },
                onAddTopForum = { onAddTopForum(item) },
                onCopyName = {
                    TiebaUtil.copyText(context, item.forumName)
                },
                onUnfollow = { onUnfollow(item) }
            )
        },
        menuState = menuState,
        shape = RoundedCornerShape(16.dp),
        onClick = {
            onClick(item)
        }
    ) {
        ForumItemContent(
            item = item,
            showAvatar = showAvatar,
            showLevel = showLevel,
            isGrid = isGrid,
            isCompactGrid = isCompactGrid,
        )
    }
}

@OptIn(ExperimentalMaterialApi::class)
@Composable
fun HomePage(
    viewModel: HomeViewModel = pageViewModel(),
    canOpenExplore: Boolean = false,
    onOpenExplore: () -> Unit = {},
) {
    val account = LocalAccount.current
    val context = LocalContext.current
    val navigator = LocalNavigator.current
    val dataStore = context.dataStore
    val isLoading by viewModel.uiState.collectPartialAsState(
        prop1 = HomeUiState::isLoading,
        initial = false
    )
    val forums by viewModel.uiState.collectPartialAsState(
        prop1 = HomeUiState::forums,
        initial = persistentListOf()
    )
    val topForums by viewModel.uiState.collectPartialAsState(
        prop1 = HomeUiState::topForums,
        initial = persistentListOf()
    )
    val historyForums by viewModel.uiState.collectPartialAsState(
        prop1 = HomeUiState::historyForums,
        initial = persistentListOf()
    )
    val expandHistoryForum by viewModel.uiState.collectPartialAsState(
        prop1 = HomeUiState::expandHistoryForum,
        initial = true
    )
    val error by viewModel.uiState.collectPartialAsState(
        prop1 = HomeUiState::error,
        initial = null
    )
    val hasLoaded by viewModel.uiState.collectPartialAsState(
        prop1 = HomeUiState::hasLoaded,
        initial = false
    )

    val listSingle by remember(dataStore) {
        dataStore.data.map { it[booleanPreferencesKey("listSingle")] ?: false }.distinctUntilChanged()
    }.collectAsState(initial = context.appPreferences.listSingle)

    val prefShowHistoryForum by remember(dataStore) {
        dataStore.data.map { it[booleanPreferencesKey("homePageShowHistoryForum")] ?: true }.distinctUntilChanged()
    }.collectAsState(initial = context.appPreferences.homePageShowHistoryForum)

    val homeForumLevelDisplay by remember(dataStore) {
        dataStore.data.map {
            it[stringPreferencesKey(AppPreferencesUtils.KEY_HOME_FORUM_LEVEL_DISPLAY)]
                ?: AppPreferencesUtils.HOME_FORUM_LEVEL_SHOW
        }.distinctUntilChanged()
    }.collectAsState(
        initial = context.appPreferences.homeForumLevelDisplay
            ?: AppPreferencesUtils.HOME_FORUM_LEVEL_SHOW
    )

    val homeForumGridShowAvatar by remember(dataStore) {
        dataStore.data.map {
            it[booleanPreferencesKey(AppPreferencesUtils.KEY_HOME_FORUM_GRID_SHOW_AVATAR)] ?: true
        }.distinctUntilChanged()
    }.collectAsState(initial = context.appPreferences.homeForumGridShowAvatar)

    val isLoggedIn = remember(account) { account != null }
    val isEmpty by remember { derivedStateOf { forums.isEmpty() } }
    val showEmptyState by remember {
        derivedStateOf { isEmpty && (!isLoggedIn || hasLoaded) }
    }
    val hasTopForum by remember { derivedStateOf { topForums.isNotEmpty() } }
    val showHistoryForum by remember(prefShowHistoryForum, historyForums) {
        derivedStateOf { prefShowHistoryForum && historyForums.isNotEmpty() }
    }
    val isError by remember { derivedStateOf { error != null } }
    val isAccessibilityFont = LocalDensity.current.fontScale >= 1.35f

    onGlobalEvent<GlobalEvent.Refresh>(
        filter = { it.key == "home" }
    ) {
        if (isLoggedIn) viewModel.send(HomeUiIntent.Refresh)
    }

    var unfollowForum by remember { mutableStateOf<HomeUiState.Forum?>(null) }
    val confirmUnfollowDialog = rememberDialogState()
    ConfirmDialog(
        dialogState = confirmUnfollowDialog,
        onConfirm = {
            unfollowForum?.let {
                viewModel.send(HomeUiIntent.Unfollow(it.forumId, it.forumName))
            }
        },
    ) {
        Text(
            text = stringResource(
                id = R.string.title_dialog_unfollow_forum,
                unfollowForum?.forumName.orEmpty()
            )
        )
    }

    LaunchedEffect(Unit) {
        if (isLoggedIn && !viewModel.initialized) {
            viewModel.send(HomeUiIntent.RefreshHistory)
            viewModel.send(HomeUiIntent.Refresh)
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val availableWidth = maxWidth
        // 对齐 iOS v2.2.0-plus.4 宽屏多列算法：大字号强制 1 列，>=660dp 自动 3 列，>=440dp 自动 2 列，窄屏遵循单列设置
        val autoWideColumns = !isAccessibilityFont && availableWidth >= 440.dp
        val columns = when {
            isAccessibilityFont -> 1
            availableWidth >= 660.dp -> 3
            availableWidth >= 440.dp -> 2
            listSingle -> 1
            else -> 2
        }
        val isGrid = columns > 1
        val isCompactGrid = isGrid && availableWidth < 440.dp
        val showAvatar = if (isGrid) homeForumGridShowAvatar else true
        val showLevel = when (homeForumLevelDisplay) {
            AppPreferencesUtils.HOME_FORUM_LEVEL_HIDE_ALL -> false
            AppPreferencesUtils.HOME_FORUM_LEVEL_HIDE_IN_GRID -> !isGrid
            else -> true
        }
        val gridCells = remember(columns) { GridCells.Fixed(columns) }
        val gridHorizontalPadding = when {
            isCompactGrid -> 12.dp
            isGrid -> 16.dp
            else -> 14.dp
        }
        val gridSpacing = if (isCompactGrid) 8.dp else 10.dp

        MyScaffold(
            backgroundColor = Color.Transparent,
            topBar = {
                Toolbar(
                    title = stringResource(id = R.string.title_main),
                    navigationIcon = accountNavIconIfCompact(),
                    actions = {
                        ActionItem(
                            icon = ImageVector.vectorResource(id = R.drawable.ic_oksign),
                            contentDescription = stringResource(id = R.string.title_oksign)
                        ) {
                            TiebaUtil.startSign(context)
                        }
                        if (!autoWideColumns) {
                            ActionItem(
                                icon = if (listSingle) Icons.Outlined.GridView else Icons.Outlined.ViewAgenda,
                                contentDescription = stringResource(
                                    id = if (listSingle) R.string.title_switch_list_grid else R.string.title_switch_list_single
                                )
                            ) {
                                context.appPreferences.listSingle = !listSingle
                            }
                        }
                    }
                )
            },
            modifier = Modifier.fillMaxSize(),
        ) { contentPaddings ->
            val pullRefreshState = rememberPullRefreshState(
                refreshing = isLoading,
                onRefresh = { if (isLoggedIn) viewModel.send(HomeUiIntent.Refresh) }
            )
            Box(
                modifier = Modifier
                    .pullRefresh(pullRefreshState)
                    .padding(contentPaddings)
            ) {
                Column {
                    SearchBox(modifier = Modifier.padding(bottom = 2.dp)) {
                        navigator.navigate(SearchPageDestination)
                    }
                    StateScreen(
                        isEmpty = showEmptyState,
                        isError = isError,
                        isLoading = isLoading,
                        modifier = Modifier
                            .fillMaxSize()
                            .weight(1f),
                        onReload = {
                            if (isLoggedIn) viewModel.send(HomeUiIntent.Refresh)
                        },
                        emptyScreen = {
                            EmptyScreen(
                                loggedIn = isLoggedIn,
                                canOpenExplore = canOpenExplore,
                                onOpenExplore = onOpenExplore
                            )
                        },
                        loadingScreen = {
                            HomePageSkeletonScreen(
                                isGrid = isGrid,
                                isCompactGrid = isCompactGrid,
                                showAvatar = showAvatar,
                                showLevel = showLevel,
                                gridCells = gridCells,
                            )
                        },
                        errorScreen = {
                            error?.let { ErrorScreen(error = it) }
                        }
                    ) {
                        MyLazyVerticalGrid(
                            columns = gridCells,
                            contentPadding = PaddingValues(
                                start = gridHorizontalPadding,
                                end = gridHorizontalPadding,
                                top = 6.dp,
                                bottom = 24.dp
                            ),
                            horizontalArrangement = if (isGrid) Arrangement.spacedBy(gridSpacing) else Arrangement.Start,
                            verticalArrangement = Arrangement.spacedBy(if (isGrid) gridSpacing else 8.dp),
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            if (showHistoryForum) {
                                item(key = "HistoryForums", span = { GridItemSpan(maxLineSpan) }) {
                                    val rotate by animateFloatAsState(
                                        targetValue = if (expandHistoryForum) 90f else 0f,
                                        label = "rotate"
                                    )
                                    Column {
                                        Row(
                                            verticalAlignment = CenterVertically,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable(
                                                    interactionSource = remember { MutableInteractionSource() },
                                                    indication = null
                                                ) {
                                                    viewModel.send(
                                                        HomeUiIntent.ToggleHistory(
                                                            expandHistoryForum
                                                        )
                                                    )
                                                }
                                                .padding(vertical = 6.dp)
                                        ) {
                                            Header(
                                                text = stringResource(id = R.string.title_history_forum),
                                                invert = false,
                                                count = historyForums.size,
                                            )

                                            Spacer(modifier = Modifier.weight(1f))

                                            Box(
                                                contentAlignment = Center,
                                                modifier = Modifier
                                                    .size(26.dp)
                                                    .clip(CircleShape)
                                                    .background(ExtendedTheme.colors.pillSurface)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                                    contentDescription = stringResource(id = R.string.desc_show),
                                                    tint = ExtendedTheme.colors.textSecondary,
                                                    modifier = Modifier
                                                        .size(18.dp)
                                                        .rotate(rotate)
                                                )
                                            }
                                        }
                                        AnimatedVisibility(visible = expandHistoryForum) {
                                            LazyRow(
                                                contentPadding = PaddingValues(top = 4.dp, bottom = 6.dp),
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            ) {
                                                items(
                                                    historyForums,
                                                    key = { it.data }
                                                ) {
                                                    Row(
                                                        modifier = Modifier
                                                            .height(IntrinsicSize.Min)
                                                            .clip(RoundedCornerShape(100))
                                                            .background(color = ExtendedTheme.colors.subtleCardSurface)
                                                            .border(
                                                                width = 0.5.dp,
                                                                color = ExtendedTheme.colors.cardBorderColor,
                                                                shape = RoundedCornerShape(100)
                                                            )
                                                            .debounceClickable(onClick = {
                                                                navigator.navigate(
                                                                    ForumPageDestination(
                                                                        it.data
                                                                    )
                                                                )
                                                            })
                                                            .padding(start = 4.dp, end = 10.dp, top = 4.dp, bottom = 4.dp),
                                                        verticalAlignment = CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                    ) {
                                                        Avatar(
                                                            data = it.avatar,
                                                            contentDescription = null,
                                                            size = 24.dp,
                                                            shape = CircleShape
                                                        )
                                                        Text(
                                                            text = it.title,
                                                            fontSize = 12.5.sp,
                                                            fontWeight = FontWeight.Medium,
                                                            color = ExtendedTheme.colors.text,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis,
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                            if (hasTopForum) {
                                item(key = "TopForumHeader", span = { GridItemSpan(maxLineSpan) }) {
                                    Header(
                                        text = stringResource(id = R.string.title_top_forum),
                                        invert = true,
                                        count = topForums.size,
                                        modifier = Modifier.padding(top = 4.dp, bottom = 2.dp),
                                    )
                                }
                                items(
                                    items = topForums,
                                    key = { "Top${it.forumId}" }
                                ) { item ->
                                    ForumItem(
                                        item = item,
                                        showAvatar = showAvatar,
                                        showLevel = showLevel,
                                        isGrid = isGrid,
                                        isCompactGrid = isCompactGrid,
                                        onClick = {
                                            navigator.navigate(ForumPageDestination(it.forumName))
                                        },
                                        onUnfollow = {
                                            unfollowForum = it
                                            confirmUnfollowDialog.show()
                                        },
                                        onAddTopForum = {
                                            viewModel.send(HomeUiIntent.TopForums.Add(it))
                                        },
                                        onDeleteTopForum = {
                                            viewModel.send(HomeUiIntent.TopForums.Delete(it.forumId))
                                        },
                                        isTopForum = true
                                    )
                                }
                            }
                            if (showHistoryForum || hasTopForum || forums.isNotEmpty()) {
                                item(key = "ForumHeader", span = { GridItemSpan(maxLineSpan) }) {
                                    Header(
                                        text = stringResource(id = R.string.forum_list_title),
                                        count = forums.size,
                                        modifier = Modifier.padding(top = 4.dp, bottom = 2.dp),
                                    )
                                }
                            }
                            items(
                                items = forums,
                                key = { it.forumId }
                            ) { item ->
                                ForumItem(
                                    item = item,
                                    showAvatar = showAvatar,
                                    showLevel = showLevel,
                                    isGrid = isGrid,
                                    isCompactGrid = isCompactGrid,
                                    onClick = {
                                        navigator.navigate(ForumPageDestination(it.forumName))
                                    },
                                    onUnfollow = {
                                        unfollowForum = it
                                        confirmUnfollowDialog.show()
                                    },
                                    onAddTopForum = {
                                        viewModel.send(HomeUiIntent.TopForums.Add(it))
                                    },
                                    onDeleteTopForum = {
                                        viewModel.send(HomeUiIntent.TopForums.Delete(it.forumId))
                                    }
                                )
                            }
                        }
                    }
                }

                PullRefreshIndicator(
                    refreshing = isLoading,
                    state = pullRefreshState,
                    modifier = Modifier.align(Alignment.TopCenter),
                    backgroundColor = ExtendedTheme.colors.pullRefreshIndicator,
                    contentColor = ExtendedTheme.colors.primary,
                )
            }
        }
    }
}

@Composable
private fun HomePageSkeletonScreen(
    isGrid: Boolean,
    isCompactGrid: Boolean,
    showAvatar: Boolean,
    showLevel: Boolean,
    gridCells: GridCells
) {
    val gridHorizontalPadding = when {
        isCompactGrid -> 12.dp
        isGrid -> 16.dp
        else -> 14.dp
    }
    val gridSpacing = if (isCompactGrid) 8.dp else 10.dp
    MyLazyVerticalGrid(
        columns = gridCells,
        contentPadding = PaddingValues(
            start = gridHorizontalPadding,
            end = gridHorizontalPadding,
            top = 6.dp,
            bottom = 24.dp
        ),
        horizontalArrangement = if (isGrid) Arrangement.spacedBy(gridSpacing) else Arrangement.Start,
        verticalArrangement = Arrangement.spacedBy(if (isGrid) gridSpacing else 8.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        item(key = "TopForumHeaderPlaceholder", span = { GridItemSpan(maxLineSpan) }) {
            Header(
                text = stringResource(id = R.string.title_top_forum),
                modifier = Modifier
                    .padding(vertical = 4.dp)
                    .placeholder(visible = true, color = ExtendedTheme.colors.chip),
                invert = true
            )
        }
        items(6, key = { "TopPlaceholder$it" }) {
            ForumItemPlaceholder(
                isGrid = isGrid,
                isCompactGrid = isCompactGrid,
                showAvatar = showAvatar,
                showLevel = showLevel,
            )
        }
        item(key = "ForumHeaderPlaceholder", span = { GridItemSpan(maxLineSpan) }) {
            Header(
                text = stringResource(id = R.string.forum_list_title),
                modifier = Modifier
                    .padding(top = 8.dp, bottom = 4.dp)
                    .placeholder(visible = true, color = ExtendedTheme.colors.chip),
            )
        }
        items(12, key = { "Placeholder$it" }) {
            ForumItemPlaceholder(
                isGrid = isGrid,
                isCompactGrid = isCompactGrid,
                showAvatar = showAvatar,
                showLevel = showLevel,
            )
        }
    }
}

@Composable
fun EmptyScreen(
    loggedIn: Boolean,
    canOpenExplore: Boolean,
    onOpenExplore: () -> Unit
) {
    val navigator = LocalNavigator.current
    TipScreen(
        title = {
            if (!loggedIn) {
                Text(text = stringResource(id = R.string.title_empty_login))
            } else {
                Text(text = stringResource(id = R.string.title_empty))
            }
        },
        image = {
            val composition by rememberLottieComposition(LottieCompositionSpec.RawRes(R.raw.lottie_astronaut))
            LottieAnimation(
                composition = composition,
                iterations = LottieConstants.IterateForever,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(2f)
            )
        },
        message = {
            if (!loggedIn) {
                Text(
                    text = stringResource(id = R.string.home_empty_login),
                    style = MaterialTheme.typography.body1,
                    color = ExtendedTheme.colors.textSecondary,
                    textAlign = TextAlign.Center
                )
            }
        },
        actions = {
            if (!loggedIn) {
                Button(
                    onClick = {
                        navigator.navigate(LoginPageDestination)
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                ) {
                    Text(text = stringResource(id = R.string.button_login))
                }
            }
            if (canOpenExplore) {
                TextButton(
                    onClick = onOpenExplore,
                    modifier = Modifier
                        .fillMaxWidth()
                ) {
                    Text(text = stringResource(id = R.string.button_go_to_explore))
                }
            }
        },
    )
}