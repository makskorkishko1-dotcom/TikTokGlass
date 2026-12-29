# Build contract (source preview)

This is the patch source, **not** a compiled MPP, APK, or tested TikTok client.
The public Morphe template describes building patch bundles independently of
any target APK using the buildAndroid task. Our source uses that same contract.
Use a local JDK 21, Android platform API 37.0 stable package `platforms;android-37.0` (revision 2, base SDK, preview 0) and SDK Build Tools 36.0.0 for the pinned Morphe build plugin;
install Gradle 9.9.4 from its official distribution with the SHA-256 in
`gradle/wrapper/gradle-wrapper.properties`. The patch module explicitly compiles Java against release 11 (class major 55), matching the pinned plugin Kotlin/JVM 11 target; the extension remains Java 17. JDK 21 runs Gradle. No wrapper JAR or launcher is
included here, so use the verified installed Gradle, not ./gradlew.

```sh
gradle --version
gradle --no-daemon :patches:buildAndroid
```

Expected artifact location if the build completes is patches/build/libs/*.mpp.
This command has not been run in our environment: Gradle and Android SDK are
missing. Build dependencies are referenced through the official plugin portal,
Google Maven and Maven Central (the version catalog follows the official
template); JitPack remains available for the template's pinned smali dependency.
No credentials, CI, target APK or publishing are needed by this build design.
Dependency resolution, Kotlin compilation and actual DEX injection still need
verification on a suitably configured machine.

Only the exact global TikTok package/version/code and signer described upstream
are accepted at patch time. The user must themselves provide and verify an
authorized original APK locally. Metadata/anchor mismatch must fail, not
cause an override. Do not select signature or integrity bypass patches.
A patched APK may not install over the official app, and account/login/platform
compatibility is unverified; do not bypass Android signing or security checks.
Keep the original installation and data; do not redistribute patched APKs.

## Public design evidence
- [Morphe official template](https://github.com/MorpheApp/morphe-patches-template/tree/e36d198ed05e0307cee977fceae6975912406b44) includes buildAndroid, settings plugin 2.3.1, patcher 2.9.2, Gradle 9.9.4 distribution hash.
- [Morphe patch API v2.9.2](https://github.com/MorpheApp/morphe-patcher/tree/v2.9.2/docs), including patch options, resourceFile and exact compatibility metadata.
- [HushFeed compatibility](https://github.com/SysAdminDoc/HushFeed/blob/49ddc4d07216738af8d2cd9c5ec9ad24bba26d59/patches/src/main/kotlin/app/morphe/patches/shared/compat/AppCompatibilities.kt) reports the target package, 48.4.2/versionCode2024804020 and signer. This is not an independent target APK verification.
- [HushFeed feed hooks](https://github.com/SysAdminDoc/HushFeed/blob/49ddc4d07216738af8d2cd9c5ec9ad24bba26d59/patches/src/main/kotlin/app/morphe/patches/tiktok/feedfilter/Fingerprints.kt), limited here to the ordinary fetchFeedList response.
- [HushFeed source](https://github.com/SysAdminDoc/HushFeed/tree/49ddc4d07216738af8d2cd9c5ec9ad24bba26d59), original visual activity anchors reviewed; no unrelated patches or binaries included.

The Java contract fixture exercises the real target and settings encoder
(including properties-injection, malformed Unicode, size and register guards):
```sh
mkdir -p /tmp/tiktokglass-contract-test
javac --release 11 -d /tmp/tiktokglass-contract-test patches/src/main/java/app/tiktokglass/patches/PatchContract.java tests/PatchContractTest.java
java -cp /tmp/tiktokglass-contract-test PatchContractTest
```
The test does not emulate or certify the actual Morphe bytecode engine.

Optional separately reviewed public compile proof: [BUILD-PROOF.md](BUILD-PROOF.md), explicit reviewed push marker only. Actual dependency resolution remains unconfirmed; no credentials or retry workaround.
