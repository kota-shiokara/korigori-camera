@file:OptIn(ExperimentalMaterial3Api::class)

package korigori

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.ComposeViewport
import korigori.res.Res
import korigori.res.dela_gothic
import korigori.res.yusei_magic
import kotlinx.browser.document
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.ExperimentalResourceApi
import org.jetbrains.compose.resources.preloadFont

private val Red = Color(0xFFE2341D)
private val Deep = Color(0xFFB81F12)
private val Yellow = Color(0xFFFFD53D)
private val Ink = Color(0xFF160705)
private val Skin = Color(0xFFFFE0BD)

@OptIn(ExperimentalComposeUiApi::class)
fun main() = ComposeViewport(document.getElementById("app")!!) { App() }

@OptIn(ExperimentalResourceApi::class)
@Composable
private fun App() {
    val yusei by preloadFont(Res.font.yusei_magic)
    val dela by preloadFont(Res.font.dela_gothic)
    val hand = FontFamily(yusei ?: return)
    val logo = FontFamily(dela ?: return)
    val game = remember { Game() }
    LaunchedEffect(Unit) {
        document.getElementById("boot")?.remove()
        while (true) withFrameMillis { game.tick(it) }
    }
    // Composeは画面を白で塗ってから描くので、下のDOMの映像が見えるように透明に抜いておく
    Canvas(Modifier.fillMaxSize()) { drawRect(Color.Black, blendMode = BlendMode.Clear) }
    when (game.mode) {
        Mode.Title -> TitleScreen(game, logo, hand)
        Mode.Live -> Hud(game, hand)
        Mode.Ochi -> IrisOut(game, hand)
        Mode.End -> EndScreen(game, hand)
    }
}

@Composable
private fun TitleScreen(game: Game, logo: FontFamily, hand: FontFamily) {
    val scope = rememberCoroutineScope()
    BoxWithConstraints(
        Modifier.fillMaxSize().drawBehind {
            val c = Offset(size.width / 2, size.height * 0.44f)
            val step = size.minDimension * 0.09f
            drawRect(Red)
            for (i in (size.maxDimension / step).toInt() + 1 downTo 1) drawCircle(if (i % 2 == 0) Deep else Red, i * step, c)
        },
    ) {
        val art = minOf(maxHeight * 0.44f, maxWidth * 0.72f)
        val logoSize = (maxWidth.value * 0.085f).coerceIn(28f, 52f).sp
        Column(
            Modifier.fillMaxWidth().heightIn(min = maxHeight).verticalScroll(rememberScrollState()).padding(16.dp),
            Arrangement.spacedBy(18.dp, Alignment.CenterVertically),
            Alignment.CenterHorizontally,
        ) {
            val style = TextStyle(fontFamily = logo, fontSize = logoSize)
            Box {
                Text(
                    "もうこりごりカメラ",
                    Modifier.semantics { contentDescription = "" },
                    Ink,
                    maxLines = 1,
                    style = style.copy(drawStyle = with(LocalDensity.current) { Stroke(10.dp.toPx(), join = StrokeJoin.Round) }),
                )
                Text("もうこりごりカメラ", color = Color.White, maxLines = 1, style = style)
            }
            CryingFace(art)
            Text(
                game.message,
                Modifier.background(Ink, RoundedCornerShape(14.dp)).padding(18.dp, 8.dp),
                Color.White,
                fontFamily = hand,
                fontSize = 16.sp,
                lineHeight = 24.sp,
                textAlign = TextAlign.Center,
            )
            Buttons {
                PopButton("カメラではじめる", hand, !game.busy) { scope.launch { game.startCamera() } }
                PopButton("写真でやる", hand, !game.busy, Color.White) { scope.launch { game.startPhoto() } }
            }
        }
    }
}

@Composable
private fun Hud(game: Game, hand: FontFamily) = Box(Modifier.fillMaxSize(), Alignment.BottomCenter) {
    Column(
        Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xCC000000))))
            .padding(16.dp, 44.dp, 16.dp, 20.dp),
        Arrangement.spacedBy(8.dp),
        Alignment.CenterHorizontally,
    ) {
        Row(Modifier.widthIn(max = 560.dp).fillMaxWidth(), Arrangement.SpaceBetween) {
            Text("こりごり度", color = Color.White, fontFamily = hand, fontSize = 16.sp)
            Text(game.hint, color = Color.White, fontFamily = hand, fontSize = 16.sp)
        }
        // ゲージの上のつまみが「オチが発動するライン」
        Slider(
            game.line,
            { game.line = it.coerceAtLeast(0.1f) },
            Modifier.widthIn(max = 560.dp).fillMaxWidth().semantics { contentDescription = "オチが発動するライン" },
            thumb = { Box(Modifier.size(14.dp, 40.dp).background(Color.White, CircleShape).border(3.dp, Ink, CircleShape)) },
            track = {
                Canvas(Modifier.fillMaxWidth().height(20.dp)) {
                    drawRoundRect(Color(0x55FFFFFF), cornerRadius = CornerRadius(size.height / 2))
                    val w = size.width * game.score
                    if (w >
                        1f
                    ) {
                        drawRoundRect(
                            Brush.horizontalGradient(listOf(Yellow, Red), endX = size.width),
                            size = Size(w, size.height),
                            cornerRadius = CornerRadius(size.height / 2),
                        )
                    }
                }
            },
        )
        Buttons {
            PopButton("いますぐオチ", hand) { game.ochi() }
            PopButton("やめる", hand) { game.toTitle() }
        }
    }
}

private const val CAMERA_REST_MS = 15_000L

@Composable
private fun EndScreen(game: Game, hand: FontFamily) {
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) {
        delay(CAMERA_REST_MS)
        game.restCamera()
    }
    Column(
        Modifier.fillMaxSize().background(Color.Black).padding(16.dp),
        Arrangement.spacedBy(36.dp, Alignment.CenterVertically),
        Alignment.CenterHorizontally,
    ) {
        Text("おしまい", color = Color.White, fontFamily = hand, fontSize = 60.sp, lineHeight = 70.sp)
        Buttons {
            PopButton("懲りずにもう一回", hand, !game.busy) { scope.launch { game.again() } }
            PopButton("タイトルへ", hand, !game.busy) { game.toTitle() }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Buttons(content: @Composable () -> Unit) = FlowRow(
    horizontalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterHorizontally),
    verticalArrangement = Arrangement.spacedBy(12.dp),
) { content() }

@Composable
private fun PopButton(label: String, hand: FontFamily, enabled: Boolean = true, color: Color = Yellow, onClick: () -> Unit) {
    val touch = remember { MutableInteractionSource() }
    val pressed by touch.collectIsPressedAsState()
    val focused by touch.collectIsFocusedAsState()
    val sink = if (pressed) 4.dp else 0.dp
    Box(
        Modifier.alpha(if (enabled) 1f else 0.6f).clickable(touch, null, enabled, role = Role.Button, onClick = onClick)
            .background(Ink, CircleShape).padding(bottom = 5.dp - sink).offset(y = sink)
            .background(color, CircleShape).border(3.dp, if (focused) Color.White else Ink, CircleShape)
            .heightIn(min = 48.dp).padding(horizontal = 24.dp),
        Alignment.Center,
    ) { Text(label, color = Ink, fontFamily = hand, fontSize = 18.sp) }
}

/* ---------- タイトルの泣き顔 (300x300の座標で描く) ---------- */
// Skikoの読み込み前にPathを作ると落ちるので、初めて描くときに作られるobjectに入れておく
private object Art {
    private fun path(d: String) = PathParser().parsePathString(d).toPath()
    val body = path("M52 300q8-58 98-58t98 58z")
    val head = path("M66 150c0-64 40-92 84-92s84 28 84 92c0 66-34 108-84 108s-84-42-84-108z")
    val hair = path("M62 142c-6-60 34-100 92-98 54 0 90 40 84 98-12-14-20-28-24-42-14 8-34 8-48-4-22 16-56 14-72 2-6 18-16 32-32 44z")
    val brows = path("M88 138q14-16 34-18M212 138q-14-16-34-18")
    val tears = path("M90 172v92h24v-92zM186 172v92h24v-92z")
    val eyes = path("M84 162q18 16 38 0M178 162q18 16 38 0")
    val mouth = path("M124 226q-4-36 26-36t26 36q-9-9-17 0-9-8-18 0-8-9-17 0z")
    val nose = path("M146 170q6 8 12 0")
}

@Composable
private fun CryingFace(size: Dp) = Canvas(Modifier.size(size).semantics { contentDescription = "丸い枠の中で泣き顔をしているキャラクター" }) {
    fun line(w: Float) = Stroke(w, cap = StrokeCap.Round, join = StrokeJoin.Round)
    scale(this.size.width / 300f, Offset.Zero) {
        val c = Offset(150f, 150f)
        fun shape(p: Path, fill: Color, edge: Color = Ink, w: Float = 6f) {
            drawPath(p, fill)
            drawPath(p, edge, style = line(w))
        }
        drawCircle(Ink, 148f, c)
        drawCircle(Color(0xFF7FD0EE), 128f, c)
        clipPath(Path().apply { addOval(Rect(c, 128f)) }) {
            shape(Art.body, Yellow)
            for (x in listOf(62f, 238f)) {
                drawCircle(Skin, 20f, Offset(x, 168f))
                drawCircle(Ink, 20f, Offset(x, 168f), style = line(6f))
            }
            shape(Art.head, Skin)
            shape(Art.hair, Ink)
            drawPath(Art.brows, Ink, style = line(8f))
            shape(Art.tears, Color.White, Color(0xFF3B9FD0), 4f)
            drawPath(Art.eyes, Ink, style = line(7f))
            shape(Art.mouth, Color(0xFF8C1410))
            drawPath(Art.nose, Ink, style = line(5f))
        }
    }
}
