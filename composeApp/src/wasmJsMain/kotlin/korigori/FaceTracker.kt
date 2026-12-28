package korigori

import kotlinx.browser.window
import kotlinx.coroutines.async
import kotlinx.coroutines.await
import kotlinx.coroutines.coroutineScope
import org.khronos.webgl.Uint8Array
import org.w3c.dom.HTMLElement
import org.w3c.fetch.Response
import kotlin.js.Promise

// MediaPipe Tasks Vision (vendor/vision.js) の型。使う分だけ宣言している

private external object Vision : JsAny {
    class FaceLandmarker : JsAny {
        fun detectForVideo(source: HTMLElement, timestamp: Double): FaceResult

        companion object {
            fun createFromOptions(files: WasmFiles, options: LandmarkerOptions): Promise<FaceLandmarker>
        }
    }
}

private external interface WasmFiles : JsAny {
    var wasmLoaderPath: String
    var wasmBinaryPath: String
}

private external interface BaseOptions : JsAny {
    var modelAssetBuffer: Uint8Array
    var delegate: String
}

private external interface LandmarkerOptions : JsAny {
    var baseOptions: BaseOptions
    var runningMode: String
    var numFaces: Int
    var outputFaceBlendshapes: Boolean
}

private external interface FaceResult : JsAny {
    val faceLandmarks: JsArray<JsArray<Landmark>>
    val faceBlendshapes: JsArray<Blendshapes>
}

private external interface Landmark : JsAny {
    val x: Double
    val y: Double
}

private external interface Blendshapes : JsAny {
    val categories: JsArray<Category>
}

private external interface Category : JsAny {
    val categoryName: String
    val score: Double
}

// kotlinx-browserにないストリームの型
private external interface ByteStream : JsAny {
    fun getReader(): ByteReader
}

private external interface ByteReader : JsAny {
    fun read(): Promise<ByteChunk>
}

private external interface ByteChunk : JsAny {
    val done: Boolean
    val value: Uint8Array?
}

private fun <T : JsAny> JsArray<T>.items(): List<T> = List(length) { this[it]!! }

/** 読み込みながら、届いたバイト数を[onBytes]に知らせる */
private suspend fun fetchBytes(url: String, onBytes: (Int) -> Unit): Uint8Array {
    val response = window.fetch(url).await<Response>()
    check(response.ok) { "$url ${response.status}" }
    val reader = response.body!!.unsafeCast<ByteStream>().getReader()
    val parts = mutableListOf<Uint8Array>()
    while (true) {
        val chunk = reader.read().await<ByteChunk>()
        if (chunk.done) break
        val bytes = chunk.value!!
        parts += bytes
        onBytes(bytes.length)
    }
    val whole = Uint8Array(parts.sumOf { it.length })
    var at = 0
    for (part in parts) {
        whole.set(part, at)
        at += part.length
    }
    return whole
}

private const val VENDOR = "vendor"
private const val WASM_BYTES = 13_793_926
private const val MODEL_BYTES = 3_758_596

class FaceTracker private constructor(private val landmarker: Vision.FaceLandmarker) {
    private var clock = 0.0

    fun detect(source: Source): List<Candidate> {
        clock = maxOf(clock + 1, window.performance.now())
        val result = landmarker.detectForVideo(Stage.element(source), clock)
        val shapes = result.faceBlendshapes.items()
        return result.faceLandmarks.items().mapIndexed { i, points ->
            var x0 = 1f
            var x1 = 0f
            var y0 = 1f
            var y1 = 0f
            for (p in points.items()) {
                val x = p.x.toFloat()
                val y = p.y.toFloat()
                x0 = minOf(x0, x)
                x1 = maxOf(x1, x)
                y0 = minOf(y0, y)
                y1 = maxOf(y1, y)
            }
            Candidate(
                Face((x0 + x1) / 2, (y0 + y1) / 2, (y1 - y0) / 2),
                shapes.getOrNull(i)?.categories?.items().orEmpty().associate { it.categoryName to it.score.toFloat() },
            )
        }
    }

    companion object {
        suspend fun load(onProgress: (Int) -> Unit): FaceTracker = coroutineScope {
            var got = 0L
            val count = { n: Int ->
                got += n
                onProgress((got * 100 / (WASM_BYTES + MODEL_BYTES)).toInt().coerceAtMost(99))
            }
            val wasm = async { fetchBytes("$VENDOR/vision_wasm_internal.wasm", count) } // キャッシュに載せておく
            val model = fetchBytes("$VENDOR/face_landmarker.task", count)
            wasm.await()
            FaceTracker(
                try {
                    create(model, "GPU")
                } catch (e: JsException) {
                    println(e)
                    create(model, "CPU")
                },
            )
        }

        private suspend fun create(model: Uint8Array, delegate: String): Vision.FaceLandmarker {
            val files = jsObject<WasmFiles> {
                wasmLoaderPath = "$VENDOR/vision_wasm_internal.js"
                wasmBinaryPath = "$VENDOR/vision_wasm_internal.wasm"
            }
            val options = jsObject<LandmarkerOptions> {
                baseOptions = jsObject {
                    modelAssetBuffer = Uint8Array(model) // 失敗してやり直せるように、写しを渡す
                    this.delegate = delegate
                }
                runningMode = "VIDEO"
                numFaces = 3
                outputFaceBlendshapes = true
            }
            return Vision.FaceLandmarker.createFromOptions(files, options).await()
        }
    }
}
