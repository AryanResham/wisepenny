# Task 14 - Recurring charges tracker (roadmap phase 5)

Read `RULEBOOK.md` first. Then read `tasks/ROADMAP.md` (phase 5) and `tasks/11-schema-and-transaction-screen.md`
(decision 1, the `RecurringChargeEntity` snippet, open question 14). No design file exists for this screen.
Copy the visual language of the Log and Transaction screens and use only theme roles (see "Screen look").

Depends on phases 2, 3 and 4 being merged and green (branch `v2-rework`). Phase 4 adds a three-dots
menu to the Chat header that opens the Tag summary. Unit 5 adds one item to that menu (see "Assumption
about phase 4").

Paths below are relative to `app/src/main/java/com/aryan/expensetracker/` (main) and
`app/src/test/java/com/aryan/expensetracker/` (test), unless they start with `app/`.

The snippets leave out imports. Add every import a snippet needs (entities, DAOs, `AppConfig`, `AppResult`,
`Log`, `TimeUnit`, coroutine and Compose classes), and remove any import a file no longer uses.

## Data rule (read before anything else)

`app/src/test/resources/samples.json` is the user's real bank SMS. It is gitignored. **Never open,
print, copy or grep it**, and never write a test that reads it for notices (an assertion message would
print bodies). Every notice string in this task is synthetic and placeholder-realistic. Only these
facts about real notices are known:
- `E-Mandate! Rs 139 will be deducted ... For Spotify India`
- `SmartPay Scheduled: Rs 1500 for KotakMF Bill ... will auto-debit`
- Both currently match `AppConfig.NON_TRANSACTION_MARKERS` and are dropped.

Real coverage can only be checked by the user on the phone (see "On-device check"). The builder's report
must say so, and must repeat the on-device check steps to the user.

## BINDING decisions (these override anything below that seems to disagree)

1. **The schema is frozen.** `recurring_charges` already exists with exactly the columns in task 11.
   No migration, no entity edit, no new table, no new column. Adding a DAO accessor to `AppDatabase` does
   not change the schema: after every unit, `git status --porcelain app/schemas` prints nothing. If a
   column seems to be missing, stop and ask. Do not migrate.
2. **A notice never becomes a transaction.** The notice is parsed only inside the existing
   `isNonTransaction` branch of `MessagePipeline.runSteps`, before `ignore(message)`. The hook catches
   every exception itself and always falls through to `ignore(message)`. If a failure escaped,
   `process()` would return `Failed`, the message would retry, and after `MAX_PROCESSING_ATTEMPTS`
   `retryLater` would insert a "Could not process" stub row into `transactions`. A test proves this
   cannot happen.
3. **Notice shapes live in `templates.json`, in a new top-level `"notices"` array.** They are never in
   `"templates"`, so `RegexExtractor` never tries them and `RegexExtractorTest`'s `8` stays true. No Kotlin
   regex describes a notice. The payee stop words are part of the JSON pattern.
4. **On a NOTICE row, `lastSeenAt` is the SMS `receivedAt` of the newest notice merged into it. It is
   never `currentTimeMillis()`.** Only notices move a NOTICE row's `lastSeenAt`. On a PATTERN row it is the
   newest matching debit's `occurredAt`, until a notice upgrades the row to NOTICE. The merge rules (unit 1
   `mergeNotice`, unit 3 `mergePattern`) are deterministic. Replaying the same notices oldest-first gives
   the same rows, which is what makes the rescan idempotent.
5. **Match rule.** A notice matches the payee's charge with the exact same amount. If none has that
   amount and the payee has exactly one charge (dismissed included), that charge is the match: this is a
   price change. With no match the notice inserts a new charge. This rule settles task 11 open question 14.
6. **Price change.** A newer notice at a new amount moves the old amount to `previousAmountPaise` and sets
   `amountChangedAt = noticeAt`. An older notice (`noticeAt < lastSeenAt`) at a different amount only
   writes `previousAmountPaise`. Because of that rule, a rescan run after a live ₹139 notice still recovers
   "₹59 → ₹139". An older notice also upgrades a PATTERN row to NOTICE. Advance notices arrive before their
   debit, so on the default path (the screen's first pattern refresh, then the rescan) every notice is
   older than the PATTERN row's `lastSeenAt`.
7. **The rescan reads the inbox directly and writes only `recurring_charges`.** It never goes through
   `MessageCapture`, the pending queue, `processed_messages`, `lastSeenSmsAt` or `TransactionDao`. That
   is the whole "bypass the processed skip, never for transactions" rule. Its only gate is the sender
   (`BANK_SENDER_KEYWORD`), not the money-word gate, because nothing enters the queue.
8. **The pattern signal is one SQL query in `RecurringChargeDao`** (Room lets a DAO read any table).
   `TransactionDao` and `FakeTransactionDao` are not touched. A pattern never changes the amount of an
   existing charge and never touches a NOTICE row. It only inserts a charge for a payee that has none, and
   it moves `lastSeenAt` forward on a PATTERN row with the same payee+amount.
9. **The user owns the label and the dismissal.** No notice or pattern writes `label` after insert. A
   dismissed row stays dismissed: it is still matched, so it is never inserted again, and it is never shown.
10. **`MessagePipeline` gets one new collaborator, `chargeRecorder: ChargeRecorder? = null`, as its last
    constructor parameter.** With the default, `MessageProcessingWorkerTest` and the other construction
    sites compile unchanged, and phase 6 can add its own balance hook next to it without editing the same
    lines. `AppContainer` always passes a real recorder.
11. **The rescan runs from a card on the Recurring screen** and is hidden once it succeeds. The card shows
    while `AppPrefs.getNoticeRescanVersion() < AppConfig.NOTICE_RESCAN_VERSION`. When a later fix to the
    notice templates bumps that constant, the card comes back once, so past notices are re-read under the
    new templates.
12. **The screen is reached from the Chat header's three-dots menu** ("Recurring charges"). That item and
    the route land in the same unit (unit 5), so there is never a dead control.
13. **No logging of content.** Logs carry message ids, enum outcomes and counts only. Never a body, payee,
    label or amount.
14. **Money is paise in a `Long`, formatted with `formatRupees`.** Colours come from `MaterialTheme.colorScheme`
    / `LocalExtraColors.current` only. Every tunable is in `AppConfig`.

## Goal

Stop throwing away the best recurring signal. When a bank advance notice arrives (or is found by a
one-off inbox rescan), store what it says: payee, amount, due date, and the previous amount when the
price changed. Add a second signal: the same payee charged the same amount about once a month. Show both
in one list with amount, cadence, next date, a "₹59 → ₹139" flag, and a label the user can edit.

## Assumption about phase 4 (state in the report if wrong)

Written against the phase 4 spec draft (`tasks/13-tag-summary.md`, decisions 9-10, unit 4), which leaves:
- `feature/chat/ChatMenu.kt` with `data class ChatMenuItem(val label: String, val onClick: () -> Unit)` and
  `ChatMenu(items)`. An empty list draws no button.
- In `AppNavHost.kt`, a private `chatMenuItems(navController): List<ChatMenuItem>` holding one Tag summary item.
- In `AppNavHost.kt`, a private `ROUTES_WITHOUT_TABS: Set<String>` that the bottom bar checks.

So unit 5 edits **only `AppNavHost.kt`**: one list entry, one set entry, one route, one destination.
`ChatScreen.kt` and `ChatMenu.kt` are not touched. If the merged phase 4 code differs (no `chatMenuItems`,
no set, or the menu is built inside `ChatScreen`), make the equivalent one-entry change. If there is no
Chat menu at all, **stop and report**. Do not invent a menu.

## Work units

| Unit | What | Depends on |
|---|---|---|
| 1 | Notice templates, `NoticeExtractor`, pure `mergeNotice` | - |
| 2 | `RecurringChargeDao`, `ChargeRecorder.recordNotice`, pipeline hook, wiring, capture words | 1 |
| 3 | Pattern finder + `refreshPatterns`, the notice rescan, the rescan version pref | 2 |
| 4 | Pure display text, `RecurringViewModel`, screen composables (built, not reachable yet) | 3 |
| 5 | Route, bottom bar hidden on it, the Chat menu item (`AppNavHost.kt` only) | 4 |

Sequential, one unit at a time in the main checkout. Every unit leaves `gradlew.bat assembleDebug` and
`gradlew.bat test` green. Touch only the files the unit lists.

New folders: `pipeline/recurring/` (pipeline stage) and `feature/recurring/` (feature). Both are 2 levels
deep, which RULEBOOK section 3 allows.

---

## Unit 1 - Notice templates, extractor, merge rules

### Files
```
main  app/src/main/assets/templates.json            EDIT  add the "notices" array (do not touch "templates")
main  pipeline/extraction/MessageTemplate.kt        EDIT  NoticeTemplate + loadNoticeTemplates
main  pipeline/extraction/RegexExtractor.kt         EDIT  groupOrNull internal; parseBankDateOrNull added
main  pipeline/extraction/NoticeExtractor.kt        NEW   ChargeNotice + NoticeExtractor
main  pipeline/recurring/ChargeMerge.kt             NEW   ChargeChange, NoticeInput, mergeNotice, pickChargeFor
main  core/config/AppConfig.kt                      EDIT  cadence/source constants, NOTICE_MARKERS, label cap, rescan version
test  pipeline/extraction/ExtractionFixtures.kt     EDIT  realNoticeTemplates()
test  pipeline/extraction/NoticeExtractorTest.kt    NEW
test  pipeline/recurring/ChargeMergeTest.kt         NEW
```

### templates.json
Add a second top-level key after `"templates"`. Leave every existing template byte-for-byte unchanged.
```json
  "notices": [
    {
      "id": "emandate_notice",
      "cadence": "MONTHLY",
      "pattern": "(?is)e-mandate!?\\s*:?\\s*rs\\.?\\s*(?<amount>[0-9,]+(?:\\.[0-9]{1,2})?)\\s*will be deducted.*?\\bfor\\s+(?<payee>[a-z0-9][a-z0-9 &'-]{0,40}?)(?=\\s*(?:[.,:;(\\n]|$)|\\s+(?:mandate|id|umn|ref|via|on|from|bill|will)\\b)",
      "datePattern": "(?i)\\b(?:on|by|from)\\s+(?<date>[0-9]{2}[-/][0-9]{2}[-/][0-9]{2,4})\\b"
    },
    {
      "id": "smartpay_notice",
      "cadence": "MONTHLY",
      "pattern": "(?is)smartpay scheduled\\s*:?\\s*rs\\.?\\s*(?<amount>[0-9,]+(?:\\.[0-9]{1,2})?)\\s+for\\s+(?<payee>[a-z0-9][a-z0-9 &'-]{0,40}?)(?=\\s*(?:[.,:;(\\n]|$)|\\s+(?:bill|biller|id|ref|will|on|from|due)\\b)",
      "datePattern": "(?i)\\b(?:on|by|from)\\s+(?<date>[0-9]{2}[-/][0-9]{2}[-/][0-9]{2,4})\\b"
    }
  ]
```
How each pattern works:
- The payee is a lazy run of letters, digits, spaces, `&`, `'` and `-`. It ends at punctuation, a
  newline, the end of the text, or a stop word (`Mandate`, `ID`, `Bill` and so on). So
  `for Spotify India. Mandate ID ...` gives `Spotify India` and `for KotakMF Bill ...` gives `KotakMF`.
- The date is a separate optional pattern, so the payee pattern does not depend on where the date sits.
  The date text goes through the existing `BANK_DATE_FORMATS`. If there is no date or it does not parse,
  `dueAt` is null. It never falls back to the arrival time.
- These patterns are written from the two confirmed facts only. They are best-effort until the user runs
  the on-device check.

### MessageTemplate.kt (add; existing code unchanged except where noted)
```kotlin
// one compiled advance-notice shape; datePattern finds the due date wherever the bank put it
data class NoticeTemplate(
    val id: String,
    val cadence: String,
    val pattern: Pattern,
    val datePattern: Pattern?,
)

@Serializable
private data class NoticeJson(
    val id: String,
    val pattern: String,
    val cadence: String = AppConfig.CADENCE_UNKNOWN,
    val datePattern: String? = null,
)
```
- `TemplateFileJson` becomes `data class TemplateFileJson(val templates: List<TemplateJson>, val notices: List<NoticeJson> = emptyList())`.
- Replace `compileOrNull(template: TemplateJson)` with `compilePatternOrNull(id: String, text: String): Pattern?`
  (same try/catch and log line, keyed by `id`). `loadTemplates` calls `compilePatternOrNull(template.id, template.pattern)`.
```kotlin
// the notices half of the same asset; a bad file is an empty list and a bad pattern is skipped
fun loadNoticeTemplates(fileContents: String, json: Json): List<NoticeTemplate> {
    val parsed = try {
        json.decodeFromString<TemplateFileJson>(fileContents)
    } catch (error: Exception) {
        Log.e(TAG, "notice templates unreadable: ${error.javaClass.simpleName}")
        return emptyList()
    }

    val compiled = ArrayList<NoticeTemplate>()
    for (notice in parsed.notices) {
        val pattern = compilePatternOrNull(notice.id, notice.pattern) ?: continue
        val datePattern = notice.datePattern?.let { compilePatternOrNull(notice.id, it) }
        compiled.add(NoticeTemplate(notice.id, notice.cadence, pattern, datePattern))
    }
    Log.i(TAG, "loaded ${compiled.size} of ${parsed.notices.size} notice templates")
    return compiled
}
```
Needs `import com.aryan.expensetracker.core.config.AppConfig`. Both callers' `Json` already has
`ignoreUnknownKeys = true` (`AppContainer.json`, `ExtractionFixtures.json`). Check this, but do not rely
on it: `notices` is a declared field anyway.

### RegexExtractor.kt (two small changes; behaviour identical)
- `private fun groupOrNull` becomes `internal fun groupOrNull`.
- Add `parseBankDateOrNull` and make `parseBankDate` and `completeWithArrivalYear` use it:
```kotlin
// a notice's due date: null when absent or unreadable, because "due today" would be a made-up fact
internal fun parseBankDateOrNull(text: String?, receivedAt: Long): Long? {
    if (text.isNullOrBlank()) return null
    for (formatter in DATE_FORMATTERS) {
        val parsed = parseWith(text, formatter) ?: continue
        return startOfDay(parsed)
    }
    return completeWithArrivalYear(text, receivedAt)
}

// an unparseable date is not a reason to reject the match; the arrival time stands in for it
private fun parseBankDate(text: String?, receivedAt: Long): Long =
    parseBankDateOrNull(text, receivedAt) ?: receivedAt
```
`completeWithArrivalYear` returns `Long?`: `return if (parsed == null) null else startOfDay(parsed)`.
Keep its comment. `RegexExtractorTest` must stay green untouched.

### NoticeExtractor.kt (pipeline/extraction)
```kotlin
package com.aryan.expensetracker.pipeline.extraction

import com.aryan.expensetracker.core.config.AppConfig
import com.aryan.expensetracker.core.money.parseAmountToPaise

private const val GROUP_AMOUNT = "amount"
private const val GROUP_PAYEE = "payee"
private const val GROUP_DATE = "date"

// what an advance notice promised: who, how much, when, and roughly how often
data class ChargeNotice(
    val payeeRaw: String,
    val amountPaise: Long,
    val dueAt: Long?,
    val cadence: String,
    val noticeAt: Long,     // the sms receivedAt; the idempotency key of the merge rules
    val templateId: String,
)

class NoticeExtractor(private val templates: List<NoticeTemplate>) {

    // first notice template whose match passes the same sanity checks as a transaction wins; pure
    fun extract(body: String, receivedAt: Long): ChargeNotice? {
        val trimmed = body.trim()
        for (template in templates) {
            val matcher = template.pattern.matcher(trimmed)
            if (!matcher.find()) continue
            val amountPaise = parseAmountToPaise(groupOrNull(matcher, GROUP_AMOUNT) ?: continue)
            if (amountPaise == null || amountPaise <= 0) continue
            val payee = groupOrNull(matcher, GROUP_PAYEE)?.trim()
            if (payee.isNullOrBlank() || payee.length > AppConfig.MAX_PAYEE_LENGTH) continue
            return ChargeNotice(payee, amountPaise, dueDateOf(template, trimmed, receivedAt), template.cadence, receivedAt, template.id)
        }
        return null
    }

    private fun dueDateOf(template: NoticeTemplate, body: String, receivedAt: Long): Long? {
        val matcher = template.datePattern?.matcher(body) ?: return null
        if (!matcher.find()) return null
        return parseBankDateOrNull(groupOrNull(matcher, GROUP_DATE), receivedAt)
    }
}
```
Break the long `return ChargeNotice(...)` line across named arguments.

### AppConfig.kt (add)
```kotlin
// how often a recurring charge repeats; stored as text in recurring_charges.cadence
const val CADENCE_MONTHLY: String = "MONTHLY"
const val CADENCE_WEEKLY: String = "WEEKLY"
const val CADENCE_YEARLY: String = "YEARLY"
const val CADENCE_UNKNOWN: String = "UNKNOWN"

// where a recurring charge was learned: a bank advance notice, or repeated same-amount debits
const val CHARGE_SOURCE_NOTICE: String = "NOTICE"
const val CHARGE_SOURCE_PATTERN: String = "PATTERN"

// the notice subset of NON_TRANSACTION_MARKERS, most specific first; the rescan tallies each so a missed shape shows up
val NOTICE_MARKERS: List<String> = listOf(
    "E-Mandate!", "SmartPay Scheduled", "Upcoming mandate", "will be deducted", "will auto-debit",
)

// a charge label the user types is cut to this, so a row never wraps into three lines
const val MAX_CHARGE_LABEL_LENGTH: Int = 40

// bump after a fix to the notice templates, so the one-off rescan card shows again and re-reads the inbox
const val NOTICE_RESCAN_VERSION: Int = 1
```

### ChargeMerge.kt (pipeline/recurring; pure, no I/O)
```kotlin
package com.aryan.expensetracker.pipeline.recurring

// what one signal does to the stored charges; the recorder applies it, so the rules stay pure
sealed interface ChargeChange {
    data class Insert(val charge: RecurringChargeEntity) : ChargeChange
    data class Update(val charge: RecurringChargeEntity) : ChargeChange
    data object NoChange : ChargeChange
}

data class NoticeInput(val notice: ChargeNotice, val payeeNormalized: String, val now: Long)

// decides insert / update / nothing for one notice against the payee's charges (dismissed included)
fun mergeNotice(existing: List<RecurringChargeEntity>, input: NoticeInput): ChargeChange {
    val notice = input.notice
    val match = pickChargeFor(existing, notice.amountPaise)
        ?: return ChargeChange.Insert(newNoticeCharge(input))
    if (notice.noticeAt == match.lastSeenAt) return ChargeChange.NoChange
    if (notice.noticeAt < match.lastSeenAt) return mergeOlderNotice(match, notice)
    return ChargeChange.Update(mergeNewerNotice(match, notice))
}

// exact amount first; with none, a payee's only charge is the same charge at a new price
fun pickChargeFor(existing: List<RecurringChargeEntity>, amountPaise: Long): RecurringChargeEntity? {
    for (charge in existing) {
        if (charge.amountPaise == amountPaise) return charge
    }
    if (existing.size == 1) return existing[0]
    return null
}
```
Private helpers in the same file:
- `newNoticeCharge(input)`: `RecurringChargeEntity(payeeNormalized = input.payeeNormalized, label = notice.payeeRaw,
  amountPaise = notice.amountPaise, cadence = notice.cadence, nextDueAt = notice.dueAt, lastSeenAt = notice.noticeAt,
  source = AppConfig.CHARGE_SOURCE_NOTICE, createdAt = input.now)`. Every other field keeps its default.
- `mergeOlderNotice(match, notice)`: an older notice never moves `amountPaise` or `lastSeenAt`. It only
  remembers a past price, upgrades a PATTERN row to NOTICE, and keeps the latest due date it has seen:
```kotlin
// an older notice remembers a past price and marks a pattern row as notice-backed; amount and lastSeenAt stay
private fun mergeOlderNotice(match: RecurringChargeEntity, notice: ChargeNotice): ChargeChange {
    val isPastPrice = notice.amountPaise != match.amountPaise
    val merged = match.copy(
        previousAmountPaise = if (isPastPrice) notice.amountPaise else match.previousAmountPaise,
        nextDueAt = laterOf(match.nextDueAt, notice.dueAt),
        source = AppConfig.CHARGE_SOURCE_NOTICE,
    )
    if (merged == match) return ChargeChange.NoChange
    return ChargeChange.Update(merged)
}

private fun laterOf(first: Long?, second: Long?): Long? {
    if (first == null) return second
    if (second == null) return first
    return maxOf(first, second)
}
```
  Oldest-first replay leaves the most recent older price and the latest due date. A replay of the same
  inbox ends in the same row.
- `mergeNewerNotice(match, notice)`:
```kotlin
// a newer notice moves the dates on; a new amount keeps the old one so the list can show "₹59 → ₹139"
private fun mergeNewerNotice(match: RecurringChargeEntity, notice: ChargeNotice): RecurringChargeEntity {
    val isNewPrice = notice.amountPaise != match.amountPaise
    return match.copy(
        amountPaise = notice.amountPaise,
        previousAmountPaise = if (isNewPrice) match.amountPaise else match.previousAmountPaise,
        amountChangedAt = if (isNewPrice) notice.noticeAt else match.amountChangedAt,
        nextDueAt = notice.dueAt,
        lastSeenAt = notice.noticeAt,
        source = AppConfig.CHARGE_SOURCE_NOTICE,
    )
}
```
`label`, `isLabelConfirmed`, `isDismissed`, `cadence` and `createdAt` are never changed by a notice. A
notice upgrades a PATTERN row to NOTICE.

### ExtractionFixtures.kt (add)
```kotlin
// the notices half of the shipped asset, read the same way as the transaction templates
fun realNoticeTemplates(): List<NoticeTemplate> {
    val file = TEMPLATE_PATHS.map { File(it) }.firstOrNull { it.exists() }
        ?: error("templates.json not found from ${File(".").absolutePath}")
    return loadNoticeTemplates(file.readText(), json)
}
```

### Tests
Synthetic notices. Put them as `internal const val` in `NoticeExtractorTest.kt`'s file, top level, so
later units' tests can import them:
```kotlin
internal const val SPOTIFY_NOTICE =
    "E-Mandate! Rs 139.00 will be deducted on 05/01/27 from HDFC Bank Card x1234 for Spotify India. Mandate ID: AB12CD34"
internal const val SPOTIFY_OLD_NOTICE =
    "E-Mandate! Rs 59.00 will be deducted on 05/10/26 from HDFC Bank Card x1234 for Spotify India. Mandate ID: AB12CD34"
internal const val PLAY_NOTICE = "E-Mandate! Rs 89 will be deducted for Google Play"
internal const val SIP_NOTICE =
    "SmartPay Scheduled: Rs 1500 for KotakMF Bill ID XXXX1234 will auto-debit on 10-01-27 from HDFC Bank A/c XX0904"
internal const val UNREAD_NOTICE = "Upcoming mandate: your subscription renews soon"
```
`NoticeExtractorTest` (extractor = `NoticeExtractor(realNoticeTemplates())`, `receivedAt` a fixed instant):
- `bothNoticeTemplatesLoad`: `realNoticeTemplates().size == 2`, ids `emandate_notice`, `smartpay_notice`.
- `eMandateReadsAmountPayeeAndDate`: `SPOTIFY_NOTICE` gives `13900`, `"Spotify India"`, `dueAt` = 5 Jan 2027
  start of day in `AppConfig.BANK_TIME_ZONE`, cadence `MONTHLY`, `noticeAt == receivedAt`.
- `noticeWithoutADateHasNoDueDate`: `PLAY_NOTICE` gives `8900`, `"Google Play"`, `dueAt == null`.
- `smartPayStopsThePayeeBeforeBill`: `SIP_NOTICE` gives `150000`, `"KotakMF"`, `dueAt` = 10 Jan 2027.
- `groupedAmountIsRead`: `"SmartPay Scheduled: Rs 1,500.00 for KotakMF Bill will auto-debit"` gives `150000`.
- `zeroAmountIsNotANotice`: `"E-Mandate! Rs 0 will be deducted for Spotify India"` gives null.
- `aDebitIsNotANotice`: `"Sent Rs.250.00 From HDFC Bank A/C *1234 To Some Shop On 05/12/26 Ref 123"` gives null.
- `anOtpIsNotANotice`: `"123456 is your OTP. Do not share it."` gives null.
- `everyNoticeReachesTheIgnoreBranch`: `NonTransactionFilter().isNonTransaction(it)` is true for all four
  parseable notices. This proves the pipeline hook actually sees them.

`ChargeMergeTest` (pure; build charges with a small `charge(...)` helper using named arguments):
1. `firstNoticeInsertsANoticeCharge`: empty list gives `Insert` with label `"Spotify India"`, source NOTICE,
   `lastSeenAt = noticeAt`, `nextDueAt = dueAt`, `createdAt = now`.
2. `theSameNoticeTwiceChangesNothing`: existing `lastSeenAt == noticeAt`, same amount, gives `NoChange`.
3. `aNewerNoticeAtANewPriceKeepsTheOldOne`: existing 5900 at t1, notice 13900 at t2 gives `Update` with
   `amountPaise 13900`, `previousAmountPaise 5900`, `amountChangedAt t2`, `lastSeenAt t2`.
4. `aNewerNoticeAtTheSamePriceMovesOnlyTheDates`: `previousAmountPaise` and `amountChangedAt` unchanged.
5. `anOlderNoticeAtTheOldPriceFillsThePreviousAmount`: existing 13900 at t3, notice 5900 at t1 gives `Update`
   with `previousAmountPaise 5900`, `amountPaise 13900`, `lastSeenAt t3`.
6. `anOlderNoticeAtTheCurrentPriceChangesNothing`.
7. `aSecondSubscriptionAtOnePayeeIsANewCharge`: existing 8900 and 13000 at `GOOGLE PLAY`, notice 9900 gives `Insert`.
8. `theExactAmountWinsOverAPriceChange`: same two, notice 13000 newer gives `Update` of the 13000 row, no previous.
9. `aNoticeUpgradesAPatternRow`: existing PATTERN 13900 older gives `Update` with source NOTICE.
9b. `anOlderNoticeUpgradesAPatternRowToo`: existing PATTERN 13900 with `lastSeenAt` after the notice, notice
   5900 with a due date, gives `Update`: source NOTICE, `amountPaise 13900`, `previousAmountPaise 5900`,
   `nextDueAt` = the notice's due date, and `lastSeenAt` unchanged.
10. `aDismissedChargeStaysDismissed`: existing `isDismissed = true`, newer notice gives `Update` still dismissed.
11. `theUsersLabelSurvivesANotice`: existing label `"YouTube Premium"`, `isLabelConfirmed = true`, gives the same label.

### Done when
- [ ] `assembleDebug` and `test` green. `RegexExtractorTest` untouched and green (still 8 templates).
- [ ] `templates.json` diff only adds the `"notices"` array. `git status --porcelain app/schemas` is empty.
- [ ] No notice regex in any `.kt` file: grep `(?<amount>` and `(?<payee>` in `app/src/main/java` find nothing.
- [ ] New files are 20-200 lines. Each block comment is one line.

---

## Unit 2 - DAO, recorder, pipeline hook, wiring

### Files
```
main  feature/recurring/RecurringChargeDao.kt        NEW   DAO + PatternHit row
main  core/db/AppDatabase.kt                         EDIT  recurringChargeDao()
main  pipeline/recurring/ChargeRecorder.kt           NEW   NoticeResult + recordNotice
main  pipeline/MessagePipeline.kt                    EDIT  optional chargeRecorder, notice hook in step 2
main  core/AppContainer.kt                           EDIT  read the asset once, notice templates, recorder, pipeline arg
main  core/config/AppConfig.kt                       EDIT  three notice words in MONEY_WORDS
test  pipeline/recurring/RecurringFakes.kt           NEW   FakeRecurringChargeDao (not in PipelineFakes.kt)
test  pipeline/recurring/ChargeRecorderTest.kt       NEW
test  pipeline/MessagePipelineTest.kt                EDIT  pipelineWith gains chargeRecorder; three tests
test  pipeline/capture/BankMessageFilterTest.kt      EDIT  one test
```

### RecurringChargeDao.kt (feature/recurring)
```kotlin
package com.aryan.expensetracker.feature.recurring

// one spent row as the pattern query returns it; the four columns the monthly check needs
data class PatternHit(
    val payeeNormalized: String,
    val payeeRaw: String,
    val amountPaise: Long,
    val occurredAt: Long,
)

@Dao
interface RecurringChargeDao {

    @Query("SELECT * FROM recurring_charges WHERE isDismissed = 0")
    fun observeActive(): Flow<List<RecurringChargeEntity>>

    // dismissed rows are returned too, so a dismissed charge is matched and never inserted again
    @Query("SELECT * FROM recurring_charges WHERE payeeNormalized = :payeeNormalized")
    suspend fun findByPayee(payeeNormalized: String): List<RecurringChargeEntity>

    @Insert
    suspend fun insert(charge: RecurringChargeEntity): Long

    @Update
    suspend fun update(charge: RecurringChargeEntity)

    @Query("UPDATE recurring_charges SET label = :label, isLabelConfirmed = 1 WHERE id = :id")
    suspend fun setLabel(id: Long, label: String)

    @Query("UPDATE recurring_charges SET isDismissed = 1 WHERE id = :id")
    suspend fun dismiss(id: Long)

    // every bank debit whose payee+amount repeats at least minHits times since the cutoff, in run order
    @Query(
        "SELECT t.payeeNormalized AS payeeNormalized, t.payeeRaw AS payeeRaw, " +
            "t.amountPaise AS amountPaise, t.occurredAt AS occurredAt FROM transactions t " +
            "JOIN (SELECT payeeNormalized, amountPaise FROM transactions " +
            "WHERE type = 'SPENT' AND entrySource = 'SMS' AND amountPaise > 0 AND payeeNormalized != '' " +
            "AND occurredAt >= :since GROUP BY payeeNormalized, amountPaise HAVING COUNT(*) >= :minHits) g " +
            "ON t.payeeNormalized = g.payeeNormalized AND t.amountPaise = g.amountPaise " +
            "WHERE t.type = 'SPENT' AND t.entrySource = 'SMS' AND t.occurredAt >= :since " +
            "ORDER BY t.payeeNormalized, t.amountPaise, t.occurredAt"
    )
    suspend fun findPatternHits(since: Long, minHits: Int): List<PatternHit>
}
```
`payeeNormalized != ''` drops "Could not process" stubs. `type = 'SPENT'` drops transfers and money in.
The `'SPENT'`/`'SMS'` literals follow the `'TRANSFER'` literal already in `TransactionDao`. The pattern
query is added now so the DAO file is written once. Unit 3 uses it.

### AppDatabase.kt
Add `abstract fun recurringChargeDao(): RecurringChargeDao`. Do not touch `entities` or `version`.

### ChargeRecorder.kt (pipeline/recurring)
```kotlin
package com.aryan.expensetracker.pipeline.recurring

// what one message did to the recurring list; logged as the enum name, never the content
enum class NoticeResult { NOT_A_NOTICE, UNCHANGED, STORED }

class ChargeRecorder(
    private val noticeExtractor: NoticeExtractor,
    private val payeeNormalizer: PayeeNormalizer,
    private val recurringChargeDao: RecurringChargeDao,
) {

    // parse, key the payee the same way transactions are keyed, then apply the pure merge; callers catch
    suspend fun recordNotice(body: String, receivedAt: Long): NoticeResult {
        val notice = noticeExtractor.extract(body, receivedAt) ?: return NoticeResult.NOT_A_NOTICE
        val payeeNormalized = payeeNormalizer.normalize(notice.payeeRaw)
        val existing = recurringChargeDao.findByPayee(payeeNormalized)
        val change = mergeNotice(existing, NoticeInput(notice, payeeNormalized, System.currentTimeMillis()))
        return if (applyChange(change)) NoticeResult.STORED else NoticeResult.UNCHANGED
    }

    private suspend fun applyChange(change: ChargeChange): Boolean {
        when (change) {
            is ChargeChange.Insert -> recurringChargeDao.insert(change.charge)
            is ChargeChange.Update -> recurringChargeDao.update(change.charge)
            ChargeChange.NoChange -> return false
        }
        return true
    }
}
```
`recordNotice` does not catch: the pipeline hook and the rescanner are the boundaries and each catches
once (RULEBOOK section 7).

### MessagePipeline.kt
- Constructor: add `private val chargeRecorder: ChargeRecorder? = null,` as the **last** parameter.
- Step 2 becomes:
```kotlin
        // Step 2: alerts and offers are closed out here; an advance notice is read for the recurring list first
        if (nonTransactionFilter.isNonTransaction(message.body)) {
            recordNoticeQuietly(message)
            return ignore(message)
        }
```
- Add:
```kotlin
    // a notice that cannot be stored must still end ignored, or it would retry into a stub transaction
    private suspend fun recordNoticeQuietly(message: PendingMessageEntity) {
        val recorder = chargeRecorder ?: return
        try {
            val result = recorder.recordNotice(message.body, message.receivedAt)
            if (result != NoticeResult.NOT_A_NOTICE) Log.i(TAG, "message ${message.id} notice $result")
        } catch (error: Exception) {
            Log.w(TAG, "message ${message.id} notice not stored: ${error.javaClass.simpleName}")
        }
    }
```
No `databaseWriter.inTransaction` around the two writes. That is deliberate. The merge is idempotent, so
a crash between the charge write and the IGNORED mark only replays the same notice, which is a no-op.
Keeping the writes separate also means a failed charge write can never roll back the IGNORED mark.

### AppContainer.kt
- Read the asset once: `private val templatesText: String = readTemplatesAsset(context)`.
  `templates = loadTemplates(templatesText, json)` and
  `private val noticeTemplates: List<NoticeTemplate> = loadNoticeTemplates(templatesText, json)`.
- `val recurringChargeDao: RecurringChargeDao = database.recurringChargeDao()` beside the other DAOs.
- After `payeeNormalizer` is declared (property order matters: Kotlin initialises top to bottom) and before
  `messagePipeline`:
```kotlin
    // advance notices feed the recurring list; the same recorder serves the live pipeline and the rescan
    val chargeRecorder: ChargeRecorder = ChargeRecorder(NoticeExtractor(noticeTemplates), payeeNormalizer, recurringChargeDao)
```
- Pass `chargeRecorder` as the last argument of `MessagePipeline(...)`.

### AppConfig.kt (MONEY_WORDS)
Append three words, with this line added to the existing comment block:
```kotlin
    // advance notices ("Rs 139 will be deducted") carry no "rs." or verb above, so their own words let them in
    val MONEY_WORDS: List<String> = listOf(
        "debited", "credited", "sent", "paid", "spent", "withdrawn", "received",
        "transfer", "upi", "a/c", "rs.", "deducted", "auto-debit", "e-mandate",
    )
```
This loosens the gate, which RULEBOOK allows. The two confirmed notice shapes also carry a
`NON_TRANSACTION_MARKERS` marker, so they are closed out before any model call. Without the corpus nobody
can promise that every message with these words does. Any that slip past go to the model, which answers
"not a transaction" and is the safety net, as for any other junk. The rescan does not depend on this
change: it never uses the money-word gate.

### RecurringFakes.kt (test, pipeline/recurring)
A new file, so `PipelineFakes.kt` (which other phases edit) is not touched.
```kotlin
// in-memory recurring_charges; a StateFlow, so observers see every write like Room's Flow would
class FakeRecurringChargeDao(var patternHits: List<PatternHit> = emptyList()) : RecurringChargeDao {
    private val state = MutableStateFlow<List<RecurringChargeEntity>>(emptyList())
    val charges: List<RecurringChargeEntity> get() = state.value
    var failWrites: Boolean = false
    private var nextId = 1L
    // observeActive = state.map { it.filter { c -> !c.isDismissed } }
    // findByPayee filters state.value; insert assigns nextId; update replaces by id
    // insert/update throw IllegalStateException("disk full") when failWrites
    // setLabel copies label + isLabelConfirmed = true; dismiss copies isDismissed = true
    // findPatternHits returns patternHits.filter { it.occurredAt >= since } (it cannot run the SQL)
}
```
Unit 3 adds `FakeInboxSource` and `FakeRescanFlag` to this file.

### Tests
`ChargeRecorderTest` (real `NoticeExtractor(realNoticeTemplates())`, real `PayeeNormalizer()`, fake DAO):
- `aNoticeIsStoredUnderTheNormalizedPayee`: `SPOTIFY_NOTICE` gives `STORED`, one row with `payeeNormalized == "SPOTIFY"`
  (`INDIA` is a corporate suffix) and label `"Spotify India"`.
- `theSameNoticeTwiceStoresOneRow`: the second call gives `UNCHANGED` and there is still one row.
- `aNonNoticeStoresNothing`: the OTP text gives `NOT_A_NOTICE` and no rows.
- `twoNoticesAtDifferentPricesFlagTheChange`: `SPOTIFY_OLD_NOTICE` at t1, then `SPOTIFY_NOTICE` at t2, gives
  one row, 13900, previous 5900.

`MessagePipelineTest`: `pipelineWith(...)` gains `chargeRecorder: ChargeRecorder? = null` and passes it last.
Build the recorder with `ChargeRecorder(NoticeExtractor(realNoticeTemplates()), PayeeNormalizer(), chargeDao)`.
- `aNoticeIsIgnoredAndStoredAsARecurringCharge`: `message(body = SPOTIFY_NOTICE)` gives `Ignored`. The
  processed record is `PROCESSED_IGNORED`, `transactionDao.rows` is empty, `chargeDao.charges.size == 1`,
  and `client.extractionCalls == 0`.
- `aNoticeThatCannotBeStoredIsStillIgnored`: `chargeDao.failWrites = true` gives `Ignored`, the IGNORED mark
  is present, and `transactionDao.rows` is empty (no stub).
- `withoutARecorderANoticeIsIgnoredAsBefore`: the default `pipelineWith` gives `Ignored` and no rows.

`BankMessageFilterTest`, add `advance notices pass the capture gate`: `looksLikeBankMessage("VM-HDFCBK", ...)`
is true for `"E-Mandate! Rs 139 will be deducted for Spotify India"` and for
`"SmartPay Scheduled: Rs 1500 for KotakMF Bill will auto-debit"`. Leave the corpus test exactly as it is.

### Done when
- [ ] Build and tests green. `MessageProcessingWorkerTest` compiles unchanged.
- [ ] `git status --porcelain app/schemas` is empty (the DAO did not change the schema).
- [ ] `MessagePipeline`'s step 2 always returns `ignore(message)`, whatever the recorder does.
- [ ] No log line in the new code holds a body, payee, label or amount.

---

## Unit 3 - Pattern signal and the one-off notice rescan

### Files
```
main  pipeline/recurring/PatternFinder.kt            NEW   PatternCharge, findMonthlyPatterns, mergePattern
main  pipeline/recurring/ChargeRecorder.kt           EDIT  refreshPatterns
main  pipeline/recurring/NoticeRescanner.kt          NEW   InboxSms, InboxSource, NoticeRescanFlag, RescanReport, NoticeRescanner
main  pipeline/recurring/BankInboxSource.kt          NEW   the Android inbox query for the rescan
main  core/prefs/AppPrefs.kt                         EDIT  notice rescan version
main  core/config/AppConfig.kt                       EDIT  pattern constants
main  core/AppContainer.kt                           EDIT  rescanner + flag
test  pipeline/recurring/RecurringFakes.kt           EDIT  FakeInboxSource, FakeRescanFlag
test  pipeline/recurring/PatternFinderTest.kt        NEW
test  pipeline/recurring/NoticeRescannerTest.kt      NEW
test  pipeline/recurring/ChargeRecorderTest.kt       EDIT  refreshPatterns tests
```

### AppConfig.kt (add)
```kotlin
// pattern signal: the same payee and amount, at least this often, about a month apart, seen recently
const val PATTERN_LOOKBACK_DAYS: Long = 400
const val PATTERN_MIN_HITS: Int = 3
const val PATTERN_MIN_GAP_DAYS: Long = 25
const val PATTERN_MAX_GAP_DAYS: Long = 35
const val PATTERN_ACTIVE_DAYS: Long = 45
```

### PatternFinder.kt (pure)
```kotlin
// a payee+amount that repeats monthly; lastAt is the newest debit, the base for the next date
data class PatternCharge(
    val payeeNormalized: String,
    val payeeRaw: String,
    val amountPaise: Long,
    val lastAt: Long,
)

// walks the query's runs (sorted by payee, amount, date) and keeps each run that looks monthly
fun findMonthlyPatterns(hits: List<PatternHit>, now: Long): List<PatternCharge> {
    val found = ArrayList<PatternCharge>()
    var runStart = 0
    for (index in 1..hits.size) {
        val isRunEnd = index == hits.size || !isSameCharge(hits[index], hits[runStart])
        if (!isRunEnd) continue
        val pattern = monthlyPatternOf(hits.subList(runStart, index), now)
        if (pattern != null) found.add(pattern)
        runStart = index
    }
    return found
}
```
An empty `hits` gives the empty range `1..0`, so the loop does not run.
- `isSameCharge(a, b)`: same `payeeNormalized` and same `amountPaise`.
- `monthlyPatternOf(run, now): PatternCharge?`, guard clauses in this order:
  1. `run.size < PATTERN_MIN_HITS` gives null.
  2. The last hit is older than `PATTERN_ACTIVE_DAYS` before `now` gives null (a cancelled subscription).
  3. Count consecutive gaps whose whole days fall in `PATTERN_MIN_GAP_DAYS..PATTERN_MAX_GAP_DAYS`.
     Fewer than `PATTERN_MIN_HITS - 1` gives null.
  4. The last gap is not monthly gives null.
  5. Otherwise return `PatternCharge(last.payeeNormalized, last.payeeRaw, last.amountPaise, last.occurredAt)`.
  Use `TimeUnit.DAYS.toMillis(...)` / `TimeUnit.MILLISECONDS.toDays(...)`, not literals.
```kotlin
// a pattern adds a charge for an unknown payee or moves a pattern row forward; it never re-prices or touches a notice row
fun mergePattern(existing: List<RecurringChargeEntity>, pattern: PatternCharge, now: Long): ChargeChange {
    for (charge in existing) {
        if (charge.amountPaise != pattern.amountPaise) continue
        if (charge.source != AppConfig.CHARGE_SOURCE_PATTERN) return ChargeChange.NoChange
        if (pattern.lastAt <= charge.lastSeenAt) return ChargeChange.NoChange
        return ChargeChange.Update(charge.copy(lastSeenAt = pattern.lastAt))
    }
    if (existing.isNotEmpty()) return ChargeChange.NoChange
    return ChargeChange.Insert(
        RecurringChargeEntity(
            payeeNormalized = pattern.payeeNormalized,
            label = pattern.payeeRaw,
            amountPaise = pattern.amountPaise,
            cadence = AppConfig.CADENCE_MONTHLY,
            lastSeenAt = pattern.lastAt,
            source = AppConfig.CHARGE_SOURCE_PATTERN,
            createdAt = now,
        )
    )
}
```
Known limit, accepted: a shop paid the same amount three times about a month apart by chance becomes a
pattern. "Not recurring" (unit 4) removes it for good.

### ChargeRecorder.kt (add)
```kotlin
    // one query, then the pure monthly check and merge per run; returns how many rows it wrote
    suspend fun refreshPatterns(now: Long): AppResult<Int> {
        return try {
            val since = now - TimeUnit.DAYS.toMillis(AppConfig.PATTERN_LOOKBACK_DAYS)
            val hits = recurringChargeDao.findPatternHits(since, AppConfig.PATTERN_MIN_HITS)
            var written = 0
            for (pattern in findMonthlyPatterns(hits, now)) {
                val existing = recurringChargeDao.findByPayee(pattern.payeeNormalized)
                if (applyChange(mergePattern(existing, pattern, now))) written++
            }
            AppResult.Success(written)
        } catch (error: Exception) {
            Log.e(TAG, "pattern refresh failed: ${error.javaClass.simpleName}")
            AppResult.Failure("pattern refresh failed")
        }
    }
```
Add `private const val TAG = "ChargeRecorder"`.

### NoticeRescanner.kt
```kotlin
package com.aryan.expensetracker.pipeline.recurring

private const val TAG = "NoticeRescanner"

// one inbox sms as the rescan needs it; the sender was already checked by the source
data class InboxSms(val body: String, val receivedAt: Long)

// the inbox behind an interface, so the rescan loop is tested with a plain list
fun interface InboxSource {
    suspend fun readBankMessages(sinceMillis: Long): AppResult<List<InboxSms>>
}

// whether this version of the notice templates has already re-read the inbox
interface NoticeRescanFlag {
    fun isDone(): Boolean
    fun markDone()
}

// one notice marker's counts: messages whose first notice marker is this one, and how many of those parsed
data class MarkerTally(val marker: String, val seen: Int, val parsed: Int)

// counts only; a tally with seen above parsed is a real notice shape the templates miss
data class RescanReport(val looked: Int, val parsed: Int, val stored: Int, val tallies: List<MarkerTally>)

class NoticeRescanner(
    private val inboxSource: InboxSource,
    private val chargeRecorder: ChargeRecorder,
) {

    // re-reads every bank sms for notices only; no queue, no processed marks, no transactions
    suspend fun rescan(now: Long): AppResult<RescanReport> {
        val since = now - TimeUnit.DAYS.toMillis(AppConfig.BACKFILL_DAYS.toLong())
        val messages = when (val read = inboxSource.readBankMessages(since)) {
            is AppResult.Failure -> return read
            is AppResult.Success -> read.data
        }
        return try {
            val report = recordAll(messages)
            Log.i(TAG, "notice rescan looked at ${report.looked}, parsed ${report.parsed}, " +
                "stored ${report.stored}, ${talliesText(report.tallies)}")
            AppResult.Success(report)
        } catch (error: Exception) {
            Log.e(TAG, "notice rescan failed: ${error.javaClass.simpleName}")
            AppResult.Failure("notice rescan failed")
        }
    }
}
```
- `private suspend fun recordAll(messages: List<InboxSms>): RescanReport`: two `IntArray(NOTICE_MARKERS.size)`
  (`seen`, `parsedByMarker`) and a plain loop over the messages, which are already oldest first. For each
  message:
  1. `val markerIndex = firstNoticeMarker(sms.body)` (-1 for none).
  2. `chargeRecorder.recordNotice(sms.body, sms.receivedAt)`. `UNCHANGED` adds to `parsed`. `STORED` adds
     to both `parsed` and `stored`. `NOT_A_NOTICE` adds nothing.
  3. If `markerIndex >= 0`, `seen[markerIndex]++`, and also `parsedByMarker[markerIndex]++` when the result
     was not `NOT_A_NOTICE`.
  At the end, build one `MarkerTally` per marker in `NOTICE_MARKERS` order.
- `private fun firstNoticeMarker(body: String): Int`: the index of the first `NOTICE_MARKERS` entry the
  body contains (case-insensitive, as `NonTransactionFilter`), or -1. A body is counted once, under its
  most specific marker (an E-Mandate notice also says "will be deducted").
- `fun talliesText(tallies: List<MarkerTally>): String` (top level, public: the screen uses it too):
  `"E-Mandate! 1/1 · SmartPay Scheduled 1/1 · Upcoming mandate 1/0"`, joined with `" · "`, skipping
  tallies with `seen == 0`. It is `"no notice markers"` when every tally is 0.
- If the user leaves the screen mid-rescan, the coroutine is cancelled, the flag is not set and the card
  comes back. Running it again is safe (decision 4).

### BankInboxSource.kt
```kotlin
// the rescan's own inbox query: bank sender only, oldest first, off the main thread; never throws
class BankInboxSource(private val context: Context) : InboxSource {

    override suspend fun readBankMessages(sinceMillis: Long): AppResult<List<InboxSms>> =
        withContext(Dispatchers.IO) { readFromDisk(sinceMillis) }
}
```
`readFromDisk` copies `InboxReader.readSince`'s shape: the same `content://sms/inbox` URI, projection,
`date > ?` selection and `date ASC` order as private constants in this file. It returns
`Failure("sms inbox is unavailable")` on a null cursor. In the cursor loop it skips rows whose address
does not contain `AppConfig.BANK_SENDER_KEYWORD` (ignore case) and adds `InboxSms(body, date)` for the
rest. One try/catch around the whole read logs `"inbox read stopped after $rowsSeen rows: ${error.javaClass.simpleName}"`
and returns `Failure`. A missing READ_SMS throws `SecurityException`, which lands here, and the card stays.
`InboxReader.kt` is **not** edited. Its constants are duplicated on purpose so phase 6 and this task never
edit the same file.

### AppPrefs.kt (add)
```kotlin
private const val KEY_NOTICE_RESCAN_VERSION = "noticeRescanVersion"

    fun getNoticeRescanVersion(): Int = preferences.getInt(KEY_NOTICE_RESCAN_VERSION, 0)

    fun setNoticeRescanVersion(version: Int) {
        preferences.edit().putInt(KEY_NOTICE_RESCAN_VERSION, version).apply()
    }
```

### AppContainer.kt (add, after `chargeRecorder`)
```kotlin
    // the one-off rescan reads the inbox itself; done is remembered per notice-template version
    val noticeRescanner: NoticeRescanner = NoticeRescanner(BankInboxSource(context.applicationContext), chargeRecorder)
    val noticeRescanFlag: NoticeRescanFlag = object : NoticeRescanFlag {
        override fun isDone(): Boolean = appPrefs.getNoticeRescanVersion() >= AppConfig.NOTICE_RESCAN_VERSION
        override fun markDone() = appPrefs.setNoticeRescanVersion(AppConfig.NOTICE_RESCAN_VERSION)
    }
```

### RecurringFakes.kt (add)
```kotlin
// a list standing in for the sms inbox, or a failure standing in for a missing permission
class FakeInboxSource(var result: AppResult<List<InboxSms>>) : InboxSource {
    override suspend fun readBankMessages(sinceMillis: Long): AppResult<List<InboxSms>> = result
}

class FakeRescanFlag(var done: Boolean = false) : NoticeRescanFlag {
    override fun isDone(): Boolean = done
    override fun markDone() { done = true }
}
```

### Tests
`PatternFinderTest` (hits built relative to a fixed `now`, with a `daysAgo(n)` helper):
- `threeMonthlyDebitsMakeAPattern`: days 65, 35 and 5 ago give one pattern with `lastAt` = 5 days ago.
- `clusteredDebitsAreNotMonthly`: 9, 7 and 5 days ago give nothing.
- `aStaleSeriesIsSkipped`: 150, 120 and 90 days ago give nothing.
- `theLastGapMustBeMonthly`: 70, 40, 10 and 8 days ago give nothing.
- `twoChargesInOneListAreSplit`: two monthly runs (different payees) give two patterns.
- `noHitsGiveNothing`.
- `mergePattern`: `insertsForAnUnknownPayee` (source PATTERN, cadence MONTHLY, label = payeeRaw);
  `skipsAPayeeThatHasAChargeAtAnotherAmount`; `movesAPatternRowForward`; `leavesAPatternRowThatIsNewer`;
  `neverMovesANoticeRow` (a NOTICE row at the same amount with an older `lastSeenAt` gives `NoChange`).

`ChargeRecorderTest` (add):
- `refreshPatternsInsertsAMonthlyPayee`: `patternHits` = three monthly hits gives `Success(1)` and one PATTERN row.
- `refreshPatternsTwiceWritesOnce`: the second call gives `Success(0)`.
- `aNoticeChargeHidesThePatternAtAnotherAmount`: a stored notice for `SPOTIFY` at 13900, hits at 5900, gives
  `Success(0)` and still one row.

`NoticeRescannerTest` (fake DAO, real extractor and normalizer, `FakeInboxSource`):
- `countsWhatItReadAndStored`: inbox = `SPOTIFY_NOTICE`, a sent debit, `SIP_NOTICE`, `UNREAD_NOTICE` gives
  `looked = 4, parsed = 2, stored = 2`, and the tallies `E-Mandate! 1/1`, `SmartPay Scheduled 1/1`,
  `Upcoming mandate 1/0`, with the other two at `0/0`.
- `talliesTextSkipsEmptyMarkers`: that report gives `"E-Mandate! 1/1 · SmartPay Scheduled 1/1 · Upcoming mandate 1/0"`.
- `aPatternRowBeforeTheRescanBecomesANoticeRow`: the DAO holds a PATTERN row for `SPOTIFY` at 13900 with
  `lastSeenAt` after every notice. Rescan [old t1, new t2, new t3]. Expect one row: NOTICE, 13900,
  previous 5900, `lastSeenAt` unchanged. A second rescan leaves identical rows.
- `runningTwiceLeavesTheSameRows`: `chargeDao.charges` is equal after both runs, and the second report has
  `stored = 0`.
- `oldestFirstKeepsThePriceChange`: `SPOTIFY_OLD_NOTICE` at t1 then `SPOTIFY_NOTICE` at t2 gives 13900 with previous 5900.
- `aLiveNoticeBeforeTheRescanStillGetsTheOldPrice`: first `recorder.recordNotice(SPOTIFY_NOTICE, t3)`, then
  rescan [old t1, old t2, new t3]. Expect one row, 13900, previous 5900, `lastSeenAt == t3`.
- `anInboxFailureIsReturned`: source `Failure` gives `Failure` and no rows.

### Done when
- [ ] Build and tests green. `InboxReader.kt`, `MessageCapture.kt`, `ProcessedMessageDao.kt`, `TransactionDao.kt` untouched.
- [ ] The rescanner's only write path is `ChargeRecorder` (no `TransactionDao`, no `PendingMessageDao` import).
- [ ] The rescan's single log line has counts only.

---

## Unit 4 - Display text, ViewModel, screen

### Files
```
main  feature/recurring/RecurringText.kt             NEW   pure: rows, meta line, price change, next date, totals, rescan line
main  feature/recurring/RecurringViewModel.kt        NEW
main  feature/recurring/RecurringScreen.kt           NEW   screen, top bar, rescan card, empty state
main  feature/recurring/ChargeList.kt                NEW   the card of rows
main  feature/recurring/LabelDialog.kt               NEW   rename + "Not recurring"
main  core/config/AppConfig.kt                       EDIT  MAX_DUE_ROLL_STEPS
test  feature/recurring/RecurringTextTest.kt         NEW
test  feature/recurring/RecurringViewModelTest.kt    NEW
```

### RecurringText.kt (no Compose or Android imports)
```kotlin
// one list row, already formatted; sortDate orders the list and is not shown
data class ChargeRowText(
    val id: Long,
    val label: String,
    val amountText: String,
    val metaLine: String,
    val priceChangeText: String?,
    val sortDate: LocalDate?,
)

data class ChargeListUi(val rows: List<ChargeRowText>, val monthlyTotalText: String?)

fun cadenceLabel(cadence: String): String          // Monthly / Weekly / Yearly / "Repeats"
fun priceChangeText(charge: RecurringChargeEntity): String?   // "₹59 → ₹139" via formatRupees, null with no previous
fun nextDueDate(charge: RecurringChargeEntity, today: LocalDate, zone: ZoneId): LocalDate?
fun metaLineOf(charge: RecurringChargeEntity, today: LocalDate, zone: ZoneId): String
fun chargeListOf(charges: List<RecurringChargeEntity>, today: LocalDate, zone: ZoneId): ChargeListUi
fun rescanResultText(report: RescanReport): String
```
- `nextDueDate`: the base is `nextDueAt ?: lastSeenAt`, as a date in `zone`. If `base >= today`, return it.
  If the cadence is UNKNOWN, return null. Otherwise use a plain loop, for `step in 1..MAX_DUE_ROLL_STEPS`
  (add `const val MAX_DUE_ROLL_STEPS: Int = 600` to `AppConfig`). The candidate is `base.plusMonths(step)` /
  `plusWeeks(step)` / `plusYears(step)`, always from the base, so 31 Jan does not drift to the 28th. Return
  the first one not before today. If the loop ends, return null.
- `metaLineOf`: the parts are joined with `" · "`. They are the cadence label, `"next 5 Jan"` (add the year
  when it is not this year, `Locale.ENGLISH`, when `nextDueDate` is not null), and `"Bank notice"` or
  `"Repeated payments"` from `source`. Example: `"Monthly · next 5 Jan · Bank notice"`.
- `chargeListOf`: the rows are sorted by `sortDate` ascending, nulls last, then label. `monthlyTotalText`
  is `"About ₹1,639 a month"` (`formatRupees` of the sum of MONTHLY amounts), or null when that sum is 0.
- `rescanResultText`: `"Read 4 bank messages · 2 notices understood · E-Mandate! 1/1 · SmartPay Scheduled 1/1 · Upcoming mandate 1/0"`,
  that is `"Read ${looked} bank messages · ${parsed} notices understood · " + talliesText(report.tallies)`.

### RecurringViewModel.kt
```kotlin
// the rescan card's state; resultText is shown once after a successful run, in this session only
data class RescanUi(
    val isVisible: Boolean,
    val isRunning: Boolean = false,
    val resultText: String? = null,
    val errorText: String? = null,
)

class RecurringViewModel(
    private val recurringChargeDao: RecurringChargeDao,
    private val chargeRecorder: ChargeRecorder,
    private val noticeRescanner: NoticeRescanner,
    private val rescanFlag: NoticeRescanFlag,
) : ViewModel() {
    val list: StateFlow<ChargeListUi>     // observeActive().map { chargeListOf(it, LocalDate.now(zone), zone) }, Eagerly
    val rescan: StateFlow<RescanUi>       // starts RescanUi(isVisible = !rescanFlag.isDone())

    init  // viewModelScope.launch { chargeRecorder.refreshPatterns(System.currentTimeMillis()) }; a Failure is already logged
    fun startRescan()                      // guard isRunning; on Success: refreshPatterns, markDone, RescanUi(false, resultText = ...)
                                           // on Failure: isRunning = false, errorText = RESCAN_FAILED_TEXT, card stays
    fun rename(id: Long, label: String)    // trim, blank -> return, take(MAX_CHARGE_LABEL_LENGTH), dao.setLabel
    fun dismiss(id: Long)                  // dao.dismiss
}
```
`RESCAN_FAILED_TEXT = "Could not read your messages. Check the SMS permission and try again."`.

### Screen look (no design file; copy the Transaction screen's language)
- **Root**: `Column(Modifier.fillMaxSize())`, `colorScheme.background` (the app Scaffold's default).
- **Top bar**: as task 11's `DetailView`: a Row with padding start/end 12, top 4, bottom 8. A 44dp circle
  back button holds `LineIcons.ChevronLeft` 22dp in `primary`, `contentDescription = "Back"`. The title
  "Recurring charges" is `titleMedium`, centred with `weight(1f)` and `TextAlign.Center`. A 44dp `Spacer`
  on the right keeps the title centred.
- **Body**: `LazyColumn(weight(1f))`, padding horizontal 20, top 8, bottom 20, `spacedBy(16.dp)`:
  1. When `monthlyTotalText != null`: that text in `titleMedium` `onSurface`.
  2. When `rescan.isVisible`, the rescan card. It is white, with a 1dp `outlineVariant` border, radius 18
     and padding 16, `spacedBy(8.dp)`. It holds "Find past notices" in `titleSmall`, then "E-Mandate and
     SmartPay notices were skipped before this screen existed. Read your messages once to find them." in
     `bodyMedium` `onSurfaceVariant`. Then a `Button` with `CircleShape`, `heightIn(min = 44.dp)` and the
     primary colours: "Read messages", or "Reading…" with `enabled = false` while running. Then
     `errorText` in `bodyMedium` `colorScheme.error` when set.
  3. When `resultText != null`: it in `labelSmall` `onSurfaceVariant`. This is the on-device coverage count.
  4. When there are rows: `ChargeList`. With no rows and no rescan card: "No recurring charges found yet."
     in `bodyMedium` `onSurfaceVariant`, centred.
- **ChargeList**: built like `DayCard`'s card: white, a 1dp `outlineVariant` border, radius 18. Between
  rows sits a 1dp `LocalExtraColors.current.divider` with `padding(start = 16.dp)`. A row is
  `heightIn(min = 64.dp)`, `clickable` (it opens `LabelDialog`), padding horizontal 16 and vertical 12.
  - Left (`weight(1f)`, `spacedBy(2.dp)`): the label in `titleSmall` `onSurface`, 1 line, ellipsis. Then
    `metaLine` in `labelSmall` `onSurfaceVariant`.
  - Right (`horizontalAlignment = End`): `amountText` (`formatRupees`, unsigned: a charge is not a row in
    the log) in `tabularStyle(titleSmall)` `onSurface`. Then `priceChangeText` in `labelSmall`
    `colorScheme.error` (the WARNING token) when not null.
- **LabelDialog**: a Material3 `AlertDialog` titled "Name this charge". The text slot holds an
  `OutlinedTextField` (single line, starting from the row's `label`). Under it is a `TextButton` "Not
  recurring" in `colorScheme.error`, which calls `dismiss(id)` and closes the dialog. The confirm button
  is "Save" (disabled while blank) and calls `rename`. The dismiss button is "Cancel".
- **RecurringScreen** builds the ViewModel with `viewModelFactory { initializer { ... } }` from
  `ExpenseTrackerApp.container`, as `ChatScreen` does. Signature: `@Composable fun RecurringScreen(onBack: () -> Unit)`.
  It holds the dialog target as `var editing by remember { mutableStateOf<ChargeRowText?>(null) }`.

### Tests
`RecurringTextTest`:
- `priceChangeReadsOldThenNew`: previous 5900, amount 13900 gives `"₹59 → ₹139"`. With no previous it gives null.
- `aFutureDueDateIsShownAsIs`.
- `aPastMonthlyDateRollsToTheNextMonth`: base 5 Nov, today 20 Dec gives 5 Jan.
- `theThirtyFirstDoesNotDrift`: base 31 Jan, today 1 Apr gives 30 Apr. The candidates come from the base,
  so March is 31, not 28.
- `aPastUnknownCadenceHasNoNextDate`.
- `withoutADueDateTheLastNoticeIsTheBase`.
- `metaLineJoinsCadenceDateAndSource`: gives `"Monthly · next 5 Jan · Bank notice"`, and `"Repeated payments"` for PATTERN.
- `listSortsSoonestFirstAndNullsLast`.
- `monthlyTotalCountsOnlyMonthly`: 13900 + 150000 monthly + 99900 yearly gives `"About ₹1,639 a month"`. With
  no monthly charges it gives null.
- `rescanResultTextReadsTheCounts`.

`RecurringViewModelTest` (`Dispatchers.setMain(UnconfinedTestDispatcher())` as in `TransactionsViewModelTest`;
fakes from `RecurringFakes.kt`; a real `ChargeRecorder` and `NoticeRescanner` over them):
- `theRescanCardIsHiddenWhenAlreadyDone`.
- `aSuccessfulRescanHidesTheCardAndRemembersIt`: `rescan.value.isVisible == false`, `resultText` is set,
  `flag.done == true`, and the rows hold the Spotify charge.
- `aFailedRescanKeepsTheCardAndShowsWhy`: `errorText` is set, `isVisible` is true, and `flag.done` is false.
- `renameTrimsAndConfirms`: `"  YouTube Premium  "` gives label `"YouTube Premium"` and `isLabelConfirmed`.
- `aBlankRenameIsIgnored`.
- `dismissRemovesTheRow`: `list.value.rows` no longer holds it, and the DAO row is `isDismissed`.

### Done when
- [ ] Build and tests green. The screen compiles but nothing navigates to it yet (it is hidden, not stubbed).
- [ ] No `Color(`, no named `Color.X`, no hardcoded `₹` formatting outside `formatRupees`.
- [ ] New files are 20-200 lines.

---

## Unit 5 - Wiring

### Files
```
main  core/nav/AppNavHost.kt                         EDIT  route, destination, one menu item, one set entry
```

```kotlin
object Routes {
    // ...existing constants unchanged...
    const val RECURRING: String = "recurring"
}

private const val RECURRING_LABEL: String = "Recurring charges"
```
- Add `Routes.RECURRING` to `ROUTES_WITHOUT_TABS`, so no tabs show under the screen's own back arrow.
- Add the second line to `chatMenuItems`, under the Tag summary line:
```kotlin
    ChatMenuItem(RECURRING_LABEL) { navController.navigate(Routes.RECURRING) { launchSingleTop = true } },
```
- Add the destination:
```kotlin
            composable(Routes.RECURRING) { RecurringScreen(onBack = { navController.popBackStack() }) }
```
- Import `com.aryan.expensetracker.feature.recurring.RecurringScreen`.

### Done when
- [ ] Build and tests green. `git diff --stat` for this unit lists only `AppNavHost.kt`.
- [ ] Chat ⋮ shows "Tag summary", then "Recurring charges". The new item opens the screen, Back returns to
      Chat, and no tabs show on the Recurring screen.
- [ ] `git status --porcelain app/schemas` is empty.

---

## On-device check (the builder repeats this to the user in its report)

The templates were written without the real messages, so only the phone can prove coverage.
1. Install the final build. Open Chat, then ⋮, then **Recurring charges**, then **Read messages**.
2. The line under the card reads, for example,
   `Read 3210 bank messages · 31 notices understood · E-Mandate! 20/20 · SmartPay Scheduled 12/11 · Upcoming mandate 9/0`.
   - Each `marker seen/parsed` pair counts messages whose most specific notice marker is that one, and how
     many of them a notice template read.
   - `E-Mandate!` or `SmartPay Scheduled` with parsed below seen means that real shape is partly missed.
     `Upcoming mandate`, `will be deducted` and `will auto-debit` may be reminders with no amount or payee,
     so a low parsed count there is not necessarily a miss.
   - Report the numbers, never the messages. The same counts are in logcat: `adb logcat -d -s NoticeRescanner`.
3. Expected from what the user already confirmed: Spotify at ₹139 with "₹59 → ₹139", KotakMF ₹1,500
   monthly, and Google Play ₹89 (rename it, e.g. "YouTube Premium").
4. If templates are fixed later, bump `AppConfig.NOTICE_RESCAN_VERSION`. The card comes back once and the
   rescan re-reads safely (decision 4).

## Out of scope (do not build)

- Balance parsing and `balance_snapshots` (phase 6), the Filters sheet (phase 7), chat parsing (phase 3),
  and chat tools that answer "what are my subscriptions".
- Any schema change, and any edit to `TransactionDao`, `FakeTransactionDao`, `PipelineFakes.kt`, `InboxReader.kt`.
- Reminders or notifications before a due date. Editing amount, cadence or date by hand. A list of dismissed
  charges or an undo for "Not recurring".
- Price-change detection from the pattern signal alone (patterns never re-price).
- Deriving cadence from the gap between notices (each template states its cadence).
- Adding date formats to `BANK_DATE_FORMATS`.
- Any test that reads `samples.json`.
- An entry point from the Tag summary screen.

## Open questions (each has a default; the builder uses the default unless the user says otherwise)

1. **Cadence of a notice.** Both templates say MONTHLY. A yearly e-mandate would show a wrong next date.
   Default: **MONTHLY**. If the device check shows yearly mandates, add a template with `"cadence": "YEARLY"`.
2. **Notice date formats.** If real notices write dates as `05 Jan 2027`, `dueAt` is null and the next date
   rolls from the notice's arrival. Default: **do not add formats** until the user reports the shape.
3. **Notice payee vs debit payee.** `KotakMF` (notice) and a debit's `KOTAK MAHINDRA ...` normalize
   differently, so a PATTERN row can sit beside the NOTICE row. Default: **accept**. The user taps "Not
   recurring" on the duplicate.
4. **How long the "₹59 → ₹139" flag shows.** Default: **until the next price change**. Alternative: hide it
   after N days, using `amountChangedAt` (no schema change needed).
5. **Two subscriptions at one payee when one changes price** (e.g. two Google Play charges, one moves from
   ₹89 to ₹99). By decision 5 this becomes a new row, and the old ₹89 row keeps aging. Default: **accept**.
6. **Loosening the capture gate** with `deducted`, `auto-debit`, `e-mandate`. Default: **yes** (unit 2).
   Without it, live notices that carry no money word never reach the pipeline. The rescan does not need it.
7. **Where the screen is reached.** Default: **Chat ⋮ menu only**. The roadmap also allows the Tag summary.
   Adding it there later is one more callback.
8. **The monthly total** counts MONTHLY charges only, not weekly or yearly ones converted to a month.
   Default: **as specified**.
9. **The rescan runs in `viewModelScope`.** Leaving the screen cancels it and it can be re-run. Default:
   **accept**. A WorkManager job would be overkill for a one-off read of a few thousand rows.
10. **"Not recurring" has no extra confirm step**, although it hides the charge for good: dismissed rows
    are still matched and there is no restore. Default: **no extra confirm**. Opening the dialog and choosing
    "Not recurring" is already a deliberate second tap. Alternative: a confirm dialog, like task 11's Delete.
