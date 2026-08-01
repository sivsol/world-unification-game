package com.wugame.data;

import java.util.List;
import java.util.Map;

/**
 * 国家静态数据（对应 shared/gameData.js 的 NATIONS）。
 * 包含国家基本信息、初始资源、成长率和可用兵种。
 */
public final class Nations {

    /**
     * 国家初始资源与属性。
     */
    public record Starting(
            double population, double food, double gold, double wood, double stone,
            double ore, double magicCrystal, double beastResource, double runeAlloy,
            double divineGrace, double weapons, double armor,
            double faith, double knowledge, double army,
            double stability, double happiness, double diplomacy, double morale,
            double warFatigue
    ) {
        /** 从有序 key 列表构造（与 gameData.js 的字段顺序一致） */
        public static Starting of(Map<String, Object> map) {
            return new Starting(
                    num(map, "population"), num(map, "food"), num(map, "gold"), num(map, "wood"), num(map, "stone"),
                    num(map, "ore"), num(map, "magicCrystal"), num(map, "beastResource"), num(map, "runeAlloy"),
                    num(map, "divineGrace"), num(map, "weapons"), num(map, "armor"),
                    num(map, "faith"), num(map, "knowledge"), num(map, "army"),
                    num(map, "stability"), num(map, "happiness"), num(map, "diplomacy"), num(map, "morale"),
                    num(map, "warFatigue")
            );
        }

        private static double num(Map<String, Object> map, String key) {
            Object v = map.get(key);
            return v instanceof Number n ? n.doubleValue() : 0;
        }
    }

    /**
     * 国家成长率。
     */
    public record Growth(
            double population, double economy, double agriculture, double industry,
            double research, double training, double fatigueRecovery, double faith
    ) {
        public static Growth of(Map<String, Object> map) {
            return new Growth(
                    num(map, "population"), num(map, "economy"), num(map, "agriculture"), num(map, "industry"),
                    num(map, "research"), num(map, "training"), num(map, "fatigueRecovery"), num(map, "faith")
            );
        }

        private static double num(Map<String, Object> map, String key) {
            Object v = map.get(key);
            return v instanceof Number n ? n.doubleValue() : 0;
        }
    }

    /**
     * 国家完整配置。
     */
    public record NationConfig(
            String id, String name, String race, String capitalId, boolean selectable,
            String color, String aiPersonality, List<String> traits, boolean revival,
            Starting starting, Growth growth, List<String> unitPool
    ) {
    }

    /** 全部国家配置 */
    public static final Map<String, NationConfig> ALL;

    static {
        // 人类 N01
        var n01 = new NationConfig(
                "N01", "人类国家", "人类", "H01", true, "#4f7ccf", "重商外交型",
                List.of("均衡发展", "制度改革", "粮食与贸易优势"), false,
                new Starting(9000, 4200, 520, 520, 360, 180, 0, 0, 0, 0, 0, 0, 18, 105, 1200, 75, 70, 80, 70, 0),
                new Growth(0.05, 0.07, 0.1, 0.05, 0.05, 0.1, 0.05, 0.02),
                List.of("U002", "U004", "U006", "U009", "U010")
        );
        // 精灵 N02
        var n02 = new NationConfig(
                "N02", "精灵国家", "精灵", "E01", true, "#65b891", "孤立主义型",
                List.of("魔法武器", "长寿", "知识增长快", "人口增长缓慢"), false,
                new Starting(3200, 1850, 420, 260, 160, 140, 420, 0, 0, 0, 0, 0, 28, 230, 520, 82, 75, 60, 65, 0),
                new Growth(0.01, 0.05, 0.02, 0.02, 0.1, 0.07, 0.02, 0.03),
                List.of("U011", "U012", "U013", "U014")
        );
        // 亚人 N03
        var n03 = new NationConfig(
                "N03", "亚人国家", "亚人", "A01", true, "#c56f46", "和平发展型",
                List.of("人口增长快", "经济增长快", "驯兽资源", "联邦分裂风险"), false,
                new Starting(13500, 5200, 560, 640, 300, 180, 0, 360, 0, 0, 0, 0, 12, 80, 1700, 60, 72, 55, 80, 0),
                new Growth(0.08, 0.1, 0.07, 0.07, 0.05, 0.07, 0.07, 0.01),
                List.of("U015", "U016", "U017", "U018")
        );
        // 矮人 N04
        var n04 = new NationConfig(
                "N04", "矮人国家", "矮人", "D01", true, "#a8793d", "科技优先型",
                List.of("装备附魔", "高战力", "工业强", "机动较差"), false,
                new Starting(5800, 2450, 620, 280, 640, 760, 0, 0, 120, 0, 0, 0, 18, 150, 1100, 80, 65, 50, 75, 0),
                new Growth(0.04, 0.05, 0.05, 0.1, 0.02, 0.1, 0.1, 0.02),
                List.of("U005", "U008", "U019", "U020", "U021")
        );
        // 宗教 N05
        var n05 = new NationConfig(
                "N05", "宗教国家", "混合", "R01", true, "#e0c15c", "宗教传播型",
                List.of("信仰赐福", "信徒复国", "神术士气", "启动慢"), true,
                new Starting(3000, 1850, 660, 240, 300, 130, 0, 0, 0, 1, 0, 0, 140, 220, 620, 90, 85, 90, 96, 0),
                new Growth(0.03, 0.06, 0.05, 0.03, 0.06, 0.08, 0.04, 0.18),
                List.of("U022", "U023", "U024", "U025")
        );
        // 魔王城 M01
        var m01 = new NationConfig(
                "M01", "魔王城", "魔族", "M01", false, "#7f1d1d", "疯狂毁灭型",
                List.of("单城终局敌人", "主动扩张", "无普通外交"), false,
                new Starting(0, 6500, 4200, 900, 2200, 2600, 0, 0, 0, 0, 0, 0, 0, 420, 7600, 96, 0, 0, 96, 0),
                new Growth(0, 0.12, 0, 0.14, 0.1, 0.2, 0.08, 0),
                List.of("U026")
        );

        ALL = Map.of(
                "N01", n01,
                "N02", n02,
                "N03", n03,
                "N04", n04,
                "N05", n05,
                "M01", m01
        );
    }

    public static NationConfig get(String id) {
        return ALL.get(id);
    }

    private Nations() {
    }
}
