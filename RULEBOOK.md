# RULEBOOK

Read this before touching anything. It applies to every agent, every model, every tool.
Nothing here depends on which AI harness you are running in.

Companion docs:
- `Design Doc.pdf`   - why the app exists. Background only.
- `IMPLEMENTATION.md` - original technical plan. Use it for data model, folder layout, and pipeline shape.
                        Where this file disagrees with it, THIS FILE WINS.
- `ideas.txt`         - parked ideas. Not in scope. Do not implement anything from it.
- `tasks/`            - one spec per task. You only work on the task you were given.

---

## 1. What we are building

An Android app (Kotlin, Jetpack Compose, Room) for one person. It reads HDFC and Union Bank of India SMS,
extracts amount / merchant / direction with regex templates (Gemini for what they miss), categorizes them,
stores everything on the phone, and learns from the user's corrections.

## 2. v1 decisions (these override IMPLEMENTATION.md)

- Personal use, sideloaded. No Play Store rules apply. No per-brand battery guides.
- SMS is read DIRECTLY (RECEIVE_SMS + READ_SMS). Not via a notification listener.
  On first launch, backfill from the SMS inbox. On every launch, catch up from the last seen SMS.
- Extraction is HYBRID, and in this order: regex templates first, Gemini only for what they miss.
  Measured on 3,248 real HDFC messages, eight templates read ~97% of transactions for free.
  Union Bank of India: 12 templates read about 1,960 of the ~1,965 transaction shapes in a 2,096-message masked
  sample.
  A regex miss must never drop a message - it falls through to the model, which is the safety net.
  (This reverses an earlier "Gemini does everything" decision. The real corpus disproved it.)
- The capture filter - sender matches a bank in `AppConfig.BANKS` (case-insensitive substring: `HDFC`, `UNIONB`)
  AND body contains a money word - runs BEFORE the queue, so anything it drops is lost permanently.
  Keep it loose and let the downstream non-transaction filter do the real work. A tight gate here already
  cost 201 real transactions.
- Templates live in `app/src/main/assets/templates.json`, never hardcoded in Kotlin.
- Last-known device location is SAVED with every transaction. It is NOT sent to Gemini in v1.
- Offline queue + WorkManager stays exactly as described in IMPLEMENTATION.md.
- Money is paise in a Long. Always.
- Gemini API key: a key saved in Settings (AppPrefs, plain SharedPreferences, never logged) wins; else the gitignored
  `secrets.properties` value via BuildConfig.

## 3. Structure

Feature-first, single module, as in IMPLEMENTATION.md section 5, with these changes:
- `pipeline/capture/` holds the SMS receiver + inbox reader + filter + queue, not a notification listener.
- `pipeline/extraction/` has no RuleExtractor / RuleSet / RuleSetLoader. Only the Gemini extractor.
- Everything else stays.

Rules:
- One folder per feature or pipeline stage. Nothing else creates a folder.
- Max 2 levels of nesting below the package root.
- A file holds one main class plus its small private helpers. 20-200 lines. A 300-line file is
  fine if splitting it would make it harder to follow.
- Room entities live in `core/db/entity/`. DAOs live next to the feature that owns them.
- No repository layer. No use-case layer. Screens and pipeline talk to DAOs directly.
- All wiring happens in one place: `core/AppContainer.kt`. Plain constructors. No DI framework.

## 4. Code rules

SIMPLE BEATS CLEVER. A slightly slower app with obvious code is the goal.

- If a plain loop works, do not use recursion, nested lambdas, or a chain of operators.
- If a plain `if` works, do not build a sealed hierarchy or a strategy pattern.
- Guard clauses first. `if (bad) return` at the top. Never nested if/else towers.
- Functions are short (10-40 lines), do one thing, and are named with a verb: `readInbox`, `enqueueMessage`, `categorizeMerchant`.
- 1-3 parameters for functions. If you need more, pass a small data class. Constructors of wiring
  classes (things built once in AppContainer) may take as many collaborators as they need.
- Anything that can fail returns a result, not an exception. Use one shape across the project:
  a sealed `Result`-style type with Success(data) and Failure(reason). Callers check it and return early.
- Wrap I/O and network in try/catch at the boundary where it happens. Do not let exceptions travel upward.
- No frameworks beyond: Compose, Room, WorkManager, OkHttp, kotlinx-serialization. No Hilt, no Retrofit, no Koin.
- Every tunable number and list (keywords, timeouts, limits, model name) lives in `core/config/AppConfig.kt`.
  No magic numbers inline. Secrets never go in AppConfig.
- Enum-like columns are stored as String. No Room TypeConverters.
- Nothing may crash the app when a piece is missing: no API key, no internet, no location permission,
  empty inbox. Each of these degrades to "log it and carry on."

## 5. Comment rules

One short line above a block. Say WHAT it does, HOW, and WHY - in that order, only what is not obvious.

    // extract sms, run keyword filter and store in queue for categorization

- Roughly one comment per 20-30 lines. More is noise.
- Multi-step functions: number the steps. `// Step 1: ...`, `// Step 2: ...`
- Trailing inline comments only for a single non-obvious line. `// no-op if already closed`
- No file headers. No KDoc paragraphs. No @param / @return tags. No commented-out code. Ever.
- A comment that restates the code is deleted. `// increment counter` above `count++` is a violation.

## 6. Naming

- `camelCase` variables and functions, `PascalCase` classes, `SCREAMING_SNAKE` constants.
- Spell things out: `merchantName`, not `mName`. `transactionDao`, not `txDao`.
- Booleans read as questions: `isOnline`, `needsReview`, `hasReference`.
- Entities end in `Entity`, DAOs in `Dao`, screens in `Screen`, view models in `ViewModel`.

## 7. Logging

- Log with a per-file `TAG` constant.
- NEVER log an SMS body, a merchant name, an amount, a location, or an API key. Log lengths, ids, counts, and outcomes.
- Log every failure once, at the place it is caught. Do not log the same failure at three levels.

## 8. Tests

Keep them few and useful. They exist so a verifier can prove a task works without a phone.
- Unit tests only for: money parsing and formatting, the SMS filter, the pipeline's decision logic (using in-memory fakes for DAOs, network, and Gemini), and pure display functions that make no Compose or Android calls (formatting, filtering, grouping).
- Also allowed: ViewModel tests using the same in-memory fakes, and schema checks that read the exported `app/schemas` JSON and the migration SQL as plain text (no device, no Room runtime). They guard the user's data.
- No UI tests. No instrumented tests.
- A test file mirrors the file it tests: `MessagePipeline.kt` -> `MessagePipelineTest.kt`.

## 9. Task protocol

Every task is a file in `tasks/`. It states: goal, files to create or touch, what each function does and why,
what is explicitly out of scope, and the "done when" checklist.

Implementer:
1. Read this file, then the task file, then only the parts of IMPLEMENTATION.md the task points to.
2. Touch only the files the task lists. If you must touch something else, stop and say so in your report.
3. Build must pass: `gradlew assembleDebug`. Tests must pass: `gradlew test`.
4. Finish with a short report: what was built, what was skipped and why, anything the verifier should look at.

Verifier (a fresh agent that did not write the code):
1. Run the build and the tests. If either fails, the task is not done. Report and stop.
2. Read every file the task listed against sections 3-7 of this file. Quote each violation with file and line.
3. Check the "done when" list item by item.
4. Report: PASS, or FAIL with a numbered list. No fixes - the verifier never edits code.

## 10. Forbidden

- Writing code outside the files your task lists.
- Implementing anything from `ideas.txt`.
- Hardcoding an extraction pattern in Kotlin. Templates belong in `templates.json`.
- Tightening the capture filter so that a real transaction can be dropped before the queue.
- Float or Double for money.
- Logging message contents.
- Adding a dependency not listed in section 4.
- A comment longer than one line, except numbered steps.
- Clever code where dumb code works.
- A hardcoded colour outside `core/ui/theme/DesignTokens.kt`: no `Color(0x...)` hex and no named `Color.Gray`-style constant anywhere else.
  Exception: launcher-icon and window XML (`res/drawable/ic_launcher_*.xml`, `res/values*/colors.xml`) may hold hex
  values; each must copy a DesignTokens constant.

## 11. UI design

The source is `design-handoff/version 4/` (HANDOFF.md, pics/*.png, screens/*.dc.html and their *Dark.dc.html twins, as markup).
Versions 1 to 3 are superseded.

- Tokens live in ONE file: `core/ui/theme/DesignTokens.kt`. `Theme.kt` maps them into the Material colour scheme
  (every role set, so no Material default purple leaks) plus `LocalExtraColors` for the few tokens Material has no role for.
- Screens read colours from `MaterialTheme.colorScheme` or `LocalExtraColors.current` only, and text styles from `MaterialTheme.typography`.
- Light and dark. The first launch takes the phone's theme; after that the Settings day/night switch decides
  (AppConfig.THEME_LIGHT / THEME_DARK). There is no "follow the system" option.
  No dynamic (wallpaper) colour.
- Both palettes live in DesignTokens.kt (dark tokens prefixed DARK_). Theme.kt builds one ColorScheme and one
  ExtraColors per theme, every role set.
- Green has two jobs: `colorScheme.primary` is a FILL (buttons, active chips, user bubble, switch track);
  `LocalExtraColors.current.greenText` is green used as TEXT or an ICON. Never use `primary` for text or icons.
- The spending card and tag overview card use `heroFill` / `onHero` / `onHeroSecondary` (green in light, slate in dark).
- White overlays (`rgba(255,255,255,a)`) start from `overlay`, never from `onPrimary`, which is dark in dark mode.
- Font: Inter is optional. `AppFontFamily` in `Type.kt` uses the Inter files in `res/font` when they are present and
  `FontFamily.SansSerif` when they are not; it is a one-line swap (see tasks/10). Never download fonts without the user's approval.
- HANDOFF pixel values win over Material defaults. Design px map 1:1 to dp and sp.
- Compose naming conventions are intentional exceptions to section 6: `LocalExtraColors`, PascalCase icon vals (`LineIcons.ChevronLeft`), `AppTypography`, `AppFontFamily`.
- Hidden, not stubbed: a control whose target screen does not exist yet is not shown at all. No dead buttons, no "coming soon".
- Superseded by the version 2 design (task 10): task 07's "no Cards, one continuous list" (days are cards now);
  task 07's "untagged looks normal: no badge, no count" (dashed Untagged pill, and a count on the Untagged chip for the
  current month only; still no Chat badge); task 09's "debits plain" (debits are signed `−₹1,299`, credits `+₹600`).
