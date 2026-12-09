package com.kyawminlwin.prometheus;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33, manifest = Config.NONE)
public final class OpenAiVerifierTest {
    private static final String EXAMPLE = "The example demonstrates that the invariant stays true.";

    @Test
    public void sendsStrictSchemaWithoutIncludingCredentialAndAppliesSharedGrounding() throws Exception {
        PlanStore.ScheduledTask claim = claim();
        OpenAiVerifier provider = new OpenAiVerifier("synthetic-secret", "gpt-4.1-mini");
        String request = provider.requestBody(claim);
        assertFalse(request.contains("synthetic-secret"));
        JSONObject json = new JSONObject(request);
        assertFalse(json.getBoolean("store"));
        assertTrue(json.getJSONObject("text").getJSONObject("format").getBoolean("strict"));
        JSONObject answer = new JSONObject().put("status", ClaimDecision.PARTIAL)
                .put("reason", "A concrete example supports part of the task.").put("question", "")
                .put("verifiedPercent", 50).put("evidenceQuote", "the invariant stays true");
        assertEquals(50, OpenAiVerifier.parse(response(new JSONObject().put("type", "output_text")
                .put("text", answer.toString())), claim).percent);
        answer.put("evidenceQuote", "a passage absent from the evidence");
        assertEquals(ClaimDecision.NEEDS, OpenAiVerifier.parse(response(new JSONObject()
                .put("type", "output_text").put("text", answer.toString())), claim).status);
    }

    @Test
    public void refusalAndIncompleteKeepReviewPending() throws Exception {
        assertEquals(ClaimDecision.ERROR, OpenAiVerifier.parse(new JSONObject().put("status", "incomplete"),
                claim()).status);
        assertEquals(ClaimDecision.ERROR, OpenAiVerifier.parse(response(new JSONObject().put("type", "refusal")),
                claim()).status);
    }

    private JSONObject response(JSONObject part) throws Exception {
        return new JSONObject().put("status", "completed").put("output", new JSONArray().put(
                new JSONObject().put("type", "message").put("content", new JSONArray().put(part))));
    }

    private PlanStore.ScheduledTask claim() {
        DailyPlan.Task task = new DailyPlan.Task("study-1", "Study an example", "Explain the invariant",
                "study", 30, 10, 10, "A worked example", "Read the example", true);
        return new PlanStore.ScheduledTask(task, 1000L, 5000L, 50, EXAMPLE, "", 1);
    }
}
