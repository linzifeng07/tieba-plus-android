package com.huanchengfly.tieba.post.ui.page.main.explore

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.MaterialTheme
import androidx.compose.material.Scaffold
import androidx.compose.material.Tab
import androidx.compose.material.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Search
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.fastForEachIndexed
import androidx.datastore.preferences.core.booleanPreferencesKey
import com.huanchengfly.tieba.post.R
import com.huanchengfly.tieba.post.arch.GlobalEvent
import com.huanchengfly.tieba.post.arch.emitGlobalEvent
import com.huanchengfly.tieba.post.arch.onGlobalEvent
import com.huanchengfly.tieba.post.rememberPreferenceAsState
import com.huanchengfly.tieba.post.toastShort
import com.huanchengfly.tieba.post.ui.common.theme.compose.ExtendedTheme
import com.huanchengfly.tieba.post.ui.common.theme.compose.subtleDivider
import com.huanchengfly.tieba.post.ui.page.LocalNavigator
import com.huanchengfly.tieba.post.ui.page.destinations.SearchPageDestination
import com.huanchengfly.tieba.post.ui.page.main.explore.concern.ConcernPage
import com.huanchengfly.tieba.post.ui.page.main.explore.hot.HotPage
import com.huanchengfly.tieba.post.ui.page.main.explore.personalized.PersonalizedPage
import com.huanchengfly.tieba.post.ui.widgets.compose.ActionItem
import com.huanchengfly.tieba.post.ui.widgets.compose.LazyLoadHorizontalPager
import com.huanchengfly.tieba.post.ui.widgets.compose.LocalSplitThreadOpener
import com.huanchengfly.tieba.post.ui.widgets.compose.PagerTabIndicator
import com.huanchengfly.tieba.post.ui.widgets.compose.SplitModeToggleChip
import com.huanchengfly.tieba.post.ui.widgets.compose.SplitThreadTarget
import com.huanchengfly.tieba.post.ui.widgets.compose.TabRow
import com.huanchengfly.tieba.post.ui.widgets.compose.Toolbar
import com.huanchengfly.tieba.post.ui.widgets.compose.VerticalDivider
import com.huanchengfly.tieba.post.ui.widgets.compose.WideScreenSplitDefaults
import com.huanchengfly.tieba.post.ui.widgets.compose.WideScreenSplitLayout
import com.huanchengfly.tieba.post.ui.widgets.compose.accountNavIconIfCompact
import com.huanchengfly.tieba.post.utils.AccountUtil.LocalAccount
import com.huanchengfly.tieba.post.utils.appPreferences
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.launch


@Immutable
data class ExplorePageItem(
    val id: String,
    val name: @Composable (selected: Boolean) -> Unit,
    val content: @Composable () -> Unit,
)

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ColumnScope.ExplorePageTab(
    pagerState: PagerState,
    pages: ImmutableList<ExplorePageItem>
) {
    val coroutineScope = rememberCoroutineScope()

    TabRow(
        selectedTabIndex = pagerState.currentPage,
        indicator = { tabPositions ->
            PagerTabIndicator(
                pagerState = pagerState,
                tabPositions = tabPositions,
                color = ExtendedTheme.colors.onTopBarActive
            )
        },
        divider = {},
        backgroundColor = Color.Transparent,
        contentColor = ExtendedTheme.colors.onTopBarActive,
        modifier = Modifier
            .align(Alignment.CenterHorizontally)
            .width(80.dp * pages.size),
    ) {
        pages.fastForEachIndexed { index, item ->
            Tab(
                text = { item.name(pagerState.currentPage == index) },
                selected = pagerState.currentPage == index,
                selectedContentColor = ExtendedTheme.colors.onTopBarActive,
                unselectedContentColor = ExtendedTheme.colors.onTopBarSecondary,
                onClick = {
                    coroutineScope.launch {
                        if (pagerState.currentPage == index) {
                            emitGlobalEvent(GlobalEvent.Refresh(item.id))
                        } else {
                            pagerState.animateScrollToPage(index)
                        }
                    }
                },
            )
        }
    }
    VerticalDivider(
        color = ExtendedTheme.colors.subtleDivider,
        thickness = 0.5.dp
    )
}

@Composable
private fun TabText(
    text: String,
    selected: Boolean
) {
    val style = MaterialTheme.typography.button.copy(
        fontSize = 14.sp,
        letterSpacing = 0.4.sp,
        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
        textAlign = TextAlign.Center
    )
    Text(text = text, style = style)
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ExplorePage() {
    val context = LocalContext.current
    val account = LocalAccount.current
    val navigator = LocalNavigator.current

    val loggedIn = remember(account) { account != null }

    val pages = remember(loggedIn) {
        listOfNotNull(
            if (loggedIn) ExplorePageItem(
                "concern",
                { TabText(text = stringResource(id = R.string.title_concern), selected = it) },
                { ConcernPage() }
            ) else null,
            ExplorePageItem(
                "personalized",
                { TabText(text = stringResource(id = R.string.title_personalized), selected = it) },
                { PersonalizedPage() }
            ),
            ExplorePageItem(
                "hot",
                { TabText(text = stringResource(id = R.string.title_hot), selected = it) },
                { HotPage() }
            ),
        ).toImmutableList()
    }
    val pagerState = rememberPagerState(initialPage = if (loggedIn) 1 else 0) { pages.size }
    val coroutineScope = rememberCoroutineScope()

    val wideScreenSplitEnabled by rememberPreferenceAsState(
        key = booleanPreferencesKey(WideScreenSplitDefaults.PREF_KEY),
        defaultValue = context.appPreferences.wideScreenSplitEnabled,
    )
    var canShowSplit by remember { mutableStateOf(false) }
    var activeThread by remember { mutableStateOf<SplitThreadTarget?>(null) }
    var isDetailExpanded by remember { mutableStateOf(false) }
    var scrollToTopTrigger by remember { mutableIntStateOf(0) }

    LaunchedEffect(wideScreenSplitEnabled) {
        if (!wideScreenSplitEnabled && activeThread != null) {
            activeThread = null
            isDetailExpanded = false
        }
    }

    val latestCanShowSplit by rememberUpdatedState(canShowSplit)
    val latestSplitEnabled by rememberUpdatedState(wideScreenSplitEnabled)
    val latestActiveThread by rememberUpdatedState(activeThread)
    val splitOpener = remember {
        { target: SplitThreadTarget ->
            if (!latestCanShowSplit || !latestSplitEnabled) {
                false
            } else if (latestActiveThread?.sessionKey == target.sessionKey) {
                scrollToTopTrigger += 1
                true
            } else {
                activeThread = target
                isDetailExpanded = false
                true
            }
        }
    }

    onGlobalEvent<GlobalEvent.Refresh>(
        filter = { it.key == "explore" }
    ) {
        if (activeThread != null && (!canShowSplit || isDetailExpanded)) {
            activeThread = null
            isDetailExpanded = false
        } else {
            val current = pages.getOrNull(pagerState.currentPage) ?: return@onGlobalEvent
            coroutineScope.emitGlobalEvent(GlobalEvent.Refresh(current.id))
        }
    }

    WideScreenSplitLayout(
        activeTarget = activeThread,
        splitMinWidth = WideScreenSplitDefaults.ExploreSplitMinWidth,
        isDetailExpanded = isDetailExpanded,
        showForumChipInDetail = true,
        scrollToTopTrigger = scrollToTopTrigger,
        onCanShowSplitChanged = { canShowSplit = it },
        onToggleExpanded = { isDetailExpanded = !isDetailExpanded },
        onCloseDetail = {
            activeThread = null
            isDetailExpanded = false
        },
        onForumInfoResolved = { resolvedName, resolvedId ->
            val current = activeThread
            if (current != null && current.forumName.isNullOrBlank() && resolvedName.isNotBlank()) {
                activeThread = current.copy(
                    forumName = resolvedName,
                    forumId = current.forumId ?: resolvedId.takeIf { it > 0L },
                )
            }
        },
    ) { splitAvailable, isSplitActive ->
        CompositionLocalProvider(
            LocalSplitThreadOpener provides splitOpener,
        ) {
            Scaffold(
                backgroundColor = Color.Transparent,
                topBar = {
                    Toolbar(
                        title = {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(if (isSplitActive) 6.dp else 10.dp),
                            ) {
                                Text(text = stringResource(id = R.string.title_explore))
                                if (splitAvailable) {
                                    SplitModeToggleChip(
                                        splitEnabled = wideScreenSplitEnabled,
                                        compact = isSplitActive,
                                        onClick = {
                                            val next = !wideScreenSplitEnabled
                                            context.appPreferences.wideScreenSplitEnabled = next
                                            if (!next && activeThread != null) {
                                                activeThread = null
                                                isDetailExpanded = false
                                            }
                                            context.toastShort(
                                                if (next) "已切换：自动双列（新版）" else "已切换：点击单列（旧版）"
                                            )
                                        },
                                    )
                                }
                            }
                        },
                        navigationIcon = accountNavIconIfCompact(),
                        actions = {
                            ActionItem(
                                icon = Icons.Rounded.Search,
                                contentDescription = stringResource(id = R.string.title_search)
                            ) {
                                navigator.navigate(SearchPageDestination)
                            }
                        },
                    ) {
                        ExplorePageTab(pagerState = pagerState, pages = pages)
                    }
                },
                modifier = Modifier.fillMaxSize(),
            ) { paddingValues ->
                LazyLoadHorizontalPager(
                    contentPadding = paddingValues,
                    state = pagerState,
                    key = { pages[it].id },
                    modifier = Modifier.fillMaxSize(),
                    verticalAlignment = Alignment.Top,
                    userScrollEnabled = true,
                ) {
                    pages[it].content()
                }
            }
        }
    }
}
