package com.hypedmike.whatsapphelper.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

private val ThumbHeight = 56.dp

/**
 * A handle to drag through a long list. While it is dragged, it shows the [label] of the first
 * visible item. Hidden when the whole list fits on the screen.
 */
@Composable
fun FastScroller(listState: LazyListState, label: (Int) -> String, modifier: Modifier = Modifier) {
    val canScroll by remember(listState) {
        derivedStateOf { listState.canScrollForward || listState.canScrollBackward }
    }
    if (!canScroll) return

    // Follows the finger while dragging, and the list otherwise.
    var draggedTo by remember { mutableStateOf<Float?>(null) }

    BoxWithConstraints(modifier = modifier.fillMaxHeight()) {
        val trackPx = with(LocalDensity.current) { (maxHeight - ThumbHeight).toPx() }
            .coerceAtLeast(1f)
        val dragState = rememberDraggableState { delta ->
            val fraction = ((draggedTo ?: listState.scrollFraction()) + delta / trackPx)
                .coerceIn(0f, 1f)
            draggedTo = fraction
            listState.scrollToFraction(fraction)
        }

        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .offset {
                    val fraction = draggedTo ?: listState.scrollFraction()
                    IntOffset(x = 0, y = (fraction * trackPx).roundToInt())
                }
                .height(ThumbHeight)
        ) {
            if (draggedTo != null) {
                Surface(
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .padding(end = 48.dp),
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Text(
                        text = label(listState.firstVisibleItemIndex),
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
            // Wider than it looks, so it is easy to grab.
            Box(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .width(32.dp)
                    .fillMaxHeight()
                    .systemGestureExclusion()
                    .draggable(
                        state = dragState,
                        orientation = Orientation.Vertical,
                        startDragImmediately = true,
                        onDragStarted = { draggedTo = listState.scrollFraction() },
                        onDragStopped = { draggedTo = null }
                    )
                    .wrapContentWidth(Alignment.End)
                    .padding(end = 4.dp)
                    .width(6.dp)
                    .background(MaterialTheme.colorScheme.primary, CircleShape)
            )
        }
    }
}

/** How many items can be scrolled past before the end, assuming they are about equally tall. */
private fun LazyListState.scrollableItems(): Float {
    val visible = layoutInfo.visibleItemsInfo
    if (visible.isEmpty()) return 0f
    val itemHeight = visible.sumOf { it.size }.toFloat() / visible.size
    val viewportHeight = layoutInfo.viewportEndOffset - layoutInfo.viewportStartOffset
    return (layoutInfo.totalItemsCount - viewportHeight / itemHeight).coerceAtLeast(0f)
}

/** 0 at the top of the list, 1 at the end. */
private fun LazyListState.scrollFraction(): Float {
    val scrollable = scrollableItems()
    val firstHeight = layoutInfo.visibleItemsInfo.firstOrNull()?.size ?: return 0f
    if (scrollable == 0f || firstHeight == 0) return 0f
    val scrolled = firstVisibleItemIndex + firstVisibleItemScrollOffset.toFloat() / firstHeight
    return (scrolled / scrollable).coerceIn(0f, 1f)
}

private fun LazyListState.scrollToFraction(fraction: Float) {
    val firstHeight = layoutInfo.visibleItemsInfo.firstOrNull()?.size ?: return
    val target = fraction * scrollableItems()
    val index = target.toInt()
    requestScrollToItem(index, ((target - index) * firstHeight).roundToInt())
}
