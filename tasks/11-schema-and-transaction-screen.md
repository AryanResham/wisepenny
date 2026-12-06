# Task 11 - One schema migration + Transaction view/edit (roadmap phase 2)

## Review amendments (BINDING)

A plan review against the real code (branch `v2-rework`, HEAD `f8d2baa`). These override anything below that
disagrees. Everything not listed here was checked and holds: file paths, class and DAO shapes, the
`TransactionEntity` construction sites (only `MessagePipeline.newRow`, `stubTransaction`, `testRow`,
`AutoTaggerTest`, all named-argument, so they compile on the new defaults), the frozen template ids
(match `templates.json` and `AppConfig`), the migration SQL against what Room 2.8.2 generates from the new
entities (column order, `NOT NULL`, `DEFAULT`, index names, `PRIMARY KEY` forms), `FakeTransactionDao` as the
only `TransactionDao` implementer besides Room, and "no hex outside `DesignTokens.kt`".

**Should-fix**

- **A1 (unit 1) - 3.json can silently go stale.** `room.schemaLocation` is a plain KSP arg, not a declared
  task output, and `gradle.properties` sets `org.gradle.caching=true`. A cache hit on `kspDebugKotlin` does
  not rewrite `app/schemas/.../3.json`, so `MigrationSchemaTest` could compare the migration against an old
  export and pass. Fix: after the last entity edit, run `gradlew.bat :app:kspDebugKotlin --rerun`, then
  confirm with the "How to check 3.json against 2.json" diff, and commit 3.json from that run. If 3.json is
  ever deleted to regenerate it, use `--rerun` too.
- **A2 (unit 1) - entity defaults must be literals.** `@ColumnInfo(defaultValue = "'${AppConfig.TYPE_SPENT}'")`
  ties schema history to a constant that can be renamed later, which then fails Room's validation on open.
  The snippet is already changed to `"'SPENT'"` and `"'SMS'"`. Keep `0` for the booleans.
- **A3 (unit 1) - `indices` key is absent for tables with no index.** `2.json` has no `indices` for
  `payee_rules` and `processed_messages`; `month_balances` will not have one either. `getValue("indices")`
  throws, which would fail tests 2 and 5 of `MigrationSchemaTest`. The test text is amended: read it
  nullable and treat a missing key as empty.
- **A4 (unit 2) - `MessagePipelineTest` has no inline credit or card message.** The only inline body is
  `sentMessage(...)` (`upi_sent`); the real corpus is gitignored and must not be opened. Use these literals,
  which match `templates.json`. Their dates are fixed, so do not reuse them for a supersede/dedup test (those
  use `sentMessage`, whose date is today):
  - card: `"Spent Rs.250.00 From HDFC Bank Card x1234 At Some Shop On 2026-12-05:10:30:00"`
    (template `card_spent`, expects `method == "Card"`).
  - credit: `"HDFC Bank: Rs.600.00 credited to a/c XX0904 on 05-12-26 by a/c linked to VPA ravi@okhdfc (UPI Ref No 123456789012)"`
    (template `upi_credit`, direction CREDIT, expects `type == RECEIVED`, `method == "UPI"`).
  - model-read row: keep using `message()` with `A_MODEL_TRANSACTION` (`templateId == null`, `method == null`).
  - The superseded-row test reuses `sentMessage` twice, exactly like `aReplaceKeepsTheUsersOwnDecision`, with
    `.copy(type = TYPE_TRANSFER, tag = "Travel", description = "work trip")` instead of the tag-only copy.
- **A5 (unit 2) - missing imports the snippets do not show** (the build fails without them): `PipelineFakes.kt`
  needs `AppConfig`; `LogFilters.kt` needs `feature.common.sumSpentPaise`; `TransactionsViewModel.kt` needs
  `sumSpentPaise` and `sumReceivedPaise`; `SpendingCard.kt` and `TransactionRow.kt` swap
  `formatSignedRupees` for `formatTypedRupees`, and `TransactionRow.kt` swaps `amountColor` for
  `amountColorForType`; `AgentTools.kt` needs `spentPaiseOf`. Remove imports a file no longer uses.
- **A6 (unit 4) - `ChoicePills` snippet omits `PillChip`'s third parameter.** `PillChip(label, isSelected,
  onClick)` has a required `onClick`. Each chip is
  `PillChip(option, option == selected) { onPick(if (option == selected) null else option) }`.
  `FlowRow` needs `@OptIn(ExperimentalLayoutApi::class)` on `ChoicePills`, as `TagPicker` already has.
- **A7 (unit 4) - view and edit mode need a root Column.** `DetailView` and `DetailEdit` each start with
  `Column(Modifier.fillMaxSize())` holding top bar, `weight(1f)` body and (view mode) the Edit bar; without it
  `weight(1f)` has no parent and the Edit bar is not pinned to the bottom. The `AmountField("Amount (₹)",
  form.amountText)` line in `DetailEdit` is shorthand: the call passes the third `onChange` argument like the
  other fields.
- **A8 (RULEBOOK section 8) - needs the user's yes, not a builder's judgement.** Section 8 allows unit tests
  only for money, the SMS filter, pipeline logic and pure display functions. This task also adds
  `Migration2To3Test`, `MigrationSchemaTest` (reads the exported JSON), `EditFormTest` (input parsing) and
  `TransactionDetailViewModelTest` (a ViewModel test, which `TransactionsViewModelTest` already sets a
  precedent for). They are what decision 2 rests on, so they stay in scope, but the user should confirm the
  RULEBOOK section 8 list is widened to cover them. A review cannot edit RULEBOOK; if the user declines, drop
  only the two Migration tests and keep the manual 3.json diff.

**Nits**

- **A9 (unit 4)** Done-when "every new file is 20-200 lines": `DetailEdit.kt` (top bar, nine form items, two
  data classes) can pass 200. RULEBOOK allows 300 when a split would read worse; treat 300 as the ceiling
  for that one file. Do not split it into a sub-folder (decision 15).
- **A10 (unit 5)** Use `navController.navigate(Routes.transactionDetail(id)) { launchSingleTop = true }` so a
  double tap on one row cannot stack two detail screens.
- **A11 (unit 2)** `"Bank · added by you"` is written twice (`SOURCE_MANUAL` in `RowText.kt`,
  `SOURCE_MANUAL_BANK` in `DetailText.kt`). Fine as two private constants; if a builder prefers one, put it in
  `AppConfig` and delete both.
- **A12 (unit 3 tests) - SHOULD-FIX, unit 3 goes red without it.** `FakeTransactionDao.observeById` is
  `flowOf(...)`: it emits once and never re-emits after `update`, so `viewModel.row.value` stays the row as it
  was when the ViewModel was built, and `save()` computes `ruleChangeFor(before, after)` from that stale
  `before`. Rules for `TransactionDetailViewModelTest`: insert the row before building the ViewModel; do ONE
  `startEdit` / change / `save` per ViewModel (never tag, then clear, in the same ViewModel); assert on
  `transactionDao.rows` and the rule DAO, never on `viewModel.row.value` after a save. The "clearing the tag"
  test therefore seeds the row already tagged `"Food"` and
  `FakePayeeRuleDao(listOf(PayeeRuleEntity("SWIGGY", "Food", 0L)))`, builds the ViewModel, then does a single
  `startEdit`, clears the tag, `save`, and asserts `autoTagger.tagFor("SWIGGY", 45000)` is not `Food` and the
  stored row's tag is null.
- **A15 (unit 2)** The `DisplayFormat.kt` line "keep `amountColor(direction)`, chat still uses it" is wrong:
  only `TransactionRow` and the single-row `TagSheet` call it, and chat does not. Keep the function anyway
  (`DisplayFormat.kt` is not in unit 5's file list, so deleting it would break the "touch only the listed files"
  rule); it becomes unused after unit 5, which is accepted.
- **A16 (unit 2 tests)** The existing `RowTextTest.metaLineJoinsMethodSourceAndTime` has a `card_spent` case as
  well as the `upi_sent` one. The card case needs `method = AppConfig.METHOD_CARD`, the UPI case
  `method = AppConfig.METHOD_UPI`, and the null case `method = null`; `templateId` no longer drives the line.
- **A17 (unit 1 tests)** `MigrationSchemaTest` resolves the schema directory with the same two-path fallback
  `ExtractionFixtures.realTemplates()` uses (`schemas/<db>` then `app/schemas/<db>`), so running from the
  project root or an IDE does not fail with a misleading "missing 3.json".
- **A13 (header)** "last commit `09e4ac6`" is task 10's last code commit; `HEAD` is `f8d2baa`, a docs-only
  commit on top. Same code.
- **A14 (unit 3)** `parseAmountToPaise` accepts exponent text such as `1e3` (it is `BigDecimal`). Harmless
  for a text field; no change.

---

Read `RULEBOOK.md` first, then `tasks/ROADMAP.md` (phase 2, and skim phases 3-7 so you know why each
column exists). Design: `design-handoff/version 2/HANDOFF.md` (section 5 "Transaction view + edit"),
`design-handoff/version 2/screens/Txn.dc.html` (markup reference for every number below) and
`design-handoff/version 2/pics/Transaction view + edit.png`. `design-handoff/` is untracked: read it from
the main checkout `C:\Users\ADMIN\Desktop\project`, never edit it.

Depends on task 10 being merged and green (branch `v2-rework`, last commit `09e4ac6`).

Paths below are relative to `app/src/main/java/com/aryan/expensetracker/` (main) and
`app/src/test/java/com/aryan/expensetracker/` (test), unless they start with `app/`.

## BINDING decisions (these override anything below that seems to disagree)

1. **One migration, forever.** This task adds every column and table phases 2-7 need. No later phase
   migrates again. If a later phase finds a missing column, it stops and asks; it does not migrate.
2. **`fallbackToDestructiveMigration` is removed.** From this task on, a schema mismatch is a crash, not a
   wipe. That is why unit 1 has a schema test that compares the migration SQL against Room's own export.
3. **`direction` is the bank's fact and is never edited.** `findByReference` dedupes superseding SMS on
   `direction`; editing it would duplicate the next message for that purchase. The user's view of a row is
   the new `type` column. **Every total, chip, sign and colour reads `type`, never `direction`.**
4. **Spent** = sum over rows with `type = 'SPENT'` of `yourSharePaise ?: amountPaise`.
   **Received** = sum over rows with `type = 'RECEIVED'` of `amountPaise`. `TRANSFER` rows count as
   neither. The canonical SQL expression, for phases 4 and 7, is
   `CASE WHEN type = 'SPENT' THEN COALESCE(yourSharePaise, amountPaise) ELSE 0 END`.
5. **Pipeline-created rows** set `type` from `direction` (CREDIT gives RECEIVED, anything else SPENT),
   `method` from `templateId` via `methodLabelOf` (the `AppConfig` id sets), and `entrySource = 'SMS'`.
   `MessagePipeline.correct()` uses `copy()`, so a user's type/tag/description survive a superseding SMS.
6. **Cash and manual rows** (created from phase 3 on) store `rawMessage = ""` and
   `messageHash = "manual-<uuid>"` to satisfy the unique index. Those columns stay NOT NULL.
7. **Row tap opens `transaction/{id}`.** The single-row tag sheet (`TagSheet`) and `tagOne` are deleted.
   Long-press bulk tagging, `BulkTagSheet` and bulk undo stay exactly as they are.
8. **Tagging from the edit screen keeps the learning loop**: a new tag upserts the payee rule, a cleared
   tag deletes it, exactly as `tagOne` did.
9. **The raw SMS stays reachable.** View mode shows a collapsed "Original SMS" card for SMS rows. It is not
   in the design; RULEBOOK keeps `rawMessage` "so a row can be checked against what actually arrived", and
   the tag sheet that showed it is going away.
10. **Hidden, not stubbed.** Not built in this task, and not shown: the "Matched from your note" card and
    "Open in chat" (nothing sets `chatMessageId` until phase 3), the Cash and Bank chips, the Cash column,
    the scope pill (see decision 11). Delete is built but only appears for cash/manual rows, which phase 3
    starts creating.
11. **Cash/Bank chips, Cash column and scope pill are deferred to phase 3.** Nothing in this phase can
    create a cash row, so an `EXISTS` flow would always be false and its UI unverifiable. Phase 3 adds them
    in the same change that first writes a cash row. The hand-off notes are at the end of this file.
12. **No migration-time cleverness.** Plain `ALTER TABLE ... ADD COLUMN`, two `UPDATE`s, `CREATE TABLE`,
    `CREATE INDEX`. No table rebuild, no foreign keys. New tables use a unique index only where a duplicate
    is impossible by construction (one row per SMS hash).
13. **The phone gets only the final build of this task.** Unit 1 alone would save new credits as SPENT
    (pipeline is fixed in unit 2). Never install an intermediate unit's APK. Before installing the final
    one, follow "Device safety" to the letter.
14. **New colour.** The design's Delete red `#9A2F1F` is not a token yet. It becomes `DesignTokens.DANGER`
    and `LocalExtraColors.current.danger`. No other new colour. The note-quote fill `#F6F8EC` belongs to
    phase 3 and is not added now.
15. All new screen files live in `feature/transactions/`. A subfolder would break the 2-level nesting rule.

## Goal

Move the database from version 2 to 3 once, without losing a single tag, with every column and table
the rest of the roadmap needs. Make every total honour transfers and "your share". Give each row a
Transaction screen: a view of everything known about it and an edit mode for amount, type (Spent /
Received / Transfer with direction), description, tag, paid via, date and time.

## In scope

- `Migration(2, 3)`, five new entities, eight new `transactions` columns, `DATABASE_VERSION = 3`,
  destructive fallback removed, `app/schemas/.../3.json` generated and committed.
- Totals, Log chips, day totals, row sign/colour and the chat tools switched to `type` and share.
- Pipeline writes `type`, `method`, `entrySource`.
- Route `transaction/{id}`, view mode, edit mode, delete for cash/manual rows, ViewModel, pure functions.
- Row tap opens the screen; single-row tag sheet removed.

## Out of scope (do not build)

- Anything that creates a cash or manual row (phase 3), chat persistence (phase 3), DAOs for the new
  tables (each phase adds its own DAO next to its feature).
- Cash/Bank chips, Cash column, scope pill, `observeHasCash` (phase 3, see the end of this file).
- "Matched from your note", "Open in chat" (phase 3). Tag summary (4). Recurring (5). Balances (6).
  Filters sheet (7).
- Auto-typing `atm_withdrawal` rows as transfers (open question 1).
- Changing `ChatViewModel`'s proposal card, which still signs by `direction` via `formatPaise`.
- Any instrumented or UI test.

## Work units

| Unit | What | Depends on |
|---|---|---|
| 1 | Schema + migration only: entities, `Migration2To3.kt`, `AppContainer`, schema test | - |
| 2 | Totals by `type` + share, pipeline fields, chat tools, Log row sign/pill | 1 |
| 3 | Transaction screen pure functions, ViewModel, `observeById` | 2 |
| 4 | Transaction screen composables (built, not yet reachable) | 3 |
| 5 | Wiring: route, row tap, bottom bar, delete the single-row tag sheet and `tagOne` | 4 |

Sequential, one unit at a time in the main checkout. Every unit must leave `gradlew.bat assembleDebug`
and `gradlew.bat test` green. Touch only the files the unit lists.

---

## Unit 1 - Schema and migration

### Files
```
main  core/config/AppConfig.kt                   EDIT  DATABASE_VERSION = 3 + type/entry/method/transfer constants
main  core/db/entity/TransactionEntity.kt        EDIT  eight new fields with defaults
main  core/db/entity/MonthBalanceEntity.kt       NEW   phase 6
main  core/db/entity/ChatMessageEntity.kt        NEW   phase 3
main  core/db/entity/ChatItemEntity.kt           NEW   phase 3
main  core/db/entity/RecurringChargeEntity.kt    NEW   phase 5
main  core/db/entity/BalanceSnapshotEntity.kt    NEW   phase 6
main  core/db/AppDatabase.kt                     EDIT  five entities added to the list
main  core/db/Migration2To3.kt                   NEW   the statements + the Migration object
main  core/AppContainer.kt                       EDIT  addMigrations, fallback removed
app/schemas/com.aryan.expensetracker.core.db.AppDatabase/3.json   GENERATED by the build; commit it
test  core/db/Migration2To3Test.kt               NEW   frozen ids, defaults on NOT NULL adds
test  core/db/MigrationSchemaTest.kt             NEW   migration SQL vs Room's exported 3.json
```

### AppConfig.kt (add; change `DATABASE_VERSION` from 2 to 3)
```kotlin
// what a row is to the user; the bank's direction never changes, this does
const val TYPE_SPENT: String = "SPENT"
const val TYPE_RECEIVED: String = "RECEIVED"
const val TYPE_TRANSFER: String = "TRANSFER"

// a transfer moves money between the account and the wallet and is never spending
const val TRANSFER_BANK_TO_CASH: String = "BANK_TO_CASH"
const val TRANSFER_CASH_TO_BANK: String = "CASH_TO_BANK"

// where a row came from: a bank sms, or a cash entry typed in chat
const val ENTRY_SMS: String = "SMS"
const val ENTRY_CASH: String = "CASH"

// how the money moved; the first two are derived from templateId, the rest are picked by the user
const val METHOD_UPI: String = "UPI"
const val METHOD_CARD: String = "Card"
const val METHOD_BANK_TRANSFER: String = "Bank transfer"
const val METHOD_CASH: String = "Cash"
val PAYMENT_METHODS: List<String> = listOf(METHOD_UPI, METHOD_CARD, METHOD_BANK_TRANSFER, METHOD_CASH)

const val DATABASE_VERSION: Int = 3
```

### TransactionEntity.kt (append after `messageHash`; keep everything above unchanged)
Every field has a Kotlin default equal to its database default, so `stubTransaction`, `testRow`,
`AutoTaggerTest` and `MessagePipeline.newRow` still compile untouched in this unit.
**Only NOT NULL columns get `defaultValue`.** A nullable column gets no `defaultValue` at all; writing
`defaultValue = "NULL"` makes Room's validation fail.
```kotlin
    // SPENT / RECEIVED / TRANSFER: the user's view of the row; totals read this, never direction
    @ColumnInfo(defaultValue = "'SPENT'") val type: String = AppConfig.TYPE_SPENT,
    // BANK_TO_CASH / CASH_TO_BANK when type is TRANSFER, null otherwise
    val transferDirection: String? = null,
    @ColumnInfo(defaultValue = "'SMS'") val entrySource: String = AppConfig.ENTRY_SMS,
    // a bank entry the user added with no sms behind it, such as a cheque
    @ColumnInfo(defaultValue = "0") val isManual: Boolean = false,
    // one of AppConfig.PAYMENT_METHODS, or null when nothing says how it was paid
    val method: String? = null,
    @ColumnInfo(defaultValue = "0") val isApprox: Boolean = false,
    // null means the whole amount is the user's own spend
    val yourSharePaise: Long? = null,
    val chatMessageId: Long? = null,
```
Imports: `androidx.room.ColumnInfo`, `com.aryan.expensetracker.core.config.AppConfig`.
The `defaultValue` strings are literals on purpose (amendment A2): they are schema history, like the
migration SQL, and must not follow an `AppConfig` rename.

### New entities
No `defaultValue` anywhere in the new tables: they start empty, so the database needs no defaults.
Kotlin defaults are fine. Booleans become `INTEGER NOT NULL`.

```kotlin
// one row per month for the optional compare-with-balances screen; null = not filled in (phase 6)
@Entity(tableName = "month_balances")
data class MonthBalanceEntity(
    @PrimaryKey val month: String, // "2026-12"
    val bankStartPaise: Long? = null,
    val bankNowPaise: Long? = null,
    val cashStartPaise: Long? = null,
    val cashNowPaise: Long? = null,
    val updatedAt: Long,
)
```
```kotlin
// one chat bubble, the user's or the bot's; history survives a restart (phase 3)
@Entity(tableName = "chat_messages")
data class ChatMessageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val role: String,              // USER / BOT
    val mode: String? = null,      // LOG / ASK / REDATE for a user message, null for the bot
    val text: String,
    val createdAt: Long,
    val replyToId: Long? = null,
    val parseJson: String? = null, // the LOG call's ParsedNote, verbatim
    val noteDate: String? = null,  // yyyy-MM-dd the note's entries are dated to
    val previousNoteDate: String? = null, // set by REDATE, for "moved from 2 Dec"
)
```
```kotlin
// one parsed item of a LOG note, kept whole so its card redraws after a restart (phase 3)
@Entity(tableName = "chat_items", indices = [Index("messageId"), Index("transactionId")])
data class ChatItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val messageId: Long,
    val position: Int,
    val resolution: String,        // MATCHED / CASH / BANK / SKIPPED / ASKING
    val transactionId: Long? = null,
    val amountPaise: Long,
    val direction: String,         // DEBIT / CREDIT
    val description: String,
    val tag: String? = null,
    val methodHint: String? = null,
    val isApprox: Boolean = false,
    val yourSharePaise: Long? = null,
    val itemDate: String? = null,  // yyyy-MM-dd when the item overrides the note date
    val candidateIdsJson: String? = null, // "[12,15]" for an ambiguous match the user must pick from
    val previousTag: String? = null,      // what a match overwrote, so Undo works after a restart
    val previousDescription: String? = null,
    val isUndone: Boolean = false,
    val itemJson: String? = null,  // the raw ParsedItem, an escape hatch so phase 3 never migrates
)
```
```kotlin
// a charge that repeats, from a bank advance notice or a same-payee pattern (phase 5)
@Entity(tableName = "recurring_charges", indices = [Index("payeeNormalized")])
data class RecurringChargeEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val payeeNormalized: String,   // not unique: one "GOOGLE PLAY" can carry two subscriptions
    val label: String,
    val amountPaise: Long,
    val previousAmountPaise: Long? = null, // kept on a price change, shown as "₹59 → ₹139"
    val amountChangedAt: Long? = null,
    val cadence: String,           // MONTHLY / WEEKLY / YEARLY / UNKNOWN
    val nextDueAt: Long? = null,
    val lastSeenAt: Long,          // a notice dated at or before this is ignored, so a rescan is idempotent
    val source: String,            // NOTICE / PATTERN
    val isLabelConfirmed: Boolean = false,
    val isDismissed: Boolean = false,
    val createdAt: Long,
)
```
```kotlin
// the balance a bank sms reported; fills the bank start/now figures on the balances screen (phase 6)
@Entity(
    tableName = "balance_snapshots",
    indices = [Index(value = ["messageHash"], unique = true), Index("observedAt")],
)
data class BalanceSnapshotEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val messageHash: String,       // one snapshot per sms, so a rescan inserts nothing twice
    val accountTail: String? = null,
    val balancePaise: Long,
    val observedAt: Long,
    val capturedAt: Long,
)
```
The value lists in the comments (USER/BOT, MATCHED/..., MONTHLY/...) become `AppConfig` constants in the
phase that first writes them. Do not add them now.

### AppDatabase.kt
Add `MonthBalanceEntity::class, ChatMessageEntity::class, ChatItemEntity::class,
RecurringChargeEntity::class, BalanceSnapshotEntity::class` to `entities`. No new DAO accessors.

### Migration2To3.kt
The template ids are **frozen literals**: a migration is history and must not change if `AppConfig`
does later. `Migration2To3Test` proves they match `AppConfig` today.
```kotlin
package com.aryan.expensetracker.core.db

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

// the template ids as they stood when this migration was written; frozen because migrations are history
val FROZEN_UPI_TEMPLATE_IDS: List<String> = listOf(
    "upi_sent", "upi_debit_vpa", "money_transfer", "upi_credit", "credit_alert", "upi_mandate",
)
val FROZEN_CARD_TEMPLATE_IDS: List<String> = listOf("card_spent")

private fun sqlList(ids: List<String>): String = ids.joinToString(", ") { "'$it'" }

// every statement copies Room's own createSql from 3.json; MigrationSchemaTest fails if one drifts
val MIGRATION_2_3_STATEMENTS: List<String> = listOf(
    "ALTER TABLE `transactions` ADD COLUMN `type` TEXT NOT NULL DEFAULT 'SPENT'",
    "ALTER TABLE `transactions` ADD COLUMN `transferDirection` TEXT",
    "ALTER TABLE `transactions` ADD COLUMN `entrySource` TEXT NOT NULL DEFAULT 'SMS'",
    "ALTER TABLE `transactions` ADD COLUMN `isManual` INTEGER NOT NULL DEFAULT 0",
    "ALTER TABLE `transactions` ADD COLUMN `method` TEXT",
    "ALTER TABLE `transactions` ADD COLUMN `isApprox` INTEGER NOT NULL DEFAULT 0",
    "ALTER TABLE `transactions` ADD COLUMN `yourSharePaise` INTEGER",
    "ALTER TABLE `transactions` ADD COLUMN `chatMessageId` INTEGER",
    "UPDATE `transactions` SET `type` = 'RECEIVED' WHERE `direction` = 'CREDIT'",
    "UPDATE `transactions` SET `method` = CASE " +
        "WHEN `templateId` IN (${sqlList(FROZEN_UPI_TEMPLATE_IDS)}) THEN 'UPI' " +
        "WHEN `templateId` IN (${sqlList(FROZEN_CARD_TEMPLATE_IDS)}) THEN 'Card' " +
        "ELSE NULL END",
    "CREATE TABLE IF NOT EXISTS `month_balances` (`month` TEXT NOT NULL, `bankStartPaise` INTEGER, " +
        "`bankNowPaise` INTEGER, `cashStartPaise` INTEGER, `cashNowPaise` INTEGER, " +
        "`updatedAt` INTEGER NOT NULL, PRIMARY KEY(`month`))",
    "CREATE TABLE IF NOT EXISTS `chat_messages` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
        "`role` TEXT NOT NULL, `mode` TEXT, `text` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, " +
        "`replyToId` INTEGER, `parseJson` TEXT, `noteDate` TEXT, `previousNoteDate` TEXT)",
    "CREATE TABLE IF NOT EXISTS `chat_items` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
        "`messageId` INTEGER NOT NULL, `position` INTEGER NOT NULL, `resolution` TEXT NOT NULL, " +
        "`transactionId` INTEGER, `amountPaise` INTEGER NOT NULL, `direction` TEXT NOT NULL, " +
        "`description` TEXT NOT NULL, `tag` TEXT, `methodHint` TEXT, `isApprox` INTEGER NOT NULL, " +
        "`yourSharePaise` INTEGER, `itemDate` TEXT, `candidateIdsJson` TEXT, `previousTag` TEXT, " +
        "`previousDescription` TEXT, `isUndone` INTEGER NOT NULL, `itemJson` TEXT)",
    "CREATE INDEX IF NOT EXISTS `index_chat_items_messageId` ON `chat_items` (`messageId`)",
    "CREATE INDEX IF NOT EXISTS `index_chat_items_transactionId` ON `chat_items` (`transactionId`)",
    "CREATE TABLE IF NOT EXISTS `recurring_charges` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
        "`payeeNormalized` TEXT NOT NULL, `label` TEXT NOT NULL, `amountPaise` INTEGER NOT NULL, " +
        "`previousAmountPaise` INTEGER, `amountChangedAt` INTEGER, `cadence` TEXT NOT NULL, " +
        "`nextDueAt` INTEGER, `lastSeenAt` INTEGER NOT NULL, `source` TEXT NOT NULL, " +
        "`isLabelConfirmed` INTEGER NOT NULL, `isDismissed` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL)",
    "CREATE INDEX IF NOT EXISTS `index_recurring_charges_payeeNormalized` ON `recurring_charges` (`payeeNormalized`)",
    "CREATE TABLE IF NOT EXISTS `balance_snapshots` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
        "`messageHash` TEXT NOT NULL, `accountTail` TEXT, `balancePaise` INTEGER NOT NULL, " +
        "`observedAt` INTEGER NOT NULL, `capturedAt` INTEGER NOT NULL)",
    "CREATE UNIQUE INDEX IF NOT EXISTS `index_balance_snapshots_messageHash` ON `balance_snapshots` (`messageHash`)",
    "CREATE INDEX IF NOT EXISTS `index_balance_snapshots_observedAt` ON `balance_snapshots` (`observedAt`)",
)

// version 2 -> 3; room already wraps this in a transaction, so a failure leaves version 2 intact
val MIGRATION_2_3: Migration = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        for (statement in MIGRATION_2_3_STATEMENTS) db.execSQL(statement)
    }
}
```
**3.json wins.** Build once after writing the entities. Open the generated 3.json. If any `createSql`
(after replacing `${TABLE_NAME}` with the table name) differs from the string above, even in spacing,
copy Room's version into the list. `MigrationSchemaTest` enforces this. The column order inside a
`CREATE TABLE` follows the Kotlin field order, so keep the entity fields in the order shown.

### AppContainer.kt
```kotlin
    // a schema change migrates in place; there is no destructive fallback, so tags can never be wiped
    val database: AppDatabase = Room.databaseBuilder(
        context, AppDatabase::class.java, AppConfig.DATABASE_NAME
    ).addMigrations(MIGRATION_2_3).build()
```
Import `com.aryan.expensetracker.core.db.MIGRATION_2_3`. Delete the old "v1 data is disposable" comment.

### Tests
`Migration2To3Test` (pure, no Android):
- `FROZEN_UPI_TEMPLATE_IDS.toSet() == AppConfig.UPI_TEMPLATE_IDS` and
  `FROZEN_CARD_TEMPLATE_IDS.toSet() == AppConfig.CARD_TEMPLATE_IDS`.
- Every statement containing `ADD COLUMN` and `NOT NULL` also contains ` DEFAULT `.
- No statement contains `DROP`, `RENAME` or `FOREIGN KEY`.
- The method `UPDATE` contains every frozen id, quoted.

`MigrationSchemaTest` reads both exported schemas. Gradle runs unit tests with the module directory
(`app/`) as the working directory, and `gradlew test` runs KSP first, so 3.json exists by then.
```kotlin
private const val SCHEMA_DIR: String = "schemas/com.aryan.expensetracker.core.db.AppDatabase"
private const val TABLE_PLACEHOLDER: String = "\${TABLE_NAME}"

// the "entities" array of one exported schema, keyed by table name
private fun readEntities(version: Int): Map<String, JsonObject> {
    val file = File("$SCHEMA_DIR/$version.json")
    assertTrue("missing ${file.path}: build once so room exports it", file.exists())
    val database = Json.parseToJsonElement(file.readText()).jsonObject.getValue("database").jsonObject
    val entities = LinkedHashMap<String, JsonObject>()
    for (element in database.getValue("entities").jsonArray) {
        val entity = element.jsonObject
        entities[entity.getValue("tableName").jsonPrimitive.content] = entity
    }
    return entities
}
```
Tests (each a plain loop over the maps; `MIGRATION_2_3_STATEMENTS` is the list under test):
1. `every new table is created exactly as room exports it`: for each table in 3 and not in 2,
   `createSql.replace(TABLE_PLACEHOLDER, tableName)` is an element of the list.
2. `every index on a new table is created`: for those tables, each index's `createSql` with the
   placeholder replaced is an element of the list.
3. `every new transactions column is added with room's exact definition`: the field names of
   `transactions` in 3 minus those in 2 give the new columns. For each, exactly one statement starts with
   ``"ALTER TABLE `transactions` ADD COLUMN `$name` "``. Its text after `"ADD COLUMN "` is a substring of
   3.json's `transactions` `createSql`, followed by `,` or `)`. This proves type, NOT NULL and DEFAULT match.
4. `the number of add column statements equals the number of new columns`.
5. `tables that already existed are untouched`: for `payee_rules`, `pending_messages`,
   `processed_messages`, `createSql` and `indices` are equal in 2 and 3. For `transactions`, `indices` are
   equal. Read `indices` with `entity["indices"]` (nullable), never `getValue`: Room omits the key for a
   table with no index (`payee_rules`, `processed_messages`, `month_balances` have none). Tests 2 and 5 treat
   a missing key as an empty array.

### How to check 3.json against 2.json by hand (verifier, no phone)
`git diff --no-index app/schemas/com.aryan.expensetracker.core.db.AppDatabase/2.json app/schemas/com.aryan.expensetracker.core.db.AppDatabase/3.json`
must show exactly:
- `version` 2 -> 3, a new `identityHash` (in two places, including `setupQueries`).
- In `transactions`: `createSql` ends with
  ``, `type` TEXT NOT NULL DEFAULT 'SPENT', `transferDirection` TEXT, `entrySource` TEXT NOT NULL DEFAULT 'SMS', `isManual` INTEGER NOT NULL DEFAULT 0, `method` TEXT, `isApprox` INTEGER NOT NULL DEFAULT 0, `yourSharePaise` INTEGER, `chatMessageId` INTEGER)``.
  There are eight new `fields`, and the four NOT NULL ones carry `"defaultValue"`. No `''SPENT''`
  (double-quoted) anywhere. The `indices` are unchanged. Room's JSON writer may print an apostrophe as
  `'`; that is the same character, so read the checklist against the parsed value, not the raw bytes.
- Five new entities: `month_balances`, `chat_messages`, `chat_items`, `recurring_charges`,
  `balance_snapshots`, with the indices listed above.
- `payee_rules`, `pending_messages`, `processed_messages`: no change at all.

### Done when
- [ ] `AppConfig.DATABASE_VERSION == 3`; `fallbackToDestructiveMigration` appears nowhere under `app/src`
- [ ] `app/schemas/.../3.json` exists and matches the hand checklist above; 2.json is unchanged
- [ ] `MigrationSchemaTest` and `Migration2To3Test` pass
- [ ] No nullable new column has a `defaultValue`; every NOT NULL added column does
- [ ] No DAO, screen or pipeline file changed in this unit
- [ ] Build and tests green. **Do not install this APK** (decision 13)

---

## Unit 2 - Totals, pipeline fields, chat tools

### Files
```
main  feature/common/Spending.kt                 NEW   spentPaiseOf, receivedPaiseOf, the two sums
main  core/money/Money.kt                        EDIT  formatTypedRupees
main  feature/common/DisplayFormat.kt            EDIT  amountColorForType, formatFullDate
main  feature/transactions/LogFilters.kt         EDIT  chips and day spend by type; transfers never "untagged"
main  feature/transactions/RowText.kt            EDIT  meta line from method/entrySource; pillTagOf
main  feature/transactions/TransactionRow.kt     EDIT  sign, colour and pill by type
main  feature/transactions/SpendingCard.kt       EDIT  receivedText signs by type
main  feature/transactions/TransactionsViewModel.kt  EDIT  summary from the Spending sums
main  feature/transactions/TransactionDao.kt     EDIT  agent queries skip transfers
main  core/llm/AgentTools.kt                     EDIT  amount = share-or-amount, signed by type
main  pipeline/MessagePipeline.kt                EDIT  newRow sets type, method, entrySource
test  pipeline/PipelineFakes.kt                  EDIT  FakeTransactionDao mirrors the agent query change
test  feature/common/SpendingTest.kt             NEW
test  core/money/MoneyTest.kt                    EDIT
test  feature/transactions/LogFiltersTest.kt     EDIT
test  feature/transactions/RowTextTest.kt        EDIT
test  feature/transactions/TransactionsViewModelTest.kt  EDIT
test  core/llm/AgentToolsTest.kt                 EDIT
test  pipeline/MessagePipelineTest.kt            EDIT
```

### Spending.kt (feature/common, no Compose imports)
```kotlin
package com.aryan.expensetracker.feature.common

import com.aryan.expensetracker.core.config.AppConfig
import com.aryan.expensetracker.core.db.entity.TransactionEntity

// what a row adds to "spent": the user's share when split, nothing for received money or transfers
fun spentPaiseOf(row: TransactionEntity): Long {
    if (row.type != AppConfig.TYPE_SPENT) return 0L
    return row.yourSharePaise ?: row.amountPaise
}

// received is always the full amount: a share only ever splits a spend
fun receivedPaiseOf(row: TransactionEntity): Long {
    if (row.type != AppConfig.TYPE_RECEIVED) return 0L
    return row.amountPaise
}

fun sumSpentPaise(rows: List<TransactionEntity>): Long {
    var total = 0L
    for (row in rows) total += spentPaiseOf(row)
    return total
}

fun sumReceivedPaise(rows: List<TransactionEntity>): Long {
    var total = 0L
    for (row in rows) total += receivedPaiseOf(row)
    return total
}
```

### Money.kt (add; nothing existing changes)
```kotlin
// a row amount by the user's type: minus for spent, plus for received, bare for a transfer
fun formatTypedRupees(paise: Long, type: String): String {
    if (type == AppConfig.TYPE_RECEIVED) return "+${formatRupees(paise)}"
    if (type == AppConfig.TYPE_TRANSFER) return formatRupees(paise)
    return "$MINUS_SIGN${formatRupees(paise)}"
}
```

### DisplayFormat.kt (add; keep `amountColor(direction)`, chat still uses it)
```kotlin
// received money takes the accent; spent and transfers stay plain text, as in Txn.dc.html
@Composable
fun amountColorForType(type: String): Color =
    if (type == AppConfig.TYPE_RECEIVED) MaterialTheme.colorScheme.tertiary
    else MaterialTheme.colorScheme.onSurface

// "1 Dec 2026", the transaction screen's date line
fun formatFullDate(epochMillis: Long, zone: ZoneId): String =
    Instant.ofEpochMilli(epochMillis).atZone(zone).format(SHORT_DATE_WITH_YEAR_FORMATTER)
```

### LogFilters.kt
- `filterRows`: RECEIVED keeps `row.type == AppConfig.TYPE_RECEIVED`. UNTAGGED keeps
  `row.tag == null && row.type != AppConfig.TYPE_TRANSFER`.
- `countUntaggedThisMonth`: counts the same condition as the UNTAGGED chip.
- `daySpendPaise(rows)` becomes `= sumSpentPaise(rows)`, and its comment becomes
  `// a day's spend by the same rule as the month total: shares counted, transfers and credits not`.
```kotlin
// a transfer needs no tag, so it never counts as untagged and is never nagged about
private fun isUntagged(row: TransactionEntity): Boolean =
    row.tag == null && row.type != AppConfig.TYPE_TRANSFER
```

### RowText.kt
- Delete the private `METHOD_UPI` / `METHOD_CARD`. `methodLabelOf` returns `AppConfig.METHOD_UPI` /
  `AppConfig.METHOD_CARD`. Its signature is unchanged; the pipeline now calls it.
- `metaLineOf` reads the stored row, not `templateId`:
```kotlin
private const val SOURCE_MANUAL: String = "Bank · added by you"

// "UPI · SMS · 2:15 PM", "Cash · 7:12 PM", "Bank · added by you · 2:15 PM"
fun metaLineOf(row: TransactionEntity, zone: ZoneId): String {
    val time = formatTimeOfDay(row.occurredAt, zone)
    if (row.entrySource == AppConfig.ENTRY_CASH) return "${AppConfig.METHOD_CASH}$META_SEPARATOR$time"
    if (row.isManual) return "$SOURCE_MANUAL$META_SEPARATOR$time"
    val parts = mutableListOf<String>()
    val method = row.method
    if (method != null) parts.add(method)
    parts.add(SOURCE_SMS)
    parts.add(time)
    return parts.joinToString(META_SEPARATOR)
}

// the pill a row shows: "Transfer" for a transfer, else its tag; null means the dashed Untagged pill
fun pillTagOf(row: TransactionEntity): String? {
    if (row.type == AppConfig.TYPE_TRANSFER) return TRANSFER_PILL
    return row.tag
}
```
with `private const val TRANSFER_PILL: String = "Transfer"`.

### TransactionRow.kt
Three lines change, nothing else:
- `if (row.tag != null) TagPill(row.tag) else UntaggedPill()` becomes
  `val pill = pillTagOf(row)` then `if (pill != null) TagPill(pill) else UntaggedPill()`.
- `formatSignedRupees(row.amountPaise, row.direction)` becomes `formatTypedRupees(row.amountPaise, row.type)`.
- `amountColor(row.direction)` becomes `amountColorForType(row.type)`.

The row keeps showing the full amount. The share appears only in totals and on the Transaction screen.

### TransactionsViewModel.kt
In `summary`: `spentPaise = sumSpentPaise(rows)`, `receivedPaise = sumReceivedPaise(rows)`. Delete the
private `sumByDirection`. Nothing else changes in this unit.

### TransactionDao.kt
Both agent queries skip transfers. They are not spending, and the model sums whatever it gets.
```kotlin
    // transfers move money between bank and wallet, so the model never sees them as spending
    @Query(
        "SELECT * FROM transactions WHERE occurredAt BETWEEN :from AND :to " +
            "AND type != 'TRANSFER' AND (:tag IS NULL OR tag = :tag) ORDER BY occurredAt DESC LIMIT :limit"
    )
    suspend fun findForAgent(from: Long, to: Long, tag: String?, limit: Int): List<TransactionEntity>

    @Query(
        "SELECT * FROM transactions WHERE (payeeRaw LIKE '%' || :query || '%' " +
            "OR description LIKE '%' || :query || '%') AND occurredAt BETWEEN :from AND :to " +
            "AND type != 'TRANSFER' ORDER BY occurredAt DESC LIMIT :limit"
    )
    suspend fun searchForAgent(query: String, from: Long, to: Long, limit: Int): List<TransactionEntity>
```
### SpendingCard.kt
In `receivedText`, `formatSignedRupees(receivedPaise, AppConfig.DIRECTION_CREDIT)` becomes
`formatTypedRupees(receivedPaise, AppConfig.TYPE_RECEIVED)`. Same output (`+₹600`); it just stops naming
a direction.

`observeSearch` and `observeBetween` are unchanged: the Log shows transfers; it just does not count them.

`FakeTransactionDao` (PipelineFakes.kt): add `&& it.type != AppConfig.TYPE_TRANSFER` to the filters of
`findForAgent` and `searchForAgent`.

### AgentTools.kt
`toModelRow` keeps exactly the same six keys (`AgentToolsTest` pins them). Only the amount changes:
```kotlin
        put("amount", toRupees(row))
```
```kotlin
    // signed rupees by type: received positive, spent negative and only the user's share of a split
    private fun toRupees(row: TransactionEntity): String {
        val signed = if (row.type == AppConfig.TYPE_RECEIVED) row.amountPaise else -spentPaiseOf(row)
        return BigDecimal(signed)
            .divide(BigDecimal(AppConfig.PAISE_PER_RUPEE))
            .setScale(AppConfig.MONEY_DECIMAL_PLACES, RoundingMode.HALF_UP)
            .toPlainString()
    }
```
Import `com.aryan.expensetracker.feature.common.spentPaiseOf`. `GeminiAgent`'s prompt still holds ("a negative amount is money spent"). Do not touch `GeminiAgent.kt`.

### MessagePipeline.kt
In `newRow`, add three named arguments:
```kotlin
        type = typeFor(draft.direction),
        method = methodLabelOf(draft.templateId),
        entrySource = AppConfig.ENTRY_SMS,
```
```kotlin
// the bank's direction gives the starting type; the user can re-type the row later without touching direction
private fun typeFor(direction: String): String =
    if (direction == AppConfig.DIRECTION_CREDIT) AppConfig.TYPE_RECEIVED else AppConfig.TYPE_SPENT
```
Import `com.aryan.expensetracker.feature.transactions.methodLabelOf` (the pipeline already imports
`TransactionDao` from that package). `correct()` and `MessageProcessingWorker.stubTransaction` are not
touched: `copy()` keeps the user's fields, and the stub's debit gets the SPENT default.

### Tests
Credit rows in existing tests are made with `.copy(direction = AppConfig.DIRECTION_CREDIT)`. Each such
row now also needs `type = AppConfig.TYPE_RECEIVED`. A row with `templateId = "upi_sent"` used for a meta
line now needs `method = AppConfig.METHOD_UPI` instead.

`SpendingTest` (new):
- `spentPaiseOf`: SPENT 129_900 with no share gives 129_900. SPENT 100_000 with share 50_000 gives
  50_000. RECEIVED gives 0. TRANSFER gives 0.
- `receivedPaiseOf`: RECEIVED 60_000 gives 60_000, even with a share set. SPENT gives 0.
- `sumSpentPaise` over [SPENT 1000, SPENT 2000 share 500, RECEIVED 9000, TRANSFER 4000] gives 1500.
  `sumReceivedPaise` over the same list gives 9000.

`MoneyTest` (add): `formatTypedRupees(8_600, SPENT)` = `"−₹86"`, `(60_000, RECEIVED)` = `"+₹600"`,
`(50_000, TRANSFER)` = `"₹500"`.

`LogFiltersTest` (update + add): RECEIVED keeps a `type = RECEIVED` row even if its direction is DEBIT,
and drops a CREDIT-direction row re-typed SPENT. UNTAGGED drops an untagged TRANSFER.
`countUntaggedThisMonth` ignores an untagged TRANSFER. `daySpendPaise` of [SPENT 129_900, SPENT 100_000
share 25_000, RECEIVED 60_000, TRANSFER 50_000] gives 154_900.

`RowTextTest` (update + add): `methodLabelOf` cases unchanged. `metaLineOf` with method UPI gives
`UPI · SMS · 2:15 PM`; method null gives `SMS · 2:15 PM`; `entrySource = CASH` gives `Cash · 2:15 PM`;
`isManual = true` gives `Bank · added by you · 2:15 PM`. `pillTagOf`: TRANSFER with tag "Food" gives
`Transfer`; SPENT with tag "Food" gives `Food`; SPENT untagged gives null.

`TransactionsViewModelTest` (add): a month holding SPENT 1000, TRANSFER 5000 and SPENT 2000 with share 500
reports `summary.spentPaise == 1500`. The received-chip test sets `type = RECEIVED`.

`AgentToolsTest` (add): a TRANSFER row in range is not returned by `findTransactions`. A SPENT row of
100_000 with share 40_000 reports amount `"-400.00"`. A RECEIVED row reports a positive amount.

`MessagePipelineTest` (add): a credit message saves `type == RECEIVED`; a `upi_sent` message saves
`method == "UPI"`; a `card_spent` message saves `"Card"`; a model-read row (templateId null) saves
`method == null`; every saved row has `entrySource == "SMS"`. A row the user re-typed TRANSFER and tagged
keeps type, tag and description when a superseding message with the same reference arrives.

### Done when
- [ ] No total, chip, sign or colour on the Log reads `direction`:
      `grep -rn "\.direction\|DIRECTION_" app/src/main/java/com/aryan/expensetracker/feature/transactions`
      matches only `TagSheet.kt` (its single-row sheet goes in unit 5)
- [ ] `formatPaise`, `formatPaisePlain`, `formatSignedRupees` byte-for-byte unchanged
- [ ] `AgentToolsTest`'s six-key assertion still passes unchanged
- [ ] `GeminiAgent.kt`, `ChatViewModel.kt`, `MessageProcessingWorker.kt` untouched
- [ ] Build and tests green

---

## Unit 3 - Transaction screen logic

### Files
```
main  core/config/AppConfig.kt                        EDIT  REFERENCE_GROUP_DIGITS, edit date/time patterns
main  feature/transactions/TransactionDao.kt          EDIT  observeById
main  feature/transactions/DetailText.kt              NEW   view-mode lines, labels, choices, canDelete
main  feature/transactions/EditForm.kt                NEW   form <-> row, parsing, the rule-change decision
main  feature/transactions/TransactionDetailViewModel.kt  NEW
test  pipeline/PipelineFakes.kt                       EDIT  FakeTransactionDao.observeById
test  feature/transactions/DetailTextTest.kt          NEW
test  feature/transactions/EditFormTest.kt            NEW
test  feature/transactions/TransactionDetailViewModelTest.kt  NEW
```

### AppConfig.kt (add)
```kotlin
// a long bank reference reads in groups of four: 6342 1187 8921
const val REFERENCE_GROUP_DIGITS: Int = 4

// the edit screen's date and time fields, typed as text; english so "Dec" and "PM" parse on any phone
const val EDIT_DATE_PATTERN: String = "d MMM uuuu"
const val EDIT_TIME_PATTERN: String = "h:mm a"
```

### TransactionDao.kt (add)
```kotlin
    // the transaction screen follows its row, so a save shows at once; null once the row is deleted
    @Query("SELECT * FROM transactions WHERE id = :id")
    fun observeById(id: Long): Flow<TransactionEntity?>
```
Fake: `override fun observeById(id: Long): Flow<TransactionEntity?> = flowOf(rows.firstOrNull { it.id == id })`.

### DetailText.kt (no Compose imports)
```kotlin
package com.aryan.expensetracker.feature.transactions

import com.aryan.expensetracker.core.config.AppConfig
import com.aryan.expensetracker.core.db.entity.TransactionEntity
import com.aryan.expensetracker.core.money.formatRupees
import com.aryan.expensetracker.feature.common.formatFullDate
import com.aryan.expensetracker.feature.common.formatTimeOfDay
import java.time.ZoneId

private const val NO_METHOD: String = "None"
private const val SOURCE_BANK_SMS: String = "Bank SMS"
private const val SOURCE_MANUAL_BANK: String = "Bank · added by you"
private const val APPROXIMATE: String = "Approximate"

data class DetailLine(val label: String, val value: String)

// one option of a segmented control or pill row: what is stored, and what is shown
data class Choice(val value: String, val label: String)

val TYPE_CHOICES: List<Choice> = listOf(
    Choice(AppConfig.TYPE_SPENT, "Spent"),
    Choice(AppConfig.TYPE_RECEIVED, "Received"),
    Choice(AppConfig.TYPE_TRANSFER, "Transfer"),
)

val TRANSFER_CHOICES: List<Choice> = listOf(
    Choice(AppConfig.TRANSFER_BANK_TO_CASH, "Bank → Cash"),
    Choice(AppConfig.TRANSFER_CASH_TO_BANK, "Cash → Bank"),
)

// "Spent", "Received", "Transfer · Bank → Cash"
fun typeLabelOf(row: TransactionEntity): String {
    val typeLabel = labelFor(TYPE_CHOICES, row.type)
    if (row.type != AppConfig.TYPE_TRANSFER) return typeLabel
    val direction = row.transferDirection ?: AppConfig.TRANSFER_BANK_TO_CASH
    return "$typeLabel · ${labelFor(TRANSFER_CHOICES, direction)}"
}

fun sourceLabelOf(row: TransactionEntity): String {
    if (row.entrySource == AppConfig.ENTRY_CASH) return AppConfig.METHOD_CASH
    if (row.isManual) return SOURCE_MANUAL_BANK
    return SOURCE_BANK_SMS
}

// the details card, top to bottom; a line with nothing to say is left out rather than shown blank
fun detailLinesOf(row: TransactionEntity, zone: ZoneId): List<DetailLine> {
    val lines = mutableListOf(
        DetailLine("Type", typeLabelOf(row)),
        DetailLine("Date", formatFullDate(row.occurredAt, zone)),
        DetailLine("Time", formatTimeOfDay(row.occurredAt, zone)),
    )
    val method = row.method
    if (row.type == AppConfig.TYPE_TRANSFER) lines.add(DetailLine("Paid via", NO_METHOD))
    else if (method != null) lines.add(DetailLine("Paid via", method))
    val share = row.yourSharePaise
    if (share != null) lines.add(DetailLine("Your share", formatRupees(share)))
    if (row.isApprox) lines.add(DetailLine("Amount", APPROXIMATE))
    lines.add(DetailLine("Source", sourceLabelOf(row)))
    val reference = row.referenceNumber
    if (!reference.isNullOrBlank()) lines.add(DetailLine("Ref no.", formatReference(reference)))
    return lines
}

// an sms row is the bank's record and is only ever re-typed; cash and manual rows are the user's own
fun canDelete(row: TransactionEntity): Boolean =
    row.entrySource == AppConfig.ENTRY_CASH || row.isManual

// all-digit references read in groups of four from the left; anything else is shown as the bank wrote it
fun formatReference(reference: String): String {
    if (!reference.all { it.isDigit() }) return reference
    val builder = StringBuilder()
    for (index in reference.indices) {
        if (index > 0 && index % AppConfig.REFERENCE_GROUP_DIGITS == 0) builder.append(' ')
        builder.append(reference[index])
    }
    return builder.toString()
}

// an unknown stored value is shown raw rather than hidden, so bad data stays visible
private fun labelFor(choices: List<Choice>, value: String): String {
    for (choice in choices) {
        if (choice.value == value) return choice.label
    }
    return value
}
```

### EditForm.kt (no Compose imports)
```kotlin
package com.aryan.expensetracker.feature.transactions

import com.aryan.expensetracker.core.config.AppConfig
import com.aryan.expensetracker.core.db.entity.TransactionEntity
import com.aryan.expensetracker.core.money.parseAmountToPaise
import com.aryan.expensetracker.core.result.AppResult
import java.math.BigDecimal
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeFormatterBuilder
import java.time.format.DateTimeParseException
import java.time.format.ResolverStyle
import java.util.Locale

// case-insensitive so "2 dec 2026" and "9:14 am" are accepted; strict so 31 Feb is refused, not moved to 28 Feb
private val DATE_FORMATTER: DateTimeFormatter = DateTimeFormatterBuilder()
    .parseCaseInsensitive().appendPattern(AppConfig.EDIT_DATE_PATTERN).toFormatter(Locale.ENGLISH)
    .withResolverStyle(ResolverStyle.STRICT)
private val TIME_FORMATTER: DateTimeFormatter = DateTimeFormatterBuilder()
    .parseCaseInsensitive().appendPattern(AppConfig.EDIT_TIME_PATTERN).toFormatter(Locale.ENGLISH)
    .withResolverStyle(ResolverStyle.STRICT)

// everything the edit screen holds as text until Save turns it back into a row
data class EditForm(
    val amountText: String,
    val type: String,
    val transferDirection: String,
    val description: String,
    val tag: String?,
    val method: String?,
    val dateText: String,
    val timeText: String,
    val shareText: String,   // blank = the whole amount is the user's; field shown only when a share exists
)

// what a save does to the learned payee rule
enum class RuleChange { NONE, LEARN, FORGET }

fun formFromRow(row: TransactionEntity, zone: ZoneId): EditForm {
    val moment = Instant.ofEpochMilli(row.occurredAt).atZone(zone)
    return EditForm(
        amountText = amountTextOf(row.amountPaise),
        type = row.type,
        transferDirection = row.transferDirection ?: AppConfig.TRANSFER_BANK_TO_CASH,
        description = row.description.orEmpty(),
        tag = row.tag,
        method = row.method,
        dateText = moment.format(DATE_FORMATTER),
        timeText = moment.format(TIME_FORMATTER),
        shareText = row.yourSharePaise?.let { amountTextOf(it) }.orEmpty(),
    )
}

// Step 1: amount, Step 2: share, Step 3: moment, Step 4: type rules; the first problem found is returned
fun applyForm(row: TransactionEntity, form: EditForm, zone: ZoneId): AppResult<TransactionEntity> {
    val amountPaise = parseAmountToPaise(form.amountText)
    if (amountPaise == null || amountPaise <= 0L) return AppResult.Failure("Enter an amount above zero.")
    val shareResult = parseShare(form.shareText, amountPaise)
    if (shareResult is AppResult.Failure) return shareResult
    val share = (shareResult as AppResult.Success).data
    val occurredAt = resolveMoment(row, form, zone)
        ?: return AppResult.Failure("Use a date like 1 Dec 2026 and a time like 9:14 AM.")
    val isTransfer = form.type == AppConfig.TYPE_TRANSFER
    return AppResult.Success(
        row.copy(
            amountPaise = amountPaise,
            type = form.type,
            transferDirection = if (isTransfer) form.transferDirection else null,
            description = form.description.trim().ifEmpty { null },
            tag = if (isTransfer) null else form.tag,
            method = form.method,
            occurredAt = occurredAt,
            yourSharePaise = share,
        )
    )
}

// mirrors what tagOne did: a new tag teaches the payee, a cleared one unteaches it; transfers teach nothing
fun ruleChangeFor(before: TransactionEntity, after: TransactionEntity): RuleChange {
    if (after.payeeNormalized.isBlank()) return RuleChange.NONE
    if (after.type == AppConfig.TYPE_TRANSFER) return RuleChange.NONE
    if (before.tag == after.tag) return RuleChange.NONE
    if (after.tag == null) return RuleChange.FORGET
    return RuleChange.LEARN
}

// untouched date and time keep the stored millis, so opening and saving never drops the seconds
private fun resolveMoment(row: TransactionEntity, form: EditForm, zone: ZoneId): Long? {
    val original = formFromRow(row, zone)
    if (form.dateText.trim() == original.dateText && form.timeText.trim() == original.timeText) return row.occurredAt
    return try {
        val date = LocalDate.parse(form.dateText.trim(), DATE_FORMATTER)
        val time = LocalTime.parse(form.timeText.trim(), TIME_FORMATTER)
        date.atTime(time).atZone(zone).toInstant().toEpochMilli()
    } catch (error: DateTimeParseException) {
        null
    }
}

private fun parseShare(shareText: String, amountPaise: Long): AppResult<Long?> {
    if (shareText.isBlank()) return AppResult.Success(null)
    val share = parseAmountToPaise(shareText)
    if (share == null || share <= 0L) return AppResult.Failure("Enter your share as an amount, or leave it empty.")
    if (share > amountPaise) return AppResult.Failure("Your share cannot be more than the amount.")
    return AppResult.Success(share)
}

// "1299" or "139.5": plain digits for the amount field, no symbol and no grouping
private fun amountTextOf(paise: Long): String =
    BigDecimal(paise).movePointLeft(AppConfig.MONEY_DECIMAL_PLACES).stripTrailingZeros().toPlainString()
```
Also import `java.time.Instant`. The pattern is `uuuu`, not `yyyy`: under `STRICT`, `yyyy` is
year-of-era and refuses to resolve without an era, so every date would fail. `uuuu` prints the same
"1 Dec 2026". `amountTextOf` uses `BigDecimal`, never
a Double. It formats the editable text, not a display amount, which is why it is not in `Money.kt`.
`parseAmountToPaise` (Money.kt) is the only parser.

### TransactionDetailViewModel.kt
```kotlin
private const val TAG = "TransactionDetailVM"

class TransactionDetailViewModel(
    private val transactionId: Long,
    private val transactionDao: TransactionDao,
    private val payeeRuleDao: PayeeRuleDao,
    private val zone: ZoneId = ZoneId.systemDefault(),
) : ViewModel() {

    val row: StateFlow<TransactionEntity?> = transactionDao.observeById(transactionId)
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    // null is view mode; a form is edit mode
    private val formState = MutableStateFlow<EditForm?>(null)
    val form: StateFlow<EditForm?> = formState.asStateFlow()

    private val errorState = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = errorState.asStateFlow()

    // set after a delete so the screen pops back instead of showing an empty page
    private val isDeletedState = MutableStateFlow(false)
    val isDeleted: StateFlow<Boolean> = isDeletedState.asStateFlow()

    fun startEdit() {
        val current = row.value ?: return
        errorState.value = null
        formState.value = formFromRow(current, zone)
    }

    fun updateForm(form: EditForm) {
        formState.value = form
    }

    fun cancelEdit() {
        errorState.value = null
        formState.value = null
    }

    // Step 1: validate into a row, Step 2: write it, Step 3: keep the payee rule in step with the tag
    fun save() {
        val before = row.value ?: return
        val form = formState.value ?: return
        val result = applyForm(before, form, zone)
        if (result is AppResult.Failure) {
            errorState.value = result.reason
            return
        }
        val after = (result as AppResult.Success).data
        viewModelScope.launch {
            try {
                transactionDao.update(after)
                updateRule(ruleChangeFor(before, after), after)
                errorState.value = null
                formState.value = null
            } catch (error: Exception) {
                Log.e(TAG, "save failed for transaction $transactionId: ${error.javaClass.simpleName}")
                errorState.value = "Could not save. Try again."
            }
        }
    }

    // only cash and manual rows; an sms row is the bank's record
    fun delete() {
        val current = row.value ?: return
        if (!canDelete(current)) return
        viewModelScope.launch {
            try {
                transactionDao.delete(current)
                isDeletedState.value = true
            } catch (error: Exception) {
                Log.e(TAG, "delete failed for transaction $transactionId: ${error.javaClass.simpleName}")
            }
        }
    }

    private suspend fun updateRule(change: RuleChange, after: TransactionEntity) {
        if (change == RuleChange.NONE) return
        val tag = after.tag
        if (change == RuleChange.FORGET || tag == null) {
            payeeRuleDao.deleteByPayee(after.payeeNormalized)
            return
        }
        payeeRuleDao.upsert(PayeeRuleEntity(after.payeeNormalized, tag, System.currentTimeMillis()))
    }
}
```
Imports: `android.util.Log`, `androidx.lifecycle.ViewModel`, `androidx.lifecycle.viewModelScope`,
`PayeeRuleEntity`, `TransactionEntity`, `AppResult`, `PayeeRuleDao`, `java.time.ZoneId`, and the
`kotlinx.coroutines.flow` `MutableStateFlow` / `StateFlow` / `SharingStarted` / `asStateFlow` / `stateIn`,
plus `kotlinx.coroutines.launch`.

### Tests
Use `testRow(...)` and `TEST_ZONE` from `feature/chat/ChatFixtures.kt`. For a fixed moment use
`LocalDateTime.of(2026, 12, 1, 9, 14, 37).atZone(TEST_ZONE).toInstant().toEpochMilli()` (the 37 seconds
prove an untouched save keeps them).

`DetailTextTest`:
- An SMS SPENT row with method UPI and reference `"634211878921"` gives exactly these lines in order:
  Type `Spent`, Date `1 Dec 2026`, Time `9:14 AM`, Paid via `UPI`, Source `Bank SMS`, Ref no. `6342 1187 8921`.
- TRANSFER with BANK_TO_CASH gives Type `Transfer · Bank → Cash` and Paid via `None`. Null transferDirection
  reads as Bank → Cash.
- Null method on a SPENT row gives no Paid via line. Null or blank reference gives no Ref no. line.
- A share of 50_000 adds `Your share` `₹500`. `isApprox` adds `Amount` `Approximate`.
- `sourceLabelOf`: CASH gives `Cash`, `isManual` gives `Bank · added by you`.
- `formatReference`: `"12345"` gives `"1234 5"`; `"AXIS12"` is unchanged.
- `canDelete`: SMS false, CASH true, manual SMS-source true.

`EditFormTest`:
- `formFromRow`: 129_950 paise gives amountText `1299.5`; 8_600 gives `86`; dateText `1 Dec 2026`;
  timeText `9:14 AM`; null transferDirection gives BANK_TO_CASH; no share gives `""`.
- `applyForm` with the untouched form returns a row equal to the input (seconds kept).
- Amount `"1,299.50"` gives 129_950. `"0"`, `""` and `"abc"` give Failure.
- Date `"2 dec 2026"` with time `"9:14 am"` gives that moment in TEST_ZONE. Date `"31 Feb 2026"` and
  `"tomorrow"` give Failure.
- Share `"500"` on amount 1000 gives 50_000. Share `"2000"` on amount 1000 gives Failure. Blank share gives null.
- Type TRANSFER with tag Food gives tag null and transferDirection set. Type SPENT gives transferDirection
  null. Description `"   "` gives null.
- `applyForm` never changes `direction`, `rawMessage`, `messageHash`, `entrySource` or `referenceNumber`.
- `ruleChangeFor`: null to Food gives LEARN. Food to null gives FORGET. Food to Food gives NONE. A blank
  payee gives NONE. Re-typed to TRANSFER gives NONE.

`TransactionDetailViewModelTest` (same `Dispatchers.setMain(UnconfinedTestDispatcher())` pattern as
`TransactionsViewModelTest`):
- `startEdit` fills the form from the row; `cancelEdit` returns form to null.
- Saving a new tag writes it and teaches the rule: `AutoTagger(payeeRuleDao, transactionDao).tagFor("SWIGGY", 45000)`
  gives `Food`. These two tests move here from `TransactionsViewModelTest` in unit 5.
- Clearing the tag deletes the rule, so the next `tagFor` is not `Food`.
- A bad amount sets `error`, leaves the stored row unchanged and stays in edit mode.
- Re-typing a debit SMS row to RECEIVED stores `type == RECEIVED` and keeps `direction == DEBIT`.
- `delete` on an SMS row leaves it in place and `isDeleted` false. On a CASH row it removes it and sets `isDeleted`.

### Done when
- [ ] DetailText.kt and EditForm.kt import nothing from `androidx.compose` or `android.`
- [ ] Money parsing goes only through `parseAmountToPaise`; no `toDouble`, `Float` or `Double` in the new files
- [ ] Every function above has the exact name and signature shown (unit 4 calls them)
- [ ] Build and tests green

---

## Unit 4 - Transaction screen composables

Built and compiling, not yet reachable (unit 5 wires the route). Every colour comes from
`MaterialTheme.colorScheme` or `LocalExtraColors.current`, every text style from
`MaterialTheme.typography` (task 10's usage table). Allowed on top of a slot: `.copy(fontWeight = ...)`
and, where the markup says 16 or 24, `.copy(fontSize = ...)` inline. Design px map 1:1 to dp/sp.

### Files
```
main  core/ui/theme/DesignTokens.kt                 EDIT  DANGER
main  core/ui/theme/Theme.kt                        EDIT  ExtraColors.danger
main  core/ui/theme/LineIcons.kt                    EDIT  Pencil
main  feature/transactions/EditFields.kt            NEW   LabeledField, AmountField, TypeSegments, TransferButtons, ChoicePills
main  feature/transactions/OriginalSmsCard.kt       NEW   the collapsed raw message card
main  feature/transactions/DetailView.kt            NEW   view mode: top bar, hero, details card, Edit bar
main  feature/transactions/DetailEdit.kt            NEW   edit mode: top bar and the form
main  feature/transactions/TransactionDetailScreen.kt  NEW  the ViewModel, the mode switch, back, delete dialog
```

### DesignTokens / Theme / LineIcons
```kotlin
    // the destructive action's red, from Txn.dc.html "Delete transaction"
    val DANGER: Color = Color(0xFF9A2F1F)
```
`ExtraColors` gains `val danger: Color`; `APP_EXTRA_COLORS` sets `danger = DesignTokens.DANGER`.
```kotlin
    val Pencil: ImageVector = strokeIcon("Pencil", "M4 20h4L19 9l-4-4L4 16zM13.5 6.5l4 4", 2f)
```

### What maps where on this screen

| Markup | Read it as |
|---|---|
| page `#FAFBF5` | `colorScheme.background` |
| card / edit header / bottom bar `#FFFFFF` | `colorScheme.surface` |
| card and bar border `#E6EAD6` | `colorScheme.outlineVariant` |
| input border `#DDE3C8` | `colorScheme.outline` |
| row divider `#EEF1E2` | `LocalExtraColors.current.divider` |
| amount input border `#609966`, selected transfer border | `LocalExtraColors.current.accentStrong` |
| avatar, pill, segment track, selected transfer fill `#EDF1D6` | `colorScheme.primaryContainer` |
| back, pencil, Cancel, unselected segment text `#52694B` | `colorScheme.primary` |
| labels `#5B6B55` | `colorScheme.onSurfaceVariant` |
| received amount `#3F7446` | `amountColorForType(row.type)` |
| Delete `#9A2F1F` | `LocalExtraColors.current.danger` |
| form error line | `colorScheme.error` |

### DetailView.kt (view mode)
Markup lines 22-77. Layout, top to bottom:
- **Top bar**: Row, padding start/end 12, top 4, bottom 8 (the markup's 48 includes the status bar, which
  the app Scaffold already pads). A 44dp circle back button holds `LineIcons.ChevronLeft` 22dp in primary,
  with `contentDescription = "Back to log"` on the box. Title "Transaction" in `titleMedium`, centred
  (`weight(1f)`, `TextAlign.Center`). A 44dp pencil button holds `LineIcons.Pencil` 20dp in primary, with
  `"Edit transaction"`.
- **Scrolling body**: `Column(weight(1f).verticalScroll(...))`, padding horizontal 20, top 8, bottom 20,
  `spacedBy(16.dp)`.
  - **Hero**: centred Column, `spacedBy(8.dp)`, padding top 8, bottom 4.
    - The avatar is 56dp, a circle in `primaryContainer`. It shows `avatarInitialsOf(row)` in
      `titleSmall.copy(fontSize = 16.sp)` primary, or `LineIcons.Payee` 24dp primary when that is null.
      Use the existing rule, not the markup's `slice(0, 2)`.
    - The amount is `formatTypedRupees(row.amountPaise, row.type)` in `tabularStyle(displaySmall)`, coloured
      `amountColorForType(row.type)`.
    - The name is `displayNameOf(row)` in `titleMedium.copy(fontWeight = FontWeight.Medium)`, centred,
      max 2 lines.
    - The pill: when `pillTagOf(row)` is not null, use a private `HeroPill(text)`: `labelSmall.copy(fontWeight = SemiBold)`,
      `onPrimaryContainer` on `primaryContainer`, `RoundedCornerShape(6.dp)`, padding horizontal 10,
      vertical 3. Otherwise use the existing `UntaggedPill()`.
  - **Details card**: white, 1dp `outlineVariant` border, radius 18, padding horizontal 16, vertical 4.
    One row per `detailLinesOf(row, zone)`: `heightIn(min = 48.dp)`, label `bodyMedium` onSurfaceVariant
    on the left, value `tabularStyle(labelLarge)` onSurface on the right (`TextAlign.End`, `weight(1f)`
    on the value, gap 12). A 1dp `divider` sits above every row but the first.
  - **Original SMS**: `OriginalSmsCard(row.rawMessage)` only when `row.entrySource == ENTRY_SMS` and
    `rawMessage` is not blank.
- **Edit bar**: a 1dp `outlineVariant` `HorizontalDivider`, then a white Box with padding horizontal 20,
  top 12, bottom 12 (the markup's 28 includes the gesture area, which the Scaffold already pads). The button
  is `fillMaxWidth().height(52.dp)`, `CircleShape`, `primary` fill, `clickable(role = Role.Button)`. It holds
  `LineIcons.Pencil` 18dp and "Edit" in `titleSmall.copy(fontSize = 16.sp)`, both `onPrimary`, with
  `spacedBy(8.dp)`.

```kotlin
data class DetailViewActions(val onBack: () -> Unit, val onEdit: () -> Unit)

// view mode: who and how much at the top, the facts in one card, the bank's own words below
@Composable
fun DetailView(row: TransactionEntity, actions: DetailViewActions)
```

### OriginalSmsCard.kt
Same card shell as the details card (white, border, radius 18), padding horizontal 16, vertical 14,
`spacedBy(10.dp)`. Title "Original SMS" in `labelMedium`. The body is the message in `bodySmall`
onSurfaceVariant inside `SelectionContainer`, `maxLines = AppConfig.RAW_MESSAGE_COLLAPSED_LINES` until
expanded. A "Show more" / "Show less" `TextButton` appears only when the text overflows or is expanded.
Port the logic of the private `OriginalMessage` in `TagSheet.kt` (`onTextLayout` +
`hasVisualOverflow`). Do not delete that one yet; unit 5 removes it.
```kotlin
// the bank's text, kept so a row can always be checked against what actually arrived
@Composable
fun OriginalSmsCard(message: String)
```

### EditFields.kt
```kotlin
// "Amount (₹)" over a 56dp field with the accent border; digits keyboard, money stays text until Save
@Composable
fun AmountField(label: String, value: String, onChange: (String) -> Unit)

// a 13/600 label over a 48dp outlined text box, as in the markup's Description / Date / Time
@Composable
fun LabeledField(label: String, value: String, onChange: (String) -> Unit)

// Spent / Received / Transfer: a soft track with the picked option lifted onto white
@Composable
fun TypeSegments(selected: String, onPick: (String) -> Unit)

// Bank → Cash / Cash → Bank, shown only while Transfer is picked
@Composable
fun TransferButtons(selected: String, onPick: (String) -> Unit)

// a wrapping row of PillChips; tapping the picked one again clears it
@Composable
fun ChoicePills(options: List<String>, selected: String?, onPick: (String?) -> Unit)
```
Numbers from the markup:
- **Labels**: `labelMedium` (13/600) onSurface, gap 6 to the field (8 above the segment track and the pill rows).
- **LabeledField**: `BasicTextField` with a decoration box, built like `SearchField`. `height(48.dp)`,
  `RoundedCornerShape(12.dp)`, 1dp `outline` border, surface fill, padding horizontal 14, text `bodyLarge`
  onSurface, cursor `SolidColor(primary)`. Single line.
- **AmountField**: the same, but `height(56.dp)`, radius 14, `1.5.dp` `accentStrong` border, padding
  horizontal 16, text `tabularStyle(headlineSmall.copy(fontWeight = FontWeight.SemiBold))` (24/600),
  `KeyboardOptions(keyboardType = KeyboardType.Decimal)`.
- **TypeSegments**: a Row with `clip(RoundedCornerShape(14.dp))`, `primaryContainer` fill, padding 4,
  `spacedBy(4.dp)`. Each option is `weight(1f).heightIn(min = 40.dp)` with `RoundedCornerShape(10.dp)`.
  Selected: `shadow(1.dp, shape)`, surface fill, `labelLarge.copy(fontWeight = SemiBold)` onSurface.
  Unselected: no fill, `labelLarge` primary. Use `selectable(selected, role = Role.Tab)`. Options come from
  `TYPE_CHOICES`.
- **TransferButtons**: a Row with `spacedBy(8.dp)`. Each option is `weight(1f).heightIn(min = 44.dp)`,
  `RoundedCornerShape(12.dp)`, with a 1dp border (`accentStrong` when selected, `outline` when not) and a
  fill (`primaryContainer` when selected, surface when not). Text is `labelLarge` onSurface. Options come
  from `TRANSFER_CHOICES`.
- **ChoicePills**: a `FlowRow` with `spacedBy(8.dp)` both ways, one `PillChip(option, option == selected)`
  each. The markup pads these pills 14 and `PillChip` pads 16; reuse `PillChip` anyway and do not fork it.

### DetailEdit.kt (edit mode)
Markup lines 80-161.
- **Top bar**: a white Row, padding start/end 12, top 4, bottom 8, then a 1dp `outlineVariant` divider.
  "Cancel" is a `heightIn(min = 44.dp)` text button with padding horizontal 10, `bodyLarge.copy(fontWeight = Medium)`
  in primary. The title "Edit transaction" is `titleMedium`, centred. "Save" is a `heightIn(min = 44.dp)`
  `CircleShape` primary pill with padding horizontal 16, `titleSmall` onPrimary.
- **Form**: `Column(weight(1f).verticalScroll(...).imePadding())`, padding horizontal 20, top 16, bottom 24,
  `spacedBy(20.dp)`, in this order:
  1. The error line, when `error != null`: `bodyMedium`, `colorScheme.error`.
  2. `AmountField("Amount (₹)", form.amountText)`.
  3. Only when the row had a share (`row.yourSharePaise != null`): `LabeledField("Your share (₹)", form.shareText)`.
     Hidden otherwise: nothing can set a share until phase 3.
  4. "Type": `TypeSegments`. When the type is TRANSFER, `TransferButtons` follows, then the help line
     "Moves money between bank and cash. Not counted as spending. Use this for an ATM withdrawal." in
     `labelSmall` onSurfaceVariant, all with `spacedBy(8.dp)`.
  5. `LabeledField("Description", form.description)`.
  6. When the type is not TRANSFER: "Category" `ChoicePills(AppConfig.TAGS, form.tag)`, then "Paid via"
     `ChoicePills(AppConfig.PAYMENT_METHODS, form.method)`. The design's category list is placeholder text;
     `AppConfig.TAGS` is the source of truth (task 10).
  7. A Row with `spacedBy(10.dp)`: `LabeledField("Date", form.dateText)` and `LabeledField("Time", form.timeText)`,
     each `weight(1f)`. `LabeledField` takes a `Modifier` only if you need one for the weight; prefer
     wrapping each in a `Box(Modifier.weight(1f))`.
  8. For an SMS row: "From a bank SMS. Changing the amount here does not change the original message." in
     `labelSmall` onSurfaceVariant.
  9. When `canDelete(row)`: "Delete transaction" as a `heightIn(min = 44.dp)` clickable text,
     `titleSmall` in `LocalExtraColors.current.danger`, aligned start.

```kotlin
data class EditState(val row: TransactionEntity, val form: EditForm, val error: String?)

data class EditActions(
    val onFormChange: (EditForm) -> Unit,
    val onCancel: () -> Unit,
    val onSave: () -> Unit,
    val onDelete: () -> Unit,
)

// edit mode: every field is text until Save, which validates in EditForm and writes once
@Composable
fun DetailEdit(state: EditState, actions: EditActions)
```
Each field updates through `actions.onFormChange(state.form.copy(...))`. Example:
`TypeSegments(state.form.type) { picked -> actions.onFormChange(state.form.copy(type = picked)) }`.

### TransactionDetailScreen.kt
```kotlin
// view or edit one transaction; back leaves edit mode first, then the screen
@Composable
fun TransactionDetailScreen(transactionId: Long, onBack: () -> Unit) {
    val viewModel = rememberDetailViewModel(transactionId)
    val row by viewModel.row.collectAsState()
    val form by viewModel.form.collectAsState()
    val error by viewModel.error.collectAsState()
    val isDeleted by viewModel.isDeleted.collectAsState()
    var isConfirmingDelete by remember { mutableStateOf(false) }

    LaunchedEffect(isDeleted) { if (isDeleted) onBack() }
    BackHandler(enabled = form != null) { viewModel.cancelEdit() }

    val shownRow = row
    Box(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        if (shownRow == null) return@Box // still loading, or just deleted; the pop follows
        val editForm = form
        if (editForm == null) {
            DetailView(shownRow, DetailViewActions(onBack, viewModel::startEdit))
        } else {
            DetailEdit(
                EditState(shownRow, editForm, error),
                EditActions(viewModel::updateForm, viewModel::cancelEdit, viewModel::save) { isConfirmingDelete = true },
            )
        }
    }
    if (isConfirmingDelete) DeleteDialog({ isConfirmingDelete = false }) {
        isConfirmingDelete = false
        viewModel.delete()
    }
}
```
- `rememberDetailViewModel(id)` follows `rememberTransactionsViewModel`: it builds
  `TransactionDetailViewModel(id, container.transactionDao, container.payeeRuleDao)` in a
  `viewModelFactory { initializer { ... } }`. The NavBackStackEntry scopes it, so each opened row gets its own.
- `DeleteDialog(onDismiss, onConfirm)`: a Material `AlertDialog`. Title "Delete this transaction?", text
  "It is removed from your log. This cannot be undone.". The confirm `TextButton` is "Delete" in `danger`;
  the dismiss button is "Keep" in primary. `containerColor = colorScheme.surface`. The design has no
  dialog; deleting with no confirm would be one stray tap from losing a cash entry.

### Tests
None new: the logic was tested in unit 3. Existing tests stay green.

### Done when
- [ ] `DesignTokens.kt` is still the only file under `app/src/main` containing `Color(0x`
- [ ] No `Color.` named constant in any new file (`Color` as a parameter type is fine)
- [ ] Every number above matches the markup line it cites; deviations are only the ones stated (PillChip padding, top/bottom paddings that the Scaffold already supplies)
- [ ] No "Matched from your note" or "Open in chat" anywhere
- [ ] Every new file is 20-200 lines
- [ ] Build and tests green

---

## Unit 5 - Wiring

### Files
```
main  core/nav/AppNavHost.kt                          EDIT  route transaction/{id}, bar hidden there
main  feature/transactions/TransactionsScreen.kt      EDIT  onOpenTransaction param; RowSheet removed
main  feature/transactions/TransactionsViewModel.kt   EDIT  tagOne and forgetPayee removed
main  feature/transactions/TagSheet.kt                EDIT  single-row TagSheet and OriginalMessage removed
test  feature/transactions/TransactionsViewModelTest.kt  EDIT  the two tagOne tests removed (they live in the detail VM test now)
```

### AppNavHost.kt
```kotlin
object Routes {
    const val TRANSACTIONS: String = "transactions"
    const val CHAT: String = "chat"
    const val ONBOARDING: String = "onboarding"
    const val ARG_TRANSACTION_ID: String = "id"
    const val TRANSACTION_DETAIL: String = "transaction/{$ARG_TRANSACTION_ID}"

    fun transactionDetail(id: Long): String = "transaction/$id"
}
```
- Bottom bar: `if (currentRoute != Routes.ONBOARDING && currentRoute != Routes.TRANSACTION_DETAIL)`.
  `destination.route` is the pattern string, so the comparison holds. The design shows no tabs on this
  screen; its own Edit bar sits at the bottom.
- `composable(Routes.TRANSACTIONS) { TransactionsScreen(onOpenTransaction = { id -> navController.navigate(Routes.transactionDetail(id)) }) }`
- Add:
```kotlin
            composable(
                route = Routes.TRANSACTION_DETAIL,
                arguments = listOf(navArgument(Routes.ARG_TRANSACTION_ID) { type = NavType.LongType }),
            ) { entry ->
                val id = entry.arguments?.getLong(Routes.ARG_TRANSACTION_ID) ?: return@composable
                TransactionDetailScreen(id, onBack = { navController.popBackStack() })
            }
```
Imports: `androidx.navigation.NavType`, `androidx.navigation.navArgument`.

### TransactionsScreen.kt
- `fun TransactionsScreen(onOpenTransaction: (Long) -> Unit)`.
- Delete `openedRow`, the `RowSheet` call and the private `RowSheet` composable.
- `LogContent(viewModel, Modifier.padding(insets)) { row -> onOpenTransaction(row.id) }`. The row chevron
  now has its real target. Long-press selection, `SelectionBar`, `BulkSheet` and the undo snackbar are
  unchanged.

### TransactionsViewModel.kt
Delete `tagOne` and `forgetPayee`. `announceTagWrite` loses its `tag == null` branch and takes
`tag: String`. Bulk tagging only ever passes a tag. `captureUndo`, `learnPayees`, `undoLastTag` and
`tagSelected` stay.

### TagSheet.kt
Delete the `TagSheet` composable and the private `OriginalMessage`, plus any imports only they used.
`BulkTagSheet` and `TagPicker` stay. The file keeps its name.

### Done when
- [ ] Tapping a row (outside selection mode) navigates to `transaction/<id>`; tapping during selection still toggles
- [ ] Long-press, bulk tag sheet and its undo work as before (read the code path; the phone check is in "Device safety")
- [ ] `grep -rn "tagOne\|RowSheet\|fun TagSheet" app/src` finds nothing
- [ ] The bottom bar is hidden on the transaction route and shown on Log and Chat
- [ ] Build and tests green

---

## Device safety (the user does this, once, before installing the final build)

`allowBackup` is false, so nothing else holds a copy of the database. Room runs in WAL mode, so recent
tags may still sit in `-wal`: copy all three files with the app stopped. Use **Git Bash**, not PowerShell:
PowerShell 5.1's `>` re-encodes binary output and corrupts the copy. The package is
`com.aryan.expensetracker`; the database is `expense-tracker.db` (`AppConfig.DATABASE_NAME`). `run-as`
works because the installed app is a debug build.

### 1. Before installing: back up the APK and the database
```bash
export MSYS_NO_PATHCONV=1
PKG=com.aryan.expensetracker
mkdir -p ~/expense-backup && cd ~/expense-backup

# keep the currently installed apk, so a crash loop can be rolled back
adb pull "$(adb shell pm path $PKG | sed 's/package://' | tr -d '\r')" old-base.apk

# stop the app so nothing is mid-write, then copy the database and its two journal files
adb shell am force-stop $PKG
adb exec-out run-as $PKG cat databases/expense-tracker.db > expense-tracker.db
adb exec-out run-as $PKG cat databases/expense-tracker.db-wal > expense-tracker.db-wal
adb exec-out run-as $PKG cat databases/expense-tracker.db-shm > expense-tracker.db-shm

# must print "SQLite format 3"
head -c 15 expense-tracker.db; echo
# schema version, bytes 60-63 of the header: must end in 2; anything else means stop and ask
od -An -tu1 -j60 -N4 expense-tracker.db
ls -l
```
An empty or missing `-wal` / `-shm` is fine (it means everything was already checkpointed). A zero-byte
`expense-tracker.db`, or a first line that is not `SQLite format 3`, means stop: do not install.

### 2. Write down what must survive
In the app, before installing, note:
- The Untagged chip count for the current month, the spending card total, and the Received figure.
- Three specific tagged rows with descriptions (payee, date, tag, description).
- If `sqlite3` is on the PC (optional):
  `sqlite3 expense-tracker.db "SELECT COUNT(*), COUNT(tag), COUNT(description) FROM transactions; SELECT COUNT(*) FROM payee_rules;"`
  It reads the main file only; run it after the copy above, with the `-wal` file beside it.

### 3. Install and check
```bash
adb install -r app/build/outputs/apk/debug/app-debug.apk
```
Open the app and check:
- It opens (no crash loop). The three rows still carry their tags and descriptions.
- The current month's Untagged count is unchanged. Spent is unchanged unless rows had shares or transfers,
  which none can have yet. Received is unchanged.
- Tap a row: the Transaction screen opens with the right details and the Original SMS. Edit a tag, save,
  go back: the row shows the new tag. Long-press two rows and bulk-tag: it works, and Undo works.
- Optional: pull a fresh copy (step 1 commands into a new folder) and rerun the `sqlite3` counts with the
  `-wal` beside the copy; they must match step 2. The in-app checks and those counts are what decide.
  `od` on the main file may still read 2 right after the migration, because the header page can sit in
  the `-wal` until a checkpoint; that alone is not a failure.

### 4. If it crashes on open (rollback)
Do not clear app data. Reinstall the old APK, then put the three files back **before** opening the app.
The old build still has the destructive fallback and would wipe a version-3 database.
```bash
export MSYS_NO_PATHCONV=1
PKG=com.aryan.expensetracker
cd ~/expense-backup
adb install -r -d old-base.apk
adb shell am force-stop $PKG
# drop the failed run's journal first, so it can never be replayed onto the restored file
adb shell run-as $PKG rm -f databases/expense-tracker.db-wal databases/expense-tracker.db-shm
for FILE in expense-tracker.db expense-tracker.db-wal expense-tracker.db-shm; do
  [ -s "$FILE" ] || continue
  adb push "$FILE" /data/local/tmp/$FILE
  adb shell "cat /data/local/tmp/$FILE | run-as $PKG sh -c 'cat > databases/$FILE'"
  adb shell rm /data/local/tmp/$FILE
done
```
Then open the app and report the crash (logcat `adb logcat -d | grep -i room`), never the data.

Things that need a phone and cannot be checked headless (the verifier lists these, it does not claim
them): the migration on the real database, the keyboard lifting the edit form (`imePadding` under the
app Scaffold's `consumeWindowInsets`), the Edit bar's spacing above the 3-button navigation bar.

---

## Hand-off to phase 3: Cash/Bank chips, Cash column, scope pill

Phase 3 writes the first cash row, so it owns this. The plan, so it fits the schema above with no migration:
- `TransactionDao`: `@Query("SELECT EXISTS(SELECT 1 FROM transactions WHERE entrySource = 'CASH')") fun observeHasCash(): Flow<Boolean>`.
- `LogFilter` gains `CASH` and `BANK`, listed only when `hasCash`. `filterRows`: CASH keeps
  `entrySource == CASH`, BANK keeps `entrySource == SMS` (manual bank rows are SMS-source with `isManual`).
- `MonthSummary` gains `cashSpentPaise`; Bank = `sumSpentPaise` of SMS-source rows, Cash = of CASH rows.
  The big number follows the chip (Cash chip = cash only, Bank chip = bank only, else both), per HANDOFF.
- The scope pill shows when `hasCash`; the Cash column fills the empty third slot of `SpendingCard`.
- All of this is pure functions in `LogFilters.kt` plus one Flow in `TransactionsViewModel`.

---

## Open questions (each has a default; the builder uses the default unless the user says otherwise)

1. **Should `atm_withdrawal` rows become `TRANSFER BANK_TO_CASH` automatically, in the migration and the
   pipeline?** Default: **no**, they stay SPENT. Cash spends are not logged until phase 3, so converting
   ATM cash to a transfer would make that money vanish from "spent". The user re-types by hand, as the
   design intends.
2. **Should "Cash" be offered in "Paid via" on an SMS row?** Default: **yes, all four as designed.** It is
   a label only; `entrySource` decides what is cash for totals and chips.
3. **What happens to the tag when a row is re-typed to Transfer?** Default: **the tag is cleared** and the
   payee rule is untouched. Transfers are excluded from the Untagged chip and count, and show a "Transfer"
   pill. Alternative: keep the old tag hidden, or set the "Transfers" tag (which would teach the ATM payee
   a rule).
4. **Date and time as text fields, or pickers?** Default: **text fields, as designed**. A case-insensitive
   `Locale.ENGLISH` parser and an inline error on Save; untouched fields keep the exact stored time.
5. **Keep the "Original SMS" card, which is not in the design?** Default: **yes**, collapsed, below the
   details (decision 9).
6. **Is the amount editable on SMS rows?** Default: **yes, as designed**, with the hint line. Note that a
   later superseding SMS with the same reference overwrites the amount again (`correct()`), as today.
7. **"Your share" field.** Default: **shown in view and edit only when a share already exists.** Phase 3's
   chat sets it; this screen then edits or clears it. No way to add a share from scratch in phase 2.
8. **`isApprox` display.** Default: **a details line "Amount · Approximate"**; no "≈" in the hero amount.
9. **Cash/Bank chips deferred to phase 3** (decision 11). Default: **deferred**. If the user wants them now,
   they become a unit 6 following the hand-off notes, hidden behind `observeHasCash`.
10. **Safety net for a version-1 database.** Default: **none.** Device safety step 1 checks the header says
    version 2 and stops otherwise. Alternative: `.fallbackToDestructiveMigrationFrom(true, 1)`, which only
    ever wipes a version-1 database.
11. **Chat tools drop transfers entirely**, so "show my ATM withdrawals" finds nothing once they are
    re-typed. Default: **accept**; the model sums whatever it gets, and excluding them is the only way to
    keep its totals right without changing the six-key row shape.
12. **Chat's proposal card still signs amounts by `direction`** (`formatPaise`). Default: **leave it**;
    phase 3 rebuilds chat cards.
13. **Delete confirmation dialog** (not in the design). Default: **include it** (unit 4).
14. **`recurring_charges.payeeNormalized` is indexed but not unique** (one payee can have two
    subscriptions). Phase 5 matches a notice to a charge by payee and amount/cadence. Default: **as specified**.
