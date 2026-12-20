package tw.nekomimi.nekogram.llm.custom;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

import java.util.concurrent.TimeUnit;

import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;

/** Standalone OpenAI-compatible client for Telegram's Custom AI editor. */
public final class CustomAIClient {
    private static final MediaType JSON = MediaType.get("application/json; charset=utf-8");
    private static final OkHttpClient CLIENT = new OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(90, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .callTimeout(100, TimeUnit.SECONDS)
            .build();

    private CustomAIClient() {}

    public static String generate(String baseUrl, String apiKey, String model, String systemPrompt, String userPrompt) throws Exception {
        String base = trimSlash(baseUrl);
        if (base.isEmpty()) throw new IllegalArgumentException("Base URL is empty");
        if (apiKey == null || apiKey.trim().isEmpty()) throw new IllegalArgumentException("API key is not set");
        if (model == null || model.trim().isEmpty()) throw new IllegalArgumentException("Model is not set");

        JSONArray messages = new JSONArray();
        if (systemPrompt != null && !systemPrompt.trim().isEmpty()) {
            messages.put(new JSONObject().put("role", "system").put("content", systemPrompt));
        }
        messages.put(new JSONObject().put("role", "user").put("content", userPrompt));
        JSONObject payload = new JSONObject()
                .put("model", model.trim())
                .put("messages", messages);

        Request request = new Request.Builder()
                .url(base + "/chat/completions")
                .header("Authorization", "Bearer " + apiKey.trim())
                .header("Content-Type", "application/json")
                .post(RequestBody.create(payload.toString(), JSON))
                .build();

        try (Response response = CLIENT.newCall(request).execute()) {
            String body = response.body() == null ? "" : response.body().string();
            if (!response.isSuccessful()) {
                throw new IllegalStateException("HTTP " + response.code() + ": " + truncate(body));
            }
            JSONObject json = new JSONObject(body);
            JSONArray choices = json.optJSONArray("choices");
            if (choices == null || choices.length() == 0) throw new IllegalStateException("The provider returned no choices");
            JSONObject message = choices.getJSONObject(0).optJSONObject("message");
            if (message == null) throw new IllegalStateException("The provider returned an empty message");
            Object content = message.opt("content");
            String result;
            if (content instanceof String) {
                result = (String) content;
            } else if (content instanceof JSONArray) {
                StringBuilder builder = new StringBuilder();
                JSONArray parts = (JSONArray) content;
                for (int i = 0; i < parts.length(); i++) {
                    JSONObject part = parts.optJSONObject(i);
                    if (part != null && "text".equals(part.optString("type"))) {
                        if (builder.length() > 0) builder.append('\n');
                        builder.append(part.optString("text"));
                    }
                }
                result = builder.toString();
            } else {
                result = "";
            }
            if (result.trim().isEmpty()) throw new IllegalStateException("The provider returned empty content");
            return result.trim();
        }
    }

    public static List<String> fetchModels(String baseUrl, String apiKey) throws Exception {
        String base = trimSlash(baseUrl);
        if (base.isEmpty()) throw new IllegalArgumentException("Base URL is empty");
        Request.Builder builder = new Request.Builder().url(base + "/models").get();
        if (apiKey != null && !apiKey.trim().isEmpty()) builder.header("Authorization", "Bearer " + apiKey.trim());
        try (Response response = CLIENT.newCall(builder.build()).execute()) {
            String body = response.body() == null ? "" : response.body().string();
            if (!response.isSuccessful()) throw new IllegalStateException("HTTP " + response.code() + ": " + truncate(body));
            JSONObject json = new JSONObject(body);
            JSONArray data = json.optJSONArray("data");
            if (data == null) data = json.optJSONArray("models");
            List<String> models = new ArrayList<>();
            if (data != null) {
                for (int i = 0; i < data.length(); i++) {
                    JSONObject item = data.optJSONObject(i);
                    if (item == null) continue;
                    String id = item.optString("id", item.optString("name", "")).trim();
                    if (!id.isEmpty() && !models.contains(id)) models.add(id);
                }
            }
            if (models.isEmpty()) throw new IllegalStateException("No models were returned by this provider");
            java.util.Collections.sort(models, String.CASE_INSENSITIVE_ORDER);
            return models;
        }
    }

    private static String trimSlash(String value) {
        String result = value == null ? "" : value.trim();
        while (result.endsWith("/")) result = result.substring(0, result.length() - 1);
        return result;
    }

    private static String truncate(String value) {
        if (value == null) return "";
        return value.length() > 1500 ? value.substring(0, 1500) + "…" : value;
    }
}
