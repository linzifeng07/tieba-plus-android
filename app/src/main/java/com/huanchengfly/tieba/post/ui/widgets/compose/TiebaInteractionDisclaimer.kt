package com.huanchengfly.tieba.post.ui.widgets.compose

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.Button
import androidx.compose.material.ButtonDefaults
import androidx.compose.material.Divider
import androidx.compose.material.Icon
import androidx.compose.material.OutlinedTextField
import androidx.compose.material.Surface
import androidx.compose.material.Text
import androidx.compose.material.TextFieldDefaults
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.GppMaybe
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalTextToolbar
import androidx.compose.ui.platform.TextToolbar
import androidx.compose.ui.platform.TextToolbarStatus
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.huanchengfly.tieba.post.toastShort
import com.huanchengfly.tieba.post.ui.common.theme.compose.ExtendedTheme
import com.huanchengfly.tieba.post.utils.appPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 首次启动强制阅读确认的「发帖、回复与私信功能免责声明」（对齐 iOS v2.2.0-plus.9 / plus.10）：
 * - 首次打开 App 全屏强制阅读确认，不可跳过、不可返回键关闭；
 * - 需在禁粘贴输入框中完整手动输入「我已阅读并同意该免责声明」12 字后，「同意并继续使用」按钮才解锁；
 * - 同步提供只读查看弹窗（用于「设置 → 关于」、发帖/回复工具栏及私信聊天页顶栏）与发送前兜底校验。
 */
object TiebaInteractionDisclaimer {
    const val REQUIRED_PHRASE = "我已阅读并同意该免责声明"
    private const val PREF_FILE = "tieba_plus_disclaimer"
    private const val KEY_ACCEPTED = "interaction_disclaimer_accepted_v1"

    private val _acceptedFlow = MutableStateFlow<Boolean?>(null)

    fun isAccepted(context: Context): Boolean {
        _acceptedFlow.value?.let { return it }
        val prefs = context.applicationContext.getSharedPreferences(PREF_FILE, Context.MODE_PRIVATE)
        val accepted = prefs.getBoolean(KEY_ACCEPTED, false) ||
            context.applicationContext.appPreferences.interactionDisclaimerAcceptedV1
        if (accepted && !prefs.getBoolean(KEY_ACCEPTED, false)) {
            prefs.edit().putBoolean(KEY_ACCEPTED, true).apply()
        }
        _acceptedFlow.value = accepted
        return accepted
    }

    fun observeAccepted(context: Context): StateFlow<Boolean?> {
        if (_acceptedFlow.value == null) {
            isAccepted(context)
        }
        return _acceptedFlow.asStateFlow()
    }

    fun markAccepted(context: Context) {
        val appCtx = context.applicationContext
        appCtx.getSharedPreferences(PREF_FILE, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_ACCEPTED, true)
            .apply()
        appCtx.appPreferences.interactionDisclaimerAcceptedV1 = true
        _acceptedFlow.value = true
    }

    internal data class Clause(
        val title: String,
        val body: String,
    )

    internal val clauses: List<Clause> = listOf(
        Clause(
            title = "1. 第三方客户端与账号风控风险",
            body = "Tieba Plus 为非官方开源第三方客户端，发帖、回复（含楼中楼）及私信功能均基于公开社区协议实现，与百度贴吧官方无任何关联。使用第三方客户端进行高频发帖、回复、私信，或在异常网络/账号环境下操作，可能触发百度官方安全风控策略，存在弹出验证码、系统吞贴、发言或私信受限、禁言乃至账号封禁等风险。"
        ),
        Clause(
            title = "2. 内容合规与法律责任自负",
            body = "使用发帖、回复及私信功能时，请严格遵守国家法律法规及百度贴吧社区规范，文明发言、理性交流，严禁发布违法违规、色情低俗、侵权诽谤、广告刷屏或骚扰信息。您通过本应用发布或发送的全部文字、图片及私信内容，均由您本人独立承担全部法律责任与平台处罚后果。"
        ),
        Clause(
            title = "3. 免责说明与使用建议",
            body = "本应用按「现状」免费开源提供，开发者不对其可用性、稳定性及第三方接口兼容性作任何明示或默示担保，亦不对使用发帖、回复、私信等功能所引发的账号异常、内容丢失、封禁或任何直接/间接损失承担责任。如您对账号安全有顾虑，请优先使用官方百度贴吧客户端执行上述操作。"
        ),
    )
}

private val DisclaimerOrange = Color(0xFFFF9500)
private val DisclaimerGreen = Color(0xFF34C759)

/**
 * 禁用长按菜单中的「粘贴」操作，保证确认语句由用户手动输入，同时完全不影响中文拼音输入法候选词上屏。
 */
private object NoPasteTextToolbar : TextToolbar {
    override val status: TextToolbarStatus = TextToolbarStatus.Hidden
    override fun hide() = Unit
    override fun showMenu(
        rect: Rect,
        onCopyRequested: (() -> Unit)?,
        onPasteRequested: (() -> Unit)?,
        onCutRequested: (() -> Unit)?,
        onSelectAllRequested: (() -> Unit)?,
    ) = Unit
}

@Composable
fun rememberDisclaimerAccepted(): Boolean {
    val context = LocalContext.current
    val state by remember(context) { TiebaInteractionDisclaimer.observeAccepted(context) }.collectAsState()
    return state ?: TiebaInteractionDisclaimer.isAccepted(context)
}

/**
 * 全屏对话框承载的免责声明（支持只读查看或发帖/私信前兜底强制确认）。
 */
@Composable
fun InteractionDisclaimerDialog(
    mandatory: Boolean,
    onDismiss: () -> Unit,
    onAccepted: () -> Unit = {},
) {
    Dialog(
        onDismissRequest = {
            if (!mandatory) onDismiss()
        },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = !mandatory,
            dismissOnClickOutside = !mandatory,
            decorFitsSystemWindows = false,
        )
    ) {
        InteractionDisclaimerScreen(
            mandatory = mandatory,
            onAccepted = {
                onAccepted()
                onDismiss()
            },
            onCloseReadOnly = onDismiss,
        )
    }
}

/**
 * 与 iOS `TiebaDisclaimerViewController` 视觉完全一致的免责声明页面。
 */
@Composable
fun InteractionDisclaimerScreen(
    mandatory: Boolean,
    onAccepted: () -> Unit = {},
    onCloseReadOnly: () -> Unit = {},
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val focusManager = LocalFocusManager.current
    val clipboardManager = LocalClipboardManager.current
    val isAccepted = rememberDisclaimerAccepted()

    var textFieldValue by remember { mutableStateOf(TextFieldValue("")) }
    val scrollState = rememberScrollState()

    val trimmed = textFieldValue.text.trim()
    val isMatched = textFieldValue.composition == null && trimmed == TiebaInteractionDisclaimer.REQUIRED_PHRASE

    val primaryColor = ExtendedTheme.colors.primary
    val bgColor = ExtendedTheme.colors.windowBackground
    val cardColor = ExtendedTheme.colors.card
    val dividerColor = ExtendedTheme.colors.divider
    val textColor = ExtendedTheme.colors.text
    val secondaryTextColor = ExtendedTheme.colors.textSecondary

    // 强制模式下屏蔽系统返回键，防止绕过免责声明
    BackHandler(enabled = mandatory) {
        // 不可跳过
    }

    LaunchedEffect(isMatched) {
        if (mandatory && isMatched) {
            scrollState.animateScrollTo(scrollState.maxValue)
        }
    }

    fun submitAccept() {
        if (!isMatched) {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            return
        }
        focusManager.clearFocus()
        TiebaInteractionDisclaimer.markAccepted(context)
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        onAccepted()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(bgColor)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = { focusManager.clearFocus() }
            )
    ) {
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 560.dp)
                    .fillMaxWidth()
                    .verticalScroll(scrollState)
                    .padding(horizontal = 16.dp, vertical = 20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                // 顶部橙色盾牌图标 + 居中标题区
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .clip(RoundedCornerShape(28.dp))
                            .background(DisclaimerOrange.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.GppMaybe,
                            contentDescription = null,
                            tint = DisclaimerOrange,
                            modifier = Modifier.size(28.dp),
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "发帖、回复与私信免责声明",
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold,
                        color = textColor,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = if (mandatory) {
                            "首次使用 Tieba Plus 前，请完整阅读以下条款并手动输入确认语句"
                        } else {
                            "发帖、回复（含楼中楼）与私信功能使用须知"
                        },
                        fontSize = 14.sp,
                        color = secondaryTextColor,
                        textAlign = TextAlign.Center,
                        lineHeight = 20.sp,
                    )
                }

                // 三条核心声明卡片
                Surface(
                    color = cardColor,
                    shape = RoundedCornerShape(16.dp),
                    elevation = 0.dp,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        TiebaInteractionDisclaimer.clauses.forEachIndexed { index, clause ->
                            if (index > 0) {
                                Divider(color = dividerColor, thickness = 0.5.dp)
                            }
                            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                Text(
                                    text = clause.title,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = textColor,
                                )
                                Text(
                                    text = clause.body,
                                    fontSize = 14.sp,
                                    color = secondaryTextColor,
                                    lineHeight = 21.sp,
                                )
                            }
                        }
                    }
                }

                // 底部确认输入卡（首次强制）或已同意绿色徽章（只读回看）
                if (mandatory) {
                    Surface(
                        color = cardColor,
                        shape = RoundedCornerShape(16.dp),
                        elevation = 0.dp,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text(
                                text = "请手动输入以下确认语句后继续使用：",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium,
                                color = textColor,
                            )

                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(primaryColor.copy(alpha = 0.10f))
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = TiebaInteractionDisclaimer.REQUIRED_PHRASE,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = primaryColor,
                                    textAlign = TextAlign.Center,
                                )
                            }

                            val borderColor = when {
                                isMatched -> DisclaimerGreen
                                trimmed.isEmpty() -> dividerColor
                                else -> DisclaimerOrange
                            }

                            CompositionLocalProvider(LocalTextToolbar provides NoPasteTextToolbar) {
                                OutlinedTextField(
                                    value = textFieldValue,
                                    onValueChange = { incoming ->
                                        val delta = incoming.text.length - textFieldValue.text.length
                                        val looksLikePaste = delta >= 2 &&
                                            textFieldValue.composition == null &&
                                            incoming.composition == null &&
                                            run {
                                                val clip = clipboardManager.getText()?.text.orEmpty()
                                                clip.length >= 2 && incoming.text.contains(clip) && !textFieldValue.text.contains(clip)
                                            }
                                        if (looksLikePaste) {
                                            context.toastShort("请手动输入确认语句，不支持粘贴")
                                        } else {
                                            textFieldValue = incoming
                                        }
                                    },
                                    placeholder = {
                                        Text(
                                            text = "请输入：${TiebaInteractionDisclaimer.REQUIRED_PHRASE}",
                                            fontSize = 15.sp,
                                            color = secondaryTextColor.copy(alpha = 0.65f),
                                        )
                                    },
                                    singleLine = true,
                                    textStyle = TextStyle(
                                        fontSize = 15.sp,
                                        color = textColor,
                                    ),
                                    shape = RoundedCornerShape(12.dp),
                                    colors = TextFieldDefaults.outlinedTextFieldColors(
                                        textColor = textColor,
                                        backgroundColor = ExtendedTheme.colors.chip.copy(alpha = 0.45f),
                                        focusedBorderColor = borderColor,
                                        unfocusedBorderColor = borderColor,
                                        cursorColor = primaryColor,
                                    ),
                                    keyboardOptions = KeyboardOptions(
                                        autoCorrect = false,
                                        imeAction = ImeAction.Done,
                                    ),
                                    keyboardActions = KeyboardActions(
                                        onDone = {
                                            if (isMatched) {
                                                submitAccept()
                                            } else {
                                                focusManager.clearFocus()
                                            }
                                        }
                                    ),
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }

                            val (statusText, statusColor) = when {
                                isMatched -> "✓ 已核对一致，点击下方「同意并继续使用」即可进入应用" to DisclaimerGreen
                                trimmed.isEmpty() -> "需完整手动输入上方 12 字确认语句后方可解锁继续按钮" to secondaryTextColor
                                else -> "输入内容与确认语句尚未完全一致，请核对后继续输入" to DisclaimerOrange
                            }
                            Text(
                                text = statusText,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                color = statusColor,
                                lineHeight = 18.sp,
                            )
                        }
                    }
                } else if (isAccepted) {
                    Text(
                        text = "✓ 您已阅读并输入同意本免责声明",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        color = DisclaimerGreen,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                    )
                }
            }
        }

        // 底部固定操作栏
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(bgColor),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Divider(color = dividerColor, thickness = 0.5.dp)
            Box(
                modifier = Modifier
                    .widthIn(max = 560.dp)
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
            ) {
                val buttonEnabled = !mandatory || isMatched
                Button(
                    onClick = {
                        if (mandatory) {
                            submitAccept()
                        } else {
                            onCloseReadOnly()
                        }
                    },
                    enabled = buttonEnabled,
                    shape = RoundedCornerShape(100),
                    elevation = ButtonDefaults.elevation(0.dp, 0.dp, 0.dp),
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
                    colors = ButtonDefaults.buttonColors(
                        backgroundColor = primaryColor,
                        contentColor = Color.White,
                        disabledBackgroundColor = ExtendedTheme.colors.chip,
                        disabledContentColor = secondaryTextColor,
                    ),
                    border = if (!buttonEnabled) BorderStroke(0.5.dp, dividerColor.copy(alpha = 0.5f)) else null,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 50.dp),
                ) {
                    Text(
                        text = if (mandatory) "同意并继续使用" else "我知道了",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
    }
}
