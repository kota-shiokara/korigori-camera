package korigori

/** 表情係数(0〜1)から「こりごり度」(0〜1)を出す。[base] はその人の素の顔。 */
fun korigori(b: Map<String, Float>, base: Map<String, Float> = emptyMap()): Float {
    fun up(key: String, full: Float): Float {
        val neutral = (base[key] ?: 0f).coerceAtMost(0.4f)
        return (((b[key] ?: 0f) - neutral) / (full - neutral * 0.5f)).coerceIn(0f, 1f)
    }
    fun pair(key: String, full: Float) = (up(key + "Left", full) + up(key + "Right", full)) / 2

    val brow = up("browInnerUp", 0.6f)
    val mouth = maxOf(
        maxOf(pair("mouthFrown", 0.35f), pair("mouthStretch", 0.45f)),
        maxOf(pair("mouthLowerDown", 0.6f), up("mouthShrugLower", 0.6f)),
    )
    val eyes = maxOf(pair("eyeSquint", 0.6f), pair("eyeBlink", 0.7f))
    val jaw = up("jawOpen", 0.5f)
    val smile = pair("mouthSmile", 0.7f)
    return (brow * 0.35f + mouth * 0.4f + eyes * 0.35f + jaw * 0.15f - smile * 0.35f).coerceIn(0f, 1f)
}

/** 映像内の0〜1座標。[r] は映像の高さが基準。 */
data class Face(val x: Float, val y: Float, val r: Float)

class Candidate(val face: Face, val shapes: Map<String, Float>)
