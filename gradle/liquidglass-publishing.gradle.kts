import groovy.json.JsonSlurper
import java.security.MessageDigest
import java.util.Properties
import org.gradle.api.publish.maven.tasks.PublishToMavenRepository
import org.gradle.plugins.signing.Sign
import org.gradle.plugins.signing.SigningExtension

// Only explicit command-line properties can switch away from the offline audit build.
val options = gradle.startParameter.projectProperties
val release = options["glassReleaseVersion"]
val signRelease = options["glassSign"]?.toBooleanStrict() ?: false
val publishing = extensions.getByType<PublishingExtension>()

if (release == null) {
    require(!signRelease) { "Signing requires -PglassReleaseVersion=X.Y.Z" }
    version = "0.1.0-local"
    publishing.repositories.maven {
        name = "audit"
        url = layout.buildDirectory.dir("audit-maven").get().asFile.toURI()
    }
} else {
    val candidate = requireNotNull(release)
    require(candidate.matches(Regex("""(0|[1-9]\d*)(\.(0|[1-9]\d*)){2}"""))) {
        "Specify a stable X.Y.Z release version"
    }
    version = candidate
    val centralGroup = "io.github.mejdi14"
    val github = "https://github.com/mejdi14/KMP-Liquid-Glass"
    val licenseFile = rootProject.file("LICENSE")
    val approved = Properties().apply {
        rootProject.file("gradle/central-license.properties").reader().use { load(it) }
    }
    val licenseName = approved.getProperty("name").orEmpty().trim()
    require(licenseName.isNotEmpty() && licenseFile.isFile && licenseFile.length() > 0) {
        "Release blocked until a project LICENSE and matching metadata are approved. See docs/publishing.md"
    }
    val digest = MessageDigest.getInstance("SHA-256").digest(licenseFile.readBytes())
    require(digest.joinToString("") { "%02x".format(it) } == approved.getProperty("sha256")) {
        "LICENSE differs from the approved release license"
    }

    val stage = layout.buildDirectory.dir("central-maven")
    val bundleDir = layout.buildDirectory.dir("central-bundle")
    val resetStage = tasks.register<Delete>("resetCentralStage") {
        delete(stage, bundleDir)
    }
    publishing.repositories.maven {
        name = "centralStage"
        url = stage.get().asFile.toURI()
    }

    val guide = file("README.md")
    publishing.publications.withType<MavenPublication>().all {
        groupId = centralGroup
        val publicationName = name
        // Separate outputs keep each signing task's detached signatures independent.
        artifact(tasks.register<Jar>("${publicationName}GuideJar") {
            archiveBaseName.set("liquidglass-$publicationName")
            archiveClassifier.set("javadoc")
            from(guide, licenseFile)
        })
        pom {
            name.set("KMP Liquid Glass")
            description.set("Glass surfaces, controls and live backdrop effects for Compose Multiplatform.")
            url.set(github)
            licenses {
                license {
                    name.set(licenseName)
                    url.set("$github/blob/v$candidate/LICENSE")
                    distribution.set("repo")
                }
            }
            developers {
                developer {
                    id.set("mejdi14")
                    name.set("mejdi14")
                    url.set("https://github.com/mejdi14")
                }
            }
            scm {
                connection.set("scm:git:$github.git")
                developerConnection.set("scm:git:ssh://git@github.com/mejdi14/KMP-Liquid-Glass.git")
                url.set(github)
                tag.set("v$candidate")
            }
        }
    }

    tasks.withType<PublishToMavenRepository>().configureEach {
        dependsOn(resetStage)
    }
    if (signRelease) {
        require(!options["signing.gnupg.keyName"].isNullOrBlank()) {
            "Select the release signing key with -Psigning.gnupg.keyName=<fingerprint>"
        }
        apply(plugin = "signing")
        configure<SigningExtension> {
            useGpgCmd()
            sign(publishing.publications)
        }
        tasks.withType<Sign>().configureEach { dependsOn(resetStage) }

        val modules = mapOf(
            "liquidglass" to "jar",
            "liquidglass-android" to "aar",
            "liquidglass-iosarm64" to "klib",
            "liquidglass-iossimulatorarm64" to "klib",
            "liquidglass-js" to "klib",
            "liquidglass-jvm" to "jar",
            "liquidglass-wasm-js" to "klib",
        )
        val groupPath = centralGroup.replace('.', '/')
        val verifyStage = tasks.register("verifyCentralStage") {
            dependsOn("publishAllPublicationsToCentralStageRepository")
            doLast {
                val root = stage.get().asFile.resolve(groupPath)
                check(root.list()?.toSet() == modules.keys) { "Expected exactly ${modules.keys} in $root" }
                for ((module, extension) in modules) {
                    val dir = root.resolve("$module/$candidate")
                    val base = "$module-$candidate"
                    for (suffix in listOf(".$extension", ".pom", ".module", "-sources.jar", "-javadoc.jar")) {
                        check(dir.resolve(base + suffix).length() > 0) { "Missing $base$suffix" }
                    }
                    val metadata = JsonSlurper().parse(dir.resolve("$base.module")) as Map<*, *>
                    val variants = (metadata["variants"] as List<*>).map { it as Map<*, *> }
                    for (variant in variants) {
                        for (entry in (variant["files"] as? List<*>).orEmpty()) {
                            val path = (entry as Map<*, *>)["url"] as String
                            check(dir.resolve(path).length() > 0) { "Missing $path referenced by $base" }
                        }
                    }
                    if (module == "liquidglass") {
                        val links = variants.mapNotNull { it["available-at"] as? Map<*, *> }
                        check(links.map { it["module"] }.toSet() == modules.keys - module &&
                            links.all { it["group"] == centralGroup && it["version"] == candidate }
                        ) { "Root metadata must point to all six release targets" }
                    }
                    // Cover additional KMP artifacts such as tooling metadata and resources, too.
                    for (file in dir.listFiles().orEmpty()) {
                        if (file.extension in setOf("asc", "md5", "sha1", "sha256", "sha512")) continue
                        for (suffix in listOf("asc", "md5", "sha1")) {
                            check(dir.resolve("${file.name}.$suffix").length() > 0) { "Missing $file.$suffix" }
                        }
                    }
                }
            }
        }
        tasks.register<Zip>("centralBundle") {
            group = "publishing"
            description = "Prepare the signed library for manual Central Portal upload."
            dependsOn(verifyStage)
            destinationDirectory.set(bundleDir)
            archiveFileName.set("liquidglass-$candidate.zip")
            from(stage) {
                include("$groupPath/*/$candidate/*")
                exclude("**/*.asc.*")
            }
        }
    }
}
