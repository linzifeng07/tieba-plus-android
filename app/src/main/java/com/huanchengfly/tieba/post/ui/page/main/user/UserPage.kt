package com.huanchengfly.tieba.post.ui.page.main.user

import android.graphics.Typeface
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.ExperimentalMaterialApi
import androidx.compose.material.Icon
import androidx.compose.material.Scaffold
import androidx.compose.material.Surface
import androidx.compose.material.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.pullrefresh.PullRefreshIndicator
import androidx.compose.material.pullrefresh.pullRefresh
import androidx.compose.material.pullrefresh.rememberPullRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eygraber.compose.placeholder.material.placeholder
import com.huanchengfly.tieba.post.R
import com.huanchengfly.tieba.post.api.ClientVersion
import com.huanchengfly.tieba.post.arch.collectPartialAsState
import com.huanchengfly.tieba.post.arch.pageViewModel
import com.huanchengfly.tieba.post.models.database.Account
import com.huanchengfly.tieba.post.ui.common.theme.compose.ExtendedTheme
import com.huanchengfly.tieba.post.ui.common.theme.compose.cardBorderColor
import com.huanchengfly.tieba.post.ui.common.theme.compose.pullRefreshIndicator
import com.huanchengfly.tieba.post.ui.common.theme.compose.subtleCardSurface
import com.huanchengfly.tieba.post.ui.common.theme.compose.subtleDivider
import com.huanchengfly.tieba.post.ui.page.LocalNavigator
import com.huanchengfly.tieba.post.ui.page.destinations.AboutPageDestination
import com.huanchengfly.tieba.post.ui.page.destinations.AppThemePageDestination
import com.huanchengfly.tieba.post.ui.page.destinations.FollowListPageDestination
import com.huanchengfly.tieba.post.ui.page.destinations.HistoryPageDestination
import com.huanchengfly.tieba.post.ui.page.destinations.LoginPageDestination
import com.huanchengfly.tieba.post.ui.page.destinations.SettingsPageDestination
import com.huanchengfly.tieba.post.ui.page.destinations.ThreadStorePageDestination
import com.huanchengfly.tieba.post.ui.page.destinations.UserProfilePageDestination
import com.huanchengfly.tieba.post.ui.page.destinations.WebViewPageDestination
import com.huanchengfly.tieba.post.ui.widgets.compose.Avatar
import com.huanchengfly.tieba.post.ui.widgets.compose.ConfirmDialog
import com.huanchengfly.tieba.post.ui.widgets.compose.HorizontalDivider
import com.huanchengfly.tieba.post.ui.widgets.compose.ListMenuItem
import com.huanchengfly.tieba.post.ui.widgets.compose.Sizes
import com.huanchengfly.tieba.post.ui.widgets.compose.Switch
import com.huanchengfly.tieba.post.ui.widgets.compose.VerticalDivider
import com.huanchengfly.tieba.post.ui.widgets.compose.rememberDialogState
import com.huanchengfly.tieba.post.utils.CuidUtils
import com.huanchengfly.tieba.post.utils.StringUtil
import com.huanchengfly.tieba.post.utils.ThemeUtil
import com.huanchengfly.tieba.post.utils.appPreferences

@Composable
private fun UserSectionCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        color = ExtendedTheme.colors.subtleCardSurface,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(0.5.dp, ExtendedTheme.colors.cardBorderColor),
        elevation = 0.dp,
        modifier = modifier.fillMaxWidth()
    ) {
        Column(content = content)
    }
}

@Composable
private fun MenuCardDivider() {
    VerticalDivider(
        color = ExtendedTheme.colors.subtleDivider,
        thickness = 0.5.dp,
        modifier = Modifier.padding(start = 64.dp, end = 16.dp)
    )
}

@Composable
private fun StatCardPlaceholder(modifier: Modifier = Modifier) {
    Row(
        modifier = modifier.placeholder(visible = true, color = ExtendedTheme.colors.chip),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        StatCardItem(
            statNum = 0,
            statText = stringResource(id = R.string.text_stat_follow)
        )
        HorizontalDivider(color = ExtendedTheme.colors.subtleDivider, height = 22.dp)
        StatCardItem(
            statNum = 0,
            statText = stringResource(id = R.string.text_stat_fans)
        )
        HorizontalDivider(color = ExtendedTheme.colors.subtleDivider, height = 22.dp)
        StatCardItem(
            statNum = 0,
            statText = stringResource(id = R.string.title_stat_posts_num)
        )
    }
}

@Composable
private fun StatCard(
    account: Account,
    modifier: Modifier = Modifier,
    onFollowClick: (() -> Unit)? = null
) {
    val postNum by animateIntAsState(targetValue = account.postNum?.toIntOrNull() ?: 0, label = "postNum")
    val fansNum by animateIntAsState(targetValue = account.fansNum?.toIntOrNull() ?: 0, label = "fansNum")
    val concernNum by animateIntAsState(targetValue = account.concernNum?.toIntOrNull() ?: 0, label = "concernNum")
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        StatCardItem(
            statNum = concernNum,
            statText = stringResource(id = R.string.text_stat_follow),
            modifier = if (onFollowClick != null) {
                Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(onClick = onFollowClick)
                    .padding(vertical = 4.dp)
            } else {
                Modifier.padding(vertical = 4.dp)
            }
        )
        HorizontalDivider(color = ExtendedTheme.colors.subtleDivider, height = 22.dp)
        StatCardItem(
            statNum = fansNum,
            statText = stringResource(id = R.string.text_stat_fans),
            modifier = Modifier.padding(vertical = 4.dp)
        )
        HorizontalDivider(color = ExtendedTheme.colors.subtleDivider, height = 22.dp)
        StatCardItem(
            statNum = postNum,
            statText = stringResource(id = R.string.title_stat_posts_num),
            modifier = Modifier.padding(vertical = 4.dp)
        )
    }
}

@Composable
private fun InfoCard(
    modifier: Modifier = Modifier,
    userName: String = "",
    userIntro: String = "",
    avatar: String? = null,
    isPlaceholder: Boolean = false
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (avatar != null) {
            Avatar(
                data = avatar,
                size = Sizes.Large,
                contentDescription = stringResource(id = R.string.desc_user_avatar),
                modifier = Modifier
                    .border(
                        width = 1.5.dp,
                        color = ExtendedTheme.colors.accent.copy(alpha = 0.28f),
                        shape = CircleShape
                    )
                    .placeholder(visible = isPlaceholder, color = ExtendedTheme.colors.chip),
            )
            Spacer(modifier = Modifier.width(14.dp))
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = userName,
                fontSize = 19.sp,
                fontWeight = FontWeight.Bold,
                color = ExtendedTheme.colors.text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .fillMaxWidth()
                    .placeholder(visible = isPlaceholder, color = ExtendedTheme.colors.chip),
            )
            Text(
                text = userIntro,
                fontSize = 12.5.sp,
                color = ExtendedTheme.colors.textSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .fillMaxWidth()
                    .placeholder(visible = isPlaceholder, color = ExtendedTheme.colors.chip),
            )
        }
        if (!isPlaceholder) {
            Spacer(modifier = Modifier.width(8.dp))
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = ExtendedTheme.colors.textSecondary.copy(alpha = 0.6f),
                modifier = Modifier.size(22.dp),
            )
        }
    }
}

@Composable
private fun RowScope.StatCardItem(
    statNum: Int,
    statText: String,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val bebasFont = remember(context) {
        FontFamily(Typeface.createFromAsset(context.assets, "bebas.ttf"))
    }
    Column(
        modifier = modifier.weight(1f),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = "$statNum",
            fontSize = 21.sp,
            color = ExtendedTheme.colors.text,
            fontFamily = bebasFont,
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = statText,
            fontSize = 11.5.sp,
            color = ExtendedTheme.colors.textSecondary
        )
    }
}

@Composable
private fun LoginTipCard(modifier: Modifier = Modifier) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(Sizes.Large)
                .clip(CircleShape)
                .background(color = ExtendedTheme.colors.accent.copy(alpha = 0.12f))
        ) {
            Icon(
                imageVector = Icons.Rounded.AccountCircle,
                contentDescription = null,
                tint = ExtendedTheme.colors.accent,
                modifier = Modifier.size(30.dp),
            )
        }
        Spacer(modifier = Modifier.width(14.dp))
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Text(
                text = stringResource(id = R.string.tip_login),
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = ExtendedTheme.colors.text,
                modifier = Modifier.fillMaxWidth(),
            )
            Text(
                text = stringResource(id = R.string.summary_not_logged_in),
                fontSize = 12.sp,
                color = ExtendedTheme.colors.textSecondary,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = ExtendedTheme.colors.textSecondary.copy(alpha = 0.6f),
            modifier = Modifier.size(22.dp),
        )
    }
}

@OptIn(ExperimentalMaterialApi::class)
@Composable
fun UserPage(
    viewModel: UserViewModel = pageViewModel<UserUiIntent, UserViewModel>(
        listOf(
            UserUiIntent.Refresh
        )
    )
) {
    val context = LocalContext.current
    val navigator = LocalNavigator.current
    val isLoading by viewModel.uiState.collectPartialAsState(
        prop1 = UserUiState::isLoading,
        initial = false
    )
    val account by viewModel.uiState.collectPartialAsState(
        prop1 = UserUiState::account,
        initial = null
    )

    val switchToNightDialogState = rememberDialogState()
    ConfirmDialog(
        dialogState = switchToNightDialogState,
        onConfirm = {},
        onCancel = {
            context.appPreferences.followSystemNight = false
            ThemeUtil.switchNightMode()
        },
        confirmText = stringResource(id = R.string.btn_keep_following),
        cancelText = stringResource(id = R.string.btn_close_following)
    ) {
        Text(text = stringResource(id = R.string.message_dialog_follow_system_night))
    }

    Scaffold(
        backgroundColor = Color.Transparent,
        modifier = Modifier
            .statusBarsPadding()
            .fillMaxSize()
    ) { contentPaddings ->
        val pullRefreshState = rememberPullRefreshState(
            refreshing = isLoading,
            onRefresh = { viewModel.send(UserUiIntent.Refresh) })
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(contentPaddings)
                .pullRefresh(pullRefreshState),
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .verticalScroll(state = rememberScrollState())
                    .fillMaxSize()
                    .padding(horizontal = 16.dp, vertical = 14.dp)
            ) {
                UserSectionCard {
                    if (account != null) {
                        InfoCard(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    navigator.navigate(UserProfilePageDestination(account!!.uid.toLong()))
                                }
                                .padding(horizontal = 16.dp, vertical = 16.dp),
                            userName = account!!.nameShow ?: account!!.name,
                            userIntro = account!!.intro ?: stringResource(id = R.string.tip_no_intro),
                            avatar = StringUtil.getAvatarUrl(account!!.portrait),
                        )
                        VerticalDivider(
                            color = ExtendedTheme.colors.subtleDivider,
                            thickness = 0.5.dp,
                            modifier = Modifier.padding(horizontal = 16.dp)
                        )
                        StatCard(
                            account = account!!,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp, vertical = 12.dp),
                            onFollowClick = {
                                navigator.navigate(FollowListPageDestination())
                            }
                        )
                    } else if (isLoading) {
                        InfoCard(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 16.dp),
                            isPlaceholder = true,
                        )
                        VerticalDivider(
                            color = ExtendedTheme.colors.subtleDivider,
                            thickness = 0.5.dp,
                            modifier = Modifier.padding(horizontal = 16.dp)
                        )
                        StatCardPlaceholder(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp, vertical = 12.dp)
                        )
                    } else {
                        LoginTipCard(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    navigator.navigate(LoginPageDestination)
                                }
                                .padding(horizontal = 16.dp, vertical = 16.dp),
                        )
                    }
                }

                UserSectionCard {
                    if (account != null) {
                        ListMenuItem(
                            icon = ImageVector.vectorResource(id = R.drawable.ic_favorite),
                            text = stringResource(id = R.string.title_my_collect),
                            showArrow = true,
                            onClick = {
                                navigator.navigate(ThreadStorePageDestination)
                            }
                        )
                        MenuCardDivider()
                    }
                    ListMenuItem(
                        icon = ImageVector.vectorResource(id = R.drawable.ic_outline_watch_later_24),
                        text = stringResource(id = R.string.title_history),
                        showArrow = true,
                        onClick = {
                            navigator.navigate(HistoryPageDestination)
                        }
                    )
                    MenuCardDivider()
                    ListMenuItem(
                        icon = ImageVector.vectorResource(id = R.drawable.ic_brush_24),
                        text = stringResource(id = R.string.title_theme),
                        onClick = {
                            navigator.navigate(AppThemePageDestination)
                        }
                    ) {
                        Text(
                            text = stringResource(id = R.string.my_info_night),
                            color = ExtendedTheme.colors.textSecondary,
                            fontSize = 12.sp,
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Switch(
                            checked = ThemeUtil.isNightMode(ThemeUtil.themeState.value),
                            onCheckedChange = {
                                if (context.appPreferences.followSystemNight) {
                                    switchToNightDialogState.show()
                                } else {
                                    ThemeUtil.switchNightMode()
                                }
                            }
                        )
                    }
                    if (account != null) {
                        MenuCardDivider()
                        ListMenuItem(
                            icon = ImageVector.vectorResource(id = R.drawable.ic_help_outline_black_24),
                            text = stringResource(id = R.string.my_info_service_center),
                            showArrow = true,
                            onClick = {
                                navigator.navigate(
                                    WebViewPageDestination(
                                        initialUrl = "https://tieba.baidu.com/mo/q/hybrid-main-service/uegServiceCenter?cuid=${CuidUtils.getNewCuid()}&cuid_galaxy2=${CuidUtils.getNewCuid()}&cuid_gid=&timestamp=${System.currentTimeMillis()}&_client_version=${ClientVersion.TIEBA_V12.version}&nohead=1"
                                    )
                                )
                            },
                        )
                    }
                }

                UserSectionCard {
                    ListMenuItem(
                        icon = ImageVector.vectorResource(id = R.drawable.ic_settings_24),
                        text = stringResource(id = R.string.my_info_settings),
                        showArrow = true,
                        onClick = { navigator.navigate(SettingsPageDestination) },
                    )
                    MenuCardDivider()
                    ListMenuItem(
                        icon = ImageVector.vectorResource(id = R.drawable.ic_info_black_24),
                        text = stringResource(id = R.string.my_info_about),
                        showArrow = true,
                        onClick = { navigator.navigate(AboutPageDestination) },
                    )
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
