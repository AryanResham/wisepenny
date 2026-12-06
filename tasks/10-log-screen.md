# Task 10 - Log screen, version 2 design

Read `RULEBOOK.md` first, including the new section 11 (UI design). Then read
`design-handoff/version 2/HANDOFF.md` and look at `design-handoff/version 2/pics/Transaction log (home).png`.
`design-handoff/version 2/screens/Main.dc.html` is the markup reference for every number below. Ignore
`design-handoff/version 1`.

Depends on task 09 being merged and green (branch `v2-rework`).

## Review amendments (BINDING: these override anything below that disagrees)

A fresh reviewer checked this spec against the real code and found no compile blockers. Apply these
corrections while building. Do not edit the snippets' surrounding text to match; just follow this list.

1. **Fonts are tracked, not untracked.** `inter_regular.ttf`, `inter_medium.ttf`, `inter_semibold.ttf`,
   `inter_bold.ttf` and `licenses/Inter-OFL.txt` are committed (273baa1). Use the Inter line in
   `Type.kt`. Use the `FontFamily.SansSerif` fallback only if `app/src/main/res/font/` is missing.
   Ignore the "untracked" wording in "Decisions" and "Font: present vs absent". Never download anything.
2. **Builders run one unit at a time in the main checkout** (`C:\Users\ADMIN\Desktop\project`, branch
   `v2-rework`), so `design-handoff\version 2\` is on disk. If it is ever missing, read it by that
   absolute path and do not stop.
3. **Do not touch `TransactionEntity.kt` at all**, not even a comment. Ignore the sentence after the
   AppConfig snippet that mentions its `tag` comment.
4. **No magic numbers (RULEBOOK section 4).** Add these to `AppConfig` in unit 2 and use them instead of
   literals:
   ```kotlin
   // greyed-out icon buttons (the month arrows) keep the design's 38% content alpha
   const val DISABLED_CONTENT_ALPHA: Float = 0.38f
   // initials: a one-word name gives two letters, a longer name gives one letter from each of two words
   const val INITIALS_FROM_ONE_WORD: Int = 2
   const val INITIALS_FROM_EACH_WORD: Int = 1
   // Indian grouping: the last three digits, then pairs
   const val INDIAN_FIRST_GROUP_DIGITS: Int = 3
   const val INDIAN_OTHER_GROUP_DIGITS: Int = 2
   ```
   `LogHeader` uses `AppConfig.DISABLED_CONTENT_ALPHA` instead of its private `DISABLED_ALPHA`. `initialsOf`
   uses the two initials constants in place of `take(2)` / `take(1)`. `groupIndian` uses the two group
   constants in place of 3 and 2. Design dp/sp values in the composables and `Type.kt` stay inline.
5. **Locale.** In unit 2, give `DATE_TIME_FORMATTER`, `MONTH_FORMATTER` and `MONTH_NAME_FORMATTER` in
   `DisplayFormat.kt` an explicit `Locale.ENGLISH`, like the formatters added by this spec, so the app does
   not change language with the phone.
6. **LogHeader layout.** Do not put the health line inside the title Column. The two 44dp month buttons
   must sit level with the title and month label, as in the design. Render the health `Text` on its own
   line under that Row with `Modifier.padding(start = 20.dp, top = 4.dp)`.
7. **Unit 4, DisplayFormat.** When `formatDayHeader` is deleted, also delete the two private vals it alone
   used, `DAY_FORMATTER` and `DAY_WITH_YEAR_FORMATTER`.
8. **Verifier check 5** reads: `git diff app/src/main/java/com/aryan/expensetracker/core/config/AppConfig.kt`
   shows no hunk that touches `DATABASE_VERSION` (unit 2 edits that file for other reasons).
9. **Needs a phone, cannot be checked headless; list these in the report instead of claiming them done:**
   Inter actually renders; the keyboard still lifts the input on the Chat tab (the new
   `consumeWindowInsets(padding)` can change Chat's `imePadding()` behaviour); the bar behind the 3-button
   navigation bar looks right.

## Goal

Rebuild the Log (transactions) screen to match version 2 of the design and its tokens exactly:
a fixed light palette, a green spending card, quick-filter chips, white day cards with avatar rows,
signed amounts, and restyled bottom tabs. Everything that already works keeps working: search,
month switching, tap-to-tag, long-press bulk tagging, undo, the original SMS in the tag sheet, and
the small "Last SMS / Unread" health line.

**No database schema change in this task.** `AppContainer` still uses `fallbackToDestructiveMigration`,
so any entity change would wipe the user's tags. `TransactionEntity`, `AppDatabase`,
`AppConfig.DATABASE_VERSION` and `TransactionDao` are not touched.

## Rules this task supersedes (say so in your report, do not "fix" them back)

| Old rule | Where | Now |
|---|---|---|
| "Avoid stacking Cards... one continuous list, not a pile of containers" | task 07 rule 2 | Each day is a white card (radius 18). The spending total sits in a green card. |
| "Untagged is normal and must look normal: no badge, no count" | task 07 "The list" | Rows show a dashed "Untagged" pill. The Untagged chip shows a count for the current month only. The Chat tab still has no badge. |
| "Debits plain, credits with a +" | task 09 fix 2 | Debits show a minus (U+2212) `−₹1,299`, and credits show `+₹600` in the received green. The month total stays a bare magnitude. |
| "Follow the device theme, dynamic colour, dark mode" | task 07 | Fixed light palette from the HANDOFF tokens. No dynamic colour and no dark theme for now. |
| "Touch targets >= 48dp" | task 07 | The HANDOFF minimum of 44dp applies. Chips are 40dp tall, as in the markup. |
| "Stock Material 3 icons only" | task 07 | Outline icons are built from the design's SVG paths in `LineIcons.kt` (compose-ui only, no new dependency). `Icons.Default.Close` may stay. |
| "Money is formatted ONLY through `formatPaise`" | task 07 | All money is still formatted in `core/money/Money.kt` only, through the helpers named in each snippet. |
| Day header `Mon 14 Oct` | task 07 | `Today · Sat, 5 Dec`, `Thursday · 3 Dec`, plus the year when it is not the current year. |

## Decisions already made (do not reopen)

- **Hidden, not stubbed.** Some controls point at screens that do not exist yet. These are hidden
  entirely: the filter button next to search, the "Compare with balances · optional" row, the Cash
  and Bank chips, the Cash column of the spending card, and the "Bank + cash" scope pill. No cash
  entry can exist yet, and the scope never changes without the Cash/Bank chips. The row chevron
  stays, because tapping a row does open something: the existing tag sheet, restyled.
- **Tags.** `AppConfig.TAGS` stays the source of truth, with one tag added: `"Lent"`. The design's
  Bills and Leisure are placeholder text. SIP stays under Investments.
- **Spent** = sum of every debit in the viewed month. Lent and Investments count as spent.
  Received is never netted against it.
- **Untagged count.** The chip counts untagged rows only when the viewed month is the calendar's
  current month. In a past month the chip reads plain "Untagged" with no number, and it still
  filters that month. The count comes from the month rows the ViewModel already observes, so there
  is no new query. A count of 0 shows no number.
- **Payment method label** is derived from `templateId`. These ids give `UPI`: `upi_sent`,
  `upi_debit_vpa`, `money_transfer`, `upi_credit`, `credit_alert`, `upi_mandate`. `card_spent` gives
  `Card`. A null id (an LLM-read row) or any other id gives no label, so the meta line is just
  `SMS · 2:15 PM`.
- **Amounts** use Indian grouping (`₹1,23,456`). Whole-rupee amounts drop the paise (`₹1,299`).
  Paise show only when non-zero (`₹139.50`). This applies to the Log screen and the tag sheet. Chat
  keeps `formatPaise` unchanged.
- **Font.** Inter is optional. While this spec was being written, `app/src/main/res/font/` appeared
  holding `inter_regular.ttf`, `inter_medium.ttf`, `inter_semibold.ttf` and `inter_bold.ttf` (plus
  `licenses/Inter-OFL.txt`). They are **untracked** in git. So the font family is one `val` with
  two possible lines. Check the folder before writing `Type.kt`:
  - **Files present**: use the Inter line.
  - **Files absent** (for example a fresh worktree, since untracked files are not copied): use
    `FontFamily.SansSerif`. A missing `R.font` reference fails compilation.

  Never download a font file. See "Font: present vs absent" at the end of this file.

## Work units

| Unit | What | Depends on | Parallel? |
|---|---|---|---|
| 1 | Tokens, theme, type, icons, edge-to-edge | - | Yes, with unit 2 (disjoint files) |
| 2 | Pure functions, money helpers, AppConfig, unit tests | - | Yes, with unit 1 |
| 3 | New composables and the restyled row and sheet | 1 and 2 | No, sequential |
| 4 | Wiring: ViewModel, screen, bottom bar, deletions | 3 | No, sequential |

Every unit must leave `gradlew.bat assembleDebug` and `gradlew.bat test` green. Unit 3 keeps the
existing `TransactionRow(row, selection, actions)` signature, so the old screen still compiles until
unit 4 swaps it out.

Paths below are relative to `app/src/main/java/com/aryan/expensetracker/` (main) and
`app/src/test/java/com/aryan/expensetracker/` (test).

Design px map 1:1 to dp (sizes) and sp (text). Where Material defaults differ from these numbers,
these numbers win.

---

## Unit 1 - Tokens, theme, type, icons

### Files
```
main  core/ui/theme/DesignTokens.kt   NEW   the only file in the app that contains a hex colour
main  core/ui/theme/Theme.kt          EDIT  fixed light scheme + ExtraColors; dynamic colour removed
main  core/ui/theme/Type.kt           NEW   AppFontFamily + AppTypography
main  core/ui/theme/LineIcons.kt      NEW   six outline icons from the design's SVG paths
main  MainActivity.kt                 EDIT  edge-to-edge with dark status-bar icons
```

### DesignTokens.kt
```kotlin
package com.aryan.expensetracker.core.ui.theme

import androidx.compose.ui.graphics.Color

// every colour from the version 2 HANDOFF "Design tokens"; no other file may write a hex colour
object DesignTokens {
    val BACKGROUND: Color = Color(0xFFFAFBF5)
    val SURFACE: Color = Color(0xFFFFFFFF)
    val BORDER: Color = Color(0xFFE6EAD6)
    val INPUT_BORDER: Color = Color(0xFFDDE3C8)
    val DIVIDER: Color = Color(0xFFEEF1E2)
    val PRIMARY: Color = Color(0xFF52694B)
    val ON_PRIMARY: Color = Color(0xFFFFFFFF)
    val SOFT_FILL: Color = Color(0xFFEDF1D6)
    // accents fail text contrast, so they are for lines and icons only
    val ACCENT_LINE: Color = Color(0xFF9DC08B)
    val ACCENT_STRONG: Color = Color(0xFF609966)
    val TEXT: Color = Color(0xFF263022)
    val TEXT_SECONDARY: Color = Color(0xFF5B6B55)
    val RECEIVED: Color = Color(0xFF3F7446)
    val WARNING: Color = Color(0xFF7A4A12)
    // system bars draw nothing behind themselves; the screen's own background shows through
    val SYSTEM_BAR_SCRIM: Int = android.graphics.Color.TRANSPARENT
}
```

### Theme.kt (replace the whole file)
Every colour role is set explicitly. `lightColorScheme()` defaults any role you leave out to the
baseline purple. The bottom sheet reads `surfaceContainerLow`, the nav bar reads `surfaceContainer`
and `secondaryContainer`, the snackbar reads `inverseSurface`, and tonal elevation reads `surfaceTint`.
```kotlin
package com.aryan.expensetracker.core.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

// the tokens material has no role for; screens read them as LocalExtraColors.current
data class ExtraColors(val divider: Color, val accentLine: Color, val accentStrong: Color)

private val APP_EXTRA_COLORS = ExtraColors(
    divider = DesignTokens.DIVIDER,
    accentLine = DesignTokens.ACCENT_LINE,
    accentStrong = DesignTokens.ACCENT_STRONG,
)

val LocalExtraColors = staticCompositionLocalOf { APP_EXTRA_COLORS }

// every role is set, because any role left out falls back to material's baseline purple
private val APP_COLOR_SCHEME = lightColorScheme(
    primary = DesignTokens.PRIMARY,
    onPrimary = DesignTokens.ON_PRIMARY,
    primaryContainer = DesignTokens.SOFT_FILL,
    onPrimaryContainer = DesignTokens.PRIMARY,
    inversePrimary = DesignTokens.ACCENT_LINE,
    secondary = DesignTokens.PRIMARY,
    onSecondary = DesignTokens.ON_PRIMARY,
    secondaryContainer = DesignTokens.SOFT_FILL,
    onSecondaryContainer = DesignTokens.PRIMARY,
    tertiary = DesignTokens.RECEIVED,
    onTertiary = DesignTokens.ON_PRIMARY,
    tertiaryContainer = DesignTokens.SOFT_FILL,
    onTertiaryContainer = DesignTokens.RECEIVED,
    background = DesignTokens.BACKGROUND,
    onBackground = DesignTokens.TEXT,
    surface = DesignTokens.SURFACE,
    onSurface = DesignTokens.TEXT,
    surfaceVariant = DesignTokens.SOFT_FILL,
    onSurfaceVariant = DesignTokens.TEXT_SECONDARY,
    surfaceTint = DesignTokens.SURFACE,
    inverseSurface = DesignTokens.TEXT,
    inverseOnSurface = DesignTokens.BACKGROUND,
    error = DesignTokens.WARNING,
    onError = DesignTokens.ON_PRIMARY,
    errorContainer = DesignTokens.BACKGROUND,
    onErrorContainer = DesignTokens.WARNING,
    outline = DesignTokens.INPUT_BORDER,
    outlineVariant = DesignTokens.BORDER,
    surfaceBright = DesignTokens.SURFACE,
    surfaceDim = DesignTokens.BACKGROUND,
    surfaceContainerLowest = DesignTokens.SURFACE,
    surfaceContainerLow = DesignTokens.SURFACE,
    surfaceContainer = DesignTokens.SURFACE,
    surfaceContainerHigh = DesignTokens.SURFACE,
    surfaceContainerHighest = DesignTokens.SOFT_FILL,
)

// light only for now: one fixed palette, so the app looks the same on every phone
@Composable
fun ExpenseTrackerTheme(content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalExtraColors provides APP_EXTRA_COLORS) {
        MaterialTheme(colorScheme = APP_COLOR_SCHEME, typography = AppTypography, content = content)
    }
}
```
If the material3 version in the BOM rejects one of these named arguments, drop that argument only
and say so in your report. Do not add any other colour.

What maps where (screens use the right column and never `DesignTokens`):

| Token | Read it as |
|---|---|
| background `#FAFBF5` | `colorScheme.background` |
| surface `#FFFFFF` | `colorScheme.surface` |
| border `#E6EAD6` | `colorScheme.outlineVariant` |
| input border `#DDE3C8` | `colorScheme.outline` |
| divider `#EEF1E2` | `LocalExtraColors.current.divider` |
| primary `#52694B` | `colorScheme.primary` |
| soft fill `#EDF1D6` | `colorScheme.primaryContainer` (pills, avatars, card labels), `secondaryContainer` (nav indicator) |
| accent `#9DC08B` | `LocalExtraColors.current.accentLine` (row chevron) |
| accent `#609966` | `LocalExtraColors.current.accentStrong` (dashed Untagged border) |
| text `#263022` | `colorScheme.onSurface` |
| secondary text `#5B6B55` | `colorScheme.onSurfaceVariant` |
| received `#3F7446` | `colorScheme.tertiary` (the existing `amountColor()` already reads it) |
| warning `#7A4A12` | `colorScheme.error` (unused on the Log screen; chat will use it) |
| white on the green card | `colorScheme.onPrimary`; translucent white is `onPrimary.copy(alpha = ...)` |

### Type.kt
```kotlin
package com.aryan.expensetracker.core.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.aryan.expensetracker.R

// Inter from res/font; if those files are absent use FontFamily.SansSerif instead (see tasks/10)
val AppFontFamily: FontFamily = FontFamily(
    Font(R.font.inter_regular, FontWeight.Normal),
    Font(R.font.inter_medium, FontWeight.Medium),
    Font(R.font.inter_semibold, FontWeight.SemiBold),
)

private fun appStyle(size: Int, weight: FontWeight, lineHeight: Int): TextStyle = TextStyle(
    fontFamily = AppFontFamily,
    fontSize = size.sp,
    fontWeight = weight,
    lineHeight = lineHeight.sp,
    letterSpacing = 0.sp,
)

private val MATERIAL_TYPOGRAPHY = Typography()

// sizes from the HANDOFF: title 28/600, section 17/600, body 15, meta 12-13, labels 11-12; unused slots only change family
val AppTypography: Typography = Typography(
    displayLarge = MATERIAL_TYPOGRAPHY.displayLarge.copy(fontFamily = AppFontFamily),
    displayMedium = MATERIAL_TYPOGRAPHY.displayMedium.copy(fontFamily = AppFontFamily),
    headlineLarge = MATERIAL_TYPOGRAPHY.headlineLarge.copy(fontFamily = AppFontFamily),
    headlineSmall = MATERIAL_TYPOGRAPHY.headlineSmall.copy(fontFamily = AppFontFamily),
    titleLarge = MATERIAL_TYPOGRAPHY.titleLarge.copy(fontFamily = AppFontFamily),
    displaySmall = appStyle(36, FontWeight.SemiBold, 36).copy(letterSpacing = (-0.72).sp),
    headlineMedium = appStyle(28, FontWeight.SemiBold, 34).copy(letterSpacing = (-0.56).sp),
    titleMedium = appStyle(17, FontWeight.SemiBold, 22),
    titleSmall = appStyle(15, FontWeight.SemiBold, 20),
    bodyLarge = appStyle(15, FontWeight.Normal, 20),
    bodyMedium = appStyle(14, FontWeight.Normal, 18),
    bodySmall = appStyle(13, FontWeight.Normal, 17),
    labelLarge = appStyle(14, FontWeight.Medium, 18),
    labelMedium = appStyle(13, FontWeight.SemiBold, 17),
    labelSmall = appStyle(12, FontWeight.Normal, 16),
)
```
Usage table. Unit 3 uses exactly these. The only change allowed on top of a slot is `.copy(fontWeight = ...)`.

| Slot | Size/weight | Used for |
|---|---|---|
| displaySmall | 36/600 | spending total |
| headlineMedium | 28/600 | "Transactions" title |
| titleMedium | 17/600 | sheet titles, the payee in the tag sheet |
| titleSmall | 15/600 | row amounts, spending card figures |
| bodyLarge | 15/400 | search text; row name as `.copy(fontWeight = FontWeight.Medium)` |
| bodyMedium | 14/400 | month label, empty-state text |
| bodySmall | 13/400 | day date, day total; card heading as `.copy(fontWeight = FontWeight.Medium)` |
| labelLarge | 14/500 | chips, buttons |
| labelMedium | 13/600 | day name, avatar initials |
| labelSmall | 12/400 | meta line, card figure labels, health line, tab labels; pills as `.copy(fontWeight = FontWeight.Medium)` |

### LineIcons.kt
The icons come from the design's SVG paths. The circles are rewritten as two arcs. The stroke colour
is a placeholder: `Icon(tint = ...)` replaces it.
```kotlin
package com.aryan.expensetracker.core.ui.theme

import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

// the design's outline icons, copied from the svg paths in design-handoff/version 2/screens
object LineIcons {
    val ChevronLeft: ImageVector = strokeIcon("ChevronLeft", "M15 6l-6 6 6 6", 2f)
    val ChevronRight: ImageVector = strokeIcon("ChevronRight", "M9 6l6 6-6 6", 2f)
    val Search: ImageVector = strokeIcon("Search", "M18 11a7 7 0 1 1-14 0a7 7 0 1 1 14 0M20 20l-3.5-3.5", 2f)
    val ListBullets: ImageVector =
        strokeIcon("ListBullets", "M9 6h11M9 12h11M9 18h11M4.5 6h.01M4.5 12h.01M4.5 18h.01", 1.8f)
    val Chat: ImageVector = strokeIcon("Chat", "M4 5h16v11H9l-5 4z", 1.8f)
    // stands in for initials when the payee is a handle like Q30103640@YBL
    val Payee: ImageVector = strokeIcon("Payee", "M16 8a4 4 0 1 1-8 0a4 4 0 1 1 8 0M5 20c0-3.5 3-6 7-6s7 2.5 7 6", 1.8f)
}

// a 24x24 stroke-only vector from svg path data, drawn the way the design's svgs are
private fun strokeIcon(name: String, pathData: String, strokeWidth: Float): ImageVector =
    ImageVector.Builder(
        name = name,
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).addPath(
        pathData = addPathNodes(pathData),
        fill = null,
        stroke = SolidColor(DesignTokens.TEXT),
        strokeLineWidth = strokeWidth,
        strokeLineCap = StrokeCap.Round,
        strokeLineJoin = StrokeJoin.Round,
    ).build()
```
If `addPathNodes` is not importable in this Compose version, use
`PathParser().parsePathString(pathData).toNodes()` (same package) and say so.

### MainActivity.kt
On targetSdk 37 the app is edge-to-edge anyway. The status-bar icons must be dark on the light
background, whatever the system dark-mode setting:
```kotlin
// the palette is light-only, so the bar icons are forced dark instead of following the system setting
enableEdgeToEdge(
    statusBarStyle = SystemBarStyle.light(DesignTokens.SYSTEM_BAR_SCRIM, DesignTokens.SYSTEM_BAR_SCRIM),
    navigationBarStyle = SystemBarStyle.light(DesignTokens.SYSTEM_BAR_SCRIM, DesignTokens.SYSTEM_BAR_SCRIM),
)
```
Place it in `onCreate` after `super.onCreate(...)` and before `setContent`. Imports:
`androidx.activity.enableEdgeToEdge`, `androidx.activity.SystemBarStyle` and
`com.aryan.expensetracker.core.ui.theme.DesignTokens`. No colour constant is written in MainActivity.

### Tests
None. This unit has no logic.

### Done when
- [ ] `DesignTokens.kt` is the only file under `app/src/main` containing `Color(0x`
- [ ] `Theme.kt` has no `dynamicLightColorScheme`, `dynamicDarkColorScheme`, `darkColorScheme` or `isSystemInDarkTheme`
- [ ] Every named role in the snippet is set. Nothing purple appears anywhere: chat, sheets, snackbar, nav bar, onboarding
- [ ] `AppFontFamily` uses Inter if the `res/font` files are present and `FontFamily.SansSerif` if not. The report says which
- [ ] Build and tests green

---

## Unit 2 - Pure functions, money, config

### Files
```
main  core/config/AppConfig.kt                    EDIT  "Lent" tag + opaque-payee and method constants
main  core/money/Money.kt                         EDIT  formatRupees, formatSignedRupees (existing helpers untouched)
main  feature/common/DisplayFormat.kt             EDIT  dayHeaderText, formatTimeOfDay, zone param on toEpochDay
main  feature/transactions/RowText.kt             NEW   name, initials, opaque check, method label, meta line
main  feature/transactions/LogFilters.kt          NEW   chip filter, chip label, untagged count, day grouping, empty text
test  core/money/MoneyTest.kt                     EDIT
test  feature/common/DisplayFormatTest.kt         NEW
test  feature/transactions/RowTextTest.kt         NEW
test  feature/transactions/LogFiltersTest.kt      NEW
```
Do not delete or rename anything in this unit. Unit 4 removes the helpers that become dead.

### AppConfig.kt
```kotlin
val TAGS: List<String> = listOf(
    "Food", "Groceries", "Travel", "Shopping", "Entertainment", "Utilities",
    "Health", "Investments", "Rent", "Transfers", "Lent", "Daily spends", "Income", "Other",
)

// a payee with this many digits is a handle or a qr id (Q30103640@YBL, PAYTMQR...), not a name
const val OPAQUE_PAYEE_MIN_DIGITS: Int = 5

// fewer letters than this cannot make initials anyone recognises
const val MIN_NAME_LETTERS: Int = 2

// the payment method each template implies, shown in the row's meta line; ids are from templates.json
val UPI_TEMPLATE_IDS: Set<String> = setOf(
    "upi_sent", "upi_debit_vpa", "money_transfer", "upi_credit", "credit_alert", "upi_mandate",
)
val CARD_TEMPLATE_IDS: Set<String> = setOf("card_spent")
```
Also update the comment on `TransactionEntity.tag` only if it mentions a count. It does not, so leave
it alone.

### Money.kt (add; do not change `formatPaise` / `formatPaisePlain`, which MoneyTest and chat pin)
```kotlin
// U+2212, the typographic minus the design uses; a hyphen looks too short beside the digits
private const val MINUS_SIGN: String = "−"

// rupees with indian grouping (1,23,456); paise appear only when there are some, so 1,299 not 1,299.00
fun formatRupees(paise: Long): String {
    val magnitude = abs(paise)
    val rupees = magnitude / AppConfig.PAISE_PER_RUPEE
    val remainder = magnitude % AppConfig.PAISE_PER_RUPEE
    val grouped = groupIndian(rupees.toString())
    if (remainder == 0L) return "${AppConfig.CURRENCY_SYMBOL}$grouped"
    val paiseText = remainder.toString().padStart(AppConfig.MONEY_DECIMAL_PLACES, '0')
    return "${AppConfig.CURRENCY_SYMBOL}$grouped.$paiseText"
}

// a row amount: minus for money out, plus for money in
fun formatSignedRupees(paise: Long, direction: String): String {
    val sign = if (direction == AppConfig.DIRECTION_CREDIT) "+" else MINUS_SIGN
    return "$sign${formatRupees(paise)}"
}

// last three digits, then pairs: 1234567 -> 12,34,567; a plain loop because jvm and android icu disagree on en-IN
private fun groupIndian(digits: String): String {
    if (digits.length <= 3) return digits
    val head = digits.substring(0, digits.length - 3)
    val tail = digits.substring(digits.length - 3)
    val builder = StringBuilder()
    for (index in head.indices) {
        if (index > 0 && (head.length - index) % 2 == 0) builder.append(',')
        builder.append(head[index])
    }
    return "$builder,$tail"
}
```
Import `kotlin.math.abs`.

### DisplayFormat.kt (add; keep every existing function in this unit)
Change `toEpochDay` to take the zone, with a default so existing callers compile:
```kotlin
fun toEpochDay(epochMillis: Long, zone: ZoneId = ZoneId.systemDefault()): Long =
    Instant.ofEpochMilli(epochMillis).atZone(zone).toLocalDate().toEpochDay()
```
Add:
```kotlin
// english locale so the design's "PM" and "Sat" never turn into "pm" on an en-IN phone
private val TIME_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH)
private val WEEKDAY_SHORT_DATE_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("EEE, d MMM", Locale.ENGLISH)
private val WEEKDAY_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("EEEE", Locale.ENGLISH)
private val SHORT_DATE_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH)
private val SHORT_DATE_WITH_YEAR_FORMATTER: DateTimeFormatter =
    DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH)

data class DayHeaderText(val day: String, val date: String)

fun formatTimeOfDay(epochMillis: Long, zone: ZoneId): String =
    Instant.ofEpochMilli(epochMillis).atZone(zone).format(TIME_FORMATTER)

// "Today · Sat, 5 Dec", "Thursday · 3 Dec"; the year appears only when it is not today's year
fun dayHeaderText(epochDay: Long, today: LocalDate): DayHeaderText {
    val date = LocalDate.ofEpochDay(epochDay)
    if (date == today) return DayHeaderText("Today", date.format(WEEKDAY_SHORT_DATE_FORMATTER))
    if (date == today.minusDays(1)) return DayHeaderText("Yesterday", date.format(WEEKDAY_SHORT_DATE_FORMATTER))
    val weekday = date.format(WEEKDAY_FORMATTER)
    if (date.year != today.year) return DayHeaderText(weekday, date.format(SHORT_DATE_WITH_YEAR_FORMATTER))
    return DayHeaderText(weekday, date.format(SHORT_DATE_FORMATTER))
}
```
Import `java.util.Locale`.

### RowText.kt (feature/transactions, no Compose imports)
```kotlin
package com.aryan.expensetracker.feature.transactions

import com.aryan.expensetracker.core.config.AppConfig
import com.aryan.expensetracker.core.db.entity.TransactionEntity
import com.aryan.expensetracker.feature.common.formatTimeOfDay
import java.time.ZoneId

private const val METHOD_UPI: String = "UPI"
private const val METHOD_CARD: String = "Card"
private const val SOURCE_SMS: String = "SMS"
private const val META_SEPARATOR: String = " · "
private val NON_LETTERS = Regex("[^\\p{L}]+")

// a description the user wrote beats a bank payee like AARYAN JAIDEEP KANERIA, so it leads
fun displayNameOf(row: TransactionEntity): String {
    val description = row.description
    if (description.isNullOrBlank()) return row.payeeRaw
    return description
}

// handles, qr ids and the could-not-process stub get the generic icon, never junk initials
fun isOpaquePayee(payee: String): Boolean {
    if (payee.isBlank() || payee == AppConfig.STUB_PAYEE) return true
    if (payee.contains('@')) return true
    var digitCount = 0
    var letterCount = 0
    for (char in payee) {
        if (char.isDigit()) digitCount++
        if (char.isLetter()) letterCount++
    }
    if (digitCount >= AppConfig.OPAQUE_PAYEE_MIN_DIGITS) return true
    return letterCount < AppConfig.MIN_NAME_LETTERS
}

// first letters of the first two words, or the first two letters of a single word; null when there are no letters
fun initialsOf(text: String): String? {
    val words = text.split(NON_LETTERS).filter { it.isNotEmpty() }
    if (words.isEmpty()) return null
    if (words.size == 1) return words[0].take(2).uppercase()
    return (words[0].take(1) + words[1].take(1)).uppercase()
}

// null means draw the generic payee icon; a user description always earns initials
fun avatarInitialsOf(row: TransactionEntity): String? {
    val description = row.description
    if (!description.isNullOrBlank()) return initialsOf(description)
    if (isOpaquePayee(row.payeeRaw)) return null
    return initialsOf(row.payeeRaw)
}

fun methodLabelOf(templateId: String?): String? {
    if (templateId == null) return null
    if (templateId in AppConfig.UPI_TEMPLATE_IDS) return METHOD_UPI
    if (templateId in AppConfig.CARD_TEMPLATE_IDS) return METHOD_CARD
    return null
}

// "UPI · SMS · 2:15 PM"; an llm-read row has no template, so it reads "SMS · 2:15 PM"
fun metaLineOf(row: TransactionEntity, zone: ZoneId): String {
    val parts = mutableListOf<String>()
    val method = methodLabelOf(row.templateId)
    if (method != null) parts.add(method)
    parts.add(SOURCE_SMS)
    parts.add(formatTimeOfDay(row.occurredAt, zone))
    return parts.joinToString(META_SEPARATOR)
}
```
About initials: the design's sample initials contradict each other ("To Powai" is TO in one picture
and PO in another). The rule above is the one rule to use: it reads the shown name, so the
description when there is one, otherwise the payee.

### LogFilters.kt (feature/transactions, no Compose imports)
```kotlin
package com.aryan.expensetracker.feature.transactions

import com.aryan.expensetracker.core.config.AppConfig
import com.aryan.expensetracker.core.db.entity.TransactionEntity
import com.aryan.expensetracker.feature.common.toEpochDay
import java.time.YearMonth
import java.time.ZoneId

private const val CHIP_COUNT_SEPARATOR: String = " · "

// the quick chips; Cash and Bank join this list once a cash entry can exist
enum class LogFilter(val label: String) {
    ALL("All"),
    RECEIVED("Received"),
    UNTAGGED("Untagged"),
}

data class DayRows(val epochDay: Long, val rows: List<TransactionEntity>)

data class EmptyContext(
    val query: String,
    val monthLabel: String,
    val isDatabaseEmpty: Boolean,
    val isFilteredOut: Boolean,
)

fun filterRows(rows: List<TransactionEntity>, filter: LogFilter): List<TransactionEntity> {
    if (filter == LogFilter.ALL) return rows
    val kept = ArrayList<TransactionEntity>()
    for (row in rows) {
        if (filter == LogFilter.RECEIVED && row.direction == AppConfig.DIRECTION_CREDIT) kept.add(row)
        if (filter == LogFilter.UNTAGGED && row.tag == null) kept.add(row)
    }
    return kept
}

// only the calendar's current month gets a count; ~2,900 old untagged rows are history, not a to-do
fun countUntaggedThisMonth(monthRows: List<TransactionEntity>, viewedMonth: YearMonth, currentMonth: YearMonth): Int? {
    if (viewedMonth != currentMonth) return null
    var count = 0
    for (row in monthRows) {
        if (row.tag == null) count++
    }
    return count
}

fun chipLabel(filter: LogFilter, untaggedCount: Int?): String {
    if (filter != LogFilter.UNTAGGED) return filter.label
    if (untaggedCount == null || untaggedCount == 0) return filter.label
    return "${filter.label}$CHIP_COUNT_SEPARATOR$untaggedCount"
}

// rows arrive newest first, so equal days sit together and one pass groups them
fun groupRowsByDay(rows: List<TransactionEntity>, zone: ZoneId): List<DayRows> {
    val groups = mutableListOf<DayRows>()
    var currentDay = Long.MIN_VALUE
    var currentRows = mutableListOf<TransactionEntity>()
    for (row in rows) {
        val epochDay = toEpochDay(row.occurredAt, zone)
        if (epochDay != currentDay && currentRows.isNotEmpty()) {
            groups.add(DayRows(currentDay, currentRows))
            currentRows = mutableListOf()
        }
        currentDay = epochDay
        currentRows.add(row)
    }
    if (currentRows.isNotEmpty()) groups.add(DayRows(currentDay, currentRows))
    return groups
}

// debits only: a day with nothing but credits spent nothing and shows no total
fun daySpendPaise(rows: List<TransactionEntity>): Long {
    var total = 0L
    for (row in rows) {
        if (row.direction == AppConfig.DIRECTION_DEBIT) total += row.amountPaise
    }
    return total
}

// an empty list always says why, naming what the user typed or picked
fun describeEmptyLog(context: EmptyContext): String {
    if (context.isFilteredOut) return "No transactions match these filters."
    if (context.query.isNotBlank()) return "No matches for '${context.query.trim()}'."
    if (context.isDatabaseEmpty) return "Waiting for your first message."
    return "Nothing here for ${context.monthLabel}."
}
```
`DayRows`, `groupRowsByDay` and `describeEmptyLog` are deliberately named differently from the
private `DayGroup`, `groupByDay` and `describeEmpty` still in `TransactionsScreen.kt`. Same-name
top-level declarations in one package would clash. Unit 4 deletes the old ones.

### Tests
Build rows with `testRow(...)` from `feature/chat/ChatFixtures.kt` and `.copy(...)`. Its `templateId`
is `"upi-debit"`, which is not a real id, so method-label tests must set `templateId` themselves.
Use `TEST_ZONE` from the same file for every zone argument. For a fixed time, use
`LocalDateTime.of(2026, 12, 5, 14, 15).atZone(TEST_ZONE).toInstant().toEpochMilli()`.

`MoneyTest` (add):
- `formatRupees(0)` = `₹0`. `formatRupees(129_900)` = `₹1,299`. `formatRupees(3_360_000)` = `₹33,600`
- `formatRupees(10_000_000)` = `₹1,00,000`. `formatRupees(12_345_678_900L)` = `₹12,34,56,789`
- `formatRupees(13_950)` = `₹139.50`. `formatRupees(5)` = `₹0.05`
- `formatSignedRupees(129_900, DEBIT)` = `"−₹1,299"`. `formatSignedRupees(60_000, CREDIT)` = `+₹600`
- The two existing `formatPaise` tests stay unchanged and green

`DisplayFormatTest` (new, `feature/common`):
- With today = 2026-12-05: epochDay of today gives `("Today", "Sat, 5 Dec")`. 2026-12-04 gives
  `("Yesterday", "Fri, 4 Dec")`. 2026-12-03 gives `("Thursday", "3 Dec")`. 2023-12-03 gives
  `("Sunday", "3 Dec 2023")`.
- `formatTimeOfDay` at 14:15 in `TEST_ZONE` = `2:15 PM`

`RowTextTest` (new):
- `displayNameOf`: a description wins over the payee. A blank description (`"  "`) falls back to the payee.
- `initialsOf`: `"Rohan S."` gives `RS`, `"Amazon"` gives `AM`, `"Samaan: eggs, vanilla"` gives `SE`, `"1234"` gives null.
- `isOpaquePayee`: true for `"Q30103640@YBL"`, `"PAYTMQR2810050501011"`, `AppConfig.STUB_PAYEE`
  and `"X"`. False for `"AMAZON PAY INDIA"`, `"IRCTC"` and `"Rohan S."`.
- `avatarInitialsOf`: an opaque payee with no description gives null. The same opaque payee with
  description `"Dinner with Arpit"` gives `DW`. A very long payee
  (`"AARYAN JAIDEEP KANERIA AND SONS TRADING COMPANY"`) gives `AJ`.
- `methodLabelOf`: each UPI id gives `UPI`, `card_spent` gives `Card`, null gives null, `"upi-debit"` gives null.
- `metaLineOf`: `upi_sent` at 14:15 gives `UPI · SMS · 2:15 PM`. `card_spent` gives `Card · SMS · 2:15 PM`.
  A null templateId gives `SMS · 2:15 PM`.

`LogFiltersTest` (new):
- `filterRows`: ALL returns the same list. RECEIVED keeps only credits. UNTAGGED keeps an untagged
  credit and an untagged debit, and drops tagged rows.
- `countUntaggedThisMonth`: viewed == current gives the count of `tag == null`. Viewed is a past
  month gives null. An empty month in the current month gives 0.
- `chipLabel`: (UNTAGGED, 3) gives `Untagged · 3`. (UNTAGGED, null) gives `Untagged`. (UNTAGGED, 0)
  gives `Untagged`. (ALL, 3) gives `All`.
- `groupRowsByDay`: 3 rows over 2 days, newest first, give 2 groups in order with the right row
  counts. An empty list gives an empty list.
- `daySpendPaise`: a mixed day of debits 129_900 and 50_000 plus a credit 60_000 gives 179_900. A
  credits-only day gives 0.
- `describeEmptyLog`: isFilteredOut wins over a query, a query wins over an empty database, and the
  fallback names the month.

### Done when
- [ ] `formatPaise` and `formatPaisePlain` are byte-for-byte unchanged
- [ ] RowText.kt and LogFilters.kt import nothing from `androidx.compose`
- [ ] Every function above has the exact name and signature shown (unit 3 calls them)
- [ ] `"Lent"` is in `AppConfig.TAGS`
- [ ] New tests pass and old tests stay green

---

## Unit 3 - Composables

Uses only units 1 and 2. Every colour comes from `MaterialTheme.colorScheme` or
`LocalExtraColors.current`, and every text style from `MaterialTheme.typography` (see the usage table).

### Files
```
main  feature/common/PillChip.kt                 NEW   the rounded chip (quick filters + tag picker)
main  feature/common/TagPill.kt                  NEW   TagPill + UntaggedPill
main  feature/common/TagChip.kt                  DELETE (only TransactionRow used it)
main  feature/transactions/LogHeader.kt          NEW   title, month, health line, month buttons
main  feature/transactions/SearchField.kt        NEW   48dp search box
main  feature/transactions/QuickFilterChips.kt   NEW   All / Received / Untagged · N
main  feature/transactions/SpendingCard.kt       NEW   the green card
main  feature/transactions/DayCard.kt            NEW   day header + white card of rows
main  feature/transactions/RowAvatar.kt          NEW   initials, generic icon, or the selection checkbox
main  feature/transactions/TransactionRow.kt     REWRITE  same signature, new look
main  feature/transactions/TagSheet.kt           EDIT  restyle only, same signatures and behaviour
```

### PillChip.kt
Markup (Main.dc.html line 53): min-height 40, padding 0 16, radius full, 1px border, 14/500.
Unselected: white fill, primary text, input-border border. Selected: primary fill, white text,
primary border.
```kotlin
// one chip shape for quick filters and the tag picker: filled green when picked, outlined when not
@Composable
fun PillChip(label: String, isSelected: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val container = if (isSelected) colors.primary else colors.surface
    val content = if (isSelected) colors.onPrimary else colors.primary
    val borderColor = if (isSelected) colors.primary else colors.outline
    Box(
        modifier = Modifier
            .heightIn(min = 40.dp)
            .clip(CircleShape)
            .background(container)
            .border(1.dp, borderColor, CircleShape)
            .selectable(selected = isSelected, onClick = onClick)
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text = label, style = MaterialTheme.typography.labelLarge, color = content, maxLines = 1)
    }
}
```

### TagPill.kt
Markup line 109: tag pill padding 2/8, radius 6, soft fill, primary text, 12/500. Line 112: the
Untagged pill is padding 1/7 plus a 1px dashed `#609966` border, radius 6, primary text. Compose
draws the dashed border inside the box, so the Untagged pill uses padding 2/8. Both pills are then
the same height.
```kotlin
@Composable
fun TagPill(tag: String) {
    Text(
        text = tag,
        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
        color = MaterialTheme.colorScheme.onPrimaryContainer,
        maxLines = 1,
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(MaterialTheme.colorScheme.primaryContainer)
            .padding(horizontal = 8.dp, vertical = 2.dp),
    )
}

// untagged is shown, not hidden: a dashed outline reads as "still to do" without shouting
@Composable
fun UntaggedPill() {
    Text(
        text = "Untagged",
        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
        color = MaterialTheme.colorScheme.primary,
        maxLines = 1,
        modifier = Modifier
            .dashedOutline(LocalExtraColors.current.accentStrong)
            .padding(horizontal = 8.dp, vertical = 2.dp),
    )
}

// compose has no dashed border modifier, so the outline is drawn by hand, inset by half the stroke
private fun Modifier.dashedOutline(color: Color): Modifier = drawBehind {
    val strokeWidth = 1.dp.toPx()
    val dashes = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 2.dp.toPx()))
    drawRoundRect(
        color = color,
        topLeft = Offset(strokeWidth / 2, strokeWidth / 2),
        size = Size(size.width - strokeWidth, size.height - strokeWidth),
        cornerRadius = CornerRadius(6.dp.toPx()),
        style = Stroke(width = strokeWidth, pathEffect = dashes),
    )
}
```
`Color` here is the parameter type `androidx.compose.ui.graphics.Color`, not a literal.

### LogHeader.kt
Markup lines 25-37: title 28/600 with letter-spacing -0.02em, month label 14 in secondary text,
gap 4. Two 44dp circle buttons, 1px input-border border, white fill, primary 18dp icon, gap 4.
The markup's 52px top padding includes the phone's status bar. The outer Scaffold already applies the
status-bar inset, so use **top = 16dp**. Sides are 20dp.

The health line is not in the design. It is kept as the silent-failure alarm, as one quiet
labelSmall line under the month label.
```kotlin
private const val DISABLED_ALPHA: Float = 0.38f

// the fixed top: title, which month, whether capture is alive, and the month arrows
@Composable
fun LogHeader(summary: MonthSummary, onMonthChange: (Int) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 16.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("Transactions", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onSurface)
            Text(formatMonth(summary.month), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(buildHealthLine(summary), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            MonthButton(step = -1, isEnabled = true, onMonthChange = onMonthChange)
            MonthButton(step = 1, isEnabled = summary.month < YearMonth.now(), onMonthChange = onMonthChange)
        }
    }
}

// a 44dp outlined circle; the icon carries no label, so the box carries the spoken one
@Composable
private fun MonthButton(step: Int, isEnabled: Boolean, onMonthChange: (Int) -> Unit) {
    val isBack = step < 0
    val primary = MaterialTheme.colorScheme.primary
    Box(
        modifier = Modifier
            .size(44.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape)
            .clickable(enabled = isEnabled, role = Role.Button) { onMonthChange(step) }
            .semantics { contentDescription = if (isBack) "Previous month" else "Next month" },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = if (isBack) LineIcons.ChevronLeft else LineIcons.ChevronRight,
            contentDescription = null,
            tint = if (isEnabled) primary else primary.copy(alpha = DISABLED_ALPHA),
            modifier = Modifier.size(18.dp),
        )
    }
}

// the silent-failure alarm; the unread half is hidden at zero so a healthy queue says nothing
private fun buildHealthLine(summary: MonthSummary): String {
    val lastSms = "Last SMS: ${describeLastSeen(summary.lastSmsAt)}"
    if (summary.pendingCount <= 0) return lastSms
    return "$lastSms  •  Unread: ${summary.pendingCount}"
}
```
`MonthSummary` is the existing class in package `feature.common`, currently in `MonthHeader.kt`.
Unit 4 moves it to its own file in the same package, so this import does not change.

### SearchField.kt
Markup lines 40-45: the row has padding 16 20 0. The box is 48dp tall, radius 14, 1px input-border
border, white, horizontal padding 16, gap 10. The search icon is 18dp in secondary text. Text is 15,
and the placeholder "Search merchant or note" is in secondary text. **The filter button is hidden**,
so the box takes the full width. Material `OutlinedTextField` is 56dp with its own paddings, so this
is a `BasicTextField`.
```kotlin
// a 48dp box per the design; OutlinedTextField cannot be made this short without fighting it
@Composable
fun SearchField(query: String, onQueryChange: (String) -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    val colors = MaterialTheme.colorScheme
    BasicTextField(
        value = query,
        onValueChange = onQueryChange,
        singleLine = true,
        textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.onSurface),
        cursorBrush = SolidColor(colors.primary),
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 20.dp, top = 16.dp)
            .semantics { contentDescription = "Search transactions" },
        decorationBox = { innerField ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .clip(shape)
                    .background(colors.surface)
                    .border(1.dp, colors.outline, shape)
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(LineIcons.Search, contentDescription = null, tint = colors.onSurfaceVariant, modifier = Modifier.size(18.dp))
                Box(modifier = Modifier.weight(1f)) {
                    if (query.isEmpty()) {
                        Text("Search merchant or note", style = MaterialTheme.typography.bodyLarge, color = colors.onSurfaceVariant)
                    }
                    innerField()
                }
            }
        },
    )
}
```

### QuickFilterChips.kt
Markup line 51: gap 8, padding 12 20 4, horizontal scroll.
```kotlin
// All / Received / Untagged; Cash and Bank stay hidden until a cash entry can exist
@Composable
fun QuickFilterChips(selected: LogFilter, untaggedCount: Int?, onSelect: (LogFilter) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        for (filter in LogFilter.entries) {
            PillChip(chipLabel(filter, untaggedCount), filter == selected) { onSelect(filter) }
        }
    }
}
```

### SpendingCard.kt
Markup lines 59-83: primary fill, radius 20, padding 16 18 6, gap 12. The heading "Spent in
December" is 13/500 in soft fill. The total is 36/600, tabular, white. The figures grid has 3 equal
columns with gap 8. Each figure has a 12 label in soft fill and a 15/600 tabular white value, with
gap 2.

Changes for this pass:
- The **Cash column**, the **scope pill** and the **Compare with balances row** are hidden.
- With the compare row gone, the bottom padding becomes **16** (the 6 only made sense above a 44dp row).
- The grid keeps three equal slots: Bank, Received, then an empty slot. The columns then sit where
  the design puts them.

Bank equals the total until cash exists. It stays because the user listed only the Cash column as
hidden. Values: the total and Bank are `formatRupees(summary.spentPaise)`. Received is
`formatSignedRupees(receivedPaise, CREDIT)` when it is above zero, otherwise `formatRupees(0)` (`₹0`,
no plus). The card always reflects the whole viewed month. It ignores the chip and the search box,
and shows `₹0` for a month with no rows.
```kotlin
// the month's spend at a glance; it always covers the whole month, whatever chip or search is active
@Composable
fun SpendingCard(summary: MonthSummary) {
    val colors = MaterialTheme.colorScheme
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(colors.primary)
            .padding(start = 18.dp, end = 18.dp, top = 16.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = "Spent in ${formatMonthName(summary.month)}",
            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
            color = colors.primaryContainer,
        )
        Text(
            text = formatRupees(summary.spentPaise),
            style = tabularStyle(MaterialTheme.typography.displaySmall),
            color = colors.onPrimary,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            CardFigure("Bank", formatRupees(summary.spentPaise), Modifier.weight(1f))
            CardFigure("Received", receivedText(summary.receivedPaise), Modifier.weight(1f))
            Spacer(modifier = Modifier.weight(1f)) // the cash column's slot, so columns keep the design's widths
        }
    }
}

@Composable
private fun CardFigure(label: String, value: String, modifier: Modifier) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primaryContainer)
        Text(value, style = tabularStyle(MaterialTheme.typography.titleSmall), color = MaterialTheme.colorScheme.onPrimary, maxLines = 1)
    }
}

// a plus only on money that actually came in; zero is just zero
private fun receivedText(receivedPaise: Long): String {
    if (receivedPaise <= 0L) return formatRupees(0L)
    return formatSignedRupees(receivedPaise, AppConfig.DIRECTION_CREDIT)
}
```

### DayCard.kt
Markup lines 86-91. The section has gap 8. The header has padding 0 4: the day name is 13/600 in
text colour, then ` · date` in 13/400 secondary text, with the total right-aligned in 13 secondary
tabular. The card is white with a 1px border, radius 18, clipped. Line 94: dividers between rows are
1px in the divider colour, inset 72dp from the start.

The total reads `formatRupees(daySpend) + " spent"`. It is computed from the rows **shown** (after
the chip filter), as in the design. It is shown only when above zero, so a credits-only day has no
total.
```kotlin
data class DayCardCallbacks(
    val onOpen: (TransactionEntity) -> Unit,
    val onToggleSelection: (Long) -> Unit,
    val onLongPress: (Long) -> Unit,
)

// one day: a quiet header with the day's spend, then its rows in a single white card
@Composable
fun DayCard(group: DayRows, selectedIds: Set<Long>, callbacks: DayCardCallbacks) {
    val shape = RoundedCornerShape(18.dp)
    val isSelecting = selectedIds.isNotEmpty()
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        DayHeader(group)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(shape)
                .background(MaterialTheme.colorScheme.surface)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape),
        ) {
            for ((index, row) in group.rows.withIndex()) {
                if (index > 0) {
                    HorizontalDivider(
                        thickness = 1.dp,
                        color = LocalExtraColors.current.divider,
                        modifier = Modifier.padding(start = 72.dp),
                    )
                }
                TransactionRow(
                    row = row,
                    selection = RowSelection(isSelecting, selectedIds.contains(row.id)),
                    actions = RowActions(
                        onTap = { if (isSelecting) callbacks.onToggleSelection(row.id) else callbacks.onOpen(row) },
                        onLongPress = { callbacks.onLongPress(row.id) },
                    ),
                )
            }
        }
    }
}

@Composable
private fun DayHeader(group: DayRows) {
    val header = dayHeaderText(group.epochDay, LocalDate.now())
    val daySpend = daySpendPaise(group.rows)
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        Text(header.day, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurface)
        Text(
            text = " · ${header.date}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        if (daySpend > 0L) {
            Text(
                text = "${formatRupees(daySpend)} spent",
                style = tabularStyle(MaterialTheme.typography.bodySmall),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
```

### RowAvatar.kt
Markup line 97: a 44dp circle in soft fill, with initials in primary at 13/600. An opaque payee gets
`LineIcons.Payee` at 20dp in primary instead. In selection mode the avatar slot shows the checkbox
(theme colours) centred in the same 44dp box, so rows do not shift.
```kotlin
// initials when the name has some, the generic payee icon when it is a handle, the checkbox while selecting
@Composable
fun RowAvatar(initials: String?, selection: RowSelection) {
    if (selection.isActive) {
        Box(modifier = Modifier.size(44.dp), contentAlignment = Alignment.Center) {
            Checkbox(checked = selection.isSelected, onCheckedChange = null)
        }
        return
    }
    Box(
        modifier = Modifier.size(44.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer),
        contentAlignment = Alignment.Center,
    ) {
        if (initials != null) {
            Text(initials, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
        } else {
            Icon(LineIcons.Payee, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
        }
    }
}
```

### TransactionRow.kt (rewrite, keep `RowSelection`, `RowActions` and the signature)
Markup lines 96-121. The row is min-height 68 with padding 12 14 12 16 (top, end, bottom, start) and
gap 12. The name is 15/500, one line, ellipsis. Under it is a row with gap 6: the tag pill or the
Untagged pill, then the meta line in 12 secondary text, one line, ellipsis. The amount is 15/600
tabular: `amountColor(direction)` gives text colour for debits and received green for credits. The
chevron is 16dp in the accent line colour. The markup's `margin-left: -4px` against the gap of 12
makes 8 between amount and chevron, so they share an inner row with spacing 8.

Edge cases:
- A long payee or description ellipsizes. The amount never shrinks (`softWrap = false`).
- The pill is measured before the meta line, so the meta line is what ellipsizes ("UPI · SMS · 2:...").
- A description present: the name is the description, initials come from it, and the payee is not
  shown on the row (it is in the tag sheet).
- A payee seen only once gets no special treatment. If the pipeline auto-tagged it Daily spends, it
  shows that pill.
- A selected row's background is `primaryContainer`. Otherwise it is `surface`.
```kotlin
data class RowSelection(val isActive: Boolean, val isSelected: Boolean)

data class RowActions(val onTap: () -> Unit, val onLongPress: () -> Unit)

// avatar, name over pill and meta, then the signed amount and a chevron; tap opens, long-press selects
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TransactionRow(row: TransactionEntity, selection: RowSelection, actions: RowActions) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(if (selection.isSelected) colors.primaryContainer else colors.surface)
            .combinedClickable(onClick = actions.onTap, onLongClick = actions.onLongPress)
            .heightIn(min = 68.dp)
            .padding(start = 16.dp, end = 14.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        RowAvatar(avatarInitialsOf(row), selection)
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = displayNameOf(row),
                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                color = colors.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                if (row.tag != null) TagPill(row.tag) else UntaggedPill()
                Text(
                    text = metaLineOf(row, ZoneId.systemDefault()),
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = formatSignedRupees(row.amountPaise, row.direction),
                style = tabularStyle(MaterialTheme.typography.titleSmall),
                color = amountColor(row.direction),
                maxLines = 1,
                softWrap = false,
            )
            Icon(
                imageVector = LineIcons.ChevronRight,
                contentDescription = null,
                tint = LocalExtraColors.current.accentLine,
                modifier = Modifier.size(16.dp),
            )
        }
    }
}
```
`amountColor` and `tabularStyle` stay in `feature/common/DisplayFormat.kt`, unchanged.
`amountColor` already returns `tertiary` (received green) for credits and `onSurface` for debits.

### TagSheet.kt (restyle only)
Keep `TagSheet(row, onSave, onDismiss)`, `BulkTagSheet(selectedCount, onPick, onDismiss)`,
`TagPicker` and `OriginalMessage`, along with their behaviour (toggle-off a picked tag, collapse to
`AppConfig.RAW_MESSAGE_COLLAPSED_LINES`, selectable text, Show more/less only when clipped).
Change only the following:
- `ModalBottomSheet(onDismissRequest = onDismiss, containerColor = MaterialTheme.colorScheme.surface,
  shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))` in both sheets. Content padding:
  start/end 20, bottom 32. Spacing: 12.
- The amount is `formatSignedRupees(row.amountPaise, row.direction)` in
  `tabularStyle(MaterialTheme.typography.displaySmall)`, coloured `amountColor(row.direction)`.
  Remove the `formatRowAmount` import.
- The payee is `titleMedium`. The date is `formatDateTime(row.occurredAt)` in `bodyMedium`,
  `onSurfaceVariant`.
- `OriginalMessage` text sits in a box: `clip(RoundedCornerShape(12.dp))`,
  `background(colorScheme.background)`, `border(1.dp, colorScheme.outlineVariant, RoundedCornerShape(12.dp))`,
  padding 12. Text style is `bodySmall`, `onSurfaceVariant`.
- `TagPicker` uses `PillChip(tag, tag == selectedTag) { onPick(tag) }` in place of `FilterChip`.
  FlowRow spacing is 8/8. Replace the comment "all thirteen tags wrap into view at once..." with
  "every tag wraps into view at once, so picking one is never a horizontal hunt". There are now 14 tags.
- The description field stays `OutlinedTextField` with `shape = RoundedCornerShape(12.dp)` (colours
  come from the theme).
- The Save button is `Button(shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth().height(48.dp))`
  with `Text("Save", style = MaterialTheme.typography.labelLarge)`.
- The bulk sheet title "Tag N selected" is `titleMedium`.

### Tests
None new. This unit is UI. Existing tests stay green.

### Done when
- [ ] Every file above exists. TagChip.kt is gone and nothing references `TagChip`
- [ ] No `Color(0x`, `Color.Black`/`White`/`Gray`, `dynamic*ColorScheme` or `FilterChip` in these files
- [ ] `TransactionRow` signature unchanged. The old screen still compiles and runs
- [ ] Each file is under ~200 lines, with one public composable per file (DayCard.kt also holds `DayCardCallbacks`, TagPill.kt holds both pills)
- [ ] Build and tests green

---

## Unit 4 - Wiring

### Files
```
main  feature/transactions/TransactionsViewModel.kt   EDIT   filter + visible rows + untagged count
main  feature/transactions/TransactionsScreen.kt      REWRITE  composes the new pieces
main  feature/transactions/SelectionBar.kt            NEW    moved out of the screen and restyled
main  feature/common/MonthSummary.kt                  NEW    the data class, moved unchanged from MonthHeader.kt
main  feature/common/MonthHeader.kt                   DELETE
main  feature/common/DisplayFormat.kt                 EDIT   delete formatRowAmount and formatDayHeader (now unused)
main  core/nav/AppBottomBar.kt                        NEW    Log / Chat tabs
main  core/nav/AppNavHost.kt                          EDIT   use AppBottomBar, consume insets
test  feature/transactions/TransactionsViewModelTest.kt  EDIT  two tests
```

### TransactionsViewModel.kt (additions; everything existing stays)
Declare these **after** `rows` and `monthRows` (initialisation order).
```kotlin
private val filterState = MutableStateFlow(LogFilter.ALL)
val filter: StateFlow<LogFilter> = filterState.asStateFlow()

// the chip narrows whatever list is showing: the month, or search hits across every month
val visibleRows: StateFlow<List<TransactionEntity>> = combine(rows, filterState) { shownRows, chip ->
    filterRows(shownRows, chip)
}.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

// counted from the month rows already observed, so it costs no query; null away from the current month
val untaggedCount: StateFlow<Int?> = combine(monthState, monthRows) { month, shownMonthRows ->
    countUntaggedThisMonth(shownMonthRows, month, YearMonth.now())
}.stateIn(viewModelScope, SharingStarted.Eagerly, null)

// a new chip clears the selection, so rows the chip just hid can never be bulk-tagged by accident
fun setFilter(filter: LogFilter) {
    filterState.value = filter
    selectedIdsState.value = emptySet()
}
```
Behaviour:
- Search plus chip: search still ignores the month, and the chip then narrows the hits.
- Performance: `filterRows` is one pass over rows already in memory. A month has ~100 rows, and the
  worst-case search has ~2,900. No new DAO query, no SUM, no full-table load.
- Untagged in a past month: the chip shows no count and filters that month's untagged rows.
- Like `summary`, `untaggedCount` can lag the month switch by one emission. That is acceptable.

### MonthSummary.kt
Move `data class MonthSummary(...)` from `MonthHeader.kt` unchanged into
`feature/common/MonthSummary.kt` (package `com.aryan.expensetracker.feature.common`). Then delete
`MonthHeader.kt`. `LogHeader.kt` replaces it.

### DisplayFormat.kt
Delete `formatRowAmount` and `formatDayHeader`, which no longer have callers. Then drop the
`formatPaise` / `formatPaisePlain` imports if unused. Keep `amountColor`, `tabularStyle`,
`formatMonth`, `formatMonthName`, `monthStartMillis`, `toEpochDay`, `formatDateTime`,
`describeLastSeen` and the unit-2 additions. Grep before deleting. If anything still calls them,
stop and report.

### TransactionsScreen.kt (rewrite)
Keep: `rememberTransactionsViewModel`, `TagEventEffect`, `RowSheet`, `BulkSheet`, the
`LifecycleResumeEffect` status refresh, and the `BackHandler`. Delete: `DayGroup`, `ListCallbacks`,
`TransactionList`, `DayHeader`, `EmptyState`, `groupByDay`, `describeEmpty` and the old
`MonthAndList`. Move `SelectionBar` to its own file.

Layout (markup lines 23-130): header, search and chips are fixed. Below them, one `LazyColumn` holds
the spending card and the day cards, with content padding 12 20 20 (top, sides, bottom) and spacing
20. There is **one lazy item per day** (header plus card). This stays lazy over thousands of search
hits without per-row corner logic.
```kotlin
// what the list needs, gathered so LogList stays at two parameters
private data class LogListContent(
    val summary: MonthSummary,
    val rows: List<TransactionEntity>,
    val selectedIds: Set<Long>,
    val emptyMessage: String?,
)

@Composable
fun TransactionsScreen() {
    // ...unchanged state, effects and sheets...
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0), // the app scaffold already applied the system bars
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = { if (selectedIds.isNotEmpty()) SelectionBar(selectedIds.size, { isBulkSheetOpen = true }, { viewModel.clearSelection() }) },
    ) { insets ->
        LogContent(viewModel, Modifier.padding(insets)) { row -> openedRow = row }
    }
    // ...RowSheet / BulkSheet unchanged...
}

// the fixed top (header, search, chips) over the scrolling card and days
@Composable
private fun LogContent(viewModel: TransactionsViewModel, modifier: Modifier, onOpen: (TransactionEntity) -> Unit) {
    val summary by viewModel.summary.collectAsState()
    val query by viewModel.query.collectAsState()
    val filter by viewModel.filter.collectAsState()
    val untaggedCount by viewModel.untaggedCount.collectAsState()
    val rows by viewModel.rows.collectAsState()
    val visibleRows by viewModel.visibleRows.collectAsState()
    val selectedIds by viewModel.selectedIds.collectAsState()
    val isDatabaseEmpty by viewModel.isDatabaseEmpty.collectAsState()

    val emptyContext = EmptyContext(query, formatMonthName(summary.month), isDatabaseEmpty, rows.isNotEmpty())
    val emptyMessage = if (visibleRows.isEmpty()) describeEmptyLog(emptyContext) else null

    Column(modifier = modifier.fillMaxSize()) {
        LogHeader(summary, viewModel::changeMonth)
        SearchField(query, viewModel::setQuery)
        QuickFilterChips(filter, untaggedCount, viewModel::setFilter)
        LogList(
            content = LogListContent(summary, visibleRows, selectedIds, emptyMessage),
            callbacks = DayCardCallbacks(onOpen, viewModel::toggleSelection, viewModel::startSelection),
        )
    }
}

// one lazy item per day keeps thousands of search hits cheap; the spending card scrolls with the days
@Composable
private fun LogList(content: LogListContent, callbacks: DayCardCallbacks) {
    val zone = ZoneId.systemDefault()
    val groups = remember(content.rows) { groupRowsByDay(content.rows, zone) }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        item(key = "spending") { SpendingCard(content.summary) }
        val emptyMessage = content.emptyMessage
        if (emptyMessage != null) {
            item(key = "empty") { EmptyMessage(emptyMessage) }
        }
        for (group in groups) {
            item(key = "day-${group.epochDay}") { DayCard(group, content.selectedIds, callbacks) }
        }
    }
}

// markup line 128: centred 14 secondary text, 24 above and below
@Composable
private fun EmptyMessage(message: String) {
    Text(
        text = message,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
    )
}
```
`isFilteredOut` is `rows.isNotEmpty()`, which is only consulted when `visibleRows` is empty. It means
rows existed and the chip removed them all.

Empty-state outcomes to check by hand:
- A month with no rows shows the card at ₹0, then "Nothing here for March."
- A search with no hits shows "No matches for 'xyz'."
- The Received chip on a month with no credits shows "No transactions match these filters."
- First run with no rows shows "Waiting for your first message."

### SelectionBar.kt
```kotlin
// only exists in selection mode; the X leaves it, and so does back
@Composable
fun SelectionBar(selectedCount: Int, onTag: () -> Unit, onCancel: () -> Unit) {
    Column(modifier = Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface)) {
        HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onCancel) {
                Icon(Icons.Default.Close, contentDescription = "Exit selection", tint = MaterialTheme.colorScheme.primary)
            }
            Text(
                text = "$selectedCount selected",
                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f).padding(start = 8.dp),
            )
            Button(
                onClick = onTag,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.padding(end = 8.dp).height(44.dp),
            ) {
                Text("Tag", style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}
```

### AppBottomBar.kt
Markup lines 132-146. White bar with a 1px border-colour top line. Each item has a 64x32 indicator
with radius 16 (soft fill when active), a 22dp icon (primary when active, secondary text when not)
and a 12 label (600 text colour when active, 500 secondary when not). Labels are **Log** and
**Chat**. **No badge on Chat.** Material `NavigationBarItem`'s indicator is already 64x32.
```kotlin
private data class TabItem(val route: String, val label: String, val icon: ImageVector)

private val TABS = listOf(
    TabItem(Routes.TRANSACTIONS, "Log", LineIcons.ListBullets),
    TabItem(Routes.CHAT, "Chat", LineIcons.Chat),
)

// the design's two tabs: a soft pill behind the active icon, and no badge on Chat
@Composable
fun AppBottomBar(currentRoute: String, onSelect: (String) -> Unit) {
    val colors = MaterialTheme.colorScheme
    Column {
        HorizontalDivider(thickness = 1.dp, color = colors.outlineVariant)
        NavigationBar(containerColor = colors.surface, tonalElevation = 0.dp) {
            for (tab in TABS) {
                val isSelected = tab.route == currentRoute
                NavigationBarItem(
                    selected = isSelected,
                    onClick = { onSelect(tab.route) },
                    icon = { Icon(tab.icon, contentDescription = null, modifier = Modifier.size(22.dp)) },
                    label = {
                        Text(
                            text = tab.label,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                            ),
                        )
                    },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = colors.primary,
                        selectedTextColor = colors.onSurface,
                        indicatorColor = colors.secondaryContainer,
                        unselectedIconColor = colors.onSurfaceVariant,
                        unselectedTextColor = colors.onSurfaceVariant,
                    ),
                )
            }
        }
    }
}
```

### AppNavHost.kt
- Delete `DESTINATIONS`. The bottom bar becomes
  `if (currentRoute != Routes.ONBOARDING) AppBottomBar(currentRoute) { route -> navigateToTab(navController, route) }`.
- `NavHost(modifier = Modifier.padding(padding).consumeWindowInsets(padding))`. Without the consume
  call, a screen with its own Scaffold would pad the status bar twice.
- Routes, start logic, `finishOnboarding` and `navigateToTab` stay unchanged. The route constant stays `TRANSACTIONS`.

### Tests (TransactionsViewModelTest, add two)
`FakeTransactionDao.observeBetween` returns `flowOf(snapshot)` and the ViewModel subscribes when
it is built, so **add the rows to `transactionDao.rows` before calling `buildViewModel()`**. Rows
added afterwards are never seen. That is a property of the fake. Do not change the ViewModel to work
around it.
Rows must fall in the current month in the **system** zone, because `monthStartMillis` uses
`systemDefault()` while `testRow` uses `TEST_ZONE`. So set
`occurredAt = System.currentTimeMillis()` with `.copy(...)`.
- `received chip keeps only credits`: add a debit and a credit dated now, `setFilter(LogFilter.RECEIVED)`,
  `advanceUntilIdle()`. `visibleRows.value` holds only the credit.
- `untagged count covers the current month only`: add an untagged row now, a tagged row now, and an
  untagged row with `occurredAt` 90 days ago. `untaggedCount.value == 1`. After `changeMonth(-1)`
  and `advanceUntilIdle()`, `untaggedCount.value == null`.

### Done when
- [ ] The screen matches `Transaction log (home).png` except for the hidden pieces listed under Decisions
- [ ] Search, month arrows (next disabled on the current month), tap-to-tag sheet, long-press bulk tag, undo snackbar and health line all still work
- [ ] The chips filter correctly. The Untagged count shows in the current month only. The Chat tab has no badge
- [ ] No filter button, no Compare row, no Cash/Bank chips, no Cash column, no scope pill
- [ ] Tabs read Log and Chat with the pill indicator
- [ ] No double status-bar padding on either tab
- [ ] `MonthHeader.kt`, `TagChip.kt`, `formatRowAmount` and `formatDayHeader` are gone, with no references left
- [ ] `TransactionsScreen.kt` under ~200 lines, every composable 10-40 lines where reasonable
- [ ] Build and tests green

---

## Font: present vs absent
- **Present** (`app/src/main/res/font/inter_regular.ttf`, `inter_medium.ttf`, `inter_semibold.ttf`):
  use the `Type.kt` snippet as written. `inter_bold.ttf` is unused, because no style uses weight 700.
  Leave the file alone; it costs nothing.
- **Absent**: replace the `AppFontFamily` value with `FontFamily.SansSerif`, then remove the `Font`
  and `R` imports. Nothing else changes. Say in your report which line you used.
- Do not add, download or delete font files. Committing `res/font/` and `licenses/` is the user's
  call. Until then, a builder working in a separate git worktree will not have them and must use the
  fallback line.

## Out of scope
- Any entity, DAO, migration or `DATABASE_VERSION` change. `fallbackToDestructiveMigration` stays as is.
- Cash entries, manual bank entries, transfers, "your share", month balances, recurring charges,
  chat history (see `tasks/ROADMAP.md`).
- The Transaction view/edit screen, Filters sheet, Compare with balances, Tag summary.
- Restyling ChatScreen or OnboardingScreen beyond what the theme change gives them for free.
- Dark theme, dynamic colour, adding or removing font files, thin scrollbars (Compose has none; do not build one).
- A badge on the Chat tab, or any untagged count outside the chip.
- Any new dependency.

## Verifier checklist
1. `gradlew.bat assembleDebug` and `gradlew.bat test` are green. If not, FAIL and stop.
2. `grep -rn "Color(0x\|Color\.TRANSPARENT" app/src/main` matches only `core/ui/theme/DesignTokens.kt`.
3. `grep -rn "Color\.\(Black\|White\|Gray\|Red\)" app/src/main` gives no matches.
   `grep -rn "dynamic.*ColorScheme\|isSystemInDarkTheme" app/src/main` gives no matches.
4. Theme.kt sets every colour role in the unit-1 snippet. Read it line by line. Any role left to
   default means purple can leak.
5. `TransactionEntity.kt`, `AppDatabase.kt`, `TransactionDao.kt` and `AppConfig.DATABASE_VERSION`
   are unchanged (`git diff --stat`).
6. `formatPaise` / `formatPaisePlain` are unchanged. All new money strings go through
   `formatRupees` / `formatSignedRupees`. No `"₹"` literal appears in `app/src/main` outside `AppConfig`.
7. RowText.kt and LogFilters.kt have no Compose imports. The unit-2 tests exist and cover every case
   listed above.
8. Nothing visible points at a missing screen: no filter button, no Compare row, no Cash/Bank chip,
   no Cash column, no scope pill, no Chat badge.
9. The health line is still shown and still hides "Unread" at zero.
10. "Lent" appears in the tag picker.
11. Read every touched file against RULEBOOK sections 3-7 and 11. Check comments are one line,
    composables stay short, files stay under ~200 lines, and there is no clever code. Quote each
    violation with file and line.
12. No log line contains a payee, amount or message body.
13. Report PASS, or FAIL with a numbered list. No fixes.

## Report back
Per unit: what was built, any snippet you had to change to compile and why, any deviation from
the numbers above, commands run, and test count before and after. State explicitly that the
superseded rules in the table at the top were applied on purpose.
