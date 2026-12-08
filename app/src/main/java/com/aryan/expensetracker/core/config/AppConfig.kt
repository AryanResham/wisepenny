package com.aryan.expensetracker.core.config

// one bank we read; senderKeyword is matched case-insensitively anywhere in the sender id (ADUNIONB, JM-UNIONB-S)
data class BankInfo(val id: String, val displayName: String, val senderKeyword: String)

object AppConfig {

    // the banks whose sms are ours; the first local gate. order is display order in Settings
    const val BANK_ID_HDFC: String = "hdfc"
    const val BANK_ID_UNION: String = "union"
    val BANKS: List<BankInfo> = listOf(
        BankInfo(BANK_ID_HDFC, "HDFC", "HDFC"),
        BankInfo(BANK_ID_UNION, "Union Bank", "UNIONB"),
    )

    // bump when a bank is added, so existing installs re-read the inbox once for that bank's past messages
    const val BANK_SET_VERSION: Int = 2

    // deliberately loose: this gate is before the queue, so anything it drops is lost for good.
    // "Money Transfer:Rs..." carries none of the verbs, which silently cost 201 real transactions.
    // junk that slips past is free - NON_TRANSACTION_MARKERS catches it downstream.
    // advance notices ("Rs 139 will be deducted") carry no "rs." or verb above, so their own words let them in
    val MONEY_WORDS: List<String> = listOf(
        "debited", "credited", "sent", "paid", "spent", "withdrawn", "received",
        "transfer", "upi", "a/c", "rs.", "deducted", "auto-debit", "e-mandate",
        "rs:", " dr ", " cr ",
    )

    const val MAX_MESSAGE_LENGTH: Int = 1000

    // two messages for one purchase normally arrive within a few days of each other
    const val DEDUP_LOOKBACK_MS: Long = 7L * 24 * 60 * 60 * 1000

    // bank timestamps carry no zone; both banks send IST
    const val BANK_TIME_ZONE: String = "Asia/Kolkata"

    // the shapes both banks write dates in; a two-field date borrows its year from the arrival time
    val BANK_DATE_FORMATS: List<String> = listOf(
        "dd/MM/yy", "dd-MM-yy", "dd/MM/yyyy", "dd-MM-yyyy", "yyyy-MM-dd",
    )
    const val BANK_DATE_WITH_YEAR_FORMAT: String = "dd-MM-yyyy"

    // a bank date in the future or further back than this is a typo ("28/12/26" in Dec 2025), so arrival time wins
    const val MAX_BANK_DATE_LAG_DAYS: Long = 7

    // a bank time of day a little after arrival is clock drift; further ahead it is a typo and arrival wins
    const val BANK_CLOCK_SKEW_MS: Long = 10L * 60 * 1000

    const val GEMINI_MODEL: String = "gemini-3.5-flash-lite"
    const val GEMINI_ENDPOINT: String =
        "https://generativelanguage.googleapis.com/v1beta/models/%s:generateContent"
    const val GEMINI_TIMEOUT_SECONDS: Long = 90

    const val MAX_PROCESSING_ATTEMPTS: Int = 10

    const val WORKER_BACKOFF_SECONDS: Long = 30

    const val MAX_LLM_CALLS_PER_DAY: Int = 1000

    // gap between model calls so a big backfill cannot trip google's per-minute limit
    const val LLM_MIN_GAP_MS: Long = 1500

    // the model said slow down, or the day's quota is spent; both mean wait, not fail
    const val LLM_REASON_RATE_LIMITED: String = "rate limited"
    const val LLM_REASON_DAILY_CAP: String = "daily cap"
    const val LLM_REASON_NO_KEY: String = "no api key"

    // chat: the tool loop gives up after this many model turns so a looping model cannot spend the day
    const val MAX_AGENT_STEPS: Int = 4

    // the hard ceiling on rows that leave the device for one question
    const val MAX_TOOL_ROWS: Int = 60

    // how much of the conversation is replayed to the model; that transcript is in memory, the visible one is saved
    const val CHAT_HISTORY_TURNS: Int = 20

    // chat history: who wrote a message, and which mode the router picked for a user message
    const val CHAT_ROLE_USER: String = "USER"
    const val CHAT_ROLE_BOT: String = "BOT"
    const val CHAT_MODE_LOG: String = "LOG"
    const val CHAT_MODE_ASK: String = "ASK"
    const val CHAT_MODE_REDATE: String = "REDATE"
    const val CHAT_MODE_EDIT: String = "EDIT"

    // what became of one item of a note; ASKING waits for the user (no sms, several sms, or approximate)
    const val RESOLUTION_MATCHED: String = "MATCHED"
    const val RESOLUTION_CASH: String = "CASH"
    const val RESOLUTION_BANK: String = "BANK"
    const val RESOLUTION_SKIPPED: String = "SKIPPED"
    const val RESOLUTION_ASKING: String = "ASKING"

    // a row typed in chat rather than read from an sms; its hash only has to satisfy the unique index
    const val SOURCE_CHAT: String = "CHAT"
    const val MANUAL_HASH_PREFIX: String = "manual-"
    const val METHOD_HINT_CASH: String = "cash"
    const val NOTE_DIRECTION_CREDIT: String = "credit"

    // the router: a question word first, or a question mark, sends the text to the tool loop
    val ASK_START_WORDS: Set<String> = setOf("how", "what", "show", "which", "when")
    // a bare "yes" or "ok" sent as a new message answers nothing; the router points to swipe-to-reply instead
    val ACK_WORDS: Set<String> = setOf("yes", "yeah", "ok", "no", "yep", "nope", "sure")
    const val MAX_NOTE_CHARS: Int = 1000
    const val DATE_WORD_TODAY: String = "today"
    const val DATE_WORD_YESTERDAY: String = "yesterday"
    // "1st", "2nd", and typos like "2md": a day number may carry up to two letters
    const val MAX_ORDINAL_SUFFIX_LETTERS: Int = 2
    const val YEAR_DIGITS: Int = 4
    const val TWO_DIGIT_YEAR_BASE: Int = 2000

    // matching a note item to an sms: same amount, the item's day plus or minus this many days
    const val MATCH_WINDOW_DAYS: Long = 1
    // "2nd-5th dec": a range up to this many days is searched day by day; a longer one keeps only its first day
    const val DAY_RANGE_MAX_DAYS: Int = 14
    // a note amount may differ from its sms by this percent (10) or, when the note says it is a guess, this (20)
    const val NEAR_MATCH_PERCENT: Long = 10
    const val APPROX_MATCH_PERCENT: Long = 20
    const val NEAR_MATCH_MAX_PILLS: Int = 4
    val APPROX_KEYWORDS: Set<String> = setOf("around", "about", "approx", "approximately", "roughly", "~")
    // description words shorter than this, or in this list, say nothing about who was paid
    const val PAYEE_HINT_MIN_LETTERS: Int = 3
    val PAYEE_HINT_STOP_WORDS: Set<String> = setOf(
        "FOR", "AND", "THE", "WITH", "PAID", "FROM", "INTO", "CASH", "SPENT", "AROUND", "BACK",
    )
    // an entry dated to another day than the note was sent sits at midday, clear of the window edges
    const val NOTE_ENTRY_HOUR: Int = 12
    const val THOUSAND_MULTIPLIER: Long = 1000L
    const val NOTE_DESCRIPTION_MAX_CHARS: Int = 60
    const val NOTE_NO_DESCRIPTION: String = "No note"

    // the chat screen
    const val CHAT_LOAD_LIMIT: Int = 300
    const val NOTE_QUOTE_MAX_LINES: Int = 2
    const val CHAT_INPUT_MAX_LINES: Int = 4
    const val CANDIDATE_PAYEE_MAX_CHARS: Int = 18
    const val BUBBLE_MAX_WIDTH_FRACTION: Float = 0.82f
    const val NOTE_CARD_WIDTH_FRACTION: Float = 0.89f
    const val UNDONE_CONTENT_ALPHA: Float = 0.45f

    // swipe right on a note to reply: drag is damped, past the trigger it replies, it never goes past the max
    const val SWIPE_REPLY_TRIGGER_DP: Float = 56f
    const val SWIPE_REPLY_MAX_DP: Float = 80f
    const val SWIPE_REPLY_DRAG_FACTOR: Float = 0.5f

    // the design's 40px header top includes the status bar; the app scaffold already pads that, so only 12 is added
    const val PAGE_HEADER_TOP_DP: Float = 12f
    // the reply arrow grows from this scale to full size as the drag reaches the trigger
    const val SWIPE_REPLY_ICON_MIN_SCALE: Float = 0.6f

    // a smart reply: at most this many edits, and a question from the model is cut to this length
    // forty, not ten: a reply naming days without saying which gives every item of the note its own MOVE_ANY
    const val REPLY_MAX_EDITS: Int = 40
    const val REPLY_QUESTION_MAX_CHARS: Int = 200

    // reply animations, kept short and quiet
    const val REPLY_CHIP_ANIM_MILLIS: Int = 180
    const val REPLY_HIGHLIGHT_MILLIS: Long = 1600
    const val REPLY_HIGHLIGHT_FADE_MILLIS: Int = 900
    const val READING_PULSE_MILLIS: Int = 900
    const val READING_PULSE_MIN_ALPHA: Float = 0.45f
    // white overlays on the green bubble and card, from the markup's rgba(255,255,255,a)
    const val QUOTE_FILL_ALPHA: Float = 0.12f
    const val SCOPE_PILL_ALPHA: Float = 0.16f

    // regex does the work now, so importing the whole inbox costs nothing
    const val BACKFILL_DAYS: Int = 3650

    const val TEMPLATES_ASSET: String = "templates.json"

    // a payee longer than this is a parse that ran past its terminator, not a shop name
    const val MAX_PAYEE_LENGTH: Int = 60

    // a message carrying any of these is an alert or an offer, never a completed payment
    val NON_TRANSACTION_MARKERS: List<String> = listOf(
        "OTP", "E-Mandate!", "SmartPay Scheduled", "will auto-debit", "will be deducted",
        "Forex Markup", "DECLINED", "Declined!", "Login Alert", "PIN Change",
        "Process Initiated", "has requested Rs", "Upcoming mandate", "Mandate Cancelled",
        "successfully cancelled", "successfully created", "registration on", "statement",
        "reward point", "Dear Customer", "will be charged", "balance", "apply now",
        "has failed", "successfully revoked", "lien of", "will be credited",
    )

    // safety lines banks append to real alerts; removed before the markers, or "OTP" would drop every Union credit
    val NON_TRANSACTION_FOOTERS: List<String> = listOf("never share otp/pin/cvv", "never share pin/otp")

    // words that suggest a message carries a balance; used only to count how many the balance templates miss
    val BALANCE_HINT_WORDS: List<String> = listOf("balance", "avl bal", "avl. bal", "bal:")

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
        "is scheduled on",
    )

    // a charge label the user types is cut to this, so a row never wraps into three lines
    const val MAX_CHARGE_LABEL_LENGTH: Int = 40

    // bump after a fix to the notice templates, so the one-off rescan card shows again and re-reads the inbox
    const val NOTICE_RESCAN_VERSION: Int = 2

    // pattern signal: the same payee and amount, at least this often, about a month apart, seen recently
    const val PATTERN_LOOKBACK_DAYS: Long = 400
    const val PATTERN_MIN_HITS: Int = 3
    const val PATTERN_MIN_GAP_DAYS: Long = 25
    const val PATTERN_MAX_GAP_DAYS: Long = 35
    const val PATTERN_ACTIVE_DAYS: Long = 45

    // the recurring list rolls a past due date forward at most this many cadence steps before giving up
    const val MAX_DUE_ROLL_STEPS: Int = 600

    // trailing company words differ between messages for one shop, so they are dropped
    val PAYEE_CORPORATE_SUFFIXES: Set<String> = setOf(
        "LIMITED", "LTD", "PRIVATE", "PVT", "INDIA", "SERVICES", "ENTERPRISES",
    )

    val TAGS: List<String> = listOf(
        "Food", "Groceries", "Travel", "Shopping", "Entertainment", "Utilities",
        "Health", "Investments", "Rent", "Transfers", "Lent", "Daily spends", "Income", "Other",
    )

    const val TAG_DAILY_SPENDS: String = "Daily spends"

    // a payee with this many digits is a handle or a qr id (Q30103640@YBL, PAYTMQR...), not a name
    const val OPAQUE_PAYEE_MIN_DIGITS: Int = 5

    // fewer letters than this cannot make initials anyone recognises
    const val MIN_NAME_LETTERS: Int = 2

    // the payment method each template implies, shown in the row's meta line; ids are from templates.json
    val UPI_TEMPLATE_IDS: Set<String> = setOf(
        "upi_sent", "upi_debit_vpa", "money_transfer", "upi_credit", "credit_alert", "upi_mandate",
        "union_mob_debit", "union_mob_credit", "union_mob_reversal", "union_mb_debit", "union_autopay",
    )
    val CARD_TEMPLATE_IDS: Set<String> = setOf("card_spent", "union_card_swipe")
    val BANK_TRANSFER_TEMPLATE_IDS: Set<String> = setOf(
        "union_transfer_to", "union_imps_debit", "union_imps_credit", "union_neft_credit",
    )

    // the reminder job wakes daily and posts once a month, on the 1st or the first days after if the phone was off
    const val BALANCE_REMINDER_CHECK_HOURS: Long = 24
    const val BALANCE_REMINDER_GRACE_DAYS: Int = 3

    // the hairline above the spending card's compare row: white at 18% over the hero fill, in both themes
    const val CARD_DIVIDER_ALPHA: Float = 0.18f

    // greyed-out icon buttons (the month arrows) keep the design's 38% content alpha
    const val DISABLED_CONTENT_ALPHA: Float = 0.38f

    // a tag's share bar never shrinks below this, so the smallest tag still shows a sliver
    const val TAG_BAR_MIN_PERCENT: Int = 3

    // the overview bar's track: white at the design's 18% over the hero fill (green in light, slate in dark)
    const val OVERVIEW_BAR_TRACK_ALPHA: Float = 0.18f

    const val PERCENT_SCALE: Long = 100L

    // initials: a one-word name gives two letters, a longer name gives one letter from each of two words
    const val INITIALS_FROM_ONE_WORD: Int = 2
    const val INITIALS_FROM_EACH_WORD: Int = 1

    // Indian grouping: the last three digits, then pairs
    const val INDIAN_FIRST_GROUP_DIGITS: Int = 3
    const val INDIAN_OTHER_GROUP_DIGITS: Int = 2

    // a small spend at a payee seen once is noise; auto-tagging it keeps it from ever being asked about
    const val DAILY_SPEND_MAX_PAISE: Long = 30000
    const val PAYEE_SEEN_ONCE: Int = 1

    const val DIRECTION_DEBIT: String = "DEBIT"
    const val DIRECTION_CREDIT: String = "CREDIT"

    // who read the row: a template, or the model standing in for one
    const val SOURCE_REGEX: String = "REGEX"
    const val SOURCE_LLM: String = "LLM"

    // stands in for a message nothing could read, so it is visible instead of deleted
    const val STUB_PAYEE: String = "Could not process"

    const val ACCOUNT_TAIL_LENGTH: Int = 4

    // what a finished message left behind, so a re-delivered sms is recognised and skipped
    const val PROCESSED_SAVED: String = "SAVED"
    const val PROCESSED_IGNORED: String = "IGNORED"
    const val PROCESSED_SUPERSEDED: String = "SUPERSEDED"
    const val PROCESSED_GAVE_UP: String = "GAVE_UP"

    const val CURRENCY_SYMBOL: String = "₹"
    const val PAISE_PER_RUPEE: Int = 100
    const val MONEY_DECIMAL_PLACES: Int = 2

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

    // a long bank reference reads in groups of four: 6342 1187 8921
    const val REFERENCE_GROUP_DIGITS: Int = 4

    // the edit screen's date and time fields, typed as text; english so "Dec" and "PM" parse on any phone
    const val EDIT_DATE_PATTERN: String = "d MMM uuuu"
    const val EDIT_TIME_PATTERN: String = "h:mm a"

    // how far back the balance scan reads the inbox each time the balances screen opens: a year and a bit
    const val BALANCE_SCAN_DAYS: Int = 400

    // a bank balance this much older than the 1st is too stale to stand in for "start of month"
    const val BALANCE_START_MAX_AGE_MS: Long = 3L * 24 * 60 * 60 * 1000

    // the launch-time inbox catch-up runs as expedited work; API 29/30 shows this quiet notification while it runs
    const val CATCH_UP_CHANNEL_ID: String = "inbox-catch-up"
    const val CATCH_UP_CHANNEL_NAME: String = "Reading SMS inbox"
    const val CATCH_UP_NOTIFICATION_ID: Int = 1502
    const val CATCH_UP_NOTIFICATION_TITLE: String = "Reading your bank SMS"

    // the theme stored in prefs; the first launch takes the phone's theme, then the Settings switch decides
    const val THEME_LIGHT: String = "LIGHT"
    const val THEME_DARK: String = "DARK"
    // how long the theme switch's knob takes to slide across
    const val THEME_TOGGLE_ANIM_MILLIS: Int = 220

    // the settings screen: a profile name is cut to this; a saved key shows only its last few characters
    const val PROFILE_NAME_MAX_CHARS: Int = 30
    const val PROFILE_FALLBACK_NAME: String = "You"
    const val API_KEY_VISIBLE_TAIL: Int = 4
    const val API_KEY_MASK: String = "••••"

    const val DATABASE_NAME: String = "expense-tracker.db"
    const val DATABASE_VERSION: Int = 3
    const val PREFS_NAME: String = "expense-tracker-prefs"
}
