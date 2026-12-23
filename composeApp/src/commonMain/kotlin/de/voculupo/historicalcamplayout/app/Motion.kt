package de.voculupo.historicalcamplayout.app

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.unit.IntOffset

/**
 * How things come and go, in one place so the app moves the same everywhere. Android's "remove animations"
 * setting switches all of it off.
 */
internal object Motion {
    private const val SCREEN_MS = 400
    private const val STEP_MS = 300
    private const val FADE_OUT_MS = 90

    private val screenSlide = tween<IntOffset>(SCREEN_MS, easing = FastOutSlowInEasing)
    private val stepSlide = tween<IntOffset>(STEP_MS, easing = FastOutSlowInEasing)

    /** The plan slides over the overview, which gives way a little. Nothing is cross-faded: that would show both at once. */
    val openScreen =
        slideInHorizontally(screenSlide) { it } togetherWith
            slideOutHorizontally(screenSlide) { -it / 4 }

    /** The same way back. */
    val closeScreen =
        slideInHorizontally(screenSlide) { -it / 4 } togetherWith
            slideOutHorizontally(screenSlide) { it }

    /** Inside a screen: what lies [forward] comes from the right, the way back from the left, one after the other. */
    fun step(forward: Boolean): ContentTransform {
        val sign = if (forward) 1 else -1
        return (
            slideInHorizontally(
                stepSlide,
            ) { sign * it / 10 } + fadeIn(tween(STEP_MS - FADE_OUT_MS, delayMillis = FADE_OUT_MS))
        ) togetherWith
            (slideOutHorizontally(stepSlide) { -sign * it / 10 } + fadeOut(tween(FADE_OUT_MS)))
    }

    /** Follows the finger: the plan is pushed off to [toRight], and the overview shows up under it. */
    fun backGesture(toRight: Boolean): ContentTransform {
        val sign = if (toRight) 1 else -1
        return slideInHorizontally(screenSlide) { -sign * it / 4 } togetherWith
            (slideOutHorizontally(screenSlide) { sign * it } + scaleOut(tween(SCREEN_MS), targetScale = 0.94f))
    }

    /** Cards in the middle of the screen. */
    val cardIn: EnterTransition = fadeIn() + scaleIn(initialScale = 0.94f)
    val cardOut: ExitTransition = fadeOut() + scaleOut(targetScale = 0.94f)

    /** Hints under the bar at the top, and what sits at the bottom edge. */
    val fromTop: EnterTransition = fadeIn() + slideInVertically { -it / 2 }
    val toTop: ExitTransition = fadeOut() + slideOutVertically { -it / 2 }
    val fromBottom: EnterTransition = fadeIn() + slideInVertically { it / 2 }
    val toBottom: ExitTransition = fadeOut() + slideOutVertically { it / 2 }

    /** A number that goes [up] pushes the old one out at the top, one that goes down at the bottom. */
    fun count(up: Boolean): ContentTransform {
        val sign = if (up) 1 else -1
        return (slideInVertically { sign * it / 2 } + fadeIn()) togetherWith (slideOutVertically { -sign * it / 2 } + fadeOut())
    }

    /** Parts of a list or form: what follows makes room and closes up again. */
    val unfold: EnterTransition = fadeIn() + expandVertically()
    val fold: ExitTransition = fadeOut() + shrinkVertically()
}

private class Last<T : Any>(
    var value: T?,
)

/** Shows [content] while there is a [value]. On the way out it keeps showing the last one, not an empty shell. */
@Composable
internal fun <T : Any> AnimatedValue(
    value: T?,
    modifier: Modifier = Modifier,
    enter: EnterTransition = Motion.unfold,
    exit: ExitTransition = Motion.fold,
    content: @Composable (T) -> Unit,
) {
    val last = remember { Last(value) }
    if (value != null) last.value = value
    AnimatedVisibility(visible = value != null, modifier = modifier, enter = enter, exit = exit) {
        (value ?: last.value)?.let { content(it) }
    }
}

private class AnimatedRow<T>(
    val key: Any,
    var item: T,
    val visible: MutableTransitionState<Boolean>,
)

private class AnimatedRowList<T>(
    var rows: List<AnimatedRow<T>>? = null,
) {
    /** [items] in their order; rows that are gone stay where they were until they have folded away. */
    fun update(
        items: List<T>,
        keyOf: (T) -> Any,
    ): List<AnimatedRow<T>> {
        val old = rows
        val byKey = old.orEmpty().associateBy { it.key }
        val next =
            items
                .map { item ->
                    val row = byKey[keyOf(item)] ?: AnimatedRow(keyOf(item), item, MutableTransitionState(old == null))
                    row.item = item
                    row.visible.targetState = true
                    row
                }.toMutableList()
        val present = next.mapTo(mutableSetOf()) { it.key }
        old.orEmpty().forEachIndexed { index, row ->
            if (row.key in present) return@forEachIndexed
            row.visible.targetState = false
            if (row.visible.currentState) next.add(index.coerceAtMost(next.size), row)
        }
        rows = next
        return next
    }
}

/** A column whose rows fold in and out when [items] change; [key] tells which row is which. */
@Composable
internal fun <T> AnimatedRows(
    items: List<T>,
    key: (T) -> Any,
    modifier: Modifier = Modifier,
    row: @Composable (index: Int, item: T) -> Unit,
) {
    val list = remember { AnimatedRowList<T>() }
    Column(modifier = modifier) {
        list.update(items, key).forEachIndexed { index, entry ->
            key(entry.key) {
                AnimatedVisibility(visibleState = entry.visible, enter = Motion.unfold, exit = Motion.fold) { row(index, entry.item) }
            }
        }
    }
}

/** A short bounce up to [size] whenever [value] changes and [on] says it is worth one, such as a tile that gets chosen. */
@Composable
internal fun <T> Modifier.bounce(
    value: T,
    size: Float = 1.05f,
    on: (before: T, now: T) -> Boolean,
): Modifier {
    val scale = remember { Animatable(1f) }
    val isWorthIt by rememberUpdatedState(on)
    var before by remember { mutableStateOf(value) }
    LaunchedEffect(value) {
        val worthIt = isWorthIt(before, value)
        before = value
        if (worthIt) scale.animateTo(size, tween(110))
        scale.animateTo(1f, spring(Spring.DampingRatioMediumBouncy))
    }
    return scale(scale.value)
}
