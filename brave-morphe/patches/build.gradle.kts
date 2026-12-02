group = "app.trashvsgarbage"
patches {
    about {
        name = "Trash Vs Garbage"
        description = "Brave Browser debloat, privacy and interface patches; Obtainium navigation bar fix"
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
