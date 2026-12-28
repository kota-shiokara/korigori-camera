package korigori

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.rememberTextMeasurer
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.sin

/** オチの間(ms) */
object Ochi {
    const val START = 250L
    const val HOLD = 1150L
    const val SHUT = 3700L
    const val BLACK = 4000L
    const val END = 4700L
}

private val SERIFU = listOf("とほほ〜", "もうこりごりだよ〜！")

/** 顔に向かって閉じる黒い画面。穴の部分は透明で、下のDOMの映像が見える。 */
@Composable
fun IrisOut(game: Game, font: FontFamily) {
    val measurer = rememberTextMeasurer()
    Canvas(Modifier.fillMaxSize()) {
        val (sw, sh) = Stage.size(game.source)
        val f = game.face ?: Face(0.5f, 0.45f, 0.2f)
        val cover = coverRect(size.width, size.height, sw, sh, if (game.source == Source.Photo) f else null)
        val cx = (cover.left + f.x * cover.width).let { if (game.source == Source.Camera) size.width - it else it }
        val cy = cover.top + f.y * cover.height
        if (game.source == Source.Photo) {
            Stage.placePhoto(cover.left / density, cover.top / density, cover.width / density, cover.height / density)
        }
        iris(game.elapsed, Offset(cx, cy), f.r * cover.height * 1.3f, measurer, font)
    }
}

/** object-fit: cover と同じ配置。focus があれば、その顔を中央へ寄せる */
private fun coverRect(w: Float, h: Float, sw: Int, sh: Int, focus: Face?): Rect {
    if (sw == 0 || sh == 0) return Rect(0f, 0f, w, h)
    val k = maxOf(w / sw, h / sh)
    val cw = sw * k
    val ch = sh * k
    val x = (w / 2 - (focus?.x ?: 0.5f) * cw).coerceIn(minOf(w - cw, 0f), 0f)
    val y = (h / 2 - (focus?.y ?: 0.5f) * ch).coerceIn(minOf(h - ch, 0f), 0f)
    return Rect(x, y, x + cw, y + ch)
}

private fun DrawScope.iris(t: Long, c: Offset, wanted: Float, measurer: TextMeasurer, font: FontFamily) {
    val small = wanted.coerceIn(size.minDimension * 0.1f, size.minDimension * 0.42f)
    val big = hypot(maxOf(c.x, size.width - c.x), maxOf(c.y, size.height - c.y))
    val closing = 1 - ((t - Ochi.START).toFloat() / (Ochi.HOLD - Ochi.START)).coerceIn(0f, 1f)
    var r = small + (big - small) * closing * closing
    if (t > Ochi.HOLD) { // 止まった瞬間に少し弾む
        val q = (t - Ochi.HOLD) / 1000f
        r = small * (1 + 0.07f * sin(q * 18) * exp(-q * 6))
    }
    val shut = ((t - Ochi.SHUT).toFloat() / (Ochi.BLACK - Ochi.SHUT)).coerceIn(0f, 1f)
    r *= 1 - shut * shut

    drawPath(
        Path().apply {
            fillType = PathFillType.EvenOdd
            addRect(Rect(Offset.Zero, size))
            if (r > 0.5f) addOval(Rect(c, r))
        },
        Color.Black,
    )
    if (t in Ochi.HOLD until Ochi.BLACK) serifu(t - Ochi.HOLD, c.y, small, measurer, font)
}

private fun DrawScope.serifu(t: Long, cy: Float, r: Float, measurer: TextMeasurer, font: FontFamily) {
    val above = cy - r
    val below = size.height - cy - r
    val room = maxOf(above, below)
    val px = minOf(size.width / 11, room / 3.2f)
        .coerceAtLeast(minOf(size.width / 16, size.height / 9)).coerceAtMost(size.height / 6)
    val lh = px * 1.25f
    val mid = if (below >= above) minOf(cy + r + room / 2, size.height - lh * 1.3f) else maxOf(room / 2, lh * 1.3f)
    val style = TextStyle(fontFamily = font, fontSize = px.toSp())
    var n = (t / 75).toInt()
    SERIFU.forEachIndexed { i, s ->
        val x = (size.width - measurer.measure(s, style).size.width) / 2
        val part = measurer.measure(s.take(n.coerceAtLeast(0)), style, softWrap = false)
        n -= s.length + 3
        val at = Offset(x, mid + (i - 0.5f) * lh - part.size.height / 2 + sin(t / 130f + i) * px * 0.03f)
        drawText(part, Color.Black, at, drawStyle = Stroke(px * 0.28f, join = StrokeJoin.Round))
        drawText(part, Color.White, at, drawStyle = Fill)
    }
}
