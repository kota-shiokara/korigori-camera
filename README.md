# もうこりごりカメラ (Compose for Web / Kotlin/Wasm)

困り顔をすると、顔に向かってアイリスアウトするネタアプリ。

- 開発: `./gradlew :composeApp:wasmJsBrowserDevelopmentRun`
- 本番ビルド: `./gradlew :composeApp:wasmJsBrowserDistribution`
  → `composeApp/build/dist/wasmJs/productionExecutable/` (localhost か https で配信する)
- 書式チェック: `./gradlew ktlintCheck` / 自動で直す: `./gradlew ktlintFormat` (PRでも自動でチェックする)

## 構成 (`composeApp/src/wasmJsMain/kotlin/korigori/`)

- `App.kt` 画面 / `Ochi.kt` アイリスアウトとセリフ、間の長さ
- `Game.kt` 進行と発動判定 / `Korigori.kt` こりごり度の採点
- `Camera.kt` カメラと写真 / `FaceTracker.kt` 顔認識 / `Jingle.kt` 音
- `JsObject.kt` ブラウザに渡す設定を作る小さな共通部品

映像はDOMの `<video>` のまま下に敷き、透明にしたComposeのキャンバスを重ねている。

`resources/vendor/` は MediaPipe Tasks Vision 1.5.0 (Apache-2.0、`vision.js` は利用統計の送信先だけ無効化)。
フォントは Yusei Magic と Dela Gothic One (OFL)。

`main` にpushすると、GitHub ActionsがビルドしてGitHub Pagesに公開する
(初回だけ Settings → Pages → Source を「GitHub Actions」にする)。

使っている技術の詳しい説明は [docs/technology.md](docs/technology.md)。
