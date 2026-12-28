<p align="center">
  <img src="docs/thorbro-icon-transparent.svg" width="160" alt="ThorBro mascot">
</p>

# ThorBro for Android

A companion app for the AYN Thor that works together with [ThorBro](https://github.com/catzeyea/ThorBro) on your PC. It shows how the Thor is doing, manages files, sorts downloaded games into your ES-DE library, backs up emulator saves, and starts PC games through [Moonlight](https://moonlight-stream.org/).

> **Status: alpha.** Expect rough edges. What has and hasn't been checked is listed in [docs/STATUS.md](docs/STATUS.md).

## Features

| Tab | What it does |
|---|---|
| **Start** | ThorBro's mood and the Thor's health: battery, storage, CPU load and temperature. |
| **Files** | File manager for internal storage and SD card: Trash, pins, search, list or grid with thumbnails, picture preview. **Scan this folder** sorts downloads into your ES-DE library (preview first, Undo afterwards). Unpack `.zip` and `.7z` from the actions menu. |
| **Saves** | Back up and restore saves, sorted by console, each tile with its emulator. Import a save from an archive or folder. Details in [Usage](docs/USAGE.md#saves). |
| **Stream** | Start your PC or one of its games in Moonlight, using the profile ThorBro sends from the PC. Press **X** or long-press a game to put it on the home screen. |
| **ThorBro** | Link to the PC app: connection, last moves with Undo, save backups, setup backup and restore, **Receive from PC** over Wi-Fi, version. |

**Saves:** Switch (Eden, Eden Duo, Citron, Sudachi, yuzu), PS Vita (Vita3K), DS (melonDS), 3DS (Azahar), Wii (Dolphin), PS2 memory cards (AetherSX2 / NetherSX2, always the whole card) and Wii U (Cemu). Peanuts saves can only be backed up.

**Also in the app:**

- **Setup assistant** on first start: all files access, game library, Moonlight, pairing. Reopen it from the menu.
- **How it works:** a short card for every tab (menu, **Y**).
- **Settings:** theme (Forest, Cherry, High contrast, Custom colors and more), layout (density, tabs, Start cards, tile size), emulator overview and new-download notifications.
- **Deutsch** and English, following the system language.
- **Wi-Fi with the PC:** receive files, and send or fetch save backups, without adb.
- **Controller buttons:** give a controller button a system action such as Back, Home or screenshot, in every app ([how to](docs/USAGE.md#controller-buttons-menu)).
- **Setup backup:** ES-DE data and emulator settings in one zip, restorable with the PC app too.
- **Warnings** for missing BIOS, firmware or keys, and for an emulator that is probably still running.
- Resizable, so it works on both Thor screens.

## Requirements

- **PC:** ThorBro and [Sunshine](https://github.com/LizardByte/Sunshine), which streams the games.
- **Thor:** [Moonlight](https://moonlight-stream.org/), which plays the stream. The app links to the download page but installs nothing itself.
- **To send the profile:** USB debugging or wireless adb between PC and Thor.
- **Optional:** [Tailscale](https://tailscale.com/) on both, to stream from outside your home network.

## Install

Download the `.apk` file of the [newest release](https://github.com/catzeyea/ThorBroAndroid/releases/latest). Then either:

- **On the Thor:** open the file and allow your file manager or browser to install unknown apps when Android asks.
- **From a PC:** `adb install -r <downloaded file>.apk`

**Make it faster:** start the app once, wait about 20 seconds, then run this on the PC:

```
adb shell cmd package compile -m speed-profile -f dev.catzeyea.thorbro
```

Without it, tab switches can stutter until Android compiles the app by itself.

**Updates:** **About → Updates** (menu, **Y**) and the **ThorBro** tab show the installed version. The app checks only when you press **Check for update**, never in the background.

- **Channel:** **Release** (default) follows the published releases. **Nightly** is the newest build of `main`, before it is released, and can have bugs.
- **Install:** if there is a newer version, **Update now** downloads the APK, only from this repository's [GitHub releases](https://github.com/catzeyea/ThorBroAndroid/releases), and opens Android's installer, which asks you to confirm.
- **Permission:** the first time, Android needs you to let ThorBro "install unknown apps". The app opens that settings page; allow it, come back and press **Update now** again.

**Latest release** opens the release page, so you can also install an update by hand as above. ThorBro on the PC tells you about new versions too.

If Android rejects an update because of its signature, uninstall the old app first. This deletes the stored stream profile, so send it again from ThorBro. Save backups in `ThorBro/SaveBackups` stay.

## First steps

1. Pair Moonlight with your Sunshine PC.
2. In ThorBro on the PC, open **Stream** and press **Send to Thor app**.
3. On the Thor, open the **Stream** tab and press **Connect to PC**, or pick a game.
4. For **Files** and **Saves**, press **Allow** when the app asks for "All files access".

## Controls

| Button | What it does |
|---|---|
| **L1 / R1** | Previous / next tab. Off while the menu or another screen is open. |
| **D-pad** | Move the focus. |
| **A** | Activate the focused item. |
| **B** | Close the menu or screen; stop a running move or paste. In Files: close a panel, clear marks, clear the search, then go up a folder. |
| **X** | Files: mark or unmark the focused item. In a saved game: restore the selected backup (asks first). |
| **Y** | Open or close the menu (Setup, Game folders, About, How it works). |
| **Select** | Files: actions menu (in the Trash: restore or empty). Scan info card: "Don't show this again". |
| **Start** | Files: switch between list and grid. |

Touch works too: tap to open, long-press to mark a file, and use **Up** and **Actions** in the options bar on the right of the Files tab.

## Safety and privacy

- The `INTERNET` permission is used for two things:
  - **Receive from PC** (ThorBro tab): an opt-in server on your own Wi-Fi, off until you start it, protected by a pairing code ([protocol](docs/RECEIVE-PROTOCOL.md)).
  - **Updates** (see [Install](#install)): only when you press **Check for update** or **Update now**, the app connects to GitHub to ask for the newest release or to download it. Nothing is checked or downloaded in the background.
- Special permissions, each granted by you in Android's settings:
  - **All files access**, for Files and Saves.
  - **Install unknown apps**, only for **Update now**. Android still asks before every install.
  - **Usage access** (optional): warns before a restore if the emulator or ES-DE is probably still open.
  - **Accessibility service** (optional): only for remapping controller buttons. It sees button presses, never the screen.
- Scan, Paste and Rename never overwrite a file. Restoring a save replaces it, after backing up the current one.
- **Move to Trash** asks first. **Empty trash** deletes for good.
- The stream profile, pins and settings stay in the app's private storage. Logs, save backups and the Trash are in `ThorBro` folders on your storage.
- Profiles contain no logins. The app rejects a profile with credential-like fields.

## Limitations

- Most saves live in other apps' folders. The Thor's firmware allows access to them; stock Android would not. melonDS saves lie next to the ROMs, and Azahar keeps its saves in its user folder (on the Thor `ROMs/n3ds`).
- Save backups can be sent to and from the PC over Wi-Fi (ThorBro tab), but there is no automatic sync.
- Scan and the actions menu unpack `.zip` and `.7z` (not `.rar`). Scan does not sort saves, cheats, apps or firmware.
- GameCube memory cards (Dolphin) and restoring Peanuts saves are not supported yet.

## More documentation

- [User guide and troubleshooting](docs/GUIDE.md): first steps and fixes for common problems
- [Usage](docs/USAGE.md): the tabs, file handling and sorting rules
- [Stream profile](docs/STREAM-PROFILE-ANDROID.md): what the app accepts and how it is sent
- [Build](docs/BUILD.md): building and release signing
- [Status](docs/STATUS.md): what is verified, not checked or missing

## License

ThorBro uses two licenses.

| What | License |
|---|---|
| Source code (`android/src/` except the paths below, build files) | [MIT](LICENSE) |
| Mascot, logo, icons and design files: `android/src/main/res/drawable-nodpi/`, `android/src/main/res/mipmap-*/`, `docs/logo*`, `docs/thorbro-icon-transparent*.svg`, `docs/design/` | **All rights reserved** by Alek ([catzeyea](https://github.com/catzeyea)). Use only with written permission. |
| Font in `android/src/main/res/font/` (JetBrains Mono) | [SIL Open Font License](android/src/main/assets/licenses/JetBrainsMono-OFL.txt) |

**Forks** may use the code freely under MIT, but must replace the mascot, logo and icons with their own.

Credits: [JetBrains Mono](https://github.com/JetBrains/JetBrainsMono), see [THIRD-PARTY-NOTICES.txt](THIRD-PARTY-NOTICES.txt). This app contains no code from Moonlight or Sunshine; it only starts Moonlight through its public shortcut activity.
