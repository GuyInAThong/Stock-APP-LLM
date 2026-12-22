# LLM-Stock - Handoff

Android home-inventory app (Jetpack Compose, MVVM). Facts → Status → To Do → Known Issues.

## 1. Facts
- Package `com.example.llmstock`; min SDK 23, target 37; EN + pt-PT.
- Hilt 2.61 + KSP; Room 2.7.1, **schema 9** (migrations 1→9, exported to `app/schemas/`); DataStore settings.
- Sync: Backblaze B2 native API, WorkManager every 30 min, SHA-1 dedup, last-write-wins by `lastUpdated`. Blank `imageUrl`/`warnDays`/`freshDays` never overwrites set; `subLocation` "" clears, absent keeps.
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
| Stock CRUD, search, filter, 19 categories, 7 stores, EN/PT, bottom bar | Done |
| Scan ±1, B2 round trip, batches, bought/opened dates, freshness (category defaults + per-item), Freezer, fixed sub-locations | Verified device (18 Dec), before user-defined rooms |
| 5-catalog lookup, estimated expiry, per-item `warnDays`, Freshness screen | Built, not tested |
| **OCR date+freshness from package text, auto-fill scanner dialog, auto-set item.freshDays if not user-set** | **Built, compile+test OK** |
| Recipes: 8C domain, 8D Cook UI (list, detail, prefs, "I cooked this") | Built, not tested |
| User-defined rooms and spots (Settings > Locations), text-file import, B2 sync | Emulator: import and screens OK |
| Migrations to schema 9 | 7→9 run on emulator, item kept |
| pt-PT | Main screens checked on emulator; not native-reviewed. Counts use plurals. View models return `UiMessage`; language applied in `MainActivity.attachBaseContext` |

**21 Dec 2026 14:32:** compile ✓ (warnings: `menuAnchor()`, annotation targets), 138 tests ✓, `assembleDebug` ✓, APK 88.6 MB. OCR implemented: extracts dates/freshness from package text, auto-fills dialog, auto-sets freshDays (respects user override via B2 `SyncConflictResolver`). Device test + camera frame capture pending.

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
0. **Rooms:** test B2 sync with two devices; show unassigned items on Home (today only search finds them).
0b. **OCR is not reachable:** `recognizePackageText` has no UI caller (no camera frame capture).
1. **Device test OCR:** real packages with visible expiry/freshness, scanner dialog auto-fill, item.freshDays set, B2 roundtrip.
2. **Camera frame capture (future):** "Scan text" button in AddUnitDateDialog currently disabled (no frame API in Compose). Requires CameraX extension or manual ML Kit frame processing.
3. **OCR refinement:** text month names (31 Dec, 31 Dezembro), more date formats (12/31), Portuguese hints (vencimento, validade, dentro de).
4. **Device test other features:** Cook list/detail/prefs, all migrations 1→7 on real DB, freshness data source (USDA 403 error→keep guesses or manual download).
5. **Hardening:** schema v7 test, B2 payload v5→v7 upgrade, old payload loads, locale/TZ, UI tests (back stack, tabs), TalkBack, large text, contrast, APK rebuild.


## 6. Known Issues
**Rooms sync (not tested against a real bucket):** `llmstock_locations.json`, merged by `data/sync/LocationMerger` (last write wins per row via `updatedAt`, soft delete, same names folded onto the smallest id). Item `subLocation` uploads as "" when cleared; an absent field means an older app. Update all devices together.

**Device test pending:** OCR on real packages, Cook UI, all feature flows, migrations 1→7 on real DB, B2 roundtrip.

**OCR limitations:**
- No camera frame capture in Compose UI (button in AddUnitDateDialog currently removed). Requires CameraX extension API or manual frame processing.
- Date formats: DD/MM/YYYY, DD-MM-YYYY, DD.MM.YYYY, YYYY-MM-DD. No text month names (e.g., "31 Dec", "31 Dezembro").
- Keywords: EN (EXPIRY, BEST BY, USE BY, VALIDADE), PT (CONSUMIR, VALÁVEL, MESES). No other languages.
- Edge case: OCR may fail in poor lighting or on reflective surfaces.

**Behavior:**
- Scanner: no qty input, no undo; "Same as last" lasts while screen open. OCR result auto-sets freshDays only if item.freshDays==null (preserves user edit). Auto-set happens in `finishScan` after successful add, logged to Logcat.
- "today" doesn't roll at midnight until state refresh. Freshness screen shows synced changes after reopen.
- Older app drops `batches`/`freshDays` on upload. UPCitemdb: 100/day, 6/min, no key, often wrong (card shows source).
- Open*Facts = ODbL (no attribution added). Opening printed-date item doesn't shorten date. B2-only images="No image" until sync.
- PT strings not native-reviewed. Recipe match by name ("Chocolate de leite"=milk). Add-missing skips if any match exists. Compiler warnings: `menuAnchor()` deprecated, annotation targets on params.

## 7. Layout
```
app/src/main/java/com/example/llmstock/
  api/         B2Api, OpenFoodFacts, UpcItemDb, BarcodeLookup
  data/        AppSettings, SettingsManager, local/ (DAO, converters), model/, repository/, sync/
  data/recipe/ RecipeModels, IngredientCatalog, RecipeMatcher, RecipeShopping, StarterRecipes
  util/        IsoDate, ImageStorageUtil, TextRecognitionUtil (ML Kit OCR, extract date+freshness)
  ui/, di/, worker/
app/src/test/java/  15 test files, 141 unit tests (all pass)
app/schemas/  up to 9.json (v8 adds locations, sub_locations; v9 their sync columns)
```

## 8. Update rule
After every change update this file: files changed, state, dependency/schema/layout changes. Edit sections in place; no narrative. One change-log line per session.

## 8. Change Log
- 20 Dec: recipe domain + tests.
- 21 Dec 00:52: Cook UI (CookScreen, RecipeDetailScreen, CookPreferencesScreen, ViewModels). Cleaned: unused strings, legacy API, empty tests, theme imports. Schema 6. Build verified offline.
- 21 Dec 14:37: **GitHub + Releases setup.** Initialized git repo, 2 commits (initial + gitignore cleanup). APK moved from local to GitHub Releases. handoff.md updated with GitHub workflow. `.gitignore` enforces no APK in repo.

- 21 Dec 14:32: **OCR + auto-fill.** TextRecognitionUtil extracts dates (DD/MM/YYYY, YYYY-MM-DD, etc.) + freshness (X days/months) from ML Kit text recognition. AddUnitDateDialog shows recognizedDate as priority button. StockScanViewModel.recognizePackageText + updateItemFreshnessIfRecognized (preserves user override). BarcodeScannerScreen auto-calls freshness update in finishScan. Schema 7 adds indexes. Removed unused onRecognizeText button (camera frame capture future work). Added kotlinx-coroutines-play-services for Task.await. All tests pass. APK 88.6 MB.
- 21 Dec: user-defined rooms/spots replace the fixed enums; Locations screen + import; schema 8; tests updated (LocationImportTests replaces SubLocationTests).
- 21 Dec: room/spot B2 sync, schema 9, pt-PT fixes and plurals, JPGs removed from the repo and ignored.
