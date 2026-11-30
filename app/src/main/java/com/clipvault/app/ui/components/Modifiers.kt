package com.clipvault.app.ui.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier

/**
 * Clickable with the standard MD3 ripple.
 *
 * These are `@Composable` extensions because they allocate an interaction source
 * and a ripple indication — both only valid inside composition.
 */
fun Modifier.clickableNoRipple(onClick: () -> Unit): Modifier {
    return this.then(
        Modifier.clickable(
            interactionSource = MutableInteractionSource(),
            indication = null,
            onClick = onClick,
        ),
    )
}

@Composable
fun Modifier.rippleClickable(onClick: () -> Unit): Modifier {
    val interactionSource = remember { MutableInteractionSource() }
    return this.then(
        Modifier.clickable(
            interactionSource = interactionSource,
            indication = ripple(),
            onClick = onClick,
        ),
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun Modifier.longPressClickable(
    onLongClick: () -> Unit,
    onClick: () -> Unit = {},
): Modifier {
    val interactionSource = remember { MutableInteractionSource() }
    return this.then(
        Modifier.combinedClickable(
            interactionSource = interactionSource,
            indication = ripple(),
            onLongClick = onLongClick,
            onClick = onClick,
        ),
    )
}
