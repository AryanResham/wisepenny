package com.aryan.expensetracker.pipeline.extraction

import android.util.Log
import com.aryan.expensetracker.core.config.AppConfig
import com.aryan.expensetracker.core.money.parseAmountToPaise
import java.util.regex.Pattern
import java.util.regex.PatternSyntaxException
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

private const val TAG = "BalanceReader"
private const val GROUP_BALANCE = "balance"
private const val GROUP_ACCOUNT = "acct"

// what a balance sms said: the balance and, when the text names it, the account it belongs to
data class BalanceReading(val balancePaise: Long, val accountTail: String?)

data class BalanceTemplate(val id: String, val pattern: Pattern)

@Serializable
private data class BalanceTemplateJson(val id: String, val pattern: String)

// its own view of templates.json: only the balanceTemplates key, so the transaction templates never see these
@Serializable
private data class BalanceTemplateFileJson(val balanceTemplates: List<BalanceTemplateJson> = emptyList())

// compiles the balance templates once at startup; a bad file is an empty list and a bad pattern is skipped
fun loadBalanceTemplates(fileContents: String, json: Json): List<BalanceTemplate> {
    val parsed = try {
        json.decodeFromString<BalanceTemplateFileJson>(fileContents)
    } catch (error: Exception) {
        Log.e(TAG, "balance templates unreadable: ${error.javaClass.simpleName}")
        return emptyList()
    }

    val compiled = ArrayList<BalanceTemplate>()
    for (template in parsed.balanceTemplates) {
        try {
            compiled.add(BalanceTemplate(template.id, Pattern.compile(template.pattern)))
        } catch (error: PatternSyntaxException) {
            Log.e(TAG, "balance template ${template.id} has a bad pattern and was skipped")
        }
    }
    Log.i(TAG, "loaded ${compiled.size} of ${parsed.balanceTemplates.size} balance templates")
    return compiled
}

class BalanceReader(private val templates: List<BalanceTemplate>) {

    // first template that yields a sane amount wins; null when the text carries no balance we can read
    fun read(body: String): BalanceReading? {
        for (template in templates) {
            val matcher = template.pattern.matcher(body)
            if (!matcher.find()) continue
            val balancePaise = parseAmountToPaise(groupOrNull(matcher, GROUP_BALANCE) ?: continue) ?: continue
            if (balancePaise < 0) continue
            val accountTail = groupOrNull(matcher, GROUP_ACCOUNT)?.takeLast(AppConfig.ACCOUNT_TAIL_LENGTH)
            return BalanceReading(balancePaise, accountTail)
        }
        return null
    }
}
