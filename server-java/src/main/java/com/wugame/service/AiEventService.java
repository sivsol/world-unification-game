package com.wugame.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.wugame.config.AiConfig;
import org.springframework.stereotype.Service;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * AI 事件文案生成服务（对应 Node 版 server/services/aiEventService.js）。
 *
 * 设计要点：
 * - AI 只负责生成展示文案（title/description/publicText/resultText），游戏数值始终由本地规则结算；
 * - 未配置、请求失败、返回异常时一律降级到本地兜底文案库，绝不影响游戏运行；
 * - 兼容 OpenAI Responses API、Chat Completions、Ollama /api/chat 三类接口。
 */
@Service
public class AiEventService {

    private final AiConfig config;
    private final ObjectMapper objectMapper = new ObjectMapper();
    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(5))
            .build();

    public AiEventService(AiConfig config) {
        this.config = config;
    }

    /**
     * 生成 AI 事件文案（对应 generateAiEventText）。
     * 返回 {provider, reason?, title, description, publicText, resultText}。
     */
    public Map<String, Object> generateEventText(Map<String, Object> seed) {
        Map<String, Object> fallback = createFallbackEventText(seed);
        Map<String, Object> result = new LinkedHashMap<>();

        if (!config.isTextEnabled()) {
            result.put("provider", "local-fallback");
            result.put("reason", "AI_EVENT_TEXT_ENABLED=false，已使用本地兜底文案。");
            result.putAll(fallback);
            return result;
        }
        if (!config.isConfigured()) {
            result.put("provider", "local-fallback");
            result.put("reason", "未配置 " + config.apiKeyEnvName() + " 或 OPENAI_MODEL，已使用本地兜底文案。");
            result.putAll(fallback);
            return result;
        }

        try {
            Map<String, Object> aiResult = requestAiEventText(seed, fallback, config.textTimeoutMs(), 420);
            result.put("provider", config.provider());
            result.putAll(aiResult);
            return result;
        } catch (Exception e) {
            result.put("provider", "local-fallback");
            result.put("reason", "AI 文案生成失败，已使用本地兜底：" + e.getMessage());
            result.putAll(fallback);
            return result;
        }
    }

    /** 获取 AI 状态（对应 getAiEventStatus） */
    public Map<String, Object> getStatus() {
        Map<String, Object> status = new LinkedHashMap<>();
        boolean hasKey = !config.apiKey().isBlank();
        boolean hasModel = !config.model().isBlank();
        boolean configured = config.isConfigured();

        status.put("enabled", config.isTextEnabled());
        status.put("configured", configured);
        status.put("hasApiKey", hasKey);
        status.put("hasModel", hasModel);
        status.put("providerName", config.provider());
        status.put("apiMode", config.apiMode());
        status.put("apiKeyEnv", config.apiKeyEnvName());
        status.put("requiresApiKey", config.requiresApiKey());
        status.put("model", config.model());
        status.put("timeoutMs", config.textTimeoutMs());
        status.put("testTimeoutMs", config.testTimeoutMs());
        status.put("provider", configured ? config.provider() : "local-fallback");
        status.put("endpoint", config.endpoint());
        return status;
    }

    /** 连通测试（对应 testAiEventConnection） */
    public Map<String, Object> testConnection() {
        Map<String, Object> status = getStatus();
        if (!config.isTextEnabled()) {
            status.put("connected", false);
            status.put("message", "AI_EVENT_TEXT_ENABLED=false，当前不会调用 AI。");
            return status;
        }
        if (config.requiresApiKey() && config.apiKey().isBlank()) {
            status.put("connected", false);
            status.put("message", "未配置 " + config.apiKeyEnvName() + "，当前不会调用 AI 接口。");
            return status;
        }
        if (config.model().isBlank()) {
            status.put("connected", false);
            status.put("message", "未配置 OPENAI_MODEL，当前不会调用 AI。");
            return status;
        }

        long startedAt = System.currentTimeMillis();
        Map<String, Object> fallback = createFallbackEventText(Map.of(
                "nationName", "魔王城",
                "effect", "demonMuster",
                "nodeName", "魔王城"
        ));
        try {
            Map<String, Object> seed = new LinkedHashMap<>();
            seed.put("language", "zh-CN");
            seed.put("game", "那就战！世界统一模拟器");
            seed.put("title", "AI 接口连通测试");
            seed.put("effect", "demonMuster");
            seed.put("nationName", "魔王城");
            seed.put("nodeName", "魔王城");
            seed.put("worldRules", java.util.List.of("这是一次连接测试，只需要返回事件文案，不改变任何游戏状态。"));

            Map<String, Object> eventText = requestAiEventText(seed, fallback, config.testTimeoutMs(), 240);
            status.put("connected", true);
            status.put("latencyMs", System.currentTimeMillis() - startedAt);
            status.put("message", config.provider() + " 接口连接成功，事件文案会优先使用 AI 生成。");
            status.put("eventText", eventText);
            return status;
        } catch (Exception e) {
            status.put("connected", false);
            status.put("latencyMs", System.currentTimeMillis() - startedAt);
            status.put("message", config.provider() + " 接口连接失败：" + e.getMessage());
            return status;
        }
    }

    // ==================== 请求逻辑 ====================

    private Map<String, Object> requestAiEventText(Map<String, Object> seed, Map<String, Object> fallback,
                                                   long timeoutMs, int maxOutputTokens) throws Exception {
        String endpoint = config.endpoint();
        String systemPrompt = "你是幻想策略游戏的事件文案生成器。只生成合理、克制、符合世界观的事件文本；不得改变数值；不得直接导致国家灭亡、城市易主或路线强制改变。";
        String userPrompt = buildUserPrompt(seed, maxOutputTokens);

        HttpRequest.BodyPublisher bodyPublisher = HttpRequest.BodyPublishers.ofString(
                buildRequestBody(systemPrompt, userPrompt, maxOutputTokens));

        HttpRequest.Builder builder = HttpRequest.newBuilder()
                .uri(URI.create(endpoint))
                .timeout(Duration.ofMillis(timeoutMs))
                .header("Content-Type", "application/json");
        if (!config.apiKey().isBlank()) {
            builder.header("Authorization", "Bearer " + config.apiKey());
        }

        HttpResponse<String> response = httpClient.send(builder.POST(bodyPublisher).build(),
                HttpResponse.BodyHandlers.ofString());

        if (response.statusCode() < 200 || response.statusCode() >= 300) {
            throw new IllegalStateException("AI API " + response.statusCode() + "：" + extractError(response.body()));
        }

        String text = extractOutputText(response.body());
        if (text == null || text.isBlank()) {
            throw new IllegalStateException("AI 返回内容为空。");
        }
        return sanitizeEventText(parseEventTextJson(text), fallback);
    }

    private String buildUserPrompt(Map<String, Object> seed, int maxOutputTokens) {
        StringBuilder sb = new StringBuilder();
        if ("ollama".equals(config.provider())) sb.append("/no_think\n");
        sb.append("请根据下面的事件上下文生成中文事件文案。\n");
        sb.append("边界：AI 只负责文案，不负责数值；不要新增任何实际效果；不要让国家直接灭亡、城池直接易主或路线强制改变。\n");
        sb.append("风格：符合国家种族、AI 性格、当前世界路线和事件类型；描述要克制可信，像策略游戏事件日志。\n");
        sb.append("必须只输出一个 JSON 对象，不要输出 Markdown，不要输出额外解释。\n");
        sb.append("JSON 字段必须为：title, description, publicText, resultText。\n");
        sb.append("字段要求：title 是 2-12 个汉字的事件名；description 是具体情报描述；publicText 是玩家能看到的公开消息；resultText 是简短结算结果。\n");
        sb.append("示例 title：粮仓调度、边境戒严、深渊整编、古林仪式。\n");
        sb.append(toJson(seed));
        return sb.toString();
    }

    private String buildRequestBody(String systemPrompt, String userPrompt, int maxOutputTokens) throws Exception {
        String provider = config.provider();
        ObjectNode root = objectMapper.createObjectNode();

        if ("ollama".equals(provider)) {
            root.put("model", config.model());
            root.put("stream", false);
            root.put("think", false);
            root.put("format", "json");
            ObjectNode options = objectMapper.createObjectNode();
            options.put("num_predict", maxOutputTokens);
            options.put("temperature", 0.35);
            root.set("options", options);
            root.set("messages", messagesNode(systemPrompt, userPrompt));
            return objectMapper.writeValueAsString(root);
        }

        if ("chat".equals(config.apiMode())) {
            root.put("model", config.model());
            root.put("max_tokens", maxOutputTokens);
            root.putObject("response_format").put("type", "json_object");
            if ("ollama".equals(provider)) root.put("think", false);
            root.set("messages", messagesNode(systemPrompt, userPrompt));
            return objectMapper.writeValueAsString(root);
        }

        // Responses API
        root.put("model", config.model());
        root.put("max_output_tokens", maxOutputTokens);
        root.put("store", false);
        root.set("input", messagesNode(systemPrompt, userPrompt));
        ObjectNode text = objectMapper.createObjectNode();
        ObjectNode format = objectMapper.createObjectNode();
        format.put("type", "json_schema");
        format.put("name", "game_event_text");
        format.put("strict", true);
        format.set("schema", eventTextSchema());
        text.set("format", format);
        root.set("text", text);
        return objectMapper.writeValueAsString(root);
    }

    private com.fasterxml.jackson.databind.node.ArrayNode messagesNode(String systemPrompt, String userPrompt) {
        var array = objectMapper.createArrayNode();
        array.addObject().put("role", "system").put("content", systemPrompt);
        array.addObject().put("role", "user").put("content", userPrompt);
        return array;
    }

    private ObjectNode eventTextSchema() {
        ObjectNode schema = objectMapper.createObjectNode();
        schema.put("type", "object");
        schema.put("additionalProperties", false);
        schema.set("required", objectMapper.createArrayNode()
                .add("title").add("description").add("publicText").add("resultText"));
        ObjectNode properties = schema.putObject("properties");
        properties.putObject("title").put("type", "string");
        properties.putObject("description").put("type", "string");
        properties.putObject("publicText").put("type", "string");
        properties.putObject("resultText").put("type", "string");
        return schema;
    }

    private String extractOutputText(String body) throws Exception {
        JsonNode root = objectMapper.readTree(body);
        if (root.path("output_text").isTextual()) return root.path("output_text").asText();
        if (root.path("message").path("content").isTextual()) return root.path("message").path("content").asText();
        JsonNode choices = root.path("choices");
        if (choices.isArray() && !choices.isEmpty() && choices.get(0).path("message").path("content").isTextual()) {
            return choices.get(0).path("message").path("content").asText();
        }
        JsonNode output = root.path("output");
        if (output.isArray()) {
            StringBuilder sb = new StringBuilder();
            for (JsonNode item : output) {
                JsonNode content = item.path("content");
                if (content.isArray()) {
                    for (JsonNode c : content) {
                        if ("output_text".equals(c.path("type").asText())) {
                            sb.append(c.path("text").asText());
                        }
                    }
                }
            }
            return sb.toString();
        }
        return "";
    }

    private String extractError(String body) {
        try {
            JsonNode root = objectMapper.readTree(body);
            return root.path("error").path("message").asText("请求失败");
        } catch (Exception e) {
            return "请求失败";
        }
    }

    private Map<String, Object> parseEventTextJson(String text) {
        String trimmed = text.trim().replaceAll("^```(?:json)?\\s*", "").replaceAll("\\s*```$", "");
        try {
            return objectMapper.readValue(trimmed, objectMapper.getTypeFactory()
                    .constructMapType(LinkedHashMap.class, String.class, Object.class));
        } catch (Exception e) {
            int start = trimmed.indexOf('{');
            int end = trimmed.lastIndexOf('}');
            if (start >= 0 && end > start) {
                try {
                    return objectMapper.readValue(trimmed.substring(start, end + 1), objectMapper.getTypeFactory()
                            .constructMapType(LinkedHashMap.class, String.class, Object.class));
                } catch (Exception e2) {
                    throw new IllegalStateException("AI 返回内容不是合法 JSON。");
                }
            }
            throw new IllegalStateException("AI 返回内容不是合法 JSON。");
        }
    }

    private Map<String, Object> sanitizeEventText(Map<String, Object> value, Map<String, Object> fallback) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("title", trimText(value.get("title"), (String) fallback.get("title"), 28));
        result.put("description", trimText(value.get("description"), (String) fallback.get("description"), 220));
        result.put("publicText", trimText(value.get("publicText"), (String) fallback.get("publicText"), 120));
        result.put("resultText", trimText(value.get("resultText"), (String) fallback.get("resultText"), 120));
        return result;
    }

    private String trimText(Object value, String fallback, int maxLength) {
        String text = String.valueOf(value == null ? (fallback == null ? "" : fallback) : value)
                .replaceAll("\\s+", " ").trim();
        if (text.length() > maxLength) {
            return text.substring(0, maxLength) + "…";
        }
        return text;
    }

    private String toJson(Map<String, Object> map) {
        try {
            return objectMapper.writeValueAsString(map);
        } catch (Exception e) {
            return "{}";
        }
    }

    // ==================== 本地兜底文案库 ====================

    private Map<String, Object> createFallbackEventText(Map<String, Object> seed) {
        String nationName = str(seed.get("nationName"), "未知势力");
        String effect = str(seed.get("effect"), "unknown");
        String nodeName = str(seed.get("nodeName"), "核心地区");
        String title = str(seed.get("title"), "边境传闻");

        Map<String, Map<String, String>> detailMap = new LinkedHashMap<>();
        detailMap.put("aiGranaryRelief", Map.of(
                "title", "粮仓紧急调度",
                "description", nationName + "的粮食储备承压，执政者临时抽调国库资金，在" + nodeName + "补充粮仓并安抚民众。",
                "publicText", nationName + "开始调拨粮仓，短期饥荒风险有所下降。",
                "resultText", "粮食得到补充，但国库被消耗，稳定和民心小幅回升。"));
        detailMap.put("aiCivilUnrest", Map.of(
                "title", "地方议事厅骚动",
                "description", nationName + "的低稳定地区出现抗议与逃散，" + nodeName + "的守备被迫介入维持秩序。",
                "publicText", nationName + "内部出现骚动，地方秩序受到冲击。",
                "resultText", "金币和人口出现损失，稳定与幸福下降，战争疲劳增加。"));
        detailMap.put("aiBorderLockdown", Map.of(
                "title", "边境戒严令",
                "description", nationName + "在" + nodeName + "发布戒严令，巡逻队封锁道路，城防工匠加固哨塔。",
                "publicText", nationName + "加强了" + nodeName + "的边境戒备。",
                "resultText", "消耗金币后，目标城池警戒与防御提高，民众压力略增。"));
        detailMap.put("aiTradeBoom", Map.of(
                "title", "跨境商路繁荣",
                "description", nationName + "的商队重新活跃，货车与粮袋沿道路进入" + nodeName + "，市场税收明显增加。",
                "publicText", nationName + "近期贸易活跃，国库收入有所增加。",
                "resultText", "金币和粮食增加，外交影响力略微提高。"));
        detailMap.put("aiRecruitmentDrive", Map.of(
                "title", "征兵名册扩编",
                "description", nationName + "开始扩充征兵名册，年轻人被编入训练营，粮仓也随军需调拨而减少。",
                "publicText", nationName + "正在扩充军队，边境军力有所增长。",
                "resultText", "军队人数增加并消耗粮食，士气提高，民心略受影响。"));
        detailMap.put("aiScholarCouncil", Map.of(
                "title", "学者议会开幕",
                "description", nationName + "召集学者、工匠与术士讨论发展路线，部分国库资金被投入研究机构。",
                "publicText", nationName + "的研究机构近期较为活跃。",
                "resultText", "消耗金币后获得知识，正在进行的研究可能被推进。"));
        detailMap.put("humanTradeCharter", Map.of(
                "title", "王都商约",
                "description", nationName + "由王都牵头修订商约，贵族与商会获得新的贸易许可，粮食与金币流入国库。",
                "publicText", nationName + "通过新商约扩大了贸易收益。",
                "resultText", "金币、粮食与外交影响力提高。"));
        detailMap.put("elfForestRite", Map.of(
                "title", "古林仪式",
                "description", nationName + "在古林深处举行仪式，精灵贤者引导魔力回流，林地警戒也随之提高。",
                "publicText", nationName + "的森林仪式增强了奥术储备。",
                "resultText", "知识与魔晶增加，幸福小幅提升，节点警戒略有提高。"));
        detailMap.put("beastClanMigration", Map.of(
                "title", "部族迁徙",
                "description", nationName + "接纳新的游牧部族，帐篷与兽栏在城外铺开，人口和兵源同步增长。",
                "publicText", nationName + "有新的部族加入，人口与兵源有所增长。",
                "resultText", "人口与军队增加，但粮食被消耗，稳定略受迁徙压力影响。"));
        detailMap.put("dwarfRuneForge", Map.of(
                "title", "符文锻炉",
                "description", nationName + "点燃符文锻炉，矿物被送入深炉，武器和护甲在锻锤声中出库。",
                "publicText", nationName + "的军工产出增强，装备储备上升。",
                "resultText", "消耗矿物后获得武器与护甲，士气提高。"));
        detailMap.put("holyPilgrimage", Map.of(
                "title", "圣谕巡礼",
                "description", nationName + "组织巡礼队带着圣徽穿越各城，信徒捐献让圣库与宗教影响同步扩大。",
                "publicText", nationName + "的朝圣活动扩大了宗教影响。",
                "resultText", "信仰与金币增加，稳定和外交影响力提高。"));
        detailMap.put("demonMuster", Map.of(
                "title", "深渊军团整编",
                "description", nationName + "的黑铁城门后传来战鼓，恶魔军团重新编队，矿物被铸成更适合远征的军备。",
                "publicText", "魔王城深处传出战鼓，恶魔军团规模继续扩大。",
                "resultText", "军队和驻军增加，矿物被消耗，士气提高。"));
        detailMap.put("demonMiasma", Map.of(
                "title", "魔瘴外溢",
                "description", nationName + "周边的魔瘴越过焦黑荒地，斥候报告邻近城池的守军已经提高警戒。",
                "publicText", "魔王城外的魔瘴变浓，邻近国家纷纷提高警戒。",
                "resultText", "魔王城军队与知识增加，邻近城池警戒上升，周边士气受压。"));

        Map<String, String> detail = detailMap.get(effect);
        if (detail != null) {
            Map<String, Object> result = new LinkedHashMap<>();
            result.put("title", detail.get("title"));
            result.put("description", detail.get("description"));
            result.put("publicText", detail.get("publicText"));
            result.put("resultText", detail.get("resultText"));
            return result;
        }

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("title", title);
        result.put("description", nationName + "在" + nodeName + "出现新的局势变化。地方官员已经开始处理，影响被控制在可承受范围内。");
        result.put("publicText", nationName + "传出\"" + title + "\"的消息。");
        result.put("resultText", title + "已经按本地规则结算，具体数值已同步到国家状态。");
        return result;
    }

    private static String str(Object value, String fallback) {
        return value == null || String.valueOf(value).isBlank() ? fallback : String.valueOf(value);
    }
}
