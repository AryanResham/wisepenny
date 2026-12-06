# Task 18 - Chat: nearby and approximate SMS matching

Written by: Opus 5.5 (planner). Read `RULEBOOK.md` first, then `tasks/12-chat-quick-log.md` (matcher,
`NoteWriter`, `QuickLogger`, ask pills). Paths are relative to `app/src/main/java/com/aryan/expensetracker/`
(main) and `app/src/test/java/com/aryan/expensetracker/` (test).

## BINDING decisions

1. The model never matches. All matching is deterministic code in `NoteMatcher.kt`.
2. Exact amount behaves as today: one fitting SMS row links at once, several give the existing pills.
3. No exact row: SMS rows within +-`NEAR_MATCH_PERCENT` (5%) of the amount, inside the same +-1 day window,
   are shown as pills, closest first. "Add as cash" and "Add as bank" follow as non-primary choices, then
   Skip. A near row never links on its own, even if it is the only one.
4. Approximate item: the band is +-`APPROX_MATCH_PERCENT` (20%) from the start. Even an exact row is shown as
   a pill, never auto-linked. With no rows in the band it asks exactly as today (`addAsk`).
5. No rows in the band: behaviour is exactly as today.
6. Ranking: smallest `abs(row.amountPaise - item.amountPaise)`, then fewest days from `item.day`, then a payee-hint hit (the existing
   `payeeHintWords`), then `occurredAt`. No tag-based ranking.
7. Picking a near row: the SMS row keeps its own amount, which is the real one. The note's description, tag
   and share are applied by the existing `applyMatch`. The chat item copies the row's amount so card totals
   and redate use the real figure.
8. Money is paise in Long, with integer math only: `delta = amountPaise * percent / 100`, inclusive on both
   ends. Percents, the pill cap and the keywords live in `AppConfig`.
9. No Room schema change. No migration. `git diff app/schemas core/db/entity` is empty at the end.
10. `GeminiSchemas.QUICK_LOG` already has a per-item `approx` boolean. It is not changed.

## Goal

When a note's amount is a little off from the bank SMS ("dinner 500" against an SMS for 512), or the user
says the amount is a guess ("around 500"), the chat card offers the close SMS rows as pills instead of
going straight to "No bank SMS found. Add it anyway?".

## Out of scope

- Gemini choosing among candidates.
- A payee-rule chip.
- Archiving.
- Tag-based ranking.
- Any new UI component. The existing `ChoiceBlock` already renders `ask.choices` generically.
- Keyword fallback for reply edits. Reply-added items use the model's `approx` flag only.

## Files

| File | Change |
|---|---|
| `core/config/AppConfig.kt` | 4 constants |
| `feature/transactions/TransactionDao.kt` | `findMatchCandidates` takes an amount range |
| `feature/chat/NoteMatcher.kt` | band, `Near` outcome, ranking, `isNearOnly` |
| `feature/chat/NoteWriter.kt` | query by band; `Near` maps to asking; redate keeps cash/bank on `Near` |
| `feature/chat/ParsedNote.kt` | keyword fallback `approxAmountsIn`; `toNoteItems` takes the note text |
| `feature/chat/NoteParser.kt` | prompt line adds "roughly" (one word) |
| `feature/chat/QuickLogger.kt` | pass `message.text` to `toNoteItems` |
| `feature/chat/NoteRows.kt` | `matchedItem` copies the row's amount |
| `feature/chat/NoteCardText.kt` | near ask with cash/bank pills; meta text; no `~` on matched items |
| test `pipeline/PipelineFakes.kt` | mirror the new DAO signature |

`ReplyApplier.kt:153-154` already calls `findOutcome` then `applyOutcome`, so items added by a reply get near
matching with no change. No change to `ChatDao`, `NoteCardView`, `GeminiSchemas` or any entity.

## AppConfig.kt

```kotlin
const val NEAR_MATCH_PERCENT: Long = 5
const val APPROX_MATCH_PERCENT: Long = 20
const val NEAR_MATCH_MAX_PILLS: Int = 4
val APPROX_KEYWORDS: Set<String> = setOf("around", "about", "approx", "approximately", "roughly", "~")
```

## TransactionDao.kt

`findMatchCandidates(minPaise, maxPaise, direction, from, until)`: the same query with
`amountPaise = :amountPaise` replaced by `amountPaise BETWEEN :minPaise AND :maxPaise`. That is five scalars,
because Room cannot bind a data class. `NoteWriter.findOutcome` is the only caller.

## NoteMatcher.kt

```kotlin
data class AmountBand(val minPaise: Long, val maxPaise: Long)

sealed interface MatchOutcome {
    ...existing four...
    data class Near(val candidateIds: List<Long>) : MatchOutcome   // close rows, user must pick
}

// 5% around a stated amount, 20% around a guess; integer paise only
fun amountBandFor(amountPaise: Long, isApprox: Boolean): AmountBand {
    val percent = if (isApprox) AppConfig.APPROX_MATCH_PERCENT else AppConfig.NEAR_MATCH_PERCENT
    val delta = amountPaise * percent / 100
    return AmountBand(amountPaise - delta, amountPaise + delta)
}
```

`matchItem(request)`:
- Step 1: if the item is cash, return `Cash`. Delete the line `if (item.isApprox) return NoMatch`.
- Step 2: build `open`, the candidates that fit. This is the same filter as today, except the amount check
  is `it.amountPaise in band.minPaise..band.maxPaise`.
- Step 3: if the item is not approx, keep the rows with exactly its amount. If there are any, run today's
  steps 2-4 on them: one wins, then payee hint, then same day, else `Ambiguous`. Move that code unchanged
  into `private fun pickExact(...)`.
- Step 4: `ranked = rankNear(open, item, zone).take(NEAR_MATCH_MAX_PILLS)`. If `ranked` is empty, return
  `NoMatch`. Otherwise return `Near(ranked ids)`.

`private fun rankNear(rows, item, zone)` sorts by the ranking in decision 6, using
`sortedWith(compareBy(...))` with four plain selectors. The day distance is
`abs(ChronoUnit.DAYS.between(item.day, rowDay))`.

`fun isNearOnly(outcome: MatchOutcome): Boolean = outcome is MatchOutcome.Near`.

`resolutionAfterRedate`: treat `Near` like `NoMatch`, so a cash or bank choice survives a redate:
`if (outcome != MatchOutcome.NoMatch && !isNearOnly(outcome)) return null`.

## NoteWriter.kt

- `findOutcome`: `val band = amountBandFor(item.amountPaise, item.isApprox)` is passed to the range query.
- `applyOutcome`: `if (outcome is MatchOutcome.Near) return asking(item, outcome.candidateIds)`. The ids are
  stored in the existing `candidateIdsJson` in ranked order.
- `isEntryKept`: `outcome == NoMatch || isNearOnly(outcome)`.

## ParsedNote.kt (keyword fallback)

```kotlin
// paise amounts the note marks as a guess: "~500", "around 1.5k", "about 300"; the model's flag still wins when true
fun approxAmountsIn(noteText: String): Set<Long>
```

The function is a plain loop over whitespace tokens, lowercased.
- If a token is in `APPROX_KEYWORDS`, read the next token with `parseNoteAmount`.
- If a token starts with `~`, read the rest of the token.
- Each amount that reads is added to the set.

`toNoteItems(note, today, noteText)` computes the set once. Each item is approx when `parsed.approx` is true
or its `amountPaise` is in the set. This marks only the item whose amount follows the keyword, so
`"~500\n86"` marks 500 and not 86. `toNoteItem` gets one more parameter, `isApproxByText: Boolean`.

## QuickLogger.kt

`logNote`: `toNoteItems(note, clock.dayOf(message.createdAt), message.text)`. Nothing else changes.

## NoteRows.kt

`matchedItem` adds `amountPaise = row.amountPaise`. This changes nothing for an exact match. Undo already
leaves the row's amount alone.

## NoteCardText.kt

- `pickAsk` becomes near-aware.
  - The ask is near when `item.isApprox`, or when any loaded candidate row has a different amount from
    `item.amountPaise`.
  - Near text: `"No exact SMS for ${description} (${amount}). Close ones on ${day}. Which was it?"`
  - Near choices: the SMS pills (`candidateLabelOf`, unchanged), then "Add as bank", "Add as cash", Skip.
    All of them have `isPrimary = false`.
  - The exact text and choices are unchanged.
- `askingMetaOf`: a count above 0 shows `"$count close SMS"` when near, or `"$count SMS match"` when exact.
  When there are no candidates, approx keeps "Approx · not matched to SMS".
- `~` and "approx amount" are shown only for items that are not `MATCHED`. Add
  `private fun isShownApprox(item) = item.isApprox && item.resolution != AppConfig.RESOLUTION_MATCHED` and
  use it in `amountTextOf`, `cardTotalOf` and `cardDateLineOf`.

## Existing tests that change

- `NoteMatcherTest.approximateNeverMatches`: rename it to `approximateOffersPillsNeverLinks`. Expect
  `Near(listOf(1))`.
- `NoteMatcherTest.redateKeepsACashOrBankChoiceOnlyWhenNothingMatches`: add that `Near` keeps CASH and BANK.
- `NoteMatcherTest.unfitCandidatesAreIgnored`: the 200 vs 100 row is outside 5%, so it is still `NoMatch`.
  Check that it still passes and leave it unchanged.
- `ParsedNoteTest`: callers of `toNoteItems` and `toNoteItem` pass the new argument.
- `NoteRowsTest`: the `matchedItem` assertion, if one exists, includes the copied amount.
- `PipelineFakes.findMatchCandidates`: the range signature and filter.
- `NoteCardTextTest`: existing strings stay. Re-run lines 102 and 132-144.

## New unit tests (pure)

`NoteMatcherTest`:
- `amountBandFor(10_000, false)` is `9_500..10_500`, and `(10_000, true)` is `8_000..12_000`.
- With 10_501 as the row amount, the result is `NoMatch`. With 10_500, it is `Near`.
- One near row gives `Near([id])` and never `Matched`.
- An exact row plus a near row gives `Matched(exact)`, so the exact path is unchanged.
- An approx item with an exact row and a 3% row gives `Near([exact, near])`.
- Closest amount comes first, then the nearer day. On equal amount and day, the payee hit comes first.
- Six near rows give `NEAR_MATCH_MAX_PILLS` ids.

`ParsedNoteTest`:
- `approxAmountsIn("~500\n86")` is `{50_000}`.
- `approxAmountsIn("around 1.5k")` is `{150_000}`.
- `approxAmountsIn("dinner 500")` is empty.
- `toNoteItems` with `approx = false` from the model, on the text "around 500", gives `isApprox = true`.

`NoteCardTextTest`:
- A near ask lists the SMS pills, then Add as bank, Add as cash and Skip, with no primary choice.
- The meta text is "2 close SMS".
- A matched approx item shows no `~`.

## Done when

- [ ] `gradlew assembleDebug` and `gradlew test` pass.
- [ ] `git diff app/schemas core/db/entity core/llm` is empty.
- [ ] Only the files in the table are touched.
- [ ] An exact note behaves as before: one SMS links, several show pills.
- [ ] "Dinner 500" with only a ₹512 SMS shows a ₹512 pill plus cash and bank. Picking it links the row,
      applies the note's description and tag, and the card shows ₹512.
- [ ] "Around 500" with a ₹560 SMS shows a pill. With no SMS in 400..600 it asks as today.
- [ ] Undo after picking a near row restores the SMS row's tag and description. The amount is untouched.
- [ ] Redating a cash entry with only near rows on the new day keeps it as cash.
- [ ] No Float or Double, and no inline numbers; everything is in AppConfig.
