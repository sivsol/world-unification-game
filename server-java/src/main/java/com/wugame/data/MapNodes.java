package com.wugame.data;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 地图节点静态数据（对应 shared/gameData.js 的 MAP_NODES）。
 */
public final class MapNodes {

    /**
     * 节点静态配置。
     */
    public record NodeConfig(
            String id, String nationId, String name, boolean capital,
            String terrain, int land, double garrison, double defense, double alert,
            double development, double foodPotential, double orePotential, int strategicValue,
            int x, int y
    ) {
    }

    /** 全部节点（保持插入顺序） */
    public static final Map<String, NodeConfig> ALL = new LinkedHashMap<>();

    static {
        // 人类 N01（7 城）
        put("H01", "N01", "黎明城", true, "平原", 130, 360, 70, 65, 70, 85, 35, 90, 55, 42);
        put("H02", "N01", "人类城池02", false, "平原", 105, 160, 55, 50, 55, 80, 30, 60, 52, 48);
        put("H03", "N01", "人类城池03", false, "平原", 120, 120, 45, 42, 52, 95, 20, 55, 49, 58);
        put("H04", "N01", "人类城池04", false, "沿河", 85, 110, 42, 48, 62, 60, 25, 65, 62, 52);
        put("H05", "N01", "人类城池05", false, "丘陵", 90, 190, 65, 68, 50, 50, 45, 70, 48, 34);
        put("H06", "N01", "人类城池06", false, "平原", 95, 160, 55, 55, 50, 65, 30, 75, 41, 48);
        put("H07", "N01", "人类城池07", false, "平原", 75, 100, 35, 35, 40, 70, 20, 35, 68, 42);

        // 精灵 N02（3 城）
        put("E01", "N02", "银月庭", true, "森林", 90, 240, 65, 75, 85, 45, 70, 90, 17, 37);
        put("E02", "N02", "精灵城池02", false, "森林", 75, 150, 50, 58, 65, 55, 55, 60, 25, 45);
        put("E03", "N02", "精灵城池03", false, "森林", 70, 130, 45, 62, 70, 35, 95, 75, 20, 27);

        // 亚人 N03（9 城）
        put("A01", "N03", "百兽庭", true, "草原", 150, 360, 58, 50, 62, 80, 25, 85, 50, 77);
        put("A02", "N03", "亚人城池02", false, "草原", 110, 220, 42, 38, 45, 75, 20, 55, 49, 66);
        put("A03", "N03", "亚人城池03", false, "草原", 130, 180, 38, 32, 48, 85, 15, 50, 42, 85);
        put("A04", "N03", "亚人城池04", false, "丘陵", 90, 180, 40, 36, 42, 60, 35, 48, 64, 75);
        put("A05", "N03", "亚人城池05", false, "荒原", 80, 170, 46, 44, 36, 35, 45, 70, 75, 68);
        put("A06", "N03", "亚人城池06", false, "草原", 105, 170, 36, 34, 44, 70, 20, 44, 34, 78);
        put("A07", "N03", "亚人城池07", false, "草原", 95, 140, 34, 30, 40, 60, 25, 60, 37, 93);
        put("A08", "N03", "亚人城池08", false, "丘陵", 75, 150, 45, 40, 38, 45, 40, 55, 27, 70);
        put("A09", "N03", "亚人城池09", false, "草原", 70, 130, 30, 28, 35, 60, 15, 30, 56, 94);

        // 矮人 N04（5 城）
        put("D01", "N04", "熔炉堡", true, "山地", 95, 360, 90, 80, 78, 35, 95, 95, 73, 21);
        put("D02", "N04", "矮人城池02", false, "山地", 80, 220, 85, 78, 60, 25, 80, 85, 81, 30);
        put("D03", "N04", "矮人城池03", false, "地下", 75, 180, 70, 70, 65, 20, 100, 80, 68, 13);
        put("D04", "N04", "矮人城池04", false, "山地", 70, 190, 72, 74, 55, 25, 70, 75, 62, 31);
        put("D05", "N04", "矮人城池05", false, "丘陵", 65, 150, 55, 58, 58, 20, 85, 65, 79, 17);

        // 宗教 N05（2 城）
        put("R01", "N05", "圣辉城", true, "平原", 70, 320, 80, 96, 84, 55, 30, 98, 39, 58);
        put("R02", "N05", "宗教城池02", false, "平原", 60, 170, 60, 74, 64, 50, 25, 74, 34, 55);

        // 魔王城 M01（1 城）
        put("M01", "M01", "魔王城", true, "魔域", 120, 7600, 118, 96, 95, 10, 90, 130, 88, 52);
    }

    private static void put(String id, String nationId, String name, boolean capital,
                            String terrain, int land, double garrison, double defense, double alert,
                            double development, double foodPotential, double orePotential,
                            int strategicValue, int x, int y) {
        ALL.put(id, new NodeConfig(id, nationId, name, capital, terrain, land, garrison, defense,
                alert, development, foodPotential, orePotential, strategicValue, x, y));
    }

    public static NodeConfig get(String id) {
        return ALL.get(id);
    }

    private MapNodes() {
    }
}
