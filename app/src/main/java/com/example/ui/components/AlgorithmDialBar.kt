package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.theme.JetBrainsMonoFontFamily
import kotlin.math.roundToInt

/**
 * Interactive Liquid Glass "Algorithm Dial" surfaced right at the top of HomeFeedScreen.
 * Lets users smoothly dial between Friends Chrono (0), Local Buzz (1), Viral Heat (2),
 * and Fresh Creators (3) in real time, or expand the full AlgorithmDeciderSheet.
 */
@Composable
fun AlgorithmDialBar(
    dialPosition: Float,
    onDialChanged: (Float) -> Unit,
    onOpenFullTuning: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val stops = listOf(
        stringResource(R.string.dial_stop_friends),
        stringResource(R.string.dial_stop_local),
        stringResource(R.string.dial_stop_viral),
        stringResource(R.string.dial_stop_fresh),
    )
    val nearestIndex = dialPosition.roundToInt().coerceIn(0, 3)
    val accentColor = when (nearestIndex) {
        0 -> Color(0xFF10B981)
        1 -> Color(0xFF38BDF8)
        2 -> Color(0xFFF43F5E)
        else -> Color(0xFFC084FC)
    }

    ProfileGlassCard(
        cornerRadius = 22.dp,
        thickMul = 0.92f,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 5.dp)
            .testTag("algorithm_dial_bar"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 8.dp, top = 10.dp, bottom = 10.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Text(
                        text = stringResource(R.string.dial_title),
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = accentColor.copy(alpha = 0.16f),
                    ) {
                        Text(
                            text = stops[nearestIndex],
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = accentColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
                        )
                    }
                }

                IconButton(
                    onClick = onOpenFullTuning,
                    modifier = Modifier
                        .size(36.dp)
                        .testTag("algorithm_dial_expand_button"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Tune,
                        contentDescription = stringResource(R.string.dial_expand_cd),
                        tint = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }

            Slider(
                value = dialPosition.coerceIn(0f, 3f),
                onValueChange = onDialChanged,
                valueRange = 0f..3f,
                colors = SliderDefaults.colors(
                    thumbColor = accentColor,
                    activeTrackColor = accentColor,
                    inactiveTrackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.16f),
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(28.dp)
                    .padding(end = 6.dp)
                    .testTag("algorithm_dial_slider"),
            )

            Spacer(Modifier.height(2.dp))

            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(end = 6.dp),
            ) {
                stops.forEachIndexed { idx, label ->
                    val selected = idx == nearestIndex
                    Text(
                        text = label,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 9.5.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        color = if (selected) accentColor else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (selected) accentColor.copy(alpha = 0.10f) else Color.Transparent)
                            .clickable { onDialChanged(idx.toFloat()) }
                            .padding(horizontal = 5.dp, vertical = 3.dp)
                            .testTag("algorithm_dial_stop_$idx"),
                    )
                }
            }
        }
    }
}
