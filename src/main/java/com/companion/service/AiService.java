package com.companion.service;

import com.companion.model.AiProviderConfig;
import com.companion.model.ChatMessage;
import com.companion.model.ChatMessage.Role;
import okhttp3.*;
import com.google.gson.*;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * AI 对话服务 — 支持多厂商 API 的统一 HttpClient 实现
 *
 * 支持的 API 类型：
 *   - openai   : OpenAI Chat Completions (也兼容 DeepSeek / 硅基流动 / 通义千问等)
 *   - claude   : Anthropic Messages API
 *   - ollama   : Ollama 本地 API
 *   - custom   : 通用 OpenAI 兼容格式
 */
public class AiService {

    private final OkHttpClient http = new OkHttpClient.Builder()
            .connectTimeout(30, java.util.concurrent.TimeUnit.SECONDS)
            .readTimeout(120, java.util.concurrent.TimeUnit.SECONDS)
            .writeTimeout(30, java.util.concurrent.TimeUnit.SECONDS)
            .build();

    private final Gson gson = new GsonBuilder().create();

    /**
     * 获取模型列表
     * @return 模型 ID 列表，失败返回空列表
     */
    public List<String> fetchModels(AiProviderConfig cfg) throws IOException {
        return switch (cfg.getApiType()) {
            case "ollama" -> fetchOllamaModels(cfg);
            case "claude" -> fetchClaudeModels(cfg);
            default -> fetchOpenAiCompatibleModels(cfg);
        };
    }

    // --- 模型列表获取 ---

    private List<String> fetchOpenAiCompatibleModels(AiProviderConfig cfg) throws IOException {
        // OpenAI / DeepSeek / 硅基流动 等都兼容 /v1/models
        String baseUrl = cfg.getApiUrl();
        // 从 chat/completions URL 推导 models URL
        String modelsUrl;
        if (baseUrl.endsWith("/chat/completions")) {
            modelsUrl = baseUrl.replace("/chat/completions", "/models");
        } else if (baseUrl.endsWith("/v1/chat/completions")) {
            modelsUrl = baseUrl.replace("/v1/chat/completions", "/v1/models");
        } else {
            // 尝试拼接
            modelsUrl = baseUrl.replaceAll("/chat/completions/?$", "") + "/models";
            if (!modelsUrl.endsWith("/models")) {
                modelsUrl = modelsUrl.replaceAll("/$", "") + "/models";
            }
        }

        Request.Builder reqBuilder = new Request.Builder().url(modelsUrl).get();
        String key = cfg.getApiKey();
        if (key != null && !key.isBlank()) {
            reqBuilder.header("Authorization", "Bearer " + key);
        }

        try (Response response = http.newCall(reqBuilder.build()).execute()) {
            if (!response.isSuccessful()) return List.of();
            String body = response.body() != null ? response.body().string() : "";
            JsonObject json = gson.fromJson(body, JsonObject.class);
            List<String> models = new ArrayList<>();
            if (json.has("data")) {
                JsonArray data = json.getAsJsonArray("data");
                for (JsonElement e : data) {
                    JsonObject obj = e.getAsJsonObject();
                    if (obj.has("id")) models.add(obj.get("id").getAsString());
                }
            }
            models.sort(String::compareToIgnoreCase);
            return models;
        } catch (Exception e) {
            return List.of();
        }
    }

    private List<String> fetchClaudeModels(AiProviderConfig cfg) throws IOException {
        // Anthropic 没有公开的 list models API，返回常用模型
        return List.of(
                "claude-opus-4-8",
                "claude-sonnet-5-20250915",
                "claude-fable-5",
                "claude-haiku-4-5-20251001"
        );
    }

    private List<String> fetchOllamaModels(AiProviderConfig cfg) throws IOException {
        String baseUrl = cfg.getApiUrl();
        String tagsUrl;
        if (baseUrl.endsWith("/api/chat")) {
            tagsUrl = baseUrl.replace("/api/chat", "/api/tags");
        } else {
            tagsUrl = baseUrl.replaceAll("/api/chat/?$", "") + "/api/tags";
        }

        Request.Builder reqBuilder = new Request.Builder().url(tagsUrl).get();

        try (Response response = http.newCall(reqBuilder.build()).execute()) {
            if (!response.isSuccessful()) return List.of();
            String body = response.body() != null ? response.body().string() : "";
            JsonObject json = gson.fromJson(body, JsonObject.class);
            List<String> models = new ArrayList<>();
            if (json.has("models")) {
                JsonArray arr = json.getAsJsonArray("models");
                for (JsonElement e : arr) {
                    JsonObject obj = e.getAsJsonObject();
                    if (obj.has("name")) models.add(obj.get("name").getAsString());
                    else if (obj.has("model")) models.add(obj.get("model").getAsString());
                }
            }
            models.sort(String::compareToIgnoreCase);
            return models;
        } catch (Exception e) {
            return List.of();
        }
    }

    // ======================== 对话方法 ========================
    public ChatMessage chat(AiProviderConfig cfg, List<ChatMessage> history, String userInput)
            throws IOException {
        return chat(cfg, history, userInput, null);
    }

    /**
     * 支持流式回调的对话
     * @param onChunk 每收到一段文本就回调；传 null 表示非流式
     */
    public ChatMessage chat(AiProviderConfig cfg, List<ChatMessage> history, String userInput,
                            Consumer<String> onChunk) throws IOException {
        return switch (cfg.getApiType()) {
            case "claude" -> chatClaude(cfg, history, userInput, onChunk);
            case "ollama" -> chatOllama(cfg, history, userInput, onChunk);
            default -> chatOpenAiCompatible(cfg, history, userInput, onChunk);
        };
    }

    // --- OpenAI 兼容格式 (OpenAI / DeepSeek / 硅基流动 / 通义千问 / 自定义) ---

    private ChatMessage chatOpenAiCompatible(AiProviderConfig cfg, List<ChatMessage> history,
                                              String userInput, Consumer<String> onChunk)
            throws IOException {
        JsonArray messages = new JsonArray();
        // system
        if (cfg.getSystemPrompt() != null && !cfg.getSystemPrompt().isBlank()) {
            JsonObject sys = new JsonObject();
            sys.addProperty("role", "system");
            sys.addProperty("content", cfg.getSystemPrompt());
            messages.add(sys);
        }
        // history (最多保留最近 20 条)
        int start = Math.max(0, history.size() - 20);
        for (int i = start; i < history.size(); i++) {
            ChatMessage m = history.get(i);
            JsonObject obj = new JsonObject();
            obj.addProperty("role", m.getRole() == Role.USER ? "user" : "assistant");
            obj.addProperty("content", m.getContent());
            messages.add(obj);
        }
        // current user input
        JsonObject userObj = new JsonObject();
        userObj.addProperty("role", "user");
        userObj.addProperty("content", userInput);
        messages.add(userObj);

        JsonObject body = new JsonObject();
        body.addProperty("model", cfg.getModel());
        body.add("messages", messages);
        body.addProperty("stream", onChunk != null);

        return doRequest(cfg, body, onChunk);
    }

    // --- Anthropic Claude ---

    private ChatMessage chatClaude(AiProviderConfig cfg, List<ChatMessage> history,
                                    String userInput, Consumer<String> onChunk)
            throws IOException {
        JsonArray messages = new JsonArray();
        int start = Math.max(0, history.size() - 20);
        for (int i = start; i < history.size(); i++) {
            ChatMessage m = history.get(i);
            JsonObject obj = new JsonObject();
            obj.addProperty("role", m.getRole() == Role.USER ? "user" : "assistant");
            obj.addProperty("content", m.getContent());
            messages.add(obj);
        }
        // current
        JsonObject userObj = new JsonObject();
        userObj.addProperty("role", "user");
        userObj.addProperty("content", userInput);
        messages.add(userObj);

        JsonObject body = new JsonObject();
        body.addProperty("model", cfg.getModel());
        body.addProperty("max_tokens", 4096);
        body.add("messages", messages);
        body.addProperty("stream", onChunk != null);
        if (cfg.getSystemPrompt() != null && !cfg.getSystemPrompt().isBlank()) {
            body.addProperty("system", cfg.getSystemPrompt());
        }

        return doRequest(cfg, body, onChunk);
    }

    // --- Ollama ---

    private ChatMessage chatOllama(AiProviderConfig cfg, List<ChatMessage> history,
                                    String userInput, Consumer<String> onChunk)
            throws IOException {
        // Ollama chat API
        JsonArray messages = new JsonArray();
        if (cfg.getSystemPrompt() != null && !cfg.getSystemPrompt().isBlank()) {
            JsonObject sys = new JsonObject();
            sys.addProperty("role", "system");
            sys.addProperty("content", cfg.getSystemPrompt());
            messages.add(sys);
        }
        int start = Math.max(0, history.size() - 20);
        for (int i = start; i < history.size(); i++) {
            ChatMessage m = history.get(i);
            JsonObject obj = new JsonObject();
            obj.addProperty("role", m.getRole() == Role.USER ? "user" : "assistant");
            obj.addProperty("content", m.getContent());
            messages.add(obj);
        }
        JsonObject userObj = new JsonObject();
        userObj.addProperty("role", "user");
        userObj.addProperty("content", userInput);
        messages.add(userObj);

        JsonObject body = new JsonObject();
        body.addProperty("model", cfg.getModel());
        body.add("messages", messages);
        body.addProperty("stream", onChunk != null);

        // Ollama 可能不支持 stream，如果不支持就回退
        return doRequest(cfg, body, onChunk);
    }

    // --- 通用 HTTP 请求 ---

    private ChatMessage doRequest(AiProviderConfig cfg, JsonObject body,
                                   Consumer<String> onChunk) throws IOException {
        String url = cfg.getApiUrl();
        Request.Builder reqBuilder = new Request.Builder()
                .url(url)
                .header("Content-Type", "application/json");

        // Auth header
        String key = cfg.getApiKey();
        if (key != null && !key.isBlank()) {
            if ("claude".equals(cfg.getApiType())) {
                reqBuilder.header("x-api-key", key);
                reqBuilder.header("anthropic-version", "2023-06-01");
            } else {
                reqBuilder.header("Authorization", "Bearer " + key);
            }
        }

        String bodyStr = gson.toJson(body);
        RequestBody reqBody = RequestBody.create(bodyStr, MediaType.get("application/json"));
        reqBuilder.post(reqBody);

        if (onChunk != null && body.has("stream") && body.get("stream").getAsBoolean()) {
            // Stream mode
            reqBuilder.header("Accept", "text/event-stream");
        }

        try (Response response = http.newCall(reqBuilder.build()).execute()) {
            if (!response.isSuccessful()) {
                String errBody = response.body() != null ? response.body().string() : "";
                return new ChatMessage(Role.ERROR,
                        "API 请求失败 [" + response.code() + "]: " + errBody.substring(0, Math.min(500, errBody.length())));
            }

            // 检测 Content-Type — 如果要求流式但并不返回 SSE，则回退非流式
            String contentType = response.header("Content-Type", "");
            if (onChunk != null && (contentType.contains("text/event-stream") || contentType.contains("application/x-ndjson"))) {
                return handleStream(response, onChunk);
            } else {
                // 回退：非流式（或流式不可用）统一用非流式解析
                ChatMessage result = handleNonStream(response);
                if (onChunk != null) {
                    onChunk.accept(result.getContent());
                }
                return result;
            }
        }
    }

    private ChatMessage handleNonStream(Response response) throws IOException {
        String respBody = response.body() != null ? response.body().string() : "";
        respBody = new String(respBody.getBytes(java.nio.charset.StandardCharsets.ISO_8859_1),
                java.nio.charset.StandardCharsets.UTF_8);
        try {
            JsonObject json = gson.fromJson(respBody, JsonObject.class);

            // OpenAI 兼容格式
            if (json.has("choices")) {
                JsonArray choices = json.getAsJsonArray("choices");
                if (choices.size() > 0) {
                    JsonObject first = choices.get(0).getAsJsonObject();
                    JsonObject msg = first.getAsJsonObject("message");
                    return new ChatMessage(Role.ASSISTANT, msg.get("content").getAsString());
                }
            }
            // Claude 格式
            if (json.has("content")) {
                JsonArray content = json.getAsJsonArray("content");
                if (content.size() > 0) {
                    return new ChatMessage(Role.ASSISTANT,
                            content.get(0).getAsJsonObject().get("text").getAsString());
                }
            }
            // Ollama 格式
            if (json.has("message")) {
                JsonObject msg = json.getAsJsonObject("message");
                return new ChatMessage(Role.ASSISTANT, msg.get("content").getAsString());
            }
            return new ChatMessage(Role.ERROR, "无法解析响应: " + respBody.substring(0, Math.min(500, respBody.length())));
        } catch (Exception e) {
            return new ChatMessage(Role.ERROR, "解析响应失败: " + e.getMessage());
        }
    }

    private ChatMessage handleStream(Response response, Consumer<String> onChunk) throws IOException {
        StringBuilder fullText = new StringBuilder();
        String line;
        java.io.BufferedReader reader = new java.io.BufferedReader(
                new java.io.InputStreamReader(response.body().byteStream(),
                        java.nio.charset.StandardCharsets.UTF_8));

        while ((line = reader.readLine()) != null) {
            if (line.isBlank()) continue;

            String data;
            if (line.startsWith("data: ")) {
                data = line.substring(6);        // SSE (OpenAI / Claude)
            } else if (line.startsWith("{")) {
                data = line;                      // NDJSON 裸 JSON 行 (Ollama)
            } else {
                continue;                         // 其它非数据行（event: / 空行等）跳过
            }
            if ("[DONE]".equals(data)) break;
            try {
                JsonObject json = gson.fromJson(data, JsonObject.class);
                String delta = null;

                // OpenAI 流式格式
                if (json.has("choices")) {
                    JsonArray choices = json.getAsJsonArray("choices");
                    if (choices.size() > 0) {
                        JsonObject choice = choices.get(0).getAsJsonObject();
                        if (choice.has("delta")) {
                            JsonObject deltaObj = choice.getAsJsonObject("delta");
                            if (deltaObj.has("content") && !deltaObj.get("content").isJsonNull()) {
                                delta = deltaObj.get("content").getAsString();
                            }
                        }
                    }
                }
                // Claude 流式 SSE
                if (delta == null && json.has("type")) {
                    String type = json.get("type").getAsString();
                    if ("content_block_delta".equals(type)) {
                        JsonObject d = json.getAsJsonObject("delta");
                        if (d != null && d.has("text")) delta = d.get("text").getAsString();
                    }
                }
                // Ollama 流式 NDJSON: {"message":{"content":"..."},"done":false}
                if (delta == null && json.has("message")) {
                    JsonObject msg = json.getAsJsonObject("message");
                    if (msg != null && msg.has("content") && !msg.get("content").isJsonNull()) {
                        delta = msg.get("content").getAsString();
                    }
                }

                if (delta != null && !delta.isEmpty()) {
                    fullText.append(delta);
                    onChunk.accept(delta);
                }

                // Ollama 完成标志
                if (json.has("done") && !json.get("done").isJsonNull()
                        && json.get("done").getAsBoolean()) {
                    break;
                }
            } catch (Exception ignored) { /* skip unparseable lines */ }
        }
        String result = fullText.toString();
        if (result.isEmpty()) {
            return new ChatMessage(Role.ERROR, "未收到有效响应");
        }
        return new ChatMessage(Role.ASSISTANT, result);
    }
}
