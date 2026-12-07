package com.aryan.expensetracker.core

import android.content.Context
import android.net.ConnectivityManager
import android.util.Log
import androidx.room.Room
import androidx.room.withTransaction
import com.aryan.expensetracker.BuildConfig
import com.aryan.expensetracker.core.config.AppConfig
import com.aryan.expensetracker.core.db.AppDatabase
import com.aryan.expensetracker.core.db.MIGRATION_2_3
import com.aryan.expensetracker.core.llm.AgentTools
import com.aryan.expensetracker.core.llm.GeminiAgent
import com.aryan.expensetracker.core.llm.ApiKeySource
import com.aryan.expensetracker.core.llm.GeminiClient
import com.aryan.expensetracker.core.llm.LlmClient
import com.aryan.expensetracker.core.location.LocationProvider
import com.aryan.expensetracker.core.net.AndroidNetworkChecker
import com.aryan.expensetracker.core.net.NetworkChecker
import com.aryan.expensetracker.core.prefs.AppPrefs
import com.aryan.expensetracker.core.prefs.ThemeSetting
import com.aryan.expensetracker.core.prefs.isPhoneInDarkMode
import com.aryan.expensetracker.feature.balances.BalanceReminder
import com.aryan.expensetracker.feature.balances.BalanceSnapshotDao
import com.aryan.expensetracker.feature.balances.MonthBalanceDao
import com.aryan.expensetracker.feature.balances.WorkManagerBalanceReminder
import com.aryan.expensetracker.feature.chat.ChatDao
import com.aryan.expensetracker.feature.chat.NoteParser
import com.aryan.expensetracker.feature.chat.NoteWriter
import com.aryan.expensetracker.feature.chat.QuickLogger
import com.aryan.expensetracker.feature.chat.ReplyApplier
import com.aryan.expensetracker.feature.chat.ReplyParser
import com.aryan.expensetracker.feature.recurring.RecurringChargeDao
import com.aryan.expensetracker.feature.settings.DataReset
import com.aryan.expensetracker.feature.tags.TagSummaryDao
import com.aryan.expensetracker.feature.transactions.CaptureMark
import com.aryan.expensetracker.feature.transactions.LogLink
import com.aryan.expensetracker.feature.transactions.TransactionDao
import com.aryan.expensetracker.pipeline.DatabaseWriter
import com.aryan.expensetracker.pipeline.SnapshotBalanceRecorder
import com.aryan.expensetracker.pipeline.MessagePipeline
import com.aryan.expensetracker.pipeline.capture.BalanceScan
import com.aryan.expensetracker.pipeline.capture.BankMessageFilter
import com.aryan.expensetracker.pipeline.capture.BankTracking
import com.aryan.expensetracker.pipeline.capture.InboxBankCounter
import com.aryan.expensetracker.pipeline.capture.InboxCatchUpScheduler
import com.aryan.expensetracker.pipeline.capture.InboxRestart
import com.aryan.expensetracker.pipeline.capture.InboxBalanceScan
import com.aryan.expensetracker.pipeline.capture.InboxReader
import com.aryan.expensetracker.pipeline.capture.InboxTimeFix
import com.aryan.expensetracker.pipeline.capture.MessageCapture
import com.aryan.expensetracker.pipeline.capture.PendingMessageDao
import com.aryan.expensetracker.pipeline.capture.ProcessedMessageDao
import com.aryan.expensetracker.pipeline.extraction.BalanceReader
import com.aryan.expensetracker.pipeline.extraction.FallbackCounter
import com.aryan.expensetracker.pipeline.extraction.LlmFallbackExtractor
import com.aryan.expensetracker.pipeline.extraction.MessageTemplate
import com.aryan.expensetracker.pipeline.extraction.NonTransactionFilter
import com.aryan.expensetracker.pipeline.extraction.NoticeExtractor
import com.aryan.expensetracker.pipeline.extraction.NoticeTemplate
import com.aryan.expensetracker.pipeline.extraction.RegexExtractor
import com.aryan.expensetracker.pipeline.extraction.loadBalanceTemplates
import com.aryan.expensetracker.pipeline.extraction.loadNoticeTemplates
import com.aryan.expensetracker.pipeline.extraction.loadTemplates
import com.aryan.expensetracker.pipeline.recurring.BankInboxSource
import com.aryan.expensetracker.pipeline.recurring.ChargeRecorder
import com.aryan.expensetracker.pipeline.recurring.NoticeRescanFlag
import com.aryan.expensetracker.pipeline.recurring.NoticeRescanner
import com.aryan.expensetracker.pipeline.tagging.AutoTagger
import com.aryan.expensetracker.pipeline.tagging.PayeeNormalizer
import com.aryan.expensetracker.pipeline.tagging.PayeeRuleDao
import java.util.concurrent.TimeUnit
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient

private const val TAG = "AppContainer"

class AppContainer(context: Context) {

    val json: Json = Json { ignoreUnknownKeys = true }

    // a schema change migrates in place; there is no destructive fallback, so tags can never be wiped
    val database: AppDatabase = Room.databaseBuilder(
        context, AppDatabase::class.java, AppConfig.DATABASE_NAME
    ).addMigrations(MIGRATION_2_3).build()

    val transactionDao: TransactionDao = database.transactionDao()
    val payeeRuleDao: PayeeRuleDao = database.payeeRuleDao()
    val pendingMessageDao: PendingMessageDao = database.pendingMessageDao()
    val processedMessageDao: ProcessedMessageDao = database.processedMessageDao()
    val tagSummaryDao: TagSummaryDao = database.tagSummaryDao()
    val recurringChargeDao: RecurringChargeDao = database.recurringChargeDao()
    val balanceSnapshotDao: BalanceSnapshotDao = database.balanceSnapshotDao()
    val monthBalanceDao: MonthBalanceDao = database.monthBalanceDao()

    val httpClient: OkHttpClient = OkHttpClient.Builder()
        .callTimeout(AppConfig.GEMINI_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        .readTimeout(AppConfig.GEMINI_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        .build()

    val networkChecker: NetworkChecker = AndroidNetworkChecker(
        context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
    )

    val appPrefs: AppPrefs = AppPrefs(context)

    val themeSetting: ThemeSetting = ThemeSetting(appPrefs, isPhoneInDarkMode(context))

    val balanceReminder: BalanceReminder = WorkManagerBalanceReminder(context.applicationContext, appPrefs)

    val captureMark: CaptureMark = CaptureMark { appPrefs.getLastSeenSmsAt() }

    // "Tag them" on the tag summary hands its month to the Log through this
    val logLink: LogLink = LogLink()

    // read per message, so the Settings switches apply to the very next sms
    val bankMessageFilter: BankMessageFilter =
        BankMessageFilter { BankTracking(appPrefs.isSmsCaptureOn(), appPrefs.getDisabledBankIds()) }
    val bankCounter: InboxBankCounter = InboxBankCounter(context.applicationContext)

    // re-read from the start: backfill not done + REPLACE, so a running catch-up cannot swallow the request
    val inboxRestart: InboxRestart = InboxRestart {
        appPrefs.setBackfillDone(false)
        InboxCatchUpScheduler.enqueueFresh(context.applicationContext)
    }
    val dataReset: DataReset = DataReset(context.applicationContext, database, appPrefs, balanceReminder)

    val locationProvider: LocationProvider = LocationProvider(context.applicationContext)

    val messageCapture: MessageCapture = MessageCapture(
        pendingMessageDao,
        processedMessageDao,
        bankMessageFilter,
        locationProvider,
        appPrefs,
    )

    val inboxReader: InboxReader = InboxReader(context.applicationContext, messageCapture, appPrefs)

    // one-time repair of old sms rows saved at midnight; the inbox holds their real arrival time
    val inboxTimeFix: InboxTimeFix = InboxTimeFix(context.applicationContext, transactionDao, appPrefs)

    // a key saved in Settings wins over the build's; read at call time, so a new key needs no restart
    private val apiKeySource: ApiKeySource =
        ApiKeySource { appPrefs.getGeminiApiKey().ifBlank { BuildConfig.GEMINI_API_KEY } }
    val llmClient: LlmClient = GeminiClient(httpClient, appPrefs, apiKeySource, json)

    private val templatesText: String = readTemplatesAsset(context)
    private val templates: List<MessageTemplate> = loadTemplates(templatesText, json)
    private val noticeTemplates: List<NoticeTemplate> = loadNoticeTemplates(templatesText, json)

    val nonTransactionFilter: NonTransactionFilter = NonTransactionFilter()
    val regexExtractor: RegexExtractor = RegexExtractor(templates)
    val balanceReader: BalanceReader = BalanceReader(loadBalanceTemplates(templatesText, json))

    // the balances screen re-reads past sms for balances itself; the queue never sees them again
    val balanceScan: BalanceScan = InboxBalanceScan(
        context.applicationContext, balanceReader, balanceSnapshotDao, bankMessageFilter,
    )
    val llmFallbackExtractor: LlmFallbackExtractor = LlmFallbackExtractor(
        llmClient,
        json,
        FallbackCounter { appPrefs.incrementLlmFallbackCount() },
    )

    val payeeNormalizer: PayeeNormalizer = PayeeNormalizer()
    val autoTagger: AutoTagger = AutoTagger(payeeRuleDao, transactionDao)

    // advance notices feed the recurring list; the same recorder serves the live pipeline and the rescan
    val chargeRecorder: ChargeRecorder = ChargeRecorder(NoticeExtractor(noticeTemplates), payeeNormalizer, recurringChargeDao)

    // the one-off rescan reads the inbox itself; done is remembered per notice-template version
    val noticeRescanner: NoticeRescanner =
        NoticeRescanner(BankInboxSource(context.applicationContext, bankMessageFilter), chargeRecorder)
    val noticeRescanFlag: NoticeRescanFlag = object : NoticeRescanFlag {
        override fun isDone(): Boolean = appPrefs.getNoticeRescanVersion() >= AppConfig.NOTICE_RESCAN_VERSION
        override fun markDone() = appPrefs.setNoticeRescanVersion(AppConfig.NOTICE_RESCAN_VERSION)
    }

    val databaseWriter: DatabaseWriter = DatabaseWriter { block -> database.withTransaction(block) }

    // chat quick log: notes are parsed by one model call, matched and written by plain code
    val chatDao: ChatDao = database.chatDao()
    val noteParser: NoteParser = NoteParser(llmClient)
    val noteWriter: NoteWriter = NoteWriter(transactionDao)
    val quickLogger: QuickLogger = QuickLogger(chatDao, noteWriter, databaseWriter, json)
    val replyParser: ReplyParser = ReplyParser(llmClient)
    val replyApplier: ReplyApplier = ReplyApplier(chatDao, noteWriter, databaseWriter, json)

    // chat: the agent drives the tool loop, AgentTools runs the queries and the confirmed write
    val agentTools: AgentTools = AgentTools(transactionDao, payeeRuleDao, json)
    val geminiAgent: GeminiAgent = GeminiAgent(llmClient, json)
    fun hasGeminiKey(): Boolean = apiKeySource.currentKey().isNotBlank()

    val messagePipeline: MessagePipeline = MessagePipeline(
        transactionDao,
        processedMessageDao,
        networkChecker,
        nonTransactionFilter,
        regexExtractor,
        llmFallbackExtractor,
        payeeNormalizer,
        autoTagger,
        databaseWriter,
        chargeRecorder,
        SnapshotBalanceRecorder(balanceReader, balanceSnapshotDao),
    )
}

// a missing or unreadable asset degrades to no templates, which only means the model does more work
private fun readTemplatesAsset(context: Context): String {
    return try {
        context.assets.open(AppConfig.TEMPLATES_ASSET).bufferedReader().use { it.readText() }
    } catch (error: Exception) {
        Log.e(TAG, "templates asset unreadable: ${error.javaClass.simpleName}")
        ""
    }
}
