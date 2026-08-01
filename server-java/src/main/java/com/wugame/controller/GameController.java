package com.wugame.controller;

import com.wugame.service.GameService;
import org.springframework.web.bind.annotation.*;

import java.util.Map;
import java.util.UUID;

/**
 * 游戏 REST 接口层。
 * URL 契约与 Node 版完全一致（前端 src/services/gameApi.js 无需改动）。
 */
@RestController
@RequestMapping("/api")
public class GameController {

    private final GameService gameService;

    public GameController(GameService gameService) {
        this.gameService = gameService;
    }

    /** 存档列表 */
    @GetMapping("/games")
    public Map<String, Object> listGames() {
        return gameService.listGames();
    }

    /** 新建游戏 */
    @PostMapping("/games")
    public Map<String, Object> createGame(@RequestBody Map<String, Object> body) {
        return gameService.createGame(body);
    }

    /** 读取游戏 */
    @GetMapping("/games/{id}")
    public Map<String, Object> getGame(@PathVariable UUID id) {
        return gameService.getGame(id);
    }

    /** 推进天数 */
    @PostMapping("/games/{id}/advance-day")
    public Map<String, Object> advanceDays(@PathVariable UUID id, @RequestBody(required = false) Map<String, Object> body) {
        return gameService.advanceDays(id, body == null ? Map.of() : body);
    }

    /** 删除游戏 */
    @DeleteMapping("/games/{id}")
    public Map<String, Object> deleteGame(@PathVariable UUID id) {
        return gameService.deleteGame(id);
    }

    /** 替换游戏状态 */
    @PutMapping("/games/{id}")
    public Map<String, Object> replaceGame(@PathVariable UUID id, @RequestBody Map<String, Object> body) {
        Object state = body.get("state");
        if (state == null) {
            return Map.of("ok", false, "error", Map.of("message", "缺少游戏状态。"));
        }
        return gameService.replaceState(id, state);
    }

    /** 开始建设 */
    @PostMapping("/games/{id}/actions/build")
    public Map<String, Object> build(@PathVariable UUID id, @RequestBody Map<String, Object> body) {
        return gameService.build(id, str(body.get("buildingId")));
    }

    /** 开始研究 */
    @PostMapping("/games/{id}/actions/research")
    public Map<String, Object> research(@PathVariable UUID id, @RequestBody Map<String, Object> body) {
        return gameService.research(id, str(body.get("techId")));
    }

    /** 更新建筑工人 */
    @PostMapping("/games/{id}/actions/update-workers")
    public Map<String, Object> updateWorkers(@PathVariable UUID id, @RequestBody Map<String, Object> body) {
        String buildingId = str(body.get("buildingId"));
        int value = toInt(body.get("value"), 0);
        return gameService.updateWorkers(id, buildingId, value);
    }

    /** 更新政策 */
    @PostMapping("/games/{id}/actions/update-policy")
    public Map<String, Object> updatePolicy(@PathVariable UUID id, @RequestBody Map<String, Object> body) {
        return gameService.updatePolicy(id, str(body.get("policyType")), str(body.get("value")));
    }

    /** 更新编队字段 */
    @PostMapping("/games/{id}/actions/formation")
    public Map<String, Object> updateFormation(@PathVariable UUID id, @RequestBody Map<String, Object> body) {
        return gameService.updateFormation(id, str(body.get("path")), body.get("value"));
    }

    /** 更新阵型 */
    @PostMapping("/games/{id}/actions/formation-type")
    public Map<String, Object> updateFormationType(@PathVariable UUID id, @RequestBody Map<String, Object> body) {
        return gameService.updateFormationType(id, str(body.get("formationId")));
    }

    /** 国家行动 */
    @PostMapping("/games/{id}/actions/national")
    public Map<String, Object> nationalAction(@PathVariable UUID id, @RequestBody Map<String, Object> body) {
        String actionId = str(body.get("actionId"));
        String targetNodeId = body.get("targetNodeId") == null ? null : str(body.get("targetNodeId"));
        return gameService.nationalAction(id, actionId, targetNodeId);
    }

    /** 外交行动 */
    @PostMapping("/games/{id}/actions/diplomacy")
    public Map<String, Object> diplomacyAction(@PathVariable UUID id, @RequestBody Map<String, Object> body) {
        return gameService.diplomacyAction(id, str(body.get("targetNationId")), str(body.get("actionId")));
    }

    /** 发动战争（对应 /actions/attack） */
    @PostMapping("/games/{id}/actions/attack")
    public Map<String, Object> attack(@PathVariable UUID id, @RequestBody Map<String, Object> body) {
        return gameService.attack(id, str(body.get("targetNodeId")), str(body.get("attackMode")));
    }

    /** 处理事件选择（对应 /events/{eventId}/resolve） */
    @PostMapping("/games/{id}/events/{eventId}/resolve")
    public Map<String, Object> resolveEvent(@PathVariable UUID id, @PathVariable String eventId, @RequestBody Map<String, Object> body) {
        return gameService.resolveEvent(id, eventId, str(body.get("choiceId")));
    }

    /** 健康检查 */
    @GetMapping("/health")
    public Map<String, Object> health() {
        return Map.of("ok", true, "status", "up");
    }

    private static String str(Object value) {
        return value == null ? null : String.valueOf(value);
    }

    /** 将数字或数字字符串转为 int，无法解析时返回默认值 */
    private static int toInt(Object value, int defaultValue) {
        if (value == null) return defaultValue;
        if (value instanceof Number n) return n.intValue();
        try {
            return Integer.parseInt(String.valueOf(value).trim());
        } catch (NumberFormatException e) {
            return defaultValue;
        }
    }
}
