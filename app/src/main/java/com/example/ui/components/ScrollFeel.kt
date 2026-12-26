package com.example.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.LocalOverscrollConfiguration
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.FlingBehavior
import androidx.compose.foundation.gestures.ScrollableDefaults
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import com.example.ui.theme.StillnessThemeTokens
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * Native Android spline-based inertial fling physics (the same continuous momentum curve
 * used by flagship system Settings and WhatsApp chat lists), replacing artificial decay
 * friction or lingering sub-pixel tails.
 */
@Composable
fun rememberPremiumFlingBehavior(): FlingBehavior = ScrollableDefaults.flingBehavior()

private class JobHolder(var job: Job? = null)

/**
 * Wraps scrollable content with a zero-recomposition GPU-translated rubber-band edge cushion
 * at the top and bottom bounds.
 *
 * Uses [mutableFloatStateOf] read strictly inside [graphicsLayer] so dragging past an edge
 * never triggers recomposition or relayout of the list items.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ElasticScrollContainer(
    modifier: Modifier = Modifier,
    allowTopOverscroll: () -> Boolean = { true },
    content: @Composable () -> Unit
) {
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val allowTopState = rememberUpdatedState(allowTopOverscroll)
    val maxPullPx = remember(density) { with(density) { 64.dp.toPx() } }

    val overscrollOffset = remember { mutableFloatStateOf(0f) }
    val overscrollAnim = remember { Animatable(0f) }
    val snapJobHolder = remember { JobHolder() }

    val elasticConnection = remember(maxPullPx) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (source != NestedScrollSource.UserInput) return Offset.Zero
                val current = overscrollOffset.floatValue
                if (abs(current) <= 0.1f) return Offset.Zero

                if ((current > 0f && available.y < 0f) || (current < 0f && available.y > 0f)) {
                    snapJobHolder.job?.cancel()
                    val next = if (current > 0f) {
                        (current + available.y).coerceAtLeast(0f)
                    } else {
                        (current + available.y).coerceAtMost(0f)
                    }
                    val consumed = next - current
                    overscrollOffset.floatValue = next
                    return Offset(0f, consumed)
                }
                return Offset.Zero
            }

            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource
            ): Offset {
                if (source != NestedScrollSource.UserInput || abs(available.y) <= 0.1f) {
                    return Offset.Zero
                }
                if (available.y > 0f && !allowTopState.value()) {
                    return Offset.Zero
                }
                snapJobHolder.job?.cancel()
                val current = overscrollOffset.floatValue
                val ratio = (abs(current) / maxPullPx).coerceIn(0f, 0.90f)
                val dampedDelta = available.y * 0.36f * (1f - ratio)
                overscrollOffset.floatValue = (current + dampedDelta).coerceIn(-maxPullPx, maxPullPx)
                return Offset(0f, available.y)
            }

            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                snapJobHolder.job?.cancel()
                val current = overscrollOffset.floatValue
                if (abs(current) > 0.5f) {
                    snapJobHolder.job = scope.launch {
                        overscrollAnim.snapTo(current)
                        overscrollAnim.animateTo(
                            targetValue = 0f,
                            animationSpec = spring(
                                dampingRatio = Spring.DampingRatioNoBouncy,
                                stiffness = 340f
                            )
                        ) {
                            overscrollOffset.floatValue = value
                        }
                    }
                }
                return available
            }
        }
    }

    CompositionLocalProvider(LocalOverscrollConfiguration provides null) {
        Box(
            modifier = modifier
                .clipToBounds()
                .nestedScroll(elasticConnection)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        translationY = overscrollOffset.floatValue
                    }
            ) {
                content()
            }
        }
    }
}

/**
 * Continuous, zero-snap, zero-relayout scrolling scaffold modeled after native WhatsApp / Settings lists:
 * - The large title & subtitle live directly as the first item inside [LazyColumn] so dragging anywhere
 *   on screen moves the list 1:1 with zero `onPreScroll` interception and zero forced snapping.
 * - The compact top bar is a static pinned GPU layer whose alpha/offset derive strictly inside
 *   [graphicsLayer], eliminating per-pixel measure/layout passes and list recompositions.
 * - Tapping the visible compact bar performs a smooth programmatic jump to the top.
 */
@Composable
fun SettingsStyleCollapsingScaffold(
    title: String,
    subtitle: String,
    listState: LazyListState,
    modifier: Modifier = Modifier,
    horizontalPadding: Dp = 20.dp,
    verticalSpacing: Dp = 16.dp,
    bottomPadding: Dp = 24.dp,
    compactTrailing: @Composable RowScope.() -> Unit = {},
    content: LazyListScope.() -> Unit
) {
    val tokens = StillnessThemeTokens.colors
    val density = LocalDensity.current
    val coroutineScope = rememberCoroutineScope()
    val flingBehavior = rememberPremiumFlingBehavior()
    val interactionSource = remember { MutableInteractionSource() }

    val fadeStartPx = remember(density) { with(density) { 28.dp.toPx() } }
    val fadeRangePx = remember(density) { with(density) { 52.dp.toPx() } }
    val slidePx = remember(density) { with(density) { 8.dp.toPx() } }

    // Boolean threshold changes at most once when crossing the pinned bar boundary (never per pixel)
    val isCompactBarInteractive by remember(listState, fadeStartPx) {
        derivedStateOf {
            listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > fadeStartPx
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        ElasticScrollContainer(modifier = Modifier.fillMaxSize()) {
            LazyColumn(
                state = listState,
                flingBehavior = flingBehavior,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = horizontalPadding,
                    end = horizontalPadding,
                    top = 12.dp,
                    bottom = bottomPadding
                ),
                verticalArrangement = Arrangement.spacedBy(verticalSpacing)
            ) {
                item(key = "collapsing_title_header", contentType = "screen_header") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp, bottom = 4.dp)
                            .graphicsLayer {
                                val scrollY = if (listState.firstVisibleItemIndex == 0) {
                                    listState.firstVisibleItemScrollOffset.toFloat()
                                } else {
                                    fadeStartPx + fadeRangePx
                                }
                                val progress = (scrollY / (fadeStartPx + fadeRangePx)).coerceIn(0f, 1f)
                                alpha = 1f - (progress * 0.85f)
                                translationY = (scrollY * 0.14f).coerceIn(0f, fadeRangePx * 0.35f)
                            }
                    ) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.headlineMedium,
                            color = tokens.textPrimary
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodyMedium,
                            color = tokens.textSecondary
                        )
                    }
                }
                content()
            }
        }

        // Static pinned compact top bar overlaid via GPU graphicsLayer (zero measure/layout per pixel)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .graphicsLayer {
                    val scrollY = if (listState.firstVisibleItemIndex == 0) {
                        listState.firstVisibleItemScrollOffset.toFloat()
                    } else {
                        fadeStartPx + fadeRangePx
                    }
                    val progress = ((scrollY - fadeStartPx) / fadeRangePx).coerceIn(0f, 1f)
                    alpha = progress
                    translationY = (1f - progress) * -slidePx
                }
                .background(tokens.surface.copy(alpha = 0.97f))
                .then(
                    if (isCompactBarInteractive) {
                        Modifier.clickable(
                            interactionSource = interactionSource,
                            indication = null,
                            onClick = {
                                coroutineScope.launch {
                                    listState.animateScrollToItem(0)
                                }
                            }
                        )
                    } else {
                        Modifier
                    }
                )
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .padding(horizontal = horizontalPadding),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    color = tokens.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                compactTrailing()
            }
            HorizontalDivider(color = tokens.border, thickness = 1.dp)
        }
    }
}
