package com.thinkoff.tensorfold;

import org.json.JSONObject;

/** Preserve structured MCP replies atomically. A partial string can change the
 * meaning of an operation or discard the server's continuation cursor. */
final class ToolResult {
    private ToolResult() {}

    static String transport(String body) {
        return body.length() <= 100_000 ? body : oversized(body);
    }

    static String forModel(String body, int promptBudget) {
        return ChatContext.tokens(body) <= promptBudget / 3 ? body : oversized(body);
    }

    private static String oversized(String body) {
        return "{\"truncated\":true,\"characters\":" + body.length()
                + ",\"reason\":\"RESULT_TOO_LARGE\",\"content_omitted\":true}";
    }

    static boolean oversizedResult(String result) {
        if (!result.contains("RESULT_TOO_LARGE")) return false;
        try {
            JSONObject envelope = new JSONObject(result);
            if (envelope.optBoolean("content_omitted") && envelope.optBoolean("truncated")
                    && "RESULT_TOO_LARGE".equals(envelope.optString("reason"))) return true;
            JSONObject error = envelope.optJSONObject("error");
            return error != null && "RESULT_TOO_LARGE".equals(error.optString("code"));
        } catch (org.json.JSONException plainText) {
            return false;
        }
    }
}
