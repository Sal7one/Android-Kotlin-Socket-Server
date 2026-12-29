package com.sal7one.serversocket.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sal7one.protocol.SensorSnapshot
import com.sal7one.serversocket.R
import com.sal7one.serversocket.ui.theme.Ink
import com.sal7one.serversocket.ui.theme.Mint
import java.text.NumberFormat

@Composable
internal fun SensorDashboard(
    hasLight: Boolean,
    hasAccelerometer: Boolean,
    readings: () -> SensorSnapshot,
    modifier: Modifier = Modifier,
) {
    // Only this section subscribes to high-frequency updates, keeping text edits independent.
    val snapshot = readings()
    val numbers = remember { NumberFormat.getNumberInstance().apply { maximumFractionDigits = 2 } }
    Surface(modifier, shape = RoundedCornerShape(24.dp), color = Ink, contentColor = Color.White) {
        Column(
            Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).semantics(mergeDescendants = true) {}) {
                    Text(stringResource(R.string.ambient_light), color = Mint)
                    val lux = snapshot.light
                    if (lux == null) {
                        SensorPlaceholder(hasLight)
                    } else {
                        Row(verticalAlignment = Alignment.Bottom) {
                            Text(
                                numbers.format(lux), Modifier.weight(1f, fill = false).alignByBaseline(),
                                autoSize = TextAutoSize.StepBased(18.sp, 40.sp, 2.sp),
                                maxLines = 1, fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                stringResource(R.string.lux), Modifier.padding(start = 6.dp).alignByBaseline(),
                                color = Mint,
                            )
                        }
                    }
                }
                if (hasLight) Sun()
            }
            HorizontalDivider(color = Mint.copy(alpha = 0.2f))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(stringResource(R.string.acceleration), color = Mint)
                Text(stringResource(R.string.acceleration_unit), color = Mint)
            }
            val motion = snapshot.acceleration
            if (motion == null) {
                SensorPlaceholder(hasAccelerometer)
            } else {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Axis("X", numbers.format(motion.x), Color(0xFF72E2C6), Modifier.weight(1f))
                    Axis("Y", numbers.format(motion.y), Color(0xFF99D1FF), Modifier.weight(1f))
                    Axis("Z", numbers.format(motion.z), Color(0xFFFFC990), Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun SensorPlaceholder(available: Boolean) {
    Text(
        stringResource(if (available) R.string.waiting else R.string.unavailable),
        Modifier.padding(vertical = 8.dp), style = MaterialTheme.typography.titleMedium,
    )
}

@Composable
private fun Axis(label: String, value: String, accent: Color, modifier: Modifier) {
    Column(modifier.semantics(mergeDescendants = true) {}) {
        Text(label, color = accent, style = MaterialTheme.typography.labelLarge)
        Text(
            value, fontWeight = FontWeight.SemiBold, maxLines = 1,
            autoSize = TextAutoSize.StepBased(12.sp, 24.sp, 2.sp),
            style = MaterialTheme.typography.headlineSmall.copy(fontFeatureSettings = "tnum"),
        )
    }
}

@Composable
private fun Sun() {
    Canvas(Modifier.size(76.dp)) {
        val radius = size.minDimension / 2f
        val color = Color(0xFFFFD78A)
        drawCircle(color.copy(alpha = 0.08f), radius)
        drawCircle(color.copy(alpha = 0.16f), radius * 0.8f, style = Stroke(1.dp.toPx()))
        drawCircle(color, radius * 0.31f)
        repeat(12) { index ->
            rotate(index * 30f) {
                drawLine(
                    color, center + Offset(radius * 0.44f, 0f), center + Offset(radius * 0.58f, 0f),
                    strokeWidth = 2.5.dp.toPx(), cap = StrokeCap.Round,
                )
            }
        }
    }
}
