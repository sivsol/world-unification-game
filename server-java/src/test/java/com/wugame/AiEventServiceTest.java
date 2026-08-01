package com.wugame;

import com.wugame.config.AiConfig;
import com.wugame.service.AiEventService;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * AI 事件文案服务测试。
 * 主要验证：本地兜底文案库、状态查询在未配置时正常工作（不实际调用 AI）。
 */
class AiEventServiceTest {

    @Test
    void generateEventTextUsesFallbackWhenNotConfigured() {
        // 默认未配置 AI 时，应返回本地兜底文案而非抛异常
        AiConfig config = new AiConfig();
        AiEventService service = new AiEventService(config);

        Map<String, Object> seed = Map.of(
                "effect", "demonMuster",
                "nationName", "魔王城",
                "nodeName", "魔王城"
        );
        Map<String, Object> result = service.generateEventText(seed);

        assertEquals("local-fallback", result.get("provider"));
        assertNotNull(result.get("title"));
        assertNotNull(result.get("description"));
        assertNotNull(result.get("publicText"));
        assertNotNull(result.get("resultText"));
    }

    @Test
    void getStatusWorksWithoutConfig() {
        AiConfig config = new AiConfig();
        AiEventService service = new AiEventService(config);

        Map<String, Object> status = service.getStatus();
        assertNotNull(status.get("provider"));
        assertNotNull(status.get("model"));
    }

    @Test
    void testConnectionReportsNotConfigured() {
        AiConfig config = new AiConfig();
        AiEventService service = new AiEventService(config);

        Map<String, Object> result = service.testConnection();
        assertNotNull(result.get("connected"));
        assertNotNull(result.get("message"));
    }
}
