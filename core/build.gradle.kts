// Everything that is not UI: feeds, stories, AI, storage rules. Shared by the apps and the Chrome extension.
plugins { alias(libs.plugins.kmp); alias(libs.plugins.android.kmp); alias(libs.plugins.serialization) }
kotlin {
    jvm()
    android {
        namespace = "app.nabd.core"
        compileSdk { version = release(37) { minorApiLevel = 2 } }
        minSdk = 26
    }
    // The engine tests also run as JavaScript, in Node, so the extension is checked without a browser
    js { browser { testTask { enabled = false } }; nodejs() }
    sourceSets {
        commonMain.dependencies { implementation(libs.ktor.core); implementation(libs.ksoup); api(libs.serialization); api(libs.coroutines) }
        jvmMain.dependencies { implementation(libs.ktor.okhttp) }
        androidMain.dependencies { implementation(libs.ktor.okhttp) }
        jsMain.dependencies { implementation(libs.ktor.js) }
        commonTest.dependencies { implementation(kotlin("test")) }
    }
}
