package com.kyawminlwin.prometheus;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.view.View;
import android.widget.Button;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

final class CharacterSheet {
    private CharacterSheet() {}

    static void show(Activity host, long xp) {
        SharedPreferences prefs = host.getSharedPreferences("character", Activity.MODE_PRIVATE);
        List<String> titles = new ArrayList<>();
        titles.add("Unlicensed Operator");
        if (SkillStore.rank(host, 0) >= 6) titles.add("It Worked on My Machine");
        if (SkillStore.rank(host, 24) >= 8) titles.add("The Last Known Value of x");
        if (SkillStore.rank(host, 41) >= 4) titles.add("Wanted in Several Eigenstates");
        if (SkillStore.rank(host, 7) >= 5) titles.add("God and I Both Remember");
        if (SkillStore.rank(host, 43) >= 3) titles.add("Snooze Button Deserter");
        if (xp >= 1000) titles.add("The Grind Has Filed a Complaint");
        if (xp >= 5000) titles.add("Final Boss of the Quiet Carriage");

        String selected = prefs.getString("title", titles.get(titles.size() - 1));
        Button character = host.findViewById(R.id.character_sheet);
        String label = "LV " + (1 + xp / 500) + "   /   " + selected + "\n"
                + (xp % 500) + " / 500 XP     ·     " + titles.size() + " titles";
        if (host instanceof MoreActivity) {
            String top = "LEVEL " + (1 + xp / 500) + "    /    " + titles.size() + " TITLES   ›";
            String bottom = (xp % 500) + " / 500 XP";
            android.text.SpannableString pass = new android.text.SpannableString(
                    top + "\n" + selected + "\n" + bottom);
            for (int start : new int[]{0,pass.length()-bottom.length()}) {
                int end = start == 0 ? top.length() : pass.length();
                pass.setSpan(new android.text.style.RelativeSizeSpan(.68f),start,end,33);
                pass.setSpan(new android.text.style.TypefaceSpan("monospace"),start,end,33);
                pass.setSpan(new android.text.style.ForegroundColorSpan(0xffffbe8b),start,end,33);
            }
            character.setText(pass);
        } else character.setText(label);
        character.setOnClickListener(v -> new AlertDialog.Builder(host)
                .setTitle("Equip a title")
                .setSingleChoiceItems(titles.toArray(new String[0]), titles.indexOf(selected), (dialog, index) -> {
                    prefs.edit().putString("title", titles.get(index)).apply();
                    dialog.dismiss();
                    show(host, xp);
                }).setNeutralButton("Skills", (d, w) ->
                        host.startActivity(new Intent(host, SkillsActivity.class)))
                .setNegativeButton(android.R.string.cancel, null).show());

        long now = System.currentTimeMillis();
        long today = LocalDate.now().toEpochDay();
        int candidate = -1;
        boolean promotion = false;
        for (int i = 0; i < Atlas.NAMES.length; i++) {
            long due = SkillStore.due(host, i);
            if (due > 0 && due <= now) {
                candidate = i;
                promotion = true;
                break;
            }
            long last = SkillStore.last(host, i);
            if (candidate < 0 && last > 0 && now - last >= TimeUnit.DAYS.toMillis(21)
                    && today - prefs.getLong("last_prompt", -30) >= 3) {
                candidate = i;
            }
        }
        Button recall = host.findViewById(R.id.recall_skill);
        recall.setVisibility(candidate < 0 ? View.GONE : View.VISIBLE);
        if (candidate < 0) return;
        int skill = candidate;
        String prompt = (promotion ? "Retention check due · " : "Quick refresher · ") + Atlas.NAMES[skill];
        recall.setText(prompt);
        recall.setOnClickListener(v -> {
            prefs.edit().putLong("last_prompt", today).apply();
            recall.setVisibility(View.GONE);
            SkillExam.open(host, skill, () -> show(host, xp));
        });
    }
}
