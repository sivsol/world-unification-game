package com.wugame.data;

import java.util.List;
import java.util.Map;

/**
 * 游戏全局规则常量（对应 shared/gameData.js 的 GAME_RULES）。
 */
public final class GameRules {

    /** 每个游戏日对应的真实秒数 */
    public static final int SECONDS_PER_GAME_DAY = 300;

    /** 可选速度档 */
    public static final List<Integer> SPEED_OPTIONS = List.of(1, 2, 4);

    /** 默认速度 */
    public static final int DEFAULT_SPEED = 1;

    /** 遇到重大事件默认自动暂停 */
    public static final boolean DEFAULT_PAUSE_ON_MAJOR_EVENT = true;

    /** 自动存档间隔（毫秒） */
    public static final long AUTO_SAVE_INTERVAL_MS = 10 * 60 * 1000L;

    /** 偷袭阈值 */
    public static final int SURPRISE_THRESHOLD = 40;

    /** 侦察阈值 */
    public static final int RECON_THRESHOLD = 55;

    /** 最小胜率 */
    public static final int MIN_WIN_CHANCE = 10;

    /** 最大胜率 */
    public static final int MAX_WIN_CHANCE = 78;

    /** 征服路线兵力需求 */
    public static final int ROUTE_POWER_REQUIREMENT = 2200;

    /** 魔王路线兵力需求 */
    public static final int DEMON_ROUTE_POWER_REQUIREMENT = 2200;

    /** 建筑工人容量：每级建筑可容纳的工人数 */
    public static final int BUILDING_WORKER_CAPACITY_PER_LEVEL = 500;

    /** 可用土地基础比例 */
    public static final double BASE_USABLE_LAND_RATIO = 0.04;

    /** 初始最小可用土地 */
    public static final int MIN_STARTING_USABLE_LAND = 18;

    /** 建筑基础等级上限 */
    public static final int BASE_BUILDING_LEVEL_CAP = 1;

    /** 玩家初始事件冷却范围 */
    public static final int[] PLAYER_INITIAL_EVENT_COOLDOWN = {2, 4};

    /** AI 初始事件冷却范围 */
    public static final int[] AI_INITIAL_EVENT_COOLDOWN = {3, 6};

    private GameRules() {
    }

    /** 难度定义（对应 gameData.js DIFFICULTIES） */
    public record Difficulty(
            String id,
            String name,
            double playerResources,
            double playerGrowth,
            double aiGrowth,
            double demonGrowth,
            double negativeEventWeight
    ) {
    }

    /** 全部难度 */
    public static final Map<String, Difficulty> DIFFICULTIES = Map.of(
            "easy", new Difficulty("easy", "简单", 1.15, 1.08, 0.92, 0.9, 0.85),
            "standard", new Difficulty("standard", "标准", 1.0, 1.0, 1.0, 1.0, 1.0),
            "hard", new Difficulty("hard", "困难", 0.85, 0.95, 1.08, 1.12, 1.15),
            "nightmare", new Difficulty("nightmare", "噩梦", 0.75, 0.9, 1.15, 1.25, 1.3)
    );

    public static Difficulty difficulty(String id) {
        return DIFFICULTIES.getOrDefault(id, DIFFICULTIES.get("standard"));
    }
}
