# Task 19 - Union Bank, dark mode, Settings, app icon

Written by: Opus 5.5 (planner). Read `RULEBOOK.md` first, then `design-handoff/version 3/HANDOFF.md`
("Dark mode", "App icon"), then this file. Paths are relative to `app/src/main/java/com/aryan/expensetracker/`
(main) and `app/src/test/java/com/aryan/expensetracker/` (test) unless they start with `app/` or `res/`
(`res/` = `app/src/main/res/`).

This task has FOUR PARTS. Build them in order: A, B, C, D. Each part must build, pass tests, and be committed
on its own before the next starts. "Touch only the files listed" applies to each part.

## BINDING decisions (all parts)

1. No new dependency. No EncryptedSharedPreferences. The API key, name and theme go in the existing plain
   `SharedPreferences` (`AppPrefs`). That is acceptable for a sideloaded personal app with `allowBackup="false"`.
   The key is never logged and never put in a URL.
2. No Room schema change. `git diff app/schemas core/db` is empty at the end of every part.
3. The capture filter stays LOOSE (RULEBOOK section 2): a known, tracked bank sender + a money word + sane length.
4. A message the templates miss still falls through to the model. Nothing here drops a real transaction.
5. Test messages are SYNTHETIC: invented in the masked shapes, with made-up names, amounts and numbers. Never
   copy from the masked file or any real inbox. Never open `app/src/test/resources/samples.json`.
6. Hex colours: only in `core/ui/theme/DesignTokens.kt`, plus the launcher and window XML named in Parts B/D.
7. `Migration2To3.kt` frozen template-id lists are history. Do not touch them.

---

# PART A - Union Bank of India

## Goal

Read Union Bank SMS the same way as HDFC: sender gate, templates first, model for the rest, balances on the side.
The masked shape count is ~2,096 messages. About 1,965 are transactions, and the 12 templates below read about
1,960 of them. The rest are OTPs, offers and alerts. Most of those are closed out by the non-transaction filter,
and the few that are not go to the model, which is the existing safety net.

## Files (Part A)

| File | Change |
|---|---|
| `core/config/AppConfig.kt` | `BankInfo` + `BANKS`, money words, footers, markers, time skew, template id sets, bank-set version, notice version bump; delete `BANK_SENDER_KEYWORD` |
| `pipeline/capture/BankMessageFilter.kt` | bank list, `bankOfSender`, `BankTracking`, `isTrackedSender` |
| `pipeline/capture/InboxBalanceScan.kt` | use `bankMessageFilter.isTrackedSender` |
| `pipeline/capture/InboxTimeFix.kt` | use `bankOfSender(sender) != null` |
| `pipeline/recurring/BankInboxSource.kt` | takes `BankMessageFilter`, uses `isTrackedSender` |
| `pipeline/extraction/NonTransactionFilter.kt` | strips safety footers before checking markers |
| `pipeline/extraction/MessageTemplate.kt` | `genericPayee` field |
| `pipeline/extraction/TransactionDraft.kt` | `isPayeeNamed: Boolean = true` |
| `pipeline/extraction/RegexExtractor.kt` | `time` group, `chooseTimedOccurredAt`, generic payee |
| `pipeline/extraction/LlmFallbackExtractor.kt` | comment wording only ("a bank changed a format") |
| `pipeline/MessagePipeline.kt` | blank `payeeNormalized` for a generic payee |
| `pipeline/tagging/AutoTagger.kt` | blank payee guard |
| `feature/transactions/TransactionDetailViewModel.kt` | blank payee guard in `updateRule` |
| `feature/transactions/RowText.kt` | `methodLabelOf` knows bank-transfer templates |
| `feature/onboarding/OnboardingScreen.kt` | text names both banks |
| `core/prefs/AppPrefs.kt` | `bankSetVersion` get/set |
| `core/ExpenseTrackerApp.kt` | one-time re-read when the bank set grows |
| `core/AppContainer.kt` | pass the filter to `BankInboxSource` |
| `app/src/main/assets/templates.json` | 12 Union templates, 1 notice, balance template edit + 1 new |
| `RULEBOOK.md` | sections 1 and 2 wording |
| test `pipeline/extraction/ExtractionFixtures.kt` | `realBalanceTemplates()` |
| tests | see "Tests (Part A)" |

## AppConfig.kt

Put `BankInfo` at the top of the file, outside the object, because a data class cannot be nested usefully in a
const object.

```kotlin
// one bank we read; senderKeyword is matched case-insensitively anywhere in the sender id (ADUNIONB, JM-UNIONB-S)
data class BankInfo(val id: String, val displayName: String, val senderKeyword: String)
```

Inside `AppConfig`:

```kotlin
// the banks whose sms are ours; the first local gate. order is display order in Settings
const val BANK_ID_HDFC: String = "hdfc"
const val BANK_ID_UNION: String = "union"
val BANKS: List<BankInfo> = listOf(
    BankInfo(BANK_ID_HDFC, "HDFC", "HDFC"),
    BankInfo(BANK_ID_UNION, "Union Bank", "UNIONB"),
)

// bump when a bank is added, so existing installs re-read the inbox once for that bank's past messages
const val BANK_SET_VERSION: Int = 2
```

- Delete `BANK_SENDER_KEYWORD`. Every caller moves to `bankOfSender` / `isTrackedSender`.
- `MONEY_WORDS` gets `"rs:"`, `" dr "` and `" cr "`. Union writes `Rs:250.00` and `A/c*4821 Dr Rs86.00`. These
  bodies already pass on "debited", "credited" or "a/c", so this is only belt and braces. Nothing is removed.
- Fix the comments on `BANK_TIME_ZONE` and `BANK_DATE_FORMATS` so they say "both banks", not "HDFC".
- Add this after `NON_TRANSACTION_MARKERS`:

```kotlin
// safety lines banks append to real alerts ("Never Share OTP/PIN/CVV"); removed before the markers are checked,
// or the "OTP" marker would throw away every Union credit
val NON_TRANSACTION_FOOTERS: List<String> = listOf("never share otp/pin/cvv", "never share pin/otp")
```

- `NON_TRANSACTION_MARKERS` gets `"has failed"`, `"successfully revoked"`, `"lien of"` and `"will be credited"`.
  These are Union's failed-transfer, mandate-revoked, lien and SB-interest-notice texts. Each carries a money word
  but is never a completed payment. `"OTP"` stays exactly as it is.
- `NOTICE_MARKERS` gets `"is scheduled on"`.
- `NOTICE_RESCAN_VERSION` goes from 1 to 2, so the rescan reads Union AutoPay notices.
- Add this after `MAX_BANK_DATE_LAG_DAYS`:

```kotlin
// a bank time of day a little after arrival is clock drift; further ahead it is a typo and arrival wins
const val BANK_CLOCK_SKEW_MS: Long = 10L * 60 * 1000
```

- `UPI_TEMPLATE_IDS` gets `"union_mob_debit"`, `"union_mob_credit"`, `"union_mob_reversal"`, `"union_mb_debit"`
  and `"union_autopay"`.
- `CARD_TEMPLATE_IDS` gets `"union_card_swipe"`.
- Add this new set:

```kotlin
val BANK_TRANSFER_TEMPLATE_IDS: Set<String> = setOf(
    "union_transfer_to", "union_imps_debit", "union_imps_credit", "union_neft_credit",
)
```

  "Mob Bk ref no" with a 12-digit reference is how Union writes a UPI payment. That is an assumption; see the risks.

## BankMessageFilter.kt

```kotlin
// what the user lets us read: capture on or off, and banks switched off in Settings (Part C wires real values)
data class BankTracking(val isCaptureOn: Boolean, val disabledBankIds: Set<String>)

private val TRACK_ALL = BankTracking(isCaptureOn = true, disabledBankIds = emptySet())

// the bank a sender id belongs to, whatever its prefix or case; null for every other sender
fun bankOfSender(sender: String): BankInfo? {
    for (bank in AppConfig.BANKS) {
        if (sender.contains(bank.senderKeyword, ignoreCase = true)) return bank
    }
    return null
}

class BankMessageFilter(private val tracking: () -> BankTracking = { TRACK_ALL }) {

    // read per call, so a Settings switch applies to the very next message
    fun isTrackedSender(sender: String): Boolean {
        val state = tracking()
        if (!state.isCaptureOn) return false
        val bank = bankOfSender(sender) ?: return false
        return bank.id !in state.disabledBankIds
    }

    fun looksLikeBankMessage(sender: String, body: String): Boolean  // as today, the sender line becomes isTrackedSender
}
```

- `InboxBalanceScan`: replace the sender check with `if (!bankMessageFilter.isTrackedSender(sender)) continue`.
- `BankInboxSource(context, bankMessageFilter)`: the same check. Update the `AppContainer` call to match.
- `InboxTimeFix`: `if (bankOfSender(sender) == null) continue`. This is a repair of rows we already hold, so it
  ignores the Settings switches.

## NonTransactionFilter.kt

```kotlin
class NonTransactionFilter(
    private val markers: List<String> = AppConfig.NON_TRANSACTION_MARKERS,
    private val footers: List<String> = AppConfig.NON_TRANSACTION_FOOTERS,
)
```

`isNonTransaction`: lowercase the body. Then, in a plain loop, `replace(footer, "")` for each footer. Then run the
existing marker loop. A real OTP sms ("482113 is OTP to complete ...") still contains "OTP" after the footers are
removed, so it is still caught.

## templates.json and MessageTemplate.kt

`TemplateJson` and `MessageTemplate` get `genericPayee: String? = null` as their LAST field, so existing positional
constructions still compile.
- `fixedPayee` is a real, stable counterparty, like `ATM`. It is learnable, and today's behaviour is unchanged.
- `genericPayee` is a placeholder for when the text names nobody, like `Mobile banking`. It is shown on the row
  but never learned.

Shared regex pieces, shown unescaped. In JSON every `\` doubles.
- ACCT `A/c\s*(?<acct>[\w*]+)`. Masked shapes have both `A/c *4821` and `A/c*4821`, and `takeLast(4)` drops the `*`.
- AMT `Rs[.:]?\s*(?<amount>[\d,]+(?:\.\d{1,2})?)`. Shapes include `Rs:1.11`, `Rs.1` and `Rs111.11`.
- WHEN `on\s+(?<date>\d{2}-\d{2}-\d{2,4})\s+(?<time>\d{2}:\d{2}(?::\d{2})?)`. Shapes include `05-12-2026 14:32:10`
  and `05-12-26 19:40`.

Append these in this order after `atm_withdrawal`. All start with `(?i)` and are not anchored, because the
prefix varies: "Union Bank of India ", "Your SB ", "Your CD " or nothing.

| id | dir | payee | pattern (unescaped, after `(?i)`) |
|---|---|---|---|
| `union_transfer_to` | DEBIT | text | `ACCT\s+Debited\s+(?:for\s+)?AMT\s+WHEN\s+to\s+(?<payee>.+?)\s+by\s+(?:IMPS\|NEFT\|RTGS)\s+ref\s+no\s+(?<ref>\d+)` |
| `union_mob_debit` | DEBIT | text, else generic `Mobile banking` | `ACCT\s+Debited\s+(?:for\s+)?AMT\s+WHEN\s+by\s+Mob\s+Bk\s+ref\s+no\s*(?<ref>\d*),?(?:\s*Fvg:\s*(?<payee>\S.*?)?)?\s+Avl\s+Bal` |
| `union_mob_credit` | CREDIT | generic `Mobile banking` | `ACCT\s+Credited\s+(?:for\s+)?AMT\s+WHEN\s+by\s+Mob\s+Bk\s+ref\s+no\s*(?<ref>\d*)\s+Avl\s+Bal` |
| `union_mob_reversal` | CREDIT | generic `Reversal` | `ACCT\s+Credited\s+(?:for\s+)?AMT\s+WHEN\s+by\s+Mob\s+Bk\s+Rev\s+Tran\s+ref\s+no\s*(?<ref>\d*)\s+Avl\s+Bal` |
| `union_mb_debit` | DEBIT | text (`Fv.`), else generic `Mobile banking` | `ACCT\s+Dr\s+AMT\s+WHEN\s+by\s+MB\s+(?<ref>\d+)(?:\s+Fv\.\s*(?<payee>[^,]*?))?\s*,?\s*Bal\s+Rs` |
| `union_card_swipe` | DEBIT | generic `Card swipe` | `ACCT\s+Debited\s+(?:for\s+)?AMT\s+WHEN\s+by\s+Debit\s+Card\s+Swipe` |
| `union_atm_debit` | DEBIT | fixed `ATM` | `ACCT\s+Debited\s+(?:for\s+)?AMT\s+WHEN\s+by\s+ATM\b` |
| `union_atm_credit` | CREDIT | generic `ATM deposit` | `ACCT\s+Credited\s+(?:for\s+)?AMT\s+WHEN\s+by\s+ATM\b` |
| `union_imps_debit` | DEBIT | generic `IMPS` | `ACCT\s+Debited\s+(?:for\s+)?AMT\s+WHEN\s+by\s+IMPS\s+ref\s+no\s*(?<ref>\d+)` |
| `union_imps_credit` | CREDIT | generic `IMPS` | `ACCT\s+Credited\s+(?:for\s+)?AMT\s+WHEN\s+by\s+IMPS\s+ref\s+no\s*(?<ref>\d+)` |
| `union_neft_credit` | CREDIT | text | `ACCT\s+Credited\s+(?:for\s+)?AMT\s+WHEN\s+by\s+(?:NEFT\|RTGS)/\s*(?<payee>.+?)\s+(?:UTR:\s*(?<ref>\w+)\s+)?Avl\s+Bal` |
| `union_autopay` | DEBIT | text | `debited\s+with\s+AMT\s+on\s+(?<date>\d{2}/\d{2}/\d{4})\s+towards\s+(?<payee>.+?)\s+UPI\s+AutoPay` |

The `\|` above is a table escape; in JSON it is a plain `|`. Expand ACCT, AMT and WHEN inline, because the JSON has
no macros. One example, `union_mob_credit`, as it must appear in the file:

```json
{
  "id": "union_mob_credit",
  "direction": "CREDIT",
  "genericPayee": "Mobile banking",
  "pattern": "(?i)A/c\\s*(?<acct>[\\w*]+)\\s+Credited\\s+(?:for\\s+)?Rs[.:]?\\s*(?<amount>[\\d,]+(?:\\.\\d{1,2})?)\\s+on\\s+(?<date>\\d{2}-\\d{2}-\\d{2,4})\\s+(?<time>\\d{2}:\\d{2}(?::\\d{2})?)\\s+by\\s+Mob\\s+Bk\\s+ref\\s+no\\s*(?<ref>\\d*)\\s+Avl\\s+Bal"
}
```

Notes the implementer must keep:
- An empty `ref` ("ref no  Avl Bal") gives a blank group, and `groupOrNull` already turns that into null.
- An empty `Fvg:` gives a null payee, so the generic payee is used.
- Families left to the model on purpose: "by Transfer", "by BRANCH", "by E-Banking" (about 4 messages); the RTGS
  credit if its payee runs past `MAX_PAYEE_LENGTH`; and "Transaction for Rs ... to myaccount has been completed"
  (3 messages; see the risks).

Notice, appended to `notices`:

```json
{
  "id": "union_autopay_notice",
  "cadence": "MONTHLY",
  "pattern": "(?is)upi autopay for\\s+(?<payee>.+?)\\s+debit of\\s+rs[.:]?\\s*(?<amount>[0-9,]+(?:\\.[0-9]{1,2})?)\\s+is scheduled",
  "datePattern": "(?i)\\bscheduled on\\s+(?<date>[0-9]{2}/[0-9]{2}/[0-9]{4})"
}
```

That message carries "sufficient balance", so the existing `balance` marker already routes it to
`recordNoticeQuietly`.

Balance templates:
- `avl_bal`: change `(?:INR|Rs\.?)` to `(?:INR|Rs[.:]?)`, so "Avl Bal Rs:10450.50" reads. This only loosens the
  pattern, so HDFC readings are unchanged.
- Add the short form after it:

```json
{ "id": "short_bal", "pattern": "(?is)a/c\\s*(?<acct>[\\w*]+)\\s+dr\\b.*?,\\s*bal\\s+rs[.:]?\\s*(?<balance>[\\d,]+(?:\\.\\d{1,2})?)" }
```

## RegexExtractor.kt

```kotlin
private const val GROUP_TIME = "time"

// in toDraft: the text names the payee, else a real fixed counterparty, else a placeholder that is never learned
val textPayee = groupOrNull(matcher, GROUP_PAYEE)?.trim()
val payee = textPayee ?: template.fixedPayee ?: template.genericPayee
...
occurredAt = occurredAtOf(groupOrNull(matcher, GROUP_DATE), groupOrNull(matcher, GROUP_TIME), receivedAt),
isPayeeNamed = textPayee != null || template.fixedPayee != null,
```

```kotlin
// a date with a time of day (Union) is trusted to the second when sane; a bare date keeps today's day-only rule
private fun occurredAtOf(dateText: String?, timeText: String?, receivedAt: Long): Long {
    val dayStart = parseBankDateOrNull(dateText, receivedAt) ?: return receivedAt
    val time = parseTimeOrNull(timeText) ?: return chooseOccurredAt(dayStart, receivedAt)
    val day = Instant.ofEpochMilli(dayStart).atZone(BANK_ZONE).toLocalDate()
    return chooseTimedOccurredAt(day.atTime(time).atZone(BANK_ZONE).toInstant().toEpochMilli(), receivedAt)
}

// arrival is still the guard: a bank time ahead of it beyond drift, or older than the lag window, is a typo
internal fun chooseTimedOccurredAt(bankMillis: Long, receivedAt: Long): Long {
    if (bankMillis > receivedAt + AppConfig.BANK_CLOCK_SKEW_MS) return receivedAt
    if (bankMillis < receivedAt - TimeUnit.DAYS.toMillis(AppConfig.MAX_BANK_DATE_LAG_DAYS)) return receivedAt
    return bankMillis
}
```

`parseTimeOrNull(text)` calls `LocalTime.parse(text)`, which reads both `HH:mm` and `HH:mm:ss`. It returns null
for blank text or on a `DateTimeParseException`. `parseBankDate` is then unused, so delete it.
`chooseOccurredAt` is unchanged, and so is every HDFC template, because none of them declares `time`.

## MessagePipeline.kt, AutoTagger.kt, TransactionDetailViewModel.kt

- `MessagePipeline.save`:
  `val payeeNormalized = if (draft.isPayeeNamed) payeeNormalizer.normalize(draft.payeeRaw) else ""`.
  A blank key is the existing "never teaches a rule" convention (`NoteRows.kt:69`). The recurring pattern query
  already skips `''`, so about 1,000 "Mobile banking" rows never become one payee rule or a fake recurring charge.
- `AutoTagger.tagFor`: first line
  `if (payeeNormalized.isBlank()) return if (amountPaise < AppConfig.DAILY_SPEND_MAX_PAISE) AppConfig.TAG_DAILY_SPENDS else null`.
  - A blank payee never reaches `findByPayee` or `countByPayee`.
  - A small no-payee Union debit is treated like a small payee seen once. Otherwise the upgrade backfill would add
    roughly a thousand rows to Untagged.
  - Only the pipeline calls `tagFor`, so chat and cash rows are unaffected.
- `TransactionDetailViewModel.updateRule`: after the NONE check, `if (after.payeeNormalized.isBlank()) return`.
  Today a tag edit on a chat or cash row upserts a rule for `""`.

## RowText.kt

`methodLabelOf`: add `if (templateId in AppConfig.BANK_TRANSFER_TEMPLATE_IDS) return AppConfig.METHOD_BANK_TRANSFER`.

## One-time re-read (AppPrefs.kt, ExpenseTrackerApp.kt)

Union messages already in the inbox were filtered out, and `lastSeenSmsAt` moved past them. Without this step,
existing installs never import them.

```kotlin
// AppPrefs
fun getBankSetVersion(): Int = preferences.getInt(KEY_BANK_SET_VERSION, 1)
fun setBankSetVersion(version: Int)
```

```kotlin
// ExpenseTrackerApp.onCreate, before InboxCatchUpScheduler.enqueue: a newly added bank's past sms need one full re-read; hashes stop repeats
val prefs = container.appPrefs
if (prefs.getBankSetVersion() < AppConfig.BANK_SET_VERSION) {
    prefs.setBackfillDone(false)
    prefs.setBankSetVersion(AppConfig.BANK_SET_VERSION)
}
```

`catchUp()` with backfill not done runs `backfill()` from `BACKFILL_DAYS`. HDFC messages already processed are
skipped by `processedMessageDao.exists(hash)`.

## OnboardingScreen.kt

"Expense Tracker reads your HDFC and Union Bank SMS on this phone and turns them into transactions."

## Transfers between your own HDFC and Union accounts: why they are NOT handled

Once both banks are read, moving money from one to the other saves an HDFC DEBIT, counted in Spent, and a Union
CREDIT, counted in Received. The data model has no bank-to-bank transfer type: `TRANSFER_*` is only
BANK_TO_CASH and CASH_TO_BANK, and the Txn edit screen offers only those two. So neither code nor the user can
book it correctly today. That needs a design and a schema decision, which is out of scope. A later task can pair
the two rows: both SMS usually carry the same UPI/IMPS reference, in opposite directions.

## Balances screen: why it is NOT changed

`BalanceSnapshotDao.observeLatestBefore` returns the newest snapshot from any account. With both banks the
"bank now" prefill shows whichever bank texted last. HANDOFF lists "More than one bank account" as not designed:
the screen has one bank box and one "start of month". Summing per account changes what the screen means, so it
needs a design. The prefill stays editable. Recorded as an open question; no code change in this task.

## RULEBOOK.md (Part A)

- Section 1, second sentence:
  "It reads HDFC and Union Bank of India SMS, extracts amount / merchant / direction with regex templates (Gemini for
  what they miss), categorizes them, stores everything on the phone, and learns from the user's corrections."
- Section 2, capture-filter bullet, first sentence:
  "The capture filter - sender matches a bank in `AppConfig.BANKS` (case-insensitive substring: `HDFC`, `UNIONB`)
  AND body contains a money word - runs BEFORE the queue, so anything it drops is lost permanently."
- Section 2, add after the "Measured on 3,248..." line:
  "Union Bank of India: 12 templates read about 1,960 of the ~1,965 transaction shapes in a 2,096-message masked
  sample."

## Tests (Part A)

Existing tests that change:
- `RegexExtractorTest.loadsEveryShippedTemplate`: 8 becomes 20.
- `BankMessageFilterTest`: no edits needed. The default constructor still works, and `AX-ICICIB` still fails.
- Every other existing test must pass unchanged, including the corpus tests, which skip when samples.json is absent.

New, all pure and all synthetic. These are example bodies in the masked shapes; the numbers are invented:

```text
U_MOB    = "A/c *4821 Debited for Rs:250.00 on 05-12-2026 14:32:10 by Mob Bk ref no 634211878921 Avl Bal Rs:10450.50 -Union Bank of India"
U_FVG    = "Union Bank of India A/c *4821 Debited Rs:1200.00 on 05-12-2026 09:15:42 by Mob Bk ref no 634211878922, Fvg:    RAVI KUMA Avl Bal Rs:9250.50. Not you?Call 18000000000/SMS BLOCK 4821 to 9000000000"
U_CREDIT = "A/c *4821 Credited for Rs:600.00 on 05-12-2026 18:02:11 by Mob Bk ref no 634211878923 Avl Bal Rs:9850.50.Never Share OTP/PIN/CVV-Union Bank of India"
U_NOREF  = "A/c *4821 Credited for Rs:1.00 on 05-12-2026 08:00:00 by Mob Bk ref no  Avl Bal Rs:9851.50.Never Share OTP/PIN/CVV-Union Bank of India"
U_SHORT  = "Union Bank of India A/c*4821 Dr Rs86.00 on 05-12-26 19:40 by MB 634211878924 Fv.CHAI POI, Bal Rs9764.50 Not U?Call 18000000000/SMS BLOCK 4821 to 9000000000"
U_CARD   = "Union Bank of India  A/c *4821 Debited Rs:499.00 on 05-12-2026 20:11:05 by Debit Card Swipe Avl Bal Rs:9265.50. Not you?Call 18000000000/SMS BLOCK 4821 to 9000000000"
U_TO     = "Union Bank of India A/c *4821 Debited Rs:15000.00 on 05-12-2026 11:00:00 to ASHA VERMA by IMPS ref no 634211878925 Avl Bal Rs:4265.50. Not you?Call 18000000000/SMS BLOCK 4821 to 9000000000"
U_NEFT   = "Your SB A/c *4821 Credited for Rs.25000.00 on 05-12-2026 10:30:00 by NEFT/ ACME LABS PVT UTR: N123456789012345 Avl Bal Rs.29265.50 -Union Bank of India"
U_ATM    = "Your SB A/c *4821 Debited for Rs.2000.00 on 05-12-2026 12:00:00 by ATM Avl Bal Rs.2265.50 -Union Bank of India"
U_AUTO   = "Dear Ravi, Your account has  been successfully debited with Rs.119.00 on 05/12/2026 towards SPOTIFY IN UPI AutoPay-Union Bank of India"
U_OTP    = "482113 is OTP to complete the transaction of Rs.5000.00 to myaccount Ref Id 4C2D11. PLS DO NOT SHARE WITH ANYONE. - Union Bank of India"
U_FAILED = "Your transaction request to a/c no. XXXXXXXXXXX4821 for amount Rs. 450.00 has failed due to REMITTER Bank CBS Unavailable (UPI Ref no 634211878926). -Union Bank of India"
```

`BankMessageFilterTest`:
- These senders pass with U_MOB: `ADUNIONB`, `JM-UNIONB-S`, `AXunionB` and `UNIONB-T`. `bankOfSender("AXunionB")?.id`
  is `union`.
- U_SHORT passes.
- With `BankTracking(true, setOf("union"))`, a Union sender fails and `VM-HDFCBK` passes.
- With `BankTracking(false, emptySet())`, every sender fails.

`NonTransactionFilterTest` (new file):
- U_CREDIT and U_NOREF are not non-transactions.
- U_OTP and U_FAILED are.
- The existing HDFC OTP text "123456 is your OTP for login" still is.

`RegexExtractorTest` (all values are exact):
- U_MOB: 25_000 paise, DEBIT, payee "Mobile banking", `isPayeeNamed` false, ref "634211878921", tail "4821",
  `union_mob_debit`.
- U_FVG: payee "RAVI KUMA", `isPayeeNamed` true, `union_mob_debit`.
- U_CREDIT: CREDIT, `union_mob_credit`. U_NOREF: ref null.
- U_SHORT: 8_600, payee "CHAI POI", `union_mb_debit`, with the time read from the two-digit year date.
- U_CARD: "Card swipe", `union_card_swipe`. U_TO: "ASHA VERMA", `union_transfer_to`.
- U_NEFT: payee "ACME LABS PVT", ref "N123456789012345". U_ATM: payee "ATM", `isPayeeNamed` true.
- U_AUTO: 11_900, "SPOTIFY IN", `union_autopay`, occurredAt by the day-only rule.
- Time of day: with arrival 2026-12-05 14:32:40 IST, U_MOB's occurredAt is 14:32:10 IST that day.
  With arrival 12:00 the same day, the bank time is 2.5 h ahead, so occurredAt is the arrival.
  With arrival 2026-12-20, the bank time is 15 days back, so occurredAt is the arrival.
- `chooseTimedOccurredAt` at exactly `+BANK_CLOCK_SKEW_MS` keeps the bank time; one ms more gives the arrival.
- An existing HDFC message still keeps `isPayeeNamed` true and its old occurredAt (current tests cover this).

`ExtractionFixtures.kt` (test, touched): add `realBalanceTemplates()`, which reads the same file as `realTemplates()`
through `loadBalanceTemplates`.

`BalanceReaderTest` (new file; it uses `realBalanceTemplates()`):
- U_MOB gives 1_045_050 with tail "4821".
- U_SHORT gives 976_450.
- U_ATM ("Avl Bal Rs.2265.50") gives 226_550.

`NonTransactionFilterTest`, corpus guard. It uses `loadSampleCorpus()`, returns early when that is absent, and never
prints a body. No corpus message that the shipped templates read may contain `"has failed"`,
`"successfully revoked"`, `"lien of"` or `"will be credited"`. This proves the new markers drop no real HDFC
transaction.

`MessagePipelineTest`: a draft with `isPayeeNamed = false` is saved with `payeeNormalized == ""`. A 50_000-paise
one gets no tag.
`AutoTaggerTest`: `tagFor("", 10_000)` is "Daily spends", and `tagFor("", 50_000)` is null. Neither calls the
rule DAO; the fake asserts this. `RowTextTest`: `methodLabelOf("union_neft_credit")` is "Bank transfer",
and `methodLabelOf("union_card_swipe")` is "Card".

## Done when (Part A)

- [ ] Build and tests pass. `git grep BANK_SENDER_KEYWORD` is empty.
- [ ] `git grep -n "HDFC" -- '*.kt'` under main shows only `AppConfig.BANKS`, the onboarding sentence, and
      comments that name both banks.
- [ ] Union credits carrying the OTP footer reach the templates. Real OTPs are still ignored.
- [ ] Rows from no-payee Union debits read "Mobile banking" or "Card swipe", and tagging one never tags the others.
- [ ] On an upgraded install, past Union SMS appear after one launch, with no duplicate HDFC rows.

---

# PART B - Dark mode (version 3 slate palette)

## Goal

Every screen follows the system theme by default. A stored preference can pin Light or Dark, and changing it
recolours the app at once. Part C adds the control. Light looks exactly as it does today.

## The one structural change

In light, `#52694B` is both the green FILL and the green TEXT. In dark they differ: the fill is `#6E9470` with dark
text, and green text and icons are `#8DB38C`. So:
- `colorScheme.primary` means FILL only: buttons, the active chip, the user bubble, the send button, the
  switch-on track and the primary choice pill.
- `LocalExtraColors.current.greenText` is green used as TEXT, an ICON, or a cursor.
- The spending card and tag overview card are green in light and slate `#222B33` in dark. They use the `hero*`
  roles, never `primary`.

## Files (Part B)

| File | Change |
|---|---|
| `core/ui/theme/DesignTokens.kt` | dark tokens + 2 light ones |
| `core/ui/theme/Theme.kt` | `ExtraColors` new roles, light and dark sets, dark scheme, `ExpenseTrackerTheme(isDark)` |
| `core/prefs/ThemeSetting.kt` (new) | observable mode + `isDarkFor` |
| `core/prefs/AppPrefs.kt` | `themeMode` get/set |
| `core/AppContainer.kt` | `val themeSetting = ThemeSetting(appPrefs)` |
| `core/config/AppConfig.kt` | `THEME_SYSTEM/LIGHT/DARK`; delete `SHEET_SCRIM_ALPHA` |
| `MainActivity.kt` | collect the mode, theme + system bar icons follow it |
| `app/src/main/AndroidManifest.xml` | `android:theme="@style/Theme.ExpenseTracker"` |
| `res/values/themes.xml`, `res/values-night/themes.xml` (new) | window theme, light / dark parent |
| `res/values/colors.xml`, `res/values-night/colors.xml` (new) | `window_background` |
| screen files in the table below | colour roles only, no layout change |
| `RULEBOOK.md` | sections 10 and 11 |

## DesignTokens.kt

Change the object comment to "version 3 HANDOFF tokens, light and dark". Add the light tokens:

```kotlin
// the filters sheet's dim: the text colour at 45%, as the design's rgba(38,48,34,.45)
val SCRIM: Color = Color(0x73263022)
// white overlays (quote fill, scope pill, card hairline) are white in both themes
val OVERLAY_WHITE: Color = Color(0xFFFFFFFF)
```

Dark tokens come from HANDOFF "Dark mode". The off-track is `#36424B`, from `BalanceDark.dc.html` line 168.

```kotlin
val DARK_BACKGROUND: Color = Color(0xFF0F1418)
val DARK_SURFACE: Color = Color(0xFF171E24)
val DARK_SOFT_FILL: Color = Color(0xFF222B33)
val DARK_SELECTED_SEGMENT: Color = Color(0xFF2E3A44)
val DARK_BORDER: Color = Color(0xFF1E262D)
val DARK_INPUT_BORDER: Color = Color(0xFF2A343C)
val DARK_DIVIDER: Color = Color(0xFF1B2228)
val DARK_TINTED_PANEL: Color = Color(0xFF131A1F)
val DARK_TEXT: Color = Color(0xFFE4E9ED)
val DARK_TEXT_SECONDARY: Color = Color(0xFFA0AAB3)
val DARK_PLACEHOLDER: Color = Color(0xFF78838C)
val DARK_TEXT_ON_SOFT_CARD: Color = Color(0xFFB6BFC7)
val DARK_PRIMARY: Color = Color(0xFF6E9470)
val DARK_ON_PRIMARY: Color = Color(0xFF0F1418)
val DARK_BUBBLE_TEXT_SECONDARY: Color = Color(0xFF38463A)
val DARK_GREEN_TEXT: Color = Color(0xFF8DB38C)
val DARK_RECEIVED: Color = Color(0xFF7FC98A)
val DARK_WARNING: Color = Color(0xFFE0A85A)
val DARK_DANGER: Color = Color(0xFFF08A7A)
val DARK_TRACK_OFF: Color = Color(0xFF36424B)
// rgba(0,0,0,0.62)
val DARK_SCRIM: Color = Color(0x9E000000)
```

The dashed Untagged border is `#609966` in both themes, so `ACCENT_STRONG` is reused.

## Theme.kt

`ExtraColors` keeps its six fields and adds these:

| field | light | dark | used for |
|---|---|---|---|
| `greenText` | `PRIMARY` | `DARK_GREEN_TEXT` | green text, icons, cursors |
| `heroFill` | `PRIMARY` | `DARK_SOFT_FILL` | spending card, tag overview card |
| `onHero` | `ON_PRIMARY` | `DARK_TEXT` | big number, values, links on those cards |
| `onHeroSecondary` | `SOFT_FILL` | `DARK_TEXT_ON_SOFT_CARD` | small labels on those cards |
| `overlay` | `OVERLAY_WHITE` | `OVERLAY_WHITE` | base of every `rgba(255,255,255,a)` |
| `onBubbleSecondary` | `SOFT_FILL` | `DARK_BUBBLE_TEXT_SECONDARY` | time and quote text in the user bubble |
| `selectedSegment` | `SURFACE` | `DARK_SELECTED_SEGMENT` | picked segment in a toggle |
| `toggleKnob` | `SURFACE` | `DARK_TEXT` | switch thumb |
| `placeholder` | `TEXT_SECONDARY` | `DARK_PLACEHOLDER` | empty-field hint text |
| `scrim` | `SCRIM` | `DARK_SCRIM` | sheet dim |

The existing six fields in dark:

| field | dark value |
|---|---|
| `divider` | `DARK_DIVIDER` |
| `accentLine` | `DARK_GREEN_TEXT` (the markup swaps `#9DC08B` for `#8DB38C` on lines and chevrons) |
| `accentStrong` | `ACCENT_STRONG` |
| `danger` | `DARK_DANGER` |
| `askFill` | `DARK_TINTED_PANEL` |
| `trackOff` | `DARK_TRACK_OFF` |

The dark scheme `darkColorScheme(...)` sets the same role list as light, mapped like this. Never leave a role at
Material's default.

| role | dark token |
|---|---|
| primary, secondary | `DARK_PRIMARY` |
| onPrimary, onSecondary, onTertiary, onError | `DARK_ON_PRIMARY` |
| primaryContainer, secondaryContainer, tertiaryContainer, surfaceVariant, surfaceContainerHighest | `DARK_SOFT_FILL` |
| onPrimaryContainer, onSecondaryContainer, inversePrimary | `DARK_GREEN_TEXT` |
| tertiary, onTertiaryContainer | `DARK_RECEIVED` |
| background, surfaceDim, inverseOnSurface, errorContainer | `DARK_BACKGROUND` |
| onBackground, onSurface, inverseSurface | `DARK_TEXT` |
| surface, surfaceTint, surfaceBright, surfaceContainerLowest, Low, plain, High | `DARK_SURFACE` |
| onSurfaceVariant | `DARK_TEXT_SECONDARY` |
| error, onErrorContainer | `DARK_WARNING` |
| outline | `DARK_INPUT_BORDER` |
| outlineVariant | `DARK_BORDER` |

```kotlin
// the system theme by default, or the one pinned in Settings; both palettes come from DesignTokens
@Composable
fun ExpenseTrackerTheme(isDark: Boolean, content: @Composable () -> Unit) {
    val extra = if (isDark) DARK_EXTRA_COLORS else LIGHT_EXTRA_COLORS
    val scheme = if (isDark) DARK_COLOR_SCHEME else LIGHT_COLOR_SCHEME
    CompositionLocalProvider(LocalExtraColors provides extra) {
        MaterialTheme(colorScheme = scheme, typography = AppTypography, content = content)
    }
}
```

Rename the light vals to `LIGHT_*`. The light values do not change.

## ThemeSetting.kt (new, core/prefs/)

```kotlin
// the theme choice as observable state: Settings writes it, MainActivity recolours on the next frame, no restart
class ThemeSetting(private val appPrefs: AppPrefs) {
    private val modeState = MutableStateFlow(appPrefs.getThemeMode())
    val mode: StateFlow<String> = modeState

    fun set(mode: String) {
        appPrefs.setThemeMode(mode)
        modeState.value = mode
    }
}

// SYSTEM follows the phone; an unknown stored value is treated as SYSTEM
fun isDarkFor(mode: String, isSystemDark: Boolean): Boolean {
    if (mode == AppConfig.THEME_DARK) return true
    if (mode == AppConfig.THEME_LIGHT) return false
    return isSystemDark
}
```

- `AppPrefs`: `getThemeMode()` defaults to `AppConfig.THEME_SYSTEM`. Add `setThemeMode(mode)`.
- `AppConfig`: `THEME_SYSTEM = "SYSTEM"`, `THEME_LIGHT = "LIGHT"`, `THEME_DARK = "DARK"`.

## MainActivity.kt

```kotlin
// the theme follows the stored mode; bar icons are re-applied whenever it flips, since auto() would follow only the phone
setContent {
    val container = (application as ExpenseTrackerApp).container
    val mode by container.themeSetting.mode.collectAsState()
    val isDark = isDarkFor(mode, isSystemInDarkTheme())
    DisposableEffect(isDark) {
        applySystemBars(isDark)
        onDispose {}
    }
    ExpenseTrackerTheme(isDark) { AppNavHost() }
}

private fun applySystemBars(isDark: Boolean) {
    val scrim = DesignTokens.SYSTEM_BAR_SCRIM
    val style = if (isDark) SystemBarStyle.dark(scrim) else SystemBarStyle.light(scrim, scrim)
    enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
}
```

Keep one `applySystemBars(...)` call in `onCreate` before `setContent`. Without it, the first frame lays out
without edge-to-edge and the insets jump. That call uses
`isDarkFor(container.themeSetting.mode.value, isNightConfig())`, where
`isNightConfig()` is `(resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES`.
The `DisposableEffect` re-applies it on every flip. Replace the old "light-only" block with this.

## Window theme (launch flash)

Before Compose draws its first frame, the window background shows. Add these files:
- `res/values/colors.xml`: `<color name="window_background">#FAFBF5</color>`
- `res/values-night/colors.xml`: `<color name="window_background">#0F1418</color>`
- `res/values/themes.xml`: `Theme.ExpenseTracker`, parent `android:Theme.Material.Light.NoActionBar`, with
  `android:windowBackground` set to `@color/window_background`.
- `res/values-night/themes.xml`: the same style with parent `android:Theme.Material.NoActionBar`.

In the manifest, set `android:theme="@style/Theme.ExpenseTracker"`. Known gap: if the app is pinned to the
opposite of the phone's theme, the first frame flashes the phone's colour. That is acceptable.

## Screen call sites

Abbreviations: `x` = `LocalExtraColors.current`; "text/icon" means replace `colorScheme.primary` with `x.greenText`.
Fill uses of `primary` stay.

| File | Change |
|---|---|
| `core/nav/AppBottomBar.kt` | `selectedIconColor` = `x.greenText` |
| `feature/balances/AccountCard.kt:70` | icon: text/icon |
| `feature/balances/BalanceInput.kt:60` | cursor: text/icon |
| `feature/balances/BalancesScreen.kt:162` | back icon: text/icon |
| `feature/balances/ReminderRow.kt` | `checkedThumbColor` and `uncheckedThumbColor` = `x.toggleKnob`; track stays `primary` / `trackOff` |
| `feature/chat/ChatBubbles.kt` | `:57` day pill text: text/icon. `:99`, `:123`, `:128` (`primaryContainer` text inside the bubble): `x.onBubbleSecondary`. `:115` quote fill: `x.overlay.copy(alpha = QUOTE_FILL_ALPHA)`. `:207-208` Undo: text/icon. Bubble `:86` and its text `:94` stay. |
| `feature/chat/ChatInputBar.kt` | `:143` cursor: text/icon. `:153` placeholder: `x.placeholder`. Send button `:168` stays. |
| `feature/chat/ChatMenu.kt:43`, `ChatScreen.kt:118`, `SwipeToReply.kt:81` | icons: text/icon |
| `feature/chat/NoteCardView.kt` | `:96`, `:146`, `:254`, `:258`: text/icon. `:235`: the else branch only, `x.greenText`. `:226-227` stay. |
| `feature/common/MonthButton.kt:26` | `val primary` becomes `x.greenText` (it tints an icon) |
| `feature/common/PillChip.kt:23` | the else branch becomes `x.greenText` |
| `feature/common/TagPill.kt:42` | Untagged text: text/icon |
| `feature/recurring/LabelDialog.kt:46,50`, `RecurringScreen.kt:112` | text/icon |
| `feature/tags/OverviewCard.kt` | `:40` = `x.heroFill`. `onPrimary` (`:49`, `:76`, `:78`, `:79`) = `x.onHero`. `:59` track = `x.overlay.copy(alpha = …)`. Any `primaryContainer` text = `x.onHeroSecondary`. |
| `feature/tags/TagList.kt:81`, `TagSummaryHeader.kt:52` | text/icon |
| `feature/tags/TagSummaryHeader.kt` `ModeSegment` | the selected background `colors.surface` becomes `x.selectedSegment`; unselected text: text/icon |
| `feature/transactions/DetailEdit.kt:102` | Cancel: text/icon. Save fill `:114` stays. |
| `feature/transactions/DetailView.kt:94,114,116` | text/icon. Edit button `:174-180` stays. |
| `feature/transactions/EditFields.kt` | `:102` cursor and `:151` unselected text: text/icon. The selected segment background (`surface` near `:127-151`) becomes `x.selectedSegment`. |
| `feature/transactions/FilterFields.kt` | `:84`, `:163`: text/icon. `:109` else branch: `x.greenText`. `:178` placeholder: `x.placeholder`. The selected segment near `:60-84` becomes `x.selectedSegment`. |
| `feature/transactions/FiltersSheet.kt` | `:61` `scrimColor = x.scrim`. `:100`, `:113`: text/icon. Apply `:179-183` stays. |
| `feature/transactions/LogSearchRow.kt:48` | the else branch becomes `x.greenText` |
| `feature/transactions/RowAvatar.kt:39`, `SearchField.kt:37`, `SelectionBar.kt:34`, `TransactionDetailScreen.kt:84` | text/icon |
| `feature/transactions/SearchField.kt:53` | placeholder: `x.placeholder` |
| `feature/transactions/SpendingCard.kt` | `:56` = `x.heroFill`. Every `onPrimary` text/icon (`:71`, `:99`, `:101`, `:118`, `:130`) = `x.onHero`. `:90` and `:121` = `x.overlay.copy(alpha = …)`. `:129` label (`primaryContainer`) = `x.onHeroSecondary`. |

Line numbers are from commit `2cfeb06`. Before finishing, run `git grep -n "colorScheme.primary\b\|colors.primary\b\|scheme.primary\b"`
and check that every remaining hit is a fill. Any hit not in this table is the implementer's call under the
fill/text rule, and must be reported. The Untagged pill's dashed border already uses `accentStrong`.
`DetailView.kt:137-138` and `TagPill.kt:27-31` use `onPrimaryContainer`/`primaryContainer`, which map correctly in
both themes, so they do not change.

## RULEBOOK.md (Part B)

Replace the section 11 heading paragraph and the "Light theme only" bullet with:

```text
The source is `design-handoff/version 3/` (HANDOFF.md, screens/*.dc.html and their *Dark.dc.html twins, as markup).
Versions 1 and 2 are superseded.

- Light and dark. The app follows the system theme by default; Settings can pin Light or Dark (AppConfig.THEME_*).
  No dynamic (wallpaper) colour.
- Both palettes live in DesignTokens.kt (dark tokens prefixed DARK_). Theme.kt builds one ColorScheme and one
  ExtraColors per theme, every role set.
- Green has two jobs: `colorScheme.primary` is a FILL (buttons, active chips, user bubble, switch track);
  `LocalExtraColors.current.greenText` is green used as TEXT or an ICON. Never use `primary` for text or icons.
- The spending card and tag overview card use `heroFill` / `onHero` / `onHeroSecondary` (green in light, slate in dark).
- White overlays (`rgba(255,255,255,a)`) start from `overlay`, never from `onPrimary`, which is dark in dark mode.
```

Add to section 10 after the hardcoded colour bullet:

```text
  Exception: launcher-icon and window XML (`res/drawable/ic_launcher_*.xml`, `res/values*/colors.xml`) may hold hex
  values; each must copy a DesignTokens constant.
```

## Tests (Part B)

New `core/prefs/ThemeSettingTest.kt` for `isDarkFor` only (pure):
- DARK with the system light is true. LIGHT with the system dark is false.
- SYSTEM follows the system both ways. "garbage" follows the system.

There are no other test changes. Compose code is not unit-tested.

## Done when (Part B)

- [ ] Build and tests pass. `git grep -n "Color(0x" -- '*.kt'` hits only DesignTokens.kt.
- [ ] With the phone in dark, every screen matches its `*Dark.dc.html`:
  - the spending card and tag overview are slate with light text;
  - the user bubble is `#6E9470` with dark text and `#38463A` time;
  - pills and chevrons are `#8DB38C`;
  - the switch knob is light;
  - the filters scrim is black at 62%.
- [ ] With the phone in light, screenshots are unchanged from before the task.
- [ ] Status and navigation bar icons are light on dark, and dark on light.

---

# PART C - Settings (third tab)

## Goal

A third bottom tab, Settings (gear icon), after Log and Chat. It covers the profile name, theme, SMS capture and
banks, the Gemini key, re-reading the inbox, and deleting all data. It is not in the handoff; layout follows the
user's mockup in version 3 visual language:
- page padding 20;
- title `headlineMedium` (28/600);
- section labels `labelSmall` (12) SemiBold `onSurfaceVariant`, start padding 24, top 20, bottom 8;
- cards `surface` with a 1dp `outlineVariant` border, radius 18;
- rows min height 56 with 16 horizontal padding, title `bodyLarge` Medium and subtitle `labelSmall` `onSurfaceVariant`;
- dividers `x.divider` inset 16.

Hidden, not stubbed: every row works.

## Files (Part C)

| File | Change |
|---|---|
| `core/config/AppConfig.kt` | profile limits, labels |
| `core/prefs/AppPrefs.kt` | name, API key, capture on, disabled banks, `clearForReset` |
| `core/llm/GeminiClient.kt` | `ApiKeySource`, key read per call |
| `core/AppContainer.kt` | key source, `hasGeminiKey()`, tracked filter, `bankCounter`, `inboxRestart`, `dataReset` |
| `core/nav/AppNavHost.kt` | `SETTINGS`, `BANKS` routes |
| `core/nav/AppBottomBar.kt` | third tab |
| `core/ui/theme/LineIcons.kt` | `Gear` |
| `pipeline/capture/InboxCatchUpScheduler.kt` | `enqueueFresh`, `cancel` |
| `pipeline/MessageProcessingScheduler.kt` | `cancel` |
| `pipeline/capture/SmsReceiver.kt` | capture-off gate |
| `pipeline/capture/InboxCatchUpWorker.kt` | capture-off gate |
| `pipeline/capture/InboxBankCounter.kt` (new) | sender-only inbox count per bank |
| `feature/chat/ChatViewModel.kt`, `feature/chat/ChatScreen.kt` | key check becomes a provider |
| `feature/settings/SettingsScreen.kt` (new) | the screen |
| `feature/settings/SettingsViewModel.kt` (new) | state + actions |
| `feature/settings/SettingsRows.kt` (new) | section label, card, switch row, nav row, theme segments |
| `feature/settings/ProfileCard.kt` (new) | avatar, name, subtitle |
| `feature/settings/SettingsDialogs.kt` (new) | name, API key, delete confirm |
| `feature/settings/BanksScreen.kt` (new) | banks sub-screen |
| `feature/settings/BanksViewModel.kt` (new) | counts + switches |
| `feature/settings/SettingsText.kt` (new) | pure text helpers |
| `feature/settings/DataReset.kt` (new) | delete all data |
| `RULEBOOK.md` | section 2 key bullet |
| tests | see below |

## AppPrefs.kt

```kotlin
fun getProfileName(): String                // default ""
fun setProfileName(name: String)
fun getGeminiApiKey(): String               // default ""; never logged
fun setGeminiApiKey(key: String)
fun isSmsCaptureOn(): Boolean               // default true
fun setSmsCaptureOn(isOn: Boolean)
fun getDisabledBankIds(): Set<String>       // default empty; getStringSet, copied before returning
fun setDisabledBankIds(ids: Set<String>)
// Delete all data: everything goes except the theme and the saved key, which are settings, not data
fun clearForReset()
```

`clearForReset()` works in three steps:
1. Read the theme, the key and `bankSetVersion`.
2. `preferences.edit().clear().commit()`.
3. Write the three back.

`bankSetVersion` is kept because the reset already re-reads everything. Clearing it would trigger a second full
re-read on the next launch.

This also resets the bank switches, capture on, the profile name, the notice-rescan version, and backfill done.
That is intended: the inbox is re-read from scratch and the rescan card shows again.

## GeminiClient.kt

```kotlin
// where the key comes from at call time: the one saved in Settings, else the build's; never cached, never logged
fun interface ApiKeySource {
    fun currentKey(): String
}
```

- The constructor `apiKey: String` becomes `apiKeySource: ApiKeySource`.
- `post()` reads `val apiKey = apiKeySource.currentKey()` once per call. Step 1's blank check uses it.
- `buildRequest(payload, apiKey)` puts it in the header as today.
- `AppContainer`:
  `GeminiClient(httpClient, appPrefs, ApiKeySource { appPrefs.getGeminiApiKey().ifBlank { BuildConfig.GEMINI_API_KEY } }, json)`.
- `val hasGeminiKey: Boolean` becomes `fun hasGeminiKey(): Boolean`, using the same expression.

## ChatViewModel.kt, ChatScreen.kt

- The constructor `val hasApiKey: Boolean` becomes `private val keyCheck: () -> Boolean`.
- Add `val hasApiKey: Boolean get() = keyCheck()`. The two internal uses are unchanged.
- `ChatScreen` passes `{ container.hasGeminiKey() }`.
- A key saved in Settings is seen the next time Chat composes, with no restart.

## AppContainer.kt

```kotlin
val bankMessageFilter = BankMessageFilter { BankTracking(appPrefs.isSmsCaptureOn(), appPrefs.getDisabledBankIds()) }
val bankCounter: InboxBankCounter = InboxBankCounter(context.applicationContext)
// re-read from the start: backfill not done + REPLACE, so a running catch-up cannot swallow the request
val inboxRestart: InboxRestart = InboxRestart {
    appPrefs.setBackfillDone(false)
    InboxCatchUpScheduler.enqueueFresh(context.applicationContext)
}
val dataReset: DataReset = DataReset(context.applicationContext, database, appPrefs, balanceReminder)
```

`fun interface InboxRestart { fun restart() }` lives in `InboxCatchUpScheduler.kt`, so the view models stay
testable without WorkManager.

## Capture off (SmsReceiver.kt, InboxCatchUpWorker.kt)

`MessageCapture` moves `lastSeenSmsAt` past every message it skips, so "off" must stop before capture. Otherwise
turning it back on would lose what arrived meanwhile.
- `SmsReceiver.onReceive`: after the action check,
  `if (!(context.applicationContext as ExpenseTrackerApp).container.appPrefs.isSmsCaptureOn()) return`.
- `InboxCatchUpWorker.doWork`: after the permission check, `if (!container.appPrefs.isSmsCaptureOn()) return Result.success()`.
- The tracked filter also returns false when capture is off. That stops the balance scan and notice rescan too.
- Turning capture back on needs no re-read: the mark did not move, so the next catch-up gets everything.
  The view model enqueues a normal catch-up (`InboxCatchUpScheduler.enqueue`).

A switched-off BANK is different: the filter skips its messages and the mark moves on. So switching a bank back
ON calls `inboxRestart.restart()`. Hashes stop duplicates.

## InboxCatchUpScheduler.kt, MessageProcessingScheduler.kt

- `enqueueFresh(context)`: the same request as `enqueue`, with `ExistingWorkPolicy.REPLACE`.
- `cancel(context)` on both objects: `cancelUniqueWork(UNIQUE_WORK_NAME)` in try/catch, logging the class name once.

## InboxBankCounter.kt (new, pipeline/capture/)

```kotlin
// how many inbox sms each bank sent; reads the address column only, never a body
class InboxBankCounter(private val context: Context) {
    suspend fun countByBank(): AppResult<Map<String, Int>>   // IO; Failure when READ_SMS is missing or the query fails
}

// bank id to message count; a sender no bank claims is skipped
fun countSenders(senders: List<String>): Map<String, Int>
```

The query is `content://sms/inbox` with projection `arrayOf("address")` and no selection. Collect the addresses,
then call `countSenders`, which loops with `bankOfSender`. Check permission first with `ContextCompat.checkSelfPermission`.

## SettingsText.kt (pure)

```kotlin
fun profileNameOf(stored: String): String                          // blank -> "You"
fun profileInitialOf(stored: String): String                       // first letter uppercased; blank -> "Y"
fun maskedKeyOf(key: String): String                               // "•••• " + last 4; length <= 4 -> "••••"
fun bankNamesOf(ids: Collection<String>): String                   // in AppConfig.BANKS order: "HDFC, Union Bank"; empty -> "None"
fun detectedBanksOf(counts: Map<String, Int>): List<String>        // ids with count > 0, BANKS order
fun messagesFoundText(count: Int): String                          // "1 message found in inbox" / "N messages found in inbox"
fun captureSubtitleOf(input: CaptureLine): String
data class CaptureLine(val hasPermission: Boolean, val isOn: Boolean, val detected: List<String>)
```

`captureSubtitleOf` returns:
- with no permission: "SMS permission is off. Tap to allow.";
- when off: "Off. New bank SMS are not read.";
- with nothing detected: "No bank SMS found yet";
- otherwise: "<names> detected".

## SettingsViewModel.kt

```kotlin
data class SettingsDeps(
    val appPrefs: AppPrefs, val themeSetting: ThemeSetting, val bankCounter: InboxBankCounter,
    val inboxRestart: InboxRestart, val dataReset: DataReset, val hasBuiltInKey: Boolean, val appContext: Context,
)

data class SettingsUiState(
    val name: String, val themeMode: String, val isCaptureOn: Boolean, val hasSmsPermission: Boolean,
    val bankCounts: Map<String, Int>, val disabledBankIds: Set<String>,
    val savedKey: String, val isKeyShown: Boolean, val hasBuiltInKey: Boolean, val notice: String?,
)
```

Actions, one short function each:

| Action | What it does |
|---|---|
| `refresh(hasPermission)` | Called on resume. Re-reads prefs and recounts banks (counts kept empty on Failure). |
| `rename(name)` | Trims to `PROFILE_NAME_MAX_CHARS` and saves. |
| `pickTheme(mode)` | `themeSetting.set(mode)`. |
| `setCaptureOn(isOn)` | Saves. On true, `InboxCatchUpScheduler.enqueue(appContext)`. |
| `saveKey(key)` | Trims and saves; blank clears it. |
| `toggleKeyShown()` | Flips `isKeyShown`. |
| `reReadInbox()` | `inboxRestart.restart()`, notice "Reading your inbox again. New rows appear in the log." |
| `deleteAll()` | Launches `dataReset.deleteEverything()`. Notice "All data deleted. Reading your inbox again." on Success, "Could not delete. Nothing was changed." on Failure. |

Use the same `factory(container)` pattern as `OnboardingViewModel`.

## SettingsScreen.kt (top to bottom)

1. **Title** "Settings".
2. **ProfileCard.** A 48dp circle with `primaryContainer` fill and the initial in `titleMedium` `x.greenText`.
   Next to it, `profileNameOf(name)` in `titleSmall`, and under that "No account. Everything stays on this device."
   in `labelSmall`. Tapping the card opens the name dialog: a single-line field prefilled with the stored name,
   Save and Cancel.
3. **Appearance.** Row "Theme" with segments System / Light / Dark. It copies `ModeToggle`'s look: a
   `primaryContainer` track and an `x.selectedSegment` pick, as a private composable in `SettingsRows.kt`.
4. **Capture.**
   - Row "Read bank SMS". Subtitle is `captureSubtitleOf(...)`, with a switch (same colours as ReminderRow,
     including `x.toggleKnob`). Without permission there is no switch, a chevron instead, and tapping opens
     `Settings.ACTION_APPLICATION_DETAILS_SETTINGS` for `package:<packageName>` in try/catch.
   - Row "Banks tracked". Subtitle is the names of the enabled banks, with a chevron. It navigates to
     `Routes.BANKS`.
5. **AI.** Row "API key".
   - The subtitle is `maskedKeyOf(savedKey)`, or the full key when shown.
   - With no saved key, the subtitle is "Built-in key" when `hasBuiltInKey`, else "Not set".
   - A trailing text button reads "Show" or "Hide", and appears only when a key is saved.
   - Tapping the row opens the key dialog: a field (not prefilled), Save, Cancel, and "Remove saved key" when one exists.
   - Under the card, in `labelSmall`: "Used to read your chat notes. Stored on this device only."
6. **Data.**
   - Row "Re-read SMS inbox", subtitle "Picks up messages missed earlier. Nothing is duplicated." The row is HIDDEN
     while capture is off or SMS permission is missing, because the worker would do nothing (hidden, not stubbed).
   - Row "Delete all data" in `x.danger`. It opens a confirm dialog:
     - title "Delete all data?";
     - body "This deletes every transaction, tag, note, chat message, cash entry, balance and recurring charge
       on this phone. Your theme and API key are kept. Bank SMS are then read again from your inbox.";
     - buttons "Delete" in `x.danger` and "Cancel".
7. The `notice`, if any, as a `bodySmall` line under the Data card.

Permission state is re-checked on every resume. Use `LifecycleResumeEffect` from `androidx.lifecycle.compose`
(lifecycle-runtime-compose already comes in with navigation-compose). If that import does not resolve, use
`DisposableEffect` with a `LifecycleEventObserver` on `LocalLifecycleOwner`. Do not add a dependency. Use
`hasRequiredPermissions(context)` from onboarding.

## BanksScreen.kt + BanksViewModel.kt

- The header copies `RecurringScreen`'s back-arrow header, titled "Banks tracked".
- One card, with one row per `AppConfig.BANKS` entry: the display name, and as subtitle
  `messagesFoundText(count)`, "Counting…" while loading, or "SMS permission is off". Each row has a switch.
- Switching a bank off adds its id to the disabled set.
- Switching it on removes the id and calls `inboxRestart.restart()`.
- Under the card, in `labelSmall`: "A bank that is off is skipped when SMS arrive. Switching it back on re-reads the
  inbox."
- `BanksViewModel(appPrefs, bankCounter, inboxRestart)` has `refresh()`, `setBankOn(id, isOn)` and a state of
  counts + disabled ids.

## DataReset.kt

```kotlin
class DataReset(
    private val context: Context, private val database: AppDatabase,
    private val appPrefs: AppPrefs, private val balanceReminder: BalanceReminder,
) {
    // stop the workers, empty every table, reset prefs (theme and key kept), then read the inbox again from scratch
    suspend fun deleteEverything(): AppResult<Unit> = withContext(Dispatchers.IO) { ... }
}
```

Steps:
1. `MessageProcessingScheduler.cancel` and `InboxCatchUpScheduler.cancel`.
2. `database.clearAllTables()` in try/catch. On failure, log the class name and return Failure before touching prefs.
3. `balanceReminder.setOn(false)` (cancels its periodic work).
4. `appPrefs.clearForReset()`.
5. `InboxCatchUpScheduler.enqueueFresh(context)`.

## Navigation (AppNavHost.kt, AppBottomBar.kt, LineIcons.kt)

- `Routes.SETTINGS = "settings"` and `Routes.BANKS = "settings/banks"`. Add `BANKS` to `ROUTES_WITHOUT_TABS`.
- `TABS` gains `TabItem(Routes.SETTINGS, "Settings", LineIcons.Gear)`. The bar comment becomes "three tabs".
- `navigateToTab` is unchanged.
- `LineIcons.Gear` is a simple drawn gear: a body ring r=7, a hub r=2.5, and eight teeth from r=7 to r=9.5. Copy
  this exactly:

```kotlin
val Gear: ImageVector = strokeIcon(
    "Gear",
    "M19 12a7 7 0 1 1-14 0a7 7 0 1 1 14 0M14.5 12a2.5 2.5 0 1 1-5 0a2.5 2.5 0 1 1 5 0" +
        "M12 2.5V5M12 19v2.5M2.5 12H5M19 12h2.5" +
        "M5.3 5.3l1.75 1.75M16.95 16.95l1.75 1.75M5.3 18.7l1.75-1.75M16.95 7.05l1.75-1.75",
    1.8f,
)
```

## AppConfig.kt (Part C)

```kotlin
const val PROFILE_NAME_MAX_CHARS: Int = 30
const val PROFILE_FALLBACK_NAME: String = "You"
const val API_KEY_VISIBLE_TAIL: Int = 4
const val API_KEY_MASK: String = "••••"
```

## RULEBOOK.md (Part C)

Replace the section 2 key bullet with:
"Gemini API key: a key saved in Settings (AppPrefs, plain SharedPreferences, never logged) wins; else the gitignored
`secrets.properties` value via BuildConfig."

## Tests (Part C)

Existing tests that change:
- `ChatViewModelTest:65`: `ChatViewModel(deps, { hasApiKey }, clock)`.

New, pure:
- `feature/settings/SettingsTextTest.kt`:
  - `profileNameOf("")` is "You", and `profileNameOf("  Aryan ")` is "Aryan".
  - `profileInitialOf("aryan")` is "A".
  - `maskedKeyOf("AIzaSyABCD1234")` is "•••• 1234", and `maskedKeyOf("abc")` is "••••".
  - `bankNamesOf(setOf("union","hdfc"))` is "HDFC, Union Bank".
  - `messagesFoundText(1)` and `messagesFoundText(12)`.
  - `captureSubtitleOf` covers its four branches.
  - `detectedBanksOf(mapOf("hdfc" to 0, "union" to 3))` is `["union"]`.
- `pipeline/capture/InboxBankCounterTest.kt`:
  `countSenders(listOf("VM-HDFCBK","AXunionB","JM-UNIONB-S","AX-ICICIB"))` is `{hdfc=1, union=2}`.

## Done when (Part C)

- [ ] Build and tests pass. `git diff app/schemas core/db` is empty.
- [ ] The tab bar shows Log, Chat, Settings, and the gear is active on Settings.
- [ ] Theme segments recolour the whole app immediately and survive a restart.
- [ ] Capture off: a new bank SMS creates no row. Back on: it appears after the next catch-up.
- [ ] Switching Union off skips Union SMS. Switching it on re-reads, with no duplicates.
- [ ] A saved key is used on the next chat call without a restart.
  - `git grep -n "getGeminiApiKey"` shows only AppPrefs, AppContainer and the view model.
  - No Log line includes the key.
- [ ] Revoking SMS in system settings makes the row say so, and tapping it opens the app's settings page.
- [ ] Delete all data empties every screen, keeps the theme and the key, and the log refills from the inbox.

---

# PART D - App icon

## Goal

The handoff's piggy bank with a coin, as an adaptive launcher icon. It is the same in light and dark. The art
sits inside the middle ~66% of the 108dp canvas.

## Files (Part D)

| File | Change |
|---|---|
| `res/drawable/ic_launcher_foreground.xml` (new) | pig + coin vector |
| `res/drawable/ic_launcher_monochrome.xml` (new) | single-colour silhouette |
| `res/mipmap-anydpi-v26/ic_launcher.xml` (new) | adaptive icon |
| `res/mipmap-anydpi-v26/ic_launcher_round.xml` (new) | same content |
| `res/values/colors.xml` | `ic_launcher_background` `#52694B`, `icon_pig` `#EDF1D6`, `icon_coin` `#9DC08B` |
| `app/src/main/AndroidManifest.xml` | `android:icon="@mipmap/ic_launcher"`, `android:roundIcon="@mipmap/ic_launcher_round"` |

minSdk is 29, so no PNG mipmaps are needed.

## Adaptive icon

```xml
<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">
    <background android:drawable="@color/ic_launcher_background" />
    <foreground android:drawable="@drawable/ic_launcher_foreground" />
    <monochrome android:drawable="@drawable/ic_launcher_monochrome" />
</adaptive-icon>
```

## Foreground vector

The vector is `width/height 108dp` with `viewportWidth/Height 108`. Everything sits in one `<group>` that maps
the handoff's 96-unit artwork into the safe zone:

```text
scaleX = scaleY = 0.85, translateX = 13.2, translateY = 13.6
```

The art spans x 16-80 and y 16-79 in the 96 box, centred at (48, 47.5). The farthest point from the centre (a leg
corner) is about 35.5 units out, which becomes 30.2dp after scaling. That is inside the 33dp safe radius.
Final x = 0.85x + 13.2. The `<rect width=96 rx=22>` background square from `Icons.dc.html` is dropped, because
the adaptive background layer replaces it.

Paths are in 96-box units, copied from `Icons.dc.html` and converted to path data. Fills are `@color/icon_pig`,
`@color/icon_coin` or `@color/ic_launcher_background`:

| shape | pathData | paint |
|---|---|---|
| ear | `M33,41L37,30L46,37Z` | pig fill |
| body | `M21,56a27,19 0,1 0,54 0a27,19 0,1 0,-54 0Z` | pig fill |
| snout | `M74.5,50h2a3.5,3.5 0,0 1,3.5 3.5v5a3.5,3.5 0,0 1,-3.5 3.5h-2a3.5,3.5 0,0 1,-3.5 -3.5v-5a3.5,3.5 0,0 1,3.5 -3.5Z` | pig fill |
| leg 1 | `M34.5,68h3a2.5,2.5 0,0 1,2.5 2.5v6a2.5,2.5 0,0 1,-2.5 2.5h-3a2.5,2.5 0,0 1,-2.5 -2.5v-6a2.5,2.5 0,0 1,2.5 -2.5Z` | pig fill |
| leg 2 | the same with x +24: `M58.5,68h3a2.5,2.5 0,0 1,2.5 2.5v6a2.5,2.5 0,0 1,-2.5 2.5h-3a2.5,2.5 0,0 1,-2.5 -2.5v-6a2.5,2.5 0,0 1,2.5 -2.5Z` | pig fill |
| tail | `M21,54c-4,0 -5,-5 -1,-6` | pig stroke 3, round cap, no fill |
| eye | `M59.4,50a2.6,2.6 0,1 0,5.2 0a2.6,2.6 0,1 0,-5.2 0Z` | background fill |
| slot | `M42.75,40h11.5a1.75,1.75 0,0 1,0 3.5h-11.5a1.75,1.75 0,0 1,0 -3.5Z` | background fill |
| coin | `M40.5,24a8,8 0,1 0,16 0a8,8 0,1 0,-16 0Z` | coin fill |
| coin ring | `M44.5,24a4,4 0,1 0,8 0a4,4 0,1 0,-8 0Z` | background stroke 2, no fill |

Order matters: the body comes before the eye and slot, and the coin before its ring.

## Monochrome vector

The monochrome vector uses the same group transform. It has the ear, body, snout, legs, tail and coin only, all
in one colour (any opaque colour, for example `@color/icon_pig`). The eye, slot and ring are dropped, because a
themed icon is a silhouette. That is the "if simple" version the request allows.

## Done when (Part D)

- [ ] Build passes. The launcher shows the green square with the cream pig and the sage coin, on light and dark
      wallpapers.
- [ ] No part of the pig or coin is clipped under a circle mask.
- [ ] Android 13+ themed icons show the silhouette.

Out of scope for D: the catch-up notification's small icon. It stays `android.R.drawable.stat_notify_sync`. Only
its comment, "the manifest has no app icon", becomes stale; leave the file untouched.

---

## Out of scope (whole task)

- Multi-account balances on the Compare screen (see Part A).
- Union "by Transfer / BRANCH / E-Banking" templates (the model reads them).
- A Union notice for anything other than UPI AutoPay.
- Accounts, sync, backup, encryption of prefs.
- A placeholder token sweep beyond the three fields listed. Dialog colours come from `surface`, which is already
  right in both themes.
- Any change to `ideas.txt` items, the chat Edit button, or the Txn screen layout.

## Risks / open questions

1. **"Mob Bk ref no <12 digits>" is taken to be UPI** (method UPI). If Union also uses it for app-to-app IMPS, the
   method label is wrong. The amount and direction are still right.
2. **Self-transfers between HDFC and Union** count as Spent plus Received (see Part A). The fix needs a
   bank-to-bank transfer type.
3. **"Debited with Rs X towards <payee> UPI AutoPay"** may come alongside a separate "Mob Bk" debit for the same
   charge, with no shared reference, which would double count. Verify on a real month. If it doubles, drop
   `union_autopay` and add `"UPI AutoPay-"` to the markers.
4. **"Transaction for Rs X to myaccount has been completed"** (3 messages) goes to the model. It may duplicate an
   "E-Banking" debit.
5. **The balances prefill** flips between the two accounts. Multi-account Compare is not designed.
6. **`LifecycleResumeEffect`** relies on lifecycle-runtime-compose arriving transitively. The fallback is in Part C.
   Check the Gear glyph visually next to the other tab icons.
