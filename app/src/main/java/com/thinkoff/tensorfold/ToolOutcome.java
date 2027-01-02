package com.thinkoff.tensorfold;

import org.json.JSONException;
import org.json.JSONObject;

/** Keep provider execution separate from limits on what the model can read. */
public final class ToolOutcome {
    public final String model;
    final String body;
    final boolean failed;
    final boolean unsupported;

    private ToolOutcome(String body, boolean failed, boolean unsupported) {
        this.body = body;
        this.failed = failed;
        this.unsupported = unsupported;
        String detail = unsupported ? "Tool returned non-text content that this client cannot display."
                : body.trim().isEmpty() && failed ? "No details returned." : body;
        model = failed ? "Tool error: " + detail : detail;
    }

    static ToolOutcome remote(String body, String structured, boolean error, boolean unsupported) {
        // Never interpret arbitrary document text, shell stderr or an exit code as a transport failure.
        boolean failed = error;
        if (!structured.isEmpty()) {
            try {
                JSONObject envelope = new JSONObject(structured);
                failed |= Boolean.FALSE.equals(envelope.opt("ok")) ||
                        Boolean.FALSE.equals(envelope.opt("success"));
            } catch (JSONException ignored) { /* provider-specific content */ }
        }
        return new ToolOutcome(body, failed, unsupported);
    }

    static String state(ToolOutcome remote, String result, boolean failed) {
        if (failed || (remote != null && remote.failed)) return "error";
        if (remote != null && remote.unsupported) return "unsupported";
        if (ToolResult.oversizedResult(result)) return "truncated";
        return "done";
    }
}
