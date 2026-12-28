pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    val release = providers.gradleProperty("glassReleaseVersion").orNull.orEmpty()
    val glassGroup = if (release.isEmpty()) "com.mejdi14" else "io.github.mejdi14"
    repositories {
        exclusiveContent {
            forRepository {
                maven { url = file(providers.gradleProperty("glassRepo").get()).toURI() }
            }
            filter { includeGroup(glassGroup) }
        }
        google()
        mavenCentral()
    }
}

rootProject.name = "external-consumer"
