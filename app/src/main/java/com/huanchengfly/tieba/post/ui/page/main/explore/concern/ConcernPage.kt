package com.huanchengfly.tieba.post.ui.page.main.explore.concern

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.ExperimentalMaterialApi
import androidx.compose.material.pullrefresh.PullRefreshIndicator
import androidx.compose.material.pullrefresh.pullRefresh
import androidx.compose.material.pullrefresh.rememberPullRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.huanchengfly.tieba.post.api.models.protos.hasAgree
import com.huanchengfly.tieba.post.arch.CommonUiEvent.ScrollToTop.bindScrollToTopEvent
import com.huanchengfly.tieba.post.arch.GlobalEvent
import com.huanchengfly.tieba.post.arch.collectPartialAsState
import com.huanchengfly.tieba.post.arch.onGlobalEvent
import com.huanchengfly.tieba.post.arch.pageViewModel
import com.huanchengfly.tieba.post.arch.wrapImmutable
import com.huanchengfly.tieba.post.ui.common.theme.compose.ExtendedTheme
import com.huanchengfly.tieba.post.ui.common.theme.compose.pullRefreshIndicator
import com.huanchengfly.tieba.post.ui.common.theme.compose.subtleDivider
import com.huanchengfly.tieba.post.ui.page.LocalNavigator
import com.huanchengfly.tieba.post.ui.page.destinations.ForumPageDestination
import com.huanchengfly.tieba.post.ui.page.destinations.ThreadPageDestination
import com.huanchengfly.tieba.post.ui.page.destinations.UserProfilePageDestination
import com.huanchengfly.tieba.post.ui.widgets.compose.Container
import com.huanchengfly.tieba.post.ui.widgets.compose.FeedCard
import com.huanchengfly.tieba.post.ui.widgets.compose.LazyLoad
import com.huanchengfly.tieba.post.ui.widgets.compose.LoadMoreLayout
import com.huanchengfly.tieba.post.ui.widgets.compose.LocalSplitThreadOpener
import com.huanchengfly.tieba.post.ui.widgets.compose.MyLazyColumn
import com.huanchengfly.tieba.post.ui.widgets.compose.SplitSelectionOverlay
import com.huanchengfly.tieba.post.ui.widgets.compose.SplitThreadTarget
import com.huanchengfly.tieba.post.ui.widgets.compose.VerticalDivider
import kotlinx.collections.immutable.persistentListOf

@OptIn(ExperimentalMaterialApi::class)
@Composable
fun ConcernPage(
    viewModel: ConcernViewModel = pageViewModel()
) {
    LazyLoad(loaded = viewModel.initialized) {
        viewModel.send(ConcernUiIntent.Refresh)
        viewModel.initialized = true
    }
    val navigator = LocalNavigator.current
    val splitOpener = LocalSplitThreadOpener.current
    val isRefreshing by viewModel.uiState.collectPartialAsState(
        prop1 = ConcernUiState::isRefreshing,
        initial = false
    )
    val isLoadingMore by viewModel.uiState.collectPartialAsState(
        prop1 = ConcernUiState::isLoadingMore,
        initial = false
    )
    val nextPageTag by viewModel.uiState.collectPartialAsState(
        prop1 = ConcernUiState::nextPageTag,
        initial = ""
    )
    val data by viewModel.uiState.collectPartialAsState(
        prop1 = ConcernUiState::data,
        initial = persistentListOf()
    )
    val pullRefreshState = rememberPullRefreshState(
        refreshing = isRefreshing,
        onRefresh = { viewModel.send(ConcernUiIntent.Refresh) })

    onGlobalEvent<GlobalEvent.Refresh>(
        filter = { it.key == "concern" }
    ) {
        viewModel.send(ConcernUiIntent.Refresh)
    }

    val lazyListState = rememberLazyListState()
    viewModel.bindScrollToTopEvent(lazyListState = lazyListState)

    Box(
        modifier = Modifier.pullRefresh(pullRefreshState)
    ) {
        LoadMoreLayout(
            isLoading = isLoadingMore,
            onLoadMore = { viewModel.send(ConcernUiIntent.LoadMore(nextPageTag)) },
            lazyListState = lazyListState,
        ) {
            MyLazyColumn(
                state = lazyListState,
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.fillMaxWidth(),
            ) {
                itemsIndexed(
                    items = data,
                    key = { _, item -> "${item.recommendType}_${item.threadList?.id}" },
                    contentType = { _, item -> item.recommendType }
                ) { index, item ->
                    Container {
                        if (item.recommendType == 1) {
                            Column {
                                Box(modifier = Modifier.fillMaxWidth()) {
                                    FeedCard(
                                        item = wrapImmutable(item.threadList!!),
                                        onClick = {
                                            val target = SplitThreadTarget(
                                                threadId = it.threadId,
                                                forumId = it.forumId.takeIf { fid -> fid > 0L },
                                                threadInfo = it,
                                                forumName = it.forumName.ifBlank { it.forumInfo?.name },
                                            )
                                            if (splitOpener?.invoke(target) != true) {
                                                navigator.navigate(
                                                    ThreadPageDestination(
                                                        it.threadId,
                                                        it.forumId,
                                                        threadInfo = it
                                                    )
                                                )
                                            }
                                        },
                                        onClickReply = {
                                            val target = SplitThreadTarget(
                                                threadId = it.threadId,
                                                forumId = it.forumId.takeIf { fid -> fid > 0L },
                                                threadInfo = it,
                                                scrollToReply = true,
                                                forumName = it.forumName.ifBlank { it.forumInfo?.name },
                                            )
                                            if (splitOpener?.invoke(target) != true) {
                                                navigator.navigate(
                                                    ThreadPageDestination(
                                                        it.threadId,
                                                        it.forumId,
                                                        scrollToReply = true
                                                    )
                                                )
                                            }
                                        },
                                        onAgree = {
                                            viewModel.send(
                                                ConcernUiIntent.Agree(
                                                    it.threadId,
                                                    it.firstPostId,
                                                    it.hasAgree
                                                )
                                            )
                                        },
                                        onClickOriginThread = { origin ->
                                            val tid = origin.tid.toLongOrNull() ?: return@FeedCard
                                            val target = SplitThreadTarget(
                                                threadId = tid,
                                                forumId = origin.fid.takeIf { fid -> fid > 0L },
                                                forumName = origin.fname.ifBlank { null },
                                            )
                                            if (splitOpener?.invoke(target) != true) {
                                                navigator.navigate(
                                                    ThreadPageDestination(
                                                        threadId = tid,
                                                        forumId = origin.fid,
                                                    )
                                                )
                                            }
                                        },
                                        onClickForum = { navigator.navigate(ForumPageDestination(it.name)) },
                                        onClickUser = { navigator.navigate(UserProfilePageDestination(it.id)) },
                                    )
                                    SplitSelectionOverlay(
                                        threadId = item.threadList!!.threadId,
                                        modifier = Modifier.matchParentSize(),
                                    )
                                }
                                if (index < data.size - 1) {
                                    VerticalDivider(
                                        modifier = Modifier.padding(horizontal = 16.dp),
                                        color = ExtendedTheme.colors.subtleDivider,
                                        thickness = 0.5.dp
                                    )
                                }
                            }
                        } else {
                            Box {}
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