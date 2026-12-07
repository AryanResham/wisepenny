package com.aryan.expensetracker.pipeline.extraction

import com.aryan.expensetracker.core.config.AppConfig
import java.io.File
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

// the real bank corpus: gitignored personal data, read here only as a regression fixture
@Serializable
data class SampleMessage(val date: Long, val addr: String, val body: String)

private val json = Json { ignoreUnknownKeys = true }

private val TEMPLATE_PATHS = listOf(
    "src/main/assets/${AppConfig.TEMPLATES_ASSET}",
    "app/src/main/assets/${AppConfig.TEMPLATES_ASSET}",
)

// the shipped asset is the single source of truth, so a test can never pass against a stale copy
fun realTemplates(): List<MessageTemplate> {
    val file = TEMPLATE_PATHS.map { File(it) }.firstOrNull { it.exists() }
        ?: error("templates.json not found from ${File(".").absolutePath}")
    return loadTemplates(file.readText(), json)
}

// the balanceTemplates half of the same shipped asset
fun realBalanceTemplates(): List<BalanceTemplate> {
    val file = TEMPLATE_PATHS.map { File(it) }.firstOrNull { it.exists() }
        ?: error("templates.json not found from ${File(".").absolutePath}")
    return loadBalanceTemplates(file.readText(), json)
}

// null when the corpus is absent, so a checkout without the fixture still runs the inline tests
fun loadSampleCorpus(): List<SampleMessage>? {
    val stream = SampleMessage::class.java.getResourceAsStream("/samples.json") ?: return null
    return stream.bufferedReader().use { json.decodeFromString<List<SampleMessage>>(it.readText()) }
}

// synthetic Union Bank of India messages in the masked shapes; every name, amount and number is invented
const val U_MOB = "A/c *4821 Debited for Rs:250.00 on 05-12-2026 14:32:10 by Mob Bk ref no 634211878921 " +
    "Avl Bal Rs:10450.50 -Union Bank of India"
const val U_FVG = "Union Bank of India A/c *4821 Debited Rs:1200.00 on 05-12-2026 09:15:42 by Mob Bk ref no " +
    "634211878922, Fvg:    RAVI KUMA Avl Bal Rs:9250.50. Not you?Call 18000000000/SMS BLOCK 4821 to 9000000000"
const val U_CREDIT = "A/c *4821 Credited for Rs:600.00 on 05-12-2026 18:02:11 by Mob Bk ref no 634211878923 " +
    "Avl Bal Rs:9850.50.Never Share OTP/PIN/CVV-Union Bank of India"
const val U_NOREF = "A/c *4821 Credited for Rs:1.00 on 05-12-2026 08:00:00 by Mob Bk ref no  " +
    "Avl Bal Rs:9851.50.Never Share OTP/PIN/CVV-Union Bank of India"
const val U_SHORT = "Union Bank of India A/c*4821 Dr Rs86.00 on 05-12-26 19:40 by MB 634211878924 Fv.CHAI POI, " +
    "Bal Rs9764.50 Not U?Call 18000000000/SMS BLOCK 4821 to 9000000000"
const val U_CARD = "Union Bank of India  A/c *4821 Debited Rs:499.00 on 05-12-2026 20:11:05 by Debit Card Swipe " +
    "Avl Bal Rs:9265.50. Not you?Call 18000000000/SMS BLOCK 4821 to 9000000000"
const val U_TO = "Union Bank of India A/c *4821 Debited Rs:15000.00 on 05-12-2026 11:00:00 to ASHA VERMA by IMPS " +
    "ref no 634211878925 Avl Bal Rs:4265.50. Not you?Call 18000000000/SMS BLOCK 4821 to 9000000000"
const val U_NEFT = "Your SB A/c *4821 Credited for Rs.25000.00 on 05-12-2026 10:30:00 by NEFT/ ACME LABS PVT " +
    "UTR: N123456789012345 Avl Bal Rs.29265.50 -Union Bank of India"
const val U_ATM = "Your SB A/c *4821 Debited for Rs.2000.00 on 05-12-2026 12:00:00 by ATM " +
    "Avl Bal Rs.2265.50 -Union Bank of India"
const val U_AUTO = "Dear Ravi, Your account has  been successfully debited with Rs.119.00 on 05/12/2026 " +
    "towards SPOTIFY IN UPI AutoPay-Union Bank of India"
const val U_OTP = "482113 is OTP to complete the transaction of Rs.5000.00 to myaccount Ref Id 4C2D11. " +
    "PLS DO NOT SHARE WITH ANYONE. - Union Bank of India"
const val U_FAILED = "Your transaction request to a/c no. XXXXXXXXXXX4821 for amount Rs. 450.00 has failed due to " +
    "REMITTER Bank CBS Unavailable (UPI Ref no 634211878926). -Union Bank of India"
