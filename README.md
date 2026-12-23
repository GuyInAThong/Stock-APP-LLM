# LLMStock - Android Home Inventory App

## Download Latest Release

> **[Download APK - v1.0.2-schema10](https://github.com/GuyInAThong/Stock-APP-LLM/releases/latest)**
>
> All releases: https://github.com/GuyInAThong/Stock-APP-LLM/releases

---

![Android](https://img.shields.io/badge/Platform-Android-brightgreen?logo=android)
![API](https://img.shields.io/badge/API-23%2B-orange)
![Language](https://img.shields.io/badge/Language-Kotlin-blue?logo=kotlin)
![License](https://img.shields.io/badge/License-MIT-green)

A smart home inventory management app for Android with **live OCR expiry-date scanning**, B2 multi-device cloud sync, barcode scanning, recipe matching, and an **Undetermined** catch-all for legacy/unassigned items.

---

## Key Features

**Inventory Management** — Stock CRUD, 19 categories, your own rooms and spots, Undetermined location for items with no room, batch tracking with per-unit expiry dates.

**Live Expiry-Date Scanner** — Tap "Scan expiry date" in the Add dialog; camera switches to text-recognition mode and auto-fills the first valid date it sees. Supported formats: DD/MM/YYYY, DD-MM-YYYY, YYYY-MM-DD, MM/YYYY, DD MMM YYYY (EN + PT month names). Keywords: EXPIRY, BEST BY, USE BY, CONSUMIR, VALIDADE, etc. Manual picker always available.

**Barcode Scanning** — CameraX live preview + ML Kit, 5-catalog lookup (OpenFoodFacts + UPCitemdb), add or remove one unit per scan.

**Expiry and Freshness** — Per-item freshness periods, estimated dates, warning window (global + per-item override), "Use soon" list.

**Cook Mode** — 7 starter recipes matched against stock. Fast: stock indexed once per rank call on a background thread. Diet/allergy/dislike filtering. "I cooked this" removes items.

**B2 Cloud Sync** — Backblaze B2, multi-device three-way merge, auto-sync on open/after edits/every 30 min, per-room JSON layout, image sync.

**Multi-Language** — English and Portuguese (pt-PT).

---

## Tech Stack

Kotlin 2.2.10 · Jetpack Compose (Material 3) · Room 2.7.1 (schema v10) · Hilt 2.61 · CameraX 1.4.1 · ML Kit OCR 16.0.1 + Barcode 17.3.0 · Coil 2.7.0 · Retrofit 2.9.0 · WorkManager 2.10.0

---

## Build and Run

```bash
git clone https://github.com/GuyInAThong/Stock-APP-LLM.git
cd Stock-APP-LLM
./gradlew assembleDebug         # build APK
./gradlew testDebugUnitTest     # 173 unit tests
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

Prerequisites: Android Studio Ladybug+, JDK 17+, API 23+ device/emulator.

First launch: grant Camera + Internet, set language, add rooms in Settings > Locations, optionally configure Backblaze B2 credentials.

---

## Usage Guide

**Add stock** — Home (+) or Scanner tab (Add mode). Scan barcode, then add expiry date via: Scan expiry date (live OCR), Same as last (bulk scanning shortcut), estimated freshness, or manual date picker.

**Remove stock** — Scanner tab (Remove mode) or item card. Pick batch if multiple.

**Undetermined items** — Items from before you set up rooms, or whose room was deleted, appear under Undetermined on the Home screen. Tap it, then use the pencil icon on each item to assign a room.

**Cook** — Cook tab, search recipes, set diet/allergies/dislikes (tune icon), tap a recipe to see matched stock, tap "I cooked this" to remove used items.

**Sync** — Settings > Backblaze B2 Cloud Sync. Enter App Key ID, App Key, Bucket ID. Key needs listFiles, readFiles, writeFiles, deleteFiles.

---

## Downloads

| Release | Link | APK size | Date |
|---------|------|----------|------|
| **v1.0.2-schema10 (latest)** | [Release page](https://github.com/GuyInAThong/Stock-APP-LLM/releases/tag/v1.0.2-schema10) | 85.3 MB | 23 Dec 2026 |
| v1.0.1-schema10 | [Release page](https://github.com/GuyInAThong/Stock-APP-LLM/releases/tag/v1.0.1-schema10) | 85.3 MB | 23 Dec 2026 |
| v1.0.0-schema10 | [Release page](https://github.com/GuyInAThong/Stock-APP-LLM/releases/tag/v1.0.0-schema10) | 85.3 MB | 22 Dec 2026 |

All releases: https://github.com/GuyInAThong/Stock-APP-LLM/releases

---

## Testing

173 unit tests (all passing): OCR date parser (19 tests, all formats + edge cases), freshness, expiry status, recipe matching, batch operations, B2 sync engine, IsoDate math, location merger.

```bash
./gradlew testDebugUnitTest
```

---

## Project Status

| Component | Status |
|-----------|--------|
| Core CRUD + search | Done |
| Barcode scanning | Done |
| Live expiry-date OCR scan | Done |
| Undetermined location | Done |
| Freshness periods + per-item warning | Done |
| B2 cloud sync multi-device | Done |
| Cook UI (fast, background thread) | Done |
| Device testing | In progress |
| User-added recipes | Planned |

Last Updated: 23 Dec 2026 — 173 tests, assembleDebug clean, schema v10.

---

## Documentation

- [handoff.md](handoff.md) — full project documentation, design notes, to-do list
- [app/schemas/](app/schemas/) — Room DB schema migrations v1-v10
- [default-locations.txt](default-locations.txt) — sample EN room/spot import file
- [default-locations-pt.txt](default-locations-pt.txt) — sample PT room/spot import file

---

## Build Info

```
Package:    com.example.llmstock
Version:    1.0.1 (debug)
Min SDK:    23 (Android 6.0+)
Target SDK: 37
Languages:  en-US, pt-PT
APK size:   85.3 MB (debug, unoptimized)
Tests:      173 (all pass)
DB:         schema v10
```

---

## Permissions

Camera (barcode + OCR), Internet (sync + catalog lookups), Storage (item images), Network State (auto-sync trigger).

---

## Known Limitations

Device test pending (OCR, Cook, migrations not yet validated on real hardware). OCR keywords EN + PT only. Recipe matching by name only (no ML). PT strings not reviewed by native speaker.

---

## License

MIT — see [LICENSE](LICENSE). Credits: Jetpack Compose, ML Kit, Room, CameraX (Google), Coil, Backblaze B2, OpenFoodFacts, UPCitemdb.

---

Star this repo if you find it useful!
