plugins {
    id("com.android.application") version "9.1.1" apply false
}

// Avoid Windows OneDrive file-locking issues on Gradle intermediate directories
if (rootDir.absolutePath.contains("OneDrive", ignoreCase = true)) {
    val externalBuildRoot = file("${System.getProperty("java.io.tmpdir")}/LauncherWallPanel-build")
    subprojects {
        layout.buildDirectory.set(file("$externalBuildRoot/${project.name}"))
    }
}
