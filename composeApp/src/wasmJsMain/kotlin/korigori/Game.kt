package korigori

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

enum class Mode { Title, Live, Ochi, End }

const val WELCOME = "「とほほ〜」な困り顔をすると、\nオチがつきます"
private const val HOLD_MS = 350 // この時間こりごり顔が続いたら発動(まばたき対策)

/** ゲームの状態と進行。 */
class Game {
    var mode by mutableStateOf(Mode.Title); private set
    var message by mutableStateOf(WELCOME); private set
    var hint by mutableStateOf(""); private set
    var busy by mutableStateOf(false); private set
    var score by mutableFloatStateOf(0f); private set
    var line by mutableFloatStateOf(0.55f)
    var face by mutableStateOf<Face?>(null); private set
    var elapsed by mutableLongStateOf(0L); private set // オチが始まってからのms
    var source = Source.Camera; private set

    private var tracker: FaceTracker? = null
    private val base = mutableMapOf<String, Float>()
    private var over = 0L
    private var startedAt = 0L
    private var now = 0L
    private var lastFrame = -1.0

    suspend fun startCamera() = begin {
        message = "カメラの許可をお願いします"
        val error = Stage.openCamera()
        if (error.isNotEmpty()) {
            return@begin toTitle(
                when (error) {
                    "NotFoundError" -> "カメラが見つかりません。\n写真でどうぞ"
                    "NotReadableError" -> "カメラがほかのアプリで\n使用中のようです"
                    else -> "カメラを使えませんでした。\nブラウザで開いて許可するか、写真でどうぞ"
                },
            )
        }
        load()
        source = Source.Camera
        live()
    }

    suspend fun startPhoto() = begin {
        when (Stage.pickPhoto()) {
            "" -> { load(); playPhoto() }
            "bad" -> toTitle("この写真は開けませんでした。\nJPEGかPNGでどうぞ")
        }
    }

    private suspend fun begin(block: suspend () -> Unit) {
        if (busy) return
        busy = true
        Jingle.unlock()
        try { block() } catch (e: Throwable) {
            println(e)
            toTitle("読み込みに失敗しました。\nもう一度おためしください")
        } finally { busy = false }
    }

    private suspend fun load() {
        if (tracker == null) tracker = FaceTracker.load { message = "顔認識を読み込み中 $it%" }
    }

    private fun live() {
        score = 0f; over = 0; face = null; base.clear(); lastFrame = -1.0
        hint = "顔をさがしています"
        Stage.show(source)
        mode = Mode.Live
    }

    private fun playPhoto() {
        source = Source.Photo
        live()
        repeat(3) { if (!look()) return toTitle("顔が見つかりませんでした。\n別の写真でどうぞ") }
        ochi()
    }

    fun ochi() {
        if (mode != Mode.Live) return
        startedAt = now; elapsed = 0
        mode = Mode.Ochi
        Jingle.play()
    }

    fun again() = if (source == Source.Camera) live() else playPhoto()

    fun toTitle(text: String = WELCOME) {
        Stage.stopCamera(); Stage.show(null)
        message = text
        mode = Mode.Title
    }

    /** 毎フレーム呼ぶ */
    fun tick(ms: Long) {
        now = ms
        if (mode != Mode.Live && mode != Mode.Ochi) return
        if (source == Source.Camera) {
            val t = Stage.frameTime()
            if (t >= 0 && t != lastFrame) {
                lastFrame = t
                val found = look()
                if (mode == Mode.Live) judge(found)
            }
        }
        if (mode == Mode.Ochi) {
            elapsed = now - startedAt
            if (elapsed > Ochi.END) mode = Mode.End
        }
    }

    private fun judge(found: Boolean) {
        if (!found) score *= 0.8f
        hint = when {
            !found -> "顔をさがしています"
            score > line -> "もうこりごり！"
            score > line * 0.6f -> "もっと眉を下げて！"
            else -> "眉は八の字、口はへの字"
        }
        if (found && score > line) {
            if (over == 0L) over = now
            if (now - over > HOLD_MS) ochi()
        } else over = 0
    }

    private fun look(): Boolean {
        val all = tracker!!.detect(source)
        val old = face
        val best = all.maxByOrNull {
            // オチの最中は同じ人を追い続ける。それ以外は一番こりごりな人
            if (mode == Mode.Ochi && old != null) -((it.face.x - old.x).let { d -> d * d } + (it.face.y - old.y).let { d -> d * d })
            else korigori(it.shapes)
        } ?: return false
        face = if (old == null) best.face else Face((old.x + best.face.x) / 2, (old.y + best.face.y) / 2, (old.r + best.face.r) / 2)
        val s = korigori(best.shapes, if (all.size == 1) base else emptyMap())
        score += (s - score) * 0.45f
        if (score < 0.3f) for ((k, v) in best.shapes) base[k] = base[k]?.let { it + (v - it) * 0.03f } ?: v
        return true
    }
}
