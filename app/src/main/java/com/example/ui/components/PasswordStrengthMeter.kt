package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.outlined.Circle
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.domain.PasswordStrengthLevel
import com.example.domain.PasswordStrengthReport
import com.example.ui.theme.LocalMonogramColors

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PasswordStrengthMeter(
    report: PasswordStrengthReport,
    modifier: Modifier = Modifier,
) {
    val extendedColors = LocalMonogramColors.current
    val activeSegments = when (report.level) {
        PasswordStrengthLevel.EMPTY -> 0
        PasswordStrengthLevel.WEAK -> 1
        PasswordStrengthLevel.FAIR -> 2
        PasswordStrengthLevel.STRONG -> 3
        PasswordStrengthLevel.VERY_STRONG -> 4
    }

    val targetAccent = when (report.level) {
        PasswordStrengthLevel.EMPTY -> MaterialTheme.colorScheme.outlineVariant
        PasswordStrengthLevel.WEAK -> extendedColors.likeCrimson
        PasswordStrengthLevel.FAIR -> extendedColors.warningAmber
        PasswordStrengthLevel.STRONG -> extendedColors.strengthTeal
        PasswordStrengthLevel.VERY_STRONG -> extendedColors.closeFriendsGreen
    }
    val accentColor by animateColorAsState(targetValue = targetAccent, label = "strength_accent")

    val levelLabel = when (report.level) {
        PasswordStrengthLevel.EMPTY -> "Password strength"
        PasswordStrengthLevel.WEAK -> "Weak"
        PasswordStrengthLevel.FAIR -> "Fair"
        PasswordStrengthLevel.STRONG -> "Strong"
        PasswordStrengthLevel.VERY_STRONG -> "Very Strong"
    }

    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, extendedColors.hairline),
        modifier = modifier
            .fillMaxWidth()
            .testTag("password_strength_meter"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = levelLabel,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = if (report.level == PasswordStrengthLevel.EMPTY) {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    } else {
                        accentColor
                    },
                    modifier = Modifier.weight(1f),
                )
                if (report.level != PasswordStrengthLevel.EMPTY) {
                    Text(
                        text = "${report.score}/100",
                        style = MaterialTheme.typography.labelMedium,
                        color = accentColor,
                        modifier = Modifier.testTag("password_strength_score"),
                    )
                }
            }

            Spacer(Modifier.height(8.dp))

            // 4-segment visual meter bar
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                repeat(4) { idx ->
                    val filled = idx < activeSegments
                    val barColor by animateColorAsState(
                        targetValue = if (filled) {
                            accentColor
                        } else {
                            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                        },
                        label = "bar_$idx",
                    )
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(6.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(barColor),
                    )
                }
            }

            Spacer(Modifier.height(8.dp))

            Text(
                text = report.feedback,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Spacer(Modifier.height(10.dp))

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                RequirementChip(label = "8+ chars", met = report.hasMinLength)
                RequirementChip(label = "a–z", met = report.hasLowercase)
                RequirementChip(label = "A–Z", met = report.hasUppercase)
                RequirementChip(label = "0–9", met = report.hasDigit)
                RequirementChip(label = "!@#", met = report.hasSymbol)
            }
        }
    }
}

@Composable
private fun RequirementChip(
    label: String,
    met: Boolean,
) {
    val extendedColors = LocalMonogramColors.current
    val fg = if (met) extendedColors.closeFriendsGreen else MaterialTheme.colorScheme.onSurfaceVariant
    val border = if (met) extendedColors.closeFriendsGreen.copy(alpha = 0.55f) else extendedColors.hairline

    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.dp, border),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
        ) {
            Icon(
                imageVector = if (met) Icons.Filled.CheckCircle else Icons.Outlined.Circle,
                contentDescription = null,
                tint = fg,
                modifier = Modifier.size(13.dp),
            )
            Spacer(Modifier.width(4.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = fg,
            )
        }
    }
}
