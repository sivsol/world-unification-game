package com.wugame.controller;

import com.wugame.service.AiEventService;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/**
 * AI 事件文案接口层。
 * URL 契约与 Node 版完全一致（前端 src/services/gameApi.js 无需改动）。
 */
@RestController
@RequestMapping("/api/ai-events")
public class AiEventController {

    private final AiEventService aiEventService;

    public AiEventController(AiEventService aiEventService) {
        this.aiEventService = aiEventService;
    }

    /** AI 配置状态 */
    @GetMapping("/status")
    public Map<String, Object> status() {
        return Map.of("status", aiEventService.getStatus());
    }

    /** AI 连通测试 */
    @PostMapping("/test")
    public Map<String, Object> test() {
        return Map.of("status", aiEventService.testConnection());
    }

    /** 生成事件文案 */
    @PostMapping("/generate-text")
    public Map<String, Object> generateText(@RequestBody(required = false) Map<String, Object> body) {
        return Map.of("eventText", aiEventService.generateEventText(body == null ? Map.of() : body));
    }
}
