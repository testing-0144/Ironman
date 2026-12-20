package com.example

import com.example.ai.McpRegistryClient
import com.example.ai.McpServerConfig
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class McpRegistryClientTest {

    @Test
    fun normalizeEndpoint_handlesSchemesAndInvalidInputs() {
        assertEquals("https://api.example.com/mcp", McpRegistryClient.normalizeEndpoint("api.example.com/mcp"))
        assertEquals("http://localhost:8080/mcp", McpRegistryClient.normalizeEndpoint("http://localhost:8080/mcp"))
        assertNull(McpRegistryClient.normalizeEndpoint("   "))
        assertNull(McpRegistryClient.normalizeEndpoint("bad host name/mcp"))
    }

    @Test
    fun jsonRpcPayloads_areValidAndParseToolsList() {
        val listPayload = JSONObject(McpRegistryClient.buildListToolsPayload(id = 7))
        assertEquals("2.0", listPayload.getString("jsonrpc"))
        assertEquals(7, listPayload.getInt("id"))
        assertEquals("tools/list", listPayload.getString("method"))

        val callPayload = JSONObject(
            McpRegistryClient.buildCallToolPayload("search_docs", """{"query":"room db"}""", id = 9)
        )
        assertEquals("tools/call", callPayload.getString("method"))
        assertEquals("search_docs", callPayload.getJSONObject("params").getString("name"))
        assertEquals("room db", callPayload.getJSONObject("params").getJSONObject("arguments").getString("query"))

        val server = McpServerConfig(id = "srv1", name = "Docs MCP", endpointUrl = "https://example.com/mcp")
        val rawResponse = """
            {
              "jsonrpc": "2.0",
              "id": 7,
              "result": {
                "tools": [
                  {
                    "name": "search_docs",
                    "description": "Search indexed engineering docs",
                    "inputSchema": {"type": "object"}
                  },
                  {
                    "name": "get_status",
                    "description": "Return server health"
                  }
                ]
              }
            }
        """.trimIndent()
        val parsed = McpRegistryClient.parseToolsListResponse(server, rawResponse)
        assertEquals(2, parsed.size)
        assertEquals("search_docs", parsed[0].name)
        assertEquals("Docs MCP", parsed[0].serverName)
        assertNotNull(parsed[1].description)
        assertTrue(McpRegistryClient.parseToolsListResponse(server, "not json").isEmpty())
    }
}
