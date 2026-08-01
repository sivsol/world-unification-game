package com.wugame.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * AI 事件文案配置（对应 Node 版 server/config/env.js 的 AI 部分）。
 * 全部从环境变量读取，与 Node 版保持一致的键名。
 */
@Component
public class AiConfig {

    /** 是否启用 AI 文案（默认启用） */
    @Value("${AI_EVENT_TEXT_ENABLED:true}")
    private boolean textEnabled;

    /** Base URL，如 https://api.openai.com/v1、http://localhost:11434 */
    @Value("${OPENAI_BASE_URL:https://api.openai.com/v1}")
    private String baseUrl;

    /** 模型名 */
    @Value("${OPENAI_MODEL:}")
    private String model;

    /** API Key 环境变量名（OLLAMA_API_KEY / DASHSCOPE_API_KEY / OPENAI_API_KEY） */
    @Value("${AI_EVENT_API_KEY_ENV:}")
    private String apiKeyEnv;

    /** 是否强制要求 API Key */
    @Value("${AI_EVENT_REQUIRES_API_KEY:}")
    private String requiresApiKeyRaw;

    /** API 模式：chat / responses */
    @Value("${AI_EVENT_API_MODE:}")
    private String apiModeRaw;

    /** 服务商：openai / dashscope / ollama */
    @Value("${AI_EVENT_PROVIDER:}")
    private String providerRaw;

    /** 文案超时（毫秒） */
    @Value("${AI_EVENT_TEXT_TIMEOUT_MS:12000}")
    private long textTimeoutMs;

    /** 连通测试超时（毫秒） */
    @Value("${AI_EVENT_TEST_TIMEOUT_MS:30000}")
    private long testTimeoutMs;

    private static final String DEFAULT_OLLAMA_MODEL = "qwen3.5:4b";
    private static final String DEFAULT_DASHSCOPE_MODEL = "qwen3.6-flash";
    private static final String DEFAULT_OPENAI_MODEL = "gpt-4.1-mini";

    /** 是否启用 AI 文案 */
    public boolean isTextEnabled() {
        return textEnabled;
    }

    /** 当前生效的服务商 */
    public String provider() {
        if (providerRaw != null && !providerRaw.isBlank()) return providerRaw.trim();
        return inferProvider(baseUrl);
    }

    /** API 模式（chat/responses） */
    public String apiMode() {
        if (apiModeRaw != null && !apiModeRaw.isBlank()) {
            String mode = apiModeRaw.trim().toLowerCase();
            if (mode.contains("chat")) return "chat";
            return "responses";
        }
        return inferApiMode(baseUrl);
    }

    /** API Key 环境变量名 */
    public String apiKeyEnvName() {
        if (apiKeyEnv != null && !apiKeyEnv.isBlank()) return apiKeyEnv.trim();
        return inferApiKeyEnv(baseUrl);
    }

    /** 实际 API Key 值 */
    public String apiKey() {
        String value = System.getenv(apiKeyEnvName());
        return value == null ? "" : value;
    }

    /** 是否要求 API Key */
    public boolean requiresApiKey() {
        if (requiresApiKeyRaw != null && !requiresApiKeyRaw.isBlank()) {
            return !"false".equalsIgnoreCase(requiresApiKeyRaw.trim());
        }
        return inferRequiresApiKey(baseUrl);
    }

    /** 模型名 */
    public String model() {
        if (model != null && !model.isBlank()) return model.trim();
        return inferDefaultModel(baseUrl);
    }

    /** Base URL（去掉末尾斜杠） */
    public String baseUrl() {
        return (baseUrl == null ? "https://api.openai.com/v1" : baseUrl).replaceAll("/+$", "");
    }

    public long textTimeoutMs() {
        return Math.max(1000, Math.min(30000, textTimeoutMs));
    }

    public long testTimeoutMs() {
        return Math.max(3000, Math.min(60000, testTimeoutMs));
    }

    /** 是否已配置（能调用 AI） */
    public boolean isConfigured() {
        return textEnabled && !model().isBlank() && (!requiresApiKey() || !apiKey().isBlank());
    }

    /** 计算请求端点（对应 getAiEndpoint） */
    public String endpoint() {
        String base = baseUrl();
        if ("ollama".equals(provider())) {
            return base.replaceAll("/v1$", "") + "/api/chat";
        }
        return base + ("chat".equals(apiMode()) ? "/chat/completions" : "/responses");
    }

    private static String inferProvider(String base) {
        if (isOllamaBaseUrl(base)) return "ollama";
        return isDashScopeBaseUrl(base) ? "dashscope" : "openai";
    }

    private static String inferApiMode(String base) {
        return isDashScopeBaseUrl(base) || isOllamaBaseUrl(base) ? "chat" : "responses";
    }

    private static String inferApiKeyEnv(String base) {
        if (isOllamaBaseUrl(base)) return "OLLAMA_API_KEY";
        return isDashScopeBaseUrl(base) ? "DASHSCOPE_API_KEY" : "OPENAI_API_KEY";
    }

    private static String inferDefaultModel(String base) {
        if (isOllamaBaseUrl(base)) return DEFAULT_OLLAMA_MODEL;
        return isDashScopeBaseUrl(base) ? DEFAULT_DASHSCOPE_MODEL : DEFAULT_OPENAI_MODEL;
    }

    private static boolean inferRequiresApiKey(String base) {
        return !isOllamaBaseUrl(base);
    }

    private static boolean isDashScopeBaseUrl(String base) {
        return base != null && (base.contains("dashscope") || base.contains("aliyuncs.com"));
    }

    private static boolean isOllamaBaseUrl(String base) {
        return base != null && (base.contains("localhost") || base.contains("127.0.0.1") || base.contains("ollama"))
                && base.contains("11434");
    }
}
