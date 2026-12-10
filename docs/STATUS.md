# Status

A snapshot, checked on 2026-11-29 against the code of commit `e5e2271`.

How it was checked: reading the code, running the unit tests and debug lint on a PC, and reading (not changing) data on an AYN Thor with the release build installed. The app was not operated on the device for this check, and the installed build was not compared with that commit.

- **Confirmed:** shown by the evidence in the notes.
- **Not checked:** could not be verified this way.

The step-by-step list for checking the rows below on a Thor is [DEVICE-TESTS.md](DEVICE-TESTS.md).

## Tests and lint

- Unit tests (`:android:testDebugUnitTest`): all passed.
- Debug lint (`:android:lintDebug`): **fails** with 3 errors, all `RestrictedApi` on the `dispatchKeyEvent` override and its call in `MainActivity`. It also reports 10 warnings and 6 hints. Whether the errors matter at run time has not been examined. Later these were found to be a false positive (`androidx.core.app.ComponentActivity` marks its `dispatchKeyEvent` override `@RestrictTo`, the method itself is public `Activity` API) and are suppressed with a comment; lint has not been re-run since.

## Device behaviour

| Topic | Status | Notes |
|---|---|---|
| Files: copy and cut with paste on the Thor, also between internal storage and SD card | Confirmed | Move logs on the Thor, dated the day of this check and older than the current install, record these on test folders. |
| Files: Undo after a cut was run on the Thor | Confirmed | Recorded in the same logs. |
| Files: Undo put everything back | Not checked | The resulting files were not checked. |
| Scan this folder: moving and Undo on the Thor | Not checked | No log of a scan move was found on the Thor. The logic has unit tests. |
| A save restore was started on the Thor | Confirmed | A "before restore" backup from Eden Duo is on the Thor. |
| The restore completed and the emulator reads the restored save | Not checked | |
| "All files access" is allowed on the Thor | Confirmed | Android reports it as allowed. |
| Granting "All files access" through the app's **Allow** button | Not checked | |
| Profile handoff from ThorBro (`adb install`, `am start` with `profile_b64`) | Not checked | End to end. Profile parsing has unit tests. |
| Starting Moonlight with a real pairing | Not checked | Includes a PC id with upper-case letters. The app passes the id on unchanged. |
| **Connect to PC** lands on the desktop in Moonlight | Not checked | The app starts the profile's `Desktop` entry, so it depends on Sunshine having that app. |
| Stick input | Not checked | The app has no stick handling of its own; it relies on Android's focus movement. |
| Layout on the Thor | Not checked | |
| Other screen sizes, large font settings, touch-only use | Not checked | The layout scales with the window size, and touch actions exist in the code. |
| Launcher icon, including the monochrome layer, in iiSU and other launchers | Not checked | The icon files, including a monochrome layer, are in the app. |
| Which physical buttons send X, Y, Select and Start | Not checked | The app reacts to Android's key codes for these buttons. May depend on the Thor's controller-style setting. |
| 120 Hz | Not checked | |

## Not implemented

All confirmed in the code.

- No automatic download or install of Moonlight or Tailscale (links only).
- No scan of the PC game library and no shortcuts. The game list comes from the stream profile.
- Scan sorts Switch updates and DLC into the Update / DLC folders set in the Settings tab and a `.pchtxt` patch into the Mods folder (off at first); it has no rules for saves, cheats, apps or firmware (they stay in Review), does not look into `.7z`, `.rar` or folders deeper than one level, and does not extract archives.
- No GameCube memory card saves (Dolphin). 3DS extra data (extdata) is backed up only for games whose extdata ID is their unique ID (most games); games that use another ID (some share one) get the save only.
- PS2 (AetherSX2 / NetherSX2): only whole memory cards are backed up and restored; the games on a card are only shown, never written. No save states, no folder memory cards. A restore with an emulator still running is only noticed (a warning, never a block) when the user allowed usage access. Backup and restore of a card, and the per-game restore dialog, have not been tried on the Thor yet. Games on a card are matched by their save folder and compared by the card's save time; a game saved twice within the same second would count as unchanged.
- No restore for Peanuts saves: Peanuts keeps a second copy of each save (`.work`), and writing a save back has not been tested.
- No save sync with the PC and no save import.
- No update check in the app (the `INTERNET` permission is only used by Receive from PC). ThorBro on the PC shows the update hint; the app shows its version and links to the release page.
