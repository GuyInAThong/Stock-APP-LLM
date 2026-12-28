# LLM-Stock - Handoff

Android home-inventory app (Jetpack Compose, MVVM). Facts → Status → To Do → Known Issues.

## 1. Facts
- Package `com.example.llmstock`; min SDK 23, target 37; EN + pt-PT.
- Hilt 2.61 + KSP; Room 2.7.1, **schema 10** (migrations 1 to 10, exported to `app/schemas/`); DataStore settings.
- Sync: Backblaze B2 native API. Bucket: `changelog.json`, `locations/{roomId}.json` (+ `unassigned.json`), `images/*.jpg`, `sync.lock`. `data/sync/`: `SyncEngine` (locked sync, pure Kotlin), `SyncLock`, `ItemMerger` (3-way; stock deltas add), `LocationMerger`, `B2CloudStore`, `RoomLocalStore`, `ImageSync`; `B2SyncManager` wires them. Runs on app open, 30 s after edits (`worker/AutoSync`), every 30 min. Items soft-delete (`deleted`, kept 180 days); table `sync_baseline` holds last-synced copies. `SyncConflictResolver` is used only to migrate the old `llmstock_*.json` files.
- Scan: CameraX 1.4.1, ML Kit barcode 17.3.0, text 16.0.1 + OCR (TextRecognitionUtil). Lookup: 4 Open*Facts → UPCitemdb. Pictures by name: Wikipedia → Open Food Facts.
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
- `Item`: `quantity` (synced), `batches` (JSON) split by expiry; `freshDays` = per-item period **in days** (null→category default); `warnDays` = per-item warning (null→global `expiryLeadDays`).
- `FreshPeriod`: days/months conversion for the UI only (`monthsToDays`, `daysToMonths`, `cleanInput`, `toDays`). Months are a display unit; storage and sync stay in days.
- `expirySummary(items, today, leadDays)` (`data/model/ExpirySummary.kt`): names of expired and soon-to-expire in-stock items; used by the notification worker.
- `Batch`: `expiryDate`, `dateType` PRINTED|ESTIMATED, `startDate` (bought), `openedDate`. Estimated = (opened?:bought) + period; printed never recalc; new units don't merge opened.
- `ExpiryStatus`: NONE/EXPIRED/TODAY/SOON/OK; undated=NONE; printed wins tie. Respects per-item `warnDays`.
- `FreshnessDefaults`: fresh_food 5d, dairy_chilled 7d, cosmetics 365d, oral_care 90d. Unsourced guesses. The user's own period per category (`FreshnessDefaults.overrides`, DataStore `category_fresh_days`) wins over these; the built-in number is the last fallback.
- Rooms: `LocationEntity`/`SubLocationEntity` (tables `locations`/`sub_locations`), `LocationDao`, `LocationRepository`. `Item.location`/`subLocation` hold their UUIDs. Fresh install has no rooms. Deleting a room or spot unassigns items and bumps `lastUpdated`.
- Import (`LocationImport.parse`): one room per line, spots indented by space or tab, `#` comments, names merged ignoring case. Sample: `default-locations.txt`.
- Migration 7→8 keeps old strings (`FRIDGE`, `fridge_shelf_1`); they match no room, so those items show unassigned until re-filed.
- `StockRepository`: DAO ops, `setFreshDays`/`setWarnDays`, B2 sync. OCR results auto-set via `updateItemFreshnessIfRecognized` (preserves user override).
- `SettingsManager`: language, B2 creds, sync status, `expiry_lead_days`, `expiry_notifications`, recipe prefs.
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
- No category exempt from dates; 3d warning; undated legacy grandfathered; cook takes 1/ingredient.
- Notifications: opt-in, one summary a day (never per item), only for stock on hand. Freshness periods may be typed in days or months, but are always stored as days so older clients keep reading them.

## 5. To Do

**High Priority (Before Real Use)**
1. **B2 device test:** two phones on a test bucket. Add item, sync, add same room on phone 2, scan −1 on both, sync both → check total dropped by 2. Delete item, take photo, sync both → check reach other phone. Sync both at once manually → one should report "another device is syncing".
2. **9→10 migration test:** upgrade on a real phone with existing data (must not lose items or images). Check schema changed, soft-delete flag is 0, sync_baseline exists.
3. **B2 key encryption:** currently stored plain-text. Encrypt in DataStore using Android Keystore (EncryptedSharedPreferences pattern or DataStore encryption).

**Medium Priority**
4. ~~**Camera frame capture:** "Scan text" button in `AddUnitDateDialog` (currently stub).~~ — Done 24 Dec via `CameraTextPreview`.
5. **OCR refinement:** text month names ("31 Dec", "31 Dezembro"), more date formats (12/31), Portuguese keywords (vencimento, validade, dentro de).
6. **Unassigned items on Home:** currently only search finds them. Add filter or dedicated section.
7. **Cook feature test:** Cook list/detail, recipe prefs, "I cooked this" on real device.

**Planned (from 26 Dec plan)**
15. ~~**Manual "Scan expiry date" button for items without a barcode**~~ — Done 26 Dec: `ExpirySection` shows it under "Set expiry date" whenever units need a date.
16. ~~**Name-based lookup for no-barcode items (fruit / loose produce)**~~ — Done 26 Dec (built, not tried on a device): "Find pictures by name" button in the item editor; Wikipedia page images first (plain fruit), Open Food Facts search second (packaged products).
17. ~~**Expiry notifications**~~ — Done 26 Dec (built, never seen fire on a device): `ExpiryNotificationWorker` + `ExpiryNotificationScheduler`, Settings switch, `POST_NOTIFICATIONS`.
18. ~~**Online-sourced category freshness defaults, user-editable**~~ — Partly done 26 Dec: the periods are now editable per category in the Freshness screen and stored in DataStore, but the values still come from the app's own table, **not from an online source**. The USDA FoodKeeper file could not be downloaded (403), so the built-in numbers are still unverified guesses.
19. **Broader barcode coverage — partly done 26 Dec.** `FORMAT_ALL_FORMATS` is now set (adds CODE_93 and AZTEC, which the old explicit list missed), and both "read the code" and "no catalog knew it" are logged, so the two can be told apart from a logcat capture. **Still open:** no extra catalog. Go-UPC has **no free tier** (checked 26 Dec: $74.95/month for 5,000 lookups), so it was not added; a key-less or user-key source still needs to be chosen. The unreadable sample picture has still not been seen, so the cause is unconfirmed.
20. ~~**Speech-to-text intake (accessibility)**~~ — Done 26 Dec (built, never spoken to on a device): mic button on Home → `VoiceAddScreen`.
21. **Voice intake follow-ups:** no room is chosen for a new item (it lands in Undetermined), no category, and no "add to shopping list" path. The wording lists are small, so unusual phrasing will be misread; the confirmation list is the safety net.

**Low Priority**
8. **Stale B2 lock cleanup:** set bucket lifecycle rule for old versions (B2 suggests; app handles missing versions).
9. **Hardening tests:** UI tests (back stack, tabs, orientation), TalkBack, large text, contrast, locale/timezone edge cases.
10. **Other device compatibility:** test with older app versions (they ignore B2 lock, write old file format; sync must handle both).

**24 Dec: Scanner/lookup — Still Needed**
11. ~~Expiry OCR not wired for item-editor scans~~ — **Fixed 24 Dec**: both the bulk scanner (Add mode) and the item editor now auto-launch the OCR camera right after a barcode scan; see Change Log.
12. **Auto-apply picks the catalog's first hit unconditionally:** no per-source confidence check before overwriting the name — a `checkName=true` source (UPCitemdb) can silently set a wrong/shop-style name on first scan. User isn't warned before the name changes, only after (via the lookup card still shown below).
13. **No sync-payload fallback test for `autoRestock`:** Gson skips Kotlin defaults for missing JSON fields; an older device's payload without `autoRestock` could deserialize as `false` and silently vanish from the shopping list on this device. Flagged previously, never verified. Needs a unit test feeding raw JSON without the field through the actual Gson instance used by sync.
14. **CODABAR/PDF417 untested on real hardware:** no physical medication/cosmetic barcode has been scanned; only confirmed to compile and keep existing formats scanning.

## 9. Known Unfinished / Untested (consolidated, 24 Dec)
This list merges every "Built, not tested", "pending", or explicitly stubbed item mentioned anywhere in this file, plus the new gaps found 24 Dec, so it can be worked from directly.

**Never run against real infrastructure**
- B2 multi-device sync: all sync code (SyncEngine, SyncLock, ItemMerger, LocationMerger, B2CloudStore, ImageSync) is unit-tested against a fake bucket only. Never run against a real B2 bucket or two real phones.
- Schema 9→10 migration: SQL reviewed, never run on a real phone with pre-existing data.
- B2 key storage: stored as plain text in DataStore; encryption (Android Keystore / EncryptedSharedPreferences) not implemented.
- Stale B2 lock / lifecycle rule: not configured on any real bucket.
- Old-app-version interop: no device has actually run an old client against a new-schema bucket to confirm the merge logic degrades safely.

**Built but not exercised end-to-end**
- 5-catalog barcode lookup chain (Open Food/Beauty/Pet Food/Products Facts + Open Library + UPCitemdb fallback): unit-tested with fakes; never confirmed against the live APIs from a device (rate limits, real payload shapes, network failures only simulated).
- Freshness screen (`warnDays`, per-item/category freshness): built, not tested interactively.
- Recipes: domain logic (allergens, diet filters, ranking, "I cooked this") has unit tests; Cook/RecipeDetail/CookPreferences screens never tested on a device. The 7 starter recipes are not reviewed by a cook.
- Cook servings field: `RecipePreferences.servings` exists in the data model but no UI sets or shows it.
- Recipe name-matching is naive ("Chocolate de leite" would match "leite"/milk) — known false-positive risk, unresolved.

**Explicitly stubbed / partially wired**
- ~~Expiry-date OCR camera capture not wired in item editor~~ — Fixed 24 Dec: both entry points auto-launch the camera now (see Change Log and To Do #11).
- OCR date/freshness parsing: only DD/MM/YYYY, DD-MM-YYYY, DD.MM.YYYY, YYYY-MM-DD and digit "X days/months" are recognized. No month names (Dec, Dezembro), no Portuguese keywords beyond CONSUMIR/VALIDADE/VALÁVEL (no "vencimento", "validade", "dentro de").
- Auto-applied barcode-lookup name has no confidence gate: a `checkName=true` source can overwrite the item name with a wrong/shop-style string on first scan before the user sees the lookup card. See To Do #12.
- `autoRestock` + old-client sync payload interaction (Gson default-value gap): flagged as a risk when the field was added, never actually tested end-to-end with a real serialized/deserialized payload. See To Do #13.
- CODABAR/PDF417 scanning: added to `BarcodeScannerOptions`, never scanned against a real medication/cosmetic/ID barcode. See To Do #14.

**UI / platform gaps**
- No TalkBack, large-text, or high-contrast pass on any screen.
- No orientation-change / process-death / back-stack UI tests.
- No locale/timezone edge-case tests beyond the EN/PT string pair; pt-PT strings are not native-reviewed.
- Scanner: no quantity input (always ±1 per scan), no undo of the last scan; "same as last expiry date" only lasts while the scanner screen stays open.
- "Today" does not roll over at midnight until some other state change forces a recomposition.
- Unassigned ("Undetermined") items are only reachable via search or the dedicated `/location/UNDETERMINED` route; there's no badge/count surfaced on Home itself.

**Infra**
- `app/debug.keystore` is now committed so CI and local builds share a signing cert (fix for the "not installed" bug, 24 Dec). This means the private key for this specific debug cert is in the repo — acceptable for a personal debug-only app, but would need a proper release keystore (kept outside the repo, injected via CI secret) before any real distribution.
- `versionCode` must be bumped by hand for every tag; nothing automates this, so it's easy to forget again (happened twice already — v1.0 through v1.0.6 all shared versionCode 1 or 2 before this was caught).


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
  api/         B2Api, OpenFoodFacts, UpcItemDb, BarcodeLookup, ImageSearch
  data/        AppSettings, SettingsManager, local/ (DAO, converters), model/, repository/
  data/sync/   SyncEngine, SyncLock, ItemMerger, B2CloudStore, RoomLocalStore, ImageSync, B2SyncManager
  data/recipe/ RecipeModels, IngredientCatalog, RecipeMatcher, RecipeShopping, StarterRecipes
  data/voice/  SpokenItemParser, SpokenDates, SpokenWords (EN/PT), VoiceIntake
  util/        IsoDate, ImageStorageUtil, TextRecognitionUtil (ML Kit OCR), SpeechInput
  worker/      AutoSync, SyncScheduler, SyncWorker, ExpiryNotificationWorker, ExpiryNotificationScheduler
  ui/, di/
app/src/test/java/  SyncFakes, 15 test files, 154 unit tests (all pass)
app/schemas/  up to 10.json (v8: locations/sub_locations; v9: sync columns; v10: soft delete, imageKey)
```

## 8. Update rule
After every change update this file: files changed, state, dependency/schema/layout changes. Edit sections in place; no narrative. One change-log line per session.

## 8. Change Log
- 28 Dec: **Bug fixes from user report: Cook false matches, silent unknown-barcode scan.** `data/recipe/IngredientCatalog.kt` whole-word alias matching had no way to tell "milk" the ingredient from "milk" as a flavour word on something else, so a "Milk Mouse" candy read as milk and a "Cashew-Peanut-Mix Honey & Salt" nut mix read as honey and salt. Fixed with `Ingredient.blockers`: normalized whole words that, if present, disqualify that ingredient from `bestMatch` entirely, even though an alias also matches. Added blocker word lists (`CANDY_WORDS`, `NUT_MIX_WORDS`, `NON_FOOD_WORDS`) and wired them onto `milk`, `butter`, `cheese`, `yogurt`, `salt`, `sugar`, `honey` — the dairy/sweetener ingredients most likely to appear as flavour words on snacks. Second bug: scanning an unrecognized barcode in the item editor jumped straight into the expiry-date OCR camera with the lookup running silently in the background (`ItemEditViewModel.lookupResult` already held `NotFound`/`Error`, but the form showing those states was `return@Scaffold`-ed away while the OCR camera was up) — no error was ever shown. `ItemEditScreen` now overlays the existing `lookup_not_found`/`lookup_failed` text on top of the OCR camera itself when the lookup comes back empty or errors, so the user is told the product is unknown while they can still scan the expiry date and fill in the name by hand afterwards. New test `RecipeCatalogTests.bestMatch_blockersPreventFalsePositivesOnFlavouredSnacks`. Build + 204 unit tests ✓; APK 85.1 MiB. versionCode 6, v1.0.11.
- 27 Dec: Release v1.0.10 (versionCode 5), tag `v1.0.10-schema11`; CI builds and publishes the APK.
- 27 Dec: **Add by voice + all barcode formats (To Do #19 partly, #20).** Mic button on Home opens `VoiceAddScreen`/`VoiceAddContent` (route `voice`, `VoiceAddViewModel`, `VoiceRowCard`). `util/SpeechInput` wraps Android `SpeechRecognizer` (en-US / pt-PT; may need a connection, depending on the phone). `data/voice/` is a rule-based EN/PT parser, no LLM: `SpokenItemParser` (names, counts), `SpokenDates` (dates, periods), `EnglishWords`/`PortugueseWords`, `VoiceIntake` (matches stock by name ignoring case, accents and a final "s"; falls back to the item's freshness period). Nothing is stored before Save, and every row needs a name and date. Added `RECORD_AUDIO` and a `<queries>` entry for the recognizer. Scanner uses `FORMAT_ALL_FORMATS`; `BarcodeLookupEngine` takes a `log` callback for unknown codes and failing catalogs. New tests: `SpokenItemParserTests` (10). Build + 203 unit tests ✓; APK 85.5 MiB. **Not tried on a device.**
- 26 Dec: **Picture search by name + editable category periods (planned points 16 & 18).** New `api/ImageSearch.kt`: `ImageSearchApiService` (absolute-URL Retrofit calls) + `ImageSearchService`, which asks Wikipedia first (page thumbnails, `en`/`pt` by app language) and Open Food Facts second, keeps the Wikipedia search order, drops Wikimedia's tracking parameters, and survives one source failing. The item editor gained a "Find pictures by name" button (disabled while the name is empty or a search runs) that fills the same picture grid the barcode lookup uses — the user picks one, nothing is applied automatically. Category freshness periods are now editable: `FreshnessDefaults.overrides` (category key to days) is kept current from DataStore by `LLMStockApplication`, `SettingsManager.categoryFreshDaysFlow` / `updateCategoryFreshDays` store them as `key=days` entries (damaged entries skipped), and the Freshness screen shows a period field per category with the built-in number as the hint. The Freshness screen and item editor now read the user's period before the built-in one. **The built-in numbers are still the app's own guesses** — the USDA FoodKeeper dataset could not be downloaded (403 on fsis.usda.gov), so "set from online" is not done. Wikimedia answers 403 to picture downloads without a real contact address, so `ApiModule.USER_AGENT` is now `LLMStock/1.0 (https://github.com/GuyInAThong/Stock-APP-LLM)`, the app provides a Coil `ImageLoader` with that header (`LLMStockApplication` now an `ImageLoaderFactory`), and `ImageSync` sends the same header when it downloads a web picture for B2 upload. New tests: `ImageSearchTests` (4). Build + 193 unit tests ✓; APK 85.5 MiB.
- 26 Dec: **Months option, manual expiry-scan button, expiry notifications.** `data/model/FreshPeriod.kt` converts between what the user types and the stored days (1 month = 30 d, 6 = 183, 12 = 365, via `(months*365+6)/12`); `Item.freshDays` still stores **days only**, so no schema or sync-format change. New `ui/components/FreshPeriodField.kt` (number field + days/months chips, shows "= N days" for months) replaces the plain field in both the item editor (`ExpirySection`) and the Freshness screen; it re-reads the saved value only when the item key changes, so a slow save can't overwrite newer typing. A period saved as whole months reopens as months (`daysToMonths` reverses the rounding for 1..120 months; other day counts stay days). `ExpirySection` also gained the "Scan expiry date" button (closes To Do #15) — it reuses `rescanExpiryOcr()`, so it works for typed-in items with no barcode. Expiry notifications (closes To Do #17): `ExpiryNotificationWorker` (Hilt worker) posts one summary from `expirySummary(items, today, leadDays)` which respects per-item `warnDays`, skips deleted/zero-quantity/undated stock, and cancels the notification when nothing is due; `ExpiryNotificationScheduler` runs it daily from the next 09:00 (`KEEP`) and immediately when the switch is turned on; Settings switch requests `POST_NOTIFICATIONS` on API 33+ and reports "blocked" when notifications are off system-wide; `AppSettings.expiryNotifications` (DataStore, default off, not synced); `drawable/ic_notification.xml` added. The worker localizes its text itself via `LocaleHelper`, since a worker has no Activity locale. Item editor keeps one `rememberScrollState` so the form returns to the same place after the camera closes. New tests: `FreshPeriodTests` (5), `ExpirySummaryTests` (3). Build + 189 unit tests ✓; APK 84.8 MiB. **Untested on a device: no notification has actually been seen, and the months field has not been used by hand.**
- 26 Dec: **Auto-date on save + camera cleanup (planned points 2 & 4).** `ItemEditUiState.withAutoEstimatedDates(today)` dates newly added undated units from `freshDays` when saving the editor, so filling in "Good for (days)" skips the manual expiry dialog (originalUntracked legacy stock stays undated). Barcode scanner now short-circuits to `addEstimatedUnit` (no OCR camera, no dialog) when a scanned item has `freshDays` set; also skips the OCR camera auto-launch in the item editor for the same case. `ItemEditScreen` no longer renders the form behind the OCR preview (`return@Scaffold` when `showExpiryOcrCamera`), so only one camera is bound at a time. `BarcodeScannerScreen` likewise removes the barcode preview while the OCR camera is open and rebinds it afterwards (likely cause of the freeze: the OCR preview unbound the barcode camera and nothing rebound it; **not yet confirmed on a device**). `CameraTextPreview` only: `providerHolder` + `onDispose { unbindAll() }`. Both previews: early return in the `addListener` callback when the executor is already shut down. The barcode preview accepts `startPaused` so it doesn't scan behind an open dialog. Barcode preview also re-applies `torchEnabled` on rebind so flash survives switching to the OCR camera and back. Added `BatchEditTests.freshDaysFilled_datesOnlyNewUndatedUnits` / `freshDaysBlank_stillRequiresADate`. Build + 181 unit tests ✓; APK 84.8 MiB.
- 24 Dec: **Expiry OCR now auto-launches on scan (closes To Do #11).** Extracted the camera-based OCR preview from `BarcodeScannerScreen` into a shared `ui/components/CameraTextPreview.kt` composable. Bulk stock scanner's Add mode now jumps straight into the OCR camera the moment a known barcode is scanned (`frameMode = FrameMode.EXPIRY_OCR` set immediately, no manual "Scan expiry date" tap needed first). Item editor's post-scan flow (`ItemEditViewModel.showExpiryOcrCamera`/`onExpiryOcrDetected`/`skipExpiryOcrCamera`/`rescanExpiryOcr`) now does the same: scanning a barcode in the item editor opens the OCR camera immediately; a found date pre-fills `AddUnitDateDialog`'s priority button, "Enter manually" or no-permission falls back to the dialog with blank/estimated options, and the dialog's "Scan expiry date again" re-opens the camera. Needed a second, OCR-specific camera permission launcher in `ItemEditScreen` since the existing one was hardcoded to take a photo on grant.
- 24 Dec: **Signing + versioning fix.** `app/build.gradle.kts` had `versionCode=1` unchanged since v1.0, so every CI-built release was rejected as an "update" by Android (same/lower versionCode blocks install). Also, CI generated a fresh debug keystore every run (different cert than local builds), which also blocks installing over an existing app. Fixed by committing `app/debug.keystore` (the dev machine's keystore) and wiring `signingConfigs.debug` to it in `build.gradle.kts`; `.gitignore` carries a `!app/debug.keystore` exception. versionCode now bumped manually per release (currently 3, v1.0.7).
- 24 Dec: **Barcode scan UX.** `ItemEditViewModel.onBarcodeScanned`/initial-barcode-arg path now auto-applies the first successful catalog lookup (name + image) instead of requiring a manual "Apply" tap; falls back to a translated "Product {barcode}" name when no catalog has one. Added error logging (`Log.e("BarcodeLookup", ...)`) for silent lookup failures. After any barcode scan in the item editor, `showExpiryScanDialog` now surfaces `AddUnitDateDialog` so the user is prompted for an expiry date (same dialog used by the stock scanner); its "Scan expiry date" button is wired but the actual OCR camera for this specific entry point is not (see To Do #4 — pre-existing limitation, not new). `BarcodeScannerScreen`'s ML Kit `BarcodeScannerOptions` now also recognizes `FORMAT_CODABAR` (common on medication) and `FORMAT_PDF417` (medical devices, ID-style barcodes), in addition to EAN-13/8, UPC-A/E, CODE-128/39, ITF, QR, DATA_MATRIX.
- 23 Dec: Undetermined location (items with no valid room surface on Home + item list), Cook menu runs on Dispatchers.Default and indexes stock once per rank call (regex pre-compiled, `bestMatch` pre-normalized), expiry-date OCR live scan in barcode scanner Add mode (CameraTextPreview composable, ExpiryOcrParser with month-name support), `AddUnitDateDialog` gains "Scan expiry date" button, `ItemEditScreen` gains "Undetermined" chip to unassign a room. 173 unit tests (19 new OCR parser tests).
- 22 Dec: per-room cloud databases, changelog, lock, three-way merge, soft delete, JPEG pictures, auto-sync, schema 10.
- 20 Dec: recipe domain + tests.
- 21 Dec 00:52: Cook UI (CookScreen, RecipeDetailScreen, CookPreferencesScreen, ViewModels). Cleaned: unused strings, legacy API, empty tests, theme imports. Schema 6. Build verified offline.
- 21 Dec 14:37: **GitHub + Releases setup.** Initialized git repo, 2 commits (initial + gitignore cleanup). APK moved from local to GitHub Releases. handoff.md updated with GitHub workflow. `.gitignore` enforces no APK in repo.

- 21 Dec 14:32: **OCR + auto-fill.** TextRecognitionUtil extracts dates (DD/MM/YYYY, YYYY-MM-DD, etc.) + freshness (X days/months) from ML Kit text recognition. AddUnitDateDialog shows recognizedDate as priority button. StockScanViewModel.recognizePackageText + updateItemFreshnessIfRecognized (preserves user override). BarcodeScannerScreen auto-calls freshness update in finishScan. Schema 7 adds indexes. Removed unused onRecognizeText button (camera frame capture future work). Added kotlinx-coroutines-play-services for Task.await. All tests pass. APK 88.6 MB.
- 21 Dec: user-defined rooms/spots replace the fixed enums; Locations screen + import; schema 8; tests updated (LocationImportTests replaces SubLocationTests).
- 21 Dec: room/spot B2 sync, schema 9, pt-PT fixes and plurals, JPGs removed from the repo and ignored.
