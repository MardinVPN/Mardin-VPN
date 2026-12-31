package ir.mardin.vpn

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.cos
import kotlin.math.sin

enum class MIconKind {
    SHIELD, HOME, SERVERS, SETTINGS, REFRESH, SUN, MOON, HALF, BOLT, GAUGE,
    SIGNAL, STAR, STAR_OUTLINE, CROWN, LOCK, GAMEPAD, VOLUME, APPS, SEND,
    UPDATE, CHECK, CHART, ARROW_UP, ARROW_DOWN, PHONE
}

/** Professional line icons drawn as vectors (no emoji / sticker glyphs). */
@Composable
fun MIcon(kind: MIconKind, color: Color, size: Dp = 24.dp, modifier: Modifier = Modifier) {
    Canvas(modifier.size(size)) {
        val w = this.size.width; val h = this.size.height
        val sw = w * 0.085f
        val stroke = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round)
        fun p(x: Float, y: Float) = Offset(w * x, h * y)
        fun line(a: Offset, b: Offset, c: Color = color, s: Float = sw) =
            drawLine(c, a, b, strokeWidth = s, cap = StrokeCap.Round)
        fun path(fill: Boolean = false, block: Path.() -> Unit) {
            val path = Path().apply(block)
            if (fill) drawPath(path, color) else drawPath(path, color, style = stroke)
        }
        when (kind) {
            MIconKind.SHIELD -> {
                path {
                    moveTo(w * .5f, h * .06f)
                    cubicTo(w * .68f, h * .16f, w * .82f, h * .18f, w * .88f, h * .18f)
                    cubicTo(w * .88f, h * .55f, w * .74f, h * .82f, w * .5f, h * .95f)
                    cubicTo(w * .26f, h * .82f, w * .12f, h * .55f, w * .12f, h * .18f)
                    cubicTo(w * .18f, h * .18f, w * .32f, h * .16f, w * .5f, h * .06f)
                    close()
                }
                path {
                    moveTo(w * .34f, h * .50f); lineTo(w * .46f, h * .62f); lineTo(w * .68f, h * .36f)
                }
            }
            MIconKind.HOME -> path {
                moveTo(w * .14f, h * .48f); lineTo(w * .5f, h * .14f); lineTo(w * .86f, h * .48f)
                moveTo(w * .24f, h * .40f); lineTo(w * .24f, h * .86f); lineTo(w * .76f, h * .86f)
                lineTo(w * .76f, h * .40f)
                moveTo(w * .42f, h * .86f); lineTo(w * .42f, h * .62f); lineTo(w * .58f, h * .62f)
                lineTo(w * .58f, h * .86f)
            }
            MIconKind.SERVERS -> {
                drawCircle(color, w * .38f, center, style = stroke)
                drawLine(color, p(.12f, .5f), p(.88f, .5f), strokeWidth = sw * .8f, cap = StrokeCap.Round)
                drawArc(color, 90f, 180f, false, topLeft = p(.30f, .12f),
                    size = Size(w * .40f, h * .76f), style = Stroke(sw * .8f, cap = StrokeCap.Round))
                drawArc(color, -90f, 180f, false, topLeft = p(.30f, .12f),
                    size = Size(w * .40f, h * .76f), style = Stroke(sw * .8f, cap = StrokeCap.Round))
            }
            MIconKind.SETTINGS -> {
                // Real gear silhouette: 8 trapezoid teeth, round body, center hole.
                val gear = Path().apply {
                    fillType = androidx.compose.ui.graphics.PathFillType.EvenOdd
                    val teeth = 8
                    val rOut = w * .46f; val rRoot = w * .345f
                    for (i in 0 until teeth) {
                        val c = i * 2 * Math.PI / teeth - Math.PI / 2
                        val pts = listOf(
                            c - 0.30 to rRoot, c - 0.155 to rOut,
                            c + 0.155 to rOut, c + 0.30 to rRoot,
                        )
                        for ((a, r) in pts) {
                            val x = center.x + (r * cos(a)).toFloat()
                            val y = center.y + (r * sin(a)).toFloat()
                            if (i == 0 && a == pts.first().first) moveTo(x, y) else lineTo(x, y)
                        }
                        // valley arc to next tooth
                        val a0 = c + 0.30; val a1 = c + 2 * Math.PI / teeth - 0.30
                        for (k in 1..3) {
                            val a = a0 + (a1 - a0) * k / 4
                            lineTo(center.x + (rRoot * cos(a)).toFloat(),
                                center.y + (rRoot * sin(a)).toFloat())
                        }
                    }
                    close()
                    addOval(androidx.compose.ui.geometry.Rect(
                        center.x - w * .165f, center.y - h * .165f,
                        center.x + w * .165f, center.y + h * .165f))
                }
                drawPath(gear, color)
            }
            MIconKind.REFRESH -> {
                drawArc(color, -40f, 300f, false, topLeft = p(.16f, .16f),
                    size = Size(w * .68f, h * .68f), style = stroke)
                path(fill = true) {
                    moveTo(w * .86f, h * .10f); lineTo(w * .62f, h * .20f); lineTo(w * .82f, h * .40f); close()
                }
            }
            MIconKind.SUN -> {
                drawCircle(color, w * .20f, center, style = stroke)
                for (i in 0 until 8) {
                    val a = i * Math.PI / 4
                    line(Offset(center.x + (w * .31f * cos(a)).toFloat(), center.y + (h * .31f * sin(a)).toFloat()),
                        Offset(center.x + (w * .42f * cos(a)).toFloat(), center.y + (h * .42f * sin(a)).toFloat()))
                }
            }
            MIconKind.MOON -> path {
                moveTo(w * .78f, h * .14f)
                cubicTo(w * .48f, h * .20f, w * .28f, h * .40f, w * .28f, h * .60f)
                cubicTo(w * .28f, h * .82f, w * .46f, h * .94f, w * .72f, h * .90f)
                cubicTo(w * .54f, h * .78f, w * .46f, h * .64f, w * .48f, h * .48f)
                cubicTo(w * .50f, h * .32f, w * .62f, h * .20f, w * .78f, h * .14f)
                close()
            }
            MIconKind.HALF -> {
                drawCircle(color, w * .36f, center, style = stroke)
                drawArc(color, -90f, 180f, true, topLeft = p(.14f, .14f), size = Size(w * .72f, h * .72f))
            }
            MIconKind.BOLT -> path(fill = true) {
                moveTo(w * .56f, h * .05f); lineTo(w * .22f, h * .54f); lineTo(w * .44f, h * .54f)
                lineTo(w * .38f, h * .95f); lineTo(w * .78f, h * .42f); lineTo(w * .54f, h * .42f); close()
            }
            MIconKind.GAUGE -> {
                drawArc(color, 160f, 220f, false, topLeft = p(.12f, .18f),
                    size = Size(w * .76f, h * .76f), style = stroke)
                line(center, p(.68f, .34f), s = sw * 1.1f)
                drawCircle(color, w * .07f, center)
                line(p(.22f, .88f), p(.78f, .88f))
            }
            MIconKind.SIGNAL -> {
                val heights = listOf(.28f, .48f, .68f, .90f)
                heights.forEachIndexed { i, frac ->
                    val x = w * (0.16f + i * 0.21f)
                    drawRoundRect(color, topLeft = Offset(x, h * (0.92f - frac)),
                        size = Size(w * .13f, h * frac), cornerRadius = CornerRadius(w * .04f))
                }
            }
            MIconKind.STAR, MIconKind.STAR_OUTLINE -> {
                val pts = (0 until 10).map { i ->
                    val r = if (i % 2 == 0) .44f else .19f
                    val a = -Math.PI / 2 + i * Math.PI / 5
                    Offset(center.x + (w * r * cos(a)).toFloat(), center.y + (h * r * sin(a)).toFloat())
                }
                path(fill = kind == MIconKind.STAR) {
                    moveTo(pts[0].x, pts[0].y)
                    pts.drop(1).forEach { lineTo(it.x, it.y) }
                    close()
                }
            }
            MIconKind.CROWN -> path {
                moveTo(w * .12f, h * .78f); lineTo(w * .16f, h * .34f); lineTo(w * .38f, h * .56f)
                lineTo(w * .5f, h * .24f); lineTo(w * .62f, h * .56f); lineTo(w * .84f, h * .34f)
                lineTo(w * .88f, h * .78f); close()
                moveTo(w * .16f, h * .90f); lineTo(w * .84f, h * .90f)
            }
            MIconKind.LOCK -> {
                drawRoundRect(color, topLeft = p(.20f, .44f), size = Size(w * .60f, h * .46f),
                    cornerRadius = CornerRadius(w * .09f), style = stroke)
                drawArc(color, 180f, 180f, false, topLeft = p(.30f, .12f),
                    size = Size(w * .40f, h * .52f), style = stroke)
                drawCircle(color, w * .07f, p(.5f, .66f))
            }
            MIconKind.GAMEPAD -> {
                drawRoundRect(color, topLeft = p(.08f, .30f), size = Size(w * .84f, h * .44f),
                    cornerRadius = CornerRadius(w * .22f), style = stroke)
                line(p(.30f, .42f), p(.30f, .62f)); line(p(.20f, .52f), p(.40f, .52f))
                drawCircle(color, w * .045f, p(.66f, .45f))
                drawCircle(color, w * .045f, p(.78f, .58f))
            }
            MIconKind.VOLUME -> {
                path(fill = true) {
                    moveTo(w * .12f, h * .40f); lineTo(w * .30f, h * .40f); lineTo(w * .52f, h * .20f)
                    lineTo(w * .52f, h * .80f); lineTo(w * .30f, h * .60f); lineTo(w * .12f, h * .60f); close()
                }
                drawArc(color, -55f, 110f, false, topLeft = p(.48f, .28f),
                    size = Size(w * .34f, h * .44f), style = stroke)
                drawArc(color, -55f, 110f, false, topLeft = p(.56f, .16f),
                    size = Size(w * .40f, h * .68f), style = stroke)
            }
            MIconKind.APPS -> {
                listOf(.14f to .14f, .56f to .14f, .14f to .56f, .56f to .56f).forEach { (x, y) ->
                    drawRoundRect(color, topLeft = p(x, y), size = Size(w * .30f, h * .30f),
                        cornerRadius = CornerRadius(w * .08f), style = stroke)
                }
            }
            MIconKind.SEND -> path {
                moveTo(w * .90f, h * .12f); lineTo(w * .12f, h * .46f); lineTo(w * .40f, h * .58f)
                lineTo(w * .52f, h * .88f); lineTo(w * .66f, h * .62f); lineTo(w * .90f, h * .12f)
                moveTo(w * .40f, h * .58f); lineTo(w * .90f, h * .12f)
            }
            MIconKind.UPDATE -> {
                line(p(.5f, .10f), p(.5f, .58f), s = sw * 1.1f)
                path { moveTo(w * .30f, h * .40f); lineTo(w * .5f, h * .62f); lineTo(w * .70f, h * .40f) }
                path {
                    moveTo(w * .16f, h * .66f); lineTo(w * .16f, h * .86f)
                    quadraticTo(w * .16f, h * .92f, w * .24f, h * .92f)
                    lineTo(w * .76f, h * .92f)
                    quadraticTo(w * .84f, h * .92f, w * .84f, h * .86f); lineTo(w * .84f, h * .66f)
                }
            }
            MIconKind.CHECK -> path {
                moveTo(w * .16f, h * .54f); lineTo(w * .40f, h * .76f); lineTo(w * .86f, h * .24f)
            }
            MIconKind.CHART -> {
                line(p(.14f, .12f), p(.14f, .88f)); line(p(.14f, .88f), p(.90f, .88f))
                path {
                    moveTo(w * .24f, h * .68f); lineTo(w * .44f, h * .46f)
                    lineTo(w * .60f, h * .58f); lineTo(w * .84f, h * .26f)
                }
            }
            MIconKind.ARROW_UP -> {
                line(p(.5f, .88f), p(.5f, .16f), s = sw * 1.1f)
                path { moveTo(w * .26f, h * .40f); lineTo(w * .5f, h * .14f); lineTo(w * .74f, h * .40f) }
            }
            MIconKind.ARROW_DOWN -> {
                line(p(.5f, .12f), p(.5f, .84f), s = sw * 1.1f)
                path { moveTo(w * .26f, h * .60f); lineTo(w * .5f, h * .86f); lineTo(w * .74f, h * .60f) }
            }
            MIconKind.PHONE -> {
                drawRoundRect(color, topLeft = p(.28f, .08f), size = Size(w * .44f, h * .84f),
                    cornerRadius = CornerRadius(w * .09f), style = stroke)
                line(p(.44f, .84f), p(.56f, .84f))
            }
        }
    }
}
