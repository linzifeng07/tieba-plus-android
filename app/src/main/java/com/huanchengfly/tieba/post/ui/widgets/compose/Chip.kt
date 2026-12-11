package com.huanchengfly.tieba.post.ui.widgets.compose

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.huanchengfly.tieba.post.ui.common.theme.compose.ExtendedTheme
import com.huanchengfly.tieba.post.ui.common.theme.compose.cardBorderColor
import com.huanchengfly.tieba.post.ui.common.theme.compose.invertChipBackground
import com.huanchengfly.tieba.post.ui.common.theme.compose.invertChipContent
import com.huanchengfly.tieba.post.ui.common.theme.compose.pillSurface

@Composable
fun Chip(
    text: String,
    modifier: Modifier = Modifier,
    prefixIcon: (@Composable () -> Unit)? = null,
    appendIcon: (@Composable () -> Unit)? = null,
    onClick: (() -> Unit)? = null,
    invertColor: Boolean = false,
    shape: Shape = RoundedCornerShape(100),
) {
    val color =
        if (invertColor) ExtendedTheme.colors.invertChipContent else ExtendedTheme.colors.onChip
    val backgroundColor =
        if (invertColor) ExtendedTheme.colors.invertChipBackground else ExtendedTheme.colors.pillSurface
    val borderColor =
        if (invertColor) Color.Transparent else ExtendedTheme.colors.cardBorderColor

    val animatedColor by animateColorAsState(targetValue = color, label = "ChipColor")
    val animatedBackgroundColor by animateColorAsState(
        targetValue = backgroundColor,
        label = "ChipBackgroundColor"
    )

    ProvideContentColor(color = animatedColor) {
        Row(
            modifier = modifier
                .clip(shape)
                .background(color = animatedBackgroundColor)
                .then(
                    if (borderColor != Color.Transparent) {
                        Modifier.border(width = 0.5.dp, color = borderColor, shape = shape)
                    } else {
                        Modifier
                    }
                )
                .clickable(enabled = onClick != null) {
                    onClick?.invoke()
                }
                .padding(horizontal = 12.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            prefixIcon?.let {
                Box(modifier = Modifier.size(15.dp)) {
                    it()
                }
            }
            Text(
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                text = text
            )
            appendIcon?.let {
                Box(modifier = Modifier.size(15.dp)) {
                    it()
                }
            }
        }
    }
}