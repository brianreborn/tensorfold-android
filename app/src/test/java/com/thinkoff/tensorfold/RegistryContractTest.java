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

    @Test public void repeatedDiscoveryUsesTheOrdinaryTurnBudget() throws Exception {
        for (String tool : new String[]{"list_tools", "search_tools"}) {
            McpSettings.Selected suite = McpSettingsTest.suite(McpConfig.BUILTIN_SPEC, tool);
            String frame = "<tool_call><function=" + tool + "></function></tool_call>";
            AgentTools.Parsed parsed = AgentTools.parse(frame);
            JSONArray history = new JSONArray();
            for (int i = 0; i < 3; i++) {
                assertEquals(java.util.List.of(frame), ConnectTools.localFrames(frame, parsed, suite, history, 3));
                McpToolChain.appendResult(history, "localfrontier__" + tool, new JSONObject(), "", "catalog " + i);
            }
            assertEquals(6, history.length());
            assertEquals("catalog 2", history.getJSONObject(5).getString("content"));
            assertNull(ConnectTools.localFrames(frame, parsed, suite, history, 3));
        }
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

    @Test public void completeWrapperDelimitsProseWithoutANewline() throws Exception {
        String frame = "<tool_call>\n<function=termux__run>\n<parameter=cmd>\npwd\n</parameter>\n"
                + "<parameter=confirmed>\ntrue\n</parameter>\n</function>\n</tool_call>";
        String schema = "{\"type\":\"object\",\"properties\":{\"cmd\":{\"type\":\"string\"},"
                + "\"confirmed\":{\"type\":\"boolean\"}},\"required\":[\"cmd\"]}";
        for (String lead : new String[]{"Let me start by checking:", "Checking now", "Checking now.\n"}) {
            String text = lead + frame;
            AgentTools.Parsed parsed = AgentTools.parse(text);
            assertEquals(1, parsed.calls.size());
            assertEquals(lead.trim(), parsed.text);
            JSONObject args = ConnectTools.localArguments(text, parsed.calls.get(0).name, schema);
            assertEquals(Boolean.TRUE, args.get("confirmed"));
            assertEquals("pwd", args.getString("cmd"));
        }
        for (String text : new String[]{"Example: " + frame, "For instance:\n" + frame,
                "Here is the syntax:" + frame, "> " + frame, "Do not execute:" + frame,
                "Sample:\n" + frame, "Example: " + frame + frame, "~~~\n" + frame + "\n~~~",
                "Use " + (char)96 + frame + (char)96, "Checking:" + frame + " more prose",
                "Checking:" + frame.replace("</tool_call>", "")})
            assertTrue(text, AgentTools.parse(text).calls.isEmpty());
        assertNull(ConnectTools.localArguments("Checking:" + frame.replace("true","oops"), "termux__run", schema));
    }

    @Test public void discoveryCompactionReportsFactsAndPreservesCombinedGlobs() throws Exception {
        JSONObject body = AgentRpcTest.request();
        body.getJSONArray("tools").getJSONObject(0).getJSONObject("function")
                .put("description", "Read the file " + "x".repeat(2000));
        AgentRpc rpc = new AgentRpc(body);
        JSONObject filters = new JSONObject().put("name","*EST-?|other").put("description","read*|find*");
        JSONObject compact = new JSONObject(rpc.runDiscovery("search_tools", filters, 2048));
        assertEquals("test-1", compact.getJSONArray("names").getString(0));
        assertEquals(1, compact.getInt("matched"));
        assertTrue(compact.getBoolean("schemas_omitted"));
        assertEquals("token_budget", compact.getString("reason"));
        assertFalse(compact.has("details"));
        JSONObject full = new JSONObject(rpc.runDiscovery("search_tools", filters, 49152));
        assertTrue(full.getJSONArray("tools").getJSONObject(0).has("input_schema"));
        assertFalse(full.has("schemas_omitted"));
        JSONObject none = new JSONObject(rpc.runDiscovery("search_tools", filters.put("description","write*"), 49152));
        assertEquals(0, none.getJSONArray("tools").length());
        assertFalse(none.has("hint"));
    }

    @Test public void anOmittedPayloadDoesNotClaimTheActionFailed() throws Exception {
        String result = ToolResult.forModel("x".repeat(2000), 512);
        JSONObject omitted = new JSONObject(result);
        assertTrue(omitted.getBoolean("content_omitted"));
        assertFalse(omitted.has("ok"));
        assertFalse(omitted.has("error"));
        assertTrue(ToolResult.oversizedResult(result));
    }
}
