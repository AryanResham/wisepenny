package com.aryan.expensetracker.pipeline.extraction

import android.util.Log
import com.aryan.expensetracker.core.config.AppConfig
import java.util.regex.Pattern
import java.util.regex.PatternSyntaxException
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

private const val TAG = "MessageTemplate"

// one compiled bank-message shape; fixedPayee is a real counterparty, genericPayee a placeholder never learned
data class MessageTemplate(
    val id: String,
    val direction: String,
    val fixedPayee: String?,
    val pattern: Pattern,
    val genericPayee: String? = null,
)

@Serializable
private data class TemplateJson(
    val id: String,
    val direction: String,
    val pattern: String,
    val fixedPayee: String? = null,
    val genericPayee: String? = null,
)

// one compiled advance-notice shape; datePattern finds the due date wherever the bank put it
data class NoticeTemplate(
    val id: String,
    val cadence: String,
    val pattern: Pattern,
    val datePattern: Pattern?,
)

@Serializable
private data class NoticeJson(
    val id: String,
    val pattern: String,
    val cadence: String = AppConfig.CADENCE_UNKNOWN,
    val datePattern: String? = null,
)

@Serializable
private data class TemplateFileJson(
    val templates: List<TemplateJson>,
    val notices: List<NoticeJson> = emptyList(),
)

// compiles the asset once at startup; a bad file is an empty list and a bad pattern is skipped
fun loadTemplates(fileContents: String, json: Json): List<MessageTemplate> {
    val parsed = try {
        json.decodeFromString<TemplateFileJson>(fileContents)
    } catch (error: Exception) {
        Log.e(TAG, "templates file unreadable: ${error.javaClass.simpleName}")
        return emptyList()
    }

    val compiled = ArrayList<MessageTemplate>()
    for (template in parsed.templates) {
        val pattern = compilePatternOrNull(template.id, template.pattern) ?: continue
        compiled.add(
            MessageTemplate(template.id, template.direction, template.fixedPayee, pattern, template.genericPayee),
        )
    }
    Log.i(TAG, "loaded ${compiled.size} of ${parsed.templates.size} templates")
    return compiled
}

// the notices half of the same asset; a bad file is an empty list and a bad pattern is skipped
fun loadNoticeTemplates(fileContents: String, json: Json): List<NoticeTemplate> {
    val parsed = try {
        json.decodeFromString<TemplateFileJson>(fileContents)
    } catch (error: Exception) {
        Log.e(TAG, "notice templates unreadable: ${error.javaClass.simpleName}")
        return emptyList()
    }

    val compiled = ArrayList<NoticeTemplate>()
    for (notice in parsed.notices) {
        val pattern = compilePatternOrNull(notice.id, notice.pattern) ?: continue
        val datePattern = notice.datePattern?.let { compilePatternOrNull(notice.id, it) }
        compiled.add(NoticeTemplate(notice.id, notice.cadence, pattern, datePattern))
    }
    Log.i(TAG, "loaded ${compiled.size} of ${parsed.notices.size} notice templates")
    return compiled
}

private fun compilePatternOrNull(id: String, text: String): Pattern? {
    return try {
        Pattern.compile(text)
    } catch (error: PatternSyntaxException) {
        Log.e(TAG, "template $id has a bad pattern and was skipped")
        null
    }
}
