import org.jetbrains.kotlin.gradle.ExperimentalWasmDsl

plugins {
    kotlin("multiplatform")
    kotlin("plugin.compose")
    id("org.jetbrains.compose")
}

kotlin {
    @OptIn(ExperimentalWasmDsl::class)
    wasmJs {
        outputModuleName = "korigori"
        browser { commonWebpackConfig { outputFileName = "korigori.js" } }
        binaries.executable()
    }
    compilerOptions { optIn.add("kotlin.js.ExperimentalWasmJsInterop") }
    sourceSets.wasmJsMain.dependencies {
        implementation("org.jetbrains.compose.runtime:runtime:1.12.2")
        implementation("org.jetbrains.compose.foundation:foundation:1.12.2")
        implementation("org.jetbrains.compose.ui:ui:1.12.2")
        implementation("org.jetbrains.compose.material3:material3:1.9.0")
        implementation("org.jetbrains.compose.components:components-resources:1.12.2")
        implementation("org.jetbrains.kotlinx:kotlinx-browser:0.5.0")
    }
}

compose.resources {
    packageOfResClass = "korigori.res"
    generateResClass = always
}
