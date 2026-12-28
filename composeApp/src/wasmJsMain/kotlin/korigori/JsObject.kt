package korigori

/** Kotlinには空のJSオブジェクトを作る書き方がないので、JSのコードはここだけに残る */
private fun <T : JsAny> emptyJsObject(): T = js("({})")

/**
 * ブラウザやMediaPipeに渡す設定を作る。[fill]で入れた項目だけを持つ。
 *
 * kotlinx-browserの`MediaTrackConstraints()`などは、省いた項目に`null`が入って正しく動かないので、こちらを使う。
 */
internal fun <T : JsAny> jsObject(fill: T.() -> Unit = {}): T = emptyJsObject<T>().apply(fill)
