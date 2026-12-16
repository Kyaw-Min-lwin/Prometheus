package com.kyawminlwin.prometheus;

import android.app.Application;
import android.content.SharedPreferences;

public final class PrometheusApp extends Application {
    @Override public void onCreate() {
        super.onCreate();
        seedProfile(getSharedPreferences("assistant", MODE_PRIVATE));
    }

    // Public GitHub bio and project summaries for this personal test build.
    static void seedProfile(SharedPreferences data) {
        if (data.getBoolean("profile_initialized", false)) {
            return;
        }
        SharedPreferences.Editor edit = data.edit();
        if (!data.contains("profile")) {
            edit.putString("profile", "I'm Kyaw Min Lwin, a UK-based computer science undergraduate. "
                    + "My final-year research explores using reinforcement learning to prepare quantum states "
                    + "with short circuits. I want to understand the mathematics behind machine learning "
                    + "and improve my backend engineering and system design skills. "
                    + "Plan around focused work blocks. Ask about today's commitments before scheduling.");
        }
        if (!data.contains("notes")) {
            edit.putString("notes", String.join("\n",
                    "My quantum project uses Qiskit for simulation and PyTorch for a Deep Q-Network.",
                    "When studying quantum computing, connect the maths to a small Python experiment.",
                    "For revision, use earlier mistakes to choose the next practice problem.",
                    "Break a large task into small steps with one clear starting action.",
                    "My engineering interests include Django, Flask, databases and algorithm optimisation."));
        }
        edit.putBoolean("profile_initialized", true).apply();
    }
}
