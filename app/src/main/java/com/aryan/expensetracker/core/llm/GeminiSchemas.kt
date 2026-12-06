package com.aryan.expensetracker.core.llm

import com.aryan.expensetracker.core.config.AppConfig

// response schemas sent with every call so the model cannot answer in prose
object GeminiSchemas {

    private val TAG_ENUM: String = AppConfig.TAGS.joinToString(", ") { "\"$it\"" }

    const val EXTRACTION: String = """
    {
      "type": "object",
      "properties": {
        "isTransaction":   { "type": "boolean" },
        "amount":          { "type": "string", "nullable": true },
        "direction":       { "type": "string", "enum": ["DEBIT", "CREDIT"], "nullable": true },
        "merchant":        { "type": "string", "nullable": true },
        "referenceNumber": { "type": "string", "nullable": true },
        "accountTail":     { "type": "string", "nullable": true },
        "occurredOn":      { "type": "string", "nullable": true }
      },
      "required": ["isTransaction"]
    }
    """

    // the LOG call: a date for the note and its items; strings for amounts so money never becomes a float
    val QUICK_LOG: String = """
    {
      "type": "object",
      "properties": {
        "date":  { "type": "string", "nullable": true },
        "items": {
          "type": "array",
          "items": {
            "type": "object",
            "properties": {
              "amount":      { "type": "string" },
              "description": { "type": "string" },
              "category":    { "type": "string", "enum": [$TAG_ENUM], "nullable": true },
              "method_hint": { "type": "string", "enum": ["cash"], "nullable": true },
              "approx":      { "type": "boolean" },
              "your_share":  { "type": "string", "nullable": true },
              "direction":   { "type": "string", "enum": ["debit", "credit"] },
              "date":        { "type": "string", "nullable": true }
            },
            "required": ["amount", "description", "direction"]
          }
        }
      },
      "required": ["items"]
    }
    """
}
