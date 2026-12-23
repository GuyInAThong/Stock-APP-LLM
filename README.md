# LLMStock - Android Home Inventory App

![Android](https://img.shields.io/badge/Platform-Android-brightgreen?logo=android)
![API](https://img.shields.io/badge/API-23%2B-orange)
![Language](https://img.shields.io/badge/Language-Kotlin-blue?logo=kotlin)
![License](https://img.shields.io/badge/License-MIT-green)

A smart home inventory management app for Android with **OCR-based expiry date auto-fill**, B2 cloud sync, barcode scanning, and recipe matching.

📱 **Manage** your home stock • 📸 **Scan** barcodes • 🧠 **OCR** package text • ☁️ **Sync** to cloud • 🍳 **Cook** with what you have

---

## ✨ Key Features

### 📊 Inventory Management
- **Stock CRUD**: Add, edit, delete items with quantities
- **Search & Filter**: Find items by name, category, or expiry status
- **19 Categories**: Fresh food, dairy, pantry, cosmetics, medicine, etc.
- **Your own rooms and spots**: add them in Settings > Locations or import a text file (see `default-locations.txt`)
- **Batch Tracking**: Separate dated units (printed + estimated expiry), bought/opened dates

### 🎥 OCR & Barcode
- **OCR Expiry Extraction** ⭐ NEW
  - Reads package text via ML Kit Text Recognition
  - Extracts dates: `DD/MM/YYYY`, `YYYY-MM-DD`, `DD-MM-YYYY`, `DD.MM.YYYY`
  - Finds freshness hints: "good for 7 days", "best before 3 months"
  - **Auto-fills** scanner dialog with recognized date/freshness
  - **Auto-sets** item freshness period (preserves user edits)

- **Barcode Scanning**
  - CameraX live preview + ML Kit barcode detection
  - 5-catalog lookup: OpenFoodFacts (4 variants) → UPCitemdb
  - ±1 add/remove per scan, 2s anti-spam cooldown
  - Multi-batch removal with batch picker

### 📅 Expiry & Freshness
- **Per-Item Freshness**: Custom period or category default (5d fresh food, 7d dairy, 90d cosmetics, 365d others)
- **Estimated Dates**: Auto-calculate from freshness period if no printed date
- **Expiry Status**: EXPIRED, TODAY, SOON (lead days), OK
- **Global Lead Days**: Customize warning window (default 3 days)
- **Freshness Screen**: Browse all items by expiry status and category

### 🍳 Cook Mode
- **Recipe Matching**: 7 starter recipes (pasta, tomato sauce, etc.) + future user recipes
- **Smart Ingredients**: Match by name (e.g., "milk" matches all dairy), handle ambiguity
- **Diet & Allergies**: Filter by vegan/vegetarian/pescatarian, hide allergen recipes
- **Cook Dialog**: Remove matched stock in one tap (batch picker if needed)
- **Stock Integration**: "I cooked this" removes items from inventory

### ☁️ B2 Cloud Sync
- **Backblaze B2** native API (OAuth or app key)
- **Auto-sync**: On app open, about 30 s after edits, and every 30 minutes (WorkManager)
- **Layout**: One JSON database per room plus `changelog.json`; a `sync.lock` file keeps devices from syncing at the same time. Stock changes from two devices are added, other fields are last-write-wins, deletions sync
- **Image Sync**: Photos stored as JPEG (max 1024 px)
- **Deduplication**: SHA-1 content matching prevents duplicates

### 🌐 Multi-Language
- **English** (en-US)
- **Portuguese** (pt-PT)

---

## 🛠️ Tech Stack

### Core
- **Language**: Kotlin 2.2.10
- **Build**: Gradle 9.5.3, KSP (Kotlin Symbol Processing)
- **Min SDK**: 23 (Android 6.0+) | **Target**: 37 (Android 14)

### UI
- **Jetpack Compose** (Material Design 3)
- **Navigation Compose** 2.8.9
- **Coil** 2.7.0 (image loading)

### Database & State
- **Room** 2.7.1 (local SQLite, schema v10)
- **DataStore** 1.1.4 (settings, app preferences)
- **Hilt** 2.61 (DI + KSP annotation processing)

### Scanning & Recognition
- **CameraX** 1.4.1 (barcode preview)
- **ML Kit**:
  - Barcode Recognition 17.3.0
  - Text Recognition (OCR) 16.0.1
- **kotlinx-coroutines-play-services** 1.10.1 (Task.await)

### Networking & Sync
- **Retrofit** 2.9.0 + **OkHttp** 4.12.0
- **Backblaze B2** API (HTTP)
- **WorkManager** 2.10.0 (background sync)

### Testing
- **JUnit** 4.13.2
- **MockK** 1.13.11
- **Coroutines Test** 1.10.1
- **138 unit tests** (all passing)

---

## 🚀 Getting Started

### Prerequisites
- Android Studio Ladybug (2024.2.1) or later
- JDK 17+
- Android device or emulator (API 23+)

---

## 📖 Usage Guide

### Add Stock
1. Home tab → **+ Add** or **Scanner** tab
2. Scan barcode (looks up name/image from 5 catalogs)
3. Add expiry date:
   - **Scan text**: OCR reads package → auto-fills date/freshness ⭐
   - **Same as last**: Reuse previous date
   - **No printed date**: Uses freshness period (estimated expiry)
   - **Pick date**: Manual calendar picker
4. Confirm → item added to inventory

### Remove Stock
1. Item card → **- Remove** or Scanner tab (remove mode)
2. If multiple batches, choose which one
3. Confirm → quantity decremented

### Browse Expiry
1. **Home** tab: "Use soon" filter (3 days before expiry)
2. **Settings** → **Freshness periods**: View/edit per-item freshness
3. Sort by expiry status or category

### Cook
1. **Cook** tab: Search recipes by name/ingredient
2. Tune icon (top-right): Set diet (Vegan/Vegetarian), allergies, dislikes
3. Recipe card: Shows "Have X of Y" ingredients, minutes, servings
4. Tap recipe → detail + matched stock items → "I cooked this" to remove used items

### Sync to Cloud
1. **Settings** → **Backblaze B2 Cloud Sync**
2. Enter: App Key ID, App Key, Bucket ID
3. **Sync Now** (manual) or let it run automatically. The key needs `listFiles`, `readFiles`, `writeFiles` and `deleteFiles`
4. Items, rooms and images sync to B2. Update all devices together: older app versions use the old files

---

## 📋 OCR Feature Details

### Supported Formats
- **Dates**: `DD/MM/YYYY`, `YYYY-MM-DD`, `DD-MM-YYYY`, `DD.MM.YYYY`
- **Keywords** (EN): EXPIRY, BEST BY, USE BY, VALIDADE, GOOD FOR, BEST BEFORE
- **Keywords** (PT): CONSUMIR, VALIDADE, VALÁVEL, CONSUMIR DENTRO DE
- **Freshness**: "good for 7 days", "best before 3 months", "consumir dentro de 2 meses"

### How It Works
1. Camera captures package (future: manual frame capture in dialog)
2. ML Kit Text Recognition extracts text
3. Regex patterns search for keywords + date/number
4. Date validated (month 1-12, day 1-31)
5. Freshness converted to days (months × 30)
6. Auto-fills dialog, user confirms
7. On add, auto-sets `item.freshDays` if `null` (preserves user override)

### Limitations
- No text month names yet (e.g., "31 Dec 2026") — future enhancement
- Keywords English + Portuguese only
- May fail on reflective surfaces or poor lighting
- Camera frame capture not yet in UI (future CameraX extension API work)

---

## 🗄️ Database Schema

**Version**: 9 (auto-migrates from v1 on upgrade)

### Main Entity: Item
```kotlin
@Entity(tableName = "items")
data class Item(
    @PrimaryKey val id: String,
    val name: String,
    val barcode: String?,
    val category: Category,
    val location: String,   // room id, "" = unassigned
    val quantity: Int,
    val minQuantity: Int = 1,
    val image: String?,
    val imageUrl: String?,
    val batches: String,  // JSON: List<Batch>
    val freshDays: Int?,  // Per-item freshness period (null = use category default)
    val warnDays: Int?,   // Per-item warning days (null = use global expiryLeadDays)
    val onlineImageUrl: String?,
    val subLocation: String?,
    val stores: String,   // JSON: List<Store>
    val lastUpdated: Long,
    val syncVersion: Int
)
```

### Batch
```kotlin
data class Batch(
    val expiryDate: String,  // ISO yyyy-MM-dd
    val dateType: DateType,  // PRINTED | ESTIMATED
    val quantity: Int,
    val id: String,
    val startDate: String?,  // ISO (bought date)
    val openedDate: String?  // ISO
)
```

### Migrations
- **1→2**: Added stores + imageUrl
- **2→3**: Added batches (JSON)
- **3→4**: Added subLocation
- **4→5**: Added onlineImageUrl, syncVersion
- **5→6**: Added freshDays, warnDays
- **6→7**: Indexes on freshDays, warnDays (v7.json in `app/schemas/`)
- **7→8**: Added locations and sub_locations tables
- **8→9**: Sync columns on locations and sub_locations

---

## 🔧 Configuration

### Freshness Defaults (by Category)
| Category | Days | Note |
|----------|------|------|
| Fresh Food | 5 | Salads, produce, etc. |
| Dairy Chilled | 7 | Yogurt, milk, cream |
| Frozen | 365 | No expiry estimate |
| Pantry | 180 | Pasta, rice, flour |
| Medicine | 365 | No estimates |
| Cleaning | 365 | No estimates |
| Office | 365 | No estimates |

### Rooms & Sub-Locations
Rooms and spots are defined by you; a new install starts with none. Rooms and spots sync through your Backblaze B2 bucket.



### Build & Run

```bash
# Clone repository
git clone https://github.com/GuyInAThong/Stock-APP-LLM.git
cd Stock-APP-LLM

# Build debug APK
./gradlew assembleDebug

# Run unit tests
./gradlew testDebugUnitTest

# Install on device
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

### First Launch
1. **Grant permissions**: Camera (for scanning), storage (for images)
2. **Set language**: Settings → English or Português
3. **B2 setup** (optional): Settings → Backblaze B2 → Enter API credentials
4. **Add items**: Home tab → (+) → Barcode scan or manual entry


---

## 🧪 Testing

**138 unit tests** covering:
- OCR date extraction (regex, edge cases)
- Freshness calculations (days → months, clamping)
- Expiry status logic (today, soon, expired)
- Recipe matching (ingredients, diets, allergies)
- Batch operations (add, remove, merge)
- B2 sync conflict resolution
- IsoDate math (epoch-based, TZ-safe)

**Run tests**:
```bash
./gradlew testDebugUnitTest
```

---

## 🤝 Contributing

**Current Status**: Active development (MVP phase)

**Next Milestones**:
1. **Device validation**: OCR on real packages, Cook UI test, migrations on real DB
2. **Camera frame capture**: CameraX extension API or manual frame processing
3. **OCR refinement**: Text month names, more date formats, Portuguese hints
4. **Hardening**: Schema v9 test, B2 payload v5→v7 upgrade, locale/TZ validation, UI tests, accessibility (TalkBack, large text)

**Contributing Guide**: TBA — currently single developer

---

## 📝 Project Status

| Component | Status |
|-----------|--------|
| Core CRUD + search | ✅ Done |
| Barcode scanning | ✅ Done |
| **OCR expiry auto-fill** | ✅ **NEW** |
| Freshness periods | ✅ Done |
| B2 cloud sync | ✅ Done |
| Cook UI + recipes | ✅ Built |
| Device testing | ⏳ In progress |
| Camera frame capture | 🔄 Planned |
| Hardening | ⏳ Planned |

**Last Updated**: 21 Dec 2026 — OCR + auto-fill feature complete, compile + 138 tests ✓

---

## 📦 Downloads

**Latest Release**: [v0.1.0 - OCR Expiry Auto-Fill](https://github.com/GuyInAThong/Stock-APP-LLM/releases/tag/v0.1.0)
- **APK**: 84.46 MB (debug build)
- **Build Date**: 21 Dec 2026

**All Releases**: https://github.com/GuyInAThong/Stock-APP-LLM/releases

---

## 📚 Documentation

- **[handoff.md](handoff.md)**: Complete project documentation (facts, status, design, to-do, known issues)
- **[RELEASES.md](RELEASES.md)**: Release management guide + GitHub Actions setup
- **[app/schemas/](app/schemas/)**: Room database schema migrations (v1-v9)

---

## ⚙️ Build Info

```
App Name:        LLMStock
Package:         com.example.llmstock
Version:         0.1.0 (debug)
Min SDK:         23 (Android 6.0+)
Target SDK:      37 (Android 14)
Languages:       en-US, pt-PT
Size:            84.46 MB (debug, unoptimized)
Unit Tests:      138 (all pass)
Compile Status:  ✓
```

---

## 🔐 Permissions

- **Camera**: Barcode scanning + OCR text recognition
- **Internet**: B2 sync, catalog lookups (OpenFoodFacts, UPCitemdb)
- **Storage**: Item images (DataStore, app-specific directory)
- **Network State**: Monitor connectivity for auto-sync

---

## ⚠️ Known Limitations

- **Device Test Pending**: OCR, Cook UI, migrations not yet validated on real device
- **No Camera Frame Capture** in UI (future work—requires CameraX extension or manual frame processing)
- **Date Formats**: No text month names (e.g., "31 Dec 2026") yet
- **OCR Keywords**: English + Portuguese only (no other languages)
- **Freshness Guesses**: Unsourced defaults (USDA FoodKeeper download returned 403 error)
- **Recipe Matching**: By name only (no ML; "Chocolate de leite" matches milk)
- **PT Strings**: Not reviewed by native speaker
- **Compiler Warnings**: Deprecated `menuAnchor()`, annotation targets (cosmetic, non-blocking)

---

## 📄 License

MIT License — See [LICENSE](LICENSE) file

**Attribution**:
- OpenFoodFacts: ODbL (not currently attributed in-app)
- LineageOS/Android source: GPL-2.0
- Dependencies: See `gradle/libs.versions.toml`

---

## 🙏 Credits

- **Jetpack Compose** (Google)
- **ML Kit** (Google—ML Kit Text Recognition, Barcode Detection)
- **Room** (Android Architecture Components)
- **CameraX** (Android Architecture Components)
- **Coil** (Coil Contributors)
- **Backblaze B2** (B2 Cloud Storage API)
- **OpenFoodFacts** (community database)
- **UPCitemdb** (barcode data)

---

## 📞 Support

- **Issues**: [GitHub Issues](https://github.com/GuyInAThong/Stock-APP-LLM/issues)
- **Discussions**: [GitHub Discussions](https://github.com/GuyInAThong/Stock-APP-LLM/discussions)
- **Documentation**: [handoff.md](handoff.md), [RELEASES.md](RELEASES.md)

---

## 🎯 Roadmap

### v0.2.0 (Planned)
- [ ] Camera frame capture in scanner ("Scan text" button active)
- [ ] OCR refinement: text month names, more date formats
- [ ] Device validation (OCR, Cook, migrations)
- [ ] Compiler warning fixes

### v0.3.0 (Future)
- [ ] Hardening & accessibility (TalkBack, large text, contrast)
- [ ] Servings selector in Cook
- [ ] Cooking mode (step-by-step, screen-on)
- [ ] User-added recipes

### v1.0.0 (Release Candidate)
- [ ] Production-ready after all device tests
- [ ] Release build (ProGuard/R8 optimization)
- [ ] Store submission (Google Play Store)

---

Made with ❤️ for home inventory management  
**LLMStock** — Android • OCR • Cloud Sync • Recipe Matching

---

**Star** ⭐ if you find this useful!
