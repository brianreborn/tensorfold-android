package com.thinkoff.tensorfold;

import org.json.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class QwenSamplingTest {
    private static JSONArray messages(boolean thinking) throws Exception {
        return new JSONArray().put(new JSONObject().put("role","user").put("content","hi")
                .put("enable_thinking", thinking));
    }

    @Test public void profileDefaultsAndRecovery() throws Exception {
        ChatOptions chat = new ChatOptions(), coder = new ChatOptions();
        coder.sampleQwen = true;
        coder.coder = true;
        JSONArray prompt = messages(true);
        assertSame(prompt, QwenSampling.profile(chat).apply(prompt));
        chat.swapLimits(coder);
        QwenSampling mode = QwenSampling.profile(chat);
        JSONArray initial = mode.apply(prompt);
        assertFalse(prompt.getJSONObject(0).has("lab_sampling"));
        JSONObject params = initial.getJSONObject(0).getJSONObject("lab_sampling");
        assertEquals(1, params.getDouble("temperature"), 0);
        assertEquals(0.95, params.getDouble("top_p"), 0);
        assertEquals(20, params.getInt("top_k"));
        assertFalse(initial.getJSONObject(0).has("lab_presence_penalty"));
        JSONObject retry = mode.apply(ChatContext.withThinking(initial,false)).getJSONObject(0);
        assertEquals(1.5, retry.getDouble("lab_presence_penalty"), 0);
        assertEquals(0.7, retry.getJSONObject("lab_sampling").getDouble("temperature"), 0);
        assertEquals(0.8, retry.getJSONObject("lab_sampling").getDouble("top_p"), 0);
        chat.swapLimits(coder);
        assertFalse(chat.sampleQwen);
        assertTrue(coder.sampleQwen);
    }

    @Test public void explicitOverridesSurviveRpcAndTrimming() throws Exception {
        JSONObject body = new JSONObject().put("messages", messages(false))
                .put("seed", -100L).put("temperature", 0.4).put("top_p", 0.5)
                .put("top_k", 7).put("presence_penalty", 0).put("speculative", false);
        AgentRpc rpc = new AgentRpc(body, false);
        JSONArray sent = rpc.request(4096, false);
        assertFalse(sent.getJSONObject(0).has("lab_presence_penalty"));
        JSONObject params = sent.getJSONObject(0).getJSONObject("lab_sampling");
        assertEquals(0.4, params.getDouble("temperature"), 0);
        assertEquals(0.5, params.getDouble("top_p"), 0);
        assertEquals(7, params.getInt("top_k"));
        assertEquals(-100, params.getLong("seed"));
        assertFalse(params.getBoolean("speculative"));
        sent.put(messages(false).get(0));
        assertEquals(-100, ChatContext.trimOldest(sent).getJSONObject(0).getJSONObject("lab_sampling").getLong("seed"));
        QwenSampling greedy = new QwenSampling(new JSONObject().put("temperature",0), true, null);
        assertFalse(greedy.apply(sent).getJSONObject(0).has("lab_sampling"));
        assertEquals(0, greedy.penalty(false), 0);
    }

    @Test public void invalidValuesFailBeforeInference() throws Exception {
        for (String field : new String[]{"temperature","top_p","top_k","seed","speculative"}) {
            for (Object bad : new Object[]{"1", new JSONArray(), 20.5}) {
                try {
                    new AgentRpc(new JSONObject().put("messages",messages(true)).put(field,bad), false);
                    fail(field);
                } catch (IllegalArgumentException expected) {
                    assertTrue(expected.getMessage().contains(field));
                }
            }
        }
    }
}
