pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositories {
        exclusiveContent {
            forRepository {
                maven { url = file(providers.gradleProperty("glassRepo").get()).toURI() }
            }
            filter { includeGroup("com.mejdi14") }
        }
        google()
        mavenCentral()
    }
}

rootProject.name = "external-consumer"
