package com.wugame.data;

import java.util.List;
import java.util.Map;

/**
 * 阵型、装备、国家行动、外交行动静态数据
 * （对应 shared/gameData.js 的 FORMATIONS/EQUIPMENT/NATIONAL_ACTIONS/DIPLOMACY_ACTIONS）。
 */
public final class GameActions {

    private GameActions() {
    }

    /**
     * 阵型配置。
     */
    public record FormationConfig(
            String id, String name,
            double front, double middle, double back,
            int mobility, double casualty, List<String> requiresTech
    ) {
    }

    /** 全部阵型 */
    public static final Map<String, FormationConfig> FORMATIONS = Map.of(
            "balanced", new FormationConfig("balanced", "均衡阵", 1, 1, 1, 0, 1, List.of()),
            "defensive", new FormationConfig("defensive", "防御阵", 1.12, 0.95, 0.95, -1, 0.88, List.of("militaryTactics")),
            "assault", new FormationConfig("assault", "突击阵", 0.95, 1.15, 0.9, 1, 1.12, List.of("militaryTactics")),
            "ranged", new FormationConfig("ranged", "远程阵", 0.9, 0.95, 1.18, -1, 1, List.of("standingArmy")),
            "siege", new FormationConfig("siege", "攻城阵", 1.05, 1.1, 0.95, -1, 1.08, List.of("defenseEngineering")),
            "encircle", new FormationConfig("encircle", "包围阵", 0.95, 1.08, 1.02, 0, 1.18, List.of("nationalLogistics"))
    );

    /**
     * 装备配置。
     */
    public record EquipmentConfig(
            String id, String name, double attackFactor, double defenseFactor, List<String> requiresTech
    ) {
    }

    /** 全部装备 */
    public static final Map<String, EquipmentConfig> EQUIPMENT = Map.of(
            "crude", new EquipmentConfig("crude", "粗制装备", 0.9, 0.9, List.of()),
            "standard", new EquipmentConfig("standard", "制式装备", 1, 1, List.of()),
            "fine", new EquipmentConfig("fine", "精钢装备", 1.12, 1.12, List.of("standardEquipment")),
            "magic", new EquipmentConfig("magic", "魔法装备", 1.18, 1.18, List.of("basicEducation")),
            "rune", new EquipmentConfig("rune", "符文装备", 1.25, 1.35, List.of("standardEquipment"))
    );

    /**
     * 国家行动配置。
     */
    public record NationalActionConfig(
            String id, String name, int cooldown, Map<String, Integer> cost,
            List<String> requiresTech, String description, String nationOnly
    ) {
    }

    /** 全部国家行动 */
    public static final Map<String, NationalActionConfig> NATIONAL_ACTIONS = Map.of(
            "recruit", new NationalActionConfig("recruit", "临时征兵", 5, Map.of("gold", 80, "food", 100),
                    List.of(), "快速增加兵力，但会提高战争疲劳并轻微降低幸福度。", null),
            "train", new NationalActionConfig("train", "整军训练", 4, Map.of("gold", 60, "food", 80),
                    List.of("militaryTactics"), "提高士气，并略微降低战斗失利后的崩盘风险。", null),
            "festival", new NationalActionConfig("festival", "安民庆典", 8, Map.of("gold", 100, "food", 120),
                    List.of(), "提高幸福与稳定，适合战后恢复。", null),
            "scout", new NationalActionConfig("scout", "边境侦察", 3, Map.of("gold", 55),
                    List.of("intelligenceNetwork"), "降低当前选中敌方节点警戒，创造偷袭机会。", null),
            "pray", new NationalActionConfig("pray", "信仰赐福", 10, Map.of("faith", 70),
                    List.of(), "消耗信仰，短期提高士气、稳定和战斗表现。", "N05")
    );

    /**
     * 外交行动配置。
     */
    public record DiplomacyActionConfig(
            String id, String name, Map<String, Integer> cost, String description
    ) {
    }

    /** 全部外交行动 */
    public static final Map<String, DiplomacyActionConfig> DIPLOMACY_ACTIONS = Map.of(
            "improve", new DiplomacyActionConfig("improve", "积极交易", Map.of("gold", 60),
                    "提高双方关系并增加贸易收益。"),
            "embargo", new DiplomacyActionConfig("embargo", "禁止交易", Map.of(),
                    "降低关系，但可压制对方经济并提高战争倾向。"),
            "alliance", new DiplomacyActionConfig("alliance", "提出结盟", Map.of("diplomacy", 8),
                    "关系和共同威胁足够时可结盟。"),
            "aid", new DiplomacyActionConfig("aid", "请求援助", Map.of("diplomacy", 5),
                    "请求盟友提供资源援助。")
    );

    /**
     * 税收政策配置（对应 gameData.js TAX_POLICIES）。
     */
    public record TaxPolicyConfig(
            String id, String name,
            double income, double happiness, double stability, double output, double rebellion
    ) {
    }

    /** 全部税收政策 */
    public static final Map<String, TaxPolicyConfig> TAX_POLICIES = Map.of(
            "relief", new TaxPolicyConfig("relief", "免税/救济", 0.35, 0.1, 0.05, 1.03, 0.2),
            "low", new TaxPolicyConfig("low", "低税", 0.75, 0.04, 0.02, 1.02, 0.5),
            "standard", new TaxPolicyConfig("standard", "标准税", 1.0, 0, 0, 1.0, 1.0),
            "high", new TaxPolicyConfig("high", "高税", 1.3, -0.05, -0.03, 0.96, 1.8),
            "wartime", new TaxPolicyConfig("wartime", "战时重税", 1.65, -0.12, -0.08, 0.9, 2.8),
            "harsh", new TaxPolicyConfig("harsh", "苛税", 2.0, -0.22, -0.15, 0.82, 4.0)
    );

    /**
     * 粮食政策配置（对应 gameData.js FOOD_POLICIES）。
     */
    public record FoodPolicyConfig(
            String id, String name,
            double peace, double war, double population, double morale, double happiness
    ) {
    }

    /** 全部粮食政策 */
    public static final Map<String, FoodPolicyConfig> FOOD_POLICIES = Map.of(
            "ration", new FoodPolicyConfig("ration", "节粮", 0.8, 0.9, -0.2, -0.05, -0.06),
            "standard", new FoodPolicyConfig("standard", "标准", 1.0, 1.25, 0, 0, 0),
            "abundant", new FoodPolicyConfig("abundant", "充足", 1.2, 1.45, 0.08, 0.04, 0.04),
            "military", new FoodPolicyConfig("military", "军粮优先", 1.05, 1.65, -0.05, 0.1, -0.05),
            "relief", new FoodPolicyConfig("relief", "救济优先", 1.25, 1.35, 0.03, -0.03, 0.08)
    );
}
