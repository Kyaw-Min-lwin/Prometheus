package com.kyawminlwin.prometheus;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URL;
import java.nio.charset.StandardCharsets;

import javax.net.ssl.HttpsURLConnection;

final class OpenAiVerifier implements VerificationProvider {
    private final String key;
    private final String model;

    OpenAiVerifier(String key, String model) {
        this.key = key;
        this.model = model;
    }

    @Override
    public String requestBody(PlanStore.ScheduledTask claim) throws JSONException {
        JSONObject format = new JSONObject().put("type", "json_schema").put("name", "claim_review")
                .put("strict", true).put("schema", GeminiVerifier.schema());
        return new JSONObject().put("model", model).put("store", false)
                .put("instructions", GeminiVerifier.INSTRUCTIONS)
                .put("input", GeminiVerifier.evidence(claim).toString())
                .put("max_output_tokens", 2048).put("text", new JSONObject().put("format", format))
                .toString();
    }

    @Override
    public ClaimDecision verify(String body, PlanStore.ScheduledTask claim) throws IOException, JSONException {
        URL endpoint = new URL("https://api.openai.com/v1/responses");
        HttpsURLConnection connection = (HttpsURLConnection) endpoint.openConnection();
        try {
            connection.setInstanceFollowRedirects(false);
            connection.setRequestMethod("POST");
            connection.setConnectTimeout(15_000);
            connection.setReadTimeout(45_000);
            connection.setDoOutput(true);
            connection.setRequestProperty("Content-Type", "application/json; charset=utf-8");
            connection.setRequestProperty("Authorization", "Bearer " + key);
            try (OutputStream output = connection.getOutputStream()) {
                output.write(body.getBytes(StandardCharsets.UTF_8));
            }
            int status = connection.getResponseCode();
            if (status != 200) {
                return ClaimDecision.error("OpenAI returned HTTP " + status + ". The claim is still pending.");
            }
            try (InputStream input = connection.getInputStream()) {
                ByteArrayOutputStream bytes = new ByteArrayOutputStream();
                byte[] chunk = new byte[4096];
                int count;
                while ((count = input.read(chunk)) != -1) {
                    if (bytes.size() + count > 65_536) {
                        throw new IOException("Response exceeded limit");
                    }
                    bytes.write(chunk, 0, count);
                }
                return parse(new JSONObject(new String(bytes.toByteArray(), StandardCharsets.UTF_8)), claim);
            }
        } finally {
            connection.disconnect();
        }
    }

    static ClaimDecision parse(JSONObject response, PlanStore.ScheduledTask claim) throws JSONException {
        if (!"completed".equals(response.optString("status"))) {
            return ClaimDecision.error("OpenAI did not complete the review. The claim is still pending.");
        }
        JSONArray items = response.getJSONArray("output");
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < items.length(); i++) {
            JSONObject item = items.getJSONObject(i);
            if (!"message".equals(item.optString("type"))) {
                continue;
            }
            JSONArray content = item.getJSONArray("content");
            for (int j = 0; j < content.length(); j++) {
                JSONObject part = content.getJSONObject(j);
                if ("refusal".equals(part.optString("type"))) {
                    return ClaimDecision.error("OpenAI declined the review. The claim is still pending.");
                }
                if ("output_text".equals(part.optString("type"))) {
                    text.append(part.getString("text"));
                }
            }
        }
        return ClaimDecision.parse(new JSONObject(text.toString()), claim);
    }
}
