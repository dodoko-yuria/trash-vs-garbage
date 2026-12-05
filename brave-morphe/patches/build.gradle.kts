group = "app.trashvsgarbage"
patches {
    about {
        name = "Trash Vs Garbage"
        description = "Kveld Brave and universal patches, with Trash Vs Garbage additions for Brave, Titanium and Obtainium"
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
