# Bauplan

## Was es ist
ThorBro for Android ist die Begleit-App auf dem AYN Thor. Sie zeigt den Zustand des Geräts, verwaltet Dateien, sortiert heruntergeladene Spiele in die ES-DE-Bibliothek, sichert Emulator-Spielstände und startet PC-Spiele über Moonlight. Das Gegenstück am PC ist ThorBro (Repo catzeyea/ThorBro, Rust + Tauri); beide Apps tauschen Stream-Profil, Save-Backups und Setup-Backup aus.

## Für wen
Für Besitzer eines AYN Thor, die ihre Spiele und Spielstände ohne Umwege auf dem Gerät selbst verwalten wollen, auch mit Controller statt Touch.

## Ansichten
### Start
ThorBros Stimmung (Maskottchen) und der Zustand des Thor: Akku, Speicher, CPU-Last, Temperatur.

### Files
Dateimanager für internen Speicher und SD-Karte, als Liste oder Raster mit Vorschaubildern. Antippen öffnet Ordner und Bilder, Langdruck markiert. Papierkorb, Pins, Suche. „Scan this folder“ sortiert Downloads in die Bibliothek (erst Vorschau, danach Undo). .zip und .7z lassen sich entpacken.

### Saves
Spielstände sichern und wiederherstellen, nach Konsole sortiert, jede Kachel mit ihrem Emulator. Antippen öffnet die Sicherungen eines Spiels, Wiederherstellen fragt vorher und sichert den aktuellen Stand. Import aus Archiv, Ordner oder loser Speicherdatei bzw. Memory Card.

### Stream
Startet den PC oder ein einzelnes PC-Spiel in Moonlight, mit dem Profil, das ThorBro vom PC schickt. Ein Spiel lässt sich auf den Startbildschirm legen.

### ThorBro
Verbindung zum PC: letzte Aktionen mit Undo, Save-Backups, Setup-Backup, „Receive from PC“ über WLAN, Version und Update.

### Einstellungen und Menü
Theme, Layout, Emulator-Übersicht, Download-Hinweise, Einrichtungsassistent beim ersten Start, „How it works“-Karte je Tab.

## Das soll man können
- Dateien auf internem Speicher und SD-Karte verwalten, Papierkorb und Undo nutzen
- Downloads automatisch in die richtigen Konsolen-Ordner sortieren
- Spielstände der gängigen Emulatoren sichern und wiederherstellen (Switch, Vita, DS, 3DS, Wii, PS2, Wii U)
- Warnungen bei fehlendem BIOS, fehlender Firmware oder noch laufendem Emulator sehen
- PC-Spiele über Moonlight starten
- Dateien und Save-Backups ohne adb per WLAN mit dem PC tauschen
- Alles per Controller bedienen (L1/R1 Tabs, D-Pad, A/B/X/Y, Select, Start)
- Auf Deutsch oder Englisch nutzen, auf beiden Thor-Bildschirmen
- Auf Wunsch auf Nightly-Stände aktualisieren, „Release“ bleibt Standard

## So soll es aussehen
Maskottchen mit wechselnder Stimmung, JetBrains Mono als Schrift, mehrere Themes (u. a. Forest, Cherry, Hoher Kontrast, eigene Farben). Layout (Dichte, Tabs, Start-Karten, Kachelgröße) einstellbar.

## Das soll es nicht sein
- Nichts wird überschrieben: Scan, Einfügen und Umbenennen behalten beide Dateien
- Schutzregeln sind nur Warnungen, nie Sperren (nur das Verschieben des Speicher-Roots ist verboten)
- Kein Löschen ohne Nachfrage, Papierkorb leeren ist der einzige endgültige Weg
- Keine Verbindung ins Internet außer für „Receive from PC“ im eigenen WLAN (Kopplungscode) und den Update-Knopf
- Keine Logins im Stream-Profil
- Kein eigener Moonlight/Sunshine-Code, die App startet Moonlight nur
