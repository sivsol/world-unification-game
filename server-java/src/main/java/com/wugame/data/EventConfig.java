package com.wugame.data;

import java.util.List;
import java.util.Map;

/**
 * 事件静态数据（对应 shared/gameData.js 的 EVENT_POOL 与 AI_EVENT_POOL）。
 */
public final class EventConfig {

    private EventConfig() {
    }

    /**
     * 事件模板配置。
     */
    public record EventTemplate(
            String id, String name, String type, String effect,
            int minDay, int maxDay, double weight
    ) {
    }

    /** 玩家事件池（8 个） */
    public static final List<EventTemplate> PLAYER_EVENTS = List.of(
            new EventTemplate("RE001", "洪涝灾害", "城池事件", "foodLoss", 4, 9, 1),
            new EventTemplate("RE002", "矿难", "城池事件", "oreLoss", 6, 15, 1),
            new EventTemplate("RE003", "丰收", "随机事件", "harvest", 4, 12, 1),
            new EventTemplate("RE004", "边境盗匪", "随机事件", "bandits", 4, 12, 1),
            new EventTemplate("RE005", "起义苗头", "危机事件", "rebellion", 10, 25, 1),
            new EventTemplate("RE006", "商队抵达", "外交事件", "caravan", 8, 18, 1),
            new EventTemplate("RE007", "魔族袭扰", "战争事件", "demonRaid", 8, 18, 1),
            new EventTemplate("RE008", "信徒朝圣", "宗教事件", "pilgrimage", 8, 18, 1)
    );

    /** AI 事件池（13 个） */
    public static final List<EventTemplate> AI_EVENTS = List.of(
            new EventTemplate("AI001", "粮仓调度", "AI内政事件", "aiGranaryRelief", 5, 11, 1),
            new EventTemplate("AI002", "地方骚动", "AI危机事件", "aiCivilUnrest", 8, 18, 1),
            new EventTemplate("AI003", "边境戒严", "AI军事事件", "aiBorderLockdown", 6, 14, 1),
            new EventTemplate("AI004", "商路繁荣", "AI外交事件", "aiTradeBoom", 8, 18, 1),
            new EventTemplate("AI005", "征兵动员", "AI军事事件", "aiRecruitmentDrive", 7, 16, 1),
            new EventTemplate("AI006", "学者议会", "AI发展事件", "aiScholarCouncil", 10, 22, 1),
            new EventTemplate("AI101", "王都商约", "人类事件", "humanTradeCharter", 10, 20, 1),
            new EventTemplate("AI102", "古林仪式", "精灵事件", "elfForestRite", 10, 22, 1),
            new EventTemplate("AI103", "部族迁徙", "亚人事件", "beastClanMigration", 9, 18, 1),
            new EventTemplate("AI104", "符文锻炉", "矮人事件", "dwarfRuneForge", 9, 18, 1),
            new EventTemplate("AI105", "圣谕巡礼", "宗教事件", "holyPilgrimage", 8, 16, 1),
            new EventTemplate("AI201", "深渊军团整编", "魔王城事件", "demonMuster", 7, 13, 1),
            new EventTemplate("AI202", "魔瘴外溢", "魔王城事件", "demonMiasma", 9, 18, 1)
    );

    /** 玩家事件效果 → 默认自动处理选项 */
    public static final Map<String, String> AUTO_CHOICE_BY_EFFECT = Map.of(
            "foodLoss", "relief",
            "oreLoss", "rescue",
            "harvest", "store",
            "bandits", "suppress",
            "caravan", "fairTrade",
            "pilgrimage", "blessPeople"
    );
}
