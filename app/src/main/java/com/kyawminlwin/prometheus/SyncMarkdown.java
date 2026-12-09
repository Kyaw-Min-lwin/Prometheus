package com.kyawminlwin.prometheus;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

final class SyncMarkdown {
    static final int LIMIT = 1024 * 1024;
    private static final String HEADER = "# Prometheus record sync";
    private static final String PREFIX = "<!-- prometheus-sync:1 ";
    private static final String SUFFIX = " -->";
    private static final String END = "<!-- end-prometheus-sync -->";

    private SyncMarkdown() {}

    static List<String> fields(String record) {
        return record.startsWith("Skill ")
                ? Arrays.asList("Title", "Level", "Notes")
                : Arrays.asList("Title", "Summary", "Decisions", "Blockers", "Next step");
    }

    static String write(String id, Map<String, List<String>> records) {
        StringBuilder file = new StringBuilder(HEADER).append('\n').append(PREFIX).append(id)
                .append(SUFFIX).append("\n\n");
        for (Map.Entry<String, List<String>> record : records.entrySet()) {
            file.append("## ").append(record.getKey()).append("\n\n");
            List<String> fields = fields(record.getKey());
            for (int i = 0; i < fields.size(); i++) {
                file.append("### ").append(fields.get(i)).append('\n');
                for (String line : record.getValue().get(i).split("\n", -1)) {
                    file.append(line.isEmpty() ? ">" : "> " + line).append('\n');
                }
                file.append('\n');
            }
        }
        return file.append(END).append('\n').toString();
    }

    static Snapshot read(String markdown) {
        if (markdown.length() > LIMIT) {
            throw new IllegalArgumentException("The sync file is too large.");
        }
        String normal = normalise(markdown);
        if (normal.startsWith("\uFEFF")) {
            normal = normal.substring(1);
        }
        List<String> lines = Arrays.asList(normal.split("\n", -1));
        if (lines.size() < 3 || !HEADER.equals(lines.get(0)) || !lines.get(1).startsWith(PREFIX)
                || !lines.get(1).endsWith(SUFFIX)) {
            throw new IllegalArgumentException("Choose an editable Prometheus sync file.");
        }
        String marker = lines.get(1);
        String id = marker.substring(PREFIX.length(), marker.length() - SUFFIX.length());
        if (!id.matches("[a-f0-9-]{36}")) {
            throw new IllegalArgumentException("The sync file has an invalid revision ID.");
        }
        Map<String, List<String>> records = new LinkedHashMap<>();
        int index = skipBlank(lines, 2);
        while (index < lines.size() && lines.get(index).startsWith("## ")) {
            String record = lines.get(index).substring(3);
            if (!record.matches("(Skill|Project) [1-9][0-9]{0,17}") || records.containsKey(record)) {
                throw new IllegalArgumentException("The sync file has an invalid or duplicate record ID.");
            }
            index = skipBlank(lines, index + 1);
            List<String> fields = fields(record);
            List<String> values = new ArrayList<>();
            for (String field : fields) {
                if (index >= lines.size() || !lines.get(index).equals("### " + field)) {
                    throw new IllegalArgumentException("A field heading is missing from " + record + ".");
                }
                index++;
                List<String> text = new ArrayList<>();
                while (index < lines.size() && (lines.get(index).equals(">") || lines.get(index).startsWith("> "))) {
                    String line = lines.get(index++);
                    text.add(line.equals(">") ? "" : line.substring(2));
                }
                if (text.isEmpty()) {
                    throw new IllegalArgumentException("Keep the > prefix for every value line in " + record + ".");
                }
                String value = String.join("\n", text);
                validate(field, value);
                values.add(value);
                index = skipBlank(lines, index);
            }
            records.put(record, values);
        }
        if (index >= lines.size() || !END.equals(lines.get(index))
                || skipBlank(lines, index + 1) != lines.size()) {
            throw new IllegalArgumentException("The sync file is incomplete or contains unexpected sections.");
        }
        return new Snapshot(id, records);
    }

    private static void validate(String field, String value) {
        if ("Title".equals(field)) {
            if (value.trim().isEmpty() || value.length() > RecordsStore.TITLE_LIMIT) {
                throw new IllegalArgumentException("Enter a title of up to 120 characters.");
            }
        } else if ("Level".equals(field)) {
            try {
                RecordsStore.Level.valueOf(value);
            } catch (IllegalArgumentException invalid) {
                throw new IllegalArgumentException("Use DRAFT, STUDIED, UNDERSTOOD or APPLIED for a skill level.");
            }
        } else if (value.length() > RecordsStore.NOTE_LIMIT) {
            throw new IllegalArgumentException("Record fields can hold up to 2,000 characters.");
        }
    }

    private static int skipBlank(List<String> lines, int index) {
        while (index < lines.size() && lines.get(index).trim().isEmpty()) {
            index++;
        }
        return index;
    }

    static String normalise(String text) {
        return text.replace("\r\n", "\n").replace('\r', '\n');
    }

    static final class Snapshot {
        final String id;
        final Map<String, List<String>> records;

        Snapshot(String id, Map<String, List<String>> records) {
            this.id = id;
            this.records = records;
        }
    }
}
