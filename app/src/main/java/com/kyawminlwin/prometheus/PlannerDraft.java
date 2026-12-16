package com.kyawminlwin.prometheus;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import org.json.JSONTokener;

import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

final class PlannerDraft {
    static final String INSTRUCTIONS =
            "Draft an achievable day from the conversation and selected context. "
            + "Keep commitments fixed, leave breaks, and include proposed time slots in descriptions. "
            + "Use the word Gym in the title for a gym visit. "
            + "Return only a JSON object with integer availableMinutes (1-1440), "
            + "and tasks (1-10 objects with distinct titles). Each task must contain "
            + "title, category, description, estimatedMinutes (positive integer), "
            + "expectedOutcome and verificationMethod. All other fields are nonempty strings. "
            + "Total estimatedMinutes must fit availableMinutes. Never specify points or XP.";

    static DailyPlan parse(String reply, String date) throws JSONException {
        if (reply.length() > DailyPlan.MAX_INPUT) {
            throw new JSONException("Response too long");
        }
        String body = reply.trim().replaceFirst("^```(?:json)?\\s*", "").replaceFirst("\\s*```$", "");
        JSONTokener tokens = new JSONTokener(body);
        Object value = tokens.nextValue();
        if (!(value instanceof JSONObject) || tokens.nextClean() != 0) {
            throw new JSONException("Expected a plan");
        }
        JSONObject proposal = (JSONObject) value;
        if (proposal.has("date") && !date.equals(proposal.get("date"))) {
            throw new JSONException("Unexpected date");
        }
        proposal.put("date", date).put("version", 1);
        JSONArray tasks = proposal.getJSONArray("tasks");
        if (tasks.length() > 10 || !proposal.has("availableMinutes")) {
            throw new JSONException("Expected a time budget and at most ten tasks");
        }
        Set<String> titles = new HashSet<>();
        for (int i = 0; i < tasks.length(); i++) {
            JSONObject task = tasks.getJSONObject(i);
            String title = task.getString("title").trim().toLowerCase(Locale.ROOT).replaceAll("\\s+", " ");
            if (!titles.add(title)) {
                throw new JSONException("Repeated task");
            }
            int minutes = task.getInt("estimatedMinutes");
            task.put("id", UUID.randomUUID().toString()).put("allowPartial", true)
                    .put("maxPoints", minutes).put("maxXp", minutes);
        }
        return DailyPlan.parse(proposal.toString());
    }

    static String describe(DailyPlan plan) {
        StringBuilder preview = new StringBuilder();
        int total = 0;
        for (DailyPlan.Task task : plan.tasks) {
            total += task.minutes;
            preview.append("\n\n").append(task.title).append(" · ").append(task.minutes)
                    .append(" min · ").append(task.category)
                    .append("\n").append(task.description)
                    .append("\nGoal · ").append(task.outcome)
                    .append("\nEvidence · ").append(task.verification);
        }
        return plan.date + " · " + total + " of " + plan.availableMinutes + " min\n"
                + "Partial credit allowed. Each planned minute is worth up to one point and one XP after review."
                + preview;
    }
}
