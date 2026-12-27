package korigori

import kotlin.js.Promise
import kotlinx.coroutines.await

// ブラウザAPIとMediaPipeへの橋渡し。JSに触るのはこのファイルだけ

private external interface Landmark : JsAny { val x: Double; val y: Double }
private external interface Category : JsAny { val categoryName: String; val score: Double }
private external interface Blendshapes : JsAny { val categories: JsArray<Category> }
private external interface FaceResult : JsAny {
    val faceLandmarks: JsArray<JsArray<Landmark>>
    val faceBlendshapes: JsArray<Blendshapes>
}
private external interface Landmarker : JsAny {
    fun detectForVideo(source: JsAny, timestamp: Double): FaceResult
}

private fun element(id: String): JsAny = js("document.getElementById(id)")
private fun now(): Double = js("performance.now()")

private fun fetchBytes(url: String, onBytes: (Int) -> Unit): Promise<JsAny> = js("""(async () => {
    const r = await fetch(url);
    if (!r.ok) throw Error(url + ' ' + r.status);
    const rd = r.body.getReader(), parts = [];
    for (let x; !(x = await rd.read()).done;) { parts.push(x.value); onBytes(x.value.length); }
    return new Uint8Array(await new Blob(parts).arrayBuffer());
})()""")

private fun createLandmarker(model: JsAny): Promise<Landmarker> = js("""(async () => {
    const files = { wasmLoaderPath: 'vendor/vision_wasm_internal.js', wasmBinaryPath: 'vendor/vision_wasm_internal.wasm' };
    const make = delegate => Vision.FaceLandmarker.createFromOptions(files, {
        baseOptions: { modelAssetBuffer: model.slice(), delegate },
        runningMode: 'VIDEO', numFaces: 3, outputFaceBlendshapes: true });
    try { return await make('GPU'); } catch (e) { console.warn(e); return await make('CPU'); }
})()""")

private fun openCameraJs(): Promise<JsString> = js("""(async () => {
    try {
        const v = document.getElementById('vid');
        v.srcObject = await navigator.mediaDevices.getUserMedia({ video: { facingMode: 'user', width: { ideal: 1280 }, height: { ideal: 720 } } });
        await v.play();
        return '';
    } catch (e) { return e.name || 'Error'; }
})()""")

private fun pickPhotoJs(): Promise<JsString> = js("""new Promise(done => {
    const i = document.createElement('input');
    i.type = 'file'; i.accept = 'image/*'; i.id = 'pick'; i.style.display = 'none';
    document.getElementById('pick')?.remove(); document.body.append(i);
    i.oncancel = () => done('cancel');
    i.onchange = async () => {
        try {
            const im = await createImageBitmap(i.files[0]), k = Math.min(1, 1600 / Math.max(im.width, im.height));
            const c = document.getElementById('photo');
            c.width = Math.round(im.width * k); c.height = Math.round(im.height * k);
            c.getContext('2d').drawImage(im, 0, 0, c.width, c.height);
            done('');
        } catch (e) { done('bad'); }
    };
    i.click();
})""")

private fun stopCameraJs(): Unit = js("""{
    const v = document.getElementById('vid');
    v.srcObject?.getTracks().forEach(t => t.stop()); v.srcObject = null;
}""")
private fun showJs(vid: Boolean, photo: Boolean): Unit = js("""{
    document.getElementById('vid').style.display = vid ? 'block' : 'none';
    document.getElementById('photo').style.display = photo ? 'block' : 'none';
}""")
private fun videoTime(): Double = js("(v => v.readyState >= 2 ? v.currentTime : -1)(document.getElementById('vid'))")
private fun videoW(): Int = js("document.getElementById('vid').videoWidth")
private fun videoH(): Int = js("document.getElementById('vid').videoHeight")
private fun photoW(): Int = js("document.getElementById('photo').width")
private fun photoH(): Int = js("document.getElementById('photo').height")
private fun placePhotoJs(x: Float, y: Float, w: Float, h: Float): Unit =
    js("Object.assign(document.getElementById('photo').style, { left: x + 'px', top: y + 'px', width: w + 'px', height: h + 'px' })")
private fun unlockAudioJs(): Unit = js("""{
    try { (globalThis.korigoriAudio ||= new (window.AudioContext || webkitAudioContext)()).resume(); } catch (e) {}
}""")
private fun noteJs(at: Double, from: Double, to: Double, len: Double, type: String, vol: Double): Unit = js("""{
    const a = globalThis.korigoriAudio;
    if (a) {
        const o = a.createOscillator(), v = a.createGain(), s = a.currentTime + at;
        o.type = type; o.frequency.setValueAtTime(from, s); o.frequency.exponentialRampToValueAtTime(to, s + len);
        v.gain.setValueAtTime(0, s); v.gain.linearRampToValueAtTime(vol, s + 0.015); v.gain.exponentialRampToValueAtTime(0.001, s + len);
        o.connect(v).connect(a.destination); o.start(s); o.stop(s + len + 0.05);
    }
}""")

private fun <T : JsAny> JsArray<T>.items(): List<T> = List(length) { this[it]!! }

enum class Source { Camera, Photo }

object Stage {
    fun show(source: Source?) = showJs(source == Source.Camera, source == Source.Photo)
    fun size(source: Source): Pair<Int, Int> =
        if (source == Source.Camera) videoW() to videoH() else photoW() to photoH()
    /** 新しいフレームの時刻。まだ映っていなければ負 */
    fun frameTime() = videoTime()
    suspend fun openCamera(): String = openCameraJs().await<JsString>().toString()
    suspend fun pickPhoto(): String = pickPhotoJs().await<JsString>().toString()
    fun stopCamera() = stopCameraJs()
    fun placePhoto(x: Float, y: Float, w: Float, h: Float) = placePhotoJs(x, y, w, h)
}

class FaceTracker private constructor(private val landmarker: Landmarker) {
    private var clock = 0.0

    fun detect(source: Source): List<Candidate> {
        clock = maxOf(clock + 1, now())
        val r = landmarker.detectForVideo(element(if (source == Source.Camera) "vid" else "photo"), clock)
        val shapes = r.faceBlendshapes.items()
        return r.faceLandmarks.items().mapIndexed { i, points ->
            var x0 = 1f; var x1 = 0f; var y0 = 1f; var y1 = 0f
            for (p in points.items()) {
                val x = p.x.toFloat(); val y = p.y.toFloat()
                x0 = minOf(x0, x); x1 = maxOf(x1, x); y0 = minOf(y0, y); y1 = maxOf(y1, y)
            }
            Candidate(
                Face((x0 + x1) / 2, (y0 + y1) / 2, (y1 - y0) / 2),
                shapes.getOrNull(i)?.categories?.items().orEmpty().associate { it.categoryName to it.score.toFloat() },
            )
        }
    }

    companion object {
        private const val WASM_BYTES = 13_793_926
        private const val MODEL_BYTES = 3_758_596

        suspend fun load(onProgress: (Int) -> Unit): FaceTracker {
            var got = 0L
            val count = { n: Int -> got += n; onProgress((got * 100 / (WASM_BYTES + MODEL_BYTES)).toInt().coerceAtMost(99)) }
            val wasm = fetchBytes("vendor/vision_wasm_internal.wasm", count) // キャッシュに載せておく
            val model = fetchBytes("vendor/face_landmarker.task", count)
            wasm.await<JsAny>()
            return FaceTracker(createLandmarker(model.await()).await())
        }
    }
}

object Jingle {
    fun unlock() = unlockAudioJs()

    fun play() {
        listOf(587.0, 554.0, 523.0, 494.0).forEachIndexed { i, f ->
            noteJs(0.1 + i * 0.25, f, f * 0.97, 0.24, "triangle", 0.3)
            noteJs(0.1 + i * 0.25, f / 2, f * 0.48, 0.24, "sawtooth", 0.06)
        }
        noteJs(1.15, 466.0, 330.0, 1.0, "triangle", 0.3) // ほわ〜ん
        noteJs(1.15, 233.0, 165.0, 1.0, "sawtooth", 0.07)
        noteJs(3.7, 1200.0, 180.0, 0.28, "sine", 0.25) // しゅぽっ
        for (at in listOf(4.05, 4.3)) for (f in listOf(262.0, 392.0, 523.0, 659.0)) noteJs(at, f, f, 0.35, "triangle", 0.14) // ちゃんちゃん
    }
}
