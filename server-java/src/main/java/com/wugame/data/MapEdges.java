package com.wugame.data;

import java.util.ArrayList;
import java.util.List;

/**
 * 地图邻接关系（对应 shared/gameData.js 的 MAP_EDGES）。
 */
public final class MapEdges {

    /**
     * 地图边。
     */
    public record EdgeConfig(String id, String a, String b, int travelDays) {
    }

    /** 全部地图边 */
    public static final List<EdgeConfig> ALL = buildEdges();

    private static List<EdgeConfig> buildEdges() {
        // 与 gameData.js 的 MAP_EDGES 数组一致
        String[][] pairs = {
                {"H01", "H02"}, {"H02", "H03"}, {"H03", "H04"}, {"H02", "H05"}, {"H02", "H06"}, {"H01", "H07"},
                {"E01", "E02"}, {"E02", "E03"},
                {"A01", "A02"}, {"A02", "A03"}, {"A01", "A04"}, {"A04", "A05"}, {"A03", "A06"}, {"A03", "A07"}, {"A06", "A08"}, {"A07", "A09"},
                {"D01", "D02"}, {"D01", "D03"}, {"D01", "D04"}, {"D03", "D05"},
                {"R01", "R02"},
                {"E02", "R02"}, {"H06", "R02"}, {"H03", "R01"}, {"R01", "A02"}, {"H05", "D04"},
                {"D02", "M01"}, {"A05", "M01"}
        };

        // 特殊节点（旅行时间 +1）
        List<String> slowNodes = List.of("M01", "E03", "D02", "A05", "R02");

        List<EdgeConfig> edges = new ArrayList<>();
        int index = 1;
        for (String[] pair : pairs) {
            String id = "L" + String.format("%03d", index++);
            boolean hasSlowNode = slowNodes.contains(pair[0]) || slowNodes.contains(pair[1]);
            int travelDays = 1 + (hasSlowNode ? 1 : 0);
            edges.add(new EdgeConfig(id, pair[0], pair[1], travelDays));
        }
        return List.copyOf(edges);
    }

    /** 获取某节点所有相邻节点 id（对应 gameEngine.js getNeighborIds） */
    public static List<String> neighborsOf(String nodeId) {
        List<String> result = new ArrayList<>();
        for (EdgeConfig edge : ALL) {
            if (edge.a().equals(nodeId)) {
                result.add(edge.b());
            } else if (edge.b().equals(nodeId)) {
                result.add(edge.a());
            }
        }
        return result;
    }

    private MapEdges() {
    }
}
