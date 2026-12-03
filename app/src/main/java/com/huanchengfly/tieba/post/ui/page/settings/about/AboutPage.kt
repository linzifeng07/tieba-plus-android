package com.huanchengfly.tieba.post.ui.page.settings.about

import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.ButtonDefaults
import androidx.compose.material.Icon
import androidx.compose.material.MaterialTheme
import androidx.compose.material.Text
import androidx.compose.material.TextButton
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.GppMaybe
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.huanchengfly.tieba.post.BuildConfig
import com.huanchengfly.tieba.post.R
import com.huanchengfly.tieba.post.toastShort
import com.huanchengfly.tieba.post.ui.common.theme.compose.ExtendedTheme
import com.huanchengfly.tieba.post.ui.widgets.compose.BackNavigationIcon
import com.huanchengfly.tieba.post.ui.widgets.compose.InteractionDisclaimerDialog
import com.huanchengfly.tieba.post.ui.widgets.compose.MyScaffold
import com.huanchengfly.tieba.post.ui.widgets.compose.TitleCentredToolbar
import com.huanchengfly.tieba.post.utils.appPreferences
import com.huanchengfly.tieba.post.utils.launchUrl
import com.ramcosta.composedestinations.annotation.Destination
import com.ramcosta.composedestinations.navigation.DestinationsNavigator

@Destination
@Composable
fun AboutPage(
    navigator: DestinationsNavigator,
) {
    var lastClickTime by remember { mutableLongStateOf(0L) }
    var clickCount by remember { mutableIntStateOf(0) }
    var showDisclaimerDialog by remember { mutableStateOf(false) }

    if (showDisclaimerDialog) {
        InteractionDisclaimerDialog(
            mandatory = false,
            onDismiss = { showDisclaimerDialog = false },
        )
    }

    MyScaffold(
        backgroundColor = Color.Transparent,
        topBar = {
            TitleCentredToolbar(
                title = {
                    Text(
                        text = stringResource(id = R.string.title_about),
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.h6
                    )
                },
                navigationIcon = {
                    BackNavigationIcon(onBackPressed = { navigator.navigateUp() })
                }
            )
        }
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                modifier = Modifier.weight(1f)
            ) {
                Column(
                    modifier = Modifier.align(Alignment.Center),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    val iconShape = RoundedCornerShape(22.dp)
                    Image(
                        painter = painterResource(id = R.drawable.ic_about_ios_icon),
                        contentDescription = null,
                        modifier = Modifier
                            .size(100.dp)
                            .clip(iconShape)
                            .border(
                                width = 0.5.dp,
                                color = ExtendedTheme.colors.divider.copy(alpha = 0.45f),
                                shape = iconShape,
                            )
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = stringResource(id = R.string.app_name),
                        style = MaterialTheme.typography.h6,
                        fontWeight = FontWeight.Bold,
                        color = ExtendedTheme.colors.text
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "基于 HuanCheng65 / zzc10086 的 TiebaLite (GPL-3.0) 二次修改",
                        style = MaterialTheme.typography.caption,
                        color = ExtendedTheme.colors.textSecondary,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 24.dp)
                    )
                }
            }
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .widthIn(max = 380.dp)
                    .fillMaxWidth(0.76f)
            ) {
                val context = LocalContext.current
                TextButton(
                    shape = RoundedCornerShape(100),
                    colors = ButtonDefaults.textButtonColors(
                        backgroundColor = Color(0xFFFF9500).copy(alpha = 0.12f),
                        contentColor = Color(0xFFFF9500)
                    ),
                    onClick = { showDisclaimerDialog = true },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(vertical = 4.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.GppMaybe,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(text = "发帖、回复与私信免责声明")
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                TextButton(
                    shape = RoundedCornerShape(100),
                    colors = ButtonDefaults.textButtonColors(
                        backgroundColor = ExtendedTheme.colors.text.copy(
                            alpha = 0.1f
                        ),
                        contentColor = ExtendedTheme.colors.text
                    ),
                    onClick = {
                        launchUrl(context, navigator, "https://github.com/linzifeng07/tieba-plus-android")
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(text = "Tieba Plus 源码 (GPL-3.0)", modifier = Modifier.padding(vertical = 4.dp))
                }
                Spacer(modifier = Modifier.height(8.dp))
                TextButton(
                    shape = RoundedCornerShape(100),
                    colors = ButtonDefaults.textButtonColors(
                        backgroundColor = ExtendedTheme.colors.text.copy(
                            alpha = 0.08f
                        ),
                        contentColor = ExtendedTheme.colors.textSecondary
                    ),
                    onClick = {
                        launchUrl(context, navigator, "https://github.com/zzc10086/TiebaLite")
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(text = "上游维护分支 (zzc10086/TiebaLite)", modifier = Modifier.padding(vertical = 4.dp))
                }
                Spacer(modifier = Modifier.height(8.dp))
                TextButton(
                    shape = RoundedCornerShape(100),
                    colors = ButtonDefaults.textButtonColors(
                        backgroundColor = ExtendedTheme.colors.text.copy(
                            alpha = 0.06f
                        ),
                        contentColor = ExtendedTheme.colors.textSecondary
                    ),
                    onClick = {
                        launchUrl(context, navigator, "https://github.com/HuanCheng65/TiebaLite")
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(text = "原作者项目 (HuanCheng65/TiebaLite)", modifier = Modifier.padding(vertical = 4.dp))
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = stringResource(id = R.string.tip_about, BuildConfig.VERSION_NAME),
                    style = MaterialTheme.typography.caption,
                    color = ExtendedTheme.colors.textSecondary,
                    modifier = Modifier.clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {
                            val currentTime = System.currentTimeMillis()
                            if (currentTime - lastClickTime < 500) {
                                clickCount++
                            } else {
                                clickCount = 1
                            }
                            lastClickTime = currentTime
                            if (clickCount >= 7) {
                                clickCount = 0
                                context.appPreferences.showExperimentalFeatures =
                                    !context.appPreferences.showExperimentalFeatures
                                if (context.appPreferences.showExperimentalFeatures) {
                                    context.toastShort(R.string.toast_experimental_features_enabled)
                                } else {
                                    context.toastShort(R.string.toast_experimental_features_disabled)
                                }
                            }
                        }
                    )
                )
            }
            Spacer(modifier = Modifier.height(48.dp))
        }
    }
}
