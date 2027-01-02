package com.thinkoff.tensorfold;

import android.content.Context;
import android.os.Bundle;
import androidx.test.platform.app.InstrumentationRegistry;
import java.io.File;
import java.nio.file.Files;
import java.nio.charset.StandardCharsets;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;
import static org.junit.Assert.*;
import static org.junit.Assume.assumeTrue;

/** Opt-in native replay. No dispatch, history updates or changes to profile settings. */
public final class PresenceReplayTest {
    @Test public void compare() throws Exception {
        assumeTrue("yes".equals(InstrumentationRegistry.getArguments().getString("presenceReplay")));
        Context app = InstrumentationRegistry.getInstrumentation().getTargetContext();
        assertTrue(ModelSpec.current(app).isQwen4());
        File dir = new File(app.getCacheDir(), "presence-replay");
        JSONArray prompt = new JSONArray(new String(Files.readAllBytes(
                new File(dir, "input.json").toPath()), StandardCharsets.UTF_8));
        assertTrue(EngineBridge.ready());
        EngineBridge.redirectStderrForDebug(app);
        ChatOptions coder = EngineSetup.connectOptions(app, true);
        JSONArray coding = new JSONArray().put(new JSONObject().put("role", "user")
                .put("enable_thinking", false).put("content",
                        "Return only Python code for def square(x): that returns x multiplied by itself."));
        String baseline = null;
        for (double value : new double[]{0, 0.5, 1, 1.5, 0}) {
            String name = baseline != null && value == 0 ? "reset" : String.valueOf(value);
            String answer = run(app, coder, dir, name + "-code", coding, value, 64);
            if (baseline == null) baseline = answer;
            if (name.equals("reset")) {
                assertEquals(baseline, answer);
                break;
            }
            run(app, coder, dir, name + "-tools", prompt, value, 512);
        }
    }

    @Test public void sample() throws Exception {
        assumeTrue("yes".equals(InstrumentationRegistry.getArguments().getString("sampleReplay")));
        Context app = InstrumentationRegistry.getInstrumentation().getTargetContext();
        assertTrue(ModelSpec.current(app).isQwen4());
        File dir = new File(app.getCacheDir(), "presence-replay");
        JSONArray discovery = new JSONArray(new String(Files.readAllBytes(
                new File(dir, "input.json").toPath()), StandardCharsets.UTF_8));
        assertTrue(EngineBridge.ready());
        EngineBridge.redirectStderrForDebug(app);
        ChatOptions coder = EngineSetup.connectOptions(app, true);
        JSONArray words = new JSONArray().put(new JSONObject().put("role", "user")
                .put("enable_thinking", false).put("content",
                        "Invent twelve unusual names for imaginary seaside villages. One per line."));
        String prior = null;
        for (int seed : new int[]{17, 29}) {
            String plain = sampleRun(app, coder, dir, "plain-" + seed, words, seed, false, 64);
            String draft = sampleRun(app, coder, dir, "draft-" + seed, words, seed, true, 64);
            assertEquals(plain, draft);
            assertNotEquals(prior, plain);
            prior = plain;
        }
        JSONArray coding = new JSONArray().put(new JSONObject().put("role", "user")
                .put("enable_thinking", false).put("content",
                        "Return only Python code for def square(x): that returns x multiplied by itself."));
        sampleRun(app, coder, dir, "sample-code", coding, 17, true, 64);
        String plain = sampleRun(app, coder, dir, "plain-discovery", discovery, 17, false, 512);
        String draft = sampleRun(app, coder, dir, "draft-discovery", discovery, 17, true, 512);
        assertEquals(plain, draft);
        String reset = run(app, coder, dir, "greedy-after", coding, 0, 64);
        assertEquals(run(app, coder, dir, "greedy-again", coding, 0, 64), reset);
    }

    private String sampleRun(Context app, ChatOptions profile, File dir, String label,
                             JSONArray prompt, int seed, boolean draft, int limit) throws Exception {
        QwenSampling mode = new QwenSampling(new JSONObject().put("seed", seed)
                .put("speculative", draft), true, null);
        return generate(app, profile, dir, label, mode.apply(prompt).toString(), limit);
    }

    private String run(Context app, ChatOptions profile, File dir, String label, JSONArray prompt,
                       double value, int limit) throws Exception {
        return generate(app, profile, dir, label, ChatContext.withPresence(prompt, value).toString(), limit);
    }

    private String generate(Context app, ChatOptions profile, File dir, String label,
                            String wire, int limit) throws Exception {
        int[] tokens = {0};
        String[] last = {""};
        long start = android.os.SystemClock.elapsedRealtime();
        EngineBridge.generate(EngineSetup.modelPath(app), wire,
                () -> EngineSetup.apply(app, EngineSetup.fastModeOn(app), limit, profile), bytes -> {
                    tokens[0]++;
                    last[0] = SpeechText.streamed(bytes);
                });
        long elapsed = android.os.SystemClock.elapsedRealtime() - start;
        JSONObject result = new JSONObject().put("label", label).put("tokens", tokens[0])
                .put("elapsedMs", elapsed).put("output", last[0]);
        Files.write(new File(dir, label + ".json").toPath(), result.toString().getBytes(StandardCharsets.UTF_8));
        Bundle progress = new Bundle();
        progress.putString("sample", label + " " + tokens[0] + " callbacks in " + elapsed + " ms");
        InstrumentationRegistry.getInstrumentation().sendStatus(2, progress);
        assertFalse(last[0].isEmpty());
        return last[0];
    }
}
