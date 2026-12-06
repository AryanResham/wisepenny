package com.aryan.expensetracker.feature.chat

import com.aryan.expensetracker.core.config.AppConfig
import com.aryan.expensetracker.core.result.AppResult
import java.time.LocalDate
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NoteParserTest {

    private val json = Json { ignoreUnknownKeys = true; coerceInputValues = true }

    private fun decoded(text: String): ParsedNote =
        (decodeParsedNote(text, json) as AppResult.Success).data

    @Test
    fun promptCarriesTodayAndEveryTag() {
        val prompt = buildNotePrompt(LocalDate.of(2026, 12, 5))
        assertTrue(prompt.contains("Today is Saturday, 2026-12-05."))
        assertTrue(prompt.contains(WEEKDAY_RULE))
        for (tag in AppConfig.TAGS) assertTrue(tag, prompt.contains(tag))
    }

    @Test
    fun decodesTheHandoffExample() {
        val note = decoded(
            """{"date":"2026-12-01","items":[
            {"amount":"86","description":"To Powai","category":"Travel","method_hint":null,"approx":false},
            {"amount":"160","description":"Paan","category":"Food","method_hint":null,"approx":false},
            {"amount":"150","description":"Ice cream","category":"Food","method_hint":"cash","approx":false},
            {"amount":"500","description":"Samaan: eggs, piping bag, vanilla","category":"Groceries","method_hint":null,"approx":true}
            ]}"""
        )
        assertEquals("2026-12-01", note.date)
        assertEquals(4, note.items.size)
        assertEquals("To Powai", note.items[0].description)
        assertEquals("cash", note.items[2].methodHint)
        assertTrue(note.items[3].approx)
        assertEquals("Groceries", note.items[3].category)
    }

    @Test
    fun decodesAnEmptyList() {
        assertTrue(decoded("""{"items":[]}""").items.isEmpty())
    }

    @Test
    fun decodesAnExplicitNullDateAndMissingKeys() {
        val note = decoded("""{"date":null,"items":[{"amount":"86","description":"x","direction":"debit"}]}""")
        assertNull(note.date)
        assertEquals("86", note.items[0].amount)
    }

    @Test
    fun anExplicitNullApproxBecomesFalse() {
        val note = decoded("""{"items":[{"amount":"86","description":"x","approx":null}]}""")
        assertFalse(note.items[0].approx)
    }

    @Test
    fun notJsonIsAFailure() {
        assertTrue(decodeParsedNote("not json", json) is AppResult.Failure)
    }
}
