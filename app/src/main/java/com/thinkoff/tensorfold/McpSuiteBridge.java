package com.thinkoff.tensorfold;

import android.content.Context;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Answers discovery tools against the live selected provider suite.
 * Results contain qualified names, optional unqualified names, schemas, and
 * provider metadata. This bridge only discovers and filters. It does not run
 * a model-supplied operation.
 */
final class McpSuiteBridge {
    private McpSuiteBridge() {}

    static String listServers(Context ctx) throws Exception {
        return listServers(ctx, "{}");
    }

    static String listServers(Context ctx, String argsJson) throws Exception {
        return listServersIn(refreshSelected(ctx), argsJson);
    }

    static String listServersIn(McpSettings.Selected s, String argsJson) throws Exception {
        JSONObject args = argsJson == null || argsJson.isEmpty() ? new JSONObject() : new JSONObject(argsJson);
        String filter = args.optString("name", "").trim();
        JSONObject result = new JSONObject();
        JSONArray servers = new JSONArray();
        if(args.optBoolean("examples")) result.put("examples",ToolExamples.local("list_tool_providers"));
        for (McpSettings.ProviderInfo provider : s.providers) {
            if (!filter.isEmpty() && !ToolGlob.provider(filter, provider.namespace, provider.name)) continue;
            servers.put(new JSONObject().put("name", provider.name)
                    .put("namespace_prefix", provider.namespace + "__")
                    .put("description", provider.description)
                    .put("enabled", provider.active)
                    .put("availability", availability(s, provider))
                    .put("message", s.errors.get(provider.namespace + "__"))
                    .put("tool_count", provider.toolCount == null ? JSONObject.NULL : provider.toolCount));
        }
        result.put("servers", servers);
        return result.toString();
    }

    static String listTools(Context ctx, String argsJson) throws Exception {
        return listToolsIn(refreshSelected(ctx), argsJson);
    }

    static String listToolsIn(McpSettings.Selected s, String argsJson) throws Exception {
        JSONObject args = argsJson == null || argsJson.isEmpty() ? new JSONObject() : new JSONObject(argsJson);
        String filter = args.optString("name", "").trim();
        JSONObject result = new JSONObject();
        JSONArray tools = new JSONArray();
        for (McpSettings.Binding b : s.bindings) {
            if (!filter.isEmpty() && !ToolGlob.provider(filter, b.serverName, b.projectName)) continue;
            tools.put(toolJson(s, b, args.optBoolean("examples")));
        }
        result.put("tools", tools);
        return scoped(s, result, filter);
    }

    static String searchTools(Context ctx, String argsJson) throws Exception {
        return searchToolsIn(refreshSelected(ctx), argsJson);
    }

    static String searchToolsIn(McpSettings.Selected s, String argsJson) throws Exception {
        JSONObject args = argsJson == null || argsJson.isEmpty() ? new JSONObject() : new JSONObject(argsJson);
        String name = args.optString("name", "").trim();
        String description = args.optString("description", "").trim();
        JSONArray tools = new JSONArray();
        for (McpSettings.Binding b : s.bindings) {
            if (!name.isEmpty() && !ToolGlob.tool(name, b.callName, b.operation.getName(),
                    b.serverName, b.projectName)) continue;
            if (!description.isEmpty() && !ToolGlob.matches(description, b.operation.getDescription())) continue;
            tools.put(toolJson(s, b, args.optBoolean("examples")));
        }
        return scoped(s, new JSONObject().put("tools", tools), name);
    }

    private static JSONObject toolJson(McpSettings.Selected s, McpSettings.Binding b, boolean examples) throws Exception {
        String shortName = McpSettings.shortToolName(s, b);
        JSONObject tool = new JSONObject().put("full_name", b.callName)
                .put("bare_name", shortName.equals(b.operation.getName()) ? shortName : JSONObject.NULL)
                .put("provider_name", b.projectName)
                .put("namespace_prefix", b.serverName + "__")
                .put("description", b.operation.getDescription())
                .put("input_schema", new JSONObject(b.operation.getSchema()));
        ToolExamples.describe(tool,tool.getJSONObject("input_schema"),examples);
        if (examples && "localfrontier".equals(b.serverName))
            tool.put("examples",ToolExamples.local(b.operation.getName()));
        return tool;
    }

    private static McpSettings.Selected refreshSelected(Context ctx) throws Exception {
        McpSettings.Selected s = McpSettings.selected;
        // Registration changes invalidate the snapshot. A non-null suite is current;
        // rebuilding it on every discovery call would add needless server round trips.
        if (s == null) {
            new McpSettings(ctx).refreshSuiteBlocking();
            s = McpSettings.selected;
        }
        if (s == null || s.bindings.isEmpty()) throw new IllegalStateException("No MCP discovery tools are currently available");
        return s;
    }

    private static String availability(McpSettings.Selected suite, McpSettings.ProviderInfo provider) {
        if (!provider.active) return "disabled";
        if (suite.errors.containsKey(provider.namespace + "__")) return "unavailable";
        return provider.contacted ? "available" : "unknown";
    }

    // Only an explicit namespace can turn provider health into a discovery diagnostic.
    private static String scoped(McpSettings.Selected suite, JSONObject result, String filter) throws Exception {
        String target = filter.toLowerCase(java.util.Locale.ROOT);
        // A broad glob may also match a healthy tool. Never annotate a successful
        // match with another provider's status.
        if (target.isEmpty() || target.contains("|") || result.getJSONArray("tools").length() > 0)
            return result.toString();
        for (McpSettings.ProviderInfo p : suite.providers) {
            if (!explicit(target, p.namespace) && !target.equalsIgnoreCase(p.name)) continue;
            String status = availability(suite, p);
            if ("disabled".equals(status) || "unavailable".equals(status)) {
                return result.put("provider", p.namespace + "__").put("availability", status)
                        .put("message", suite.errors.get(p.namespace + "__")).toString();
            }
        }
        for (String prefix : suite.errors.keySet()) {
            if (prefix.endsWith("__") && explicit(target, prefix.substring(0, prefix.length() - 2))) {
                result.put("provider", prefix).put("availability", "unavailable")
                        .put("message", suite.errors.get(prefix));
                break;
            }
        }
        return result.toString();
    }

    private static boolean explicit(String target, String namespace) {
        String key = namespace.toLowerCase(java.util.Locale.ROOT);
        return target.startsWith(key + "__") || target.equals(key) || target.equals(key + "*");
    }
}
