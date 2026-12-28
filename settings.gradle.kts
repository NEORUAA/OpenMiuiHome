import java.util.Properties

pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "OpenMiuiHome"
include(":app")

val localProperties = Properties().apply {
    val file = file("local.properties")
    if (file.isFile) file.inputStream().use(::load)
}
val useLocalGlasmio = providers.gradleProperty("glasmio.source").orNull?.toBooleanStrictOrNull()
    ?: localProperties.getProperty("glasmio.source")?.toBooleanStrictOrNull()
    ?: false
if (useLocalGlasmio) {
    val sourcePath = providers.gradleProperty("glasmio.sourceDir").orNull
        ?: localProperties.getProperty("glasmio.sourceDir")
        ?: "../Glasmio"
    val glasmioDir = file(sourcePath)
    require(glasmioDir.resolve("settings.gradle.kts").isFile) {
        "glasmio.source=true requires Glasmio source at $glasmioDir"
    }
    includeBuild(glasmioDir)
}
