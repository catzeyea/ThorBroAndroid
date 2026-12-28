# Usage

Installing, first steps and ThorBro's own controls are in the [README](../README.md).

ThorBro does not stream anything itself. Sunshine on the PC captures the game, Moonlight on the Thor plays it, and Tailscale (optional) connects the two across networks. This app stores the stream profile from the PC and starts Moonlight with the right PC and game.

## Start

ThorBro's mood and the Thor's health: battery ("charging" only when Android reports it), internal storage, SD card, CPU load and CPU temperature. Without an SD card, RAM is shown too. Values that can't be read are left out.

The header shows **PC connected** while the Thor has a USB data connection to a computer, **No PC** without one, and **PC unknown** if that can't be read. ThorBro sleeps while no PC is connected.

## Files

On the left: storages, pinned folders and the Trash. On the right: the open folder, folders first, then files, each sorted by name, date or size. Hidden files (names starting with a dot) are not shown. The tab opens in the default scan folder, which is Download until you set another one.

- The options bar on the right has **Up**, the sort button (each press goes on: **Name A–Z**, **Name Z–A**, **Newest**, **Oldest**, **Largest**, **Smallest**; it shows the current order, which is remembered; equal dates or sizes go by name, and by size the folders stay in name order), **List / Grid**, **Search** (filters the open folder by name) and **Actions**. D-pad Right in the list (in the grid: from the last column) goes there, Up and Down move between its buttons, A presses one, and Left or B goes back to the row you were on. In the Trash it holds **Empty trash**.
- Pictures (PNG, JPG, WebP, GIF, BMP) get thumbnails. There are no video thumbnails.
- **A** opens a folder, or a file in the app Android picks for it. The app does not install APK files.

### Actions (Select)

The menu acts on the marked items, or else the focused one: **Copy**, **Cut**, **Rename** (one item), **Move to Trash**, **Paste**, **New folder**, **Properties**, **Mark all / Mark none**, **Scan** a folder, **Pin / Unpin** and **Set as default scan folder**. Some entries only appear when they apply.

- **Paste** checks free space (and the file size limit of FAT32 cards) first. A name that is taken gets a number, like `name (2).txt`. Right after pasting, **Undo** moves cut items back, or moves new copies to the Trash. Between storages, files are copied, checked, and only then deleted at the source.
- **Pins** follow items you rename or move. Moving a pinned folder to the Trash unpins it; if it was the default scan folder, that becomes Download again.
- **Warned about** (nothing is blocked, you confirm first) when cut, renamed, trashed or pasted into: `Android/` and `ThorBro/` with everything in them, the `ROMs` folder and everything directly in it. The warning says what can go wrong. Only a storage root itself can't be moved.
- **Azahar's user folder** in `ROMs/n3ds` (also `3ds` or `nintendo3ds`), or in a folder directly inside it, is detected by its `nand` and `sdmc` folders. `config`, `nand`, `sdmc`, `sysdata`, `shaders`, `log`, `gpu_drivers`, `dump` and `states` get the same warning (for example when moving game saves in or out). `load` and `cheats` and what is inside them need none. If the user folder is a folder of its own, all of it warns apart from the inside of its `load` and `cheats`. None of these folders is scanned. Games next to them are not affected.

### Trash

Each storage has its own Trash in `ThorBro/trash`. **Move to Trash** asks first and never copies between storages. **Restore** puts an item back where it came from; if that place can't be used, open a folder on the same storage and choose **Restore here** in the actions menu. **Empty trash** asks first and deletes the listed items for good.

## Scan this folder

Scan sorts the files of one folder into your main ES-DE library: the `ROMs` folder (at the top of a storage) with the most entries in its system folders. A card explains this before each scan until you choose "Don't show this again". A preview then shows games, updates and DLC with their target. Every file that can move can be switched on or off, and nothing moves before you confirm.

### What is looked at

- Files in the folder and in the folders directly in it; deeper folders are not entered (Review). Hidden files and folders are ignored, and so are `Android`, `ThorBro`, the game library itself and folders with more than 100 entries.
- A sub folder whose files (two or more) all go to the same place with a sure guess moves as a whole and keeps its name, for example a game with several discs. Otherwise its files are listed one by one, with the folder named after the reason. A whole folder only moves within one storage; to another storage its files are listed one by one.
- Unfinished downloads (`.part`, `.crdownload` and similar, or files that are still growing) are skipped.
- Apps (APK, `.jar`, `.jad`), saves, cheats, firmware and data or text files (`.json`, `.xml`, `.txt`, `.cfg`, `.ini`) are not sorted. Saves, cheats and firmware are recognized by extension or by words in the name.
- Mods and patches (`.pchtxt`, `.ips`, `.bps`, `.ups`, `.ppf`) are listed as **Mods & patches** and are not moved.
- These stay in Review with their own reason: PCSX2 cheats or patches (`.pnach`), PS1 LibCrypt data (`.sbi`, belongs next to its image), Wii images from the Wii U eShop (`.nfs`, several parts plus a key) and 3DS install files (`.cia`, installed in the emulator).
- `.zip` and `.7z` archives are looked into (the largest file inside decides). If the target system can't read the archive packed, the preview says "will be unpacked": the archive is unpacked into the target folder (an archive with one file: that file; otherwise a folder named like the archive), SD-card safe names, nothing overwritten, free space checked first. The archive stays unless you switch on **Delete archive after extract** in the preview (it then goes to the Trash). Undo moves the unpacked files to the Trash. `.rar` is not opened and stays.

### How a target is chosen

The rules follow the PC app, in this order:

1. **Switch title ID** in the name (16 hex digits from `0100000000010000` to `01FFFFFFFFFFFFFF` in `[…]`, `(…)` or `_…_`): ending `000` is a game, `800` an update, anything else DLC. Updates and DLC go to `switch/update`. A file tagged `[BASE]` counts as the game.
   A Switch file (`.nsp`, `.xci`, `.nsz`, `.xcz` or a Switch file header) **without** a title ID is asked: the preview shows one question per game (files whose name before the first `[` or `(` is the same, ignoring case) with **Game**, **Update**, **DLC** and **Don't know**. A game goes to `switch`, an update or DLC to `switch/update`; **Don't know** (the start) leaves the files where they are. Nothing moves before you confirm.
2. **File header:** recognizes some Switch, 3DS, GameCube, Wii, PSP and PlayStation files.
3. **Extension**, as listed in each system folder's `systeminfo.txt`, or else known from the folder name. A `.cso` is PS2 or PSP, so it is offered as unsure.

For a `.zip`, the largest file inside decides. The zip moves as it is only if the target system reads zips and it is not a Switch update or DLC; otherwise it stays.

- Sure guesses start switched on. An unsure guess (several systems fit) gets its best target but starts switched off. If too many systems fit and none stands out, the file stays.
- Program files (`.exe`, `.bat`, `.com`, `.sh`, `.desktop`, `.lnk`) sorted by extension always start switched off.
- Pictures, music, videos and documents are never sorted by extension alone. PICO-8 carts named `*.p8.png` are the exception.
- Files already in the right folder are listed as "Already in place".
- When updates or DLC are listed, the preview says how Eden finds them: add `ROMs/switch` as a game folder with Deep scan, or `switch/update` as an External Content Folder (Settings → Manage Game Folders → +).

### Moving

Nothing is overwritten. Within a storage a file is moved; to another storage it is copied, checked, and only then deleted. Names are made safe for the SD card (`:` becomes ` -`). **B** stops a running move. Every move is written to `ThorBro/logs/moves-<time>.jsonl`, and **Undo** on the result screen puts the files back. Later, the **ThorBro** tab can undo the newest scan or cut that is not undone yet (asks first).

## Saves

Saves grouped by emulator, each group showing "x of y backed up". Only installed emulators appear.

- **Switch:** Eden, Eden Duo, Citron, Sudachi, yuzu and Peanuts. For the yuzu-based ones, only the current user's saves are listed; if the user can't be determined, all are shown with a note.
- **PS Vita:** Vita3K, the saves of user `00`.
- **Nintendo DS:** melonDS. A save is the `.sav` file next to the ROM in your library's `nds` folder (SD card first, then internal storage), or in `Android/data/me.magnum.melonds/files/saves`. **Choose folder** at the melonDS section adds another folder to look in (the known ones stay): **A** opens a folder, **X** uses it, **B** goes up and closes at the top. ThorBro only reads that folder and checks it from then on. If none of the folders exists, the section says "save location not found".
- **3DS:** Azahar. Its user folder is your library's 3DS folder (on the Thor `ROMs/n3ds`, with `nand` and `sdmc` in it), or a folder directly in there. A save is a game's `data` folder in `sdmc/Nintendo 3DS/<id>/<id>/title/00040000/<game>`. The game's extra data (extdata, e.g. photos or downloaded content, in `sdmc/Nintendo 3DS/<id>/<id>/extdata/00000000/<game's unique ID>`) is backed up and restored with it when it exists; a backup without extdata leaves the current extdata as it is. Installed games are not backed up. **Choose folder** works as for melonDS: pick Azahar's user folder.
- **Wii:** Dolphin, the saves in `Android/data/org.dolphinemu.dolphinemu/files/Wii/title` (disc games and WiiWare / Virtual Console). GameCube memory cards are not supported yet.
- **PS2:** AetherSX2 / NetherSX2. Each memory card in `Android/data/xyz.aethersx2.android/files/memcards` (`Mcd001.ps2`, `Mcd002.ps2`, every `.ps2` file there) is one tile, named "PS2 Memory Card 1", "PS2 Memory Card 2" (other cards by their file name). Cards in their slots come first by number, then other cards by name; the PS2 view counts cards, not games. A card holds the saves of all games on it, so it is backed up and restored as a whole: a restore replaces every game's save on that card. ThorBro reads the card to show how many games are on it; it never writes into a card. A card that was never formatted shows "empty", a broken one "can't read this card": neither can be marked or backed up ("Back up now" is greyed out with the reason below it), but a backup can still be restored onto it. Save states and folder memory cards are not backed up.
- **Wii U:** Cemu. A save is a game's folder in `Android/data/info.cemu.cemu/files/mlc01/usr/save/00050000` (with `user` and `meta` in it), backed up and restored as a whole. Names come from Cemu's own game list (`title_list_cache.xml`, written once Cemu has scanned your games), otherwise the title ID is shown. An `mlc01` folder moved elsewhere in Cemu's settings is not read.

Covers come from the art the iiSU launcher keeps on your storage; without art a tile shows the game's initials, and a PS2 memory card shows a drawn card. Game names come from that art and your ROM file names (Switch: the title ID in the name, Vita: the ID in square brackets, DS: the ROM next to the save, up to the first bracket). For 3DS and Wii, ThorBro reads the ROM headers (`.3ds`, `.cci`, `.iso`, `.wbfs`, `.rvz`, `.wia`) in your library's folders once per app start; Wii saves without a ROM take the name from their save banner. Otherwise the ID is shown (for DS the save's file name without `.sav`, for Wii the game ID like `RK5P`).

- **A** on a game opens it, with its backups, newest first. A memory card also lists the games on it: title (or the save folder's name), serial and when it was last saved, in the Thor's time zone.
- **Back up now** copies the save to `ThorBro/SaveBackups/<game>/<time>`.
- **Restore selected** asks first, backs up the current save, then puts the chosen backup in place. Close the emulator before restoring. Close NetherSX2 completely (also in recent apps): while it runs, it keeps the card open and would go on writing into the old card. For a memory card the dialog first shows, game by game, what the restore changes: games newer on the card and games only on the card are lost, games only in the backup come back; unchanged games are counted in one line. If the backup's card can't be read, the dialog says so and the restore is still possible. Focus starts on Cancel.
- **Import save from archive or folder** adds a save from outside as a new backup of this game: choose a `.zip` / `.7z` or a folder from Downloads (or **Other folder**). A save folder needs at least one file (a wrapper folder named like the title ID, the game or `save` is ignored); a save that is one file (melonDS, memory card) needs exactly one file of the same type. The current save is not touched; restore the new backup with **Restore selected**, which backs up the current save first. ThorBro does not check that the content belongs to this game, so choose carefully.
- Peanuts restore writes the save and its second copy (`.work`) together. It is untested on a real device, so try it with a save you can lose; the current save is backed up first.

## Stream

Shows the PC from the stream profile. Step 1 opens Tailscale; skip it at home on the same Wi-Fi. Step 2, **Connect to PC**, starts the profile's `Desktop` entry in Moonlight, or opens Moonlight if there is none. Each game in the profile has its own button. **X** or a long press on a game (or on **Connect to PC**) asks the launcher to put it on the home screen; the shortcut starts that game in Moonlight with the PC of the stored profile, without opening ThorBro. Without a profile the tab points to Setup.

A rejected profile never replaces the saved one; the tab shows why it was rejected. Moonlight only streams while it is on screen.

## Game folders (menu)

For games folders that ES-DE did not make, and for a Thor without ES-DE. Same rules as "Import ES-DE info" and "Create game folders" in ThorBro on the PC.

- **ES-DE info:** lists the folders of your games folder. Consoles ThorBro knows that have no `systeminfo.txt` get one with **Write info files** (same layout as ES-DE writes). Existing files, unknown folders and your games stay as they are.
- **Create game folders:** ticks the common consoles; **A** ticks or unticks one. **Create** makes a folder with its `systeminfo.txt` for each ticked console that has none yet, in your games folder, or in `ROMs` on the storage you pick when there is no games folder. Scan then sorts into it.

## Controller buttons (menu)

Gives a button of a game controller (the Thor's own controls or a connected one) another job in every app, for example the Switch controller's capture button as **Back**. Open it with **Y → Controller buttons**.

### Switch it on

Android only lets an accessibility service catch buttons in other apps, so you switch that on once:

1. Press **Open Accessibility settings**.
2. Turn on **ThorBro controller buttons** and confirm Android's question.
3. Go back to ThorBro. If the screen still says "Remapping is off.", press **Check again**.

If Android says the setting is restricted (it can do that for apps installed from an APK file), open ThorBro's app info in Android's settings, choose **Allow restricted settings** in its ⋮ menu, and try again.

The service only sees button presses, never what is on the screen. Without it you can already set up mappings, but they do nothing.

### Add or change a mapping

1. Under **Mappings for**, choose **Every controller** or one of the connected controllers. **Check again** also reloads this list.
2. Press **Add mapping: press a button**, then the controller button. The next press counts, whatever the button.
3. Choose what it does.

The mapping belongs to what you chose in step 1, even if you press the button on another controller. It is saved at once. If a button is mapped both for every controller and for one, the mapping for that one controller wins. The list shows only the mappings of the current choice. To change one, press **A** on it and choose another action.

### Actions

**Nothing (button is switched off)**, **Back**, **Home**, **Recent apps**, **Notifications**, **Quick settings**, **Take screenshot**, **Power menu** and **Lock screen**.

### Limits

- A button can't be turned into another button (e.g. A into B) in other apps or games. That needs root, adb or Shizuku, which ThorBro does not use.
- Only game controllers are remapped, not keyboards. Whether a button can be mapped depends on the controller: if **Add mapping** doesn't react to it, it can't.
- While ThorBro has the focus, the D-pad (and its center), **A**, **B** and **Y** keep their normal function, so you can always remove a mapping with the controller. In other apps their mappings apply, also while ThorBro is visible on the other screen without the focus.

### Remove a mapping

Choose its **Mappings for** entry and press the **Remove …** button below the mapping. A mapping for one controller is only listed while that controller is connected (press **Check again** after connecting it). To stop all remapping at once, turn **ThorBro controller buttons** off in Android's Accessibility settings; your mappings stay saved.

## ThorBro

The Thor's side of ThorBro on the PC:

- **Connection:** whether a PC is connected by USB, whether USB debugging and wireless debugging are on, and the PC of the stream profile. With USB debugging off, a card explains how to switch it on and opens Developer options.
- **Last moves:** the last four scans and pastes from `ThorBro/logs`. **Undo newest** puts back the files of the newest scan or cut that is not undone yet, after asking (**B** cancels the question). Nothing is overwritten; a file whose old place is taken stays. Copies are only undone in Files right after pasting.
- **Save backups:** how many games have backups, how many there are, and the newest.
- **Setup backup:** **Back up or restore setup** opens a list of the ES-DE folders (gamelists and favorites, collections, settings, custom systems; ticked) and the settings folders of installed emulators (not ticked) that exist on this Thor. **Back up** writes one zip to `ThorBro/SetupBackups` in the same format as the PC app, so each app can restore the other's backups. Restoring a zip shows first, per folder, how many files are new, changed or look the same; it then saves the current state of exactly those folders as another zip and merges: files from the zip replace files with the same name, files only on the Thor stay, nothing is deleted. Saves, covers and videos are not part of it.
- **Updates:** the installed version (also under **About** in the menu). The app checks only when you press a button, never in the background.
  - **Release** (default) or **Nightly** picks the channel; the chosen one has a ✓. **Nightly** is the newest build before it is released and can have bugs.
  - **Check for update** asks GitHub. If there is a newer version, **Update now** downloads the APK from ThorBro's own GitHub releases and opens Android's installer, which asks you to confirm. Settings, profile and save backups stay.
  - The first time, allow ThorBro to install unknown apps in the settings page that opens, then come back and press **Update now** again.
  - **Latest release** opens the release page in the browser. ThorBro on the PC also tells you when a new version is out.

## Picking files for other apps

When an app asks for a file the "get content" way (Android's `ACTION_GET_CONTENT`), ThorBro is offered as a place to pick from. Tap **ThorBro** there and it opens in the folder it guesses for that app:

1. For an emulator ThorBro knows from the Saves tab (Eden, Eden Duo, Citron, Sudachi, yuzu, Peanuts, Vita3K, melonDS, Azahar, Dolphin), the library folder of its system, e.g. `ROMs/switch` for Eden. If you picked from a sub folder of it last time (like `ROMs/switch/Updates`), it opens there.
2. For any other app, the folder you last picked from for it, else Download.

The header says why it opened there. **A** opens a folder or picks a file, **B** goes up (and cancels on the first page), **Select** shows the places: the guessed system's folder, every game library, Download and the storages. If the app allows several files, **A** marks files and **X** hands over the marked ones. The app gets read access to the picked file only; nothing is moved or changed.

Apps that use Android's own picker (`ACTION_OPEN_DOCUMENT`, or `ACTION_OPEN_DOCUMENT_TREE` for a whole folder) can't be redirected to ThorBro: Android always opens its own picker for them and never offers another app. There ThorBro adds **ThorBro · Game library** on the left for each storage with a `ROMs` folder, so the libraries are one tap away. It is read-only: apps can open files and folders but not change, rename or delete anything through it.

Eden and Eden Duo are such apps: they pick files and folders only through Android's picker, so the ThorBro picker above never appears there. To give Eden a game folder from ThorBro:

1. In Eden press **Folder** (or **Settings → Manage game folders → +**).
2. Open the menu (☰) on the left and choose **ThorBro · Game library** with the storage that holds your games (**Internal storage** or **SD card**).
3. Open the system folder, e.g. `switch`, and press **Use this folder**, then **Allow**.

Eden shows the folder as `/tree//storage/…/ROMs/switch` and lists the games in it. Picking the same folder through Android's own storage entry works just as well; the ThorBro entry only saves the walk through the storage.

## Menu (Y)

- **Settings:** **Theme** (Forest, Cherry, High contrast, Custom colors and more), **Density**, tabs and Start cards to show, **Files: tile size**, and **Emulators** (open an installed emulator, or its download page if missing; nothing is installed for you).
- **Settings → Notifications:** **Notify about new downloads** (off by default). Once an hour Android runs a short check of the file names in your default scan folder; if new game files or archives arrived (finished, not hidden, an extension one of your game folders knows), one notification "3 new games in Download. Sort them now?" opens the scan preview. Nothing is moved by itself, and there is no service that stays running. It needs All files access and the notification permission. If Android blocks ThorBro's notifications, the switched-on row reads **blocked**; allow them in Android Settings → Apps → ThorBro → Notifications.
- **Setup:** four steps to connect the PC, and **Animations** on or off (buttons and cards lifting on focus and sinking on A, thumbnail fade-in, menus popping in, smooth scrolling). Android's "Remove animations" turns them off as well.
- **About:** app version, whether Moonlight and Tailscale are installed (with download links), profile details and the font license.
- **How it works:** a short card per tab.
