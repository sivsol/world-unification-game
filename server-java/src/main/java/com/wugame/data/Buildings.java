package com.wugame.data;

import java.util.List;
import java.util.Map;

/**
 * 建筑静态数据（对应 shared/gameData.js 的 BUILDINGS）。
 */
public final class Buildings {

    /**
     * 建筑配置。
     */
    public record BuildingConfig(
            String id, String name, String category, int land, int maxLevel,
            Map<String, Integer> cost, int days, List<String> requiresTech,
            String effectText, Map<String, Double> production, Map<String, Double> modifiers
    ) {
    }

    /** 全部建筑 */
    public static final Map<String, BuildingConfig> ALL = Map.ofEntries(
            entry("farm", "农田", "农业", 5, 5,
                    Map.of("gold", 45, "wood", 35), 2, List.of(),
                    "提高粮食日产出，是前期最安全的发展选择。",
                    Map.of("food", 170.0), Map.of()),
            entry("lumberCamp", "伐木场", "采集", 4, 5,
                    Map.of("gold", 45, "wood", 25), 2, List.of(),
                    "提高木材日产出，适合支撑连续建设。",
                    Map.of("wood", 75.0), Map.of()),
            entry("quarry", "采石场", "采集", 4, 5,
                    Map.of("gold", 60, "wood", 35, "stone", 15), 3, List.of("cityPlanning"),
                    "提高石料日产出，用于城防、道路和大型建筑。",
                    Map.of("stone", 65.0), Map.of()),
            entry("mine", "矿场", "工业", 5, 5,
                    Map.of("gold", 80, "wood", 45, "stone", 35), 4, List.of("cityPlanning"),
                    "提高矿物日产出，用于装备和高阶建筑。",
                    Map.of("ore", 50.0), Map.of()),
            entry("housing", "住宅区", "民生", 6, 5,
                    Map.of("gold", 75, "wood", 55, "stone", 40), 3, List.of("cityPlanning"),
                    "提高人口承载和幸福度，避免人口增长过早撞上上限。",
                    Map.of(), Map.of("populationCapacity", 1200.0, "happiness", 0.03)),
            entry("market", "市场", "经济", 4, 5,
                    Map.of("gold", 80, "wood", 45, "stone", 25), 3, List.of("taxSystem"),
                    "提高金币收入，并改善贸易外交。",
                    Map.of("gold", 65.0), Map.of("diplomacy", 0.02)),
            entry("academy", "学馆", "科研", 5, 5,
                    Map.of("gold", 100, "wood", 55, "stone", 55), 4, List.of("basicEducation"),
                    "提高知识收入，加快科技研究。",
                    Map.of("knowledge", 24.0), Map.of()),
            entry("barracks", "兵营", "军事", 5, 5,
                    Map.of("gold", 110, "wood", 70, "stone", 35, "ore", 25), 4, List.of("standingArmy"),
                    "提高征兵与训练效率，扩张前建议建设。",
                    Map.of(), Map.of("recruit", 0.18, "morale", 0.02)),
            entry("blacksmith", "铁匠铺", "军工", 5, 5,
                    Map.of("gold", 130, "wood", 55, "stone", 60, "ore", 60), 5, List.of("standardEquipment"),
                    "提高装备产出，并降低战损后的恢复压力。",
                    Map.of("weapons", 18.0, "armor", 14.0), Map.of()),
            entry("wall", "城墙工程", "防御", 3, 5,
                    Map.of("gold", 120, "stone", 100, "ore", 30), 5, List.of("defenseEngineering"),
                    "提高本土节点平均城防，降低被吞并速度。",
                    Map.of(), Map.of("defense", 3.0)),
            entry("hospital", "医院", "民生", 4, 5,
                    Map.of("gold", 100, "wood", 40, "stone", 60), 4, List.of("nationalLogistics"),
                    "降低战争伤亡和灾害损失，帮助恢复战争疲劳。",
                    Map.of(), Map.of("fatigueRecovery", 0.08)),
            entry("watchtower", "警戒塔", "情报", 3, 5,
                    Map.of("gold", 80, "wood", 35, "stone", 55), 3, List.of("intelligenceNetwork"),
                    "提高本土警戒，降低被偷袭概率。",
                    Map.of(), Map.of("alert", 4.0))
    );

    private static Map.Entry<String, BuildingConfig> entry(
            String id, String name, String category, int land, int maxLevel,
            Map<String, Integer> cost, int days, List<String> requiresTech,
            String effectText, Map<String, Double> production, Map<String, Double> modifiers) {
        return Map.entry(id, new BuildingConfig(id, name, category, land, maxLevel, cost, days, requiresTech,
                effectText, production, modifiers));
    }

    public static BuildingConfig get(String id) {
        return ALL.get(id);
    }

    private Buildings() {
    }
}
