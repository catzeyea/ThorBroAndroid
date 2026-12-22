# Status

A snapshot, last updated on 2026-12-16 against commit `447500f` (versionName 0.2.0).

How it was checked: on 2026-11-29 (commit `e5e2271`) by reading the code, running the unit tests and debug lint, and reading data on an AYN Thor. On 2026-12-16 the unit tests and lint were run again, and a release-signed build of `447500f` was installed on the Thor and operated by adb (key events, taps, screenshots, file checks with `ls` and `md5sum`) through [DEVICE-TESTS.md](DEVICE-TESTS.md). Only test folders were changed. Feel, a real PC, and real saves were not tested.

- **Confirmed:** shown by the evidence in the notes.
- **Not checked:** could not be verified this way.

The step-by-step list for checking the rows below on a Thor is [DEVICE-TESTS.md](DEVICE-TESTS.md).

## Tests and lint

- Unit tests (`:android:testDebugUnitTest`): 600 tests, all passed (2026-12-16).
- Debug lint (`:android:lintDebug`): passes with 0 errors, 50 warnings, and 8 hints (2026-12-16). The 3 `RestrictedApi` errors from 2026-11-29 (a false positive on the `dispatchKeyEvent` override in `MainActivity`, suppressed with a comment) no longer appear. Most warnings are `UseKtx` (23), `NewerVersionAvailable` (7), `UsableSpace` (5), and `SdCardPath` (4). All 8 hints are `AutoboxingStateCreation`.

## Device behaviour

| Topic | Status | Notes |
|---|---|---|
| Files: copy and cut with paste on the Thor, also between internal storage and SD card | Confirmed | Move logs on the Thor, dated the day of this check and older than the current install, record these on test folders. |
| Files: Undo after a cut was run on the Thor | Confirmed | Recorded in the same logs. |
| Files: Undo put everything back | Confirmed | 2026-12-16: after a cut from internal storage to the SD card, Undo brought the file back with the same md5 and mtime, and the SD card was empty again. |
| Scan this folder: moving and Undo on the Thor | Confirmed | 2026-12-16: a test `.nds` file was moved to the SD card's `ROMs/nds`. **Undo newest** on the ThorBro tab put it back, and `ROMs/nds` matched the listing from before. Multi-disc folders are not confirmed (test discs showed as "Unsure"). |
| A save restore was started on the Thor | Confirmed | A "before restore" backup from Eden Duo is on the Thor. |
| The restore completed and the emulator reads the restored save | Not checked | |
| "All files access" is allowed on the Thor | Confirmed | Android reports it as allowed. |
| Granting "All files access" through the app's **Allow** button | Confirmed | 2026-12-16: the access was taken away by adb, **Allow** in the Saves banner opened Android's page for ThorBro, it was switched on, and after coming back the banner was gone. |
| Profile handoff from ThorBro (`adb install`, `am start` with `profile_b64`) | Not checked | End to end. Profile parsing has unit tests. |
| Starting Moonlight with a real pairing | Not checked | Includes a PC id with upper-case letters. The app passes the id on unchanged. |
| **Connect to PC** lands on the desktop in Moonlight | Not checked | The app starts the profile's `Desktop` entry, so it depends on Sunshine having that app. |
| Stick input | Not checked | The app has no stick handling of its own; it relies on Android's focus movement. |
| Layout on the Thor | Confirmed | 2026-12-16: every tab at the default font. One flaw: while the access banner is shown, the Saves console cards are clipped (fixed in #118, not re-tested on the Thor). |
| Other screen sizes, large font settings, touch-only use | Not checked | 2026-12-16: at font scale 1.3 the Saves console cards cut emulator names and hide the "x of y backed up" line, while the other tabs were fine (fixed in #118, not re-tested on the Thor). Storage, pins, **Allow**, Actions, and the logo work by touch, but not every action was tried. The bottom screen has not been tried. |
| Launcher icon, including the monochrome layer, in iiSU and other launchers | Not checked | The icon files, including a monochrome layer, are in the app. |
| Which physical buttons send X, Y, Select and Start | Not checked | The app reacts to Android's key codes for these buttons. May depend on the Thor's controller-style setting. |
| 120 Hz | Not checked | |

## Not implemented

All confirmed in the code.

- No automatic download or install of Moonlight or Tailscale (links only).
- No scan of the PC game library and no shortcuts. The game list comes from the stream profile.
- Scan sorts Switch updates and DLC into the Update / DLC folders set in the Settings tab and a `.pchtxt` patch into the Mods folder (off at first); it has no rules for saves, cheats, apps or firmware (they stay in Review), does not look into `.rar` or folders deeper than one level. It unpacks `.zip` and `.7z` archives.
- No GameCube memory card saves (Dolphin). 3DS extra data (extdata) is backed up only for games whose extdata ID is their unique ID (most games); games that use another ID (some share one) get the save only.
- PS2 (AetherSX2 / NetherSX2): only whole memory cards are backed up and restored; the games on a card are only shown, never written. No save states, no folder memory cards. A restore with an emulator still running is only noticed (a warning, never a block) when the user allowed usage access. Backup and restore of a card, and the per-game restore dialog, have not been tried on the Thor yet. Games on a card are matched by their save folder and compared by the card's save time; a game saved twice within the same second would count as unchanged.
- Peanuts restore writes the save and its second copy (`.work`) together; not yet tested on the Thor (see docs/DEVICE-TESTS.md 4.3).
- No save sync with the PC.
- No update check in the app (the `INTERNET` permission is only used by Receive from PC). ThorBro on the PC shows the update hint; the app shows its version and links to the release page.
