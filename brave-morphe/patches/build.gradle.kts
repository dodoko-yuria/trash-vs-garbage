group = "app.trashvsgarbage"
patches {
    about {
        name = "Trash Vs Garbage — Brave"
        description = "Additional debloat and external autofill patches for Brave Browser"
        source = "https://github.com/dodoko-yuria/trash-vs-garbage"
        author = "dodoko-yuria"
        contact = "https://github.com/dodoko-yuria/trash-vs-garbage/issues"
        website = "https://github.com/dodoko-yuria/trash-vs-garbage/tree/brave-patches"
        license = "GPLv3"
    }
}
kotlin {
    compilerOptions {
        freeCompilerArgs.add("-Xcontext-parameters")
    }
}
