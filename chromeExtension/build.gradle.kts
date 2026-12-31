// NabdTech as a Chrome extension: the same engine as the apps (:core), with a UI written for the browser that opens in a tab.
plugins { alias(libs.plugins.kmp); alias(libs.plugins.serialization) }
kotlin {
    js {
        // Extensions may not use eval, which webpack's default development source maps rely on
        browser { webpackTask { mainOutputFileName = "nabd.js" }; commonWebpackConfig { devtool = "source-map" } }
        binaries.executable()
        // Kotlin 2.5's dead-code elimination for JavaScript breaks a loop in Ksoup's HTML parser: the null check in
        // HtmlTreeBuilder.getActiveFormattingElement ends up after the call it guards, so every page with <b> or <a> fails.
        // Without it the bundle is bigger, which does not matter for an extension loaded from disk.
        compilerOptions { freeCompilerArgs.add("-Xir-dce=false") }
    }
    sourceSets { jsMain.dependencies { implementation(project(":core")) } }
}

/** The folder to load in chrome://extensions with "Load unpacked". */
tasks.register<Sync>("extension") {
    group = "build"; description = "Builds the unpacked Chrome extension into build/extension"
    // One version for every platform: the Android one
    val appVersion = Regex("versionName = \"([^\"]+)\"").find(rootProject.file("androidApp/build.gradle.kts").readText())!!.groupValues[1]
    inputs.property("version", appVersion)
    from(tasks.named("jsBrowserDistribution")) { exclude("*.map"); filesMatching("manifest.json") { filter { it.replace("@VERSION@", appVersion) } } }
    from(rootProject.file("desktopApp/icons/nabd.png")) { into("icons") }
    from(rootProject.file("shared/src/commonMain/composeResources/font")) { into("fonts") }
    from(rootProject.file("LICENSE"), rootProject.file("FONT-LICENSE.txt"))
    into(layout.buildDirectory.dir("extension"))
}
