package com.kyawminlwin.prometheus;

import java.time.LocalDate;
import java.util.List;
import java.util.Locale;

final class RecordsMarkdown {
    private RecordsMarkdown() {}

    static String export(RecordsStore store, boolean skills) {
        StringBuilder markdown = new StringBuilder(skills ? "# Skills\n" : "# Projects\n");
        markdown.append("\nExported ").append(LocalDate.now()).append("\n");
        if (skills) {
            for (RecordsStore.Skill skill : store.skills()) {
                title(markdown, skill.title);
                markdown.append("\nLevel: ").append(skill.level.name().toLowerCase(Locale.ROOT)).append("\n");
                section(markdown, "Notes", skill.notes);
                evidence(markdown, store.verifiedTasks(true, skill.id));
            }
        } else {
            for (RecordsStore.Project project : store.projects()) {
                title(markdown, project.title);
                section(markdown, "Summary", project.summary);
                section(markdown, "Decisions", project.decisions);
                section(markdown, "Blockers", project.blockers);
                section(markdown, "Next step", project.nextStep);
                evidence(markdown, store.verifiedTasks(false, project.id));
            }
        }
        return markdown.toString();
    }

    private static void title(StringBuilder markdown, String title) {
        markdown.append("\n## ").append(escape(title.replace('\n', ' ').replace('\r', ' '))).append("\n");
    }

    private static void section(StringBuilder markdown, String heading, String content) {
        if (content.isEmpty()) {
            return;
        }
        markdown.append("\n### ").append(heading).append("\n\n");
        for (String line : content.split("\\R", -1)) {
            markdown.append("> ").append(escape(line)).append("\n");
        }
    }

    private static void evidence(StringBuilder markdown, List<RecordsStore.VerifiedTask> tasks) {
        if (tasks.isEmpty()) {
            return;
        }
        markdown.append("\n### Verified task progress\n\n");
        for (RecordsStore.VerifiedTask task : tasks) {
            markdown.append("- ").append(task.date).append(" · ").append(task.percent)
                    .append("% verified · ").append(escape(task.title.replace('\n', ' ').replace('\r', ' ')))
                    .append("\n");
        }
    }

    private static String escape(String text) {
        StringBuilder escaped = new StringBuilder();
        for (int i = 0; i < text.length(); i++) {
            char character = text.charAt(i);
            if (character == '<') {
                escaped.append("&lt;");
            } else if (character == '>') {
                escaped.append("&gt;");
            } else if (character == '&') {
                escaped.append("&amp;");
            } else {
                if ("\\`*_{}[]#!|~+".indexOf(character) >= 0) {
                    escaped.append('\\');
                }
                escaped.append(character);
            }
        }
        return escaped.toString();
    }
}
