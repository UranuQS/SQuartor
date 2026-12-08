package com.squartor.reader.ui.glass

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.ui.Alignment

/**
 * Unified vertical expand/collapse curtain motion shared across all collapsible directories,
 * TOC volume groups, inline drawers, and expandable sections app-wide (1:1 Detail Page Light Novel
 * directory curtain: spring height reveal + clipped top-down slide + subtle opacity glide).
 */
fun squartorDirectoryExpandEnter(powerSave: Boolean = false): EnterTransition =
    if (powerSave) {
        EnterTransition.None
    } else {
        expandVertically(
            animationSpec = spring(dampingRatio = 0.86f, stiffness = 420f),
            expandFrom = Alignment.Top,
        ) + slideInVertically(
            animationSpec = spring(dampingRatio = 0.86f, stiffness = 420f),
            initialOffsetY = { fullH -> -minOf(fullH, 240) },
        ) + fadeIn(tween(durationMillis = 170, easing = FastOutSlowInEasing))
    }

fun squartorDirectoryExpandExit(powerSave: Boolean = false): ExitTransition =
    if (powerSave) {
        ExitTransition.None
    } else {
        shrinkVertically(
            animationSpec = spring(dampingRatio = 0.90f, stiffness = 460f),
            shrinkTowards = Alignment.Top,
        ) + slideOutVertically(
            animationSpec = spring(dampingRatio = 0.90f, stiffness = 460f),
            targetOffsetY = { fullH -> -minOf(fullH, 240) },
        ) + fadeOut(tween(durationMillis = 130, easing = FastOutSlowInEasing))
    }

fun squartorDirectoryChevronSpring(powerSave: Boolean = false): AnimationSpec<Float> =
    if (powerSave) {
        tween(0)
    } else {
        spring(dampingRatio = 0.78f, stiffness = 460f)
    }
