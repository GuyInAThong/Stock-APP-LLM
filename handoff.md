# LLM-Stock - Handoff

Android home-inventory app (Jetpack Compose, MVVM). Facts → Status → To Do → Known Issues.

## 1. Facts
- Package `com.example.llmstock`; min SDK 23, target 37; EN + pt-PT.
- Hilt 2.61 + KSP; Room 2.7.1, **schema 10** (migrations 1 to 10, exported to `app/schemas/`); DataStore settings.
- Sync: Backblaze B2 native API. Bucket: `changelog.json`, `locations/{roomId}.json` (+ `unassigned.json`), `images/*.jpg`, `sync.lock`. `data/sync/`: `SyncEngine` (locked sync, pure Kotlin), `SyncLock`, `ItemMerger` (3-way; stock deltas add), `LocationMerger`, `B2CloudStore`, `RoomLocalStore`, `ImageSync`; `B2SyncManager` wires them. Runs on app open, 30 s after edits (`worker/AutoSync`), every 30 min. Items soft-delete (`deleted`, kept 180 days); table `sync_baseline` holds last-synced copies. `SyncConflictResolver` is used only to migrate the old `llmstock_*.json` files.
- Scan: CameraX 1.4.1, ML Kit barcode 17.3.0, text 16.0.1 + OCR (TextRecognitionUtil). Lookup: 4 Open*Facts → UPCitemdb.
- Coil 2.7.0, Navigation Compose 2.8.9, kotlinx-coroutines-play-services 1.10.1 (Task.await).
- Verify: `Set-Location -LiteralPath 'C:\Users\Vitaliy\LLM\LLM-Code'; .\gradlew compileDebugKotlin testDebugUnitTest assembleDebug --offline`
- **GitHub (Primary)**: All code maintained at https://github.com/GuyInAThong/Stock-APP-LLM — clone & pull to sync locally.
- **APK Releases**: Published on GitHub Releases: https://github.com/GuyInAThong/Stock-APP-LLM/releases (84.5 MB, never in repo—`.gitignore` enforces). Download latest APK there.
- **Build & Deploy**: Build locally `.\\gradlew assembleDebug` → APK at `app/build/outputs/apk/debug/app-debug.apk` (84.46 MB). Upload to GitHub Release (see `RELEASES.md`). Never commit APK.

- **Workflow**: Make changes locally → `git commit -m "..."` → `git push origin main` → (optional) create Release on GitHub → upload APK as asset.

- After a passing build, copy `app\build\outputs\apk\debug\app-debug.apk` to `C:\Users\Vitaliy\LLM\LLM-Code\app-debug.apk`.
- Editor tool rejects edits over 6000 characters: split them. No `java.time` (min SDK 23, no desugaring): use `util/IsoDate.kt`.
- Root `Screenshot_2026-12-16-*.jpg` (3): design references. Not in repo (`.gitignore`).

## 2. Status

| Area | State |
|---|---|
| Stock CRUD, search, filter, 19 categories, 7 stores, EN/PT | Done |
| Scan ±1, batches, dates, freshness, B2 sync | Built; B2 not on real device/bucket |
| 5-catalog lookup, `warnDays`, Freshness screen | Built, not tested |
| OCR (dates + freshness from package text) | Built; camera frame capture pending |
| Recipes: domain + Cook UI (list, detail, prefs) | Built, not tested |
| User-defined rooms/spots, import, B2 sync | Built; B2 not on real device/bucket |
| Schema 10 (soft delete, sync baseline, imageKey) | Built; 9→10 migration SQL verified |
| pt-PT | Main screens checked; not native-reviewed |

**22 Dec 2026:** `assembleDebug` ✓, 154 unit tests ✓, APK 85.3 MB. B2 multi-device sync complete: per-room databases, changelog, lock, 3-way merge (stock adds, others last-write-wins, deletes sync), soft deletes (180d), JPEG pictures (1024 px, 85 quality), auto-sync (app open + 30s after edits + 30 min). Schema 10. Not tested on real B2 bucket or device.

## 3. Reference

**Data**
- `Item`: `quantity` (synced), `batches` (JSON) split by expiry; `freshDays` = per-item period (null→category default); `warnDays` = per-item warning (null→global `expiryLeadDays`).
- `Batch`: `expiryDate`, `dateType` PRINTED|ESTIMATED, `startDate` (bought), `openedDate`. Estimated = (opened?:bought) + period; printed never recalc; new units don't merge opened.
- `ExpiryStatus`: NONE/EXPIRED/TODAY/SOON/OK; undated=NONE; printed wins tie. Respects per-item `warnDays`.
- `FreshnessDefaults`: fresh_food 5d, dairy_chilled 7d, cosmetics 365d, oral_care 90d. Unsourced guesses.
- Rooms: `LocationEntity`/`SubLocationEntity` (tables `locations`/`sub_locations`), `LocationDao`, `LocationRepository`. `Item.location`/`subLocation` hold their UUIDs. Fresh install has no rooms. Deleting a room or spot unassigns items and bumps `lastUpdated`.
- Import (`LocationImport.parse`): one room per line, spots indented by space or tab, `#` comments, names merged ignoring case. Sample: `default-locations.txt`.
- Migration 7→8 keeps old strings (`FRIDGE`, `fridge_shelf_1`); they match no room, so those items show unassigned until re-filed.
- `StockRepository`: DAO ops, `setFreshDays`/`setWarnDays`, B2 sync. OCR results auto-set via `updateItemFreshnessIfRecognized` (preserves user override).
- `SettingsManager`: language, B2 creds, sync status, `expiry_lead_days`, recipe prefs.
- **`util/TextRecognitionUtil`**: ML Kit text recognition on package snapshot. Extracts: dates (DD/MM/YYYY, DD-MM-YYYY, YYYY-MM-DD, DD.MM.YYYY), freshness hints (X days/months → days). Keywords: EXPIRY, BEST BY, USE BY, CONSUMIR, VALIDADE, VALÁVEL. MESES→months. Logged on error, null-safe.
- `util/IsoDate`: no java.time; pure Kotlin on epoch days, TZ-safe.

**Recipes (`data/recipe/`, pure Kotlin)**
- `RecipeModels.kt`: `Allergen` (EU 14), `Diet` VEGAN/VEGETARIAN/PESCATARIAN via `AnimalSource`, `RecipeUnit` (g/kg/ml/l/piece convert; tsp/tbsp/cup/pinch/to-taste `AMBIGUOUS`, never converted), `NormalizedAmount`, `Ingredient` (+ `category`/`location` for new shopping items), `RecipeIngredient`, `Recipe` (EN/PT name + steps, `source`).
- `IngredientCatalog.kt`: 31 ingredients, EN/PT aliases (plurals explicit), accent-free whole-word match. `bestMatch`: longest alias wins ("Polpa de tomate" = passata, not tomato). Staples (salt, pepper, olive oil, sugar) missing = UNCERTAIN.
- `RecipeMatcher.kt`: states AVAILABLE/PARTIAL/MISSING/OPTIONAL/UNCERTAIN. Expired-only stock = UNCERTAIN. PARTIAL only for PIECE lines. `urgent` = usable match in warning window. Allergens (optional lines included) block; broken diet filters out; dislikes downrank. `rank`: coverage, missing, dislikes, urgency, minutes, servings distance, id. `RecipePreferences.servings` exists but no UI sets it.
- `RecipeShopping.kt`: `plannedShoppingItems` makes quantity-0 items (no batches, so no date needed) for missing ingredients; skips ids that already have any matching stock item, repeats and unknown ids.
- `StarterRecipes.kt`: 7 recipes written for this app. Not reviewed by a cook.

**UI**
- Screens: Home, LocationItems (also shopping list and `location/USE_SOON`), ItemEdit, Settings, Freshness (`settings/freshness`), BarcodeScanner (`scanner?stock=true` tab; `stock=false` single scan for editor), Cook (`cook`), RecipeDetail (`cook/recipe/{recipeId}`), CookPreferences (`cook/preferences`, Tune icon on Cook). Bottom bar shows only on the 4 tab routes, so not on recipe detail or prefs.
- `ui/components/`: ExpiryDialogs, ExpirySection, BatchDatesDialog, BatchDialogs (`PickBatchDialog` shared by scanner and cooking), StockItemCard, RecipeLabels (enum to string res, `amountText`).
- View models: `CookViewModel.kt` (Cook list + `CookPreferencesViewModel`; helpers `matchesQuery`, `cookCandidates`, `toggled`), `RecipeDetailViewModel.kt`.
- Cook: card shows "Have X of Y", minutes, servings, "uses N to use soon", dislike note; count of recipes hidden by diet/allergy. Detail: per-ingredient text state (never color only) + matched stock item names, steps, source. "I cooked this" lists the soonest-expiring unexpired matched item per ingredient, all ticked; multi-batch items ask a batch; nothing removed until "Remove from stock".
- Scanner: +1/-1 per scan; add asks date ("Same as last", "No printed date"); remove asks batch when ambiguous; 2 s cooldown.
- Cards: image/name enlarge, pin = location dialog, pencil = editor. Quantity and delete only in editor.
- Filters: "Use soon"/"Expired" tri-state under search. Titles `titleMedium` 20sp.

**Expiry:** no undated new units (legacy grandfathered); lower quantity trims soonest batch; past dates OK.

## 4. Design
- **OCR + auto-fill:** TextRecognitionUtil reads package text (ML Kit), extracts date (DD/MM/YYYY, YYYY-MM-DD, etc.) + freshness (X days/months). Dialog shows as priority button. `extractFreshnessDays` → `addEstimatedUnit` or `updateItemFreshnessIfRecognized` after add (no user freshness yet). Keywords: EXPIRY, BEST BY, USE BY, CONSUMIR, VALIDADE, VALÁVEL.
- Expiry mandatory on add; no printed→estimated from period. Multi-batch removal always asks. 
- Recipes: local matching (no LLM), 7 starters, user API later (interface).
- Recipe prefs: local (DataStore), not synced. Deterministic by name; expired=uncertain. Servings field ready (UI pending).
- No category exempt from dates; 3d warning, no notifications; undated legacy grandfathered; cook takes 1/ingredient.

## 5. To Do

**High Priority (Before Real Use)**
1. **B2 device test:** two phones on a test bucket. Add item, sync, add same room on phone 2, scan −1 on both, sync both → check total dropped by 2. Delete item, take photo, sync both → check reach other phone. Sync both at once manually → one should report "another device is syncing".
2. **9→10 migration test:** upgrade on a real phone with existing data (must not lose items or images). Check schema changed, soft-delete flag is 0, sync_baseline exists.
3. **B2 key encryption:** currently stored plain-text. Encrypt in DataStore using Android Keystore (EncryptedSharedPreferences pattern or DataStore encryption).

**Medium Priority**
4. **Camera frame capture:** "Scan text" button in `AddUnitDateDialog` (currently stub). Requires CameraX extension API or manual ML Kit frame processing + ML Kit vision tasks.
5. **OCR refinement:** text month names ("31 Dec", "31 Dezembro"), more date formats (12/31), Portuguese keywords (vencimento, validade, dentro de).
6. **Unassigned items on Home:** currently only search finds them. Add filter or dedicated section.
7. **Cook feature test:** Cook list/detail, recipe prefs, "I cooked this" on real device.

**Low Priority**
8. **Stale B2 lock cleanup:** set bucket lifecycle rule for old versions (B2 suggests; app handles missing versions).
9. **Hardening tests:** UI tests (back stack, tabs, orientation), TalkBack, large text, contrast, locale/timezone edge cases.
10. **Other device compatibility:** test with older app versions (they ignore B2 lock, write old file format; sync must handle both).


## 6. Known Issues

**Sync (not tested on real B2 or device):**
- Unit tests use a fake bucket. B2 lock is advisory (no atomic create); small race risk.
- Items deleted before this version may return once.
- Update all devices together; old versions ignore the lock and write old files.
- B2 key stored plain-text on the phone (todo: encrypt).

**OCR:**
- No camera frame capture in Compose UI. Date formats: DD/MM/YYYY, DD-MM-YYYY, DD.MM.YYYY, YYYY-MM-DD. No text month names or Portuguese keywords yet.
- May fail in poor lighting or reflective surfaces.

**Other:**
- Scanner: no qty input, no undo; "Same as last" lasts while screen open.
- "today" doesn't roll at midnight until state refresh.
- Older app versions drop `batches`/`freshDays` on upload.
- UPCitemdb: 100/day limit, 6/min limit, often inaccurate.
- Open*Facts data under ODbL (no attribution added).
- PT strings not native-reviewed. Recipe match by name ("Chocolate de leite" = milk).

## 7. Layout
```
app/src/main/java/com/example/llmstock/
  api/         B2Api, OpenFoodFacts, UpcItemDb, BarcodeLookup
  data/        AppSettings, SettingsManager, local/ (DAO, converters), model/, repository/
  data/sync/   SyncEngine, SyncLock, ItemMerger, B2CloudStore, RoomLocalStore, ImageSync, B2SyncManager
  data/recipe/ RecipeModels, IngredientCatalog, RecipeMatcher, RecipeShopping, StarterRecipes
  util/        IsoDate, ImageStorageUtil, TextRecognitionUtil (ML Kit OCR)
  worker/      AutoSync, SyncScheduler, SyncWorker
  ui/, di/
app/src/test/java/  SyncFakes, 15 test files, 154 unit tests (all pass)
app/schemas/  up to 10.json (v8: locations/sub_locations; v9: sync columns; v10: soft delete, imageKey)
```

## 8. Update rule
After every change update this file: files changed, state, dependency/schema/layout changes. Edit sections in place; no narrative. One change-log line per session.

## 8. Change Log
- 23 Dec: Undetermined location (items with no valid room surface on Home + item list), Cook menu runs on Dispatchers.Default and indexes stock once per rank call (regex pre-compiled, `bestMatch` pre-normalized), expiry-date OCR live scan in barcode scanner Add mode (CameraTextPreview composable, ExpiryOcrParser with month-name support), `AddUnitDateDialog` gains "Scan expiry date" button, `ItemEditScreen` gains "Undetermined" chip to unassign a room. 173 unit tests (19 new OCR parser tests).
- 22 Dec: per-room cloud databases, changelog, lock, three-way merge, soft delete, JPEG pictures, auto-sync, schema 10.
- 20 Dec: recipe domain + tests.
- 21 Dec 00:52: Cook UI (CookScreen, RecipeDetailScreen, CookPreferencesScreen, ViewModels). Cleaned: unused strings, legacy API, empty tests, theme imports. Schema 6. Build verified offline.
- 21 Dec 14:37: **GitHub + Releases setup.** Initialized git repo, 2 commits (initial + gitignore cleanup). APK moved from local to GitHub Releases. handoff.md updated with GitHub workflow. `.gitignore` enforces no APK in repo.

- 21 Dec 14:32: **OCR + auto-fill.** TextRecognitionUtil extracts dates (DD/MM/YYYY, YYYY-MM-DD, etc.) + freshness (X days/months) from ML Kit text recognition. AddUnitDateDialog shows recognizedDate as priority button. StockScanViewModel.recognizePackageText + updateItemFreshnessIfRecognized (preserves user override). BarcodeScannerScreen auto-calls freshness update in finishScan. Schema 7 adds indexes. Removed unused onRecognizeText button (camera frame capture future work). Added kotlinx-coroutines-play-services for Task.await. All tests pass. APK 88.6 MB.
- 21 Dec: user-defined rooms/spots replace the fixed enums; Locations screen + import; schema 8; tests updated (LocationImportTests replaces SubLocationTests).
- 21 Dec: room/spot B2 sync, schema 9, pt-PT fixes and plurals, JPGs removed from the repo and ignored.
