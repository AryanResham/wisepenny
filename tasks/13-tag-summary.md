# Task 13 - Tag summary (roadmap phase 4)

Read `RULEBOOK.md` first, then `tasks/ROADMAP.md` (phase 4), then `tasks/11-schema-and-transaction-screen.md`
(its BINDING decisions 1, 4 and 7 and review amendment A10 apply here). Design:
`design-handoff/version 2/HANDOFF.md` (screen 6, "Tag summary"), `design-handoff/version 2/screens/Tags.dc.html`
(markup reference for every number below), `design-handoff/version 2/pics/Tag summary (from chat ⋯).png`, and
the header of `screens/Chat.dc.html` (lines 25-36, the three dots). `design-handoff/` is read-only and untracked:
read it from the main checkout `C:\Users\ADMIN\Desktop\project`.

Depends on phase 2 (task 11, all five units) and phase 3 (chat quick log) being merged and green on `v2-rework`.
This spec was written against HEAD `f99d0fc` plus task 11 unit 2 (uncommitted at the time). Where it names
code that task 11 unit 5 or phase 3 changes, it says so and uses the shape those specs promise:
- `Routes.TRANSACTION_DETAIL`, `Routes.transactionDetail(id)` and `navArgument` in `AppNavHost` (task 11 unit 5).
- `TransactionsScreen(onOpenTransaction: (Long) -> Unit)`, with `tagOne` and `RowSheet` gone (task 11 unit 5).
- The bottom bar already hidden on the transaction route (task 11 unit 5).
- `ChatScreen` restyled by phase 3, with a header Row holding the "Quick log" title. This spec does not rely on
  anything else inside it.

Paths below are relative to `app/src/main/java/com/aryan/expensetracker/` (main) and
`app/src/test/java/com/aryan/expensetracker/` (test), unless they start with `app/`.

## BINDING decisions (these override anything below that seems to disagree)

1. **No schema change. No migration. Ever.** Task 11 decision 1 is frozen. This task adds a DAO and queries
   only. `AppConfig.DATABASE_VERSION` stays `3`, no `Migration` class is added, no entity is touched, and
   `app/schemas/` has no diff. If a builder thinks a column is missing, they stop and ask.
2. **Totals rule (task 11 decision 4).**
   - Spent = `type = 'SPENT'` rows, summing `COALESCE(yourSharePaise, amountPaise)`.
   - Money in = `type = 'RECEIVED'` rows, summing `amountPaise`.
   - `TRANSFER` rows are in neither mode, tagged or not.
   - Untagged = `tag IS NULL` within the mode's type. That is the same rule as the Log's `isUntagged`, split
     by type.
3. **One grouped query per month and mode.** `GROUP BY tag` gives every tag's count and total plus the
   `NULL` group, which is the untagged line. Rows are never loaded to add them up. Expanded entries load
   for one tag at a time, and only while that tag is open.
4. **The tag-summary queries live in a new `TagSummaryDao` in `feature/tags/`.**
   - It is a second Room DAO over the same `transactions` table. RULEBOOK says DAOs live next to the feature
     that owns them, and this keeps `TransactionDao` and `FakeTransactionDao` untouched; phase 3 edits both.
   - Adding a DAO to `AppDatabase` does not change the exported schema or its identity hash.
5. **Sorting, the untagged split and percentages are done in Kotlin**, in `buildTagSummary`, so they are
   unit-tested. The SQL also orders by total, so the two agree, but the Kotlin order is the one the screen
   uses. Percentages use integer `Long` maths, rounded half up, and a zero denominator gives `0`.
6. **An entry shows the amount it adds to the tag's total**: `spentPaiseOf(row)` in Spent mode (the user's
   share when split) and `amountPaise` in Money in. So a tag's entries always add up to its total.
   Spent amounts are bare (`₹600`), as in the design. Money in is `+₹25,000` in the received colour.
7. **Month switching matches the Log.** It is a deliberate deviation: the design's header shows the month
   but has no arrows.
   - The screen opens on the calendar's current month.
   - The header carries the Log's two 44dp month buttons; "next" is disabled at the current month.
   - The label is `formatMonth` ("December 2026").
   - Changing month or mode collapses any open tag.
   - `MonthButton` moves from `LogHeader.kt` to `feature/common/MonthButton.kt`, so both screens use one
     composable. It is not duplicated.
8. **"Tag them" opens the Log on the summary's month, with the Untagged chip on and the search cleared.**
   - The hand-off is a tiny `LogLink` holder built once in `AppContainer`.
   - `TagSummaryViewModel.tagThem()` writes the month into it. `TransactionsViewModel` collects it, applies
     `showUntagged(month)` and clears it.
   - Then `navigateToTab(navController, Routes.TRANSACTIONS)` switches tabs, exactly as tapping the Log tab
     does.
   - **No optional-argument route is used.** `transactions?month=` would turn `destination.route` into the
     pattern, which breaks the bottom bar's `currentRoute == Routes.TRANSACTIONS` check and `navigateToTab`'s
     `popUpTo`.
   - **The `savedStateHandle` hand-off was also rejected.** It needs a guarded `getBackStackEntry` and a new
     `TransactionsScreen` parameter. `LogLink` needs neither, and a ViewModel test can drive it.
9. **The Chat header gets a three-dots menu with exactly one item, "Tag summary".**
   - The items are a `List<ChatMenuItem>` built in `AppNavHost`, so phase 5 adds its item in one line there.
   - An empty list draws no button (hidden, not stubbed).
   - `ChatScreen` gets exactly two edits: one parameter, and one call in its header Row (see unit 4).
10. **Route `tag-summary`, no bottom bar.** The design has a back arrow and no tabs. The bottom bar's
    exclusions become one `setOf(...)`, so phase 5 adds its route in one place.
11. **Entry taps open `transaction/{id}`** with `launchSingleTop = true` (task 11 A10). Back returns to the
    summary with the same tag still open, because the ViewModel lives on the summary's back stack entry.
12. **Colours come from the theme only.**
    - The overview bar track is `onPrimary.copy(alpha = AppConfig.OVERVIEW_BAR_TRACK_ALPHA)`, which is the
      design's white at 18%.
    - The tag share bar is `accentStrong` on `primaryContainer`.
    - No new token is added and no hex is written outside `DesignTokens.kt`.
13. **No new dependency.** The menu is material3's `DropdownMenu` (already on the classpath). The three-dots,
    chevron-up and chevron-down glyphs are added to `LineIcons.kt` from the design's SVG paths.
14. **New files live in `feature/tags/`** (two levels below the package root), except `MonthButton.kt`
    (`feature/common/`), `LogLink.kt` (`feature/transactions/`, the Log owns it) and `ChatMenu.kt` (`feature/chat/`).

## Goal

A Tag summary screen, opened from a three-dots menu in the Chat header. It has:
- A Spent / Money in toggle.
- A green overview card: the tagged total, the entry count, a tagged-vs-untagged bar, and
  "₹X still untagged (N entries) · Tag them". "Tag them" jumps to the Log for that month with the Untagged
  chip on.
- One row per tag, biggest first: name, entries, % of tagged, total and a share bar. A row expands to its
  entries, and each entry opens the Transaction screen.

All totals come from SQLite `GROUP BY tag` and honour shares and types.

## In scope

- `TagSummaryDao` (two grouped queries, one entries query) wired into `AppDatabase` and `AppContainer`.
- Pure functions for the summary maths and every display string, plus their tests.
- `TagSummaryViewModel` and `LogLink`, plus `TransactionsViewModel.showUntagged`, with ViewModel tests.
- The screen's composables, `MonthButton` moved to `feature/common`, and three new `LineIcons`.
- `ChatMenu` in the Chat header, the `tag-summary` route, and the hidden bottom bar on that route.

## Out of scope (do not build)

- The recurring-charges list and its menu item (phase 5); this task leaves a one-line slot for it.
- The filters sheet (phase 7). Balances (phase 6).
- Cash/Bank chips or the scope pill (phase 3 owns them).
- Any change to the Log's Untagged chip rule or its count.
- Tagging from the summary itself (no tag sheet here; the entry opens the Transaction screen, which tags).
- A per-tag budget, trend, chart, or comparison with last month.
- Expanding more than one tag at a time.
- A Chat-tab badge (RULEBOOK section 11: still none).
- Any schema change, migration, entity edit, or `TransactionDao` / `FakeTransactionDao` edit.
- Any UI or instrumented test.

## Work units

| Unit | What | Depends on |
|---|---|---|
| 1 | `TagSummaryDao`, `AppDatabase` / `AppContainer` lines, pure maths and text, `formatShortDate`, AppConfig, tests | - |
| 2 | `TagSummaryViewModel`, `LogLink`, `TransactionsViewModel.showUntagged`, ViewModel tests | 1 |
| 3 | Composables: header, toggle, overview, tag list, share bar, screen, chat menu, icons, `MonthButton` move | 2 |
| 4 | Wiring: route, bottom-bar set, Chat menu in the header, "Tag them" navigation | 3 |

Sequential, one unit at a time in the main checkout. Every unit must leave `gradlew.bat assembleDebug` and
`gradlew.bat test` green. Touch only the files the unit lists. The phone gets only the final build.

---

## Unit 1 - Queries and pure functions

### Files
```
main  core/config/AppConfig.kt              EDIT  three constants
main  feature/tags/TagSummaryDao.kt         NEW   TagTotal + three queries
main  core/db/AppDatabase.kt                EDIT  one abstract fun
main  core/AppContainer.kt                  EDIT  one val
main  feature/tags/TagSummary.kt            NEW   TagMode, TagRow, TagSummary, buildTagSummary, percents
main  feature/tags/TagSummaryText.kt        NEW   every string the screen shows
main  feature/common/DisplayFormat.kt       EDIT  formatShortDate
test  feature/tags/TagSummaryTest.kt        NEW
test  feature/tags/TagSummaryTextTest.kt    NEW
test  feature/common/DisplayFormatTest.kt   EDIT  one test
```

### AppConfig.kt (add, near `DISABLED_CONTENT_ALPHA`)
```kotlin
    // a tag's share bar never shrinks below this, so the smallest tag still shows a sliver
    const val TAG_BAR_MIN_PERCENT: Int = 3

    // the overview bar's track: white over the green card at the design's 18%
    const val OVERVIEW_BAR_TRACK_ALPHA: Float = 0.18f

    const val PERCENT_SCALE: Long = 100L
```

### TagSummaryDao.kt
```kotlin
package com.aryan.expensetracker.feature.tags

import androidx.room.Dao
import androidx.room.Query
import com.aryan.expensetracker.core.db.entity.TransactionEntity
import kotlinx.coroutines.flow.Flow

// one GROUP BY row; Room maps the column aliases onto these names, so they must match exactly
data class TagTotal(val tag: String?, val entryCount: Int, val totalPaise: Long)

@Dao
interface TagSummaryDao {

    // the month's spend per tag, the null tag being the untagged line; shares counted, money in and transfers not
    @Query(
        "SELECT tag, COUNT(*) AS entryCount, " +
            "SUM(CASE WHEN type = 'SPENT' THEN COALESCE(yourSharePaise, amountPaise) ELSE 0 END) AS totalPaise " +
            "FROM transactions " +
            "WHERE occurredAt >= :from AND occurredAt < :to AND type = 'SPENT' " +
            "GROUP BY tag ORDER BY totalPaise DESC, tag ASC"
    )
    fun observeSpentByTag(from: Long, to: Long): Flow<List<TagTotal>>

    // money in is always the full amount: a share only ever splits a spend
    @Query(
        "SELECT tag, COUNT(*) AS entryCount, SUM(amountPaise) AS totalPaise " +
            "FROM transactions " +
            "WHERE occurredAt >= :from AND occurredAt < :to AND type = 'RECEIVED' " +
            "GROUP BY tag ORDER BY totalPaise DESC, tag ASC"
    )
    fun observeReceivedByTag(from: Long, to: Long): Flow<List<TagTotal>>

    // one open tag's rows, newest first; loaded only while that tag is expanded
    @Query(
        "SELECT * FROM transactions " +
            "WHERE occurredAt >= :from AND occurredAt < :to AND type = :type AND tag = :tag " +
            "ORDER BY occurredAt DESC"
    )
    fun observeTagEntries(from: Long, to: Long, type: String, tag: String): Flow<List<TransactionEntity>>
}
```
Notes for the builder:
- The window is `>= :from AND < :to`, which matches `TransactionDao.observeBetween`, so both screens agree
  on which rows belong to a month. `occurredAt` is already indexed.
- The spent SUM uses the canonical `CASE` expression from task 11 decision 4. With `type = 'SPENT'` in the
  WHERE, the `ELSE 0` never fires. The CASE is kept so the expression reads identically everywhere.
  `COUNT(*)` counts only the mode's rows.
- A group exists only when it has rows, so `SUM` is never NULL and `totalPaise: Long` is safe.
- **The only headless check of this SQL is `assembleDebug`.** Room's KSP processor validates the table,
  columns and aliases against `TagTotal` at compile time. Unit tests use a fake (unit 2) and cannot run SQL.

### AppDatabase.kt
Add one line after `processedMessageDao()`, plus its import (`com.aryan.expensetracker.feature.tags.TagSummaryDao`):
```kotlin
    abstract fun tagSummaryDao(): TagSummaryDao
```
Nothing else changes: no entity, no version, no `exportSchema` change.

### AppContainer.kt
After `val processedMessageDao ...`, plus the import:
```kotlin
    val tagSummaryDao: TagSummaryDao = database.tagSummaryDao()
```

### TagSummary.kt (no Compose imports)
```kotlin
package com.aryan.expensetracker.feature.tags

import com.aryan.expensetracker.core.config.AppConfig

// the toggle; each mode reads exactly one row type
enum class TagMode(val label: String, val type: String) {
    SPENT("Spent", AppConfig.TYPE_SPENT),
    MONEY_IN("Money in", AppConfig.TYPE_RECEIVED),
}

data class TagRow(
    val tag: String,
    val entryCount: Int,
    val totalPaise: Long,
    val percentOfTagged: Int,
    val barPercent: Int,
)

data class TagSummary(
    val taggedPaise: Long,
    val taggedCount: Int,
    val untaggedPaise: Long,
    val untaggedCount: Int,
    val rows: List<TagRow>,
)

val EMPTY_TAG_SUMMARY: TagSummary = TagSummary(0L, 0, 0L, 0, emptyList())

// Step 1: split the untagged group off and total the rest, Step 2: percent each tag of that total, biggest first
fun buildTagSummary(totals: List<TagTotal>): TagSummary {
    var untaggedPaise = 0L
    var untaggedCount = 0
    var taggedPaise = 0L
    var taggedCount = 0
    val tagged = mutableListOf<TagTotal>()
    for (total in totals) {
        if (total.tag == null) {
            untaggedPaise += total.totalPaise
            untaggedCount += total.entryCount
            continue
        }
        taggedPaise += total.totalPaise
        taggedCount += total.entryCount
        tagged.add(total)
    }
    val rows = mutableListOf<TagRow>()
    for (total in tagged) rows.add(tagRowOf(total, taggedPaise))
    rows.sortWith(compareByDescending<TagRow> { it.totalPaise }.thenBy { it.tag })
    return TagSummary(taggedPaise, taggedCount, untaggedPaise, untaggedCount, rows)
}

// whole percent, rounded half up in integer maths; nothing to divide by means 0, never a crash
fun percentOf(part: Long, whole: Long): Int {
    if (whole <= 0L) return 0
    return ((part * AppConfig.PERCENT_SCALE + whole / 2) / whole).toInt()
}

// a bar for a tag that has money never drops below the design's minimum sliver
fun barPercentOf(part: Long, whole: Long): Int {
    if (part <= 0L) return 0
    return maxOf(AppConfig.TAG_BAR_MIN_PERCENT, percentOf(part, whole))
}

// how much of the mode's money carries a tag; the overview bar's fill
fun taggedSharePercent(summary: TagSummary): Int =
    percentOf(summary.taggedPaise, summary.taggedPaise + summary.untaggedPaise)

private fun tagRowOf(total: TagTotal, taggedPaise: Long): TagRow = TagRow(
    tag = total.tag.orEmpty(), // only tagged groups reach here
    entryCount = total.entryCount,
    totalPaise = total.totalPaise,
    percentOfTagged = percentOf(total.totalPaise, taggedPaise),
    barPercent = barPercentOf(total.totalPaise, taggedPaise),
)
```

### TagSummaryText.kt (no Compose imports)
```kotlin
package com.aryan.expensetracker.feature.tags

import com.aryan.expensetracker.core.config.AppConfig
import com.aryan.expensetracker.core.db.entity.TransactionEntity
import com.aryan.expensetracker.core.money.formatRupees
import com.aryan.expensetracker.core.money.formatTypedRupees
import com.aryan.expensetracker.feature.common.formatMonthName
import com.aryan.expensetracker.feature.common.formatShortDate
import com.aryan.expensetracker.feature.common.spentPaiseOf
import java.time.YearMonth
import java.time.ZoneId

private const val SEPARATOR: String = " · "
private const val SOURCE_SMS: String = "SMS"
private const val SOURCE_MANUAL_BANK: String = "Bank · added by you"
private const val FLAG_APPROX: String = "approx"
private const val FLAG_SHARE: String = "your share"

// "1 entry", "4 entries"
fun entryCountLabel(count: Int): String = if (count == 1) "1 entry" else "$count entries"

// "4 entries · 41% of tagged"
fun tagMetaLine(row: TagRow): String = "${entryCountLabel(row.entryCount)}$SEPARATOR${row.percentOfTagged}% of tagged"

fun overviewLabel(mode: TagMode): String = if (mode == TagMode.MONEY_IN) "Tagged money in" else "Tagged spend"

// "₹2,439 still untagged (2 entries)"
fun untaggedLine(summary: TagSummary): String =
    "${formatRupees(summary.untaggedPaise)} still untagged (${entryCountLabel(summary.untaggedCount)})"

// the overview bar's spoken label, since the bar itself is only a shape
fun taggedBarDescription(percent: Int, mode: TagMode): String =
    if (mode == TagMode.MONEY_IN) "$percent% of money in is tagged" else "$percent% of spend is tagged"

// money in carries a plus, spend is a bare magnitude as in the design; zero is just zero
fun formatModeAmount(paise: Long, mode: TagMode): String {
    if (mode == TagMode.SPENT || paise <= 0L) return formatRupees(paise)
    return formatTypedRupees(paise, AppConfig.TYPE_RECEIVED)
}

// what one entry adds to its tag: the user's share of a spend, the full amount of money in
fun entryPaiseOf(row: TransactionEntity): Long {
    if (row.type == AppConfig.TYPE_RECEIVED) return row.amountPaise
    return spentPaiseOf(row)
}

fun formatEntryAmount(row: TransactionEntity): String {
    val mode = if (row.type == AppConfig.TYPE_RECEIVED) TagMode.MONEY_IN else TagMode.SPENT
    return formatModeAmount(entryPaiseOf(row), mode)
}

// "3 Dec · UPI", "3 Dec · Cash · approx", "4 Dec · Bank · added by you", "3 Dec · UPI · your share"
fun entryMetaOf(row: TransactionEntity, zone: ZoneId): String {
    val parts = mutableListOf(formatShortDate(row.occurredAt, zone), sourceLabelOf(row))
    if (row.isApprox) parts.add(FLAG_APPROX)
    if (row.yourSharePaise != null) parts.add(FLAG_SHARE)
    return parts.joinToString(SEPARATOR)
}

// a month with nothing of this kind says so plainly instead of showing an empty card
fun emptyLine(mode: TagMode, month: YearMonth): String {
    val monthName = formatMonthName(month)
    if (mode == TagMode.MONEY_IN) return "No money in for $monthName."
    return "Nothing spent in $monthName."
}

// cash and hand-added bank rows say so; an sms row names its method, or just "SMS" when nothing says how
private fun sourceLabelOf(row: TransactionEntity): String {
    if (row.entrySource == AppConfig.ENTRY_CASH) return AppConfig.METHOD_CASH
    if (row.isManual) return SOURCE_MANUAL_BANK
    return row.method ?: SOURCE_SMS
}
```
`SOURCE_MANUAL_BANK` repeats `"Bank · added by you"`, which `RowText.kt` and `DetailText.kt` already hold
privately (task 11 A11). If phase 2's builder moved that string into `AppConfig`, use the `AppConfig`
constant here instead and drop the private one.

### DisplayFormat.kt (add; nothing existing changes)
```kotlin
// "3 Dec", an entry's date inside a month whose name and year the header already shows
fun formatShortDate(epochMillis: Long, zone: ZoneId): String =
    Instant.ofEpochMilli(epochMillis).atZone(zone).format(SHORT_DATE_FORMATTER)
```
(`SHORT_DATE_FORMATTER` already exists, private in that file, `"d MMM"`, `Locale.ENGLISH`.)

### Tests
Use `TEST_ZONE` and `testRow` from `feature/chat/ChatFixtures.kt`. Build timestamps as
`LocalDateTime.of(2026, 12, 3, 14, 15).atZone(TEST_ZONE).toInstant().toEpochMilli()`.

`TagSummaryTest`:
- **Untagged split.** `buildTagSummary([Food 2/101_000, null 2/243_900, Travel 4/68_000])` gives
  `taggedPaise 169_000`, `taggedCount 6`, `untaggedPaise 243_900`, `untaggedCount 2`, and rows
  `[Food, Travel]` with no row for the null group.
- **Sorting.** `[B 1/100, A 1/100, C 1/500]` sorts to `C, A, B` (total descending, then name).
- **Design numbers.** Food 101_000, Travel 68_000, Groceries 50_000, Bills 19_900, Leisure 10_000 give
  `percentOfTagged` 41, 27, 20, 8, 4. Leisure's `barPercent` is 4.
- **`percentOf`.**
  - `(1, 3)` gives 33.
  - `(1, 2)` gives 50.
  - `(5, 1000)` gives 1 (half up).
  - `(7, 0)` gives 0.
  - `(0, 0)` gives 0.
- **`barPercentOf`.** `(1, 1000)` gives 3 (the minimum). `(0, 1000)` gives 0. `(500, 1000)` gives 50.
- **`taggedSharePercent`.** Tagged 248_900 with untagged 243_900 gives 51. `EMPTY_TAG_SUMMARY` gives 0.
- **Empty input.** `buildTagSummary(emptyList())` equals `EMPTY_TAG_SUMMARY`.

`TagSummaryTextTest`:
- **`entryCountLabel`.** `1` gives `"1 entry"`, `4` gives `"4 entries"`, `0` gives `"0 entries"`.
- **`tagMetaLine`.** `TagRow("Food", 4, 101_000, 41, 41)` gives `"4 entries · 41% of tagged"`.
- **`untaggedLine`.** Untagged 243_900 / 2 gives `"₹2,439 still untagged (2 entries)"`.
- **`formatModeAmount`.**
  - `(248_900, SPENT)` gives `"₹2,489"`.
  - `(3_300_000, MONEY_IN)` gives `"+₹33,000"`.
  - `(0, MONEY_IN)` gives `"₹0"`.
- **`overviewLabel`.** `"Tagged spend"` / `"Tagged money in"`.
- **`taggedBarDescription`.** `(51, SPENT)` gives `"51% of spend is tagged"`.
- **`entryMetaOf`** (all on 3 Dec 2026 unless stated):
  - `method = UPI` gives `"3 Dec · UPI"`.
  - `method = null` gives `"3 Dec · SMS"`.
  - `entrySource = CASH, isApprox = true` gives `"3 Dec · Cash · approx"`.
  - `isManual = true` on 4 Dec gives `"4 Dec · Bank · added by you"`.
  - `method = UPI, yourSharePaise = 40_000` gives `"3 Dec · UPI · your share"`.
- **`entryPaiseOf`.** SPENT 100_000 with share 40_000 gives 40_000. RECEIVED 2_500_000 with a share set
  gives 2_500_000.
- **`formatEntryAmount`.** SPENT 60_000 gives `"₹600"`. RECEIVED 2_500_000 gives `"+₹25,000"`.
- **`emptyLine`.** `(SPENT, 2026-12)` gives `"Nothing spent in December."`. `(MONEY_IN, 2026-12)` gives
  `"No money in for December."`.

`DisplayFormatTest` (add): `formatShortDate(<3 Dec 2026 14:15>, TEST_ZONE)` gives `"3 Dec"`.

### Done when
- [ ] `TagSummaryDao` compiles under KSP (that is the SQL check) and both new test files pass
- [ ] `AppConfig.DATABASE_VERSION` is still `3`; `git diff --stat -- app/schemas` is empty; no new `Migration`
- [ ] `TransactionDao.kt`, `PipelineFakes.kt` and every file in `core/db/entity/` are untouched
- [ ] Build and tests green

---

## Unit 2 - ViewModels and the Log hand-off

### Files
```
main  feature/transactions/LogLink.kt                 NEW   one-shot "show this month's untagged" request
main  feature/transactions/TransactionsViewModel.kt   EDIT  logLink param, init collector, showUntagged
main  feature/transactions/TransactionsScreen.kt      EDIT  factory passes container.logLink (one line)
main  core/AppContainer.kt                            EDIT  val logLink
main  feature/tags/TagSummaryViewModel.kt             NEW
test  feature/tags/TagSummaryFakes.kt                 NEW   FakeTagSummaryDao
test  feature/tags/TagSummaryViewModelTest.kt         NEW
test  feature/transactions/TransactionsViewModelTest.kt  EDIT  buildViewModel passes a LogLink; three tests
```

### LogLink.kt
```kotlin
package com.aryan.expensetracker.feature.transactions

import java.time.YearMonth
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

// another screen asks the Log to show one month's untagged rows; held until the Log applies it, then cleared
class LogLink {
    private val requestState = MutableStateFlow<YearMonth?>(null)
    val untaggedRequest: StateFlow<YearMonth?> = requestState.asStateFlow()

    fun requestUntagged(month: YearMonth) {
        requestState.value = month
    }

    fun clear() {
        requestState.value = null
    }
}
```

### AppContainer.kt
Next to `captureMark`, plus the import:
```kotlin
    // "Tag them" on the tag summary hands its month to the Log through this
    val logLink: LogLink = LogLink()
```

### TransactionsViewModel.kt
- Append the constructor parameter `private val logLink: LogLink` as the **last** parameter.
- Add `showUntagged` with the other public functions:
```kotlin
    // the month's untagged rows and nothing else: search cleared so the list is the month, chip on, selection dropped
    fun showUntagged(month: YearMonth) {
        monthState.value = month
        queryState.value = ""
        filterState.value = LogFilter.UNTAGGED
        selectedIdsState.value = emptySet()
    }
```
- Add the `init` block **directly after the last property declaration (`isDatabaseEmpty`) and before the first
  function**. Never put it higher. Under `Dispatchers.Main.immediate` (and the tests'
  `UnconfinedTestDispatcher`) the collector runs during construction. Any state property declared below the
  `init` would still be null and crash.
```kotlin
    // the tag summary's "Tag them" lands here even while this tab is hidden; applied once, then cleared
    init {
        viewModelScope.launch {
            logLink.untaggedRequest.collect { month ->
                if (month == null) return@collect
                showUntagged(month)
                logLink.clear()
            }
        }
    }
```
The Log's back stack entry is the start destination and is never popped (`navigateToTab` pops *up to* it), so
this ViewModel is alive while Chat and the summary are showing. If it is not alive yet, the StateFlow keeps the
request until it is.

### TransactionsScreen.kt
In `rememberTransactionsViewModel`, add `container.logLink,` as the last argument to `TransactionsViewModel(...)`.
Nothing else in the file changes in this unit.

### TagSummaryViewModel.kt
```kotlin
package com.aryan.expensetracker.feature.tags

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.aryan.expensetracker.core.db.entity.TransactionEntity
import com.aryan.expensetracker.feature.common.monthStartMillis
import com.aryan.expensetracker.feature.transactions.LogLink
import java.time.YearMonth
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

// what the open tag's entries depend on, so one flatMapLatest covers month, mode and tag together
private data class EntryQuery(val month: YearMonth, val mode: TagMode, val tag: String?)

@OptIn(ExperimentalCoroutinesApi::class)
class TagSummaryViewModel(
    private val tagSummaryDao: TagSummaryDao,
    private val logLink: LogLink,
    startMonth: YearMonth,
) : ViewModel() {

    private val monthState = MutableStateFlow(startMonth)
    val month: StateFlow<YearMonth> = monthState.asStateFlow()

    private val modeState = MutableStateFlow(TagMode.SPENT)
    val mode: StateFlow<TagMode> = modeState.asStateFlow()

    private val expandedTagState = MutableStateFlow<String?>(null)
    val expandedTag: StateFlow<String?> = expandedTagState.asStateFlow()

    // one grouped query per month and mode; Room re-emits it whenever a row is re-tagged elsewhere
    val summary: StateFlow<TagSummary> = combine(monthState, modeState) { month, mode -> Pair(month, mode) }
        .flatMapLatest { (month, mode) -> observeTotals(month, mode) }
        .map { totals -> buildTagSummary(totals) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, EMPTY_TAG_SUMMARY)

    // only the open tag's rows are loaded, and only while it is open
    val entries: StateFlow<List<TransactionEntity>> =
        combine(monthState, modeState, expandedTagState) { month, mode, tag -> EntryQuery(month, mode, tag) }
            .flatMapLatest { query -> observeEntries(query) }
            .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    // an open tag belongs to the month and mode it was opened in, so switching either closes it
    fun changeMonth(step: Int) {
        monthState.value = monthState.value.plusMonths(step.toLong())
        expandedTagState.value = null
    }

    fun setMode(mode: TagMode) {
        if (mode == modeState.value) return
        modeState.value = mode
        expandedTagState.value = null
    }

    // one tag open at a time; tapping the open one closes it
    fun toggleTag(tag: String) {
        expandedTagState.value = if (expandedTagState.value == tag) null else tag
    }

    // the Log picks this up and shows the same month with the Untagged chip on
    fun tagThem() {
        logLink.requestUntagged(monthState.value)
    }

    private fun observeTotals(month: YearMonth, mode: TagMode): Flow<List<TagTotal>> {
        val from = monthStartMillis(month)
        val to = monthStartMillis(month.plusMonths(1))
        if (mode == TagMode.MONEY_IN) return tagSummaryDao.observeReceivedByTag(from, to)
        return tagSummaryDao.observeSpentByTag(from, to)
    }

    private fun observeEntries(query: EntryQuery): Flow<List<TransactionEntity>> {
        val tag = query.tag ?: return flowOf(emptyList())
        val from = monthStartMillis(query.month)
        val to = monthStartMillis(query.month.plusMonths(1))
        return tagSummaryDao.observeTagEntries(from, to, query.mode.type, tag)
    }
}
```
No `try/catch` is needed: these are Room Flows, as in `TransactionsViewModel`'s `observeBetween`. The ViewModel
does not cap "next month" itself. The header disables the button, exactly like the Log.

### TagSummaryFakes.kt (test)
```kotlin
package com.aryan.expensetracker.feature.tags

import com.aryan.expensetracker.core.db.entity.TransactionEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

// canned grouped results, since SQL cannot run here; it records what was asked so a test can check the window
class FakeTagSummaryDao(
    private val spentTotals: List<TagTotal>,
    private val receivedTotals: List<TagTotal>,
    private val entries: List<TransactionEntity>,
) : TagSummaryDao {
    val totalsWindows: MutableList<Pair<Long, Long>> = mutableListOf()
    val entryQueries: MutableList<String> = mutableListOf()

    override fun observeSpentByTag(from: Long, to: Long): Flow<List<TagTotal>> {
        totalsWindows.add(Pair(from, to))
        return flowOf(spentTotals)
    }

    override fun observeReceivedByTag(from: Long, to: Long): Flow<List<TagTotal>> {
        totalsWindows.add(Pair(from, to))
        return flowOf(receivedTotals)
    }

    override fun observeTagEntries(from: Long, to: Long, type: String, tag: String): Flow<List<TransactionEntity>> {
        entryQueries.add("$type/$tag")
        return flowOf(entries.filter { it.type == type && it.tag == tag })
    }
}
```

### Tests
Both ViewModel test classes use the existing pattern: `Dispatchers.setMain(UnconfinedTestDispatcher())` in
`@Before`, `resetMain()` in `@After`, `runTest` + `advanceUntilIdle()`. The fakes' flows are `flowOf` and
emit once (task 11 A12). So data is set up **before** the ViewModel is built, and assertions follow a
month, mode or toggle change, which re-queries through `flatMapLatest`. Use `START = YearMonth.of(2026, 12)`.

`TagSummaryViewModelTest`:
- **Opens on Spent for the start month.** Spent totals `[Travel 4/68_000, null 2/243_900, Food 4/101_000]`.
  `summary.value.rows.map { it.tag } == [Food, Travel]`, `untaggedCount == 2`, and `totalsWindows.last()`
  is `(monthStartMillis(START), monthStartMillis(START.plusMonths(1)))`.
- **Money in.** `setMode(MONEY_IN)` gives `summary.value.rows` from the received totals
  (`[Income 2/3_300_000]`), and `mode.value == MONEY_IN`.
- **Month switch.** `changeMonth(-1)` makes `totalsWindows.last()` November 2026's window, and
  `month.value == YearMonth.of(2026, 11)`.
- **Expand and collapse.** No entries query runs before anything is expanded (`entryQueries` is empty).
  `toggleTag("Food")` makes `expandedTag.value == "Food"`, `entryQueries.last() == "SPENT/Food"`, and
  `entries.value` holds only the SPENT Food row. That holds even though the fake also has a RECEIVED row
  tagged Food. A second `toggleTag("Food")` makes `expandedTag.value == null` and `entries.value` empty.
- **Switching collapses.** After `toggleTag("Food")`, each of `changeMonth(-1)` and `setMode(MONEY_IN)`
  leaves `expandedTag.value == null`. Use a fresh ViewModel for each.
- **"Tag them".** `changeMonth(-1)` then `tagThem()` makes `logLink.untaggedRequest.value == YearMonth.of(2026, 11)`.

`TransactionsViewModelTest`:
- Add the field `private val logLink = LogLink()`. `buildViewModel()` passes it as the last argument.
- **`showUntagged`** switches month, clears search, sets the chip and leaves only that month's untagged rows:
  - Seed: an untagged SPENT row and a tagged row both dated `monthStartMillis(lastMonth) + 1 day`, where
    `lastMonth = YearMonth.now().minusMonths(1)`, plus an untagged row dated now.
  - Build the ViewModel, `setQuery("SWIGGY")`, then call `showUntagged(lastMonth)`.
  - Expect `summary.value.month == lastMonth`, `query.value == ""`, `filter.value == UNTAGGED`, and
    `visibleRows.value` holding exactly the untagged last-month row.
- **A request through the link** is applied and cleared: build the ViewModel, `logLink.requestUntagged(lastMonth)`,
  `advanceUntilIdle()`. Expect `filter.value == UNTAGGED`, `summary.value.month == lastMonth`, and
  `logLink.untaggedRequest.value == null`.
- **A request made before the ViewModel exists** is applied on construction: `logLink.requestUntagged(lastMonth)`
  first, then build. Expect the same three assertions.

### Done when
- [ ] The `init` block sits below every property in `TransactionsViewModel`
- [ ] `LogLink.kt` is about 20 lines; if it lands at 19, that is an accepted exception to the 20-line floor, not padding to add
- [ ] Every existing `TransactionsViewModelTest` test still passes with only `buildViewModel` changed
- [ ] `TagSummaryViewModelTest` covers the six cases above
- [ ] Build and tests green

---

## Unit 3 - Composables (built, not yet reachable)

### Files
```
main  core/ui/theme/LineIcons.kt                EDIT  ChevronUp, ChevronDown, MoreDots + a fill helper
main  feature/common/MonthButton.kt             NEW   moved verbatim from LogHeader.kt, now public
main  feature/transactions/LogHeader.kt         EDIT  private MonthButton deleted, common one imported
main  feature/tags/TagSummaryHeader.kt          NEW   back, title, month, month buttons; ModeToggle
main  feature/tags/ShareBar.kt                  NEW   one rounded progress bar, two styles
main  feature/tags/OverviewCard.kt              NEW
main  feature/tags/TagList.kt                   NEW   the tag card, its rows and their entries
main  feature/tags/TagSummaryScreen.kt          NEW
main  feature/chat/ChatMenu.kt                  NEW   ChatMenuItem + the three-dots menu
```
Design px map 1:1 to dp and sp. Design dp/sp values stay inline in composables (task 10 A4). Text styles come
from `MaterialTheme.typography`; sizes map as 17/600 `titleMedium`, 15/600 `titleSmall`, 14 `bodyMedium`,
13 `bodySmall`, 12 `labelSmall`.

### LineIcons.kt
Add the three icons, and a private fill helper beside `strokeIcon`:
```kotlin
    val ChevronUp: ImageVector = strokeIcon("ChevronUp", "M6 15l6-6 6 6", 2f)
    val ChevronDown: ImageVector = strokeIcon("ChevronDown", "M6 9l6 6 6-6", 2f)
    // Chat.dc.html's three dots are filled circles of radius 1.6, not strokes
    val MoreDots: ImageVector = fillIcon(
        "MoreDots",
        "M3.4 12a1.6 1.6 0 1 0 3.2 0a1.6 1.6 0 1 0 -3.2 0" +
            "M10.4 12a1.6 1.6 0 1 0 3.2 0a1.6 1.6 0 1 0 -3.2 0" +
            "M17.4 12a1.6 1.6 0 1 0 3.2 0a1.6 1.6 0 1 0 -3.2 0",
    )
```
```kotlin
// a 24x24 filled vector from svg path data; Icon's tint recolours it like the stroke icons
private fun fillIcon(name: String, pathData: String): ImageVector =
    ImageVector.Builder(
        name = name,
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).addPath(
        pathData = addPathNodes(pathData),
        fill = SolidColor(DesignTokens.TEXT),
    ).build()
```
Do not use `Icons.Default.MoreHoriz`: it is in material-icons-extended, which is not a dependency.

### MonthButton.kt (feature/common)
Move `MonthButton` out of `LogHeader.kt` **unchanged in body**, drop `private`, and change the package to
`com.aryan.expensetracker.feature.common`. Bring the imports it uses: `background`, `border`, `clickable`,
`Box`, `size`, `CircleShape`, `Icon`, `MaterialTheme`, `Alignment`, `Modifier`, `clip`, `Role`,
`contentDescription`, `semantics`, `dp`, `AppConfig`, `LineIcons`. Signature:
```kotlin
// a 44dp outlined circle; the icon carries no label, so the box carries the spoken one
@Composable
fun MonthButton(step: Int, isEnabled: Boolean, onMonthChange: (Int) -> Unit)
```
`LogHeader.kt`: delete the private copy, add `import com.aryan.expensetracker.feature.common.MonthButton`,
and remove imports only the deleted function used (`background`, `border`, `clickable`, `Box`, `size`,
`CircleShape`, `Icon`, `clip`, `Role`, `contentDescription`, `semantics`, `LineIcons`; keep `AppConfig` only
if something else still uses it, otherwise remove it). The two call sites in `LogHeader` do not change.

### TagSummaryHeader.kt
```kotlin
// markup lines 22-31: back arrow, "Tag summary" over the month, and (unlike the markup) the Log's month buttons
@Composable
fun TagSummaryHeader(month: YearMonth, onBack: () -> Unit, onMonthChange: (Int) -> Unit)

// markup lines 33-39: a soft-fill track holding one white segment for the picked mode
@Composable
fun ModeToggle(mode: TagMode, onPick: (TagMode) -> Unit)
```
- **Header Row**: `fillMaxWidth().padding(start = 12.dp, end = 20.dp, top = 8.dp, bottom = 8.dp)`, centred
  vertically, `spacedBy(8.dp)`.
  1. **Back button**: a 44dp `Box` with `clip(CircleShape)` and
     `clickable(role = Role.Button, onClick = onBack)`, with semantics `contentDescription = "Back"`. Inside,
     `Icon(LineIcons.ChevronLeft, null, tint = colorScheme.primary, Modifier.size(22.dp))`.
  2. **Title Column** (`weight(1f)`, `spacedBy(1.dp)`): `"Tag summary"` in `titleMedium` / `onSurface`, then
     `formatMonth(month)` in `labelSmall` / `onSurfaceVariant`.
  3. **Month buttons**: `Row(spacedBy(4.dp))` with `MonthButton(-1, true, onMonthChange)` and
     `MonthButton(1, month < YearMonth.now(), onMonthChange)`, the same rule as `LogHeader`.
- **ModeToggle**: an outer `padding(start = 20.dp, end = 20.dp, top = 4.dp)`. The inner
  `Row(fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(colorScheme.primaryContainer).padding(4.dp),
  spacedBy(4.dp))` holds `for (option in TagMode.entries) ModeSegment(option, option == mode, onPick)`.
- **`private fun RowScope.ModeSegment(option: TagMode, isSelected: Boolean, onPick: (TagMode) -> Unit)`**:
  - A `Box` with `weight(1f).heightIn(min = 40.dp)`.
  - When selected, add `.shadow(1.dp, RoundedCornerShape(10.dp)).background(colorScheme.surface,
    RoundedCornerShape(10.dp))`; when not, add nothing. **No `Color.Transparent`.**
  - Then `.clip(RoundedCornerShape(10.dp)).selectable(selected = isSelected, role = Role.Tab) { onPick(option) }`,
    with content centred.
  - Text: `option.label` in `bodyMedium`, weight `SemiBold` when selected and `Medium` when not, colour
    `onSurface` when selected and `primary` when not.

### ShareBar.kt
```kotlin
// a bar's height and its two colours; the overview and the tag rows use different ones
data class BarStyle(val height: Dp, val track: Color, val fill: Color)

// a rounded track with a fill of percent width; a percent outside 0..100 is clamped, never a crash
@Composable
fun ShareBar(percent: Int, style: BarStyle, modifier: Modifier = Modifier)
```
- Outer `Box(modifier.fillMaxWidth().height(style.height).clip(RoundedCornerShape(style.height / 2)).background(style.track))`.
- Inner fill: `Box(Modifier.fillMaxWidth(fraction).height(style.height).clip(RoundedCornerShape(style.height / 2)).background(style.fill))`,
  with `fraction = percent.coerceIn(0, 100) / AppConfig.PERCENT_SCALE.toFloat()`. A Float is fine here: it is
  a width, not money.
- `BarStyle` takes a `Color` value from the theme at the call site. It never takes a literal.

### OverviewCard.kt
```kotlin
// markup lines 43-60: the green card; the untagged line is hidden when there is nothing untagged
@Composable
fun OverviewCard(summary: TagSummary, mode: TagMode, onTagThem: () -> Unit)
```
- **Card**: `Column(fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(colorScheme.primary)
  .padding(horizontal = 18.dp, vertical = 16.dp), spacedBy(10.dp))`.
  1. **Label**: `overviewLabel(mode)` in `bodySmall`, colour `primaryContainer`.
  2. **Figures Row** (`spacedBy(10.dp)`; both texts use `Modifier.alignByBaseline()`):
     - Total: `formatModeAmount(summary.taggedPaise, mode)` in
       `tabularStyle(typography.displaySmall.copy(fontSize = 32.sp, lineHeight = 36.sp, letterSpacing = (-0.64).sp))`,
       colour `onPrimary`.
     - Count: `entryCountLabel(summary.taggedCount)` in `bodySmall`, colour `primaryContainer`.
  3. **Bar**: with `val percent = taggedSharePercent(summary)` at the top of the function,
     `ShareBar(percent, BarStyle(8.dp, colorScheme.onPrimary.copy(alpha =
     AppConfig.OVERVIEW_BAR_TRACK_ALPHA), colorScheme.primaryContainer), Modifier.semantics {
     contentDescription = taggedBarDescription(percent, mode) })`.
  4. **Untagged link**: only `if (summary.untaggedCount > 0)`. A
     `Row(fillMaxWidth().heightIn(min = 44.dp).clickable(role = Role.Button, onClick = onTagThem), centred
     vertically)` holds:
     - `Text(untaggedLine(summary), bodySmall, onPrimary, Modifier.weight(1f))`.
     - `Row(spacedBy(4.dp))` with `Text("Tag them", bodySmall.copy(fontWeight = SemiBold), onPrimary)` and
       `Icon(LineIcons.ChevronRight, null, tint = onPrimary, Modifier.size(14.dp))`.

### TagList.kt
```kotlin
// what the tag card shows, gathered so its composables stay at two parameters
data class TagListContent(
    val rows: List<TagRow>,
    val mode: TagMode,
    val expandedTag: String?,
    val entries: List<TransactionEntity>,
)

data class TagListCallbacks(val onToggle: (String) -> Unit, val onOpenEntry: (Long) -> Unit)

// markup lines 62-104: one white card, a divider between tags, the open tag's entries under its row
@Composable
fun TagListCard(content: TagListContent, callbacks: TagListCallbacks)

private data class TagRowView(val row: TagRow, val amountText: String, val isExpanded: Boolean)

@Composable
private fun TagRowItem(view: TagRowView, onToggle: (String) -> Unit)

@Composable
private fun EntryList(entries: List<TransactionEntity>, onOpenEntry: (Long) -> Unit)

@Composable
private fun EntryLine(row: TransactionEntity, onOpenEntry: (Long) -> Unit)
```
- **`TagListCard`**: `Column(fillMaxWidth().clip(shape).background(colorScheme.surface)
  .border(1.dp, colorScheme.outlineVariant, shape))`, with `shape = RoundedCornerShape(18.dp)`. Loop
  `for ((index, row) in content.rows.withIndex())`:
  - When `index > 0`: `HorizontalDivider(thickness = 1.dp, color = LocalExtraColors.current.divider)`.
  - `val isExpanded = row.tag == content.expandedTag`.
  - `TagRowItem(TagRowView(row, formatModeAmount(row.totalPaise, content.mode), isExpanded), callbacks.onToggle)`.
  - `if (isExpanded) EntryList(content.entries, callbacks.onOpenEntry)`.
- **`TagRowItem`** is a `Column` with `fillMaxWidth().clickable(onClickLabel = if (isExpanded) "Collapse" else
  "Expand") { onToggle(row.tag) }.padding(horizontal = 16.dp, vertical = 14.dp)` and `spacedBy(8.dp)`:
  - **Top Row** (centred, `spacedBy(10.dp)`):
    - A `Column(weight(1f), spacedBy(2.dp))` with the tag name in `titleSmall` and `tagMetaLine(row)` in
      `labelSmall` / `onSurfaceVariant`.
    - `amountText` in `tabularStyle(titleSmall)` / `onSurface`.
    - `Icon(if (isExpanded) LineIcons.ChevronUp else LineIcons.ChevronDown, null, tint = primary,
      Modifier.size(18.dp))`.
  - **Bar**: `ShareBar(row.barPercent, BarStyle(6.dp, colorScheme.primaryContainer,
    LocalExtraColors.current.accentStrong))`.
- **`EntryList`**: `Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 10.dp))`, with one
  `EntryLine` per entry.
- **`EntryLine`**: `HorizontalDivider(1.dp, LocalExtraColors.current.divider)`, then a
  `Row(fillMaxWidth().heightIn(min = 48.dp).clickable(role = Role.Button) { onOpenEntry(row.id) }`,
  centred, `spacedBy(10.dp))` holding:
  - A `Column(weight(1f), spacedBy(2.dp))` with `displayNameOf(row)` in `bodyMedium`, `maxLines = 1`,
    `overflow = TextOverflow.Ellipsis`, then `entryMetaOf(row, ZoneId.systemDefault())` in `labelSmall` /
    `onSurfaceVariant`.
  - `formatEntryAmount(row)` in `tabularStyle(bodyMedium.copy(fontWeight = FontWeight.Medium))`, colour
    `amountColorForType(row.type)` (task 11, `DisplayFormat.kt`).
- `displayNameOf` is imported from `feature.transactions` (`RowText.kt`, public). It is the Log's own
  description-or-payee rule, so a tagged row reads the same on both screens.

### TagSummaryScreen.kt
```kotlin
// what the list under the header needs, gathered so SummaryList stays at two parameters
private data class SummaryListContent(
    val month: YearMonth,
    val mode: TagMode,
    val summary: TagSummary,
    val expandedTag: String?,
    val entries: List<TransactionEntity>,
)

private data class SummaryListActions(
    val onTagThem: () -> Unit,
    val onToggle: (String) -> Unit,
    val onOpenEntry: (Long) -> Unit,
)

@Composable
fun TagSummaryScreen(onBack: () -> Unit, onOpenTransaction: (Long) -> Unit, onOpenLog: () -> Unit) {
    val viewModel = rememberTagSummaryViewModel()
    val month by viewModel.month.collectAsState()
    val mode by viewModel.mode.collectAsState()
    val summary by viewModel.summary.collectAsState()
    val expandedTag by viewModel.expandedTag.collectAsState()
    val entries by viewModel.entries.collectAsState()

    Column(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        TagSummaryHeader(month, onBack, viewModel::changeMonth)
        ModeToggle(mode, viewModel::setMode)
        SummaryList(
            content = SummaryListContent(month, mode, summary, expandedTag, entries),
            actions = SummaryListActions(
                onTagThem = {
                    viewModel.tagThem()
                    onOpenLog()
                },
                onToggle = viewModel::toggleTag,
                onOpenEntry = onOpenTransaction,
            ),
        )
    }
}

@Composable
private fun rememberTagSummaryViewModel(): TagSummaryViewModel {
    val container = (LocalContext.current.applicationContext as ExpenseTrackerApp).container
    return viewModel(
        factory = viewModelFactory {
            initializer { TagSummaryViewModel(container.tagSummaryDao, container.logLink, YearMonth.now()) }
        }
    )
}
```
- **`SummaryList(content, actions)`**: a `LazyColumn(fillMaxSize(), contentPadding = PaddingValues(start = 20.dp,
  end = 20.dp, top = 16.dp, bottom = 24.dp), verticalArrangement = spacedBy(16.dp))` with three items:
  1. `item(key = "overview") { OverviewCard(content.summary, content.mode, actions.onTagThem) }`.
  2. If `content.summary.rows.isEmpty() && content.summary.untaggedCount == 0`, add
     `item(key = "empty") { Text(emptyLine(content.mode, content.month), bodyMedium, onSurfaceVariant,
     textAlign = Center, Modifier.fillMaxWidth().padding(vertical = 24.dp)) }`. This matches the Log's
     `EmptyMessage`.
  3. If `content.summary.rows.isNotEmpty()`, add `item(key = "tags") { TagListCard(TagListContent(content.summary.rows,
     content.mode, content.expandedTag, content.entries), TagListCallbacks(actions.onToggle, actions.onOpenEntry)) }`.
- The whole tag card is one lazy item. A month has at most `AppConfig.TAGS.size` tags, and one open tag
  holds at most a few hundred rows, so this stays simple.
- No `Scaffold` is needed: the app Scaffold already applied the system bars, and the bottom bar is hidden on
  this route (unit 4).

### ChatMenu.kt
```kotlin
package com.aryan.expensetracker.feature.chat

// one entry in the chat header's three-dots menu; a screen reachable from chat is one of these
data class ChatMenuItem(val label: String, val onClick: () -> Unit)

// Chat.dc.html line 33: a 44dp button with the three dots; no items means no button at all
@Composable
fun ChatMenu(items: List<ChatMenuItem>) {
    if (items.isEmpty()) return
    var isOpen by remember { mutableStateOf(false) }
    Box {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(RoundedCornerShape(12.dp))
                .clickable(role = Role.Button) { isOpen = true }
                .semantics { contentDescription = "More" },
            contentAlignment = Alignment.Center,
        ) {
            Icon(LineIcons.MoreDots, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
        }
        DropdownMenu(expanded = isOpen, onDismissRequest = { isOpen = false }) {
            for (item in items) {
                DropdownMenuItem(
                    text = { Text(item.label, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface) },
                    onClick = {
                        isOpen = false
                        item.onClick()
                    },
                )
            }
        }
    }
}
```
`DropdownMenu`'s default container is `surfaceContainer`. `Theme.kt` maps that to `SURFACE`, so the menu is
white with no purple tint. Do not pass a colour literal.

### Tests
None new. Everything testable in this unit is a composable. The strings and maths they call are covered by
unit 1.

### Done when
- [ ] `grep -rn "Color(0x\|Color\.[A-Z]" app/src/main/java/com/aryan/expensetracker/feature` finds nothing
- [ ] `grep -n "fun MonthButton" -r app/src/main/java` finds only `feature/common/MonthButton.kt`
- [ ] The Log header looks and behaves exactly as before (same two calls; read the diff)
- [ ] Every new file is 20-200 lines
- [ ] `TagSummaryScreen` and `ChatMenu` are not referenced yet (reached in unit 4)
- [ ] Build and tests green

---

## Unit 4 - Wiring

### Files
```
main  core/nav/AppNavHost.kt       EDIT  TAG_SUMMARY route, bar exclusion set, chat menu items, summary destination
main  feature/chat/ChatScreen.kt   EDIT  exactly two edits: one parameter, one ChatMenu call in the header
```

### AppNavHost.kt
Baseline is task 11 unit 5's version, which already has `TRANSACTION_DETAIL`, `transactionDetail(id)` and
the `navArgument` destination.
```kotlin
object Routes {
    // ...existing constants unchanged...
    const val TAG_SUMMARY: String = "tag-summary"
}

private const val TAG_SUMMARY_LABEL: String = "Tag summary"

// screens pushed over a tab carry their own back arrow, so no tabs show under them
private val ROUTES_WITHOUT_TABS: Set<String> = setOf(Routes.ONBOARDING, Routes.TRANSACTION_DETAIL, Routes.TAG_SUMMARY)
```
- `bottomBar`: the condition becomes `if (currentRoute !in ROUTES_WITHOUT_TABS)`. Keep the existing onboarding
  comment above it.
- The CHAT destination:
```kotlin
            composable(Routes.CHAT) {
                val menuItems = remember(navController) { chatMenuItems(navController) }
                ChatScreen(menuItems = menuItems)
            }
```
  If phase 3 already passes arguments to `ChatScreen`, keep them and add `menuItems = menuItems`.
- The new destination:
```kotlin
            composable(Routes.TAG_SUMMARY) {
                TagSummaryScreen(
                    onBack = { navController.popBackStack() },
                    onOpenTransaction = { id ->
                        navController.navigate(Routes.transactionDetail(id)) { launchSingleTop = true }
                    },
                    onOpenLog = { navigateToTab(navController, Routes.TRANSACTIONS) },
                )
            }
```
- The new private function:
```kotlin
// the chat header's three-dots items; a screen reachable from chat is one line here
private fun chatMenuItems(navController: NavController): List<ChatMenuItem> = listOf(
    ChatMenuItem(TAG_SUMMARY_LABEL) { navController.navigate(Routes.TAG_SUMMARY) { launchSingleTop = true } },
)
```
  Phase 5 adds `ChatMenuItem(RECURRING_LABEL) { ... }` as a second line in that list and its route to
  `ROUTES_WITHOUT_TABS`. Nothing else.
- Imports: `ChatMenuItem`, `TagSummaryScreen`, `androidx.compose.runtime.remember` (already imported).
- "Tag them" order: the ViewModel's `tagThem()` writes `LogLink` first. The Log's ViewModel applies it at
  once, because it is alive under Chat. Then `navigateToTab` pops the Chat stack, saving it, and shows the
  Log. Later, tapping the Chat tab restores `[CHAT, TAG_SUMMARY]`, as per-tab stacks do (open question 3).

### ChatScreen.kt (exactly two edits; nothing else in the file changes)
Phase 3 restyles this file, so anchors are given first. The HEAD line numbers (`f99d0fc`) are for reference.

1. **Signature.** `fun ChatScreen()` (HEAD line 48) becomes `fun ChatScreen(menuItems: List<ChatMenuItem>)`.
   If phase 3 gave it parameters, append `menuItems: List<ChatMenuItem>` as the last one.
2. **The button.** In the header Row phase 3 built (the Row holding the "Quick log" title Column, per
   `Chat.dc.html` lines 25-36), add `ChatMenu(menuItems)` as that Row's **last child**, after the title Column.
   The title Column already has `weight(1f)` in the design, so the button sits at the end.
   - **Fallback, only if phase 3 shipped no header Row:** insert this as the first child of the root
     `Column(modifier = Modifier.fillMaxSize().imePadding())` (HEAD line 67):
```kotlin
        Row(modifier = Modifier.fillMaxWidth().padding(end = 8.dp), horizontalArrangement = Arrangement.End) {
            ChatMenu(menuItems)
        }
```
   - **Second fallback, if phase 3 put the header in its own composable** (a private fun in `ChatScreen.kt`
     or a separate file such as `ChatHeader.kt`): pass `menuItems` from `ChatScreen` into it as one extra
     last parameter, and add `ChatMenu(menuItems)` as that header Row's last child. If that composable lives
     in another file, that file is the one extra file this unit touches, and the builder names it in the report.
   `ChatMenu` and `ChatMenuItem` are in the same package, so there is no import. Do not touch the message
   list, input bar, ViewModel or proposal cards.

### Tests
None new: navigation and composition are not unit-testable under RULEBOOK section 8. The behaviour behind
"Tag them" is covered by unit 2's ViewModel tests.

### Done when
- [ ] The Chat header shows a three-dots button; its menu has exactly one item, "Tag summary", which opens the screen
- [ ] The summary screen has no bottom bar; back returns to Chat
- [ ] Tapping an entry opens `transaction/<id>`; back returns to the summary with the same tag open
- [ ] "Tag them" lands on the Log tab, in the summary's month, with the Untagged chip selected and the search empty
- [ ] `git diff` of `ChatScreen.kt` shows only the parameter and the `ChatMenu` call (or one of the two fallbacks)
- [ ] `grep -rn "DATABASE_VERSION" app/src/main` still shows `3`; `git diff --stat -- app/schemas` is empty
- [ ] Build and tests green

### Needs a phone (the verifier lists these, it does not claim them)
- The dropdown menu's position and look under the header.
- Live refresh. Re-tagging an entry in the Transaction screen and pressing back moves it to its new tag
  without reopening the summary, because Room re-emits the grouped Flow.
- "Tag them" from a past month shows that month on the Log.
- Spent and Money in totals match the Log's spending card total and Received figure for the same month.
  Tagged plus untagged should equal Spent, and the same for Received.

---

## Open questions (each has a default; the builder uses the default unless the user says otherwise)

1. **In Money in mode, "Tag them" opens the Log's Untagged chip, which also lists untagged *spends*.** The
   chip has no type split (that is phase 7's Type filter). Default: **accept**. The month and chip are right,
   and money-in rows are few. Alternative: hide "Tag them" in Money in mode.
2. **The summary's untagged count and the Log chip's count can differ.** The summary counts one type; the
   chip counts spends and money in. Default: **accept**, for the same reason.
3. **After "Tag them", tapping the Chat tab returns to the Tag summary, not the bare chat.** That is standard
   per-tab back stacks: `navigateToTab` saves Chat's stack. Default: **accept**. Alternative: pop the summary
   before switching (`navController.popBackStack(Routes.CHAT, false)` then `navigateToTab`).
4. **Expand the biggest tag on open, as the design's sample state does?** Default: **no, everything starts
   collapsed.** It needs no "first load" logic, and the overview already answers "where did it go".
5. **Entry amount when a spend is split.** Default: **the user's share**, with "your share" in the meta line,
   so entries add up to the tag total (decision 6). Alternative: show the full amount and let the sum differ.
6. **Which month does the summary open on?** Default: **the current calendar month**, not the month the Log
   happens to show. Sharing the Log's month would need its month state moved into `AppContainer`.
   Alternative: a shared month holder, if the user wants the two screens locked together.
7. **Tagged transfers.** A transfer keeps any old tag but is excluded from both modes. Default: **excluded**
   (decision 2), matching the Log's totals.
8. **An empty month** shows the overview card at `₹0` / `0 entries` with an empty bar, then one line
   ("Nothing spent in December."). Default: **as specified**. If only untagged rows exist, the tag card is
   hidden and the overview's untagged line is the call to action.
9. **"SMS" as the source label for a model-read row with no method.** Default: **yes** (`"3 Dec · SMS"`), the
   same fallback the Log's meta line uses.
