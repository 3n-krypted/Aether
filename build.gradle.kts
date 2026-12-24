plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.library) apply false
    alias(libs.plugins.kotlin.android) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.kotlin.serialization) apply false
}

// Relocate Gradle build outputs to a space-free local NTFS folder outside B:\Xiaomi Themes\...
// Prevents Windows file-lock errors ("Failed to clean up output files for task ...:packageDebugResources").
val localBuildRoot = java.io.File(
    System.getenv("LOCALAPPDATA") ?: System.getProperty("java.io.tmpdir"),
    "AetherBuild"
)

layout.buildDirectory.set(java.io.File(localBuildRoot, "root"))

subprojects {
    val moduleKey = path.trimStart(':').replace(':', '_')
    layout.buildDirectory.set(java.io.File(localBuildRoot, moduleKey))

    // Auto-remove Windows hidden desktop.ini / Thumbs.db inside module src/ before resource merging
    val moduleSrcDir = project.file("src")
    val cleanWindowsJunk = tasks.register("cleanWindowsJunk") {
        doLast {
            if (moduleSrcDir.exists()) {
                moduleSrcDir.walkTopDown()
                    .filter {
                        it.isFile && (
                            it.name.equals("desktop.ini", ignoreCase = true) ||
                                it.name.equals("thumbs.db", ignoreCase = true)
                            )
                    }
                    .forEach { junk ->
                        runCatching {
                            val dosView = java.nio.file.Files.getFileAttributeView(
                                junk.toPath(),
                                java.nio.file.attribute.DosFileAttributeView::class.java
                            )
                            dosView?.setReadOnly(false)
                            dosView?.setHidden(false)
                            dosView?.setSystem(false)
                        }
                        junk.delete()
                    }
            }
        }
    }

    tasks.configureEach {
        if (
            name == "preBuild" ||
            (name.startsWith("package") && name.endsWith("Resources")) ||
            (name.startsWith("merge") && name.endsWith("Resources"))
        ) {
            dependsOn(cleanWindowsJunk)
        }
    }
}
