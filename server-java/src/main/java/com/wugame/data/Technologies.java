package com.wugame.data;

import java.util.List;
import java.util.Map;

/**
 * 科技静态数据（对应 shared/gameData.js 的 TECHNOLOGIES）。
 */
public final class Technologies {

    /**
     * 科技配置。
     */
    public record TechConfig(
            String id, String name, int tier, String category,
            List<String> requires, Map<String, Integer> cost, int days,
            String unlockText, Map<String, Double> modifiers
    ) {
    }

    /** 全部科技 */
    public static final Map<String, TechConfig> ALL = Map.ofEntries(
            Map.entry("landSurvey", new TechConfig("landSurvey", "土地测绘", 1, "内政开发",
                    List.of(), Map.of("knowledge", 55, "gold", 50), 4,
                    "完成基础土地丈量，解锁更多可开发土地，国家建设空间提高。",
                    Map.of("landAccess", 0.06))),

            Map.entry("agriculture", new TechConfig("agriculture", "农业组织", 1, "自动化",
                    List.of(), Map.of("knowledge", 70, "gold", 60), 5,
                    "农田开始自动化运转，粮食产出提高。",
                    Map.of("food", 0.12, "landAccess", 0.02))),

            Map.entry("taxSystem", new TechConfig("taxSystem", "户籍与税制", 1, "内政",
                    List.of(), Map.of("knowledge", 75, "gold", 80), 5,
                    "税收更稳定，金币收入提高，高税带来的混乱略微降低。",
                    Map.of("gold", 0.1, "stability", 0.04))),

            Map.entry("basicEducation", new TechConfig("basicEducation", "基础教育", 1, "科研",
                    List.of(), Map.of("knowledge", 85, "gold", 90), 6,
                    "研究效率提高，并解锁更高阶科技。",
                    Map.of("knowledge", 0.15))),

            Map.entry("cityPlanning", new TechConfig("cityPlanning", "基础城市规划", 1, "建设",
                    List.of("landSurvey"), Map.of("knowledge", 90, "gold", 100), 6,
                    "城市扩建开始成体系推进，可开发土地和建筑等级上限提高。",
                    Map.of("landAccess", 0.08, "landEfficiency", 0.05, "buildingLevelCap", 1.0))),

            Map.entry("frontierDevelopment", new TechConfig("frontierDevelopment", "边地开垦", 2, "内政开发",
                    List.of("agriculture", "cityPlanning"), Map.of("knowledge", 130, "gold", 130, "wood", 60), 7,
                    "组织移民、道路和灌溉队进入边地，可开发土地明显增加，国内建设上限继续提高。",
                    Map.of("landAccess", 0.12, "buildingLevelCap", 1.0))),

            Map.entry("militaryTactics", new TechConfig("militaryTactics", "兵法", 1, "军事",
                    List.of("basicEducation"), Map.of("knowledge", 110, "gold", 100), 6,
                    "解锁防御阵、突击阵等基础阵型，并开放更系统的军队训练。",
                    Map.of("morale", 0.04))),

            Map.entry("roadBuilding", new TechConfig("roadBuilding", "道路建设", 2, "后勤",
                    List.of("cityPlanning"), Map.of("knowledge", 140, "gold", 160, "stone", 60), 7,
                    "支援和行军更快，贸易收益提高。",
                    Map.of("support", 1.0, "gold", 0.08, "landAccess", 0.08))),

            Map.entry("standingArmy", new TechConfig("standingArmy", "常备军制", 2, "军事",
                    List.of("taxSystem", "militaryTactics"), Map.of("knowledge", 155, "gold", 180, "ore", 60), 8,
                    "训练与征兵效率提高，军队士气更稳定。",
                    Map.of("recruit", 0.18, "morale", 0.06))),

            Map.entry("standardEquipment", new TechConfig("standardEquipment", "标准化军备", 2, "军工",
                    List.of("standingArmy"), Map.of("knowledge", 170, "gold", 200, "ore", 110), 8,
                    "装备产量提高，战斗损失后的恢复更快。",
                    Map.of("equipment", 0.2))),

            Map.entry("defenseEngineering", new TechConfig("defenseEngineering", "防御工程", 2, "防御",
                    List.of("cityPlanning"), Map.of("knowledge", 155, "gold", 180, "stone", 120), 8,
                    "城防与警戒提升，敌方偷袭更难成功。",
                    Map.of("defense", 5.0, "alert", 5.0))),

            Map.entry("intelligenceNetwork", new TechConfig("intelligenceNetwork", "情报网络", 2, "情报",
                    List.of("roadBuilding"), Map.of("knowledge", 190, "gold", 220), 9,
                    "偷袭判定更有利，侦察行动效果提高。",
                    Map.of("intelligence", 12.0))),

            Map.entry("nationalLogistics", new TechConfig("nationalLogistics", "国家物流", 3, "后勤",
                    List.of("roadBuilding", "frontierDevelopment"), Map.of("knowledge", 260, "gold", 320, "wood", 120, "stone", 120), 10,
                    "跨城支援、资源调配和长期战争能力提高。",
                    Map.of("support", 2.0, "fatigueRecovery", 0.12, "landAccess", 0.14, "buildingLevelCap", 1.0))),

            Map.entry("provincialGovernance", new TechConfig("provincialGovernance", "行省治理", 3, "内政开发",
                    List.of("frontierDevelopment", "nationalLogistics"), Map.of("knowledge", 280, "gold", 360, "stone", 140), 10,
                    "地方行政、户籍、仓储和交通体系成熟，国家发展上限大幅提高。",
                    Map.of("landAccess", 0.18, "landEfficiency", 0.08, "buildingLevelCap", 1.0)))
    );

    public static TechConfig get(String id) {
        return ALL.get(id);
    }

    private Technologies() {
    }
}
