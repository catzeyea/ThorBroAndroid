# Device test checklist (AYN Thor)

Everything that unit tests and CI cannot prove. Install the debug APK from the latest green CI run (GitHub → Actions → Build → Artifacts → `thorbro-debug-apk`), then go through the table and mark **pass / fail** in the last column. After a full run, update [STATUS.md](STATUS.md) (move confirmed rows to "Confirmed") and open an issue for each fail. Use "Copy debug info" (ThorBro tab) and attach the text to the issue.

Legend: ☐ not run · ✅ pass · ❌ fail.

## 0. Install and first start

| # | Action | Expected | Result |
|---|---|---|---|
| 0.1 | Install the APK over the old build (`adb install -r` or the file manager) | Installs without "signature mismatch" (release builds only; debug uses another key and needs the old one uninstalled) | ☐ |
| 0.2 | Start the app | Start tab shows battery, storage, CPU; no crash | ☐ |
| 0.3 | Open the Menu (Y), choose **Allow all files access** | Android settings page opens; after allowing and coming back the banner is gone | ☐ |
| 0.4 | Launcher icon in iiSU / default launcher | Themed (monochrome) icon looks right | ☐ |
| 0.5 | Settings tab → **Notify about new downloads** on (allow notifications), then download a game file into the default scan folder and wait up to an hour (or run `adb shell cmd jobscheduler run -f dev.catzeyea.thorbro 5300`) | One notification "N new games in Download. Sort them now?"; tapping it opens the scan preview | ☐ |
| 0.6 | Same with the switch off, or without All files access | No notification | ☐ |

## 1. Controls and layout

| # | Action | Expected | Result |
|---|---|---|---|
| 1.1 | L1 / R1 | Switches tabs, focus ring appears on the first element in the same frame | ☐ |
| 1.2 | D-pad and left stick in every tab | Focus moves like the D-pad, nothing gets stuck | ☐ |
| 1.3 | X, Y, Select, Start in Files and Saves | Hint bar matches what the buttons do | ☐ |
| 1.4 | Large font size (Android settings) | Text still readable, nothing cut off | ☐ |
| 1.5 | Touch only (no buttons) | All actions reachable | ☐ |
| 1.6 | 120 Hz | Animations smooth, no stutter when scrolling | ☐ |

## 2. Animations

| # | Action | Expected | Result |
|---|---|---|---|
| 2.1 | Move focus over cards, tabs, covers | Focus lifts a little, ring is immediate | ☐ |
| 2.2 | Open a console in Saves and press B | Grows into place and shrinks back | ☐ |
| 2.3 | Hold D-pad in a long list | Scrolls with room to the edge, no lag | ☐ |
| 2.4 | Menu → Setup → turn **Animations** off | All motion stops, focus still correct | ☐ |
| 2.5 | Android developer option "Animator duration scale" = off | Same as 2.4 without touching the app switch | ☐ |
| 2.6 | Turn both back on | Motion returns without restarting | ☐ |

## 3. Files

| # | Action | Expected | Result |
|---|---|---|---|
| 3.1 | Open internal storage and the SD card | Folders first, sorted by name | ☐ |
| 3.2 | Grid view in a folder with pictures | Thumbnails load, no crash | ☐ |
| 3.3 | Copy a file within a storage, paste | Copy exists, name gets `(2)` if taken | ☐ |
| 3.4 | Cut a file, paste to the other storage, check the source | Copied, checked, then removed at the source | ☐ |
| 3.5 | **Undo** right after 3.4 | File is back at the source, nothing overwritten | ☐ |
| 3.6 | Rename, then rename a folder inside `ROMs` | Warning appears and says what can break; rename works after confirming | ☐ |
| 3.7 | Move to Trash, then Restore | Item returns to its old place | ☐ |
| 3.8 | Empty trash | Asks first, items are gone | ☐ |
| 3.9 | Search in a folder | Filters by name | ☐ |
| 3.10 | **Scan** a Download folder with a few ROMs, an update and DLC | Preview shows targets; nothing moves before confirm | ☐ |
| 3.11 | Confirm the scan, then **Undo** in the ThorBro tab | Files are back where they were | ☐ |
| 3.12 | Scan with a folder of several discs | Moves as one folder when sure | ☐ |
| 3.13 | Open a file with A | Opens in the app Android picks | ☐ |

## 4. Saves (per emulator)

For each emulator: back up one save, check the folder `ThorBro/SaveBackups/<game>/<time>/`, change the save in the game, restore, start the game and check it loaded the restored save.

| # | Emulator | Backup | Restore | Game reads it | Result |
|---|---|---|---|---|---|
| 4.1 | Eden / Eden Duo | ☐ | ☐ | ☐ | ☐ |
| 4.2 | Citron / Sudachi / yuzu (if installed) | ☐ | ☐ | ☐ | ☐ |
| 4.3 | Peanuts (backup + restore of save and `.work`; use a throwaway save) | ☐ | – | – | ☐ |
| 4.4 | Vita3K | ☐ | ☐ | ☐ | ☐ |
| 4.5 | melonDS | ☐ | ☐ | ☐ | ☐ |
| 4.6 | Azahar (save and extdata) | ☐ | ☐ | ☐ | ☐ |
| 4.7 | Dolphin (Wii) | ☐ | ☐ | ☐ | ☐ |
| 4.8 | NetherSX2 memory card (restore dialog shows the per-game changes) | ☐ | ☐ | ☐ | ☐ |
| 4.9 | Cemu (Wii U) | ☐ | ☐ | ☐ | ☐ |

Extra checks:

| # | Action | Expected | Result |
|---|---|---|---|
| 4.10 | Saves tab, console cards, press **X** | "Back up everything" runs, one summary message | ☐ |
| 4.11 | Remove `prod.keys` or the BIOS on a test install | Warning line appears under the console title | ☐ |
| 4.12 | Restore while the emulator is still running | Dialog tells you to close it first | ☐ |

## 5. Stream

| # | Action | Expected | Result |
|---|---|---|---|
| 5.1 | Send a stream profile from ThorBro on the PC (`adb install` / `am start` with `profile_b64`) | Profile appears in the Stream tab, message says it was imported | ☐ |
| 5.2 | Moonlight with a real Sunshine pairing, PC id with capital letters | Starts the right PC | ☐ |
| 5.3 | **Connect to PC** | Lands on the desktop in Moonlight | ☐ |
| 5.4 | X on a game, pin to home screen | Shortcut appears and launches the game | ☐ |

## 6. ThorBro tab

| # | Action | Expected | Result |
|---|---|---|---|
| 6.1 | Plug in the PC cable | Mood changes, header shows **PC connected** | ☐ |
| 6.2 | USB debugging off | Card explains how to switch it on | ☐ |
| 6.3 | "Last moves" after a paste and a scan | Both listed, newest can be undone | ☐ |
| 6.4 | **Copy debug info** | Message appears, text pastes elsewhere, `ThorBro/debug-info.txt` exists | ☐ |
| 6.5 | Updates card | Shows the version and links to the release page | ☐ |
| 6.6 | **Back up or restore setup** → leave ES-DE ticked, **Back up** | `ThorBro/SetupBackups/ThorBro-setup-<date>.zip` exists; it contains `manifest.json` and the ES-DE folders | ☐ |
| 6.7 | Change a gamelist/favorite in ES-DE, then restore that zip (preview shows "changed") | The change is undone, a `ThorBro-setup-before-restore-…zip` holds the state before | ☐ |
| 6.8 | Restore a setup zip made by the PC app (and the other way round) | Preview lists the same folders, restore works both ways | ☐ |

## 7. File picker for other apps

Eden and Eden Duo don't ask with GET_CONTENT (checked on 2026-12-12: files with `OPEN_DOCUMENT`, folders with `OPEN_DOCUMENT_TREE`), so the ThorBro picker never appears there. 7.1 and 7.2 need an app that asks with GET_CONTENT.

| # | Action | Expected | Result |
|---|---|---|---|
| 7.1 | In an app that asks with GET_CONTENT, choose a file and pick ThorBro | Opens in the guessed folder, A returns the file | ☐ |
| 7.2 | Pick several files (if the app allows) | All are returned | ☐ |
| 7.3 | Folder pick (document tree), e.g. Eden → **Folder** | **ThorBro · Game library** appears on the left in Android's picker, once per storage with a `ROMs` folder | ✅ 2026-12-12 |
| 7.4 | There open `switch`, **Use this folder**, **Allow** | Eden adds `/tree//storage/…/ROMs/switch` and lists the games in it | ✅ 2026-12-12 |
| 7.5 | In Eden choose a file (e.g. **Install game content**) | Android's picker opens directly, ThorBro is not offered (expected, see above) | ✅ 2026-12-12 |

## 8. Both Thor screens

The Thor has a second (bottom) screen. `MainActivity` is resizable and handles size, density and keyboard changes itself, so moving it between the screens or resizing it should not restart the app. None of this has been tried on the device.

| # | Action | Expected | Result |
|---|---|---|---|
| 8.1 | Start ThorBro on the top screen, then move it to the bottom screen (task switcher / drag, depending on the Thor's launcher) | The app keeps its tab, folder and scroll position; no restart, no crash | ☐ |
| 8.2 | Start ThorBro directly on the bottom screen | Layout fits the smaller, differently shaped window; nothing is cut off, hint bar visible | ☐ |
| 8.3 | Use every tab by touch only on the bottom screen | All actions reachable, touch targets large enough | ☐ |
| 8.4 | Run a game on the top screen, use ThorBro on the bottom screen | ThorBro works normally; the game keeps running and keeps its input | ☐ |
| 8.5 | With a controller connected, move ThorBro between the screens | The focus ring stays on the same element (or the first one) and the D-pad still works | ☐ |
| 8.6 | Resize the window (split view / freeform if the launcher offers it) | Layout re-flows live; no state is lost | ☐ |
| 8.7 | Open a dialog (e.g. a restore dialog), then change the display | The dialog stays open and usable | ☐ |
| 8.8 | Open ThorBro as a file picker (section 7) on the bottom screen | The picker layout fits and returns the file | ☐ |

## 9. Themes, layout options, previews and Saves cards

New since the first version of this list (#88–#92, header logo). Not yet tried on the device.

| # | Action | Expected | Result |
|---|---|---|---|
| 9.1 | Settings → Theme: switch through Cherry, High contrast and Custom colors | Every screen re-colors at once; text stays readable, focus ring visible in each | ☐ |
| 9.2 | Custom colors: change a color, restart the app | The chosen colors are still applied | ☐ |
| 9.3 | Settings → Layout: change density, hide a tab, hide a Start card | The change shows immediately; hidden tab/card is gone, the rest is reachable by D-pad | ☐ |
| 9.4 | Settings → Layout: change the Files tile size | Grid tiles resize; focus and scrolling still work | ☐ |
| 9.5 | Settings → Files: choose when grid tiles show their name (always / on focus / never) | Tiles follow the choice | ☐ |
| 9.6 | Files: open a picture, press Left/Right | Previews the next/previous picture in the folder; B closes | ☐ |
| 9.7 | Saves: look at the tiles | Emulator chip under the title; long button labels wrap instead of being cut off | ☐ |
| 9.8 | Header: look at the far left | The ThorBro tab is the logo; it opens the ThorBro tab by touch and by D-pad | ☐ |
