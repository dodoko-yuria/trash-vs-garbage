group = "app.trashvsgarbage.dungeonsquad"
patches {
    about {
        name = "Dungeon Squad Patches"
        description = "Standalone Dungeon Squad Russian localization and configurable text size"
        source = "https://github.com/dodoko-yuria/trash-vs-garbage/tree/dungeon-squad/dungeon-morphe"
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
