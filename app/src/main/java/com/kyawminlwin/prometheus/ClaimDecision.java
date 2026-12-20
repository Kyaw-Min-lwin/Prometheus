package com.kyawminlwin.prometheus;

import org.json.JSONException;
import org.json.JSONObject;

final class ClaimDecision {
    static final String VERIFIED = "verified";
    static final String PARTIAL = "partial_verified";
    static final String NEEDS = "needs_evidence";
    static final String ERROR = "error";

    final String status;
    final int percent;
    final String reason;
    final String question;

    private ClaimDecision(String status, int percent, String reason, String question) {
        this.status = status;
        this.percent = percent;
        this.reason = reason;
        this.question = question;
    }

    static ClaimDecision pending(String reason, String question) {
        return new ClaimDecision(NEEDS, 0, reason, question);
    }

    static ClaimDecision error(String reason) {
        return new ClaimDecision(ERROR, 0, reason, "");
    }

    static ClaimDecision localCheck(PlanStore.ScheduledTask claim) {
        if (claim.evidence.trim().length() < 20) {
            return pending("The claim does not contain enough detail.",
                    "What did you complete? Provide the result requested in the task.");
        }
        if (isLearning(claim) && claim.evidence.trim().length() < 45) {
            return pending("A learning claim needs a little more than a completion note.",
                    "For " + claim.task.title + ", what principle did you use? Show one new example and explain why it works.");
        }
        if (isReading(claim) && claim.source.trim().length() < 40) {
            return pending("The reading claim needs source material.",
                    "Paste a relevant passage from the material, then explain it in your own words.");
        }
        if (isLearning(claim) && claim.source.replaceAll("\\s+", " ").toLowerCase(java.util.Locale.ROOT)
                .contains(claim.evidence.trim().replaceAll("\\s+", " ").toLowerCase(java.util.Locale.ROOT))) {
            return pending("The explanation repeats the supplied passage.",
                    "How would you apply the idea in this passage to a new example?");
        }
        if (shortSession(claim) && (claim.source.trim().length() < 20
                || claim.source.trim().equalsIgnoreCase(claim.evidence.trim()))) {
            return pending("Your recorded session was " + claim.focusedMs(claim.submittedAt) / 1000
                    + " seconds for " + claim.progress + "% of a " + claim.task.minutes + " minute task.",
                    "What made this possible? Explain any earlier work in your notes and add a separate "
                    + "result, worked example or excerpt in the source field.");
        }
        return null;
    }

    static boolean shortSession(PlanStore.ScheduledTask claim) {
        // Under a fifth of the proportional estimate warrants a follow-up, even for partial claims.
        long estimate = claim.task.minutes * 60_000L * claim.progress / 100;
        return claim.focusedMs(claim.submittedAt) < estimate / 5;
    }

    static ClaimDecision parse(JSONObject data, PlanStore.ScheduledTask claim) throws JSONException {
        String status = field(data, "status", 32);
        String reason = field(data, "reason", 600);
        String question = field(data, "question", 400);
        String quote = field(data, "evidenceQuote", 400);
        Object raw = data.opt("verifiedPercent");
        if (!(raw instanceof Integer) || reason.isEmpty()) {
            throw new JSONException("Invalid decision.");
        }
        int percent = (int) raw;
        if (NEEDS.equals(status) && percent == 0 && !question.isEmpty()) {
            return pending(reason, question);
        }
        boolean earned = VERIFIED.equals(status) && percent == 100 && claim.progress == 100
                || PARTIAL.equals(status) && percent > 0 && percent < 100
                && claim.task.partial && percent <= claim.progress;
        if (!earned || quote.length() < 12 || !(isReading(claim)
                ? claim.source.contains(quote)
                : claim.evidence.contains(quote) || claim.source.contains(quote))) {
            return pending("The decision did not match the claim or its supplied evidence.",
                    "Provide a specific result and supporting excerpt or example.");
        }
        return new ClaimDecision(status, percent, reason, question);
    }

    static boolean isLearning(PlanStore.ScheduledTask claim) {
        return isReading(claim) || (claim.task.category + " " + claim.task.title)
                .toLowerCase(java.util.Locale.ROOT)
                .matches("(?s).*\\b(study|studying|learn|learning|lecture|lectures|revision|course|tutorial)\\b.*");
    }

    static boolean isReading(PlanStore.ScheduledTask claim) {
        String category = claim.task.category.toLowerCase(java.util.Locale.ROOT);
        return category.contains("read") || category.contains("book")
                || claim.task.title.toLowerCase(java.util.Locale.ROOT).matches("^(read|reading)\\b.*");
    }

    private static String field(JSONObject data, String key, int limit) throws JSONException {
        Object value = data.opt(key);
        if (!(value instanceof String) || ((String) value).length() > limit) {
            throw new JSONException("Invalid decision field.");
        }
        return ((String) value).trim();
    }
}
