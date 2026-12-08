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

    // one parsed note item; the LOG call and an ADD edit of a reply share it
    private val NOTE_ITEM: String = """
          {
            "type": "object",
            "properties": {
              "amount":      { "type": "string" },
              "description": { "type": "string" },
              "category":    { "type": "string", "enum": [$TAG_ENUM], "nullable": true },
              "method_hint": { "type": "string", "enum": ["cash"], "nullable": true },
              "approx":      { "type": "boolean" },
              "your_share":  { "type": "string", "nullable": true },
              "direction":   { "type": "string", "enum": ["debit", "credit"] },
              "date":        { "type": "string", "nullable": true },
              "date_to":     { "type": "string", "nullable": true }
            },
            "required": ["amount", "description", "direction"]
          }
    """

    private val NULLABLE_NOTE_ITEM: String =
        NOTE_ITEM.replaceFirst("\"type\": \"object\",", "\"type\": \"object\", \"nullable\": true,")

    // the LOG call: a date for the note and its items; strings for amounts so money never becomes a float
    val QUICK_LOG: String = """
    {
      "type": "object",
      "properties": {
        "date":  { "type": "string", "nullable": true },
        "date_to": { "type": "string", "nullable": true },
        "items": {
          "type": "array",
          "items": $NOTE_ITEM
        }
      },
      "required": ["items"]
    }
    """

    // a reply to a note: edits by item index, or one question; strings for money, HH:mm for a time
    val REPLY_EDITS: String = """
    {
      "type": "object",
      "properties": {
        "ask_user": { "type": "string", "nullable": true },
        "edits": {
          "type": "array",
          "items": {
            "type": "object",
            "properties": {
              "action": { "type": "string", "enum": ["MOVE", "MOVE_ANY", "SET_AMOUNT", "REMOVE", "ADD", "SET_SHARE", "SET_DESCRIPTION"] },
              "index":  { "type": "integer", "nullable": true },
              "date":   { "type": "string", "nullable": true },
              "time":   { "type": "string", "nullable": true },
              "amount": { "type": "string", "nullable": true },
              "share":  { "type": "string", "nullable": true },
              "dates":  { "type": "array", "items": { "type": "string" }, "nullable": true },
              "description": { "type": "string", "nullable": true },
              "item":   $NULLABLE_NOTE_ITEM
            },
            "required": ["action"]
          }
        }
      },
      "required": ["edits"]
    }
    """
}
