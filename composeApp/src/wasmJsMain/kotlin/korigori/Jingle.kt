package korigori

import kotlin.js.Promise

// kotlinx-browserにないWeb Audioの型。使う分だけ宣言している

private external class AudioContext : JsAny {
    val currentTime: Double
    val destination: AudioNode
    fun createOscillator(): OscillatorNode
    fun createGain(): GainNode
    fun resume(): Promise<JsAny?>
}

private external interface AudioNode : JsAny {
    fun connect(to: AudioNode): AudioNode
}

private external interface GainNode : AudioNode {
    val gain: AudioParam
}

private external interface OscillatorNode : AudioNode {
    var type: String
    val frequency: AudioParam
    fun start(at: Double)
    fun stop(at: Double)
}

private external interface AudioParam : JsAny {
    fun setValueAtTime(value: Double, at: Double)
    fun linearRampToValueAtTime(value: Double, at: Double)
    fun exponentialRampToValueAtTime(value: Double, at: Double)
}

object Jingle {
    private var context: AudioContext? = null

    /** ブラウザは操作なしの音を止めるので、ボタンを押したときに呼ぶ。音が出せなくても遊べる */
    fun unlock() {
        try {
            val audio = context ?: AudioContext().also { context = it }
            audio.resume()
        } catch (e: JsException) {
            println(e)
        }
    }

    fun play() {
        listOf(587.0, 554.0, 523.0, 494.0).forEachIndexed { i, f ->
            note(0.1 + i * 0.25, f, f * 0.97, 0.24, "triangle", 0.3)
            note(0.1 + i * 0.25, f / 2, f * 0.48, 0.24, "sawtooth", 0.06)
        }
        note(1.15, 466.0, 330.0, 1.0, "triangle", 0.3) // ほわ〜ん
        note(1.15, 233.0, 165.0, 1.0, "sawtooth", 0.07)
        note(3.7, 1200.0, 180.0, 0.28, "sine", 0.25) // しゅぽっ
        for (at in listOf(4.05, 4.3)) for (f in listOf(262.0, 392.0, 523.0, 659.0)) note(at, f, f, 0.35, "triangle", 0.14) // ちゃんちゃん
    }

    /** [at]秒後から[length]秒、[from]Hzから[to]Hzへ滑る音を鳴らす */
    private fun note(at: Double, from: Double, to: Double, length: Double, wave: String, volume: Double) {
        val audio = context ?: return
        val start = audio.currentTime + at
        val end = start + length
        val envelope = audio.createGain()
        envelope.gain.apply {
            setValueAtTime(0.0, start)
            linearRampToValueAtTime(volume, start + 0.015)
            exponentialRampToValueAtTime(0.001, end)
        }
        envelope.connect(audio.destination)
        audio.createOscillator().apply {
            type = wave
            frequency.setValueAtTime(from, start)
            frequency.exponentialRampToValueAtTime(to, end)
            connect(envelope)
            start(start)
            stop(end + 0.05)
        }
    }
}
