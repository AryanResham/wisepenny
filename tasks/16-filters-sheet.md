# Task 16 - Filters sheet (roadmap phase 7)

Read `RULEBOOK.md` first, then `tasks/ROADMAP.md` (phase 7), then the BINDING decisions and the hand-off
notes of `tasks/11-schema-and-transaction-screen.md`. Design: `design-handoff/version 2/HANDOFF.md`
(screen 3), `design-handoff/version 2/screens/Filters.dc.html` (markup reference for every number below),
`design-handoff/version 2/screens/Main.dc.html` lines 40-49 (the filter button) and
`design-handoff/version 2/pics/Filters sheet.png`. `design-handoff/` is read-only.

Paths are relative to `app/src/main/java/com/aryan/expensetracker/` (main) and
`app/src/test/java/com/aryan/expensetracker/` (test).

Planned by Opus 5.5 against branch `v2-rework` at `c666a4e` (task 11 units 1-2 committed).

## What this task assumes is already merged (read this before unit 1)

This is the last phase built. It assumes phases 2-6 are merged and green. The code is written against
`c666a4e` plus these expected changes. **If reality differs, follow the "if different" column. Do not
re-plan the task.**

| Assumed | If different |
|---|---|
| Task 11 units 3-5 landed. The row tap opens `transaction/{id}`. `tagOne` and `RowSheet` are gone. `TransactionsScreen(onOpenTransaction: (Long) -> Unit)`. `AppConfig.EDIT_DATE_PATTERN = "d MMM uuuu"` exists. | If `EDIT_DATE_PATTERN` is missing, add it to `AppConfig` exactly as task 11 unit 3 specifies. Nothing else here depends on task 11 units 3-5. |
| Phase 3 added `CASH` and `BANK` to `LogFilter`, the chips are shown only when `hasCash`, and `filterRows` handles them. `MonthSummary` may have gained `cashSpentPaise`, and the summary's big number may follow the Cash/Bank chip. | Nothing to adapt. This task never touches `LogFilter`, `filterRows`, `QuickFilterChips` or `MonthSummary`. Chips keep running in Kotlin on whatever list the DAO returns. |
| Phase 3 may have added a flow (for example `filterState` or `hasCash`) to the `summary` `combine`. | This task only **swaps** `monthState` for `window` in that `combine`, so the input count does not change. If `monthState` is no longer an input, swap whatever reads the month. |
| Phase 3 may have given `SpendingCard` an extra parameter (scope or chip). | Add `rangeLabel: String?` as the next parameter. If that makes four, gather `summary`, `rangeLabel` and the phase 3 value into `data class SpendingCardContent` in `SpendingCard.kt` and pass that one object. |
| Phase 6 unhid a "Compare with balances · optional" row at the bottom of `SpendingCard`. | Wrap that row in `if (rangeLabel == null)`. If there is no such row, skip that line. |
| Phase 3 may have given `LogHeader` an extra parameter (scope pill). | Same rule as `SpendingCard`: if `rangeLabel` makes four, gather them into `data class LogHeaderContent` in `LogHeader.kt`. |
| No other phase declared any of this task's public top-level names in `feature.transactions`: `DayRange`, `LogWindow`, `SheetFilters`, `NO_SHEET_FILTERS`, `WindowBounds`, `LogQueryInput`, `LogQuery`, `windowBounds`, `buildLogQuery`, `escapeForLike`, `paidViaOf`, `formatRangeLabel`, `hasSheetFilters`, `UNTAGGED_CHOICE`, `DateChoice`, `TypeChoice`, `FilterForm`, `AppliedFilters`, `formFromState`, `defaultFilterForm`, `applyFilterForm`, `NO_SEGMENT_PICKED`, `FilterSectionTitle`, `FilterSegments`, `FilterCheckPills`, `FieldSpec`, `FilterTextField`, `FiltersSheet`, `LogSearchRow`, `SearchRowActions`. | Before units 1 and 3, run `grep -rnw "<Name>" app/src/main` for each name. If any hit is a declaration from another phase, add a `Filter` prefix (or `Log` for the query names) to yours and say so in the report. |
| `observeSearch` has no caller outside `TransactionsViewModel`. | Delete it from `TransactionDao` and `FakeTransactionDao` in unit 2 only if `grep -rn "observeSearch" app/src` finds no other caller. Otherwise leave it. |
| `TransactionsViewModel` still holds `monthState`, `queryState`, `filterState`, `selectedIdsState`, `monthRows`, `rows`, `visibleRows`, `untaggedCount`, `summary` and the private `escapeForLike`, shaped as at `c666a4e`. | Keep the same idea. Every flow that reads `monthState` for a **window** reads `window` instead. The list flow reads `observeLog`. The card and the untagged count read `observeBetween(window)`. |

Run `git log --oneline -15` and skim `TransactionsViewModel.kt`, `TransactionsScreen.kt` and `SpendingCard.kt`
before unit 2. Say in your report which rows of the table above you hit.

## BINDING decisions (these override anything below that seems to disagree)

1. **No schema change.** `type`, `method`, `entrySource`, `amountPaise`, `tag` and `occurredAt` already exist.
   This task adds one `@Query` and no migration. If something seems to need a column, stop and ask.
2. **One DAO query narrows the list in SQLite.** `observeLog` takes nullable scalars and two non-null lists,
   each list with an "off" flag. Room cannot bind a nullable `List`, and an empty one expands to
   `IN ()`, so the flag decides. Room `@Query` cannot take a data class, so this one method has 11
   parameters. **That is a stated exception to RULEBOOK section 4's 1-3 parameter rule.** Every caller goes
   through one pure `LogQuery` and one private unpacking function in the ViewModel.
3. **The quick chips combine with the sheet as AND.** The sheet narrows in SQL. The chip (`filterRows`,
   unchanged) narrows that result in Kotlin. Example: sheet type Spent plus the Received chip gives an
   empty list and "No transactions match these filters."
4. **Search keeps its rule and joins the query.** A non-blank search drops a *month* window (the user is
   hunting one row across all months, as today) but keeps a *custom* range, which the user picked on
   purpose. The type, tag, amount and method filters always apply alongside search.
5. **The date segment and the month arrows are one piece of state.** The ViewModel holds
   `window = LogWindow(month, customRange)`.
   - Apply with **This month** sets `month = YearMonth.from(today)` and clears `customRange`.
   - **Last month** sets `month` to the month before and clears `customRange`.
   - **Custom** sets `customRange` and leaves `month` alone.
   - While `customRange != null`, the header shows the range label instead of the month and **hides the
     arrows** (hidden, not stubbed). The way out is the sheet: pick This or Last month, or Reset and then Apply.
   - Opening the sheet while viewing a month that is neither this one nor last highlights **no** date
     segment. Applying without picking one leaves the month as it is.
6. **Totals follow the date window only.** The spending card and the Untagged count keep their own source,
   `observeBetween(windowBounds(window))`, and are never derived from the filtered list. Type, tag, amount
   and method never change the card.
   - Under a custom range the card covers that range and is titled `Spent 1 Dec – 5 Dec 2026`.
   - Under a custom range the Untagged count is null (it is "current month only").
   - Under a custom range phase 6's balances row is hidden, because it is per month.
   - Phase 3's rule that the big number follows the Cash/Bank chip is untouched.
   - Day headers already sum the visible rows (`daySpendPaise(group.rows)`), so they do follow the filters.
     That is accepted: a day header describes the rows under it.

   Why: "Spent in December" stays true whatever is picked. A Received filter would otherwise show "Spent ₹0".
   Per-tag totals are phase 4's job.
7. **Amount min/max compares `amountPaise`**, the full amount the row shows, not `yourSharePaise`. Both
   ends are inclusive. Blank means no bound. `0` as a minimum means no bound and is stored as null, so it
   never counts as "a filter is on".
8. **Paid via matches what the Transaction screen shows.** A transfer has no method. A cash-entry row is
   "Cash" even when `method` is null. Anything else uses `method`. In SQL:
   `CASE WHEN type = 'TRANSFER' THEN NULL WHEN entrySource = 'CASH' THEN 'Cash' ELSE method END IN (:methods)`.
   A row with a null method (model-read) drops out as soon as any method is picked.
9. **Untagged in the sheet means the same as the Untagged chip**: `tag IS NULL AND type != 'TRANSFER'`.
   Picking tags plus Untagged gives the union (rows with a picked tag, or untagged rows).
10. **The categories are `AppConfig.TAGS` plus "Untagged" last.** "Bills" in the markup is placeholder text,
    as task 11 ruled. All four payment methods are always shown, because "Cash" also matches SMS rows the
    user labelled Cash.
11. **Draft, then Apply.** The sheet edits a local `FilterForm`.
    - **X**, a swipe-down and the back gesture all discard the draft.
    - **Reset** resets the draft only: This month, All, nothing picked, amounts blank.
    - **Apply** validates. On a problem it shows one error line above the button and stays open. On success
      it commits and closes.
12. **Strict date parsing.** The pattern is `AppConfig.EDIT_DATE_PATTERN` (`d MMM uuuu`), case-insensitive,
    `Locale.ENGLISH`, `ResolverStyle.STRICT`. It must be `uuuu`, not `yyyy`: under STRICT, `yyyy` is
    year-of-era and never resolves. "31 Feb 2026" is refused, not moved.
13. **Applying filters clears the selection**, the same way `setFilter` does, so hidden rows can never be
    bulk-tagged.
14. **No new colour.** The scrim is `onSurface.copy(alpha = AppConfig.SHEET_SCRIM_ALPHA)` (the markup's
    `rgba(38,48,34,.45)` is the text colour at 45%). Everything else is an existing role.
15. **New files live in `feature/transactions/`.** A subfolder would break the 2-level nesting rule.

## Goal

Unhide the filter button next to search. It opens a bottom sheet that narrows the Log by date window,
type, tags (including Untagged), amount range and payment method. The narrowing runs in SQLite through one
query, combines with the quick chips and with search, and never changes what the spending card reports
beyond the date window.

## In scope

- Pure model: `LogQuery.kt` (applied state, window bounds, query building, range label) and `FilterForm.kt`
  (sheet text and validation).
- `TransactionDao.observeLog` and its fake.
- ViewModel: the window state, sheet filters, `applyFilters`, and the list read through `observeLog`.
- Sheet composables, three icons, one `AppConfig` alpha.
- The search row with the filter button, the header range label, and the spending card title.
- Unit tests for the pure functions and the ViewModel.

## Out of scope (do not build)

- Any migration or new column (decision 1).
- A count badge on the filter button. The design shows none; see open question 1 for the filled state.
- A result total ("12 entries · ₹4,300") under filters. Not designed; phase 4 owns per-tag totals.
- Date pickers. Text fields as designed (open question 3).
- Saving filters across app restarts. They live in the ViewModel and reset with it.
- Changing `LogFilter`, `filterRows`, `QuickFilterChips`, `MonthSummary`, `PillChip` or any phase 2-6 screen
  other than the files listed below.
- Balances, recurring, chat and the tag summary.
- UI tests, instrumented tests, and a Room runtime test of the SQL (RULEBOOK section 8).

## Work units

| Unit | What | Depends on |
|---|---|---|
| 1 | Pure model (`LogQuery.kt`, `FilterForm.kt`), `observeLog` + fake, tests | phases 2-6 merged |
| 2 | ViewModel: window, sheet filters, `applyFilters`, list via `observeLog`, tests | 1 |
| 3 | Sheet composables, icons, scrim alpha (built, not yet reachable) | 2 |
| 4 | Wiring: search row + filter button, header label, card title, sheet host | 3 |

Sequential, one unit at a time in the main checkout. Every unit leaves `gradlew.bat assembleDebug` and
`gradlew.bat test` green. Touch only the files the unit lists.

---

## Unit 1 - Pure model and the query

### Files
```
main  feature/transactions/LogQuery.kt        NEW   DayRange, LogWindow, SheetFilters, LogQuery, bounds, build, label
main  feature/transactions/FilterForm.kt      NEW   DateChoice, TypeChoice, FilterForm, AppliedFilters, seed + validate
main  feature/transactions/TransactionDao.kt  EDIT  observeLog
test  pipeline/PipelineFakes.kt               EDIT  FakeTransactionDao.observeLog
test  feature/transactions/LogQueryTest.kt    NEW
test  feature/transactions/FilterFormTest.kt  NEW
```

### LogQuery.kt (no Compose or Android imports)
```kotlin
package com.aryan.expensetracker.feature.transactions

import com.aryan.expensetracker.core.config.AppConfig
import com.aryan.expensetracker.core.db.entity.TransactionEntity
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

// the character the search query's own wildcards are escaped with, matching the DAO's ESCAPE clause
private const val LIKE_ESCAPE = "\\"
private const val RANGE_SEPARATOR = " – "
private val DAY_MONTH_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH)
private val DAY_MONTH_YEAR_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH)

// both ends inclusive, in the phone's calendar
data class DayRange(val from: LocalDate, val to: LocalDate)

// what the Log browses: a calendar month, or a custom range that overrides it
data class LogWindow(val month: YearMonth, val customRange: DayRange?)

// the sheet's narrowing besides the date; empty sets and nulls mean "no constraint"
data class SheetFilters(
    val type: String?,
    val tags: Set<String>,
    val includeUntagged: Boolean,
    val minPaise: Long?,
    val maxPaise: Long?,
    val methods: Set<String>,
)

val NO_SHEET_FILTERS = SheetFilters(null, emptySet(), false, null, null, emptySet())

data class WindowBounds(val fromMillis: Long, val toMillis: Long)

data class LogQueryInput(val window: LogWindow, val searchText: String, val filters: SheetFilters)

// exactly what observeLog binds, built in one pure place so the view model only unpacks it
data class LogQuery(
    val fromMillis: Long?,
    val toMillis: Long?,
    val search: String?,
    val type: String?,
    val tags: List<String>,
    val isTagFilterOff: Boolean,
    val includeUntagged: Boolean,
    val minPaise: Long?,
    val maxPaise: Long?,
    val methods: List<String>,
    val isMethodFilterOff: Boolean,
)

// half-open like observeBetween: from the first instant of the first day to the first instant after the last
fun windowBounds(window: LogWindow, zone: ZoneId): WindowBounds {
    val range = window.customRange
    if (range != null) {
        return WindowBounds(startOfDayMillis(range.from, zone), startOfDayMillis(range.to.plusDays(1), zone))
    }
    return WindowBounds(
        startOfDayMillis(window.month.atDay(1), zone),
        startOfDayMillis(window.month.plusMonths(1).atDay(1), zone),
    )
}

// a search drops a month window to hunt across all months, but a custom range was picked on purpose and stays
fun buildLogQuery(input: LogQueryInput, zone: ZoneId): LogQuery {
    val search = input.searchText.trim().ifEmpty { null }
    val keepsWindow = search == null || input.window.customRange != null
    val bounds = if (keepsWindow) windowBounds(input.window, zone) else null
    val filters = input.filters
    return LogQuery(
        fromMillis = bounds?.fromMillis,
        toMillis = bounds?.toMillis,
        search = search?.let { escapeForLike(it) },
        type = filters.type,
        tags = filters.tags.sorted(),
        isTagFilterOff = filters.tags.isEmpty() && !filters.includeUntagged,
        includeUntagged = filters.includeUntagged,
        minPaise = filters.minPaise,
        maxPaise = filters.maxPaise,
        methods = filters.methods.sorted(),
        isMethodFilterOff = filters.methods.isEmpty(),
    )
}

// LIKE reads % and _ as wildcards, so a typed one is escaped and matched as the character it is
fun escapeForLike(text: String): String = text
    .replace(LIKE_ESCAPE, LIKE_ESCAPE + LIKE_ESCAPE)
    .replace("%", LIKE_ESCAPE + "%")
    .replace("_", LIKE_ESCAPE + "_")

// the method a row is filtered by, the same rule as observeLog's CASE and the transaction screen's Paid via
fun paidViaOf(row: TransactionEntity): String? {
    if (row.type == AppConfig.TYPE_TRANSFER) return null
    if (row.entrySource == AppConfig.ENTRY_CASH) return AppConfig.METHOD_CASH
    return row.method
}

// "5 Dec 2026", "1 Dec – 5 Dec 2026", "28 Dec 2025 – 3 Jan 2026"
fun formatRangeLabel(range: DayRange): String {
    val to = range.to.format(DAY_MONTH_YEAR_FORMATTER)
    if (range.from == range.to) return to
    val fromFormatter = if (range.from.year == range.to.year) DAY_MONTH_FORMATTER else DAY_MONTH_YEAR_FORMATTER
    return "${range.from.format(fromFormatter)}$RANGE_SEPARATOR$to"
}

// lights the filter button: a custom range or any narrowing; This/Last month is just browsing
fun hasSheetFilters(filters: SheetFilters, window: LogWindow): Boolean =
    window.customRange != null || filters != NO_SHEET_FILTERS

private fun startOfDayMillis(date: LocalDate, zone: ZoneId): Long =
    date.atStartOfDay(zone).toInstant().toEpochMilli()
```
`escapeForLike` moves here from the ViewModel, where it was private. Unit 2 deletes the ViewModel copy.
`paidViaOf` is used by the fake and the tests. It writes down in Kotlin the rule the SQL `CASE` uses.

### FilterForm.kt (no Compose or Android imports)
```kotlin
package com.aryan.expensetracker.feature.transactions

import com.aryan.expensetracker.core.config.AppConfig
import com.aryan.expensetracker.core.money.parseAmountToPaise
import com.aryan.expensetracker.core.result.AppResult
import java.math.BigDecimal
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeFormatterBuilder
import java.time.format.DateTimeParseException
import java.time.format.ResolverStyle
import java.util.Locale

// case-insensitive so "1 dec 2026" is accepted; strict so 31 Feb is refused instead of becoming 28 Feb
private val FILTER_DATE_FORMATTER: DateTimeFormatter = DateTimeFormatterBuilder()
    .parseCaseInsensitive().appendPattern(AppConfig.EDIT_DATE_PATTERN).toFormatter(Locale.ENGLISH)
    .withResolverStyle(ResolverStyle.STRICT)

const val UNTAGGED_CHOICE: String = "Untagged"

enum class DateChoice(val label: String) { THIS_MONTH("This month"), LAST_MONTH("Last month"), CUSTOM("Custom") }

enum class TypeChoice(val label: String, val type: String?) {
    ALL("All", null),
    SPENT("Spent", AppConfig.TYPE_SPENT),
    RECEIVED("Received", AppConfig.TYPE_RECEIVED),
}

// everything the sheet holds as text until Apply; date null = keep the month being viewed
data class FilterForm(
    val date: DateChoice?,
    val fromText: String,
    val toText: String,
    val type: TypeChoice,
    val tags: Set<String>,
    val includeUntagged: Boolean,
    val minText: String,
    val maxText: String,
    val methods: Set<String>,
)

// what Apply hands the view model; month null = leave the month alone, customRange set = it overrides
data class AppliedFilters(val month: YearMonth?, val customRange: DayRange?, val filters: SheetFilters)

// seeds the sheet from what is applied now; Custom is prefilled with the viewed month so far
fun formFromState(window: LogWindow, filters: SheetFilters, today: LocalDate): FilterForm {
    val range = window.customRange ?: prefillRange(window.month, today)
    return FilterForm(
        date = dateChoiceOf(window, today),
        fromText = range.from.format(FILTER_DATE_FORMATTER),
        toText = range.to.format(FILTER_DATE_FORMATTER),
        type = TypeChoice.entries.firstOrNull { it.type == filters.type } ?: TypeChoice.ALL,
        tags = filters.tags,
        includeUntagged = filters.includeUntagged,
        minText = filters.minPaise?.let { boundTextOf(it) }.orEmpty(),
        maxText = filters.maxPaise?.let { boundTextOf(it) }.orEmpty(),
        methods = filters.methods,
    )
}

// what Reset puts in the draft: this month, everything else off
fun defaultFilterForm(today: LocalDate): FilterForm =
    formFromState(LogWindow(YearMonth.from(today), null), NO_SHEET_FILTERS, today)

// Step 1: amounts, Step 2: date, Step 3: assemble; the first problem found is returned
fun applyFilterForm(form: FilterForm, today: LocalDate): AppResult<AppliedFilters> {
    val minResult = parseBound(form.minText)
    if (minResult is AppResult.Failure) return minResult
    val maxResult = parseBound(form.maxText)
    if (maxResult is AppResult.Failure) return maxResult
    val minPaise = (minResult as AppResult.Success).data
    val maxPaise = (maxResult as AppResult.Success).data
    if (minPaise != null && maxPaise != null && minPaise > maxPaise) {
        return AppResult.Failure("Min cannot be more than Max.")
    }
    val filters = SheetFilters(form.type.type, form.tags, form.includeUntagged, minPaise, maxPaise, form.methods)
    val thisMonth = YearMonth.from(today)
    if (form.date == null) return AppResult.Success(AppliedFilters(null, null, filters))
    if (form.date == DateChoice.THIS_MONTH) return AppResult.Success(AppliedFilters(thisMonth, null, filters))
    if (form.date == DateChoice.LAST_MONTH) {
        return AppResult.Success(AppliedFilters(thisMonth.minusMonths(1), null, filters))
    }
    val rangeResult = parseRange(form.fromText, form.toText)
    if (rangeResult is AppResult.Failure) return rangeResult
    return AppResult.Success(AppliedFilters(null, (rangeResult as AppResult.Success).data, filters))
}

private fun dateChoiceOf(window: LogWindow, today: LocalDate): DateChoice? {
    if (window.customRange != null) return DateChoice.CUSTOM
    val thisMonth = YearMonth.from(today)
    if (window.month == thisMonth) return DateChoice.THIS_MONTH
    if (window.month == thisMonth.minusMonths(1)) return DateChoice.LAST_MONTH
    return null
}

// the 1st of the viewed month up to today, or to its last day for a past month
private fun prefillRange(month: YearMonth, today: LocalDate): DayRange {
    val lastDay = month.atEndOfMonth()
    return DayRange(month.atDay(1), if (today.isBefore(lastDay)) today else lastDay)
}

// blank = no bound; 0 = no bound too, so a typed "0" never lights the filter button
private fun parseBound(text: String): AppResult<Long?> {
    if (text.isBlank()) return AppResult.Success(null)
    val paise = parseAmountToPaise(text)
    if (paise == null || paise < 0L) return AppResult.Failure("Enter amounts like 500 or 99.50.")
    if (paise == 0L) return AppResult.Success(null)
    return AppResult.Success(paise)
}

private fun parseRange(fromText: String, toText: String): AppResult<DayRange> {
    if (fromText.isBlank() || toText.isBlank()) return AppResult.Failure("Enter both dates.")
    val from = parseFilterDate(fromText) ?: return AppResult.Failure("Use dates like 1 Dec 2026.")
    val to = parseFilterDate(toText) ?: return AppResult.Failure("Use dates like 1 Dec 2026.")
    if (from.isAfter(to)) return AppResult.Failure("From must be on or before To.")
    return AppResult.Success(DayRange(from, to))
}

private fun parseFilterDate(text: String): LocalDate? =
    try {
        LocalDate.parse(text.trim(), FILTER_DATE_FORMATTER)
    } catch (error: DateTimeParseException) {
        null
    }

// "500" or "99.5": plain digits for the field, no symbol or grouping; BigDecimal so money never meets a Double
private fun boundTextOf(paise: Long): String =
    BigDecimal(paise).movePointLeft(AppConfig.MONEY_DECIMAL_PLACES).stripTrailingZeros().toPlainString()
```
`boundTextOf` copies task 11's private `amountTextOf` (two lines) on purpose, so `EditForm.kt` is not touched.
`parseAmountToPaise` (Money.kt) is still the only parser.

### TransactionDao.kt (add; nothing else changes in this unit)
```kotlin
    // the Log list: every sheet filter in one sqlite query; a null scalar or an "off" flag means no constraint
    @Query(
        "SELECT * FROM transactions WHERE " +
            "(:fromMillis IS NULL OR occurredAt >= :fromMillis) " +
            "AND (:toMillis IS NULL OR occurredAt < :toMillis) " +
            "AND (:search IS NULL OR payeeRaw LIKE '%' || :search || '%' ESCAPE '\\' " +
            "OR description LIKE '%' || :search || '%' ESCAPE '\\') " +
            "AND (:type IS NULL OR type = :type) " +
            "AND (:isTagFilterOff = 1 OR tag IN (:tags) " +
            "OR (:includeUntagged = 1 AND tag IS NULL AND type != 'TRANSFER')) " +
            "AND (:minPaise IS NULL OR amountPaise >= :minPaise) " +
            "AND (:maxPaise IS NULL OR amountPaise <= :maxPaise) " +
            "AND (:isMethodFilterOff = 1 OR (CASE WHEN type = 'TRANSFER' THEN NULL " +
            "WHEN entrySource = 'CASH' THEN 'Cash' ELSE method END) IN (:methods)) " +
            "ORDER BY occurredAt DESC"
    )
    fun observeLog(
        fromMillis: Long?,
        toMillis: Long?,
        search: String?,
        type: String?,
        tags: List<String>,
        isTagFilterOff: Boolean,
        includeUntagged: Boolean,
        minPaise: Long?,
        maxPaise: Long?,
        methods: List<String>,
        isMethodFilterOff: Boolean,
    ): Flow<List<TransactionEntity>>
```
The full SQL as SQLite sees it:
```sql
SELECT * FROM transactions WHERE
  (:fromMillis IS NULL OR occurredAt >= :fromMillis)
  AND (:toMillis IS NULL OR occurredAt < :toMillis)
  AND (:search IS NULL OR payeeRaw LIKE '%' || :search || '%' ESCAPE '\'
       OR description LIKE '%' || :search || '%' ESCAPE '\')
  AND (:type IS NULL OR type = :type)
  AND (:isTagFilterOff = 1 OR tag IN (:tags)
       OR (:includeUntagged = 1 AND tag IS NULL AND type != 'TRANSFER'))
  AND (:minPaise IS NULL OR amountPaise >= :minPaise)
  AND (:maxPaise IS NULL OR amountPaise <= :maxPaise)
  AND (:isMethodFilterOff = 1 OR (CASE WHEN type = 'TRANSFER' THEN NULL
       WHEN entrySource = 'CASH' THEN 'Cash' ELSE method END) IN (:methods))
ORDER BY occurredAt DESC
```
Notes:
- `AND` binds tighter than `OR`, so every clause is wrapped in its own parentheses. Keep them exactly as written.
- Room binds `Boolean` as 1/0. `'Cash'`, `'CASH'` and `'TRANSFER'` are SQL literals, like the existing
  `'TRANSFER'` in `findForAgent`. They are schema values, not tunables.
- `NULL IN (...)` is NULL, which is false in a `WHERE`. That is how transfers and null-method rows drop out.
- **What verifies this SQL:** Room's KSP processor checks the syntax and column names at `assembleDebug`.
  Nothing on the JVM runs it (RULEBOOK section 8 forbids instrumented tests). The fake below mirrors it
  clause by clause in Kotlin, so the ViewModel tests prove the *intended* semantics, not SQLite's. The
  phone check in unit 4 covers the rest.

### PipelineFakes.kt - FakeTransactionDao (add)
```kotlin
    // mirrors observeLog clause by clause; tests prove these semantics, the build proves the SQL compiles
    override fun observeLog(
        fromMillis: Long?,
        toMillis: Long?,
        search: String?,
        type: String?,
        tags: List<String>,
        isTagFilterOff: Boolean,
        includeUntagged: Boolean,
        minPaise: Long?,
        maxPaise: Long?,
        methods: List<String>,
        isMethodFilterOff: Boolean,
    ): Flow<List<TransactionEntity>> {
        val query = LogQuery(
            fromMillis, toMillis, search, type, tags, isTagFilterOff,
            includeUntagged, minPaise, maxPaise, methods, isMethodFilterOff,
        )
        return flowOf(rows.filter { keepsForLog(it, query) }.sortedByDescending { it.occurredAt })
    }

    // locals, not query.x, because a smart cast on another compilation's public property is refused
    private fun keepsForLog(row: TransactionEntity, query: LogQuery): Boolean {
        val from = query.fromMillis
        val to = query.toMillis
        val search = query.search
        val min = query.minPaise
        val max = query.maxPaise
        val method = paidViaOf(row)
        if (from != null && row.occurredAt < from) return false
        if (to != null && row.occurredAt >= to) return false
        if (search != null && !likeMatches(row, search)) return false
        if (query.type != null && row.type != query.type) return false
        if (!query.isTagFilterOff && !matchesTags(row, query)) return false
        if (min != null && row.amountPaise < min) return false
        if (max != null && row.amountPaise > max) return false
        if (!query.isMethodFilterOff && (method == null || !query.methods.contains(method))) return false
        return true
    }

    private fun matchesTags(row: TransactionEntity, query: LogQuery): Boolean {
        val tag = row.tag
        if (tag != null) return query.tags.contains(tag)
        return query.includeUntagged && row.type != AppConfig.TYPE_TRANSFER
    }
```
Imports: `com.aryan.expensetracker.feature.transactions.LogQuery`, `...feature.transactions.paidViaOf`.
`AppConfig` is already imported.

### Tests
Use `private val ZONE: ZoneId = ZoneId.of("Asia/Kolkata")` and a fixed `TODAY = LocalDate.of(2026, 12, 6)`.
Never `now()` in these two files.

`LogQueryTest`:
- `windowBounds` of month Dec 2026 is [start of 1 Dec, start of 1 Jan 2027) in ZONE. Custom 1-5 Dec is
  [start of 1 Dec, start of 6 Dec).
- `buildLogQuery` with month Dec, blank search and `NO_SHEET_FILTERS` gives the month bounds, a null
  search and a null type, empty lists, `isTagFilterOff == true`, `isMethodFilterOff == true`, and null min and max.
- Search `"  uber "` with a month window gives null from/to and search `"uber"`. The same search with custom
  1-5 Dec keeps the custom bounds.
- Search `"50%_off"` gives `"50\\%\\_off"` (Kotlin literal). `escapeForLike("a\\b")` gives `"a\\\\b"`.
- Only `includeUntagged = true` gives empty `tags` and `isTagFilterOff == false`. Tags `{"Travel","Food"}`
  give `["Food","Travel"]` (sorted).
- Methods `{"Cash"}` gives `["Cash"]` and `isMethodFilterOff == false`.
- `paidViaOf`:
  - SMS SPENT with method UPI gives `"UPI"`.
  - A CASH-source row with method null gives `"Cash"`.
  - A TRANSFER with method UPI gives null.
  - An SMS row with method null gives null.
- `formatRangeLabel`: 1-5 Dec 2026 gives `"1 Dec – 5 Dec 2026"`. 28 Dec 2025 to 3 Jan 2026 gives
  `"28 Dec 2025 – 3 Jan 2026"`. 5 Dec to 5 Dec gives `"5 Dec 2026"`.
- `hasSheetFilters`: `NO_SHEET_FILTERS` with no range gives false. With a range gives true. Untagged only
  gives true. `minPaise = 100` gives true.

`FilterFormTest`:
- `formFromState`:
  - Window Dec 2026 with no range gives `THIS_MONTH`, from `"1 Dec 2026"`, to `"6 Dec 2026"`.
  - Nov 2026 gives `LAST_MONTH`, to `"30 Nov 2026"`.
  - Sep 2026 gives a null date.
  - Custom 2-4 Dec gives `CUSTOM`, `"2 Dec 2026"` and `"4 Dec 2026"`.
  - Filters with min 50_000 paise give `minText == "500"`. Max 9_950 gives `"99.5"`.
  - Type RECEIVED gives `TypeChoice.RECEIVED`.
- `defaultFilterForm(TODAY)` has date `THIS_MONTH`, type `ALL`, empty sets, blank amounts and
  `includeUntagged == false`.
- `applyFilterForm`:
  - `THIS_MONTH` gives month Dec 2026 and a null range. `LAST_MONTH` gives Nov 2026. With `TODAY` on
    15 Jan 2027, `LAST_MONTH` gives Dec 2026. A null date gives a null month and a null range.
  - `CUSTOM` with `"1 dec 2026"` / `"5 DEC 2026"` gives range 1-5 Dec and a null month.
  - `"31 Feb 2026"` fails with `"Use dates like 1 Dec 2026."`. `"2026-12-01"` fails the same way.
  - A blank To fails with `"Enter both dates."`. From 5 Dec, To 1 Dec fails with `"From must be on or before To."`.
  - Min `"500"`, max `"100"` fails with `"Min cannot be more than Max."`. Min `"500"`, max `"500"` succeeds.
  - Min `"abc"` and min `"-5"` each fail with `"Enter amounts like 500 or 99.50."`. Min `"0"` gives
    `minPaise == null`. Max `"1,299.50"` gives `129_950`.
  - Amounts are checked before dates: a bad min plus a bad date reports the amount error.
  - Type, tags, `includeUntagged` and methods pass through unchanged.

### Done when
- [ ] `observeLog` compiles under KSP (the build is the SQL check)
- [ ] `LogQuery.kt` and `FilterForm.kt` import nothing from `androidx` or `android`
- [ ] No `now()` call in `LogQuery.kt`, `FilterForm.kt` or their tests
- [ ] Build and tests green

---

## Unit 2 - ViewModel

### Files
```
main  feature/transactions/TransactionsViewModel.kt   EDIT  window, sheet filters, applyFilters, list via observeLog
main  feature/transactions/TransactionDao.kt          EDIT  delete observeSearch only if it has no other caller
test  pipeline/PipelineFakes.kt                       EDIT  delete the fake observeSearch with it
test  feature/transactions/TransactionsViewModelTest.kt  EDIT  add the cases below
```
Budget: about 25 net lines added to the ViewModel. It drops `escapeForLike` (−6). RULEBOOK allows 300 lines when
a split reads worse; do not split the ViewModel.

### TransactionsViewModel.kt
New state, next to `monthState`:
```kotlin
    private val customRangeState = MutableStateFlow<DayRange?>(null)

    // the month or the custom range the Log covers; the card, the count and the list all read this
    val window: StateFlow<LogWindow> = combine(monthState, customRangeState) { month, range -> LogWindow(month, range) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, LogWindow(YearMonth.now(), null))

    private val sheetFiltersState = MutableStateFlow(NO_SHEET_FILTERS)
    val sheetFilters: StateFlow<SheetFilters> = sheetFiltersState.asStateFlow()
```
Declare `window` and `sheetFiltersState` **above** `monthRows` and `rows`. Kotlin initialises properties
top to bottom, and `stateIn(Eagerly)` reads them at once.

`monthRows` (keep the name; it now covers the window) reads `window`:
```kotlin
    // the card and the untagged count read the whole window, never the filtered list (decision 6)
    private val monthRows: StateFlow<List<TransactionEntity>> = window
        .flatMapLatest { shownWindow ->
            val bounds = windowBounds(shownWindow, ZoneId.systemDefault())
            transactionDao.observeBetween(bounds.fromMillis, bounds.toMillis)
        }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
```
`rows` becomes one query:
```kotlin
    // window, search and sheet go to sqlite as one query; a search still ignores a month window (decision 4)
    val rows: StateFlow<List<TransactionEntity>> = combine(window, queryState, sheetFiltersState) { shownWindow, text, filters ->
        buildLogQuery(LogQueryInput(shownWindow, text, filters), ZoneId.systemDefault())
    }
        .flatMapLatest { query -> observeLog(query) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
```
`visibleRows` is unchanged (chip on top of `rows`, decision 3).

`untaggedCount`:
```kotlin
    val untaggedCount: StateFlow<Int?> = combine(window, monthRows) { shownWindow, shownMonthRows ->
        if (shownWindow.customRange != null) null
        else countUntaggedThisMonth(shownMonthRows, shownWindow.month, YearMonth.now())
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)
```
`summary`: replace the `monthState` input with `window`, and set `month = shownWindow.month`. Nothing else in
it changes (see the assumptions table if phase 3 reshaped it).

New function, placed after `setFilter`:
```kotlin
    // Apply moves the window and swaps the narrowing in one step; like a chip, it clears the selection
    fun applyFilters(applied: AppliedFilters) {
        val month = applied.month
        if (month != null) monthState.value = month
        customRangeState.value = applied.customRange
        sheetFiltersState.value = applied.filters
        selectedIdsState.value = emptySet()
    }
```
The one unpacking site, at the bottom of the class in place of `escapeForLike`:
```kotlin
    // Room cannot take a data class, so the query is spread into observeLog's parameters here and only here
    private fun observeLog(query: LogQuery): Flow<List<TransactionEntity>> = transactionDao.observeLog(
        query.fromMillis, query.toMillis, query.search, query.type,
        query.tags, query.isTagFilterOff, query.includeUntagged,
        query.minPaise, query.maxPaise, query.methods, query.isMethodFilterOff,
    )
```
- Delete the private `escapeForLike` and `LIKE_ESCAPE` (they live in `LogQuery.kt` now).
- `changeMonth` is unchanged. The arrows are hidden while a custom range is on (unit 4), so it never meets one.
- Imports to add: `java.time.ZoneId`, `kotlinx.coroutines.flow.Flow`.
- Remove `monthStartMillis` if nothing else in the file uses it.

### Tests (TransactionsViewModelTest, add)
The fake reads `rows` each time `observeLog` is called, and the ViewModel calls it again on every change.
So add rows **before** building the ViewModel, then `applyFilters` and `advanceUntilIdle()`. Date rows
relative to the clock: `val now = System.currentTimeMillis()` for this month. Use
`YearMonth.now().minusMonths(1).atDay(n).atTime(12, 0).atZone(ZoneId.systemDefault())` for last month
(noon avoids day-edge flakes). Shorthand used below: `filters(...)` means `NO_SHEET_FILTERS.copy(...)`, and
`apply(f)` means `viewModel.applyFilters(AppliedFilters(null, null, f))`.

1. **Type narrows the list, not the card.** Rows: a SPENT 45_000 and a RECEIVED 60_000, both now. After
   `apply(filters(type = TYPE_RECEIVED))`, `visibleRows` is `[credit]` and `summary.spentPaise == 45_000`.
2. **Tags plus Untagged is a union, and transfers are never untagged.** Rows (all now):
   - A: tag Food
   - B: tag Travel
   - C: untagged SPENT
   - D: untagged TRANSFER

   After `apply(filters(tags = setOf("Food"), includeUntagged = true))`, `visibleRows` ids are `{A, C}`.
3. **Amount bounds are inclusive and use the full amount.** Rows of 39_999, 40_000 and 50_000, plus one of
   90_000 with `yourSharePaise = 45_000`. After `apply(filters(minPaise = 40_000, maxPaise = 50_000))`, only
   the 40_000 and 50_000 rows show. The share does not pull the 90_000 row in.
4. **Paid via Cash.** Rows:
   - `entrySource = CASH`, method null
   - SMS with method Cash
   - SMS with method UPI
   - SMS with method null
   - TRANSFER with method Cash

   After `apply(filters(methods = setOf(METHOD_CASH)))`, only the first two show.
5. **Custom range moves the card and drops the count.** Last-month rows on day 3 (SPENT 1_000, untagged)
   and day 20 (SPENT 2_000). Apply `AppliedFilters(null, DayRange(day1, day5), NO_SHEET_FILTERS)` (dates of
   last month). Then:
   - `visibleRows` is `[day 3 row]`
   - `summary.spentPaise == 1_000`
   - `untaggedCount.value == null`
   - `window.value.customRange` is that range
6. **Last month moves the month and clears a range.** After case 5's apply, apply
   `AppliedFilters(YearMonth.now().minusMonths(1), null, NO_SHEET_FILTERS)`. Then `window.value.customRange`
   is null and `summary.spentPaise == 3_000`.
7. **Search drops a month window but keeps the sheet.** Rows: UBER SPENT 90 days ago, UBER RECEIVED 90 days
   ago, SWIGGY SPENT now. `setQuery("uber")` then `apply(filters(type = TYPE_SPENT))` gives only the old
   UBER SPENT row.
8. **Search keeps a custom range.** Same rows as case 7. Apply a custom range covering only today, then
   `setQuery("uber")`: `visibleRows` is empty.
9. **Chip AND sheet.** Rows now: untagged SPENT, tagged SPENT, untagged RECEIVED. After
   `apply(filters(type = TYPE_SPENT))` and `setFilter(LogFilter.UNTAGGED)`, only the untagged SPENT row shows.
10. **Apply clears the selection.** `startSelection(1)`, then `apply(NO_SHEET_FILTERS)`, then `selectedIds`
    is empty.

The existing tests stay green unchanged: the received chip, the month total and the untagged count.

### Done when
- [ ] `grep -n "observeSearch\|escapeForLike" app/src/main/java/com/aryan/expensetracker/feature/transactions/TransactionsViewModel.kt` finds nothing
- [ ] The card (`summary`) and `untaggedCount` read `monthRows`, never `rows` or `visibleRows`
- [ ] With no sheet filters and no search, the list shows exactly what it showed before (the existing tests prove it)
- [ ] Build and tests green

---

## Unit 3 - Sheet composables (built, not yet reachable)

### Files
```
main  core/config/AppConfig.kt                 EDIT  SHEET_SCRIM_ALPHA
main  core/ui/theme/LineIcons.kt               EDIT  Close, Check, Sliders
main  feature/transactions/FilterFields.kt     NEW   FilterSectionTitle, FilterSegments, FilterCheckPills, FilterTextField
main  feature/transactions/FiltersSheet.kt     NEW   the sheet: header, sections, error line, Apply
```
Every colour comes from `MaterialTheme.colorScheme`. Every text style comes from `MaterialTheme.typography`,
with `.copy(fontWeight = ...)` or `.copy(fontSize = ...)` inline where the markup says so (task 10's rule).
Design px map 1:1 to dp/sp.

### AppConfig.kt (add)
```kotlin
    // the filters sheet dims the log with the text colour at this alpha, as the design's rgba(38,48,34,.45)
    const val SHEET_SCRIM_ALPHA: Float = 0.45f
```

### LineIcons.kt (add; paths from Filters.dc.html and Main.dc.html; circles as arcs, like `Search`)
```kotlin
    val Close: ImageVector = strokeIcon("Close", "M6 6l12 12M18 6L6 18", 2f)
    val Check: ImageVector = strokeIcon("Check", "M5 12.5l4.5 4.5L19 7.5", 2.4f)
    val Sliders: ImageVector = strokeIcon(
        "Sliders",
        "M4 7h10M18 7h2M4 17h4M12 17h8M18 7a2 2 0 1 1-4 0a2 2 0 1 1 4 0M12 17a2 2 0 1 1-4 0a2 2 0 1 1 4 0",
        1.8f,
    )
```
If another phase already added an icon with the same path under another name, reuse it and do not add a duplicate.

### FilterFields.kt
```kotlin
// a 14/600 heading over each section
@Composable
fun FilterSectionTitle(text: String)

// opening the sheet on an older month highlights no date segment (decision 5)
const val NO_SEGMENT_PICKED: Int = -1

// a soft track with the picked option lifted onto white; NO_SEGMENT_PICKED leaves every option unlifted
@Composable
fun FilterSegments(labels: List<String>, selectedIndex: Int, onPick: (Int) -> Unit)

// a wrapping row of toggle pills with a check on each picked one; multi-select, unlike PillChip
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FilterCheckPills(options: List<String>, picked: Set<String>, onToggle: (String) -> Unit)

data class FieldSpec(val label: String, val placeholder: String, val keyboardType: KeyboardType)

// a 12 secondary label over a 48dp outlined box, as the markup's From / To / Min / Max
@Composable
fun FilterTextField(spec: FieldSpec, value: String, onChange: (String) -> Unit)
```
Numbers from the markup:
- **FilterSectionTitle**: `bodyMedium.copy(fontWeight = FontWeight.SemiBold)` (14/600), onSurface.
- **FilterSegments**: a Row `fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(primaryContainer).padding(4.dp)`
  with `spacedBy(4.dp)`. Each option is a Box `weight(1f).heightIn(min = 40.dp)`, `RoundedCornerShape(10.dp)`,
  centred, with `selectable(selected, role = Role.Tab) { onPick(index) }`.
  - Selected: `shadow(1.dp, shape)`, surface fill, `labelLarge.copy(fontWeight = FontWeight.SemiBold)`, onSurface.
  - Unselected: no fill, `labelLarge` (14/500) in primary.

  This repeats task 11's `TypeSegments` look on purpose. Do not refactor `TypeSegments`; that would touch a
  phase 2 file for no behaviour change.
- **FilterCheckPills**: a `FlowRow` with `spacedBy(8.dp)` both ways. Each pill is a private `FilterCheckPill` Row:
  - `heightIn(min = 44.dp)`, `clip(CircleShape)`, padding horizontal 14, `spacedBy(6.dp)`, centred vertically.
  - `toggleable(value = isPicked, role = Role.Checkbox) { onToggle(option) }`.
  - Picked: primary fill, primary 1dp border, `LineIcons.Check` at 16dp tinted onPrimary, then the label in onPrimary.
  - Not picked: surface fill, 1dp `outline` border, no icon, label in primary.
  - Label `labelLarge` (14/500), `maxLines = 1`.

  `PillChip` is not reused: it is single-select, 40dp tall and has no check. Do not change its signature.
- **FilterTextField**: a Column with `spacedBy(6.dp)`. The label is `labelSmall` (12) in onSurfaceVariant.
  The field is a `BasicTextField` built like `SearchField`:
  - Box: `fillMaxWidth().height(48.dp)`, `RoundedCornerShape(12.dp)`, 1dp `outline` border, surface fill,
    padding horizontal 14, content centred vertically.
  - Text and cursor: `bodyLarge` onSurface, cursor `SolidColor(primary)`, `singleLine = true`,
    `KeyboardOptions(keyboardType = spec.keyboardType)`.
  - Placeholder: shown while the value is empty, `bodyLarge` in onSurfaceVariant.

### FiltersSheet.kt
```kotlin
// the filters sheet over the log: edits a draft, Reset clears the draft, Apply validates then commits
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FiltersSheet(initial: FilterForm, onApply: (AppliedFilters) -> Unit, onDismiss: () -> Unit) {
    var form by remember { mutableStateOf(initial) }
    var error by remember { mutableStateOf<String?>(null) }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = MaterialTheme.colorScheme.surface,
        scrimColor = MaterialTheme.colorScheme.onSurface.copy(alpha = AppConfig.SHEET_SCRIM_ALPHA),
        dragHandle = { SheetHandle() },
    ) {
        Column(modifier = Modifier.imePadding()) {
            SheetHeader(onClose = onDismiss, onReset = { form = defaultFilterForm(LocalDate.now()); error = null })
            FilterSections(form, Modifier.weight(1f, fill = false)) { changed -> form = changed; error = null }
            ApplyBar(error) {
                when (val result = applyFilterForm(form, LocalDate.now())) {
                    is AppResult.Failure -> error = result.reason
                    is AppResult.Success -> onApply(result.data)
                }
            }
        }
    }
}
```
Private pieces in the same file (markup line numbers in `Filters.dc.html`):
- **SheetHandle** (line 31): a Box with padding top 10 holding a `size(40.dp, 4.dp)` Box,
  `RoundedCornerShape(2.dp)`, filled with `outline`.
- **SheetHeader** (lines 34-40): a Row `fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 6.dp, bottom = 10.dp)`,
  centred vertically.
  - Left: a 44dp `CircleShape` clickable Box with `LineIcons.Close` at 20dp, tinted primary, content
    description "Close filters".
  - Middle: "Filters", `titleMedium` (17/600) onSurface, `weight(1f)`, `TextAlign.Center`.
  - Right: "Reset", a `heightIn(min = 44.dp)` clickable with padding horizontal 12,
    `bodyLarge.copy(fontWeight = FontWeight.Medium)` (15/500) in primary, `Role.Button`.
- **FilterSections** `(form: FilterForm, modifier: Modifier, onChange: (FilterForm) -> Unit)` (lines 42-118):
  a Column `modifier.verticalScroll(rememberScrollState()).padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 20.dp)`
  with `spacedBy(24.dp)`. Each section is a Column with `spacedBy(10.dp)`, a `FilterSectionTitle`, then:
  1. **Date**: `FilterSegments(DateChoice.entries.map { it.label }, form.date?.ordinal ?: NO_SEGMENT_PICKED)`; picking sets
     `form.copy(date = DateChoice.entries[index])`. While `form.date == CUSTOM`, a Row with `spacedBy(10.dp)`
     holds two `FilterTextField`s, each in `Box(Modifier.weight(1f))`:
     `FieldSpec("From", "1 Dec 2026", KeyboardType.Text)` and `FieldSpec("To", "5 Dec 2026", KeyboardType.Text)`.
  2. **Type**: `FilterSegments(TypeChoice.entries.map { it.label }, form.type.ordinal)`.
  3. **Category**: `FilterCheckPills(AppConfig.TAGS + UNTAGGED_CHOICE, picked)`. Here `picked` is `form.tags`,
     plus `UNTAGGED_CHOICE` when `form.includeUntagged`. Toggling `UNTAGGED_CHOICE` flips `includeUntagged`;
     toggling anything else adds it to or removes it from `form.tags`.
  4. **Amount**: the same two-field Row with `FieldSpec("Min (₹)", "0", KeyboardType.Decimal)` and
     `FieldSpec("Max (₹)", "Any", KeyboardType.Decimal)`.
  5. **Paid via**: `FilterCheckPills(AppConfig.PAYMENT_METHODS, form.methods)`.

  If this function passes 40 lines, split the Date section into a private `DateSection(form, onChange)`.
- **ApplyBar** `(error: String?, onApply: () -> Unit)` (lines 122-124):
  - A `HorizontalDivider(thickness = 1.dp, color = outlineVariant)`.
  - Then a Column with padding `start = 20.dp, end = 20.dp, top = 12.dp, bottom = 28.dp` and `spacedBy(8.dp)`.
  - When `error != null`: the error first, `bodyMedium` in `colorScheme.error`.
  - The button: a Box `fillMaxWidth().height(52.dp).clip(CircleShape).background(primary)`, clickable with
    `Role.Button`, holding "Apply filters" in `titleSmall.copy(fontSize = 16.sp)` (16/600), onPrimary.

Notes:
- `Modifier.weight(1f, fill = false)` on the scrolling sections keeps Apply pinned below them. The sheet's
  max height bounds the Column, so the sections scroll and Apply stays put.
- `imePadding()` lifts Apply and the amount fields above the keyboard. If the phone shows a double gap
  above the keyboard (the sheet already applying the IME inset), remove it. That is a phone check.
- Reading `LocalDate.now()` in the two lambdas is the only clock read. The pure functions take `today`.

### Done when
- [ ] No `Color(` and no named `Color.X` constant in the two new files: `grep -n "Color(0x\|Color\.[A-Z]" FilterFields.kt FiltersSheet.kt` finds nothing
- [ ] `PillChip.kt`, `EditFields.kt` (if present) and `TagSheet.kt` untouched
- [ ] Every new file is 20-200 lines
- [ ] Build and tests green

---

## Unit 4 - Wiring

### Files
```
main  feature/transactions/LogSearchRow.kt        NEW   search field + filter button row
main  feature/transactions/SearchField.kt         EDIT  takes a Modifier; outer padding moves to the row
main  feature/transactions/LogHeader.kt           EDIT  rangeLabel replaces the month line and hides the arrows
main  feature/transactions/SpendingCard.kt        EDIT  title follows rangeLabel; balances row hidden under a range
main  feature/transactions/TransactionsScreen.kt  EDIT  search row, labels, empty context, sheet host
```
Budget: about 25 net lines added to `TransactionsScreen.kt`.

### LogSearchRow.kt
```kotlin
data class SearchRowActions(val onQueryChange: (String) -> Unit, val onOpenFilters: () -> Unit)

// Main.dc.html lines 40-49: search takes the width, the 48dp filter button sits at its end
@Composable
fun LogSearchRow(query: String, isFiltered: Boolean, actions: SearchRowActions) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SearchField(query, actions.onQueryChange, Modifier.weight(1f))
        FilterButton(isFiltered, actions.onOpenFilters)
    }
}
```
A private `FilterButton(isFiltered: Boolean, onClick: () -> Unit)`:
- A Box `size(48.dp).clip(RoundedCornerShape(14.dp))`, clickable with `Role.Button`, holding
  `LineIcons.Sliders` at 20dp.
- Semantics: `contentDescription = "More filters"`, and `stateDescription = "Filters on"` when filtered.
- Off (the design): surface fill, 1dp `outline` border, icon tinted primary.
- On (open question 1): primary fill, primary border, icon tinted onPrimary. This is `PillChip`'s selected
  palette, so it adds no colour.

### SearchField.kt
- The signature becomes `fun SearchField(query: String, onQueryChange: (String) -> Unit, modifier: Modifier)`.
- The `BasicTextField` modifier becomes `modifier.semantics { contentDescription = "Search transactions" }`.
- Delete the `.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 16.dp)`; the row owns that now.
- The decoration box is unchanged. Its own `fillMaxWidth()` fills the weighted slot.

### LogHeader.kt
- The signature becomes `fun LogHeader(summary: MonthSummary, rangeLabel: String?, onMonthChange: (Int) -> Unit)`.
- The second title line shows `rangeLabel ?: formatMonth(summary.month)`.
- The arrow Row is drawn only when `rangeLabel == null`. The comment above it is
  `// a custom range has no previous or next, so its arrows are hidden, not disabled`.

### SpendingCard.kt
- The signature becomes `fun SpendingCard(summary: MonthSummary, rangeLabel: String?)`. If phase 3 already
  added a parameter, see the assumptions table.
- The title becomes
  `if (rangeLabel != null) "Spent $rangeLabel" else "Spent in ${formatMonthName(summary.month)}"`.
- The top comment becomes
  `// the window's spend at a glance: the month or a custom range, whatever chip, search or sheet filter is on`.
  If phase 3 made the number follow the Cash/Bank chip, keep its wording about that.
- Phase 6's balances row is wrapped in `if (rangeLabel == null)`, because it is per month.

### TransactionsScreen.kt
1. In `TransactionsScreen`: add `var isFilterSheetOpen by remember { mutableStateOf(false) }`. After the
   `BulkSheet` block, add `if (isFilterSheetOpen) FilterSheetHost(viewModel) { isFilterSheetOpen = false }`.
2. `LogContent` gets one callbacks object, so it stays at three parameters:
   ```kotlin
   private data class LogCallbacks(val onOpen: (TransactionEntity) -> Unit, val onOpenFilters: () -> Unit)
   ```
   The Scaffold body becomes
   `LogContent(viewModel, Modifier.padding(insets), LogCallbacks({ row -> onOpenTransaction(row.id) }, { isFilterSheetOpen = true }))`.
   Keep whatever the row-open lambda is today.
3. In `LogContent`:
   ```kotlin
   val window by viewModel.window.collectAsState()
   val sheetFilters by viewModel.sheetFilters.collectAsState()
   val rangeLabel = window.customRange?.let { formatRangeLabel(it) }
   val isFiltered = hasSheetFilters(sheetFilters, window)
   val emptyContext = EmptyContext(
       query,
       rangeLabel ?: formatMonthName(summary.month),
       isDatabaseEmpty,
       rows.isNotEmpty() || isFiltered,
   )
   ```
   - `LogHeader(summary, rangeLabel, viewModel::changeMonth)`.
   - `SearchField(...)` becomes `LogSearchRow(query, isFiltered, SearchRowActions(viewModel::setQuery, callbacks.onOpenFilters))`.
   - `LogListContent` gains `val rangeLabel: String?`, and `LogList` calls `SpendingCard(content.summary, content.rangeLabel)`.
   - `DayCardCallbacks` takes `callbacks.onOpen` where it took `onOpen`.

   `rows.isNotEmpty() || isFiltered` matters: once the sheet filters in SQL, an empty `rows` can mean
   "filtered out", and the message must say "No transactions match these filters."
4. The sheet host:
   ```kotlin
   // seeds the draft from what is applied now; a fresh draft each time the sheet opens
   @Composable
   private fun FilterSheetHost(viewModel: TransactionsViewModel, onClose: () -> Unit) {
       val window by viewModel.window.collectAsState()
       val sheetFilters by viewModel.sheetFilters.collectAsState()
       FiltersSheet(
           initial = formFromState(window, sheetFilters, LocalDate.now()),
           onApply = { applied ->
               viewModel.applyFilters(applied)
               onClose()
           },
           onDismiss = onClose,
       )
   }
   ```
   Import `java.time.LocalDate`.

### Done when
- [ ] The filter button shows next to search on the Log and opens the sheet. Hidden-not-stubbed holds: there
      is no control in the sheet that does nothing.
- [ ] `grep -rn "SearchField(" app/src/main` finds only `LogSearchRow.kt` and the definition
- [ ] `LogHeader` hides both arrows when `rangeLabel != null`
- [ ] Build and tests green
- [ ] Phone checks. The verifier lists these and does not claim them:
  - Type Received shows only credits, and the card still shows the month's spend.
  - Food plus Untagged shows both.
  - Custom 1-5 of this month retitles the card, hides the arrows and the Untagged count, and This month
    brings them back.
  - Min above Max shows the error and keeps the sheet open.
  - Reset, then X, changes nothing applied.
  - The keyboard does not cover Apply.
  - Searching while a type filter is on narrows both ways.

---

## Open questions (each has a default; the builder uses the default unless the user says otherwise)

1. **How does the Log show that sheet filters are on?** The design draws no badge and no active state.
   Default: **the filter button takes the filled look** (primary fill, white icon; `PillChip`'s selected
   palette), plus the header range label under a custom range. No count badge. Alternative: a count badge,
   which would need a new token decision.
2. **Should the spending card follow all sheet filters?** Default: **no, the date window only** (decision 6).
   Alternative: a separate "Filtered: N entries · ₹X" line above the days, not designed.
3. **Date pickers instead of text fields for Custom?** Default: **text fields, as designed**, with strict
   `d MMM uuuu` parsing, the same as the Transaction edit screen.
4. **Should sheet filters survive leaving the app?** Default: **no**. They live in the ViewModel and are gone
   when it is. Persisting them would need prefs and a "why is my log empty" risk.
5. **Should "Untagged" in the sheet count transfers?** Default: **no**, the same as the chip (decision 9).
6. **Should a search drop a custom range too?** Default: **no** (decision 4). Only a month window is
   dropped, matching today's "search ignores the month".
7. **Should a range that exactly covers a calendar month become that month** (arrows back, Untagged
   count back)? Default: **no**, to keep the rule plain. The user picks This or Last month for that.
8. **RULEBOOK section 8 and `FilterFormTest`.** Section 8 allows tests of money parsing and of pure
   filtering functions. `FilterFormTest` is both (amount bounds via `parseAmountToPaise`, filter validation),
   but task 11's amendment A8 asked the user to confirm a similar input-parsing test (`EditFormTest`).
   Default: **in scope**. If the user declines, drop `FilterFormTest` only and keep `LogQueryTest` and the
   ViewModel tests.
9. **Phase 6's balances row under a custom range.** Default: **hidden**, because balances are per month. If the user
   prefers it shown, it refers to the month that was being viewed before the range.
