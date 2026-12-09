package com.aikarrar.app.shialibrary

import com.aikarrar.app.tools.Tool
import com.aikarrar.app.tools.ToolContext
import com.aikarrar.app.tools.ToolResult
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

class ShiaLibrarySearchTool : Tool {
    override val name = "shia_library_search"
    override val description = "Search the local Shia Library index (scraped from shiabooks.net) by title keyword. (stub)"
    override val parametersSchema: JsonObject = buildJsonObject {
        put("type", "object")
    }
    override val isReadOnly = true

    override suspend fun execute(args: JsonObject, ctx: ToolContext): ToolResult {
        return ToolResult(true, "Shia Library search: not yet wired to storage (stub).")
    }
}
EOF
echo done
