package com.kyawminlwin.prometheus;

import android.content.Context;
import android.content.SharedPreferences;

enum ReviewEngine {
    GEMINI("Gemini", GeminiVerifier.MODEL),
    OPEN_AI("OpenAI", "gpt-6-luna");

    final String label;
    private final String defaultModel;

    ReviewEngine(String label, String defaultModel) {
        this.label = label;
        this.defaultModel = defaultModel;
    }

    private static SharedPreferences settings(Context context) {
        return context.getSharedPreferences("review_settings", Context.MODE_PRIVATE);
    }

    static ReviewEngine selected(Context context) {
        return OPEN_AI.name().equals(settings(context).getString("provider", "")) ? OPEN_AI : GEMINI;
    }

    static ReviewEngine chat(Context c) {
        return valueOf(settings(c).getString("chat_provider",selected(c).name()));
    }

    String chatModel(Context c) {
        return settings(c).getString(name()+"_chat",model(c));
    }

    void selectChat(Context c,String id) {
        settings(c).edit().putString("chat_provider",name()).putString(name()+"_chat",id).apply();
    }

    String model(Context context) {
        return settings(context).getString(name() + "_model", defaultModel);
    }

    static boolean validModel(String text) {
        return text.matches("[A-Za-z0-9][A-Za-z0-9_.-]{0,79}");
    }

    String parseKey(String text) {
        if (this == GEMINI) {
            return ProviderKey.parsePasted(text);
        }
        String value = text.trim();
        if (!value.matches("sk-[A-Za-z0-9_-]{16,512}")) {
            throw new IllegalArgumentException("Invalid API key format");
        }
        return value;
    }

    void select(Context context, String model) {
        if (!settings(context).contains("chat_provider")) chat(context).selectChat(context,chat(context).chatModel(context));
        settings(context).edit().putString(name() + "_model", model).putString("provider", name()).apply();
    }

    VerificationProvider verifier(Context context, String key) {
        return this == GEMINI ? new GeminiVerifier(key, model(context)) : new OpenAiVerifier(key, model(context));
    }
}
