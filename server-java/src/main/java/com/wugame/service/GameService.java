package com.wugame.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.wugame.data.MapNodes;
import com.wugame.data.Nations;
import com.wugame.engine.GameEngine;
import com.wugame.entity.GameSave;
import com.wugame.model.GameState;
import com.wugame.repository.GameSaveRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 游戏业务服务：负责读档、调用引擎、写回数据库。
 * 与 Node 版 server/services/gameService.js 对应。
 */
@Service
public class GameService {

    private final GameSaveRepository repository;
    private final ObjectMapper objectMapper;
    private final AiEventService aiEventService;

    public GameService(GameSaveRepository repository, ObjectMapper objectMapper, AiEventService aiEventService) {
        this.repository = repository;
        this.objectMapper = objectMapper;
        this.aiEventService = aiEventService;
    }

    /** 列出存档（不含完整 state，只含摘要字段，对应 /api/games） */
    public Map<String, Object> listGames() {
        List<GameSave> records = repository.findAllByOrderByUpdatedAtDesc();
        List<Map<String, Object>> games = new ArrayList<>();
        for (GameSave record : records) {
            GameState state = deserializeState(record);
            Map<String, Object> meta = new LinkedHashMap<>();
            meta.put("id", record.getId());
            meta.put("name", record.getName());
            meta.put("playerNationId", record.getPlayerNationId());
            meta.put("difficultyId", record.getDifficultyId());
            meta.put("day", state != null ? state.getDay() : 1);
            meta.put("gameOver", state != null ? state.getGameOver() : null);
            meta.put("createdAt", toIso(record.getCreatedAt()));
            meta.put("updatedAt", toIso(record.getUpdatedAt()));
            games.add(meta);
        }
        return Map.of("games", games);
    }

    /** 创建新游戏（对应 POST /api/games） */
    @Transactional
    public Map<String, Object> createGame(Map<String, Object> body) {
        String playerNationId = String.valueOf(body.getOrDefault("playerNationId", "N01"));
        String difficultyId = String.valueOf(body.getOrDefault("difficultyId", "standard"));
        String name = body.get("name") == null ? "未命名存档" : String.valueOf(body.get("name"));

        if (Nations.get(playerNationId) == null || !Nations.get(playerNationId).selectable()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "请选择一个可用国家。");
        }

        GameState state = GameEngine.createNewGame(playerNationId, difficultyId);

        GameSave record = new GameSave();
        record.setId(UUID.randomUUID());
        record.setName(name);
        record.setPlayerNationId(playerNationId);
        record.setDifficultyId(difficultyId);
        record.setStateJson(serializeState(state));
        record.setCreatedAt(Instant.now());
        record.setUpdatedAt(Instant.now());
        repository.save(record);

        return Map.of("game", serializeGame(record));
    }

    /** 读取游戏（对应 GET /api/games/{id}） */
    public Map<String, Object> getGame(UUID id) {
        GameSave record = readRecord(id);
        return Map.of("game", serializeGame(record));
    }

    /** 推进天数（对应 POST /api/games/{id}/advance-day） */
    @Transactional
    public Map<String, Object> advanceDays(UUID id, Map<String, Object> body) {
        GameSave record = readRecord(id);
        GameState state = deserializeState(record);

        int days = toInt(body.get("days"), 1);
        days = Math.max(1, Math.min(30, days));
        for (int i = 0; i < days; i++) {
            state = GameEngine.advanceOneDay(state);
        }

        // AI 国家事件先由本地规则结算数值，再生成展示文案（文案只改日志，不改数值）
        enrichNewAiEventTexts(state);

        record.setStateJson(serializeState(state));
        record.setUpdatedAt(Instant.now());
        repository.save(record);
        return Map.of("game", serializeGame(record));
    }

    /**
     * 为"新发生的 AI 事件"生成 AI 展示文案（对应 Node 版 enrichNewAiEventTexts）。
     * 逐个同步生成，失败时 AI 服务内部已降级到本地兜底文案，不影响游戏。
     */
    private void enrichNewAiEventTexts(GameState state) {
        for (Map<String, Object> event : state.getEventHistory()) {
            if (!"ai-auto".equals(event.get("choiceId"))) continue;
            if (event.containsKey("aiTextProvider")) continue;

            Map<String, Object> seed = createAiEventSeed(state, event);
            Map<String, Object> aiText = aiEventService.generateEventText(seed);
            applyAiTextToEvent(event, aiText);
        }
    }

    /** 构造 AI 事件 seed（对应 Node 版 createAiEventSeed） */
    private Map<String, Object> createAiEventSeed(GameState state, Map<String, Object> event) {
        String nationId = (String) event.get("nationId");
        var nationConfig = Nations.get(nationId);
        var nation = state.getNations().get(nationId);
        String nodeId = (String) event.get("nodeId");
        var node = nodeId != null ? state.getNodes().get(nodeId) : null;
        String nationName = nationConfig != null ? nationConfig.name() : nationId;
        String effect = (String) event.getOrDefault("effect", "unknown");
        String localTitle = String.valueOf(event.getOrDefault("title", "事件"));

        Map<String, Object> seed = new LinkedHashMap<>();
        seed.put("language", "zh-CN");
        seed.put("game", "那就战！世界统一模拟器");
        seed.put("title", localTitle);
        seed.put("effect", effect);
        seed.put("nationId", nationId);
        seed.put("nationName", nationName);
        seed.put("nodeName", node != null ? node.getName() : "");
        seed.put("eventType", event.get("type"));
        seed.put("worldRules", List.of(
                "AI 只生成文案，不改变数值。",
                "事件影响已经由后端规则引擎结算。",
                "不得直接导致国家灭亡、城池易主、路线改变或战争宣告。",
                "事件应合理克制，不能大幅增强或削弱国家。"
        ));
        seed.put("day", state.getDay());
        seed.put("route", state.getRoute() == null ? "未选择" : state.getRoute());
        return seed;
    }

    /** 把 AI 文案同步到事件记录（对应 Node 版 applyAiTextToStateEvent 的简化版） */
    private void applyAiTextToEvent(Map<String, Object> event, Map<String, Object> aiText) {
        event.put("title", String.valueOf(aiText.getOrDefault("title", event.get("title"))));
        event.put("description", String.valueOf(aiText.getOrDefault("description", event.get("description"))));
        event.put("text", String.valueOf(aiText.getOrDefault("publicText", event.get("text"))));
        event.put("resultText", String.valueOf(aiText.getOrDefault("resultText", event.get("resultText"))));
        event.put("aiTextProvider", String.valueOf(aiText.getOrDefault("provider", "unknown")));
        if (aiText.containsKey("reason")) {
            event.put("aiTextReason", aiText.get("reason"));
        }
    }

    /** 删除游戏（对应 DELETE /api/games/{id}） */
    @Transactional
    public Map<String, Object> deleteGame(UUID id) {
        if (!repository.existsById(id)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "没有找到这个游戏存档。");
        }
        repository.deleteById(id);
        return Map.of("deleted", true);
    }

    // ==================== 行动操作（mutate 模式） ====================

    /**
     * 通用行动处理：读档 → 调引擎函数修改 state → 写回 → 返回完整 game。
     * 与 Node 版 gameService.js 的 mutateGame 模式一致。
     */
    @Transactional
    public Map<String, Object> runAction(UUID id, java.util.function.Consumer<GameState> action) {
        GameSave record = readRecord(id);
        GameState state = deserializeState(record);
        action.accept(state);
        record.setStateJson(serializeState(state));
        record.setUpdatedAt(Instant.now());
        repository.save(record);
        return Map.of("game", serializeGame(record));
    }

    /** 开始建设 */
    public Map<String, Object> build(UUID id, String buildingId) {
        return runAction(id, state -> GameEngine.startConstruction(state, buildingId));
    }

    /** 开始研究 */
    public Map<String, Object> research(UUID id, String techId) {
        return runAction(id, state -> GameEngine.startResearch(state, techId));
    }

    /** 更新建筑工人分配 */
    public Map<String, Object> updateWorkers(UUID id, String buildingId, int value) {
        return runAction(id, state -> GameEngine.updateBuildingWorkers(state, buildingId, value));
    }

    /** 更新政策（税率） */
    public Map<String, Object> updatePolicy(UUID id, String policyType, String value) {
        return runAction(id, state -> GameEngine.updatePolicy(state, policyType, value));
    }

    /** 更新编队字段 */
    public Map<String, Object> updateFormation(UUID id, String path, Object value) {
        return runAction(id, state -> GameEngine.updateFormation(state, path, value));
    }

    /** 更新阵型 */
    public Map<String, Object> updateFormationType(UUID id, String formationId) {
        return runAction(id, state -> GameEngine.updateFormationType(state, formationId));
    }

    /** 执行国家行动 */
    public Map<String, Object> nationalAction(UUID id, String actionId, String targetNodeId) {
        return runAction(id, state -> GameEngine.performNationalAction(state, actionId, targetNodeId));
    }

    /** 执行外交行动 */
    public Map<String, Object> diplomacyAction(UUID id, String targetNationId, String actionId) {
        return runAction(id, state -> GameEngine.performDiplomacyAction(state, targetNationId, actionId));
    }

    /** 设定战略路线 */
    public Map<String, Object> setRoute(UUID id, String route) {
        return runAction(id, state -> GameEngine.setRoute(state, route));
    }

    /** 发动战争 */
    public Map<String, Object> attack(UUID id, String targetNodeId, String attackMode) {
        return runAction(id, state -> GameEngine.resolvePlayerAttack(state, targetNodeId,
                attackMode == null ? "declare" : attackMode));
    }

    /** 处理玩家事件选择 */
    public Map<String, Object> resolveEvent(UUID id, String eventId, String choiceId) {
        return runAction(id, state -> com.wugame.engine.GameEvents.resolvePendingEventChoice(state, choiceId));
    }

    /** 替换游戏状态（对应 PUT /api/games/{id}） */
    @Transactional
    public Map<String, Object> replaceState(UUID id, Object stateObject) {
        GameSave record = readRecord(id);
        try {
            String stateJson = objectMapper.writeValueAsString(stateObject);
            record.setStateJson(stateJson);
        } catch (Exception e) {
            throw new IllegalStateException("游戏状态格式不正确", e);
        }
        record.setUpdatedAt(Instant.now());
        repository.save(record);
        return Map.of("game", serializeGame(record));
    }

    // ==================== 私有方法 ====================

    private GameSave readRecord(UUID id) {
        return repository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "没有找到这个游戏存档。"));
    }

    /** 组装接口返回的 game 对象（与 Node 版 serializeGame 一致，含完整 state） */
    private Map<String, Object> serializeGame(GameSave record) {
        GameState state = deserializeState(record);
        Map<String, Object> game = new LinkedHashMap<>();
        game.put("id", record.getId());
        game.put("name", record.getName());
        game.put("playerNationId", record.getPlayerNationId());
        game.put("difficultyId", record.getDifficultyId());
        game.put("day", state != null ? state.getDay() : 1);
        game.put("gameOver", state != null ? state.getGameOver() : null);
        game.put("createdAt", toIso(record.getCreatedAt()));
        game.put("updatedAt", toIso(record.getUpdatedAt()));
        game.put("state", state);
        return game;
    }

    private String serializeState(GameState state) {
        try {
            return objectMapper.writeValueAsString(state);
        } catch (Exception e) {
            throw new IllegalStateException("存档序列化失败", e);
        }
    }

    private GameState deserializeState(GameSave record) {
        try {
            return objectMapper.readValue(record.getStateJson(), GameState.class);
        } catch (Exception e) {
            throw new IllegalStateException("存档解析失败", e);
        }
    }

    private String toIso(Instant instant) {
        return instant == null ? null : instant.toString();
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
