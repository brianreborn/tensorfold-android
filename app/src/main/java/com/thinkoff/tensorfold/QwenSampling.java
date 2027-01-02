package com.thinkoff.tensorfold;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** Resolve profile defaults only after the actual thinking mode (including recovery) is known. */
final class QwenSampling {
    final boolean enabled;
    private final Double temperature, topP, presence;
    private final int topK;
    private final Long seed;
    private final boolean speculative;

    static QwenSampling profile(ChatOptions options) {
        return new QwenSampling(new JSONObject(), options.sampleQwen,
                options.presenceSteps < 0 ? null : options.presencePenalty());
    }

    QwenSampling(JSONObject body, boolean profileEnabled, Double profilePresence) {
        temperature = number(body, "temperature", 0, 2);
        topP = number(body, "top_p", 0, 1);
        if (topP != null && topP == 0) throw new IllegalArgumentException("top_p must be positive.");
        Double k = number(body, "top_k", 1, 20);
        if (k != null && k != Math.floor(k)) throw new IllegalArgumentException("top_k must be an integer.");
        topK = k == null ? 20 : k.intValue();
        Double p = number(body, "presence_penalty", 0, 2);
        presence = p == null ? profilePresence : p;
        Object s = body.opt("seed");
        if (!body.isNull("seed") && !(s instanceof Integer || s instanceof Long))
            throw new IllegalArgumentException("seed must be a signed 64-bit integer.");
        seed = s instanceof Number ? ((Number) s).longValue() : null;
        if (!body.isNull("speculative") && !(body.opt("speculative") instanceof Boolean))
            throw new IllegalArgumentException("speculative must be boolean.");
        speculative = body.optBoolean("speculative", true);
        enabled = temperature != null ? temperature > 0 : profileEnabled || topP != null || k != null;
    }

    private static Double number(JSONObject body, String key, int min, int max) {
        if (body.isNull(key)) return null;
        Object raw = body.opt(key);
        double n = raw instanceof Number ? ((Number) raw).doubleValue() : Double.NaN;
        if (!(n >= min && n <= max))
            throw new IllegalArgumentException(key + " must be a number between " + min + " and " + max + ".");
        return n;
    }

    double penalty(boolean thinking) {
        return presence != null ? presence : enabled && !thinking ? 1.5 : 0;
    }

    boolean needsMain() { return enabled || !speculative || penalty(false) != 0; }

    JSONObject settings(boolean thinking) throws JSONException {
        JSONObject config = new JSONObject()
                .put("temperature", !enabled ? 0 : temperature != null ? temperature : thinking ? 1.0 : 0.7)
                .put("top_p", topP != null ? topP : thinking ? 0.95 : 0.8)
                .put("top_k", topK).put("speculative", speculative);
        if (seed != null) config.put("seed", seed.longValue());
        return config;
    }

    JSONArray apply(JSONArray messages) throws JSONException {
        if (messages.length() == 0) return messages;
        JSONObject first = messages.getJSONObject(0);
        boolean thinking = first.optBoolean("enable_thinking", false);
        JSONArray out = ChatContext.withPresence(messages, penalty(thinking));
        if (!enabled && speculative && !first.has("lab_sampling")) return out;
        if (out == messages) out = ChatContext.withThinking(messages, thinking);
        if (enabled || !speculative) out.getJSONObject(0).put("lab_sampling", settings(thinking));
        else out.getJSONObject(0).remove("lab_sampling");
        return out;
    }
}
