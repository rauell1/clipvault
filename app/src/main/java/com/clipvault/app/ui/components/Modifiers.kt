package com.clipvault.app.ui.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.material3.ripple
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier

/** Clickable with the standard MD3 ripple and no focus/semantics surprises. */
fun Modifier.clickableNoRipple(onClick: () -> Unit): Modifier {
    return this.then(
        Modifier.clickable(
            interactionSource = remember { MutableInteractionSource() },
            indication = null,
            onClick = onClick,
        ),
    )
}

@OptIn(ExperimentalFoundationApi::class)
fun Modifier.rippleClickable(onClick: () -> Unit): Modifier {
    return this.then(
        Modifier.clickable(
            interactionSource = remember { MutableInteractionSource() },
            indication = ripple(),
            onClick = onClick,
        ),
    )
}

@OptIn(ExperimentalFoundationApi::class)
fun Modifier.longPressClickable(
    onLongClick: () -> Unit,
    onClick: () -> Unit = {},
): Modifier = this.then(
    Modifier.combinedClickable(
        interactionSource = remember { MutableInteractionSource() },
        indication = ripple(),
        onLongClick = onLongClick,
        onClick = onClick,
    ),
)
