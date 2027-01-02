package com.thinkoff.tensorfold;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;
import static org.junit.Assert.*;

public class RegistryContractTest {
    @Test public void restoreUsesExplicitIntentBeforeLegacySystemText() throws Exception {
        JSONObject first = new JSONObject().put("role", "system").put("content", "## Demand-loaded tool registry");
        JSONObject saved = new JSONObject().put("history", new JSONArray().put(first));
        assertTrue(McpToolChain.usesRegistry(saved));
        assertFalse(McpToolChain.usesRegistry(saved.put("mcp_registry", false)));
        assertTrue(McpToolChain.usesRegistry(new JSONObject().put("mcp_registry", true)));
    }

    @Test public void filtersNormalizeButKeepDistinctSearches() throws Exception {
        JSONObject a = new JSONObject().put("examples", true).put("name", "*RUN*");
        JSONObject b = new JSONObject().put("name", "*run*").put("examples", "true");
        assertEquals(McpToolChain.discoveryKey("search_tools", a), McpToolChain.discoveryKey("search_tools", b));
        b.put("description", "shell");
        assertNotEquals(McpToolChain.discoveryKey("search_tools", a), McpToolChain.discoveryKey("search_tools", b));
    }

    @Test public void oldUnknownToolWarningsRecoverTheRequestByMessageId() throws Exception {
        JSONArray h = new JSONArray().put(new JSONObject().put("role","assistant").put("id","a")
                .put("content","<function=localfrontier__search_tools>"))
                .put(new JSONObject().put("role","tool").put("content","Not done: there is no tool search_tools"));
        JSONArray bubbles = new JSONArray().put(new JSONObject().put("role","assistant").put("message_id","a"));
        ChatDetails detail = ChatDetails.restore(h, bubbles).get(0);
        assertEquals("unresolved", detail.state);
        assertTrue(detail.display(true).contains("localfrontier__search_tools"));
    }

    @Test public void executionAndDisplayLimitsAreIndependent() throws Exception {
        assertFalse(ToolOutcome.remote("Tool error: quoted text", "", false, false).failed);
        assertTrue(ToolOutcome.remote("failed", "", true, false).failed);
        assertTrue(ToolOutcome.remote("message", new JSONObject().put("ok",false).toString(), false, false).failed);
        assertEquals("truncated", ToolOutcome.state(null, ToolResult.transport(new String(new char[100001])), false));
    }
}
