# Task 15 - Compare with balances (roadmap phase 6)

Read `RULEBOOK.md` first, then `tasks/ROADMAP.md` (phase 6), then `tasks/11-schema-and-transaction-screen.md`
(BINDING decisions 1, 3, 4 and 6, and the `MonthBalanceEntity` / `BalanceSnapshotEntity` shapes). Design:
`design-handoff/version 2/HANDOFF.md` (section 4, "Compare with balances", and "Core logic"),
`design-handoff/version 2/screens/Balance.dc.html` (the markup reference for every number below),
`design-handoff/version 2/pics/Compare with balances (optional).png`, and lines 79-82 of
`screens/Main.dc.html` (the spending card's compare row). `design-handoff/` is untracked. Read it from the main
checkout `C:\Users\ADMIN\Desktop\project` and never edit it.

Depends on: phase 2 (task 11) merged and green. Build order is 2 -> 3 (chat, cash rows) -> 4 -> 5 (recurring)
-> **6 (this task)** -> 7. Nothing here needs phases 3, 4 or 5, but each one changes files this task also edits
(`MessagePipeline.kt`, `TransactionsScreen.kt`, `AppNavHost.kt`, `AppConfig.kt`, `AppPrefs.kt`). **Read the
current file before you edit it.** The snippets below show only the lines this task adds or changes. Never undo
another phase's lines to make a snippet fit.

Paths below are relative to `app/src/main/java/com/aryan/expensetracker/` (main) and
`app/src/test/java/com/aryan/expensetracker/` (test), unless they start with `app/`.

**Personal data rule.** `app/src/test/resources/samples.json` is the user's real bank SMS and is gitignored.
Never open, print, copy or grep it, and never call `loadSampleCorpus()` in this task. Every test string here is
synthetic. Real coverage is measured on the phone (see "Device check").

## BINDING decisions (these override anything below that seems to disagree)

1. **No schema change.** `month_balances` and `balance_snapshots` already exist (task 11, unit 1). This task
   adds DAOs and accessors only. Adding an abstract DAO accessor to `AppDatabase` does not change the schema.
   `git diff app/schemas` must be empty after every unit. If a column seems to be missing, stop and ask. Never
   add a `Migration`.
2. **The balance step in the pipeline.** It goes in `MessagePipeline.runSteps`, **after Step 1** (the
   processed-message check) and **before Step 2** (`nonTransactionFilter`). It has to come before Step 2: the
   `"balance"` marker sends every balance alert to `ignore()`, so a step after it would never see one.
   - It records a snapshot and carries on. It never returns or changes a `PipelineOutcome`: a pure balance
     alert still ends `Ignored` through the existing Step 2. A transaction SMS that also carries `Avl bal`
     still saves its transaction as before.
   - It cannot fail a message. `SnapshotBalanceRecorder.record` catches everything itself.
   - It is idempotent. The unique index on `balance_snapshots.messageHash` plus `OnConflictStrategy.IGNORE`
     means a message processed twice (for example after `WaitForNetwork`) stores one snapshot.
   - **Independent of phase 5.** Phase 5's notice parser runs inside the ignore path ("before the message is
     marked ignored"), which is after Step 2. The two steps never see each other's data and never decide an
     outcome for each other. If phase 5's step is already in `MessagePipeline`, leave it exactly where it is
     and add only the one call line and the one constructor parameter below. If it is not there yet, the same
     two lines work unchanged.
   - `AppConfig.NON_TRANSACTION_MARKERS` keeps `"balance"`. A balance is never a transaction.
3. **Balance templates sit under their own top-level key, `balanceTemplates`, in `templates.json`.** They never
   go in the `templates` array, because everything in that array goes to `RegexExtractor`, which turns a match
   into a transaction draft. Both `Json` instances use `ignoreUnknownKeys = true`, so `loadTemplates` never
   sees the new key. Phase 5 adds a different sibling key. `MessageTemplate.kt` and `RegexExtractor.kt` are
   not touched.
4. **The inbox rescan does not use the queue.** Every past balance SMS already has an `IGNORED` row in
   `processed_messages`, and `MessageCapture` skips those, so re-reading the inbox through capture would
   store nothing.
   - `InboxBalanceScan` reads the SMS inbox cursor itself, from HDFC senders only, and runs only
     `BalanceReader`.
   - It hashes with the same `hashMessage(sender, body)` as capture, so a scan and the live pipeline dedupe
     on one unique index.
   - It never writes `pending_messages`, `processed_messages` or `transactions`.
   - It runs each time the Balance screen opens, over the last `AppConfig.BALANCE_SCAN_DAYS`. That costs one
     query on IO, and it means a template fix is picked up with no reset step. Its logged counts are the
     coverage check.
5. **The per-account math.** These are pure functions in `BalanceMath.kt`:
   - **Which account a row belongs to.** `entrySource == CASH` means cash. Every other row is bank, including
     `isManual` rows.
   - **SPENT rows count their full `amountPaise`.** Never `yourSharePaise`, `spentPaiseOf` or
     `sumSpentPaise`: the balance moved by the whole amount, whoever owes a share of it.
   - **RECEIVED rows** count their full `amountPaise`.
   - **TRANSFER rows** move money between the two accounts, whatever their `entrySource`.
     `BANK_TO_CASH` (and a null `transferDirection`, the same convention as `typeLabelOf` in task 11) is
     money out of bank and into cash. `CASH_TO_BANK` is the reverse.
   - **The formula.** `actually spent = start + received + transfers in - transfers out - now`.
     `gap = actually spent - logged spent`. The gap is "Not logged" when above 0, "Over-logged" when below 0,
     and "All matched" when 0.
   - **The window.** Rows count only when `afterMillis < occurredAt <= untilMillis`.
     - By default the window is the month start up to `min(now, month end)`.
     - **Bank window.** When the bank start figure came from an SMS, `afterMillis` is that snapshot's
       `observedAt`. When the bank now figure came from an SMS, `untilMillis` is that snapshot's `observedAt`.
       So a balance that is a few days old is compared against exactly the rows it covers.
     - **Cash** is always typed, so it always uses the default window.
6. **Snapshot prefill.** Only the bank figures prefill. Cash is always typed.
   - **Bank start** is the latest snapshot before the month start, used only if it is at most
     `AppConfig.BALANCE_START_MAX_AGE_MS` older than the month start. Otherwise the field stays blank.
   - **Bank now** is the latest snapshot inside the month. If there is none, the field stays blank.
   - **Precedence.** SMS fills only a blank field, or refreshes a field that SMS filled earlier. A saved or
     typed figure always wins.
   - **Saving.** A field that still holds an SMS value is saved as `null`, so the next visit refills it from
     the newest SMS. Only what the user typed (or saved before) is stored.
7. **The month.** The screen opens for the month the Log is showing (`balances/{month}`, `"2026-12"`). A past
   month labels its "now" fields `End of Nov (₹)`.
8. **Without cash rows** (phase 3 not built, or the user never logged cash), the cash card still shows and
   still computes. Logged is `₹0`, and actually spent is `start - now`, plus any SMS row the user re-typed as a
   `BANK_TO_CASH` transfer. That is honest: none of that cash spending is logged. The cash result box reads
   "Fill both to compare" until both cash fields hold an amount.
9. **Reminder.** WorkManager cannot fire on a date, so this is a daily periodic job (`KEEP`) that posts once
   per month, on the 1st or within `AppConfig.BALANCE_REMINDER_GRACE_DAYS` after it if the phone was off.
   - Turning the toggle off cancels the job.
   - The toggle applies at once and is stored in `AppPrefs`, not `month_balances`.
   - On API 33 and up, turning it on asks for `POST_NOTIFICATIONS`. If the user denies, the toggle stays on and
     the worker silently skips posting. No error and no nag.
   - The notification names no amount.
10. **Hidden, not stubbed.** The compare row is unhidden in unit 4, the same unit that makes its screen
    reachable. The reminder row appears in unit 5, the same unit that makes it work. Before unit 4 nothing in
    this task is visible.
11. **New colour.** The switch's off track `#C9D1B5` (Balance.dc.html, `track`) becomes `DesignTokens.TRACK_OFF`
    and `LocalExtraColors.current.trackOff`. No other new colour. The compare row's divider is
    `colorScheme.onPrimary.copy(alpha = AppConfig.CARD_DIVIDER_ALPHA)`, not a hex.
12. **Logging.** Never log a balance, an amount, a body or an account tail. Log ids, counts and outcomes only.
13. New screen files live in `feature/balances/`, a new feature folder. DAOs for the two balance tables live
    there too (RULEBOOK section 3).
14. **`BalancesViewModel` is treated as a wiring class** for RULEBOOK section 4's parameter count. It takes
    six collaborators in unit 3 and seven in unit 5, built once in its factory from `AppContainer`, the same
    way `TransactionsViewModel` already takes four. Every other new function keeps to 1-3 parameters.

## Goal

The user can open "Compare with balances · optional" from the spending card, see bank balances read from
their bank SMS where one exists, type the rest (rupees, through `parseAmountToPaise`), and see per account how
much they actually spent against how much they logged. The figures are saved per month. The user can also ask
to be reminded on the 1st. If the screen is never used, nothing else in the app changes.

## In scope

- The `balanceTemplates` key in `templates.json`, plus `BalanceReader`, `BalanceSnapshotDao` and the pipeline
  balance step.
- `InboxBalanceScan` and its logged coverage counts.
- Pure functions: windows, flows, comparison, form, prefill, labels and hints, and the reminder rule.
- `MonthBalanceDao`, `BalancesViewModel`, the Balance screen, the route, and the compare row on the spending card.
- The "Remind me on the 1st" toggle: a WorkManager periodic job, a notification, and `POST_NOTIFICATIONS`.

## Out of scope (do not build)

- Any migration or entity change. Changing `NON_TRANSACTION_MARKERS` or `MONEY_WORDS` (see open question 3).
- Filters (phase 7), recurring charges or notice parsing (phase 5), chat or cash entry (phase 3), the tag
  summary (phase 4).
- Showing any balance on the Log screen. The design says no balances there.
- More than one bank account (HANDOFF lists it as not designed). Editing or deleting snapshots. Prefilling
  cash from last month.
- A notification tap that deep-links to the Balance screen. The tap opens the app.
- Auto-typing ATM withdrawals as transfers (task 11, open question 1 still holds).
- Any UI or instrumented test.

## Work units

| Unit | What | Depends on |
|---|---|---|
| 1 | Balance template, `BalanceReader`, snapshot DAO, pipeline step | - |
| 2 | Pure math, form, prefill and text functions | 1 |
| 3 | `MonthBalanceDao`, `InboxBalanceScan`, `BalancesViewModel` | 2 |
| 4 | Balance screen, route, compare row unhidden | 3 |
| 5 | Remind me on the 1st: worker, notification, permission, toggle | 4 |

Run the units one at a time, in order, in the main checkout. Every unit must leave `gradlew.bat assembleDebug`
and `gradlew.bat test` green. Touch only the files each unit lists. Units 1-3 change nothing visible.

---

## Unit 1 - Reading balances from SMS

### Files
```
main  app/src/main/assets/templates.json              EDIT  add the top-level "balanceTemplates" array
main  core/config/AppConfig.kt                         EDIT  BALANCE_HINT_WORDS
main  pipeline/extraction/BalanceReader.kt             NEW   loader + reader, pure
main  feature/balances/BalanceSnapshotDao.kt           NEW
main  pipeline/BalanceRecorder.kt                      NEW   fun interface + SnapshotBalanceRecorder + snapshotOf
main  pipeline/MessagePipeline.kt                      EDIT  one constructor parameter, one call in runSteps
main  core/db/AppDatabase.kt                           EDIT  balanceSnapshotDao() accessor
main  core/AppContainer.kt                             EDIT  read the asset once, build reader + recorder, pass it
test  pipeline/extraction/ExtractionFixtures.kt        EDIT  realBalanceTemplates()
test  pipeline/extraction/BalanceReaderTest.kt         NEW
test  pipeline/PipelineFakes.kt                        EDIT  FakeBalanceSnapshotDao
test  pipeline/MessagePipelineTest.kt                  EDIT  pass a real recorder; balance-step tests
```
`MessageProcessingWorkerTest.kt` builds `MessagePipeline` positionally. The new parameter has a default, so
that file compiles untouched. Do not edit it.

### templates.json
Add a sibling of `"templates"`, after it. Change nothing inside `"templates"`.
```json
  "balanceTemplates": [
    {
      "id": "avl_bal",
      "pattern": "(?is)a/c\\s*(?<acct>[\\w*]+).*?\\bavl\\.?\\s*bal(?:ance)?\\s*(?:is|:|-)?\\s*(?:INR|Rs\\.?)\\s*(?<balance>[\\d,]+(?:\\.\\d{1,2})?)"
    },
    {
      "id": "available_balance",
      "pattern": "(?is)available\\s+bal(?:ance)?\\s+(?:in|for)\\s+(?:your\\s+)?(?:HDFC\\s+Bank\\s+)?a/c\\s*(?<acct>[\\w*]+).*?\\bis\\s+(?:INR|Rs\\.?)\\s*(?<balance>[\\d,]+(?:\\.\\d{1,2})?)"
    }
  ]
```
Rules for any balance pattern, now or later:
- It must have a named group `balance` that captures digits, commas and an optional decimal part only.
- It must require `a/c` wording, so a credit card's "Avl Lmt" (available limit) is never read as a bank
  balance.
- `acct` is optional. It is stored as the last `AppConfig.ACCOUNT_TAIL_LENGTH` characters.

**These two patterns are guesses written against synthetic strings.** The builder has not seen a real balance
SMS and must not try to. The device count in "Device check" is the real test. If it shows misses, the user can
read their own messages on the phone and a later change adds a pattern. No Kotlin changes are needed for that.

### AppConfig.kt (add)
```kotlin
// words that suggest a message carries a balance; used only to count how many the balance templates miss
val BALANCE_HINT_WORDS: List<String> = listOf("balance", "avl bal", "avl. bal", "bal:")
```

### BalanceReader.kt (pipeline/extraction; `android.util.Log` only in the loader, as in `MessageTemplate.kt`)
```kotlin
package com.aryan.expensetracker.pipeline.extraction

private const val TAG = "BalanceReader"
private const val GROUP_BALANCE = "balance"
private const val GROUP_ACCOUNT = "acct"

// what a balance sms said: the balance and, when the text names it, the account it belongs to
data class BalanceReading(val balancePaise: Long, val accountTail: String?)

data class BalanceTemplate(val id: String, val pattern: Pattern)

@Serializable
private data class BalanceTemplateJson(val id: String, val pattern: String)

// its own view of templates.json: only the balanceTemplates key, so the transaction templates never see these
@Serializable
private data class BalanceTemplateFileJson(val balanceTemplates: List<BalanceTemplateJson> = emptyList())

// compiles the balance templates once at startup; a bad file is an empty list and a bad pattern is skipped
fun loadBalanceTemplates(fileContents: String, json: Json): List<BalanceTemplate>

class BalanceReader(private val templates: List<BalanceTemplate>) {

    // first template that yields a sane amount wins; null when the text carries no balance we can read
    fun read(body: String): BalanceReading? {
        for (template in templates) {
            val matcher = template.pattern.matcher(body)
            if (!matcher.find()) continue
            val balancePaise = parseAmountToPaise(groupOrNull(matcher, GROUP_BALANCE) ?: continue) ?: continue
            if (balancePaise < 0) continue
            val accountTail = groupOrNull(matcher, GROUP_ACCOUNT)?.takeLast(AppConfig.ACCOUNT_TAIL_LENGTH)
            return BalanceReading(balancePaise, accountTail)
        }
        return null
    }
}
```
- `loadBalanceTemplates` copies the shape of `loadTemplates`: try to decode (on failure, `Log.e` the exception
  class and return an empty list), then compile each pattern in a plain loop, skip and log a
  `PatternSyntaxException` by id, and log `"loaded X of Y balance templates"`.
- `groupOrNull` and `hasGroup` are private copies of the two helpers at the bottom of `RegexExtractor.kt`
  (six lines). They are copied because `RegexExtractor.kt` stays untouched (decision 3).
- Imports: `AppConfig`, `parseAmountToPaise`, `java.util.regex.Matcher`, `Pattern`, `PatternSyntaxException`,
  `kotlinx.serialization.Serializable`, `kotlinx.serialization.json.Json`, `android.util.Log`.

### BalanceSnapshotDao.kt (feature/balances)
```kotlin
@Dao
interface BalanceSnapshotDao {

    // one snapshot per sms: the unique messageHash index turns a second sighting into a no-op (-1)
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(snapshot: BalanceSnapshotEntity): Long

    // the newest balance seen before a moment; a flow, so a scan that lands later refills the screen
    @Query("SELECT * FROM balance_snapshots WHERE observedAt < :before ORDER BY observedAt DESC LIMIT 1")
    fun observeLatestBefore(before: Long): Flow<BalanceSnapshotEntity?>
}
```

### BalanceRecorder.kt (pipeline)
```kotlin
package com.aryan.expensetracker.pipeline

private const val TAG = "BalanceRecorder"

// the pipeline's side step for balances; it never decides what a message is
fun interface BalanceRecorder {
    suspend fun record(message: PendingMessageEntity)
}

// one row for balance_snapshots; the scan and the live pipeline build it the same way so they dedupe on the hash
fun snapshotOf(messageHash: String, reading: BalanceReading, observedAt: Long): BalanceSnapshotEntity =
    BalanceSnapshotEntity(
        messageHash = messageHash,
        accountTail = reading.accountTail,
        balancePaise = reading.balancePaise,
        observedAt = observedAt,
        capturedAt = System.currentTimeMillis(),
    )

class SnapshotBalanceRecorder(
    private val balanceReader: BalanceReader,
    private val balanceSnapshotDao: BalanceSnapshotDao,
) : BalanceRecorder {

    // a failure here is logged and swallowed, so a balance can never cost the user a transaction
    override suspend fun record(message: PendingMessageEntity) {
        try {
            val reading = balanceReader.read(message.body) ?: return
            val id = balanceSnapshotDao.insert(snapshotOf(message.messageHash, reading, message.receivedAt))
            if (id > 0) Log.i(TAG, "message ${message.id} stored balance snapshot $id")
        } catch (error: Exception) {
            Log.e(TAG, "message ${message.id} balance snapshot failed: ${error.javaClass.simpleName}")
        }
    }
}
```
`observedAt` is the SMS arrival time. The balance is "as of when the bank sent it", and `RegexExtractor`'s date
parsing stays private.

### MessagePipeline.kt
Add the parameter **last** in the constructor. Phase 5 (task 14) adds
`private val chargeRecorder: ChargeRecorder? = null` as its last parameter. If that is already there, put this
one after it, so `AppContainer` passes the balance recorder last.
```kotlin
    // balance snapshots are a side record; the default does nothing, so tests that do not care need no change
    private val balanceRecorder: BalanceRecorder = BalanceRecorder {},
```
In `runSteps`, insert between Step 1 and Step 2. Keep the existing step numbers: a "1b" avoids renumbering
lines that phase 5 may also touch.
```kotlin
        // Step 1b: a balance in the text is stored on the side; this never decides what the message is
        balanceRecorder.record(message)
```
Nothing else in the file changes.

### AppDatabase.kt
Add `abstract fun balanceSnapshotDao(): BalanceSnapshotDao` (import from `feature.balances`). Do not change
the entity list or the version.

### AppContainer.kt
- Read the asset once: `private val templatesText: String = readTemplatesAsset(context)`. `templates`
  becomes `loadTemplates(templatesText, json)`. Phase 5 (task 14, `AppContainer.kt`) makes this same change.
  If `templatesText` already exists, reuse it and do not add a second one.
- Add:
```kotlin
    val balanceSnapshotDao: BalanceSnapshotDao = database.balanceSnapshotDao()
    val balanceReader: BalanceReader = BalanceReader(loadBalanceTemplates(templatesText, json))
```
- Pass `SnapshotBalanceRecorder(balanceReader, balanceSnapshotDao)` as the last argument to `MessagePipeline(...)`.
  The DAO line goes with the other DAOs, and the reader goes after `regexExtractor`. Both must be declared
  before `messagePipeline`, because Kotlin property initialisers run in order.

### Tests
`ExtractionFixtures.kt` (add, same path fallback as `realTemplates()`):
```kotlin
// the balance templates from the shipped asset, so a test never passes against a stale copy
fun realBalanceTemplates(): List<BalanceTemplate>
```
Factor the file lookup into a private `templatesFileText()` that both functions use.

`FakeBalanceSnapshotDao` (in `PipelineFakes.kt`) must **re-emit**: unit 3's ViewModel test depends on it.
```kotlin
class FakeBalanceSnapshotDao : BalanceSnapshotDao {
    private val state = MutableStateFlow<List<BalanceSnapshotEntity>>(emptyList())
    val snapshots: List<BalanceSnapshotEntity> get() = state.value
    var shouldFailInsert: Boolean = false

    override suspend fun insert(snapshot: BalanceSnapshotEntity): Long {
        if (shouldFailInsert) throw IllegalStateException("insert failed")
        if (state.value.any { it.messageHash == snapshot.messageHash }) return -1L
        val id = state.value.size + 1L
        state.value = state.value + snapshot.copy(id = id)
        return id
    }

    override fun observeLatestBefore(before: Long): Flow<BalanceSnapshotEntity?> =
        state.map { list -> list.filter { it.observedAt < before }.maxByOrNull { it.observedAt } }
}
```

`BalanceReaderTest` (synthetic strings only; reader built from `realBalanceTemplates()`):
- `"Rs.500.00 debited from HDFC Bank A/c XX1234 on 05-12-26. Avl bal: INR 12,345.67"` gives `1_234_567`, tail `"1234"`.
- `"Available Balance in HDFC Bank A/c XX1234 as on 05-12-26 is Rs.24,500.00"` gives `2_450_000`, tail `"1234"`.
- `"Spent Rs.250.00 From HDFC Bank Card x1234 At Some Shop On 2026-12-05:10:30:00. Avl Lmt: Rs.50,000"` gives null.
- `"Your A/c XX1234 balance is low"` gives null. `"123456 is your OTP. Do not share it."` gives null.
- The task 11 credit literal (`upi_credit`, amendment A4) gives null.
- `loadBalanceTemplates("", json)` is empty. `loadBalanceTemplates("""{"templates":[]}""", json)` is empty. A
  file with one pattern `"(?<balance>[\\d"` (unclosed) and one valid pattern loads 1.
- `realTemplates()` holds no id from `realBalanceTemplates()` (the keys stay apart). Do not assert the size of
  `realTemplates()`: another phase may add to that array.

`MessagePipelineTest` (edit `buildPipeline` to pass
`SnapshotBalanceRecorder(BalanceReader(realBalanceTemplates()), balanceSnapshotDao)` last, with
`private val balanceSnapshotDao = FakeBalanceSnapshotDao()`):
- A pure balance alert (`"Available Balance in HDFC Bank A/c XX1234 as on 05-12-26 is Rs.24,500.00"`) ends
  `Ignored`. It leaves no transaction row and exactly one snapshot, with `balancePaise == 2_450_000`,
  `messageHash` equal to the message's, and `observedAt == receivedAt`. It is still recorded `IGNORED` in
  `processedMessageDao`.
- `"Rs.500.00 debited from HDFC Bank A/c XX1234 on 05-12-26. Avl bal: INR 12,345.67"` while offline gives
  `WaitForNetwork` and one snapshot. Processing it again gives still one snapshot.
- `sentMessage("250.00", "1234")` saves its transaction and stores no snapshot.
- With `balanceSnapshotDao.shouldFailInsert = true`, the balance alert still ends `Ignored`, not `Failed`.

### Done when
- [ ] `"balance"` is still in `NON_TRANSACTION_MARKERS`. `MessageTemplate.kt`, `RegexExtractor.kt` and
      `MessageProcessingWorkerTest.kt` are untouched.
- [ ] In `runSteps`, the `balanceRecorder.record` call sits after the processed check and before
      `nonTransactionFilter`. Its result is not used, and `record` contains no `return` of a `PipelineOutcome`.
- [ ] No new log line contains a balance, an amount, a body or a tail.
- [ ] `git diff app/schemas` is empty. No `Migration` is added.
- [ ] Build and tests green.

---

## Unit 2 - Pure functions: math, form, text

None of these files imports `androidx.compose` or `android.`.

### Files
```
main  core/config/AppConfig.kt                  EDIT  BALANCE_START_MAX_AGE_MS
main  core/money/Money.kt                       EDIT  formatGroupedAmount, formatRupeesWithMinus
main  feature/balances/BalanceMath.kt           NEW   bounds, windows, flows, comparison
main  feature/balances/BalanceForm.kt           NEW   fields, origins, prefill, entity conversion
main  feature/balances/BalanceText.kt           NEW   labels, hint, result text, month argument
test  core/money/MoneyTest.kt                   EDIT
test  feature/balances/BalanceMathTest.kt       NEW
test  feature/balances/BalanceFormTest.kt       NEW
test  feature/balances/BalanceTextTest.kt       NEW
```

### AppConfig.kt (add)
```kotlin
// a bank balance this much older than the 1st is too stale to stand in for "start of month"
const val BALANCE_START_MAX_AGE_MS: Long = 3L * 24 * 60 * 60 * 1000
```

### Money.kt (add; nothing existing changes)
```kotlin
// "24,500" or "24,500.50": a figure for a text field whose label already says ₹
fun formatGroupedAmount(paise: Long): String = formatRupees(paise).removePrefix(AppConfig.CURRENCY_SYMBOL)

// a figure that can honestly be negative, such as money that grew with no logged reason
fun formatRupeesWithMinus(paise: Long): String {
    if (paise < 0) return "$MINUS_SIGN${formatRupees(paise)}"
    return formatRupees(paise)
}
```

### BalanceMath.kt
```kotlin
package com.aryan.expensetracker.feature.balances

// the month as epoch millis: start inclusive, end exclusive, in the phone's zone like the Log
data class MonthBounds(val startMillis: Long, val endMillis: Long)

// rows count when afterMillis < occurredAt <= untilMillis
data class BalanceWindow(val afterMillis: Long, val untilMillis: Long)

enum class Account { BANK, CASH }

data class AccountFlows(
    val receivedPaise: Long,
    val transferInPaise: Long,
    val transferOutPaise: Long,
    val loggedSpentPaise: Long,
)

data class AccountFigures(val startPaise: Long?, val nowPaise: Long?)

data class AccountResult(val actuallySpentPaise: Long, val loggedPaise: Long, val gapPaise: Long)

data class BalanceResults(val bank: AccountResult?, val cash: AccountResult?)

data class CompareInput(
    val form: BalanceForm,
    val rows: List<TransactionEntity>,
    val bounds: MonthBounds,
    val nowMillis: Long,
)

fun monthBoundsOf(month: YearMonth): MonthBounds =
    MonthBounds(monthStartMillis(month), monthStartMillis(month.plusMonths(1)))

// the whole month so far: everything from the 1st up to now, or to the last instant of a past month
fun defaultWindowOf(bounds: MonthBounds, nowMillis: Long): BalanceWindow =
    BalanceWindow(bounds.startMillis - 1, minOf(nowMillis, bounds.endMillis - 1))

// a bank figure read from sms is exact at its own moment, so the rows are trimmed to that moment
fun bankWindowOf(form: BalanceForm, bounds: MonthBounds, nowMillis: Long): BalanceWindow {
    val default = defaultWindowOf(bounds, nowMillis)
    val after = form.bankStart.observedAt ?: default.afterMillis
    val until = form.bankNow.observedAt ?: default.untilMillis
    return BalanceWindow(after, until)
}

// cash rows are cash, everything else (sms and manual bank entries) is the bank account
fun accountOf(row: TransactionEntity): Account =
    if (row.entrySource == AppConfig.ENTRY_CASH) Account.CASH else Account.BANK

// Step 1: skip rows outside the window, Step 2: transfers move money between accounts, Step 3: full amounts
fun flowsOf(rows: List<TransactionEntity>, account: Account, window: BalanceWindow): AccountFlows {
    var received = 0L
    var transferIn = 0L
    var transferOut = 0L
    var logged = 0L
    for (row in rows) {
        if (row.occurredAt <= window.afterMillis || row.occurredAt > window.untilMillis) continue
        if (row.type == AppConfig.TYPE_TRANSFER) {
            if (transferTargetOf(row) == account) transferIn += row.amountPaise else transferOut += row.amountPaise
            continue
        }
        if (accountOf(row) != account) continue
        if (row.type == AppConfig.TYPE_RECEIVED) received += row.amountPaise
        if (row.type == AppConfig.TYPE_SPENT) logged += row.amountPaise // the balance moved by all of it, share or not
    }
    return AccountFlows(received, transferIn, transferOut, logged)
}

// what the balances say was spent, against what the log says; null until both figures exist
fun compareAccount(figures: AccountFigures, flows: AccountFlows): AccountResult? {
    val start = figures.startPaise ?: return null
    val now = figures.nowPaise ?: return null
    val actuallySpent = start + flows.receivedPaise + flows.transferInPaise - flows.transferOutPaise - now
    return AccountResult(actuallySpent, flows.loggedSpentPaise, actuallySpent - flows.loggedSpentPaise)
}

fun compareBalances(input: CompareInput): BalanceResults {
    val bankFlows = flowsOf(input.rows, Account.BANK, bankWindowOf(input.form, input.bounds, input.nowMillis))
    val cashFlows = flowsOf(input.rows, Account.CASH, defaultWindowOf(input.bounds, input.nowMillis))
    return BalanceResults(
        bank = compareAccount(figuresOf(input.form.bankStart, input.form.bankNow), bankFlows),
        cash = compareAccount(figuresOf(input.form.cashStart, input.form.cashNow), cashFlows),
    )
}

// a null transfer direction reads as bank to cash, as the transaction screen shows it
private fun transferTargetOf(row: TransactionEntity): Account =
    if ((row.transferDirection ?: AppConfig.TRANSFER_BANK_TO_CASH) == AppConfig.TRANSFER_BANK_TO_CASH) Account.CASH
    else Account.BANK
```
Imports: `AppConfig`, `TransactionEntity`, `feature.common.monthStartMillis`, `java.time.YearMonth`.

**Same-day precision (accepted).** Template-read rows carry the bank's date at the start of the day, so a row
from the same day as an SMS balance may land on the wrong side of the window. It is off by at most that one
day's rows. Open question 8.

### BalanceForm.kt
```kotlin
package com.aryan.expensetracker.feature.balances

const val INVALID_AMOUNT: String = "Enter amounts like 24,500"

// where a field's text came from; sms text is refreshed by newer sms, the user's own text never is
enum class FieldOrigin { EMPTY, SMS, SAVED, TYPED }

enum class BalanceSlot { BANK_START, BANK_NOW, CASH_START, CASH_NOW }

// observedAt is set only for SMS fields: the moment the bank reported that balance
data class BalanceField(
    val text: String = "",
    val origin: FieldOrigin = FieldOrigin.EMPTY,
    val observedAt: Long? = null,
)

data class BalanceForm(
    val bankStart: BalanceField = BalanceField(),
    val bankNow: BalanceField = BalanceField(),
    val cashStart: BalanceField = BalanceField(),
    val cashNow: BalanceField = BalanceField(),
)

// the newest balance before the 1st, and the newest at or before the month's end
data class SnapshotPair(val beforeMonth: BalanceSnapshotEntity?, val latestByMonthEnd: BalanceSnapshotEntity?)

fun formFromSaved(saved: MonthBalanceEntity?): BalanceForm {
    if (saved == null) return BalanceForm()
    return BalanceForm(
        bankStart = savedField(saved.bankStartPaise),
        bankNow = savedField(saved.bankNowPaise),
        cashStart = savedField(saved.cashStartPaise),
        cashNow = savedField(saved.cashNowPaise),
    )
}

// typing makes a field the user's own, so no later sms overwrites it
fun withTyped(form: BalanceForm, slot: BalanceSlot, text: String): BalanceForm {
    val typed = BalanceField(text, FieldOrigin.TYPED, null)
    return when (slot) {
        BalanceSlot.BANK_START -> form.copy(bankStart = typed)
        BalanceSlot.BANK_NOW -> form.copy(bankNow = typed)
        BalanceSlot.CASH_START -> form.copy(cashStart = typed)
        BalanceSlot.CASH_NOW -> form.copy(cashNow = typed)
    }
}

// a start balance must be close to the 1st and a now balance must be inside the month, or the field stays blank
fun applySnapshots(form: BalanceForm, snapshots: SnapshotPair, bounds: MonthBounds): BalanceForm {
    var start = snapshots.beforeMonth
    if (start != null && start.observedAt < bounds.startMillis - AppConfig.BALANCE_START_MAX_AGE_MS) start = null
    var now = snapshots.latestByMonthEnd
    if (now != null && now.observedAt < bounds.startMillis) now = null
    return form.copy(bankStart = fillFromSms(form.bankStart, start), bankNow = fillFromSms(form.bankNow, now))
}

// the figures a comparison runs on; unreadable or negative text counts as not filled in
fun figuresOf(start: BalanceField, now: BalanceField): AccountFigures =
    AccountFigures(amountOrNull(start), amountOrNull(now))

fun amountOrNull(field: BalanceField): Long? {
    val paise = parseAmountToPaise(field.text) ?: return null
    if (paise < 0) return null
    return paise
}

// sms figures are stored as null so the next visit refills them from the newest sms
fun entityFromForm(form: BalanceForm, month: YearMonth, nowMillis: Long): AppResult<MonthBalanceEntity> {
    val fields = listOf(form.bankStart, form.bankNow, form.cashStart, form.cashNow)
    for (field in fields) {
        if (!isStorable(field)) return AppResult.Failure(INVALID_AMOUNT)
    }
    return AppResult.Success(
        MonthBalanceEntity(
            month = month.toString(),
            bankStartPaise = storedPaise(form.bankStart),
            bankNowPaise = storedPaise(form.bankNow),
            cashStartPaise = storedPaise(form.cashStart),
            cashNowPaise = storedPaise(form.cashNow),
            updatedAt = nowMillis,
        )
    )
}

private fun savedField(paise: Long?): BalanceField {
    if (paise == null) return BalanceField()
    return BalanceField(formatGroupedAmount(paise), FieldOrigin.SAVED, null)
}

// sms only fills a blank field or refreshes its own earlier fill; saved and typed figures always win
private fun fillFromSms(field: BalanceField, snapshot: BalanceSnapshotEntity?): BalanceField {
    if (field.origin == FieldOrigin.SAVED || field.origin == FieldOrigin.TYPED) return field
    if (snapshot == null) return field
    return BalanceField(formatGroupedAmount(snapshot.balancePaise), FieldOrigin.SMS, snapshot.observedAt)
}

private fun isUserFigure(field: BalanceField): Boolean =
    field.origin == FieldOrigin.SAVED || field.origin == FieldOrigin.TYPED

private fun isStorable(field: BalanceField): Boolean {
    if (!isUserFigure(field) || field.text.isBlank()) return true
    return amountOrNull(field) != null
}

private fun storedPaise(field: BalanceField): Long? {
    if (!isUserFigure(field)) return null
    return amountOrNull(field)
}
```
Imports: `AppConfig`, `BalanceSnapshotEntity`, `MonthBalanceEntity`, `parseAmountToPaise`,
`formatGroupedAmount`, `AppResult`, `java.time.YearMonth`. Money goes through `parseAmountToPaise` only: no
`toDouble`, `Float` or `Double`.

### BalanceText.kt
```kotlin
package com.aryan.expensetracker.feature.balances

private val SHORT_MONTH_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("MMM", Locale.ENGLISH)
private val SHORT_DATE_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH)

const val MISSING_FIGURES: String = "Fill both to compare"
const val CASH_HINT: String = "Count your wallet."

// one result box: the design's Spent, Logged and gap lines
data class ResultText(val actual: String, val logged: String, val gapLabel: String, val gap: String)

// "Start of Dec (₹)"
fun startLabelOf(month: YearMonth): String

// "Right now (₹)" / "In wallet now (₹)" for the current month; "End of Nov (₹)" for a past one
fun nowLabelOf(month: YearMonth, currentMonth: YearMonth, account: Account): String

// says which bank figures came from sms and from which day, so a stale balance is visible
fun bankHintOf(form: BalanceForm, zone: ZoneId): String

fun resultTextOf(result: AccountResult): ResultText

// the route argument; anything unreadable falls back to the given month instead of crashing
fun monthFromArg(text: String?, fallback: YearMonth): YearMonth
```
Exact strings (each test asserts them):
- `startLabelOf(Dec 2026)` = `Start of Dec (₹)`. `nowLabelOf(Dec, current Dec, BANK)` = `Right now (₹)`.
  `nowLabelOf(Dec, current Dec, CASH)` = `In wallet now (₹)`. `nowLabelOf(Nov, current Dec, either)` =
  `End of Nov (₹)`. A month after the current one reads like the current month. The `₹` is
  `AppConfig.CURRENCY_SYMBOL`.
- `bankHintOf`, with dates as `d MMM` in `zone`:
  - Both fields SMS: `Both filled from the balance in your bank SMS (30 Nov, 5 Dec)`.
  - Only start SMS: `Start filled from your bank SMS of 30 Nov`.
  - Only now SMS: `Right now filled from your bank SMS of 5 Dec`.
  - Neither SMS and at least one field SAVED or TYPED: `Typed by you`.
  - Everything EMPTY: `No balance in your bank SMS for this month. Type it in.`
- `resultTextOf`: `actual = formatRupeesWithMinus(actuallySpentPaise)`, `logged = formatRupees(loggedPaise)`,
  `gap = formatRupees(gapPaise)` (a magnitude). The `gapLabel` is `Not logged` when above 0, `Over-logged`
  when below 0, and `All matched` when 0.
- `monthFromArg("2026-12", x)` = Dec 2026. `monthFromArg(null, x)`, `("", x)` and `("12-2026", x)` give `x`.
  Catch `DateTimeParseException` only.

### Tests
Build rows with `testRow(...)` from `feature/chat/ChatFixtures.kt` and `.copy(...)` for `type`,
`entrySource`, `isManual`, `transferDirection`, `yourSharePaise` and `occurredAt`. Compute every moment with
`monthStartMillis(...)` plus an offset, so the tests hold in any zone. Use `YearMonth.of(2026, 12)`.

`BalanceMathTest`:
- **The design's numbers.** Bank start 24,500, now 53,732, one RECEIVED bank row of 33,600 and one SPENT bank
  row of 4,118 give actual `436_800`, logged `411_800`, gap `25_000`. Cash start 2,000, now 840, one SPENT CASH
  row of 810 give actual `116_000`, logged `81_000`, gap `35_000`.
- A SPENT row of 1,000 with share 400 adds `100_000` to logged, not `40_000`.
- A TRANSFER `BANK_TO_CASH` row of 2,000 (entrySource SMS) is bank `transferOutPaise` and cash
  `transferInPaise`. It is never logged and never received. A null `transferDirection` behaves the same.
  `CASH_TO_BANK` is the reverse.
- An `isManual` SPENT row counts for bank. A CASH RECEIVED row counts for cash only.
- **Window.** A row exactly at `afterMillis` is out, and a row at `untilMillis` is in. For a past month,
  `defaultWindowOf(...).untilMillis == endMillis - 1`. For the current month it is `nowMillis`.
- **Bank window.** When `bankStart.observedAt` is 1 day before the 1st, a bank row 12 hours before the 1st
  counts and a row 2 days before does not. When `bankNow.observedAt` is set, a row after it does not count.
- `compareAccount` with a null start or a null now gives null.
- **No cash rows.** With cash start 2,000 and now 500, cash actual is `150_000`, logged 0, gap `150_000`.

`BalanceFormTest`:
- `formFromSaved(null)` has all four fields EMPTY. Saved `bankStartPaise = 2_450_000` gives text `24,500` and
  origin SAVED. A null column gives EMPTY.
- `withTyped` sets TYPED and clears `observedAt`.
- **`applySnapshots`.**
  - A start snapshot 1 day before the 1st fills SMS with that `observedAt`. One 4 days before leaves EMPTY.
  - A now snapshot inside the month fills SMS. One before the 1st leaves `bankNow` EMPTY.
  - SAVED and TYPED fields are never replaced.
  - An SMS field is replaced by a newer snapshot.
  - Cash fields are never touched.
- **`entityFromForm`.**
  - TYPED `"24,500"` gives `2_450_000`. An SMS field gives null. A TYPED `""` gives null. TYPED `"0"` gives 0.
  - TYPED `"abc"` gives Failure with `INVALID_AMOUNT`, and so does TYPED `"-5"`. An SMS field with odd text
    never fails.
  - `month` is `"2026-12"` and `updatedAt` is the passed `nowMillis`.
- `amountOrNull`: `"₹1,23,456.50"` gives `12_345_650`. `"abc"` and `"-1"` give null.

`BalanceTextTest`: every exact string listed above, plus `resultTextOf` with actual `-50_000` showing
`−₹500` (U+2212).

`MoneyTest` (add): `formatGroupedAmount(2_450_000)` = `"24,500"`, `(1_234_567)` = `"12,345.67"`.
`formatRupeesWithMinus(-50_000)` = `"−₹500"`, `(50_000)` = `"₹500"`.

### Done when
- [ ] The three new main files import nothing from `androidx.compose` or `android.`.
- [ ] No `sumSpentPaise`, `spentPaiseOf` or `yourSharePaise` in `BalanceMath.kt` (except its one comment).
- [ ] `formatPaise`, `formatPaisePlain`, `formatRupees`, `formatSignedRupees` and `formatTypedRupees` are
      byte-for-byte unchanged.
- [ ] Every function has the exact name and signature shown (units 3 and 4 call them).
- [ ] Build and tests green.

---

## Unit 3 - Month balances DAO, inbox scan, ViewModel

### Files
```
main  core/config/AppConfig.kt                      EDIT  BALANCE_SCAN_DAYS
main  feature/balances/MonthBalanceDao.kt           NEW
main  core/db/AppDatabase.kt                        EDIT  monthBalanceDao() accessor
main  pipeline/capture/BalanceScanTally.kt          NEW   counts, pure
main  pipeline/capture/InboxBalanceScan.kt          NEW   BalanceScan fun interface + the inbox implementation
main  feature/balances/BalancesViewModel.kt         NEW
main  core/AppContainer.kt                          EDIT  monthBalanceDao, balanceScan
test  pipeline/capture/BalanceScanTallyTest.kt      NEW
test  feature/balances/BalanceFakes.kt              NEW   FakeMonthBalanceDao, FakeBalanceScan
test  feature/balances/BalancesViewModelTest.kt     NEW
```

### AppConfig.kt (add)
```kotlin
// how far back the balance scan reads the inbox each time the balances screen opens: a year and a bit
const val BALANCE_SCAN_DAYS: Int = 400
```

### MonthBalanceDao.kt (feature/balances)
```kotlin
@Dao
interface MonthBalanceDao {

    @Query("SELECT * FROM month_balances WHERE month = :month LIMIT 1")
    suspend fun findByMonth(month: String): MonthBalanceEntity?

    // month is the primary key, so saving a month twice replaces it
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(balance: MonthBalanceEntity)
}
```
Add `abstract fun monthBalanceDao(): MonthBalanceDao` to `AppDatabase`.

### BalanceScanTally.kt (pipeline/capture, pure)
```kotlin
// what one scan saw; logged as counts only, it is how the user checks template coverage on the phone
data class BalanceScanTally(
    val bankMessages: Int = 0,
    val withBalanceWord: Int = 0,
    val read: Int = 0,
    val readWithoutBalanceWord: Int = 0,
    val droppedByCaptureFilter: Int = 0, // has a balance word but the live capture gate would never queue it
)

data class ScanCheck(val hasBalanceWord: Boolean, val isRead: Boolean, val passesCaptureFilter: Boolean)

fun hasBalanceWord(body: String): Boolean   // lowercase contains, over AppConfig.BALANCE_HINT_WORDS

fun addToTally(tally: BalanceScanTally, check: ScanCheck): BalanceScanTally
```
`addToTally` always adds 1 to `bankMessages`. It adds 1 to `withBalanceWord` when `hasBalanceWord`, and 1 to
`read` when `isRead`. It adds 1 to `readWithoutBalanceWord` when the message was read but has no balance
word, and 1 to `droppedByCaptureFilter` when it has a balance word but `!passesCaptureFilter`. Write it with
plain `if`s and one `copy`, or a few `var`s.

### InboxBalanceScan.kt (pipeline/capture)
```kotlin
private const val TAG = "InboxBalanceScan"

// re-reads past bank sms for balances only; a fun interface so the view model test needs no inbox
fun interface BalanceScan {
    suspend fun scanInbox(): AppResult<BalanceScanTally>
}

class InboxBalanceScan(
    private val context: Context,
    private val balanceReader: BalanceReader,
    private val balanceSnapshotDao: BalanceSnapshotDao,
    private val bankMessageFilter: BankMessageFilter,
) : BalanceScan {

    // past balance sms were closed out as ignored, so this bypasses the queue and touches only balance_snapshots
    override suspend fun scanInbox(): AppResult<BalanceScanTally> = withContext(Dispatchers.IO) { readInbox() }

    private suspend fun readInbox(): AppResult<BalanceScanTally> { ... }

    // the same hash as capture, so a scan and the live pipeline can never store one sms twice
    private suspend fun checkAndStore(sender: String, body: String, receivedAt: Long): ScanCheck {
        val reading = balanceReader.read(body)
        if (reading != null) balanceSnapshotDao.insert(snapshotOf(hashMessage(sender, body), reading, receivedAt))
        return ScanCheck(hasBalanceWord(body), reading != null, bankMessageFilter.looksLikeBankMessage(sender, body))
    }
}
```
`readInbox` follows `InboxReader.readSince` line for line:
- Query `content://sms/inbox` for `address`, `body` and `date`, with `date > ?` set to now minus
  `BALANCE_SCAN_DAYS` and no sort order.
- A null cursor gives `Failure("sms inbox is unavailable")`.
- In a `cursor.use` loop, skip any sender that does not contain `AppConfig.BANK_SENDER_KEYWORD`
  (ignoring case). For the rest, `tally = addToTally(tally, checkAndStore(...))`.
- Wrap the query in try/catch. A missing READ_SMS throws `SecurityException`, which gives one `Log.e` with the
  class name and `bankMessages` so far, then `Failure`.
- On success, log one line and return `Success(tally)`:
  `"balance scan: bankMessages=%d withBalanceWord=%d read=%d readWithoutBalanceWord=%d droppedByCaptureFilter=%d"`.

The four URI and column constants are private copies of `InboxReader`'s. `InboxReader.kt` is not touched, so
phase 5's rescan and this one never collide. Imports include `pipeline.snapshotOf`, `hashMessage` (same
package), `BalanceReader`, `BalanceSnapshotDao`, `kotlinx.coroutines.Dispatchers` and `withContext`.

### BalancesViewModel.kt
```kotlin
private const val TAG = "BalancesViewModel"
private const val SAVE_FAILED: String = "Could not save. Try again."

class BalancesViewModel(
    private val month: YearMonth,
    private val transactionDao: TransactionDao,
    private val monthBalanceDao: MonthBalanceDao,
    private val balanceSnapshotDao: BalanceSnapshotDao,
    private val balanceScan: BalanceScan,
    private val nowMillis: () -> Long = { System.currentTimeMillis() },
) : ViewModel() {

    private val bounds: MonthBounds = monthBoundsOf(month)

    // null while the saved figures load
    private val formState = MutableStateFlow<BalanceForm?>(null)
    val form: StateFlow<BalanceForm?> = formState.asStateFlow()

    private val errorState = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = errorState.asStateFlow()

    // set after a save so the screen pops back to the log
    private val isSavedState = MutableStateFlow(false)
    val isSaved: StateFlow<Boolean> = isSavedState.asStateFlow()

    // from the earliest start an sms may supply to the month's end; the windows trim the rest
    private val rows: StateFlow<List<TransactionEntity>> = transactionDao
        .observeBetween(bounds.startMillis - AppConfig.BALANCE_START_MAX_AGE_MS, bounds.endMillis)
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    // recomputed on every keystroke and every new row, as the design's live result boxes are
    val results: StateFlow<BalanceResults?> = combine(formState, rows) { form, windowRows ->
        if (form == null) null else compareBalances(CompareInput(form, windowRows, bounds, nowMillis()))
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    init {
        viewModelScope.launch { loadForm() }
        viewModelScope.launch { balanceScan.scanInbox() } // logs its own counts; the snapshot flow carries any new balance here
    }

    fun type(slot: BalanceSlot, text: String) {
        val current = formState.value ?: return
        errorState.value = null
        formState.value = withTyped(current, slot, text)
    }

    // Step 1: validate into a row, Step 2: write it; sms figures are stored as null on purpose
    fun save() {
        val current = formState.value ?: return
        val result = entityFromForm(current, month, nowMillis())
        if (result is AppResult.Failure) {
            errorState.value = result.reason
            return
        }
        val entity = (result as AppResult.Success).data
        viewModelScope.launch {
            try {
                monthBalanceDao.upsert(entity)
                isSavedState.value = true
            } catch (error: Exception) {
                Log.e(TAG, "save failed for $month: ${error.javaClass.simpleName}")
                errorState.value = SAVE_FAILED
            }
        }
    }

    // Step 1: the saved figures, Step 2: bank sms balances fill what the user has not typed, and keep refreshing
    private suspend fun loadForm() {
        val saved = try {
            monthBalanceDao.findByMonth(month.toString())
        } catch (error: Exception) {
            Log.e(TAG, "load failed for $month: ${error.javaClass.simpleName}")
            null
        }
        formState.value = formFromSaved(saved)
        try {
            combine(
                balanceSnapshotDao.observeLatestBefore(bounds.startMillis),
                balanceSnapshotDao.observeLatestBefore(bounds.endMillis),
            ) { start, latest -> SnapshotPair(start, latest) }
                .collect { pair -> formState.value = applySnapshots(formState.value ?: formFromSaved(saved), pair, bounds) }
        } catch (error: Exception) {
            Log.e(TAG, "snapshot watch stopped for $month: ${error.javaClass.simpleName}")
        }
    }
}
```
- `collect` updates from the **current** `formState.value`, so text typed before a scan lands is kept
  (`applySnapshots` never replaces TYPED).
- `month.toString()` in a log line is a month, not an amount, so it is allowed.
- Catching `Exception` around `collect` also catches `CancellationException` when the ViewModel clears. That
  is harmless here because nothing follows it, and it matches the existing ViewModels' pattern.

### AppContainer.kt (add)
```kotlin
    val monthBalanceDao: MonthBalanceDao = database.monthBalanceDao()
    val balanceScan: BalanceScan = InboxBalanceScan(
        context.applicationContext, balanceReader, balanceSnapshotDao, bankMessageFilter,
    )
```
`balanceScan` goes after `balanceReader` and `bankMessageFilter`.

### Tests
`BalanceFakes.kt` (test/feature/balances):
```kotlin
class FakeMonthBalanceDao(initial: MonthBalanceEntity? = null) : MonthBalanceDao {
    val saved: MutableList<MonthBalanceEntity> = mutableListOf()
    private var stored: MonthBalanceEntity? = initial
    override suspend fun findByMonth(month: String): MonthBalanceEntity? = stored?.takeIf { it.month == month }
    override suspend fun upsert(balance: MonthBalanceEntity) { stored = balance; saved.add(balance) }
}

// stands in for the inbox: optionally drops one snapshot into the dao, as a real scan would
class FakeBalanceScan(private val dao: FakeBalanceSnapshotDao, private val found: BalanceSnapshotEntity? = null) : BalanceScan {
    var calls: Int = 0
    override suspend fun scanInbox(): AppResult<BalanceScanTally> {
        calls++
        if (found != null) dao.insert(found)
        return AppResult.Success(BalanceScanTally())
    }
}
```
`FakeTransactionDao.observeBetween` is `flowOf(...)`, so it emits once. **Insert every row before building
the ViewModel.** `FakeBalanceSnapshotDao` re-emits (unit 1), so snapshots may be inserted before or after.

`BalanceScanTallyTest`:
- A read message with a balance word adds to `bankMessages`, `withBalanceWord` and `read`.
- A read message without one adds to `readWithoutBalanceWord`.
- An unread message with a word that fails the capture filter adds to `droppedByCaptureFilter`.
- `hasBalanceWord("Avl Bal: INR 5")` is true. `hasBalanceWord("Sent Rs.5")` is false.

`BalancesViewModelTest` (same `Dispatchers.setMain(UnconfinedTestDispatcher())` pattern as
`TransactionsViewModelTest`; month = `YearMonth.now()` unless stated, with `nowMillis` fixed inside it):
- **Nothing saved, no snapshots.** All four fields are EMPTY, `results.value` has `bank == null` and
  `cash == null`, and `FakeBalanceScan.calls == 1`.
- **Snapshots.** A snapshot 1 day before the 1st plus one inside the month fill `bankStart` and `bankNow` with
  origin SMS.
- **Saved figures win.** With a saved `bankNowPaise` of `5_000_000` and an in-month snapshot, `bankNow` is
  SAVED with text `50,000`.
- **A snapshot that arrives during the scan** (`FakeBalanceScan(dao, found = inMonthSnapshot)`) fills an EMPTY
  `bankNow`.
- **The design's example end to end.** Type the four design figures. With bank rows RECEIVED 33,600 and SPENT
  4,118 and a CASH SPENT row of 810, `results.value` gives bank gap `25_000` and cash gap `35_000`.
- **Save.** Type cash start `"2,000"` with `bankNow` from SMS, then `save()`. Exactly one entity is upserted,
  with `cashStartPaise == 200_000`, `bankNowPaise == null`, and `month` equal to the month string.
  `isSaved` is true.
- **Bad input.** `"abc"` in cash now, then `save()`, sets `error` to `INVALID_AMOUNT`, upserts nothing and leaves
  `isSaved` false. Typing again clears `error`.

### Done when
- [ ] `InboxBalanceScan` never references `PendingMessageDao`, `ProcessedMessageDao`, `TransactionDao` or
      `MessageCapture`.
- [ ] The scan's only log lines are the one success line of counts and the one failure line.
- [ ] `InboxReader.kt` is untouched. `git diff app/schemas` is empty.
- [ ] Build and tests green. Nothing new is visible in the app yet.

---

## Unit 4 - Balance screen, route, compare row

### Files
```
main  core/config/AppConfig.kt                      EDIT  CARD_DIVIDER_ALPHA
main  core/ui/theme/LineIcons.kt                    EDIT  Bank, Wallet (reuse Wallet if phase 3 already added one)
main  feature/balances/BalanceInput.kt              NEW   one labelled amount field
main  feature/balances/AccountCard.kt               NEW   the Bank and Cash cards
main  feature/balances/ResultBoxes.kt               NEW   the green result section
main  feature/balances/BalancesScreen.kt            NEW   screen, view model factory, save bar
main  feature/transactions/SpendingCard.kt          EDIT  compare row; bottom padding back to 6
main  feature/transactions/TransactionsScreen.kt    EDIT  onOpenBalances parameter, threaded to the card
main  core/nav/AppNavHost.kt                        EDIT  route balances/{month}; bottom bar hidden there
```
There are no new tests in this unit. The logic was tested in units 2-3, and existing tests stay green.

### AppConfig.kt (add)
```kotlin
// the hairline above the spending card's compare row: white at 18%, as in the design
const val CARD_DIVIDER_ALPHA: Float = 0.18f
```

### LineIcons.kt (add; paths from Balance.dc.html)
```kotlin
    val Bank: ImageVector = strokeIcon("Bank", "M3 10l9-5 9 5M5 10v8M9.5 10v8M14.5 10v8M19 10v8M3 20h18", 1.8f)
    // the svg's rect (x3 y6 18x12 rx2) and circle (r2.5) written as one path
    val Wallet: ImageVector = strokeIcon(
        "Wallet",
        "M5 6h14a2 2 0 0 1 2 2v8a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V8a2 2 0 0 1 2-2zM14.5 12a2.5 2.5 0 1 1-5 0a2.5 2.5 0 1 1 5 0",
        1.8f,
    )
```

### What maps where (Balance.dc.html)
| Markup | Compose |
|---|---|
| header: padding 48 12 8, gap 8; back 44x44, chevron 22, primary; title 17/600 | `Row(padding(start 12, end 12, top 8, bottom 8), spacedBy 8)`. The 48 is status bar, which the app Scaffold supplies. `IconButton(44.dp)` holding `LineIcons.ChevronLeft` at 22dp, tinted `primary`. Title in `titleMedium`. |
| main: padding 4 20 20, gap 16, scrolls | `Column(weight(1f).verticalScroll().padding(start 20, end 20, top 4, bottom 20), spacedBy 16)` |
| intro 14, line-height 1.5, secondary | `bodyMedium.copy(lineHeight = 21.sp)`, `onSurfaceVariant` |
| card: surface, 1px border, radius 18, padding 16, gap 12 | `AccountCard`. The border is `outlineVariant`. |
| card head: 32x32 radius 10 soft fill, icon 18 primary; title 15/600; gap 10 | box in `primaryContainer`, icon tinted `primary`, title in `titleSmall` |
| two inputs: grid 2 cols gap 10 | `Row(spacedBy 10)`, each `weight(1f)` |
| label 12 secondary, gap 6; input h48 radius 12 border 1 input-border, pad 0 14, 16/500 tabular | `BalanceInput`. Label in `labelSmall`, `onSurfaceVariant`. A `BasicTextField` 48dp high, radius 12, 1dp `outline` border, 14dp horizontal padding, text `tabularStyle(bodyLarge.copy(fontSize = 16.sp, fontWeight = Medium))` in `onSurface`. When focused the border is 1.5dp `LocalExtraColors.current.accentStrong` (the design's cashNow field shows the focus style). `KeyboardType.Decimal`, single line. |
| bank hint: chat icon 14 accent-strong, text 12 secondary, gap 6 | `LineIcons.Chat` at 14dp tinted `accentStrong` + `bankHintOf(form, zone)` in `labelSmall` |
| cash hint 12 secondary | `CASH_HINT` in `labelSmall`, `onSurfaceVariant` |
| result: soft fill, radius 18, padding 16, 2 cols gap 10 | `ResultBoxes`, `primaryContainer` |
| box: surface radius 14 padding 12 gap 6; name 13/600; lines 12 secondary; divider 1 divider-colour; gap label 12 text, value 15/600 tabular | Name in `labelMedium`. Lines: a `Row(SpaceBetween)` in `labelSmall` + `onSurfaceVariant`. Divider: `LocalExtraColors.current.divider`. Gap label in `labelSmall` `onSurface`, value in `tabularStyle(titleSmall)`. When the result is null, show the name, then `MISSING_FIGURES` in `labelSmall` `onSurfaceVariant`. |
| save bar: pad 12 20 28, top border, surface; button h52 radius 26 primary, 16/600 white | `Column(surface)` with a 1dp `outlineVariant` `HorizontalDivider` on top and padding 12/20/12 (the 28 includes the nav bar). Inside, a `Button` filling the width, 52dp high, `RoundedCornerShape(26.dp)`, `primary`, label `Save balances` in `labelLarge.copy(fontSize = 16.sp, fontWeight = SemiBold)`. |

Error: when `error != null`, a `labelSmall` line in `colorScheme.error` sits directly above the Save button,
inside the save bar.

### Signatures
```kotlin
// one labelled rupee field; the label already carries ₹, so the text is the bare grouped number
@Composable
fun BalanceInput(label: String, field: BalanceField, onChange: (String) -> Unit) // the caller sizes it: Box(Modifier.weight(1f)) { ... }

// what one account card shows, gathered so the card stays at two parameters
data class AccountCardState(
    val title: String,
    val icon: ImageVector,
    val startLabel: String,
    val nowLabel: String,
    val start: BalanceField,
    val now: BalanceField,
    val hint: String,
    val hasHintIcon: Boolean,
)

data class AccountCardActions(val onStartChange: (String) -> Unit, val onNowChange: (String) -> Unit)

@Composable
fun AccountCard(state: AccountCardState, actions: AccountCardActions)

@Composable
fun ResultBoxes(results: BalanceResults)

// the optional month check; back without saving discards the typing, as the design's back arrow does
@Composable
fun BalancesScreen(month: YearMonth, onBack: () -> Unit)
```
`BalancesScreen` follows `TransactionDetailScreen`:
- `rememberBalancesViewModel(month)` builds
  `BalancesViewModel(month, container.transactionDao, container.monthBalanceDao, container.balanceSnapshotDao, container.balanceScan)`
  in a `viewModelFactory { initializer { ... } }`, scoped to the NavBackStackEntry.
- It collects `form`, `results`, `error` and `isSaved`, and runs `LaunchedEffect(isSaved) { if (isSaved) onBack() }`.
- Root: `Column(Modifier.fillMaxSize().background(colorScheme.background))` holding the header, the
  `weight(1f)` scrolling body and the save bar.
- While `form` is null, the body is empty. A local read is instant.
- Bank card: `AccountCardState("Bank", LineIcons.Bank, startLabelOf(month),
  nowLabelOf(month, YearMonth.now(), Account.BANK), form.bankStart, form.bankNow, bankHintOf(form, zone), true)`.
- Cash card: the same shape, with `CASH_HINT` and `hasHintIcon = false`.
- The result section shows whenever `results` is not null, so both boxes always render.

### SpendingCard.kt
- Signature: `fun SpendingCard(summary: MonthSummary, onCompare: () -> Unit)`.
- Card padding: bottom goes back to **6**. Task 10 used 16 only because the row was hidden. Keep any column
  phase 3 added to the figures row.
- After the figures `Row`, add `CompareRow(onCompare)`:
```kotlin
// markup lines 79-82: a hairline, then a 44dp row; the only door to the balances screen
@Composable
private fun CompareRow(onCompare: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Column {
        HorizontalDivider(thickness = 1.dp, color = colors.onPrimary.copy(alpha = AppConfig.CARD_DIVIDER_ALPHA))
        Row(
            modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp).clickable(onClick = onCompare),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(compareLabel(colors), style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium), color = colors.onPrimary)
            Icon(LineIcons.ChevronRight, contentDescription = null, tint = colors.onPrimary, modifier = Modifier.size(16.dp))
        }
    }
}
```
`compareLabel` builds an `AnnotatedString`: `"Compare with balances "`, then `"· optional"` in a `SpanStyle`
with `color = colors.primaryContainer` and `fontWeight = FontWeight.Normal`. The card's `spacedBy(12.dp)` gives
the 12 gap above the hairline.

### TransactionsScreen.kt
- The public composable gains a last parameter, `onOpenBalances: (YearMonth) -> Unit`. Keep every parameter
  phases 2-5 added.
- `LogContent`'s trailing `onOpen` lambda becomes one parameter of a callbacks object, so it stays at three
  parameters:
  ```kotlin
  private data class LogCallbacks(val onOpen: (TransactionEntity) -> Unit, val onCompareBalances: (YearMonth) -> Unit)
  ```
  The Scaffold body passes
  `LogCallbacks({ row -> onOpenTransaction(row.id) }, onOpenBalances)`. Keep whatever the row-open lambda is
  today. The name `LogCallbacks` is deliberate: phase 7 (task 16) adds its `onOpenFilters` to the same class.
- `summary` is collected inside `LogContent`, not in `TransactionsScreen`, so the month is supplied where the
  card is built. `LogList` gains `onCompareBalances: (YearMonth) -> Unit` as its third parameter (passed
  `callbacks.onCompareBalances`) and calls
  `SpendingCard(content.summary) { onCompareBalances(content.summary.month) }`.
- `DayCardCallbacks` takes `callbacks.onOpen` where it took `onOpen`.
- If phase 3 has already reshaped `LogContent` or `LogList`, thread the one callback through in the same
  style and say so in the report.

### AppNavHost.kt
```kotlin
    const val ARG_MONTH: String = "month"
    const val BALANCES: String = "balances/{$ARG_MONTH}"

    fun balances(month: YearMonth): String = "balances/$month"
```
- Hide the bottom bar on `Routes.BALANCES` too. Phase 4 (task 13) replaces the condition with
  `private val ROUTES_WITHOUT_TABS: Set<String>`. Add `Routes.BALANCES` to that set. If the set does not exist,
  add `&& currentRoute != Routes.BALANCES` to the existing condition. The design shows no tabs on this screen,
  and the save bar sits at the bottom.
- The `TRANSACTIONS` destination passes
  `onOpenBalances = { month -> navController.navigate(Routes.balances(month)) { launchSingleTop = true } }`.
- Add:
```kotlin
            composable(
                route = Routes.BALANCES,
                arguments = listOf(navArgument(Routes.ARG_MONTH) { type = NavType.StringType }),
            ) { entry ->
                val month = monthFromArg(entry.arguments?.getString(Routes.ARG_MONTH), YearMonth.now())
                BalancesScreen(month, onBack = { navController.popBackStack() })
            }
```

### Done when
- [ ] The compare row shows on the spending card for every month and opens `balances/<yyyy-MM>` for the
      viewed month.
- [ ] No "Remind me" row exists yet (unit 5).
- [ ] `DesignTokens.kt` is still the only file under `app/src/main` containing `Color(0x`. There is no `Color.`
      named constant in any new file.
- [ ] Every new file is 20-200 lines. The bottom bar is hidden on the balances route.
- [ ] Build and tests green.

---

## Unit 5 - Remind me on the 1st

### Files
```
main  app/src/main/AndroidManifest.xml                 EDIT  POST_NOTIFICATIONS
main  core/config/AppConfig.kt                         EDIT  BALANCE_REMINDER_CHECK_HOURS, BALANCE_REMINDER_GRACE_DAYS
main  core/ui/theme/DesignTokens.kt                    EDIT  TRACK_OFF
main  core/ui/theme/Theme.kt                           EDIT  ExtraColors.trackOff
main  core/prefs/AppPrefs.kt                           EDIT  reminder on/off, last reminded month
main  feature/balances/ReminderRule.kt                 NEW   shouldRemind, pure
main  feature/balances/BalanceReminder.kt              NEW   interface + WorkManager implementation
main  feature/balances/BalanceReminderWorker.kt        NEW
main  feature/balances/ReminderNotification.kt         NEW   canPostNotifications, postBalanceReminder
main  feature/balances/ReminderRow.kt                  NEW   label, sub-line, switch
main  feature/balances/BalancesViewModel.kt            EDIT  balanceReminder parameter, isReminderOn, setReminder
main  feature/balances/BalancesScreen.kt               EDIT  reminder row + permission launcher; factory passes the reminder
main  core/AppContainer.kt                             EDIT  balanceReminder
test  feature/balances/ReminderRuleTest.kt             NEW
test  feature/balances/BalanceFakes.kt                 EDIT  FakeBalanceReminder
test  feature/balances/BalancesViewModelTest.kt        EDIT  pass the fake; reminder tests
```

### AndroidManifest.xml
`<uses-permission android:name="android.permission.POST_NOTIFICATIONS" />`, placed after the location
permissions. The WorkManager initializer is already the default and needs no manifest change.

### AppConfig.kt (add)
```kotlin
// the reminder job wakes daily and posts once a month, on the 1st or the first days after if the phone was off
const val BALANCE_REMINDER_CHECK_HOURS: Long = 24
const val BALANCE_REMINDER_GRACE_DAYS: Int = 3
```

### DesignTokens.kt / Theme.kt
`val TRACK_OFF: Color = Color(0xFFC9D1B5)` with the comment `// switch track when off (Balance.dc.html)`.
`ExtraColors` gains `val trackOff: Color`, set from `DesignTokens.TRACK_OFF` in `APP_EXTRA_COLORS`. Keep every
field phase 2 added (`danger`).

### AppPrefs.kt (add)
```kotlin
private const val KEY_BALANCE_REMINDER_ON = "balanceReminderOn"
private const val KEY_LAST_BALANCE_REMINDER_MONTH = "lastBalanceReminderMonth"

    fun isBalanceReminderOn(): Boolean = preferences.getBoolean(KEY_BALANCE_REMINDER_ON, false)
    fun setBalanceReminderOn(isOn: Boolean) { ... }
    // "2026-12" once that month's reminder went out (or was skipped), so it posts at most once a month
    fun getLastBalanceReminderMonth(): String = preferences.getString(KEY_LAST_BALANCE_REMINDER_MONTH, "").orEmpty()
    fun setLastBalanceReminderMonth(month: String) { ... }
```

### ReminderRule.kt
```kotlin
// due on the 1st, or within the grace days if the phone was off, and only once for each month
fun shouldRemind(today: LocalDate, lastRemindedMonth: String): Boolean {
    if (today.dayOfMonth > AppConfig.BALANCE_REMINDER_GRACE_DAYS) return false
    return lastRemindedMonth != YearMonth.from(today).toString()
}
```

### BalanceReminder.kt
```kotlin
// the toggle's effect, behind an interface so the view model test needs no WorkManager
interface BalanceReminder {
    fun isOn(): Boolean
    fun setOn(isOn: Boolean)
}

private const val TAG = "BalanceReminder"
private const val UNIQUE_WORK_NAME = "balance-reminder"

class WorkManagerBalanceReminder(
    private val context: Context,
    private val appPrefs: AppPrefs,
) : BalanceReminder {

    override fun isOn(): Boolean = appPrefs.isBalanceReminderOn()

    // turning it on marks this month as handled, so the first reminder is next month's 1st
    override fun setOn(isOn: Boolean) {
        appPrefs.setBalanceReminderOn(isOn)
        try {
            if (!isOn) {
                WorkManager.getInstance(context).cancelUniqueWork(UNIQUE_WORK_NAME)
                return
            }
            appPrefs.setLastBalanceReminderMonth(YearMonth.now().toString())
            val request = PeriodicWorkRequestBuilder<BalanceReminderWorker>(
                AppConfig.BALANCE_REMINDER_CHECK_HOURS, TimeUnit.HOURS,
            ).build()
            // KEEP: toggling on twice must not restart the daily clock
            WorkManager.getInstance(context)
                .enqueueUniquePeriodicWork(UNIQUE_WORK_NAME, ExistingPeriodicWorkPolicy.KEEP, request)
        } catch (error: Exception) {
            Log.e(TAG, "reminder schedule change failed: ${error.javaClass.simpleName}")
        }
    }
}
```

### BalanceReminderWorker.kt
```kotlin
private const val TAG = "BalanceReminderWorker"

class BalanceReminderWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    // a missed reminder is not worth a retry loop, so every path ends in success
    override suspend fun doWork(): Result {
        try {
            val appPrefs = (applicationContext as ExpenseTrackerApp).container.appPrefs
            remindIfDue(applicationContext, appPrefs, LocalDate.now())
        } catch (error: Exception) {
            Log.e(TAG, "reminder check failed: ${error.javaClass.simpleName}")
        }
        return Result.success()
    }
}

// the month is marked even when posting was not allowed, so a denied permission never turns into retries
private fun remindIfDue(context: Context, appPrefs: AppPrefs, today: LocalDate) {
    if (!appPrefs.isBalanceReminderOn()) return
    if (!shouldRemind(today, appPrefs.getLastBalanceReminderMonth())) return
    postBalanceReminder(context)
    appPrefs.setLastBalanceReminderMonth(YearMonth.from(today).toString())
}
```

### ReminderNotification.kt
```kotlin
private const val TAG = "ReminderNotification"
private const val CHANNEL_ID = "balance-reminder"
private const val CHANNEL_NAME = "Monthly balance reminder"
private const val NOTIFICATION_ID = 1501
private const val TITLE = "A new month"
private const val TEXT = "Count your cash and compare your balances."

// android 13+ needs the runtime grant; on every version the user can still switch notifications off
fun canPostNotifications(context: Context): Boolean {
    val needsGrant = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
    if (needsGrant && context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return false
    return NotificationManagerCompat.from(context).areNotificationsEnabled()
}

// silent when not allowed: the user said no, so there is nothing to tell them
fun postBalanceReminder(context: Context) {
    if (!canPostNotifications(context)) {
        Log.i(TAG, "reminder skipped: notifications not allowed")
        return
    }
    try {
        val manager = NotificationManagerCompat.from(context)
        manager.createNotificationChannel(
            NotificationChannelCompat.Builder(CHANNEL_ID, NotificationManagerCompat.IMPORTANCE_DEFAULT)
                .setName(CHANNEL_NAME).build()
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_popup_reminder) // the manifest has no app icon; a platform drawable is always valid
            .setContentTitle(TITLE)
            .setContentText(TEXT)
            .setContentIntent(openAppIntent(context))
            .setAutoCancel(true)
            .build()
        manager.notify(NOTIFICATION_ID, notification)
    } catch (error: SecurityException) {
        Log.e(TAG, "reminder not posted: ${error.javaClass.simpleName}")
    }
}

private fun openAppIntent(context: Context): PendingIntent {
    val intent = Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
    return PendingIntent.getActivity(context, 0, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
}
```
All of this is `androidx.core` (`NotificationCompat`, `NotificationManagerCompat`, `NotificationChannelCompat`).
No new dependency.

### ReminderRow.kt
Markup: padding 4, gap 12. Label `Remind me on the 1st` at 15/500 (`bodyLarge.copy(fontWeight = Medium)`).
The sub-line `To count cash and start a fresh month` is in `labelSmall` `onSurfaceVariant`, with gap 2. Then a
Material3 `Switch` (52x32 by default, as designed) with these colours:
- `checkedTrackColor = primary`, `checkedThumbColor = surface`, `checkedBorderColor = primary`.
- `uncheckedTrackColor = LocalExtraColors.current.trackOff`, `uncheckedThumbColor = surface`,
  `uncheckedBorderColor = trackOff`.
```kotlin
@Composable
fun ReminderRow(isOn: Boolean, onToggle: (Boolean) -> Unit)
```

### BalancesViewModel.kt (edit)
Add `private val balanceReminder: BalanceReminder` after `balanceScan` (before `nowMillis`), and:
```kotlin
    private val isReminderOnState = MutableStateFlow(balanceReminder.isOn())
    val isReminderOn: StateFlow<Boolean> = isReminderOnState.asStateFlow()

    // a setting, not a balance: it applies at once and is not part of Save
    fun setReminder(isOn: Boolean) {
        balanceReminder.setOn(isOn)
        isReminderOnState.value = isOn
    }
```

### BalancesScreen.kt (edit)
- The factory passes `container.balanceReminder`.
- Put `ReminderRow` last in the scrolling body, after `ResultBoxes`:
```kotlin
    val context = LocalContext.current
    // the answer does not matter: the reminder stays on and the worker stays silent if notifications are refused
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    ReminderRow(isReminderOn) { isOn ->
        viewModel.setReminder(isOn)
        if (isOn && !canPostNotifications(context) && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
```

### AppContainer.kt (add)
`val balanceReminder: BalanceReminder = WorkManagerBalanceReminder(context.applicationContext, appPrefs)`, after
`appPrefs`.

### Tests
`FakeBalanceReminder(var isOnNow: Boolean = false) : BalanceReminder` records every `setOn` call in a list.

`ReminderRuleTest`:
- 1 Dec with last `"2026-11"` is true. 1 Dec with last `"2026-12"` is false.
- 3 Dec with last `"2026-11"` is true (grace 3). 4 Dec with last `""` is false.
- 2 Dec with last `""` is true.

`BalancesViewModelTest` (add; existing tests pass `FakeBalanceReminder()`):
- `isReminderOn` starts from `isOn()`.
- `setReminder(true)` records `true` and flips the state.
- `setReminder(false)` records `false`. A reminder change never upserts a month balance.

### Done when
- [ ] The manifest has `POST_NOTIFICATIONS`. The request runs only on API 33+ and only when the toggle turns on.
- [ ] Denying the permission leaves no error text and no crash. The worker logs one "skipped" line and marks
      the month.
- [ ] The notification text names no amount. The `PendingIntent` is `FLAG_IMMUTABLE`.
- [ ] The toggle off cancels the unique work. On uses `KEEP`.
- [ ] `git diff app/schemas` is empty. Build and tests green.

---

## Device check (the user does this; the verifier lists it and does not claim it)

**Balance coverage on the real inbox.**
1. Install the final build. Open the Log, tap "Compare with balances · optional" once, and wait a few seconds.
2. With the phone on USB: `adb logcat -d -s InboxBalanceScan`. Expect one line:
   `balance scan: bankMessages=N withBalanceWord=W read=R readWithoutBalanceWord=X droppedByCaptureFilter=D`.
3. Read it like this:
   - `R` close to `W` means the templates read almost every balance message.
   - `R` well below `W` means a balance shape is missed. The user opens one such SMS on the phone, and a later
     change adds a pattern to `balanceTemplates` with a synthetic test string. Never paste the real body into
     a file, a test or a chat with the model.
   - `X > 0` is fine: a transaction SMS that carries "Avl" wording differently still gave a balance.
   - `D > 0` means some balance-only alerts never reach the live pipeline (the capture gate drops them before
     the queue). The scan still stores them each time the screen opens. Open question 3.
   - For scale: about 1.2% of the user's SMS carry a balance, so `W` will be small, and most months will be
     typed by hand. That is expected.
4. Open the screen for this month. If a balance SMS arrived since the 1st, "Right now" shows it, and the hint
   names its date.

**Reminder.** Toggle "Remind me on the 1st" on. On Android 13+ the system asks once, and either answer leaves
the toggle on. Turning the toggle on marks the current month as handled, so moving the date to the 1st of
this month posts nothing. To test without waiting:
1. Set the phone date to the 1st, 2nd or 3rd of **next** month.
2. Find the job id with `adb shell dumpsys jobscheduler | grep -A3 com.aryan.expensetracker`.
3. Run it now with `adb shell cmd jobscheduler run -f com.aryan.expensetracker <id>`.

The notification appears only if notifications are allowed. Running the job a second time posts nothing.

**Needs a phone and cannot be checked headless:** the keyboard lifting the inputs inside the scrolling body
under the app Scaffold's `consumeWindowInsets`, the save bar above the 3-button navigation bar, the Switch
colours, and the notification icon rendering.

---

## Hand-offs

- **Phase 3 (cash).** Nothing to do. Cash rows (`entrySource = CASH`) count for the cash account
  automatically, and transfers between bank and cash are handled whatever their `entrySource`.
- **Phase 5 (recurring).** The balance step is `Step 1b` in `runSteps`, before the non-transaction filter, and
  it never returns. The notice step belongs in the ignore path. Each has its own key in `templates.json` and its
  own loader. The balance rescan (`InboxBalanceScan`) is separate from phase 5's notice rescan and shares no
  state.
- **Phase 7 (filters).** The balances screen reads `observeBetween` and ignores the Log's filters on purpose:
  balances are about the whole account. Task 16 changes `SpendingCard` to take a `rangeLabel` and wraps this
  row in `if (rangeLabel == null)`. The card then needs both parameters, `(summary, rangeLabel, onCompare)`.
  Task 16 also adds `onOpenFilters` to the `LogCallbacks` this task creates.

## Open questions (each has a default; the builder uses the default unless the user says otherwise)

1. **A typed "now" against a newer SMS balance.** Default: **the typed or saved figure wins** and stays until
   the user clears the field. A cleared field refills from SMS on the next visit. Alternative: a newer SMS
   balance replaces a saved one.
2. **Several account tails in the snapshots.** Default: **use the latest snapshot whatever its tail.** HANDOFF
   says the design assumes one account. `accountTail` is stored so this can change later without a migration.
3. **Balance-only alerts dropped by the capture gate (`droppedByCaptureFilter > 0`).** Default: **change
   nothing in this task.** The screen's scan still picks them up. Adding a word such as `"bal"` to
   `MONEY_WORDS` loosens the gate, which RULEBOOK allows, but it changes what every SMS does, so it needs the
   user's yes after they see the count.
4. **The reminder toggle applies at once, not on Save.** Default: **at once**. It is a setting, and pressing
   back should not lose it.
5. **Notification tap target.** Default: **opens the app on the Log.** A deep link to this month's balances is
   out of scope.
6. **Back with unsaved typing.** Default: **discarded without asking**, as the design's back arrow does.
7. **Prefill cash start from last month's "in wallet now".** Default: **no**. That figure was typed on some
   day, not at month end.
8. **Same-day precision.** Template rows are dated at the start of the bank's day, so a row from the same day
   as an SMS balance may fall on the wrong side of the bank window. Default: **accept**. It is off by at most
   one day's rows, and the user can type the figure instead.
9. **The scan runs on every open, over 400 days.** Default: **yes**. It is cheap, idempotent, picks up a
   template fix with no reset step, and keeps the coverage count fresh. Alternative: run it once behind a
   prefs flag.
10. **Past months.** Default: **reachable**, with "End of Nov (₹)" labels and the window capped at the month's
    last instant.
11. **RULEBOOK section 8.** `BalanceReaderTest` and the pipeline additions are pipeline logic, the ViewModel
    tests are allowed, and `BalanceMath`, `BalanceForm` and `BalanceText` are pure functions. `ReminderRuleTest`
    and `BalanceScanTallyTest` test pure decision functions that are neither display nor pipeline. They are
    small and guard behaviour that cannot be seen without a phone, but the user should confirm. If declined,
    drop only those two test files.
12. **Cash shows "Over-logged" until ATM withdrawals are re-typed.** An ATM withdrawal stays a SPENT bank row
    until the user re-types it as a `BANK_TO_CASH` transfer (task 11, open question 1). Until then, the cash
    box has no money coming in, so any logged cash spend makes it read "Over-logged", and the bank box counts
    the withdrawal as logged spending. Default: **accept**. The fix is re-typing the ATM rows, as task 11
    intends. This is not a bug in the screen.
13. **The window starts at an SMS "start" balance from before the 1st**, so "Logged" can include rows from the
    last 3 days of the previous month. Default: **accept**. The math is exact for the balance used, and the
    max age keeps it to a few days.
