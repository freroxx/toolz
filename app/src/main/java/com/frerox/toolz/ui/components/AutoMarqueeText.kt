/*
 * Copyright (C) 2026 Toolz Contributors
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

package com.frerox.toolz.ui.components

import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.frerox.toolz.ui.theme.LocalPerformanceMode

/**
 * One-line text that marquees only when it is likely to overflow, with soft
 * fading edges at both ends (the same pattern used by the Pomodoro quote
 * marquee and the full-player song title).
 *
 * Short labels stay static and ellipsize normally. In performance mode the
 * marquee is disabled entirely.
 */
@Composable
fun AutoMarqueeText(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = MaterialTheme.typography.bodyMedium,
    color: Color = Color.Unspecified,
    textAlign: TextAlign = TextAlign.Start,
    velocity: Dp = 28.dp,
    fadingEdge: Dp = 12.dp,
    marqueeThreshold: Int = 16,
) {
    val performanceMode = LocalPerformanceMode.current
    val trimmed = text.trim()
    val useMarquee = !performanceMode && trimmed.length > marqueeThreshold

    if (useMarquee) {
        Box(
            modifier = modifier.horizontalFadingEdges(
                left = fadingEdge,
                right = fadingEdge,
            ),
        ) {
            Text(
                text = trimmed,
                style = style,
                color = color,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Visible,
                textAlign = textAlign,
                modifier = Modifier.basicMarquee(
                    iterations = Int.MAX_VALUE,
                    velocity = velocity,
                ),
            )
        }
    } else {
        Text(
            text = trimmed,
            style = style,
            color = color,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = textAlign,
            modifier = modifier,
        )
    }
}
