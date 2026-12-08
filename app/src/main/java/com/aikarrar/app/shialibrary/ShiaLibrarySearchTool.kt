package com.aikarrar.app.shialibrary

import com.aikarrar.app.tools.Tool
import com.aikarrar.app.tools.ToolContext
import com.aikarrar.app.tools.ToolResult
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

class ShiaLibrarySearchTool : Tool {
    override val name = "shia_library_search"
    override val description = "Search the local Shia Library index (scraped from shiabooks.net) by title keyword."
    override val parametersSchema: JsonObject = buildJsonObject {
        put("type", "object")
        putJsonObject("properties") {
            putJsonObject("query") { put("type", "string"); put("description", "keyword") }
        }
        putJsonArray("required") { add("query") }
    }
    override val isReadOnly = true

    override suspend fun execute(args: JsonObject, ctx: ToolContext): ToolResult {
        val q = args["query"]?.toString()?.trim('"') ?: ""
        val idx = ctx.workspace.root.resolve("shia_index.json")
        val text = if (idx.exists()) idx.readText() else "[]"
        val matches = text.split("\"title\":\"").drop(1).map { it.substringBefore("\"") }.filter { it.contains(q, ignoreCase = true) }
        return ToolResult(true, matches.take(20).joinToString("\n") { "- $it" }.ifEmpty { "no matches" })
    }
}
