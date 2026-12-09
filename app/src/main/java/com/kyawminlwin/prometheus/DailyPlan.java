package com.kyawminlwin.prometheus;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import org.json.JSONTokener;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

final class DailyPlan {
    static final int MAX_INPUT = 65_536;
    static final int MAX_EVIDENCE = 4000;
    final String date;
    final int availableMinutes;
    final List<Task> tasks;

    private DailyPlan(String date, int availableMinutes, List<Task> tasks) {
        this.date = date;
        this.availableMinutes = availableMinutes;
        this.tasks = tasks;
    }

    static DailyPlan parse(String input) throws JSONException {
        if (input.length() > MAX_INPUT) {
            throw new JSONException("Plan exceeds the 64 KiB import limit.");
        }
        JSONTokener tokener = new JSONTokener(input);
        Object value = tokener.nextValue();
        if (!(value instanceof JSONObject) || tokener.nextClean() != 0) {
            throw new JSONException("Use one JSON plan object.");
        }
        JSONObject root = (JSONObject) value;
        integer(root, "version", 1, 1);
        String date = text(root, "date", 10);
        try {
            if (!LocalDate.parse(date).toString().equals(date) || date.startsWith("0000")) {
                throw new DateTimeParseException("Use a calendar date", date, 0);
            }
        } catch (DateTimeParseException invalid) {
            throw new JSONException("Use a valid date in YYYY-MM-DD format.");
        }
        int available = root.has("availableMinutes")
                ? integer(root, "availableMinutes", 1, 1440) : 1440;
        JSONArray items = root.getJSONArray("tasks");
        if (items.length() < 1 || items.length() > 50) {
            throw new JSONException("Include between 1 and 50 tasks.");
        }
        List<Task> tasks = new ArrayList<>();
        Set<String> ids = new HashSet<>();
        int estimated = 0;
        for (int index = 0; index < items.length(); index++) {
            try {
                JSONObject item = items.getJSONObject(index);
                String id = text(item, "id", 80);
                if (!id.matches("[A-Za-z0-9][A-Za-z0-9_-]*") || !ids.add(id)) {
                    throw new JSONException("Use a unique task ID with letters, numbers, dashes or underscores.");
                }
                Object partial = item.opt("allowPartial");
                if (!(partial instanceof Boolean)) {
                    throw new JSONException("allowPartial must be true or false.");
                }
                Task task = new Task(id, text(item, "title", 120), text(item, "description", 2000),
                        text(item, "category", 60), integer(item, "estimatedMinutes", 1, 1440),
                        integer(item, "maxPoints", 0, 10_000), integer(item, "maxXp", 0, 10_000),
                        text(item, "expectedOutcome", 2000), text(item, "verificationMethod", 2000),
                        (Boolean) partial);
                estimated += task.minutes;
                tasks.add(task);
            } catch (JSONException invalid) {
                throw new JSONException("Task " + (index + 1) + ": " + invalid.getMessage());
            }
        }
        if (estimated > available) {
            throw new JSONException("Tasks total " + estimated + " minutes. Available: " + available + ".");
        }
        return new DailyPlan(date, available, tasks);
    }

    private static int integer(JSONObject object, String field, int min, int max) throws JSONException {
        Object value = object.opt(field);
        if (!(value instanceof Integer) || (int) value < min || (int) value > max) {
            throw new JSONException(field + " must be a whole number between " + min + " and " + max + ".");
        }
        return (int) value;
    }

    private static String text(JSONObject object, String field, int limit) throws JSONException {
        Object value = object.opt(field);
        if (!(value instanceof String)) {
            throw new JSONException(field + " must be text.");
        }
        String result = ((String) value).trim();
        if (result.isEmpty() || result.length() > limit) {
            throw new JSONException(field + " must contain 1 to " + limit + " characters.");
        }
        return result;
    }

    static final class Task {
        final String id;
        final String title;
        final String description;
        final String category;
        final int minutes;
        final int points;
        final int xp;
        final String outcome;
        final String verification;
        final boolean partial;

        Task(String id, String title, String description, String category, int minutes, int points,
                int xp, String outcome, String verification, boolean partial) {
            this.id = id;
            this.title = title;
            this.description = description;
            this.category = category;
            this.minutes = minutes;
            this.points = points;
            this.xp = xp;
            this.outcome = outcome;
            this.verification = verification;
            this.partial = partial;
        }
    }
}
