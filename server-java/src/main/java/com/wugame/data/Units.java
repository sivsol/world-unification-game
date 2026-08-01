package com.wugame.data;

import java.util.List;
import java.util.Map;

/**
 * 兵种静态数据（对应 shared/gameData.js 的 UNITS）。
 */
public final class Units {

    /**
     * 兵种配置。
     */
    public record UnitConfig(
            String id, String nationId, String name, String line, String type,
            int attack, int defense, int morale, int mobility, int range, int siege,
            double supply, List<String> counters, List<String> requiresTech
    ) {
    }

    /** 全部兵种 */
    public static final Map<String, UnitConfig> ALL = Map.ofEntries(
            entry("U002", "通用", "长枪兵", "front", "反骑步兵", 52, 58, 60, 40, 1, 25, 1.0, List.of("骑兵", "巨兽"), List.of()),
            entry("U004", "通用", "弓手", "back", "远程", 58, 32, 55, 45, 4, 18, 0.9, List.of("轻步兵", "民兵"), List.of()),
            entry("U005", "通用", "弩手", "back", "远程破甲", 65, 38, 58, 32, 3, 28, 1.0, List.of("重甲", "盾卫"), List.of("standardEquipment")),
            entry("U006", "通用", "轻骑兵", "middle", "骑兵", 62, 42, 62, 85, 1, 22, 1.4, List.of("弓兵", "后排"), List.of()),
            entry("U008", "通用", "工兵", "middle", "攻城", 42, 45, 55, 35, 1, 80, 1.2, List.of("城墙", "要塞"), List.of("defenseEngineering")),
            entry("U009", "N01", "王家近卫", "front", "精锐步兵", 70, 72, 78, 45, 1, 45, 1.4, List.of("民兵", "轻步兵"), List.of("standingArmy")),
            entry("U010", "N01", "改革军团", "middle", "混合步兵", 68, 64, 74, 52, 2, 50, 1.3, List.of("通用步兵"), List.of("militaryTactics")),
            entry("U011", "N02", "森林守卫", "front", "敏捷步兵", 55, 55, 65, 70, 2, 25, 0.9, List.of("弓兵", "轻步兵"), List.of()),
            entry("U012", "N02", "星辉射手", "back", "精锐远程", 88, 42, 68, 58, 5, 30, 1.1, List.of("步兵", "法师"), List.of()),
            entry("U013", "N02", "奥术法师", "back", "法术", 92, 30, 62, 40, 5, 45, 1.5, List.of("重甲", "魔族"), List.of("basicEducation")),
            entry("U014", "N02", "奥术构装体", "front", "魔法造物", 82, 85, 100, 35, 2, 55, 0.2, List.of("步兵", "魔族"), List.of("standardEquipment")),
            entry("U015", "N03", "族群战士", "front", "轻步兵", 58, 48, 68, 62, 1, 25, 1.1, List.of("弓兵", "民兵"), List.of()),
            entry("U016", "N03", "投矛手", "back", "短程远程", 56, 38, 62, 65, 3, 20, 1.0, List.of("骑兵", "轻步兵"), List.of()),
            entry("U017", "N03", "兽骑兵", "middle", "骑兽", 74, 50, 72, 92, 1, 30, 1.8, List.of("弓兵", "后排"), List.of("militaryTactics")),
            entry("U018", "N03", "巨兽骑队", "front", "巨兽", 88, 82, 76, 48, 1, 70, 2.6, List.of("盾卫", "城墙"), List.of("nationalLogistics")),
            entry("U019", "N04", "矮人盾卫", "front", "重步兵", 66, 92, 78, 25, 1, 55, 1.4, List.of("弓兵", "轻步兵"), List.of()),
            entry("U020", "N04", "符文重卫", "front", "符文重装", 82, 105, 85, 20, 1, 70, 1.7, List.of("重步兵", "魔族"), List.of("standardEquipment")),
            entry("U021", "N04", "蒸汽攻城队", "middle", "攻城器械", 70, 70, 72, 18, 3, 110, 2.2, List.of("城墙", "要塞"), List.of("defenseEngineering")),
            entry("U022", "N05", "信徒民兵", "front", "民兵", 42, 40, 68, 45, 1, 22, 0.9, List.of("魔族低阶单位"), List.of()),
            entry("U023", "N05", "修士战团", "middle", "信仰步兵", 62, 60, 85, 48, 1, 35, 1.1, List.of("魔族", "低士气单位"), List.of()),
            entry("U024", "N05", "圣职者", "back", "辅助神术", 48, 35, 90, 40, 4, 30, 1.2, List.of("魔族", "低士气单位"), List.of("basicEducation")),
            entry("U025", "N05", "圣骑士团", "middle", "圣骑兵", 82, 78, 95, 65, 1, 55, 1.9, List.of("魔族", "轻步兵"), List.of("standingArmy")),
            entry("U026", "M01", "恶魔军团", "front", "魔族", 85, 80, 88, 55, 2, 65, 0.8, List.of("民兵", "低士气"), List.of())
    );

    private static Map.Entry<String, UnitConfig> entry(
            String id, String nationId, String name, String line, String type,
            int attack, int defense, int morale, int mobility, int range, int siege,
            double supply, List<String> counters, List<String> requiresTech) {
        return Map.entry(id, new UnitConfig(id, nationId, name, line, type, attack, defense,
                morale, mobility, range, siege, supply, counters, requiresTech));
    }

    public static UnitConfig get(String id) {
        return ALL.get(id);
    }

    private Units() {
    }
}
