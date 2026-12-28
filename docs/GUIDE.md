# User guide and troubleshooting

A short walk through ThorBro on the Thor. The tabs and rules in detail are in [USAGE.md](USAGE.md). The first time you start the app, the **setup assistant** walks through steps 1 to 3 below; you can open it again from the **ThorBro** tab or the menu (Y).

## 1. Install

1. Download the `.apk` of the [newest release](https://github.com/catzeyea/ThorBroAndroid/releases/latest).
2. Open it on the Thor and allow installing unknown apps when Android asks, or run `adb install -r <file>.apk` from the PC.
3. Start the app once. The **Start** tab shows how the Thor is doing: battery, storage, CPU and temperature.

![Start tab: ThorBro's mood, battery, internal storage, SD card, CPU and temperature](images/guide/start.png)

## 2. Allow all files access

Files and Saves need Android's "All files access". Press **Allow** in the app and switch it on in the Android page that opens. Without it, ThorBro can only show a banner. It never uploads anything.

The setup assistant shows a tick for every step that is done:

![Setup assistant with the steps All files access, Game library, Moonlight and Pair with your PC](images/guide/setup-assistant.png)

## 3. Set up the library and the stream

- **Library:** ThorBro uses an ES-DE `ROMs` folder (top of internal storage or the SD card). **Menu → Game folders** shows what it found and can add console folders.
- **Stream:** pair Moonlight with Sunshine on the PC, then send the profile from ThorBro on the PC (Stream → Send to Thor app). Your games appear in the **Stream** tab. X or a long press on a game puts a shortcut on the home screen. Until the profile has arrived, the tab says so and only offers to open Tailscale and Moonlight:

![Stream tab before a PC profile was sent: "No PC profile yet", Turn on Tailscale, Connect to your PC](images/guide/stream.png)

## 4. Sort your downloads

In **Files**, open the folder with your downloads, press **Select** (Actions) and choose **Scan this folder**. The left column has your storages and pinned folders, the right one the options bar.

![Files tab in grid view with a download folder of five game files](images/guide/files.png)

The preview shows where each file would go, and nothing moves before you confirm. Files whose extension fits several systems are listed as **Unclear** and stay where they are; a file ThorBro is unsure about is not ticked.

![Scan preview: three games for ROMs/gba and ROMs/nds, two unclear files that stay, and the Move button](images/guide/scan-preview.png)

**Undo** (right after pasting, or in the ThorBro tab under "Last moves") puts files back. Deleted items go to the Trash and can be restored.

The game names in these pictures are made up; the files were placeholders, not real games.

## 5. Back up and restore saves

In **Saves**, open a console, mark games with X and press **Back up**, or press X on the console cards to back up everything. Each emulator has its own row, and every game shows when it was last backed up.

![Saves tab, Switch console: games per emulator with the date of the last backup and the options bar](images/guide/saves-console.png)

Backups are in `ThorBro/SaveBackups`. Open a game, pick a backup and press **Restore** (X); close the emulator first. Before it restores, ThorBro backs up the save that is there now. A warning under the console name means a BIOS, firmware or keys file is missing for an emulator.

![One game in Saves: Back up now, Import save, and the list of backups, newest first](images/guide/saves-game.png)

## 6. Pick files for other apps

When an app asks for a file the "get content" way, Android offers ThorBro. Choose it, pick what to open (Update, DLC, Mods, Gamesave) and the console; ThorBro opens in the folder you set in the **Settings** tab.

Some apps, Eden and Eden Duo among them, only use Android's own picker, and Android never offers another app there. In that picker ThorBro adds **ThorBro · Game library** on the left, once per storage with a `ROMs` folder:

![Android's picker with ThorBro · Game library for internal storage and the SD card on the left](images/guide/android-picker-drawer.png)

Open it, go into the system folder (for Eden `switch`) and press **Use this folder**, then **Allow**. Eden adds the folder and lists the games in it. The ThorBro entry is read-only: apps can read the files but not change or delete them.

![The SD card's game library in Android's picker, with the Use this folder button](images/guide/android-picker-library.png)

## 7. Receive files from the PC (Wi-Fi)

The **ThorBro** tab (the logo on the far left of the tab bar) shows the USB connection, the last moves with Undo and your save backups:

![ThorBro tab: connection by USB, last moves and save backups](images/guide/thorbro-tab.png)

ThorBro tab → **Start receiving**. Enter the shown code in ThorBro on the PC (same Wi-Fi). Files land in Download and never replace existing ones. It stops when you press **Stop receiving** or close the app.

## Troubleshooting

| Problem | What to do |
|---|---|
| "All files access" is denied or the Files tab is empty | Press **Allow** in the banner, switch it on in Android's settings and come back. On some firmware the page is under Settings → Apps → Special access → All files access. |
| Android says "App not installed" or "signature mismatch" on an update | The installed app was signed with another key (for example a debug build). Uninstall it and install again. The stored stream profile is deleted by this, so send it again from the PC. Save backups in `ThorBro/SaveBackups` stay. |
| Moonlight does not start or cannot find the PC | Open Moonlight itself and pair first (PIN in Sunshine). Check that Moonlight is installed (setup assistant, step 3) and that the PC id in the profile is the one Moonlight shows. |
| "No PC" in the header | The Thor has no USB data connection to a computer. Use a data cable, and set the USB mode to File transfer. USB debugging must be on for ThorBro on the PC (ThorBro tab explains it). |
| The first start is slow or tab switches stutter | Run once on the PC after starting the app and waiting 20 seconds: `adb shell cmd package compile -m speed-profile -f dev.catzeyea.thorbro`. |
| Animations feel off or you do not want them | Menu → Setup → **Animations** off. Android's "Remove animations" switches them off as well. |
| A save is not listed | The emulator must be installed and have started the game once. For melonDS and Azahar use **Choose folder** in the console's options. |
| A console shows a warning about BIOS, firmware or keys | Install them in the emulator (ThorBro only says what is missing and where it goes; it never downloads them). |
| Something else is wrong | **ThorBro tab → Copy debug info**, then attach the text to an [issue](https://github.com/catzeyea/ThorBroAndroid/issues). It has no file names or personal data. |

## About the pictures

All screenshots were taken on an AYN Thor with ThorBro 0.2.0 (December 2026), with the Android status bar cut off.
