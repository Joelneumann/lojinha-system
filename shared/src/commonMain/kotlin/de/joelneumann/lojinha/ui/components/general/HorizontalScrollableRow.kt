package de.joelneumann.lojinha.ui.components.general

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import de.joelneumann.lojinha.ui.utils.draggableHorizontalScroll

/**
 * A horizontally scrollable and mouse-draggable [Row] that optionally expands to at least the
 * available width (preserving [Arrangement.SpaceBetween] on wide screens) without showing a scrollbar handle.
 */
@Composable
fun HorizontalScrollableRow(
    modifier: Modifier = Modifier,
    scrollState: ScrollState = rememberScrollState(),
    fillAvailableWidth: Boolean = false,
    horizontalArrangement: Arrangement.Horizontal = Arrangement.Start,
    verticalAlignment: Alignment.Vertical = Alignment.CenterVertically,
    content: @Composable RowScope.() -> Unit
) {
    BoxWithConstraints(modifier = modifier) {
        val minContentWidth = if (constraints.hasBoundedWidth) maxWidth else null
        Row(
            modifier = Modifier
                .draggableHorizontalScroll(scrollState)
                .let { base ->
                    if (fillAvailableWidth && minContentWidth != null) {
                        base.widthIn(min = minContentWidth)
                    } else {
                        base
                    }
                },
            horizontalArrangement = horizontalArrangement,
            verticalAlignment = verticalAlignment,
            content = content
        )
    }
}
