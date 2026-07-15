package com.companion.model;

/**
 * AI 提供商配置
 */
public class AiProviderConfig {
    private String providerName;    // 显示名：OpenAI / Claude / Ollama / DeepSeek / 自定义
    private String apiType;         // 类型标识：openai / claude / ollama / deepseek / custom
    private String apiUrl;          // API 地址
    private String apiKey;          // API Key / SK
    private String model;           // 模型名
    private String systemPrompt;    // 系统提示词

    public AiProviderConfig() {}

    public AiProviderConfig(String providerName, String apiType, String apiUrl,
                            String apiKey, String model, String systemPrompt) {
        this.providerName = providerName;
        this.apiType = apiType;
        this.apiUrl = apiUrl;
        this.apiKey = apiKey;
        this.model = model;
        this.systemPrompt = systemPrompt;
    }

    // region Getters & Setters
    public String getProviderName() { return providerName; }
    public void setProviderName(String providerName) { this.providerName = providerName; }

    public String getApiType() { return apiType; }
    public void setApiType(String apiType) { this.apiType = apiType; }

    public String getApiUrl() { return apiUrl; }
    public void setApiUrl(String apiUrl) { this.apiUrl = apiUrl; }

    public String getApiKey() { return apiKey; }
    public void setApiKey(String apiKey) { this.apiKey = apiKey; }

    public String getModel() { return model; }
    public void setModel(String model) { this.model = model; }

    public String getSystemPrompt() { return systemPrompt; }
    public void setSystemPrompt(String systemPrompt) { this.systemPrompt = systemPrompt; }
    // endregion
}
