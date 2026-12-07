# Architecture

One Gradle module, `android`: the ThorBro app for the AYN Thor (Kotlin, Jetpack Compose). It reads and writes files directly on the Thor ("All files access"); there is no adb on the device. The PC app is a separate project, [ThorBro](https://github.com/catzeyea/ThorBro) (Rust + Tauri); the two talk through the stream profile (`docs/STREAM-PROFILE.md` in that repo) and adb from the PC side.

## Packages (`android/src/main/kotlin/dev/catzeyea/thorbro/android/`)

| Package | What it does |
|---|---|
| `ui` | Screens and their controllers (Start, Files, Saves, Stream, Setup, About), `ThorBroApp` with the tab bar |
| `ui/navigation` | Controller keys, focus movement, D-pad repeat |
| `ui/components`, `ui/theme` | Shared widgets, focus lift and motion, colours and type |
| `files` | File manager logic: listing, marks, copy/move with Undo, Trash, protection rules, Scan (`Classifier`, `ScanPlanner`, `KnownSystems`) |
| `saves` | Save backup and restore per emulator (`SaveSpec`, `SaveFinder`, `SaveBackups`, PS2 memory cards, Cemu, yuzu NAND) |
| `profile` | Stream profile from the PC: parse, validate, store |
| `launch` | Starts Moonlight |
| `apps` | Other apps the app works with (Moonlight, Tailscale) |
| `health` | Battery, storage, CPU and temperature for Start |
| `art` | Cover art from iiSU, thumbnails |
| `pick` | File picker for other apps (GET_CONTENT) and the library documents provider |
| `device` | Storages, file systems, PC connection state |

Logic that needs no Android classes is kept free of `android.*`, so it runs in the JVM unit tests (`./gradlew :android:testDebugUnitTest`).
