group = "app.trashvsgarbage"
patches {
    about {
        name = "Trash Vs Garbage"
        description = "Kveld patches and Trash Vs Garbage additions for Brave, Obtainium, Gboard Lite, TikTok and Android apps"
        source = "https://github.com/dodoko-yuria/trash-vs-garbage"
        author = "dodoko-yuria"
        contact = "https://github.com/dodoko-yuria/trash-vs-garbage/issues"
        website = "https://github.com/dodoko-yuria/trash-vs-garbage"
        license = "GPLv3"
    }
}
kotlin {
    compilerOptions {
        freeCompilerArgs.add("-Xcontext-parameters")
    }
}

// Upstream compile-time dependencies; the shared Android extension is built by the Morphe plugin.
dependencies {
    compileOnly(libs.gson)
    compileOnly("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.8.0")
}
