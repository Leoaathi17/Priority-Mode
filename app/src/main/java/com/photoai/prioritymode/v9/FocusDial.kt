package com.photoai.prioritymode.v9

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * High-craft Jetpack Compose Focus countdown widget supporting all 4 dial styles:
 * Minimal Ring, Braun Ticks, Nothing/Leica Dotted Arc, and Zen Slim Bar.
 */
@Composable
fun FocusDial(
    timeText: String,
    subtitle: String,
    progressFraction: Float,
    active: Boolean,
    style: DialStyle = LocalAppearance.current.dialStyle,
    diameter: Dp = 186.dp,
    primaryLabel: String = if (active) "+5 min" else "Start Focus",
    onPrimaryClick: () -> Unit,
    secondaryLabel: String? = if (active) "Stop" else null,
    onSecondaryClick: (() -> Unit)? = null
) {
    val c = LocalPmColors.current
    val animProgress by animateFloatAsState(
        targetValue = progressFraction.coerceIn(0f, 1f),
        animationSpec = spring(stiffness = Spring.StiffnessLow),
        label = "focusProgress"
    )

    if (style == DialStyle.SLIM) {
        Column(modifier = Modifier.fillMaxWidth()) {
            LinearProgressIndicator(
                progress = { animProgress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(999.dp)),
                color = c.accent,
                trackColor = c.border
            )
            Spacer(Modifier.height(14.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = timeText,
                        fontSize = 30.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.SansSerif,
                        color = c.text
                    )
                    Text(
                        text = subtitle,
                        fontSize = 12.sp,
                        color = c.muted,
                        maxLines = 1
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (secondaryLabel != null && onSecondaryClick != null) {
                        OutlinedButton(
                            onClick = onSecondaryClick,
                            shape = RoundedCornerShape(999.dp),
                            border = androidx.compose.foundation.BorderStroke(1.dp, c.border)
                        ) {
                            Text(secondaryLabel, color = c.text, fontSize = 12.sp)
                        }
                        Spacer(Modifier.width(8.dp))
                    }
                    Button(
                        onClick = onPrimaryClick,
                        shape = RoundedCornerShape(999.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = c.accent,
                            contentColor = c.onAccent
                        )
                    ) {
                        Text(primaryLabel, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
        return
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.size(diameter)) {
            Canvas(modifier = Modifier.size(diameter)) {
                val strokeDp = when (style) {
                    DialStyle.TICKS -> 5.dp
                    DialStyle.DOTTED -> 6.dp
                    else -> 8.dp
                }
                val strokePx = strokeDp.toPx()
                val pad = strokePx + 12.dp.toPx()
                val arcSize = Size(size.width - pad * 2, size.height - pad * 2)
                val topLeft = Offset(pad, pad)
                val cx = size.width / 2f
                val cy = size.height / 2f
                val r = arcSize.width / 2f

                if (style == DialStyle.TICKS) {
                    val outerTick = r - 7.dp.toPx()
                    for (i in 0 until 60) {
                        val angle = (i * 6.0 - 90.0) * PI / 180.0
                        val major = i % 5 == 0
                        val innerTick = outerTick - (if (major) 9.dp.toPx() else 4.5.dp.toPx())
                        drawLine(
                            color = if (major) c.muted.copy(alpha = 0.85f) else c.muted.copy(alpha = 0.35f),
                            start = Offset(cx + (innerTick * cos(angle)).toFloat(), cy + (innerTick * sin(angle)).toFloat()),
                            end = Offset(cx + (outerTick * cos(angle)).toFloat(), cy + (outerTick * sin(angle)).toFloat()),
                            strokeWidth = if (major) 2.dp.toPx() else 1.dp.toPx(),
                            cap = StrokeCap.Round
                        )
                    }
                }

                val trackStyle = if (style == DialStyle.DOTTED) {
                    Stroke(
                        width = strokePx,
                        cap = StrokeCap.Round,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(2f, 16f), 0f)
                    )
                } else {
                    Stroke(width = strokePx, cap = StrokeCap.Round)
                }

                drawArc(
                    color = c.border,
                    startAngle = -90f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = trackStyle
                )
                if (animProgress > 0.001f) {
                    drawArc(
                        color = c.accent,
                        startAngle = -90f,
                        sweepAngle = 360f * animProgress,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = strokePx, cap = StrokeCap.Round)
                    )
                }
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = timeText,
                    fontSize = (diameter.value * 0.21f).sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-1).sp,
                    color = c.text
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = subtitle.take(24),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    color = c.muted,
                    maxLines = 1
                )
            }
        }

        Spacer(Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
            Button(
                onClick = onPrimaryClick,
                shape = RoundedCornerShape(999.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = c.accent,
                    contentColor = c.onAccent
                )
            ) {
                Text(primaryLabel, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            }
            if (secondaryLabel != null && onSecondaryClick != null) {
                Spacer(Modifier.width(10.dp))
                OutlinedButton(
                    onClick = onSecondaryClick,
                    shape = RoundedCornerShape(999.dp),
                    border = androidx.compose.foundation.BorderStroke(1.dp, c.border)
                ) {
                    Text(secondaryLabel, color = c.text, fontSize = 13.sp)
                }
            }
        }
    }
}
