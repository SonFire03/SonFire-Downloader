package fr.sonfire.downloader.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.unit.dp

/** Original SonFire geometry. Decorative: the parent tab provides its accessible label.
 * Finite state animation uses Compose's system duration scale, including disabled animations.
 */
@Composable
internal fun SonFireNavIcon(kind: String, selected: Boolean, color: Color) {
    val hover=when(kind){"HOME"->"home";"QUEUE"->"download";"LIBRARY"->"library";"SETTINGS"->"sliders-horizontal";else->null}
    if(hover!=null){HoverIcon(hover,color=color,selected=selected);return}
    val progress by animateFloatAsState(if (selected) 1f else 0f, tween(240), label = "SonFire icon")
    Canvas(Modifier.size(24.dp)) {
        val unit = size.minDimension / 24f
        scale(unit, unit, pivot = Offset.Zero) {
            val stroke = Stroke(width = 1.8f, cap = StrokeCap.Round)
            fun line(x: Float, y: Float, xx: Float, yy: Float) =
                drawLine(color, Offset(x, y), Offset(xx, yy), strokeWidth = 1.8f, cap = StrokeCap.Round)
            fun outline(vararg points: Pair<Float, Float>) {
                val path = Path()
                points.forEachIndexed { index, point ->
                    if (index == 0) path.moveTo(point.first, point.second) else path.lineTo(point.first, point.second)
                }
                drawPath(path, color, style = stroke)
            }
            when (kind) {
                "HOME" -> {
                    outline(3f to 10f, 12f to 3f, 21f to 10f)
                    outline(5f to 9f, 5f to 21f, 19f to 21f, 19f to 9f)
                    outline(10f to 21f, 10f to 15f, 14f to 15f, 14f to 21f)
                    drawCircle(color.copy(alpha = progress), 1.2f, Offset(12f, 10f))
                }
                "QUEUE" -> {
                    val drop = progress * 2f
                    line(12f, 3f + drop, 12f, 13f + drop)
                    outline(7f to (9f + drop), 12f to (14f + drop), 17f to (9f + drop))
                    outline(4f to 16f, 4f to 21f, 20f to 21f, 20f to 16f)
                }
                "LIBRARY" -> {
                    for (x in listOf(4f, 14f)) for (y in listOf(4f, 14f))
                        drawRoundRect(color, Offset(x, y), Size(6f, 6f), androidx.compose.ui.geometry.CornerRadius(1.5f), style = stroke)
                    drawCircle(color.copy(alpha = progress), 1.3f, Offset(17f, 17f))
                }
                "SETTINGS", "COMMANDS" -> {
                    for ((y, x) in listOf(6f to (8f + progress * 3f), 12f to (16f - progress * 3f), 18f to (8f + progress * 2f))) {
                        line(3f, y, x - 2f, y); line(x + 2f, y, 21f, y)
                        drawCircle(color, 2f, Offset(x, y), style = stroke)
                    }
                }
                "DISKS" -> {
                    for (y in listOf(4f, 14f)) {
                        drawRoundRect(color, Offset(3f, y), Size(18f, 6f), androidx.compose.ui.geometry.CornerRadius(2f), style = stroke)
                        line(6f, y + 3f, 12f, y + 3f)
                        drawCircle(color, 0.8f + progress * .3f, Offset(18f, y + 3f))
                    }
                }
                "CODEX" -> {
                    outline(8f to 6f, 3f to 12f, 8f to 18f)
                    outline(16f to 6f, 21f to 12f, 16f to 18f)
                    line(14f, 5f - progress, 10f, 19f + progress)
                }
                "PROCESSES" -> {
                    for ((x, height) in listOf(5f to (7f + progress * 3f), 12f to (15f - progress * 2f), 19f to (10f + progress * 3f)))
                        line(x, 21f, x, 21f - height)
                }
                else -> {
                    drawRoundRect(color, Offset(3f, 3f), Size(18f, 14f), androidx.compose.ui.geometry.CornerRadius(2f), style = stroke)
                    outline(5f to 11f, 8f to 11f, 10f to (7f - progress), 14f to (14f - progress), 16f to 10f, 19f to 10f)
                    line(12f, 17f, 12f, 21f); line(8f, 21f, 16f, 21f)
                }
            }
        }
    }
}
