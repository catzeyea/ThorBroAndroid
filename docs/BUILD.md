# Build

You need JDK 17 and the Android SDK (platform 36 and matching build tools). Set `ANDROID_SDK_ROOT` to your SDK.

```sh
./gradlew :android:testDebugUnitTest
./gradlew :android:assembleRelease
cp android/build/outputs/apk/release/android-release.apk dist/thorbro-android-<version>.apk
```

`<version>` is `versionName` in `android/build.gradle.kts`. `dist/` is ignored by git; the APK is published as a GitHub Release.

`./gradlew :android:assembleDebug` builds a debug APK. It is signed with your local debug key, is noticeably slower, and is only meant for development.

## Nightly build

Every push to `main` runs `.github/workflows/nightly.yml`: it builds the signed APK (same key and secrets as a release) and replaces the pre-release `nightly` (`ThorBro-nightly.apk`, body `commit: <sha>`). `versionCode` is the minutes since 1970 (also in release.yml, so a release is never older than a nightly) and `versionName` gets `+<commit>`, so each nightly installs over the last one and ThorBro (PC, update channel "Nightly") can tell which commit is on the Thor. The app itself still makes no outgoing connections; ThorBro (PC) installs the APK with `adb install -r`.

## Release signing

The release key is not in the repository. Gradle reads it from environment variables or from the file `signing.properties` in the repository root (ignored by git):

```properties
storeFile=/path/to/thorbro-release.jks
storePassword=…
keyAlias=thorbro
keyPassword=…
```

The environment variables `THORBRO_KEYSTORE`, `THORBRO_KEYSTORE_PASSWORD`, `THORBRO_KEY_ALIAS` and `THORBRO_KEY_PASSWORD` take precedence. Without a key, `assembleRelease` builds `android-release-unsigned.apk`, which can't be installed, so a release can never go out with the wrong key by mistake. Use `assembleDebug` if you don't have the key.

The keystore and its password must be kept safe and must never change: if they are lost, no update can be installed over the released app anymore, and every user would have to uninstall (and lose the stored stream profile).

### Release certificate

Releases are signed with this certificate:

- Subject: `CN=ThorBro Android`
- SHA-256: `1C:2C:5D:9F:1F:16:53:C5:03:F5:CB:FF:9F:E5:82:ED:2A:F5:02:03:6A:87:CD:B6:1C:25:A9:3C:B8:8A:5A:BF`

Android only installs an update that is signed with the same key as the installed app. To check an APK: `apksigner verify --print-certs <file>.apk`

## Checking the compiled profile

The [install steps](../README.md#install) compile the app with `speed-profile`. The app has to run once first, so it can hand its built-in profile to Android; compiling right after the install does nothing. To check:

```sh
adb shell dumpsys package dexopt | grep -A2 dev.catzeyea.thorbro
```

It should say `status=speed-profile`, not `verify`.

## Project facts

- Application id: `dev.catzeyea.thorbro`
- minSdk 33 (Android 13), compileSdk and targetSdk 36
- Tool versions: `gradle/libs.versions.toml` and `gradle/wrapper/gradle-wrapper.properties`

The repository has one Gradle module, `android`. It started as a Kotlin Multiplatform skeleton with `core` and `desktop` modules; they were never used and were removed. The PC app is its own project, [ThorBro](https://github.com/catzeyea/ThorBro).

## CI (GitHub Actions)

- `build.yml` runs the unit tests and builds the debug APK on every PR and on main. Download the APK from the run's "Artifacts" (`thorbro-debug-apk`) and install it on the Thor.
- `release.yml` runs when a tag like `v0.2.1` is pushed: it builds the signed release APK and attaches it to the GitHub release. It needs the repository secrets `THORBRO_KEYSTORE_BASE64` (`base64 -w0 thorbro-release.jks`), `THORBRO_KEYSTORE_PASSWORD`, `THORBRO_KEY_ALIAS` and `THORBRO_KEY_PASSWORD`. Without them it fails rather than publishing an unsigned APK.
