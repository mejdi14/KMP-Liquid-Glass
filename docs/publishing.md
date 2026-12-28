# Publishing Liquid Glass

The proposed first Central coordinate is `io.github.mejdi14:liquidglass:0.1.0`.
This is a release plan. Check Central for availability before recommending it to consumers.
Only `:liquidglass` has a publishing configuration. Both repositories are local directories.
Gradle has no Portal upload task or Central credentials.

## Local audit

Run from the checkout root on a Mac with Xcode, the Android SDK (37.1) and the wrapper's
JDK 21 toolchain available. Set `ANDROID_HOME` or `sdk.dir` in untracked `local.properties`.
Omit `--offline` if dependencies still need to be downloaded.

```sh
./gradlew --offline --max-workers=2 :liquidglass:checkKotlinAbi
./gradlew --offline --max-workers=2 :liquidglass:publishAllPublicationsToAuditRepository
sh verification/consumer.sh --offline --compile-only
```

The audit publishes `com.mejdi14:liquidglass:0.1.0-local` into
`liquidglass/build/audit-maven`. It needs neither a release license nor a key.
The compile-only command reads existing files, builds a fresh external project and compiles
the guide's Kotlin samples for common metadata, Android, JVM, both iOS targets, JS and Wasm JS.
Use `--repo /absolute/path/to/repository` to select another file repository.
The fixture resolves the selected group exclusively there. A missing target must fail resolution.
Keep `--compile-only` for this procedure. The original invocation without that flag republishes
the audit and runs a JVM rendering test.

## Release prerequisites

1. Confirm authorization to distribute the library and sources. Until the owner approves
   a license, leave [the release metadata](../gradle/central-license.properties) blank.
   Commit the approved text as the root `LICENSE` and set `name` to the corresponding
   license name and `sha256` to the lowercase first column of `shasum -a 256 LICENSE`.
   Review the name and text together. A missing file, empty name or different digest blocks
   release configuration. Review required notices and third-party rights before proceeding.
2. Confirm control of [the project](https://github.com/mejdi14/KMP-Liquid-Glass) and
   [verify the namespace](https://central.sonatype.org/register/namespace/) `io.github.mejdi14`
   in Central Portal. Confirm the chosen X.Y.Z is unused for all seven modules. Central
   releases are [immutable](https://central.sonatype.org/publish/requirements/immutability/).
3. Review the clean, intended public revision, its guide, POM metadata and ABI. Keep private
   materials out of the release history and artifacts. Arrange a matching public tag
   (e.g. `v0.1.0`) before uploading. The POM links to the tag's `LICENSE`.
4. Prepare a [supported OpenPGP key](https://central.sonatype.org/publish/requirements/gpg/)
   and publish its public key. Configure GnuPG and gpg-agent outside the checkout.
   Keep the private key, passphrase and any credentials out of Git, Gradle command lines
   and logs. Only the public fingerprint is passed below.

## Rehearse locally

Use a fresh checkout with the approved license. Set the version explicitly on each Gradle
invocation. The stable release format excludes local versions and snapshots.

```sh
version=0.1.0
./gradlew --max-workers=2 --no-configuration-cache -PglassReleaseVersion="$version" \
  :liquidglass:publishAllPublicationsToCentralStageRepository
sh verification/consumer.sh --compile-only --release-version "$version"
```

The unsigned repository is `liquidglass/build/central-maven`. The external build uses
`io.github.mejdi14:liquidglass:$version`. Only Maven publication coordinates change group.
The KLIB identity stays `com.mejdi14:liquidglass` and imports stay under
`com.mejdi14.liquidglass`. Use a single copy of the library in each consumer.

## Sign and prepare one bundle

Once authorized, set `GLASS_PUBLIC_FINGERPRINT` to the intended public fingerprint in
the shell. From that same revision, run the following with the reviewed version.

```sh
version=0.1.0
./gradlew --max-workers=2 --no-configuration-cache \
  -PglassReleaseVersion="$version" -PglassSign=true \
  -Psigning.gnupg.keyName="${GLASS_PUBLIC_FINGERPRINT:?Set the public fingerprint}" \
  :liquidglass:centralBundle
sh verification/consumer.sh --compile-only --release-version "$version"
```

The [Gradle signing plugin](https://docs.gradle.org/current/userguide/signing_plugin.html)
uses GnuPG only with explicit opt-in. Staging clears previous staging and bundle directories.
Use a dedicated checkout and serialize these commands. After a successful build, review
`liquidglass/build/central-bundle/liquidglass-0.1.0.zip` (adjust for the chosen version).
Never upload a failed build's output, a per-target publication or the whole build directory.

- Expect exactly `liquidglass` and suffixes `-android`, `-iosarm64`, `-iossimulatorarm64`,
  `-js`, `-jvm` and `-wasm-js` under `io/github/mejdi14/`. Verify the
  [KMP root](https://kotlinlang.org/docs/multiplatform/multiplatform-publish-lib-setup.html)
  resolves all target variants. Check each POM's project, SCM tag, developer, license URL,
  release coordinates and transitive dependencies.
- Inspect the binaries, Gradle metadata, KMP resource and tooling files, plugin-generated
  sources and documentation JARs. Each `-javadoc.jar` contains the usage guide and license.
  The bundle task checks presence of artifacts, target links, signatures and required
  checksums. Independently validate checksums and verify every detached signature against
  the intended fingerprint. Review [Central requirements](https://central.sonatype.org/publish/requirements/).
- With explicit release authorization, use the [manual Portal upload](https://central.sonatype.org/publish/publish-portal-upload/)
  for the one ZIP. Review the deployment and validation results before the separate final
  publish action. Drop an incorrect deployment. After publication, confirm all seven modules
  on Central and compile a clean consumer resolving the root from Maven Central with Google
  for Android dependencies. Only then announce availability.
