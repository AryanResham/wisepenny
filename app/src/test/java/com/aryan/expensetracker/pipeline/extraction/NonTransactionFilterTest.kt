package com.aryan.expensetracker.pipeline.extraction

import java.util.Locale
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

private const val AN_HDFC_OTP = "123456 is your OTP for login"
private val UNION_MARKERS = listOf("has failed", "successfully revoked", "lien of", "will be credited")

class NonTransactionFilterTest {

    private val filter = NonTransactionFilter()

    // the "Never Share OTP/PIN/CVV" footer is stripped first, so a real credit is not mistaken for an OTP
    @Test
    fun unionCreditsWithTheSafetyFooterAreTransactions() {
        assertFalse(filter.isNonTransaction(U_CREDIT))
        assertFalse(filter.isNonTransaction(U_NOREF))
    }

    @Test
    fun aUnionOtpAndAFailedTransferAreNotTransactions() {
        assertTrue(filter.isNonTransaction(U_OTP))
        assertTrue(filter.isNonTransaction(U_FAILED))
    }

    @Test
    fun anHdfcOtpIsStillNotATransaction() {
        assertTrue(filter.isNonTransaction(AN_HDFC_OTP))
    }

    // the new markers must not throw away a real transaction; the corpus is read but never printed
    @Test
    fun noReadableCorpusTransactionCarriesAUnionMarker() {
        val corpus = loadSampleCorpus() ?: return
        val extractor = RegexExtractor(realTemplates())

        var hits = 0
        for (sample in corpus) {
            if (extractor.extract(sample.body, sample.date) == null) continue
            val lowercased = sample.body.lowercase(Locale.ROOT)
            for (marker in UNION_MARKERS) {
                if (lowercased.contains(marker)) hits++
            }
        }
        assertTrue("$hits readable transactions carry a new marker", hits == 0)
    }
}
