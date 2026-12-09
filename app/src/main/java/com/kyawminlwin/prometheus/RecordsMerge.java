package com.kyawminlwin.prometheus;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

final class RecordsMerge {
    private RecordsMerge() {}

    static Result compare(Map<String, List<String>> base, Map<String, List<String>> phone,
            Map<String, List<String>> file) {
        if (!base.keySet().equals(file.keySet()) || !phone.keySet().containsAll(base.keySet())) {
            throw new IllegalArgumentException("Keep the exported record headings and IDs. Add records in the app.");
        }
        Map<String, List<String>> mergedPhone = new LinkedHashMap<>();
        Map<String, List<String>> mergedFile = new LinkedHashMap<>();
        List<Conflict> conflicts = new ArrayList<>();
        for (String key : base.keySet()) {
            List<String> original = base.get(key);
            List<String> local = phone.get(key);
            List<String> external = file.get(key);
            List<String> keepPhone = new ArrayList<>();
            List<String> keepFile = new ArrayList<>();
            for (int i = 0; i < original.size(); i++) {
                String before = original.get(i);
                String current = local.get(i);
                String incoming = external.get(i);
                if (incoming.equals(before) || incoming.equals(current)) {
                    keepPhone.add(current);
                    keepFile.add(current);
                } else if (current.equals(before)) {
                    keepPhone.add(incoming);
                    keepFile.add(incoming);
                } else {
                    conflicts.add(new Conflict(key, SyncMarkdown.fields(key).get(i), current, incoming));
                    keepPhone.add(current);
                    keepFile.add(incoming);
                }
            }
            if (!keepPhone.equals(local)) {
                mergedPhone.put(key, keepPhone);
            }
            if (!keepFile.equals(local)) {
                mergedFile.put(key, keepFile);
            }
        }
        return new Result(mergedPhone, mergedFile, conflicts);
    }

    static final class Result {
        final Map<String, List<String>> keepPhone;
        final Map<String, List<String>> keepFile;
        final List<Conflict> conflicts;

        Result(Map<String, List<String>> keepPhone, Map<String, List<String>> keepFile,
                List<Conflict> conflicts) {
            this.keepPhone = keepPhone;
            this.keepFile = keepFile;
            this.conflicts = conflicts;
        }
    }

    static final class Conflict {
        final String record;
        final String field;
        final String phone;
        final String file;

        Conflict(String record, String field, String phone, String file) {
            this.record = record;
            this.field = field;
            this.phone = phone;
            this.file = file;
        }
    }
}
