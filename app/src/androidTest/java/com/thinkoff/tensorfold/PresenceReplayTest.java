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

    private String run(Context app, ChatOptions profile, File dir, String label, JSONArray prompt,
                       double value, int limit) throws Exception {
        String wire = ChatContext.withPresence(prompt, value).toString();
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
