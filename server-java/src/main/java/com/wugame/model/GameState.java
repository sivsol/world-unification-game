package com.wugame.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.Data;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 游戏整体状态（对应 JS 存档中的 state 对象）。
 *
 * 字段命名与前端共享规则 shared/gameEngine.js 保持一致，保证 JSONB 存档可双向兼容：
 * 前端拿到该对象后直接作为游戏 state 使用，无需任何字段映射。
 */
@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class GameState {

    /** 存档结构版本 */
    private Integer version = 1;

    /** 当前游戏日 */
    private Integer day = 1;

    /** 游戏速度档位 */
    private Integer speed = 1;

    /** 是否暂停（开局暂停，等待玩家开始） */
    private Boolean paused = true;

    /** 遇到重大事件是否自动暂停 */
    private Boolean pauseOnMajorEvent = true;

    /** 难度 id */
    private String difficultyId = "standard";

    /** 玩家所选国家 id */
    private String playerNationId;

    /** 全局战略路线：conquest / demon / null */
    private String route;

    /** 当前选中的节点 id（默认为玩家首都） */
    private String selectedNodeId;

    /** 当前选中的目标 id */
    private String selectedTargetId;

    /** 玩家编队 */
    private FormationState formation;

    /** 所有国家状态，key 为国家 id（N01/N02/.../M01） */
    private Map<String, NationState> nations = new LinkedHashMap<>();

    /** 所有地图节点，key 为节点 id（H01/E01/...） */
    private Map<String, NodeState> nodes = new LinkedHashMap<>();

    /** 待处理事件（玩家事件等待选择） */
    private PendingEvent pendingEvent;

    /** 事件历史（上限 80 条） */
    private List<Map<String, Object>> eventHistory = new ArrayList<>();

    /** AI 情报 */
    private Map<String, Object> aiIntel = new LinkedHashMap<>();

    /** AI 上次事件日 */
    private Integer lastAiEventDay = 0;

    /** AI 事件冷却 */
    private Integer aiEventCooldown = 2;

    /** 游戏日志 */
    private List<GameLog> logs = new ArrayList<>();

    /** 最近自动存档时间戳 */
    private Long lastAutoSaveAt;

    /** 游戏结束信息 */
    private Map<String, Object> gameOver;
}
