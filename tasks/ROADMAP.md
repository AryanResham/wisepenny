# Roadmap after task 10 (Log screen)

Each phase is self-contained: it can be specced, built, verified and, if needed, reverted on its own.
Each gets its own detailed task file when it starts. Order matters only where a phase says
"Depends on". Design references are in `design-handoff/version 2/`.

---

## Phase 2 - One schema migration + Transaction view/edit

Depends on: task 10. Every later phase depends on this one, because it is the only schema change
planned.

**Migration (do this first, once, properly).**
- Room version 2 -> 3. Use a real `Migration(2, 3)` added via `.addMigrations(...)`, and **remove
  `fallbackToDestructiveMigration`** from `AppContainer`. From here on a schema change can never wipe tags.
- `transactions` new columns, every one with a default so existing rows stay valid:
  - `type TEXT NOT NULL DEFAULT 'SPENT'` (SPENT / RECEIVED / TRANSFER). Backfill RECEIVED from `direction = 'CREDIT'`.
  - `transferDirection TEXT` (BANK_TO_CASH / CASH_TO_BANK, null otherwise).
  - `entrySource TEXT NOT NULL DEFAULT 'SMS'` (SMS / CASH).
  - `isManual INTEGER NOT NULL DEFAULT 0` (a bank entry with no SMS, e.g. a cheque).
  - `method TEXT` (UPI / Card / Bank transfer / Cash). Backfill from `templateId` with one SQL
    `CASE` using the same id sets as `AppConfig.UPI_TEMPLATE_IDS` / `CARD_TEMPLATE_IDS`.
  - `isApprox INTEGER NOT NULL DEFAULT 0`, `yourSharePaise INTEGER` (null = the full amount is
    yours), `chatMessageId INTEGER`.
- New tables: `month_balances` (month, bankStartPaise, bankNowPaise, cashStartPaise, cashNowPaise,
  updatedAt), `chat_messages` (id, text, createdAt, replyToId, parseJson), `chat_items` (one per
  parsed item: messageId, transactionId?, resolution MATCHED/CASH/BANK/SKIPPED/ASKING) and
  `recurring_charges` (see phase 5).
- Cash and manual rows have no SMS. `rawMessage` becomes `""` and `messageHash` becomes a generated
  `"manual-<uuid>"` to satisfy the unique index. Do not make those columns nullable; that would
  need a table rebuild.
- Safety: before installing the migrating build, copy the database off the phone, because
  `allowBackup` is false. RULEBOOK forbids instrumented tests, so `MigrationTestHelper` is out. Keep
  the SQL to plain `ALTER TABLE ... ADD COLUMN` + `CREATE TABLE`, review the exported schema JSON in
  `app/schemas`, and verify by hand on the device that tags survive.
- Room validates the schema after migrating. Every `ADD COLUMN ... NOT NULL DEFAULT 'X'` needs the
  matching `@ColumnInfo(defaultValue = "'X'")` on the entity field. Without it, opening the database
  throws. With the destructive fallback gone, that is a crash loop, not a wipe. Diff the generated
  `app/schemas/.../3.json` against `2.json` (which exists) before installing.
- Totals change once: spent uses `yourSharePaise ?: amountPaise` and excludes `type = 'TRANSFER'`.

**Transaction view/edit** (`screens/Txn.dc.html`, `pics/Transaction view + edit.png`).
- Route `transaction/{id}`. Tapping a row now opens it, which gives the row chevron its real target.
  The tag sheet stays reachable from long-press bulk tagging only.
- View: avatar, signed amount, name, tag pill, then a details card (type, date, time, paid via,
  source, ref no.) and "Matched from your note" when `chatMessageId` is set.
- Edit: amount, type (Spent / Received / Transfer with direction), description, tag, paid via, date,
  time. Delete is offered only for cash/manual rows; an SMS row cannot be deleted, only re-typed.
- Once any cash row exists, unhide the Cash and Bank chips, the Cash column and the scope pill on the
  Log screen. A cheap `SELECT EXISTS(... entrySource = 'CASH')` Flow decides this.

## Phase 3 - Chat agent (quick log)

Depends on: phase 2. Design: `screens/Chat.dc.html`, `pics/Chat (matches SMS).png`.

One chat input, three modes, decided in plain Kotlin before any model call. Suggested router rule,
to be confirmed with the user when phase 3 is specced:
1. A reply that parses as a date alone is REDATE.
2. Text ending in `?`, or starting with a question word (how, what, show, which, when) and holding
   no amount, is ASK.
3. Anything else is LOG.

The three modes:
- **REDATE**: the reply is only a date ("1st dec", "2md dec") and replies to an earlier note. Plain
  code moves that note's entries to the date and re-runs matching. No model call. The bot confirms
  in one short line.
- **ASK**: the text is a question, such as "how much on food last month?". It goes to the existing
  tool-calling loop (`ChatViewModel.runLoop` -> `GeminiAgent.nextStep` -> `AgentTools`), unchanged.
- **LOG**: everything else. **One** `LlmClient.generateJson` call turns the note into items using
  the HANDOFF JSON shape plus a share field. Then deterministic Kotlin matches each item to an SMS
  debit. The model never matches.

```kotlin
// what the single LOG call returns; amount is a string so money never passes through a Double
@Serializable
data class ParsedNote(val date: String?, val items: List<ParsedItem>)

@Serializable
data class ParsedItem(
    val amount: String,                                   // "86", "25k" is expanded by the model to "25000"
    val description: String,
    val category: String?,                                // one of AppConfig.TAGS, else null
    @SerialName("method_hint") val methodHint: String?,   // "cash" or null
    val approx: Boolean = false,
    @SerialName("your_share") val yourShare: String? = null, // "split between 2 of us" -> half
    val direction: String = "debit",                      // "credit" for received / stipend / refund / salary
    val date: String? = null,                             // overrides the note date for this item
)

data class MatchRequest(
    val item: ParsedItem,
    val day: LocalDate,
    val candidates: List<TransactionEntity>,              // SMS debits on day-1..day+1 with the exact amount
    val alreadyMatchedIds: Set<Long>,
)

sealed interface MatchOutcome {
    data class Matched(val transactionId: Long) : MatchOutcome
    data class Ambiguous(val candidateIds: List<Long>) : MatchOutcome
    data object NoMatch : MatchOutcome
    data object Cash : MatchOutcome
}

fun matchItem(request: MatchRequest): MatchOutcome
```
Matching rules (pure, unit-tested):
1. `methodHint = cash` gives Cash, with no SMS lookup.
2. `approx = true` is never auto-matched and always asks.
3. Candidates are exact amount, date ±1 day, not already matched. One candidate gives Matched.
4. With several, prefer a payee hint from the description, then the closest time. If still tied,
   Ambiguous: the card asks the user to pick.
5. None gives NoMatch.
- Matches apply immediately (description + tag written to the SMS row) with an Undo on the card.
- NoMatch items show a card with **Add as cash / Add as bank / Skip**. Money-in defaults to bank and
  spends default to cash.
- **Your share** is optional, computed by the model from phrases like "split between 2 of us" or
  "hiya owes 1k". It is shown on the confirmation card and editable later in the Transaction view.
  Totals use it. The balances screen uses the full amount.
- Chat history persists in `chat_messages` / `chat_items` (phase 2 tables).

## Phase 4 - Tag summary

Depends on: phase 2 (for yourShare in totals). Design: `screens/Tags.dc.html`, opened from the three
dots in the Chat header.
- Spent / Money in toggle. An overview card shows the tagged total, entry count, a tagged-vs-untagged
  bar, and "₹X still untagged (N entries) · Tag them". "Tag them" opens the Log with the Untagged chip.
- One row per tag, sorted by amount: name, entries, % of tagged, total, share bar. It expands to its
  entries, and each entry opens the Transaction view.
- Totals come from one grouped SQL query per month (`GROUP BY tag`), not from loading rows. Expanded
  entries load per tag.

## Phase 5 - Recurring charges tracker

Depends on: phase 2 (`recurring_charges` table).

**Finding from the user's real messages:** the app currently **throws away** the best recurring
signals. Advance notices such as "E-Mandate! Rs 139 will be deducted ... For Spotify India" and
"SmartPay Scheduled: Rs 1500 for KotakMF Bill ... will auto-debit" match
`AppConfig.NON_TRANSACTION_MARKERS` and are dropped by `NonTransactionFilter`. They are not
transactions, but they say exactly what will recur and for how much. Observed: SIP Rs 1,500 monthly
(KotakMF), Spotify went from Rs 59 to Rs 139, and "Google Play" Rs 89 is probably YouTube Premium
(the user confirms the label).

- Keep them out of `transactions`. Before the message is marked ignored, a notice parser (new
  templates in `templates.json`, not Kotlin regex) reads amount + merchant + date into
  `recurring_charges(payeeNormalized, label, amountPaise, previousAmountPaise, cadence, nextDueAt,
  lastSeenAt, source NOTICE/PATTERN)`.
- Second signal: repeated same-payee, same-amount debits at a roughly monthly interval, found by a
  query over `transactions`.
- **Flag price changes**: a new amount for a known charge keeps `previousAmountPaise` and shows
  "₹59 → ₹139".
- Past notices were already discarded during the backfill. The phase needs a one-off inbox rescan
  for notices only, bypassing the processed-message skip for the notice parser, never for transactions.
- UI: a list of charges with amount, cadence and next date, reachable from the Tag summary or chat.

## Phase 6 - Compare with balances (optional screen)

Depends on: phase 2 (`month_balances`). Design: `screens/Balance.dc.html`.
- Reached only from the spending card's "Compare with balances · optional" row, which is unhidden in
  this phase. If never filled in, nothing else changes.
- Bank: start of month + right now. Cash: start of month + "In wallet now". All are editable and
  typed in rupees via `parseAmountToPaise`.
- Bank balances are "filled from the balance in bank SMS". `"balance"` is currently a
  non-transaction marker, so balance messages are dropped too. Reading the balance needs a template
  and a store like phase 5's notices.
- Result per account: actually spent = start + received - now; not logged = actually spent - logged
  spent. Uses full amounts, not `yourSharePaise`.
- "Remind me on the 1st" is a WorkManager periodic job plus a notification.

## Phase 7 - Filters sheet

Depends on: phase 2 (method/type columns). Design: `screens/Filters.dc.html`.
- A bottom sheet over the Log: date (this month / last month / custom from-to), type (all / spent /
  received), tag multi-select including Untagged, amount min/max, paid via (UPI, Card, Bank transfer, Cash).
- The filter button next to search is unhidden in this phase.
- One DAO query with nullable parameters (`:from IS NULL OR ...`) so filtering happens in SQLite over
  ~3,000+ rows. The quick chips stay and combine with the sheet's filters. Reset and Apply as designed.
