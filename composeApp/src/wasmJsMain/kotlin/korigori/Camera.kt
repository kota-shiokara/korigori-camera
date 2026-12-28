package korigori

import kotlinx.browser.document
import kotlinx.browser.window
import kotlinx.coroutines.await
import kotlinx.coroutines.suspendCancellableCoroutine
import org.w3c.dom.CanvasRenderingContext2D
import org.w3c.dom.HTMLCanvasElement
import org.w3c.dom.HTMLElement
import org.w3c.dom.HTMLInputElement
import org.w3c.dom.HTMLMediaElement
import org.w3c.dom.HTMLVideoElement
import org.w3c.dom.ImageBitmap
import org.w3c.dom.ImageBitmapOptions
import org.w3c.dom.mediacapture.ConstrainULongRange
import org.w3c.dom.mediacapture.MediaStream
import org.w3c.dom.mediacapture.MediaStreamConstraints
import org.w3c.dom.mediacapture.MediaTrackConstraints
import org.w3c.files.File
import kotlin.coroutines.cancellation.CancellationException
import kotlin.coroutines.resume

// 画面の下に敷く映像(カメラか写真)。どちらもindex.htmlに置いてあるDOMの要素

// kotlinx-browserにないDOMExceptionの型
private external interface NamedError : JsAny {
    val name: String?
}

enum class Source { Camera, Photo }

object Stage {
    private const val MAX_PHOTO_SIZE = 1600.0

    private val video get() = document.getElementById("vid") as HTMLVideoElement
    private val photo get() = document.getElementById("photo") as HTMLCanvasElement
    private var stream: MediaStream? = null

    fun element(source: Source): HTMLElement = if (source == Source.Camera) video else photo

    fun show(source: Source?) {
        video.style.display = if (source == Source.Camera) "block" else "none"
        photo.style.display = if (source == Source.Photo) "block" else "none"
    }

    fun size(source: Source): Pair<Int, Int> =
        if (source == Source.Camera) video.videoWidth to video.videoHeight else photo.width to photo.height

    /** 新しいフレームの時刻。まだ映っていなければ負 */
    fun frameTime(): Double = if (video.readyState >= HTMLMediaElement.HAVE_CURRENT_DATA) video.currentTime else -1.0

    /** カメラを開く。失敗したらエラーの名前(NotAllowedErrorなど)、成功したらnullを返す */
    suspend fun openCamera(): String? = try {
        val wanted = jsObject<MediaStreamConstraints> {
            video = jsObject<MediaTrackConstraints> {
                facingMode = "user".toJsString()
                width = jsObject<ConstrainULongRange> { ideal = 1280 }
                height = jsObject<ConstrainULongRange> { ideal = 720 }
            }
        }
        val opened = window.navigator.mediaDevices.getUserMedia(wanted).await<MediaStream>()
        stream = opened
        video.srcObject = opened
        video.play().await<JsAny?>()
        null
    } catch (e: CancellationException) {
        throw e
    } catch (e: Throwable) { // httpsでないと mediaDevices がなく、JsException 以外で落ちることがある
        println(e)
        (e as? JsException)?.thrownValue?.unsafeCast<NamedError>()?.name ?: "Error"
    }

    fun stopCamera() {
        val tracks = stream?.getTracks()
        for (i in 0 until (tracks?.length ?: 0)) tracks?.get(i)?.stop()
        stream = null
        video.srcObject = null
    }

    /** 写真を選んでもらう。やめたらnull */
    suspend fun pickPhoto(): File? = suspendCancellableCoroutine { done ->
        document.getElementById("pick")?.remove()
        val input = document.createElement("input") as HTMLInputElement
        input.id = "pick"
        input.type = "file"
        input.accept = "image/*"
        input.style.display = "none"
        input.onchange = { if (done.isActive) done.resume(input.files?.item(0)) }
        input.oncancel = { if (done.isActive) done.resume(null) }
        document.body!!.append(input)
        input.click()
    }

    /** 写真を読み込む。画像として開けなければfalse */
    suspend fun loadPhoto(file: File): Boolean = try {
        val image = window.createImageBitmap(file, jsObject<ImageBitmapOptions>()).await<ImageBitmap>()
        val scale = minOf(1.0, MAX_PHOTO_SIZE / maxOf(image.width, image.height))
        val canvas = photo
        canvas.width = (image.width * scale).toInt()
        canvas.height = (image.height * scale).toInt()
        (canvas.getContext("2d") as CanvasRenderingContext2D)
            .drawImage(image, 0.0, 0.0, canvas.width.toDouble(), canvas.height.toDouble())
        true
    } catch (e: JsException) {
        println(e)
        false
    }

    /** 写真の位置と大きさ(CSSのpx) */
    fun placePhoto(x: Float, y: Float, w: Float, h: Float) = photo.style.run {
        left = "${x}px"
        top = "${y}px"
        width = "${w}px"
        height = "${h}px"
    }
}
