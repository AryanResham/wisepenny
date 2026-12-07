package com.aryan.expensetracker.pipeline.extraction

import com.aryan.expensetracker.core.config.AppConfig
import com.aryan.expensetracker.pipeline.capture.BankMessageFilter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZonedDateTime

private const val MINIMUM_COVERAGE_PERCENT = 90.0

private const val A_SENT_MESSAGE =
    "Sent Rs.287.00 From HDFC Bank A/C *0904 To Amazon India On 12/05/25 Ref 131464924973"
private const val AN_OTP_MESSAGE =
    "123456 is your OTP for login. Do not share it with anyone."
private const val A_DECLINED_MESSAGE =
    "Your card transaction of Rs.500 was DECLINED due to insufficient funds."
private const val A_PROMOTIONAL_MESSAGE =
    "Dear Customer, you can apply now for a pre-approved loan. Check your balance online."

class RegexExtractorTest {

    private val extractor = RegexExtractor(realTemplates())
    private val bankMessageFilter = BankMessageFilter()
    private val nonTransactionFilter = NonTransactionFilter()

    @Test
    fun loadsEveryShippedTemplate() {
        assertEquals(20, realTemplates().size)
    }

    @Test
    fun readsAmountDirectionPayeeAndReferenceFromASentMessage() {
        val draft = extractor.extract(A_SENT_MESSAGE, 0L)

        assertNotNull(draft)
        assertEquals(28700L, draft?.amountPaise)
        assertEquals(AppConfig.DIRECTION_DEBIT, draft?.direction)
        assertEquals("Amazon India", draft?.payeeRaw)
        assertEquals("131464924973", draft?.referenceNumber)
        assertEquals("0904", draft?.accountTail)
        assertEquals("upi_sent", draft?.templateId)
        assertEquals(AppConfig.SOURCE_REGEX, draft?.source)
    }

    // arrival 2025-05-12 14:30 IST: the same bank day keeps that time, another day is midnight
    @Test
    fun keepsArrivalTimeOnlyWhenTheBankDateIsTheArrivalDay() {
        val zone = ZoneId.of(AppConfig.BANK_TIME_ZONE)
        val arrival = ZonedDateTime.of(2025, 5, 12, 14, 30, 0, 0, zone).toInstant().toEpochMilli()
        val earlierDayStart = ZonedDateTime.of(2025, 5, 11, 0, 0, 0, 0, zone).toInstant().toEpochMilli()

        val sameDay = extractor.extract(A_SENT_MESSAGE, arrival)
        val otherDay = extractor.extract(A_SENT_MESSAGE.replace("12/05/25", "11/05/25"), arrival)

        assertEquals(arrival, sameDay?.occurredAt)
        assertEquals(earlierDayStart, otherDay?.occurredAt)
    }

    // arrival 2025-12-28 14:30 IST: a future year typo or a stale date falls back to arrival, a recent one is kept
    @Test
    fun trustsTheBankDateOnlyWithinTheLagWindowBeforeArrival() {
        val zone = ZoneId.of(AppConfig.BANK_TIME_ZONE)
        val arrival = ZonedDateTime.of(2025, 12, 28, 14, 30, 0, 0, zone).toInstant().toEpochMilli()
        val threeDaysBeforeStart = ZonedDateTime.of(2025, 12, 25, 0, 0, 0, 0, zone).toInstant().toEpochMilli()

        val futureTypo = extractor.extract(A_SENT_MESSAGE.replace("12/05/25", "28/12/26"), arrival)
        val threeDaysBefore = extractor.extract(A_SENT_MESSAGE.replace("12/05/25", "25/12/25"), arrival)
        val thirtyDaysBefore = extractor.extract(A_SENT_MESSAGE.replace("12/05/25", "28/11/25"), arrival)

        assertEquals(arrival, futureTypo?.occurredAt)
        assertEquals(threeDaysBeforeStart, threeDaysBefore?.occurredAt)
        assertEquals(arrival, thirtyDaysBefore?.occurredAt)
    }

    @Test
    fun treatsOtpDeclinedAndPromotionalMessagesAsNonTransactions() {
        for (body in listOf(AN_OTP_MESSAGE, A_DECLINED_MESSAGE, A_PROMOTIONAL_MESSAGE)) {
            assertTrue(nonTransactionFilter.isNonTransaction(body))
            assertNull(extractor.extract(body, 0L))
        }
    }

    @Test
    fun aMobileBankingDebitWithNoNameGetsTheGenericPayee() {
        val draft = extractor.extract(U_MOB, 0L)

        assertEquals(25_000L, draft?.amountPaise)
        assertEquals(AppConfig.DIRECTION_DEBIT, draft?.direction)
        assertEquals("Mobile banking", draft?.payeeRaw)
        assertEquals(false, draft?.isPayeeNamed)
        assertEquals("634211878921", draft?.referenceNumber)
        assertEquals("4821", draft?.accountTail)
        assertEquals("union_mob_debit", draft?.templateId)
    }

    @Test
    fun aMobileBankingDebitWithAFvgNameKeepsThatName() {
        val draft = extractor.extract(U_FVG, 0L)

        assertEquals("RAVI KUMA", draft?.payeeRaw)
        assertEquals(true, draft?.isPayeeNamed)
        assertEquals("union_mob_debit", draft?.templateId)
    }

    // the OTP footer on a credit must not stop the template, and an empty ref is no ref
    @Test
    fun readsMobileBankingCreditsWithOrWithoutAReference() {
        val credit = extractor.extract(U_CREDIT, 0L)
        val noReference = extractor.extract(U_NOREF, 0L)

        assertFalse(nonTransactionFilter.isNonTransaction(U_CREDIT))
        assertEquals(AppConfig.DIRECTION_CREDIT, credit?.direction)
        assertEquals("union_mob_credit", credit?.templateId)
        assertEquals("union_mob_credit", noReference?.templateId)
        assertNull(noReference?.referenceNumber)
    }

    // arrival 2026-12-05 19:40:30 IST: the two-digit-year date and its HH:mm time are both read
    @Test
    fun readsTheShortMbDebitWithItsTimeOfDay() {
        val arrival = istMillis("2026-12-05T19:40:30")
        val draft = extractor.extract(U_SHORT, arrival)

        assertEquals(8_600L, draft?.amountPaise)
        assertEquals("CHAI POI", draft?.payeeRaw)
        assertEquals("union_mb_debit", draft?.templateId)
        assertEquals(istMillis("2026-12-05T19:40:00"), draft?.occurredAt)
    }

    @Test
    fun readsCardSwipeTransferNeftAndAtmShapes() {
        val card = extractor.extract(U_CARD, 0L)
        val transfer = extractor.extract(U_TO, 0L)
        val neft = extractor.extract(U_NEFT, 0L)
        val atm = extractor.extract(U_ATM, 0L)

        assertEquals("Card swipe", card?.payeeRaw)
        assertEquals("union_card_swipe", card?.templateId)
        assertEquals("ASHA VERMA", transfer?.payeeRaw)
        assertEquals("union_transfer_to", transfer?.templateId)
        assertEquals("ACME LABS PVT", neft?.payeeRaw)
        assertEquals("N123456789012345", neft?.referenceNumber)
        assertEquals("ATM", atm?.payeeRaw)
        assertEquals(true, atm?.isPayeeNamed)
    }

    // the autopay text has a date and no time, so the day-only rule applies: the day before arrival is its midnight
    @Test
    fun readsAnAutoPayDebitByTheDayOnlyRule() {
        val draft = extractor.extract(U_AUTO, istMillis("2026-12-06T09:00:00"))

        assertEquals(11_900L, draft?.amountPaise)
        assertEquals("SPOTIFY IN", draft?.payeeRaw)
        assertEquals("union_autopay", draft?.templateId)
        assertEquals(istMillis("2026-12-05T00:00:00"), draft?.occurredAt)
    }

    // the bank's time is kept when sane; 2.5 h ahead of arrival or 15 days behind it is a typo
    @Test
    fun trustsTheBankTimeOfDayOnlyNearArrival() {
        val bankTime = istMillis("2026-12-05T14:32:10")

        val justAfter = extractor.extract(U_MOB, istMillis("2026-12-05T14:32:40"))
        val farBefore = istMillis("2026-12-05T12:00:00")
        val muchLater = istMillis("2026-12-20T14:32:40")

        assertEquals(bankTime, justAfter?.occurredAt)
        assertEquals(farBefore, extractor.extract(U_MOB, farBefore)?.occurredAt)
        assertEquals(muchLater, extractor.extract(U_MOB, muchLater)?.occurredAt)
    }

    @Test
    fun clockSkewIsInclusiveToTheMillisecond() {
        val arrival = istMillis("2026-12-05T14:00:00")

        val atTheLimit = arrival + AppConfig.BANK_CLOCK_SKEW_MS

        assertEquals(atTheLimit, chooseTimedOccurredAt(atTheLimit, arrival))
        assertEquals(arrival, chooseTimedOccurredAt(atTheLimit + 1, arrival))
    }

    @Test
    fun anHdfcMessageStillNamesItsPayee() {
        assertEquals(true, extractor.extract(A_SENT_MESSAGE, 0L)?.isPayeeNamed)
    }

    // the number this task exists for; the corpus is read but never printed
    @Test
    fun coversAtLeastNinetyPercentOfTheRealCorpus() {
        val corpus = loadSampleCorpus()
        if (corpus == null) {
            println("samples.json is absent, so corpus coverage was not measured")
            return
        }

        var considered = 0
        var extracted = 0
        for (message in corpus) {
            if (!bankMessageFilter.looksLikeBankMessage(message.addr, message.body)) continue
            if (nonTransactionFilter.isNonTransaction(message.body)) continue
            considered++
            if (extractor.extract(message.body, message.date) != null) extracted++
        }

        val coverage = 100.0 * extracted / considered
        println("regex coverage: $extracted of $considered messages = ${"%.2f".format(coverage)}%")
        assertTrue("coverage $coverage% is under $MINIMUM_COVERAGE_PERCENT%", coverage >= MINIMUM_COVERAGE_PERCENT)
    }
}

// "2026-12-05T14:32:10" read as bank time (IST)
private fun istMillis(localDateTime: String): Long =
    LocalDateTime.parse(localDateTime).atZone(ZoneId.of(AppConfig.BANK_TIME_ZONE)).toInstant().toEpochMilli()
