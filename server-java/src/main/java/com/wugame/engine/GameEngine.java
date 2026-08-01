package com.wugame.engine;

import com.wugame.data.Buildings;
import com.wugame.data.GameActions;
import com.wugame.data.GameRules;
import com.wugame.data.MapEdges;
import com.wugame.data.MapNodes;
import com.wugame.data.Nations;
import com.wugame.data.Technologies;
import com.wugame.data.Units;
import com.wugame.model.FormationState;
import com.wugame.model.GameLog;
import com.wugame.model.GameState;
import com.wugame.model.NationState;
import com.wugame.model.NodeState;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 游戏引擎核心（对应 shared/gameEngine.js）。
 * 所有引擎函数均为纯函数：输入 GameState，输出新的 GameState（不修改入参），
 * 便于测试和与前端共享规则保持一致。
 *
 * 当前为骨架阶段，已实现：新游戏创建、每日推进、资源结算。
 * 后续待实现：建筑/科技/战斗/事件/AI 等（见 TODO 标注）。
 */
public final class GameEngine {

    private GameEngine() {
    }

    // ==================== 基础工具 ====================

    /** 数值钳制到 [min, max] */
    public static double clamp(double value, double min, double max) {
        return Math.min(max, Math.max(min, value));
    }

    public static int clamp(int value, int min, int max) {
        return Math.min(max, Math.max(min, value));
    }

    /** 随机整数 [min, max] 闭区间 */
    private static int randomInt(int min, int max) {
        return min + (int) (Math.random() * (max - min + 1));
    }

    private static String cryptoId() {
        return UUID.randomUUID().toString();
    }

    // ==================== 新游戏创建 ====================

    /**
     * 创建完整初始状态（对应 gameEngine.js createNewGame）。
     */
    public static GameState createNewGame(String playerNationId, String difficultyId) {
        var difficulty = GameRules.difficulty(difficultyId);
        String safeDifficulty = difficulty.id();
        String safePlayer = Nations.get(playerNationId) != null ? playerNationId : "N01";

        GameState state = new GameState();
        state.setDifficultyId(safeDifficulty);
        state.setPlayerNationId(safePlayer);

        // 初始化所有国家
        Map<String, NationState> nations = new LinkedHashMap<>();
        for (Nations.NationConfig cfg : Nations.ALL.values()) {
            boolean isPlayer = cfg.id().equals(safePlayer);
            boolean isDemon = cfg.id().equals("M01");
            double resourceFactor = isPlayer ? difficulty.playerResources() : 1;
            double growthFactor = isPlayer
                    ? difficulty.playerGrowth()
                    : isDemon ? difficulty.demonGrowth() : difficulty.aiGrowth();

            NationState n = new NationState();
            n.setId(cfg.id());
            n.setAlive(true);
            n.setIsPlayer(isPlayer);
            n.setGrowthFactor(growthFactor);
            n.setEventCooldown(isPlayer
                    ? randomInt(GameRules.PLAYER_INITIAL_EVENT_COOLDOWN[0], GameRules.PLAYER_INITIAL_EVENT_COOLDOWN[1])
                    : randomInt(GameRules.AI_INITIAL_EVENT_COOLDOWN[0], GameRules.AI_INITIAL_EVENT_COOLDOWN[1]));

            // 初始资源（玩家按难度倍率缩放）
            n.setPopulation(scale(cfg.starting().population(), resourceFactor));
            n.setFood(scale(cfg.starting().food(), resourceFactor));
            n.setGold(scale(cfg.starting().gold(), resourceFactor));
            n.setWood(scale(cfg.starting().wood(), resourceFactor));
            n.setStone(scale(cfg.starting().stone(), resourceFactor));
            n.setOre(scale(cfg.starting().ore(), resourceFactor));
            n.setMagicCrystal(scale(cfg.starting().magicCrystal(), resourceFactor));
            n.setBeastResource(scale(cfg.starting().beastResource(), resourceFactor));
            n.setRuneAlloy(scale(cfg.starting().runeAlloy(), resourceFactor));
            n.setWeapons(scale(cfg.starting().weapons(), resourceFactor));
            n.setArmor(scale(cfg.starting().armor(), resourceFactor));
            n.setFaith(scale(cfg.starting().faith(), resourceFactor));
            n.setKnowledge(scale(cfg.starting().knowledge(), resourceFactor));
            n.setArmy(scale(cfg.starting().army(), resourceFactor));
            n.setStability(cfg.starting().stability());
            n.setHappiness(cfg.starting().happiness());
            n.setDiplomacy(cfg.starting().diplomacy());
            n.setMorale(cfg.starting().morale());
            n.setWarFatigue(cfg.starting().warFatigue());

            // 初始建筑（全部 0 级）
            Map<String, Integer> buildings = new LinkedHashMap<>();
            for (String bid : Buildings.ALL.keySet()) {
                buildings.put(bid, 0);
            }
            n.setBuildings(buildings);

            // 初始工人（全部 0）
            Map<String, Integer> workers = new LinkedHashMap<>();
            for (String bid : Buildings.ALL.keySet()) {
                workers.put(bid, 0);
            }
            n.setBuildingWorkers(workers);

            nations.put(cfg.id(), n);
        }
        state.setNations(nations);

        // 初始化外交关系
        for (NationState a : nations.values()) {
            for (NationState b : nations.values()) {
                if (a.getId().equals(b.getId())) continue;
                boolean demonInvolved = a.getId().equals("M01") || b.getId().equals("M01");
                a.getRelations().put(b.getId(), demonInvolved ? -80 : getInitialRelation(a.getId(), b.getId()));
            }
        }

        // 初始化地图节点
        Map<String, NodeState> nodes = new LinkedHashMap<>();
        for (MapNodes.NodeConfig cfg : MapNodes.ALL.values()) {
            NodeState node = new NodeState();
            node.setId(cfg.id());
            node.setNationId(cfg.nationId());
            node.setName(cfg.name());
            node.setCapital(cfg.capital());
            node.setTerrain(cfg.terrain());
            node.setLand(cfg.land());
            node.setGarrison(cfg.garrison());
            node.setDefense(cfg.defense());
            node.setAlert(cfg.alert());
            node.setDevelopment(cfg.development());
            node.setFoodPotential(cfg.foodPotential());
            node.setOrePotential(cfg.orePotential());
            node.setStrategicValue(cfg.strategicValue());
            node.setX(cfg.x());
            node.setY(cfg.y());
            node.setOwnerId(cfg.nationId());
            node.setOriginalOwnerId(cfg.nationId());
            node.setBesieged(false);
            node.setDamaged(0);
            nodes.put(cfg.id(), node);
        }
        state.setNodes(nodes);

        // 玩家默认编队
        state.setFormation(createDefaultFormation(safePlayer));

        // 开局日志
        GameLog log = new GameLog();
        log.setId(cryptoId());
        log.setDay(1);
        log.setType("system");
        log.setTitle("开局");
        log.setText("你选择了" + Nations.get(safePlayer).name() + "。世界仍处在短暂的和平里，但魔王城的阴影已经压在边境。");
        log.setMajor(true);
        state.setLogs(new ArrayList<>(List.of(log)));

        state.setSelectedNodeId(Nations.get(safePlayer).capitalId());
        state.setAiEventCooldown(randomInt(1, 2));
        state.setLastAutoSaveAt(System.currentTimeMillis());
        return state;
    }

    private static double scale(double value, double factor) {
        return Math.round(value * factor);
    }

    /** 初始外交关系表 */
    private static int getInitialRelation(String a, String b) {
        String pair = a.compareTo(b) <= 0 ? a + "-" + b : b + "-" + a;
        return switch (pair) {
            case "N01-N02" -> 45;
            case "N01-N03" -> 55;
            case "N01-N04" -> 50;
            case "N01-N05" -> 60;
            case "N02-N03" -> 35;
            case "N02-N04" -> 40;
            case "N02-N05" -> 45;
            case "N03-N04" -> 38;
            case "N03-N05" -> 55;
            case "N04-N05" -> 50;
            default -> 45;
        };
    }

    /**
     * 创建玩家默认编队（对应 gameEngine.js createDefaultFormation）。
     * 前军 42%、中军 32%、后军补齐，兵种取自国家兵种池。
     */
    public static FormationState createDefaultFormation(String nationId) {
        var cfg = Nations.get(nationId);
        List<String> pool = cfg != null ? cfg.unitPool() : List.of();
        String front = pool.stream().filter(id -> "front".equals(Units.get(id) == null ? null : Units.get(id).line())).findFirst().orElse(pool.isEmpty() ? "U002" : pool.get(0));
        String middle = pool.stream().filter(id -> "middle".equals(Units.get(id) == null ? null : Units.get(id).line())).findFirst().orElse(front);
        String back = pool.stream().filter(id -> "back".equals(Units.get(id) == null ? null : Units.get(id).line())).findFirst().orElse(middle);

        double committed = Math.max(1, cfg != null ? cfg.starting().army() : 1000);
        int frontSoldiers = (int) Math.round(committed * 0.42);
        int middleSoldiers = (int) Math.round(committed * 0.32);

        FormationState formation = new FormationState();
        formation.setFormationId("balanced");

        FormationState.FormationSlot frontSlot = new FormationState.FormationSlot();
        frontSlot.setUnitId(front);
        frontSlot.setSoldiers(frontSoldiers);
        frontSlot.setWeapon("standard");
        frontSlot.setArmor("standard");

        FormationState.FormationSlot middleSlot = new FormationState.FormationSlot();
        middleSlot.setUnitId(middle);
        middleSlot.setSoldiers(middleSoldiers);
        middleSlot.setWeapon("standard");
        middleSlot.setArmor("standard");

        FormationState.FormationSlot backSlot = new FormationState.FormationSlot();
        backSlot.setUnitId(back);
        backSlot.setSoldiers((int) Math.max(1, committed - frontSoldiers - middleSoldiers));
        backSlot.setWeapon("standard");
        backSlot.setArmor("standard");

        formation.setFront(frontSlot);
        formation.setMiddle(middleSlot);
        formation.setBack(backSlot);
        formation.setReserve(0);
        return formation;
    }

    // ==================== 每日推进 ====================

    /**
     * 推进一天（对应 gameEngine.js advanceOneDay）。
     * 顺序：建筑完工 → 科技完成 → 冷却递减 → 资源增长。
     * TODO: AI 行动、随机事件、胜负判定。
     */
    public static GameState advanceOneDay(GameState state) {
        if (state.getGameOver() != null || state.getPendingEvent() != null) {
            return state;
        }
        state.setDay(state.getDay() + 1);

        for (NationState nation : state.getNations().values()) {
            if (!Boolean.TRUE.equals(nation.getAlive())) continue;
            processConstruction(state, nation);
            processResearch(state, nation);
            tickCooldowns(nation);
            applyDailyNationGrowth(state, nation);
        }

        runAiStrategicTick(state);
        GameEvents.maybeTriggerRandomEvents(state);
        checkGameOver(state);
        return state;
    }

    private static void processConstruction(GameState state, NationState nation) {
        List<Map<String, Object>> queue = nation.getConstructionQueue();
        if (queue == null || queue.isEmpty()) return;

        List<Map<String, Object>> completed = new ArrayList<>();
        for (Map<String, Object> item : queue) {
            int remaining = ((Number) item.getOrDefault("remainingDays", 0)).intValue() - 1;
            item.put("remainingDays", remaining);
            if (remaining <= 0) completed.add(item);
        }
        // 保留未完工的（remainingDays > 0），移除已完工的（remainingDays <= 0）
        queue.removeIf(item -> ((Number) item.getOrDefault("remainingDays", 1)).intValue() <= 0);

        for (Map<String, Object> item : completed) {
            String buildingId = (String) item.get("buildingId");
            nation.getBuildings().merge(buildingId, 1, Integer::sum);
            if (Boolean.TRUE.equals(nation.getIsPlayer())) {
                addLog(state, "build", "建筑完工",
                        Buildings.get(buildingId) != null ? Buildings.get(buildingId).name() + "已经完工，新的产出从今天开始计入。" : buildingId + "完工");
            }
        }
    }

    private static void processResearch(GameState state, NationState nation) {
        Map<String, Object> research = nation.getCurrentResearch();
        if (research == null) return;

        int remaining = ((Number) research.getOrDefault("remainingDays", 0)).intValue() - 1;
        research.put("remainingDays", remaining);
        if (remaining > 0) return;

        String techId = (String) research.get("techId");
        nation.getTechnologies().add(techId);
        nation.setCurrentResearch(null);
        if (Boolean.TRUE.equals(nation.getIsPlayer())) {
            addLog(state, "tech", "科技完成", techId + "研究完成", true);
        }
    }

    private static void tickCooldowns(NationState nation) {
        Map<String, Integer> cooldowns = nation.getActionCooldowns();
        if (cooldowns == null) return;
        for (String key : cooldowns.keySet()) {
            cooldowns.put(key, Math.max(0, cooldowns.get(key) - 1));
        }
    }

    /** 每日国家资源增长（对应 gameEngine.js applyDailyNationGrowth，补齐税收/建筑/人口联动） */
    private static void applyDailyNationGrowth(GameState state, NationState nation) {
        var cfg = Nations.get(nation.getId());
        if (cfg == null) return;

        var tax = GameActions.TAX_POLICIES.getOrDefault(nation.getTaxPolicy(), GameActions.TAX_POLICIES.get("standard"));
        Map<String, Double> buildingEffects = getBuildingEffects(nation);
        Map<String, Double> techEffects = getTechEffects(nation);
        Map<String, Double> rates = calculateDailyResourceRates(state, nation.getId());

        // 人口增长：粮食耗尽时人口下降；否则按国家成长率增长
        boolean foodShortage = nation.getFood() <= 0;
        double growthRate = cfg.growth().population() / 100.0 * nation.getGrowthFactor();
        double effectiveGrowthRate = foodShortage ? -0.02 : growthRate;

        double oldPopulation = nation.getPopulation();
        double newPopulation = Math.max(0, oldPopulation + oldPopulation * effectiveGrowthRate);
        nation.setPopulation((double) Math.round(newPopulation));

        // 资源结算
        nation.setFood((double) Math.round(Math.max(0, nation.getFood() + rates.getOrDefault("food", 0.0))));
        nation.setGold((double) Math.round(Math.max(0, nation.getGold() + rates.getOrDefault("gold", 0.0))));
        nation.setWood((double) Math.round(Math.max(0, nation.getWood() + rates.getOrDefault("wood", 0.0))));
        nation.setStone((double) Math.round(Math.max(0, nation.getStone() + rates.getOrDefault("stone", 0.0))));
        nation.setOre((double) Math.round(Math.max(0, nation.getOre() + rates.getOrDefault("ore", 0.0))));
        nation.setKnowledge((double) Math.round(Math.max(0, nation.getKnowledge() + rates.getOrDefault("knowledge", 0.0))));
        nation.setFaith((double) Math.round(Math.max(0, nation.getFaith() + rates.getOrDefault("faith", 0.0))));
        nation.setWeapons((double) Math.round(Math.max(0, nation.getWeapons() + rates.getOrDefault("weapons", 0.0))));
        nation.setArmor((double) Math.round(Math.max(0, nation.getArmor() + rates.getOrDefault("armor", 0.0))));
        nation.setArmy((double) Math.round(Math.max(0, nation.getArmy() + rates.getOrDefault("army", 0.0))));

        // 人口骤降惩罚：按下降比例计算，人口流失越严重、稳定/幸福降幅越大
        double populationDropPenalty = 0;
        if (oldPopulation > newPopulation && oldPopulation > 0) {
            double dropRatio = (oldPopulation - newPopulation) / oldPopulation;
            // 每 1% 人口流失惩罚 0.5 点，封顶 8 点
            populationDropPenalty = Math.min(8.0, dropRatio * 100 * 0.5);
        }
        double happiness = nation.getHappiness()
                + tax.happiness()
                + (buildingEffects.getOrDefault("happiness", 0.0))
                - (foodShortage ? 0.8 : 0)
                - populationDropPenalty;
        nation.setHappiness(clamp(happiness, 0, 100));

        // 稳定度：税收 + 科技 + 幸福度正向激励 + 缺粮惩罚 + 人口骤降惩罚
        double happinessBonus = nation.getHappiness() > 70 ? 0.03 : 0;
        double stability = nation.getStability()
                + tax.stability()
                + (techEffects.getOrDefault("stability", 0.0))
                + happinessBonus
                - (foodShortage ? 0.6 : 0)
                - populationDropPenalty;
        nation.setStability(clamp(stability, 0, 100));

        // 士气：建筑 + 科技 - 战争疲劳
        double morale = nation.getMorale()
                + (buildingEffects.getOrDefault("morale", 0.0))
                + (techEffects.getOrDefault("morale", 0.0))
                - nation.getWarFatigue() / 800.0;
        nation.setMorale(clamp(morale, 0, 100));

        // 战争疲劳恢复
        double fatigueRecovery = cfg.growth().fatigueRecovery()
                + (buildingEffects.getOrDefault("fatigueRecovery", 0.0))
                + (techEffects.getOrDefault("fatigueRecovery", 0.0));
        nation.setWarFatigue(clamp(
                nation.getWarFatigue() - fatigueRecovery * nation.getGrowthFactor(),
                0, 100));

        if (nation.getBlessingDays() != null && nation.getBlessingDays() > 0) {
            nation.setBlessingDays(nation.getBlessingDays() - 1);
        }
    }

    /**
     * 计算每日资源速率（对应 gameEngine.js calculateDailyResourceRates）。
     * 供结算与 UI 展示复用，保证两处数值一致。
     */
    public static Map<String, Double> calculateDailyResourceRates(GameState state, String nationId) {
        NationState nation = state.getNations().get(nationId);
        if (nation == null) return Map.of();

        var cfg = Nations.get(nationId);
        var tax = GameActions.TAX_POLICIES.getOrDefault(nation.getTaxPolicy(), GameActions.TAX_POLICIES.get("standard"));
        Map<String, Double> rates = new LinkedHashMap<>();
        double atWarPenalty = 1 - nation.getWarFatigue() / 200.0;
        double stabilityFactor = clamp(nation.getStability() / 75.0, 0.45, 1.25);
        double blessingFactor = nation.getBlessingDays() != null && nation.getBlessingDays() > 0 ? 1.12 : 1;
        double outputFactor = tax.output() * nation.getGrowthFactor() * atWarPenalty * stabilityFactor * blessingFactor;

        boolean atWar = nation.getAtWarWith() != null && !nation.getAtWarWith().isEmpty();
        // 平民粮食消耗：每 1000 人口 4.5 粮/天（原 6，调低让前期粮产可支撑）
        double civilianFoodDemand = (nation.getPopulation() / 1000.0) * 4.5;
        double armyFoodDemand = (nation.getArmy() / 1000.0) * (atWar ? 13 : 10);
        double foodDemandFactor = nationId.equals("M01") ? 0.22 : 1;

        double baseKnowledge = (nation.getPopulation() / 1000.0) * 0.25 * (1 + cfg.growth().research() * 3);

        rates.put("food", -(civilianFoodDemand + armyFoodDemand) * foodDemandFactor);
        rates.put("gold", (nation.getPopulation() / 1000.0) * 3.2 * tax.income());
        rates.put("wood", 0.0);
        rates.put("stone", 0.0);
        rates.put("ore", 0.0);
        rates.put("knowledge", baseKnowledge);
        rates.put("faith", nationId.equals("N05") ? 2.0 + nation.getFaith() / 1000.0 : cfg.growth().faith() * 3);
        rates.put("weapons", 0.0);
        rates.put("armor", 0.0);
        // 基础征兵：所有国家每 1000 人口每日自然征 0.5 兵（玩家/AI 都能缓慢扩军）
        rates.put("army", (nation.getPopulation() / 1000.0) * 0.5);

        if (nationId.equals("M01")) {
            rates.put("food", rates.get("food") + 42 * nation.getGrowthFactor());
            rates.put("gold", rates.get("gold") + 36 * nation.getGrowthFactor());
            rates.put("ore", rates.get("ore") + 24 * nation.getGrowthFactor());
            rates.put("knowledge", rates.get("knowledge") + 6 * nation.getGrowthFactor());
            // 魔王城兵力增速调低：+26 → +14，避免后期无限碾压
            rates.put("army", rates.get("army") + 14 * nation.getGrowthFactor());
        }

        // 宗教国家额外产出
        if (nationId.equals("N05")) {
            rates.put("knowledge", rates.get("knowledge") + 2 + Math.min(3, nation.getFaith() / 180.0));
            rates.put("gold", rates.get("gold") + 4);
        }

        // 建筑产出
        for (Map.Entry<String, Integer> e : nation.getBuildings().entrySet()) {
            var building = Buildings.get(e.getKey());
            int level = e.getValue();
            if (building == null || level <= 0) continue;
            int workers = Math.max(0, nation.getBuildingWorkers().getOrDefault(e.getKey(), 0));
            int capacity = level * GameRules.BUILDING_WORKER_CAPACITY_PER_LEVEL;
            double workerFactor = capacity > 0 ? clamp((double) workers / capacity, 0, 1.25) : 0;
            for (Map.Entry<String, Double> prod : building.production().entrySet()) {
                rates.merge(prod.getKey(), prod.getValue() * level * workerFactor * outputFactor, Double::sum);
            }
            if (building.modifiers().containsKey("recruit")) {
                rates.merge("army", workers * 0.012 * (1 + building.modifiers().get("recruit")) * nation.getGrowthFactor(), Double::sum);
            }
        }
        return rates;
    }

    // ==================== 查询辅助函数 ====================

    /** 获取某国拥有的节点（对应 getOwnedNodes） */
    public static List<NodeState> getOwnedNodes(GameState state, String nationId) {
        List<NodeState> result = new ArrayList<>();
        for (NodeState node : state.getNodes().values()) {
            if (nationId.equals(node.getOwnerId())) {
                result.add(node);
            }
        }
        return result;
    }

    /** 获取某节点相邻节点 id（对应 getNeighborIds） */
    public static List<String> getNeighborIds(String nodeId) {
        return MapEdges.neighborsOf(nodeId);
    }

    /** 获取某国可攻击的相邻敌国节点（对应 getAdjacentTargets） */
    public static List<NodeState> getAdjacentTargets(GameState state, String nationId) {
        List<String> owned = new ArrayList<>();
        for (NodeState node : getOwnedNodes(state, nationId)) {
            owned.add(node.getId());
        }
        Map<String, NodeState> targets = new LinkedHashMap<>();
        for (String nodeId : owned) {
            for (String neighbor : getNeighborIds(nodeId)) {
                NodeState node = state.getNodes().get(neighbor);
                if (node != null && !nationId.equals(node.getOwnerId())) {
                    targets.put(neighbor, node);
                }
            }
        }
        return new ArrayList<>(targets.values());
    }

    /** 国家人口使用情况（对应 getPopulationUsage） */
    public static Map<String, Object> getPopulationUsage(GameState state, String nationId) {
        NationState nation = state.getNations().get(nationId);
        int population = (int) Math.round(nation.getPopulation());
        int army = (int) Math.round(nation.getArmy());
        int workers = 0;
        for (int w : nation.getBuildingWorkers().values()) {
            workers += Math.max(0, w);
        }
        int idle = Math.max(0, population - army - workers);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("population", population);
        result.put("army", army);
        result.put("workers", workers);
        result.put("idle", idle);
        return result;
    }

    /** 建筑工人容量（对应 getBuildingWorkerCapacity） */
    public static int getBuildingWorkerCapacity(NationState nation, String buildingId) {
        int level = nation.getBuildings().getOrDefault(buildingId, 0);
        return Math.max(0, level) * GameRules.BUILDING_WORKER_CAPACITY_PER_LEVEL;
    }

    /** 国家土地使用情况（对应 getNationLandUsage） */
    public static Map<String, Object> getNationLandUsage(GameState state, String nationId) {
        NationState nation = state.getNations().get(nationId);
        Map<String, Double> techEffects = getTechEffects(nation);

        int potentialLand = 0;
        for (NodeState node : getOwnedNodes(state, nationId)) {
            potentialLand += node.getLand();
        }

        double unlockedRatio = clamp(GameRules.BASE_USABLE_LAND_RATIO + techEffects.getOrDefault("landAccess", 0.0),
                GameRules.BASE_USABLE_LAND_RATIO, 1.0);
        int rawUnlockedLand = Math.max(GameRules.MIN_STARTING_USABLE_LAND, (int) Math.round(potentialLand * unlockedRatio));
        int totalLand = Math.min(potentialLand,
                (int) Math.round(rawUnlockedLand * (1 + techEffects.getOrDefault("landEfficiency", 0.0))));

        int usedByBuildings = 0;
        for (Map.Entry<String, Integer> e : nation.getBuildings().entrySet()) {
            var building = Buildings.get(e.getKey());
            if (building != null) {
                usedByBuildings += building.land() * e.getValue();
            }
        }
        int queued = 0;
        for (Map<String, Object> item : nation.getConstructionQueue()) {
            var building = Buildings.get((String) item.get("buildingId"));
            if (building != null) {
                queued += building.land();
            }
        }

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("totalLand", totalLand);
        result.put("potentialLand", potentialLand);
        result.put("lockedLand", Math.max(0, potentialLand - totalLand));
        result.put("unlockedRatio", Math.round(unlockedRatio * 100.0) / 100.0);
        result.put("usedLand", usedByBuildings + queued);
        result.put("freeLand", totalLand - usedByBuildings - queued);
        return result;
    }

    /** 获取建筑效果汇总（对应 gameEngine.js getBuildingEffects） */
    public static Map<String, Double> getBuildingEffects(NationState nation) {
        Map<String, Double> effects = new LinkedHashMap<>();
        for (Map.Entry<String, Integer> e : nation.getBuildings().entrySet()) {
            var building = Buildings.get(e.getKey());
            int count = e.getValue();
            if (building == null || count <= 0) continue;
            for (Map.Entry<String, Double> prod : building.production().entrySet()) {
                effects.merge(prod.getKey(), prod.getValue() * count, Double::sum);
            }
            for (Map.Entry<String, Double> mod : building.modifiers().entrySet()) {
                effects.merge(mod.getKey(), mod.getValue() * count, Double::sum);
            }
        }
        return effects;
    }

    /** 获取科技效果汇总（对应 getTechEffects） */
    public static Map<String, Double> getTechEffects(NationState nation) {
        Map<String, Double> effects = new LinkedHashMap<>();
        for (String techId : nation.getTechnologies()) {
            var tech = Technologies.get(techId);
            if (tech == null) continue;
            for (Map.Entry<String, Double> mod : tech.modifiers().entrySet()) {
                effects.merge(mod.getKey(), mod.getValue(), Double::sum);
            }
        }
        return effects;
    }

    /** 建筑等级上限（对应 getBuildingLevelCap） */
    public static int getBuildingLevelCap(NationState nation, Buildings.BuildingConfig building) {
        if (building == null) return 0;
        int techCap = (int) Math.round(getTechEffects(nation).getOrDefault("buildingLevelCap", 0.0));
        int cap = clamp(GameRules.BASE_BUILDING_LEVEL_CAP + techCap, 1, 5);
        return Math.min(building.maxLevel(), cap);
    }

    /** 是否可负担花费（对应 canAfford） */
    public static boolean canAfford(NationState nation, Map<String, Integer> cost) {
        for (Map.Entry<String, Integer> e : cost.entrySet()) {
            double have = getNationResource(nation, e.getKey());
            if (have < e.getValue()) return false;
        }
        return true;
    }

    private static double getNationResource(NationState nation, String key) {
        return switch (key) {
            case "population" -> nation.getPopulation();
            case "food" -> nation.getFood();
            case "gold" -> nation.getGold();
            case "wood" -> nation.getWood();
            case "stone" -> nation.getStone();
            case "ore" -> nation.getOre();
            case "faith" -> nation.getFaith();
            case "knowledge" -> nation.getKnowledge();
            case "weapons" -> nation.getWeapons();
            case "armor" -> nation.getArmor();
            case "army" -> nation.getArmy();
            case "diplomacy" -> nation.getDiplomacy();
            default -> 0;
        };
    }

    /** 未解锁科技 id 列表（对应 getMissingTechIds） */
    public static List<String> getMissingTechIds(NationState nation, List<String> requiresTech) {
        List<String> missing = new ArrayList<>();
        if (requiresTech == null) return missing;
        for (String id : requiresTech) {
            if (!nation.getTechnologies().contains(id)) {
                missing.add(id);
            }
        }
        return missing;
    }

    /** 是否已解锁（对应 isUnlockedByTech） */
    public static boolean isUnlockedByTech(NationState nation, List<String> requiresTech) {
        return getMissingTechIds(nation, requiresTech).isEmpty();
    }

    /** 未解锁科技名列表（对应 getMissingTechNames） */
    public static String requirementText(NationState nation, List<String> requiresTech) {
        List<String> missing = getMissingTechIds(nation, requiresTech);
        if (missing.isEmpty()) return "";
        StringBuilder sb = new StringBuilder("需要先完成：");
        for (int i = 0; i < missing.size(); i++) {
            if (i > 0) sb.append("、");
            var tech = Technologies.get(missing.get(i));
            sb.append(tech != null ? tech.name() : missing.get(i));
        }
        return sb.append("。").toString();
    }

    /** 消耗资源（对应 spendCost） */
    private static void spendCost(NationState nation, Map<String, Integer> cost) {
        for (Map.Entry<String, Integer> e : cost.entrySet()) {
            setNationResource(nation, e.getKey(), Math.max(0, getNationResource(nation, e.getKey()) - e.getValue()));
        }
    }

    private static void setNationResource(NationState nation, String key, double value) {
        switch (key) {
            case "food" -> nation.setFood(value);
            case "gold" -> nation.setGold(value);
            case "wood" -> nation.setWood(value);
            case "stone" -> nation.setStone(value);
            case "ore" -> nation.setOre(value);
            case "faith" -> nation.setFaith(value);
            case "knowledge" -> nation.setKnowledge(value);
            case "weapons" -> nation.setWeapons(value);
            case "armor" -> nation.setArmor(value);
            case "army" -> nation.setArmy(value);
            case "diplomacy" -> nation.setDiplomacy(value);
            default -> {
            }
        }
    }

    // ==================== 行动函数 ====================

    /** 开始建设（对应 startConstruction） */
    public static GameState startConstruction(GameState state, String buildingId) {
        NationState nation = state.getNations().get(state.getPlayerNationId());
        var building = Buildings.get(buildingId);
        if (building == null) return state;

        if (!isUnlockedByTech(nation, building.requiresTech())) {
            addLog(state, "build", "建设未解锁", building.name() + "尚未解锁，" + requirementText(nation, building.requiresTech()));
            return state;
        }
        int currentLevel = nation.getBuildings().getOrDefault(buildingId, 0);
        // 计入队列中"未完工"的同类型建筑，避免重复建造导致完工后超出上限
        int queuedCount = countQueuedBuilding(nation, buildingId);
        int effectiveLevel = currentLevel + queuedCount;
        if (effectiveLevel >= building.maxLevel()) {
            addLog(state, "build", "无法建造", building.name() + "已经达到当前上限。");
            return state;
        }
        int levelCap = getBuildingLevelCap(nation, building);
        if (effectiveLevel >= levelCap) {
            addLog(state, "build", "发展上限不足",
                    building.name() + "当前最多建设到 Lv." + levelCap + "。继续研究内政开发、城市规划或行省治理后，才能提高上限。");
            return state;
        }
        Map<String, Object> land = getNationLandUsage(state, state.getPlayerNationId());
        int freeLand = (Integer) land.get("freeLand");
        if (freeLand < building.land()) {
            addLog(state, "build", "土地不足", "剩余土地不足，无法建造" + building.name() + "。");
            return state;
        }
        if (!canAfford(nation, building.cost())) {
            addLog(state, "build", "资源不足", "当前资源不足，无法开工" + building.name() + "。");
            return state;
        }
        spendCost(nation, building.cost());
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("id", cryptoId());
        item.put("buildingId", buildingId);
        item.put("remainingDays", building.days());
        item.put("totalDays", building.days());
        nation.getConstructionQueue().add(item);
        addLog(state, "build", "开始建设", building.name() + "已经开工，预计 " + building.days() + " 天后完成。");
        return state;
    }

    /** 统计某建筑在建造队列中未完工的数量 */
    private static int countQueuedBuilding(NationState nation, String buildingId) {
        int count = 0;
        for (Map<String, Object> item : nation.getConstructionQueue()) {
            if (buildingId.equals(item.get("buildingId"))) count++;
        }
        return count;
    }

    /** 开始研究（对应 startResearch） */
    public static GameState startResearch(GameState state, String techId) {
        NationState nation = state.getNations().get(state.getPlayerNationId());
        var tech = Technologies.get(techId);
        if (tech == null) return state;

        if (nation.getTechnologies().contains(techId)) {
            addLog(state, "tech", "无需研究", tech.name() + "已经完成。");
            return state;
        }
        if (nation.getCurrentResearch() != null) {
            String currentName = "未知科技";
            var currentTech = Technologies.get((String) nation.getCurrentResearch().get("techId"));
            if (currentTech != null) currentName = currentTech.name();
            addLog(state, "tech", "已有研究", "当前正在研究" + currentName + "。");
            return state;
        }
        List<String> missing = getMissingTechIds(nation, tech.requires());
        if (!missing.isEmpty()) {
            StringBuilder sb = new StringBuilder(tech.name() + "需要先完成：");
            for (int i = 0; i < missing.size(); i++) {
                if (i > 0) sb.append("、");
                var t = Technologies.get(missing.get(i));
                sb.append(t != null ? t.name() : missing.get(i));
            }
            addLog(state, "tech", "前置不足", sb.append("。").toString());
            return state;
        }
        if (!canAfford(nation, tech.cost())) {
            addLog(state, "tech", "资源不足", "当前资源不足，无法研究" + tech.name() + "。");
            return state;
        }
        spendCost(nation, tech.cost());
        Map<String, Object> research = new LinkedHashMap<>();
        research.put("techId", techId);
        research.put("remainingDays", tech.days());
        research.put("totalDays", tech.days());
        nation.setCurrentResearch(research);
        addLog(state, "tech", "开始研究", tech.name() + "已经立项，预计 " + tech.days() + " 天后完成。");
        return state;
    }

    /** 更新政策（对应 updatePolicy） */
    public static GameState updatePolicy(GameState state, String policyType, String value) {
        NationState nation = state.getNations().get(state.getPlayerNationId());
        if ("taxPolicy".equals(policyType)) {
            nation.setTaxPolicy(value);
        }
        return state;
    }

    /** 更新建筑工人（对应 updateBuildingWorkers） */
    public static GameState updateBuildingWorkers(GameState state, String buildingId, int value) {
        NationState nation = state.getNations().get(state.getPlayerNationId());
        if (nation.getBuildingWorkers() == null) {
            nation.setBuildingWorkers(new LinkedHashMap<>());
        }
        int nextValue = Math.max(0, value);
        int capacity = getBuildingWorkerCapacity(nation, buildingId);
        int otherWorkers = 0;
        for (Map.Entry<String, Integer> e : nation.getBuildingWorkers().entrySet()) {
            if (!e.getKey().equals(buildingId)) {
                otherWorkers += Math.max(0, e.getValue());
            }
        }
        int maxByPopulation = (int) Math.max(0, nation.getPopulation() - nation.getArmy() - otherWorkers);
        nation.getBuildingWorkers().put(buildingId, clamp(nextValue, 0, Math.min(capacity, maxByPopulation)));
        return state;
    }

    /** 更新编队字段（对应 updateFormation，支持 front.unitId 这类路径） */
    public static GameState updateFormation(GameState state, String path, Object value) {
        String[] parts = path.split("\\.");
        if (parts.length != 2) return state;
        String line = parts[0];
        String key = parts[1];
        NationState nation = state.getNations().get(state.getPlayerNationId());

        if ("unitId".equals(key)) {
            var unit = Units.get(String.valueOf(value));
            if (unit != null && !isUnlockedByTech(nation, unit.requiresTech())) {
                addLog(state, "battle", "编成未解锁", unit.name() + "尚未解锁，" + requirementText(nation, unit.requiresTech()));
                return state;
            }
        } else if ("weapon".equals(key) || "armor".equals(key)) {
            var equip = GameActions.EQUIPMENT.get(String.valueOf(value));
            if (equip != null && !isUnlockedByTech(nation, equip.requiresTech())) {
                addLog(state, "battle", "编成未解锁", equip.name() + "尚未解锁，" + requirementText(nation, equip.requiresTech()));
                return state;
            }
        }

        FormationState.FormationSlot slot = getFormationSlot(state.getFormation(), line);
        if (slot == null) return state;
        switch (key) {
            case "unitId" -> slot.setUnitId(String.valueOf(value));
            case "weapon" -> slot.setWeapon(String.valueOf(value));
            case "armor" -> slot.setArmor(String.valueOf(value));
            case "soldiers" -> slot.setSoldiers(parseInt(value, 0));
            default -> {
            }
        }
        return state;
    }

    private static FormationState.FormationSlot getFormationSlot(FormationState formation, String line) {
        return switch (line) {
            case "front" -> formation.getFront();
            case "middle" -> formation.getMiddle();
            case "back" -> formation.getBack();
            default -> null;
        };
    }

    /** 更新阵型（对应 updateFormationType） */
    public static GameState updateFormationType(GameState state, String formationId) {
        NationState nation = state.getNations().get(state.getPlayerNationId());
        var formation = GameActions.FORMATIONS.get(formationId);
        if (formation != null && !isUnlockedByTech(nation, formation.requiresTech())) {
            addLog(state, "battle", "阵型未解锁",
                    formation.name() + "尚未解锁，" + requirementText(nation, formation.requiresTech()));
            return state;
        }
        state.getFormation().setFormationId(formationId);
        return state;
    }

    /** 执行国家行动（对应 performNationalAction） */
    public static GameState performNationalAction(GameState state, String actionId, String targetNodeId) {
        NationState nation = state.getNations().get(state.getPlayerNationId());
        var action = GameActions.NATIONAL_ACTIONS.get(actionId);
        if (action == null) return state;

        if (action.nationOnly() != null && !action.nationOnly().equals(state.getPlayerNationId())) {
            addLog(state, "policy", "无法执行", action.name() + "是特定国家能力。");
            return state;
        }
        if (!isUnlockedByTech(nation, action.requiresTech())) {
            addLog(state, "policy", "行动未解锁", action.name() + "尚未解锁，" + requirementText(nation, action.requiresTech()));
            return state;
        }
        if (nation.getActionCooldowns().getOrDefault(actionId, 0) > 0) {
            addLog(state, "policy", "尚未冷却",
                    action.name() + "还需要 " + nation.getActionCooldowns().get(actionId) + " 天才能再次执行。");
            return state;
        }
        if (!canAfford(nation, action.cost())) {
            addLog(state, "policy", "资源不足", "当前资源不足，无法执行" + action.name() + "。");
            return state;
        }
        spendCost(nation, action.cost());
        nation.getActionCooldowns().put(actionId, action.cooldown());

        switch (actionId) {
            case "recruit" -> {
                Map<String, Object> usage = getPopulationUsage(state, state.getPlayerNationId());
                int amount = Math.min((int) Math.round(nation.getPopulation() * 0.025), (Integer) usage.get("idle"));
                nation.setArmy(nation.getArmy() + amount);
                nation.setHappiness(clamp(nation.getHappiness() - 2, 0, 100));
                nation.setWarFatigue(clamp(nation.getWarFatigue() + 3, 0, 100));
                addLog(state, "policy", "临时征兵", "征召了 " + formatNumber(amount) + " 名士兵，但民众压力与战争疲劳上升。");
            }
            case "train" -> {
                nation.setMorale(clamp(nation.getMorale() + 8, 0, 100));
                addLog(state, "policy", "整军训练", "军队士气提高，接下来几场战斗会更稳。");
            }
            case "festival" -> {
                nation.setHappiness(clamp(nation.getHappiness() + 7, 0, 100));
                nation.setStability(clamp(nation.getStability() + 5, 0, 100));
                addLog(state, "policy", "安民庆典", "庆典暂时抚平了民怨，幸福与稳定上升。");
            }
            case "scout" -> {
                NodeState target = null;
                if (targetNodeId != null) {
                    target = state.getNodes().get(targetNodeId);
                } else if (state.getSelectedTargetId() != null) {
                    target = state.getNodes().get(state.getSelectedTargetId());
                }
                if (target != null && !state.getPlayerNationId().equals(target.getOwnerId())) {
                    Map<String, Double> techEffects = getTechEffects(nation);
                    int reduce = 8 + (int) Math.round(techEffects.getOrDefault("intelligence", 0.0) / 3);
                    target.setAlert(clamp(target.getAlert() - reduce, 0, 100));
                    addLog(state, "policy", "边境侦察", "侦察队摸清了" + target.getName() + "的巡逻规律，目标警戒降低 " + reduce + "。");
                } else {
                    addLog(state, "policy", "没有目标", "请先选择一个相邻敌方节点。");
                }
            }
            case "pray" -> {
                nation.setBlessingDays(8);
                nation.setMorale(clamp(nation.getMorale() + 10, 0, 100));
                nation.setStability(clamp(nation.getStability() + 4, 0, 100));
                addLog(state, "policy", "信仰赐福", "全国进入赐福状态，接下来 8 天产出、士气与战斗表现提高。", true);
            }
            default -> {
            }
        }
        return state;
    }

    /** 改变外交关系（对应 changeRelation） */
    private static void changeRelation(GameState state, String a, String b, int delta) {
        NationState nationA = state.getNations().get(a);
        NationState nationB = state.getNations().get(b);
        if (nationA == null || nationB == null) return;
        nationA.getRelations().put(b, clamp(nationA.getRelations().getOrDefault(b, 0) + delta, -100, 100));
        nationB.getRelations().put(a, clamp(nationB.getRelations().getOrDefault(a, 0) + delta, -100, 100));
    }

    /** 获取共同威胁压力（对应 getCommonThreatPressure） */
    private static int getCommonThreatPressure(GameState state, String nationId) {
        List<NodeState> demonNodes = getOwnedNodes(state, "M01");
        boolean adjacentToDemon = false;
        for (NodeState node : demonNodes) {
            for (String neighbor : getNeighborIds(node.getId())) {
                NodeState neighborNode = state.getNodes().get(neighbor);
                if (neighborNode != null && nationId.equals(neighborNode.getOwnerId())) {
                    adjacentToDemon = true;
                    break;
                }
            }
            if (adjacentToDemon) break;
        }
        return (adjacentToDemon || "demon".equals(state.getRoute())) ? 25 : 0;
    }

    /** 执行外交行动（对应 performDiplomacyAction） */
    public static GameState performDiplomacyAction(GameState state, String targetNationId, String actionId) {
        NationState player = state.getNations().get(state.getPlayerNationId());
        NationState target = state.getNations().get(targetNationId);
        var action = GameActions.DIPLOMACY_ACTIONS.get(actionId);
        if (target == null || action == null || targetNationId.equals(state.getPlayerNationId())) {
            return state;
        }
        if (!canAfford(player, action.cost())) {
            addLog(state, "diplomacy", "资源不足", "当前资源不足，无法执行" + action.name() + "。");
            return state;
        }
        spendCost(player, action.cost());

        switch (actionId) {
            case "improve" -> {
                changeRelation(state, state.getPlayerNationId(), targetNationId, 10);
                if (!player.getTradeFocus().contains(targetNationId)) {
                    player.getTradeFocus().add(targetNationId);
                }
                addLog(state, "diplomacy", "积极交易",
                        "我国与" + Nations.get(targetNationId).name() + "的贸易升温，关系提高。");
            }
            case "embargo" -> {
                changeRelation(state, state.getPlayerNationId(), targetNationId, -18);
                if (!player.getEmbargoes().contains(targetNationId)) {
                    player.getEmbargoes().add(targetNationId);
                }
                addLog(state, "diplomacy", "禁止交易",
                        "我国宣布限制与" + Nations.get(targetNationId).name() + "交易，双方关系恶化。");
            }
            case "alliance" -> {
                int relation = player.getRelations().getOrDefault(targetNationId, 0);
                int pressure = getCommonThreatPressure(state, targetNationId);
                if (relation + pressure >= 70) {
                    if (!player.getAllies().contains(targetNationId)) player.getAllies().add(targetNationId);
                    if (!target.getAllies().contains(state.getPlayerNationId())) target.getAllies().add(state.getPlayerNationId());
                    changeRelation(state, state.getPlayerNationId(), targetNationId, 12);
                    addLog(state, "diplomacy", "结盟成功", Nations.get(targetNationId).name() + "接受了同盟提议。", true);
                } else {
                    changeRelation(state, state.getPlayerNationId(), targetNationId, -4);
                    addLog(state, "diplomacy", "结盟被拒", Nations.get(targetNationId).name() + "认为现在还不是结盟的时候。");
                }
            }
            case "aid" -> {
                if (!player.getAllies().contains(targetNationId)) {
                    addLog(state, "diplomacy", "请求失败", "只有盟友才会认真考虑援助请求。");
                } else {
                    int food = randomInt(180, 420);
                    int gold = randomInt(60, 150);
                    player.setFood(player.getFood() + food);
                    player.setGold(player.getGold() + gold);
                    changeRelation(state, state.getPlayerNationId(), targetNationId, -5);
                    addLog(state, "diplomacy", "盟友援助",
                            Nations.get(targetNationId).name() + "提供了粮食 " + formatNumber(food) + "、金币 " + formatNumber(gold) + "。");
                }
            }
            default -> {
            }
        }
        return state;
    }

    /** 设定路线（对应 setRoute） */
    public static GameState setRoute(GameState state, String route) {
        state.setRoute(route);
        if ("demon".equals(route)) {
            formDemonAlliance(state);
            addLog(state, "diplomacy", "讨魔联盟成立",
                    "五国代表缔结讨魔盟约。各国会互相援助，并优先对抗魔王城。", true);
        } else if ("conquest".equals(route)) {
            addLog(state, "diplomacy", "统一战争路线",
                    "你选择优先进攻大陆国家。讨魔联盟不会成立，各国会开始互相结盟、背叛或扩张，魔王城也将更快行动。", true);
        }
        return state;
    }

    /** 组建讨魔联盟（对应 formDemonAlliance） */
    private static void formDemonAlliance(GameState state) {
        List<String> members = new ArrayList<>();
        for (NationState nation : state.getNations().values()) {
            if (!"M01".equals(nation.getId()) && Boolean.TRUE.equals(nation.getAlive())) {
                members.add(nation.getId());
            }
        }
        for (String nationId : members) {
            NationState nation = state.getNations().get(nationId);
            for (String allyId : members) {
                if (allyId.equals(nationId)) continue;
                if (!nation.getAllies().contains(allyId)) nation.getAllies().add(allyId);
                int relation = nation.getRelations().getOrDefault(allyId, 0);
                nation.getRelations().put(allyId, clamp(Math.max(relation, 65), -100, 100));
            }
        }
    }

    /** 格式化数字（对应 formatNumber） */
    public static String formatNumber(int value) {
        return String.format("%,d", value);
    }

    // ==================== 战斗引擎 ====================

    /**
     * 玩家发动战争（对应 resolvePlayerAttack）。
     * 决定路线 → 校验编队/兵力 → 计算战斗 → 结算伤亡与占领 → 检查胜负。
     */
    public static GameState resolvePlayerAttack(GameState state, String targetNodeId, String attackMode) {
        NodeState target = state.getNodes().get(targetNodeId);
        if (target == null || state.getPlayerNationId().equals(target.getOwnerId())) {
            return state;
        }
        String lockReason = getAttackLockReason(state, targetNodeId);
        if (lockReason != null) {
            addLog(state, "battle", "无法进攻", lockReason);
            return state;
        }

        // 首次进攻决定全局路线
        if (state.getRoute() == null) {
            boolean attackDemon = "M01".equals(target.getOwnerId());
            state.setRoute(attackDemon ? "demon" : "conquest");
            if (attackDemon) {
                formDemonAlliance(state);
                addLog(state, "diplomacy", "讨魔路线开启", "你决定优先进攻魔王城，讨魔联盟自动成立。", true);
            } else {
                String ownerName = Nations.get(target.getOwnerId()) != null ? Nations.get(target.getOwnerId()).name() : "其他国家";
                addLog(state, "diplomacy", "联盟破裂的前奏",
                        "你决定进攻" + ownerName + "，各国将重新评估同盟与敌对关系。", true);
            }
        }

        NationState attacker = state.getNations().get(state.getPlayerNationId());
        NationState defender = state.getNations().get(target.getOwnerId());

        String lockedReason = validateFormationUnlocks(state);
        if (lockedReason != null) {
            addLog(state, "battle", "军队编成不可用", lockedReason);
            return state;
        }

        int totalSent = state.getFormation().getFront().getSoldiers()
                + state.getFormation().getMiddle().getSoldiers()
                + state.getFormation().getBack().getSoldiers()
                + (state.getFormation().getReserve() == null ? 0 : state.getFormation().getReserve());
        if (totalSent > attacker.getArmy()) {
            addLog(state, "battle", "兵力不足",
                    "当前编成需要 " + formatNumber(totalSent) + " 人，但国家可用总兵力只有 " + formatNumber((int) Math.round(attacker.getArmy())) + "。");
            return state;
        }

        String surprise = getSurpriseState(state, targetNodeId);
        String finalMode = "surprise".equals(attackMode) && "surprise".equals(surprise) ? "surprise" : "declare";
        Map<String, Object> result = calculateBattle(state, target, finalMode);
        double roll = Math.random() * 100;
        double winChance = (Double) result.get("winChance");
        boolean victory = roll <= winChance;

        int attackerLoss = (int) Math.round(totalSent * (Double) result.get("attackerCasualtyRate"));
        int defenderLoss = (int) Math.round(target.getGarrison() * (Double) result.get("defenderCasualtyRate"));
        attacker.setArmy(Math.max(0, attacker.getArmy() - attackerLoss));
        defender.setArmy(Math.max(0, defender.getArmy() - defenderLoss));
        target.setGarrison(Math.max(0, target.getGarrison() - defenderLoss));
        attacker.setWarFatigue(clamp(attacker.getWarFatigue() + (Double) result.get("attackerFatigue"), 0, 100));
        defender.setWarFatigue(clamp(defender.getWarFatigue() + (Double) result.get("defenderFatigue"), 0, 100));
        target.setAlert(clamp(target.getAlert() + ("surprise".equals(finalMode) ? 22 : 12), 0, 100));

        String rewardText = "无";
        if (victory) {
            String oldOwner = target.getOwnerId();
            int goldGain = (int) Math.round(target.getStrategicValue() * randomFloat(1.8, 4.5));
            int foodGain = (int) Math.round(target.getFoodPotential() * randomFloat(4, 10));
            int oreGain = (int) Math.round(target.getOrePotential() * randomFloat(1.5, 4.5));
            attacker.setGold(attacker.getGold() + goldGain);
            attacker.setFood(attacker.getFood() + foodGain);
            attacker.setOre(attacker.getOre() + oreGain);
            target.setOwnerId(state.getPlayerNationId());
            target.setGarrison((double) Math.max(80, Math.round(totalSent * 0.18)));
            target.setAlert(clamp(target.getAlert() + 15, 0, 100));
            rewardText = "获得金币 " + formatNumber(goldGain) + "、粮食 " + formatNumber(foodGain)
                    + "、矿物 " + formatNumber(oreGain) + "，占领" + target.getName() + "。";
            handleCapitalFall(state, oldOwner, target);
        } else {
            attacker.setMorale(clamp(attacker.getMorale() - 4, 0, 100));
            defender.setMorale(clamp(defender.getMorale() + 3, 0, 100));
        }

        Map<String, Object> lineSummary = (Map<String, Object>) result.get("lineSummary");
        Map<String, Object> allianceSupport = (Map<String, Object>) result.get("allianceSupport");
        int allyCount = (Integer) allianceSupport.get("allyCount");
        int supportPower = (Integer) allianceSupport.get("supportPower");
        int winBonus = (Integer) allianceSupport.get("winBonus");

        StringBuilder logText = new StringBuilder();
        logText.append("开战方式：").append("surprise".equals(finalMode) ? "偷袭成功" : "正面宣战").append("。\n");
        logText.append("胜率 ").append(Math.round(winChance)).append("%，掷骰 ").append(Math.round(roll)).append("。\n");
        logText.append("三线战况：前排").append(lineSummary.get("front"))
                .append("，中军").append(lineSummary.get("middle"))
                .append("，后排").append(lineSummary.get("back")).append("。\n");
        if (allyCount > 0) {
            logText.append("联盟支援：").append(allyCount).append(" 国响应，提供约 ")
                    .append(formatNumber(supportPower)).append(" 支援国力，胜率 +").append(winBonus).append("%。\n");
        }
        logText.append("伤亡统计：我方损失 ").append(formatNumber(attackerLoss))
                .append("，敌方损失 ").append(formatNumber(defenderLoss)).append("。\n");
        logText.append("战争疲劳：我国 +").append(String.format("%.1f", (Double) result.get("attackerFatigue")))
                .append("，敌国 +").append(String.format("%.1f", (Double) result.get("defenderFatigue"))).append("。\n");
        logText.append("奖励/后续：").append(victory ? rewardText : "进攻被击退，目标警戒提高。");

        addLog(state, "battle", target.getName() + "之战：" + (victory ? "胜利" : "失败"), logText.toString(), true);

        checkGameOver(state);
        return state;
    }

    /**
     * 计算战斗结果（对应 calculateBattle）。
     * 三线分别计算战力，汇总成胜率、伤亡率和战报描述。
     */
    private static Map<String, Object> calculateBattle(GameState state, NodeState target, String mode) {
        var formation = GameActions.FORMATIONS.getOrDefault(state.getFormation().getFormationId(),
                GameActions.FORMATIONS.get("balanced"));
        NationState attacker = state.getNations().get(state.getPlayerNationId());
        NationState defender = state.getNations().get(target.getOwnerId());

        List<String> lines = List.of("front", "middle", "back");
        Map<String, Double> linePower = new LinkedHashMap<>();
        Map<String, String> lineSummary = new LinkedHashMap<>();

        for (String line : lines) {
            FormationState.FormationSlot slot = getFormationSlot(state.getFormation(), line);
            var unit = Units.get(slot.getUnitId());
            var weapon = GameActions.EQUIPMENT.getOrDefault(slot.getWeapon(), GameActions.EQUIPMENT.get("standard"));
            var armor = GameActions.EQUIPMENT.getOrDefault(slot.getArmor(), GameActions.EQUIPMENT.get("standard"));
            double lineFactor = switch (line) {
                case "front" -> formation.front();
                case "middle" -> formation.middle();
                default -> formation.back();
            };
            double moraleFactor = 0.7 + attacker.getMorale() / 100 * 0.6;
            double fatigueFactor = 1 - attacker.getWarFatigue() / 200;
            double terrainFactor = getTerrainFactor(unit, target.getTerrain());
            double unitPower = unit == null ? 50 : (unit.attack() + unit.defense()) / 2.0;
            linePower.put(line, slot.getSoldiers() * unitPower * weapon.attackFactor() * armor.defenseFactor()
                    * lineFactor * moraleFactor * fatigueFactor * terrainFactor);
        }

        double effectiveGarrison = Math.max(220,
                Math.max(target.getGarrison(), Math.max(target.getStrategicValue() * 12,
                        target.getCapital() != null && target.getCapital() ? target.getStrategicValue() * 16 : 0)));
        double fortificationFactor = 1 + target.getDefense() / 180 + (target.getCapital() != null && target.getCapital() ? 0.18 : 0);
        double terrainDefenseFactor = "魔域".equals(target.getTerrain()) ? 1.18
                : List.of("山地", "地下", "森林").contains(target.getTerrain()) ? 1.08 : 1;
        double defenderBase = effectiveGarrison
                * (48 + target.getDefense() * 0.9)
                * (0.75 + defender.getMorale() / 100 * 0.55)
                * (1 - defender.getWarFatigue() / 240)
                * fortificationFactor
                * terrainDefenseFactor;
        Map<String, Double> defenderLine = new LinkedHashMap<>();
        defenderLine.put("front", defenderBase * 0.44);
        defenderLine.put("middle", defenderBase * 0.28);
        defenderLine.put("back", defenderBase * 0.28);

        for (String line : lines) {
            double ratio = linePower.get(line) / Math.max(1, defenderLine.get(line));
            lineSummary.put(line, ratio > 1.25 ? "突破" : ratio > 0.9 ? "僵持" : "受挫");
        }

        double attackerPower = linePower.get("front") + linePower.get("middle") + linePower.get("back");
        double defenderPower = defenderLine.get("front") + defenderLine.get("middle") + defenderLine.get("back");
        double diff = (attackerPower - defenderPower) / Math.max(1, attackerPower + defenderPower);
        double surpriseBonus = "surprise".equals(mode) ? 12 : 0;
        double siegeBonus = "siege".equals(state.getFormation().getFormationId()) ? 6 : 0;
        double faithBonus = "N05".equals(state.getPlayerNationId()) && "M01".equals(target.getOwnerId()) ? 10 : 0;
        Map<String, Object> allianceSupport = getDemonAllianceBattleSupport(state, target);
        double demonPenalty = "M01".equals(target.getOwnerId()) ? 8 : 0;
        double capitalPenalty = target.getCapital() != null && target.getCapital() ? 5 : 0;
        double winChance = clamp(
                44 + diff * 54 + surpriseBonus + siegeBonus + faithBonus
                        + (Integer) allianceSupport.get("winBonus") - demonPenalty - capitalPenalty,
                GameRules.MIN_WIN_CHANCE, GameRules.MAX_WIN_CHANCE);

        double advantage = clamp(diff, -0.45, 0.45);
        double defensePressure = clamp(target.getDefense() / 260 + (target.getCapital() != null && target.getCapital() ? 0.04 : 0), 0, 0.45);
        double attackerCasualtyRate = clamp(
                (0.18 + defensePressure - advantage * 0.1) * formation.casualty()
                        * ("surprise".equals(mode) ? 0.9 : 1)
                        * (1 - (Double) allianceSupport.get("casualtyReduction")),
                0.08, 0.38);
        double defenderCasualtyRate = clamp(0.18 + advantage * 0.15 + ("surprise".equals(mode) ? 0.05 : 0), 0.08, 0.42);
        double attackerFatigue = clamp(attackerCasualtyRate * 42 + ("surprise".equals(mode) ? 3 : 6), 4, 24);
        double defenderFatigue = clamp(defenderCasualtyRate * 34 + (target.getCapital() != null && target.getCapital() ? 7 : 3), 3, 22);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("winChance", winChance);
        result.put("attackerCasualtyRate", attackerCasualtyRate);
        result.put("defenderCasualtyRate", defenderCasualtyRate);
        result.put("attackerFatigue", attackerFatigue);
        result.put("defenderFatigue", defenderFatigue);
        result.put("lineSummary", lineSummary);
        result.put("allianceSupport", allianceSupport);
        return result;
    }

    /** 讨魔联盟战斗支援（对应 getDemonAllianceBattleSupport） */
    private static Map<String, Object> getDemonAllianceBattleSupport(GameState state, NodeState target) {
        Map<String, Object> empty = new LinkedHashMap<>();
        empty.put("allyCount", 0);
        empty.put("supportPower", 0);
        empty.put("winBonus", 0);
        empty.put("casualtyReduction", 0.0);
        if (!"demon".equals(state.getRoute()) || !"M01".equals(target.getOwnerId())) {
            return empty;
        }
        NationState player = state.getNations().get(state.getPlayerNationId());
        List<String> allies = new ArrayList<>();
        for (String id : player.getAllies()) {
            if (!id.equals(state.getPlayerNationId()) && !"M01".equals(id)
                    && Boolean.TRUE.equals(state.getNations().get(id).getAlive())) {
                allies.add(id);
            }
        }
        double supportPower = 0;
        for (String id : allies) {
            supportPower += getComprehensivePower(state, id);
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("allyCount", allies.size());
        result.put("supportPower", (int) supportPower);
        result.put("winBonus", clamp((int) Math.round(supportPower / 360), 0, 22));
        result.put("casualtyReduction", clamp(supportPower / 70000, 0, 0.16));
        return result;
    }

    /** 地形修正（对应 getTerrainFactor） */
    private static double getTerrainFactor(Units.UnitConfig unit, String terrain) {
        if (unit == null) return 1;
        if (unit.type().contains("骑") && List.of("山地", "地下", "森林").contains(terrain)) return 0.82;
        if (unit.type().contains("矮人") && List.of("山地", "地下").contains(terrain)) return 1.15;
        if (unit.name().contains("森林") && "森林".equals(terrain)) return 1.18;
        if (unit.type().contains("攻城") && "魔域".equals(terrain)) return 1.08;
        return 1;
    }

    /** 首都失守处理（对应 handleCapitalFall） */
    private static void handleCapitalFall(GameState state, String oldOwner, NodeState target) {
        var ownerConfig = Nations.get(oldOwner);
        if (target.getCapital() == null || !target.getCapital() || ownerConfig == null) return;

        if (ownerConfig.revival() && state.getNations().get(oldOwner).getFaith() >= 2000) {
            state.getNations().get(oldOwner).setAlive(true);
            addLog(state, "diplomacy", "流亡圣座",
                    ownerConfig.name() + "首都失守，但信徒网络仍在。只要满足复国条件，它不会立刻灭亡。", true);
            return;
        }

        state.getNations().get(oldOwner).setAlive(false);
        for (NodeState node : state.getNodes().values()) {
            if (oldOwner.equals(node.getOwnerId())) {
                node.setOwnerId(state.getPlayerNationId());
            }
        }
        addLog(state, "diplomacy", ownerConfig.name() + "灭亡",
                target.getName() + "失守，" + ownerConfig.name() + "失去首都并被吞并。", true);
    }

    /** 胜负判定（对应 checkGameOver） */
    public static void checkGameOver(GameState state) {
        NationState player = state.getNations().get(state.getPlayerNationId());
        List<NodeState> playerNodes = getOwnedNodes(state, state.getPlayerNationId());
        if (playerNodes.isEmpty() || !Boolean.TRUE.equals(player.getAlive())) {
            Map<String, Object> over = new LinkedHashMap<>();
            over.put("type", "defeat");
            over.put("title", "故国余烬");
            over.put("text", "你的国家已经失去全部领土，统一之路到此结束。");
            state.setGameOver(over);
            return;
        }
        boolean hasIndependentEnemy = false;
        for (NodeState node : state.getNodes().values()) {
            if (!state.getPlayerNationId().equals(node.getOwnerId())) {
                hasIndependentEnemy = true;
                break;
            }
        }
        if (!hasIndependentEnemy) {
            Map<String, Object> over = new LinkedHashMap<>();
            over.put("type", "victory");
            over.put("title", "天下归一");
            over.put("text", "所有主要领土已经归于你的旗帜之下，世界第一次被同一秩序统合。");
            state.setGameOver(over);
        }
    }

    /** 获取进攻锁定原因（对应 getAttackLockReason，简化版） */
    private static String getAttackLockReason(GameState state, String targetNodeId) {
        NodeState target = state.getNodes().get(targetNodeId);
        if (target == null) return "目标不存在。";
        if (state.getPlayerNationId().equals(target.getOwnerId())) return "不能攻击自己的领土。";
        // 检查是否相邻
        boolean adjacent = false;
        for (NodeState owned : getOwnedNodes(state, state.getPlayerNationId())) {
            if (getNeighborIds(owned.getId()).contains(targetNodeId)) {
                adjacent = true;
                break;
            }
        }
        if (!adjacent) return "目标与你不相邻，无法发动进攻。";
        return null;
    }

    /** 获取偷袭状态（对应 getSurpriseState） */
    private static String getSurpriseState(GameState state, String targetNodeId) {
        NodeState target = state.getNodes().get(targetNodeId);
        if (target == null) return "none";
        return target.getAlert() < GameRules.SURPRISE_THRESHOLD ? "surprise" : "none";
    }

    /** 校验编队解锁（对应 validateFormationUnlocks） */
    private static String validateFormationUnlocks(GameState state) {
        NationState nation = state.getNations().get(state.getPlayerNationId());
        var formation = GameActions.FORMATIONS.get(state.getFormation().getFormationId());
        if (formation != null && !isUnlockedByTech(nation, formation.requiresTech())) {
            return "阵型「" + formation.name() + "」尚未解锁，" + requirementText(nation, formation.requiresTech());
        }
        for (String line : List.of("front", "middle", "back")) {
            FormationState.FormationSlot slot = getFormationSlot(state.getFormation(), line);
            if (slot == null) continue;
            var unit = Units.get(slot.getUnitId());
            var weapon = GameActions.EQUIPMENT.get(slot.getWeapon());
            var armor = GameActions.EQUIPMENT.get(slot.getArmor());
            if (unit != null && !isUnlockedByTech(nation, unit.requiresTech())) {
                return "兵种「" + unit.name() + "」尚未解锁，" + requirementText(nation, unit.requiresTech());
            }
            if (weapon != null && !isUnlockedByTech(nation, weapon.requiresTech())) {
                return "武器「" + weapon.name() + "」尚未解锁，" + requirementText(nation, weapon.requiresTech());
            }
            if (armor != null && !isUnlockedByTech(nation, armor.requiresTech())) {
                return "护甲「" + armor.name() + "」尚未解锁，" + requirementText(nation, armor.requiresTech());
            }
        }
        return null;
    }

    /** 综合国力（对应 getComprehensivePower，简化版） */
    public static double getComprehensivePower(GameState state, String nationId) {
        NationState nation = state.getNations().get(nationId);
        if (nation == null) return 0;
        double army = nation.getArmy();
        double population = nation.getPopulation();
        double gold = nation.getGold();
        double stability = nation.getStability();
        return army + population * 0.08 + gold * 0.05 + stability * 6;
    }

    /** 随机浮点数 [min, max) */
    private static double randomFloat(double min, double max) {
        return min + Math.random() * (max - min);
    }

    // ==================== AI 行动 ====================

    /**
     * AI 战略行动（对应 runAiStrategicTick）。
     * 每 3/7 天发展，每 7 天扩张评估。
     */
    public static void runAiStrategicTick(GameState state) {
        boolean shouldDevelop = state.getDay() % 3 == 0 || state.getDay() % 7 == 0;
        boolean shouldStrategize = state.getDay() % 7 == 0;
        if (!shouldDevelop && !shouldStrategize) return;

        for (NationState nation : state.getNations().values()) {
            String nationId = nation.getId();
            if (nationId.equals(state.getPlayerNationId()) || !Boolean.TRUE.equals(nation.getAlive())) continue;
            List<NodeState> owned = getOwnedNodes(state, nationId);
            if (owned.isEmpty()) continue;

            if (shouldDevelop) {
                runAiDevelopmentChoice(state, nationId);
            }
            if (!shouldStrategize) continue;

            if (nation.getFood() < nation.getPopulation() * 0.03) {
                nation.setTaxPolicy("low");
                nation.setStability(clamp(nation.getStability() - 1, 0, 100));
            }

            if ("M01".equals(nationId) && ("conquest".equals(state.getRoute()) || state.getDay() > 60)) {
                List<NodeState> targets = getAdjacentTargets(state, nationId);
                targets.removeIf(node -> state.getPlayerNationId().equals(node.getOwnerId()));
                if (!targets.isEmpty() && Math.random() < 0.22) {
                    NodeState weakest = null;
                    double weakestScore = Double.MAX_VALUE;
                    for (NodeState node : targets) {
                        double score = node.getDefense() + node.getGarrison() / 100;
                        if (score < weakestScore) {
                            weakestScore = score;
                            weakest = node;
                        }
                    }
                    if (weakest != null) {
                        weakest.setOwnerId("M01");
                        weakest.setAlert(clamp(weakest.getAlert() + 15, 0, 100));
                        addLog(state, "diplomacy", "魔王城扩张",
                                "魔王城趁世界动荡吞并了" + weakest.getName() + "。周边国家警戒上升。", true);
                    }
                }
            }

            if (!"M01".equals(nationId) && "conquest".equals(state.getRoute()) && Math.random() < 0.12) {
                List<NodeState> targets = getAdjacentTargets(state, nationId);
                targets.removeIf(node -> nationId.equals(node.getOwnerId()));
                NodeState target = chooseAiTarget(state, nationId, targets);
                if (target != null) resolveAiAttack(state, nationId, target.getId());
            }

            if ("M01".equals(nationId) && ("conquest".equals(state.getRoute()) || state.getDay() > 90) && Math.random() < 0.16) {
                List<NodeState> targets = getAdjacentTargets(state, nationId);
                NodeState target = chooseAiTarget(state, nationId, targets);
                if (target != null) resolveAiAttack(state, nationId, target.getId());
            }
        }
    }

    /** AI 发展决策（对应 runAiDevelopmentChoice） */
    private static void runAiDevelopmentChoice(GameState state, String nationId) {
        NationState nation = state.getNations().get(nationId);
        autoAssignAiWorkers(state, nationId);

        if (nation.getCurrentResearch() == null) {
            Technologies.TechConfig tech = null;
            for (Technologies.TechConfig t : Technologies.ALL.values()) {
                if (nation.getTechnologies().contains(t.id())) continue;
                boolean hasPrereqs = true;
                for (String req : t.requires()) {
                    if (!nation.getTechnologies().contains(req)) {
                        hasPrereqs = false;
                        break;
                    }
                }
                if (hasPrereqs && canAfford(nation, t.cost())) {
                    tech = t;
                    break;
                }
            }
            if (tech != null && Math.random() < 0.55) {
                spendCost(nation, tech.cost());
                Map<String, Object> research = new LinkedHashMap<>();
                research.put("techId", tech.id());
                research.put("remainingDays", tech.days());
                research.put("totalDays", tech.days());
                nation.setCurrentResearch(research);
            }
        }

        if (nation.getConstructionQueue().size() >= 2) return;
        List<String> preferred = getAiPreferredBuildings(nationId);
        for (String buildingId : preferred) {
            var building = Buildings.get(buildingId);
            if (building == null) continue;
            if (!isUnlockedByTech(nation, building.requiresTech())) continue;
            int currentLevel = nation.getBuildings().getOrDefault(buildingId, 0);
            if (currentLevel >= getBuildingLevelCap(nation, building)) continue;
            if (!canAfford(nation, building.cost())) continue;
            Map<String, Object> land = getNationLandUsage(state, nationId);
            if ((Integer) land.get("freeLand") < building.land()) continue;
            spendCost(nation, building.cost());
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("id", cryptoId());
            item.put("buildingId", buildingId);
            item.put("remainingDays", building.days());
            item.put("totalDays", building.days());
            nation.getConstructionQueue().add(item);
            autoAssignAiWorkers(state, nationId);
            break;
        }
    }

    /** AI 偏好建筑（对应 getAiPreferredBuildings） */
    private static List<String> getAiPreferredBuildings(String nationId) {
        return switch (nationId) {
            case "N01" -> List.of("farm", "lumberCamp", "market", "academy", "barracks", "wall");
            case "N02" -> List.of("farm", "lumberCamp", "academy", "watchtower", "market", "barracks");
            case "N03" -> List.of("farm", "lumberCamp", "housing", "barracks", "market", "watchtower");
            case "N04" -> List.of("farm", "lumberCamp", "mine", "quarry", "blacksmith", "wall", "barracks");
            case "N05" -> List.of("farm", "lumberCamp", "academy", "market", "hospital", "barracks", "wall");
            default -> List.of("farm", "lumberCamp", "barracks", "wall", "mine", "blacksmith");
        };
    }

    /** AI 自动分配工人（对应 autoAssignAiWorkers） */
    private static void autoAssignAiWorkers(GameState state, String nationId) {
        if (nationId.equals(state.getPlayerNationId())) return;
        NationState nation = state.getNations().get(nationId);
        if (nation == null || !Boolean.TRUE.equals(nation.getAlive())) return;
        if (nation.getBuildingWorkers() == null) {
            nation.setBuildingWorkers(new LinkedHashMap<>());
        }
        for (String buildingId : nation.getBuildingWorkers().keySet()) {
            nation.getBuildingWorkers().put(buildingId, 0);
        }

        double available = Math.max(0, nation.getPopulation() - nation.getArmy());
        boolean hasFoodPressure = nation.getPopulation() > 0 && nation.getFood() < nation.getPopulation() * 0.25;
        List<String> order = new ArrayList<>();
        if (hasFoodPressure) order.add("farm");
        for (String b : getAiPreferredBuildings(nationId)) {
            if (!order.contains(b)) order.add(b);
        }
        for (String b : Buildings.ALL.keySet()) {
            if (!order.contains(b)) order.add(b);
        }

        for (String buildingId : order) {
            if (available <= 0) break;
            int level = nation.getBuildings().getOrDefault(buildingId, 0);
            int capacity = Math.max(0, level) * GameRules.BUILDING_WORKER_CAPACITY_PER_LEVEL;
            if (capacity <= 0) continue;
            double ratio = hasFoodPressure && "farm".equals(buildingId) ? 1 : 0.75;
            int assigned = (int) Math.min(available, Math.ceil(capacity * ratio));
            nation.getBuildingWorkers().put(buildingId, assigned);
            available -= assigned;
        }
    }

    /** AI 选择攻击目标（对应 chooseAiTarget） */
    private static NodeState chooseAiTarget(GameState state, String attackerId, List<NodeState> targets) {
        NationState attacker = state.getNations().get(attackerId);
        if (targets.isEmpty() || attacker.getWarFatigue() > 80 || attacker.getStability() < 35) return null;
        NodeState best = null;
        double bestScore = Double.MAX_VALUE;
        for (NodeState node : targets) {
            double score = node.getDefense() + node.getGarrison() / 90 + (node.getCapital() != null && node.getCapital() ? 30 : 0)
                    - node.getStrategicValue() * 0.25;
            if (score < bestScore) {
                bestScore = score;
                best = node;
            }
        }
        if (best == null) return null;
        double attackerPower = getComprehensivePower(state, attackerId);
        double defenderPower = getComprehensivePower(state, best.getOwnerId());
        if (!"M01".equals(attackerId) && attackerPower < defenderPower * 0.9) return null;
        return best;
    }

    /** AI 发动攻击（对应 resolveAiAttack） */
    private static void resolveAiAttack(GameState state, String attackerId, String targetNodeId) {
        NationState attacker = state.getNations().get(attackerId);
        NodeState target = state.getNodes().get(targetNodeId);
        if (attacker == null || target == null || target.getOwnerId().equals(attackerId)) return;
        NationState defender = state.getNations().get(target.getOwnerId());

        double attackerPower = Math.max(1, getComprehensivePower(state, attackerId));
        double defenderPower = Math.max(1, target.getGarrison() * (target.getDefense() + 45));
        double diff = (attackerPower - defenderPower) / (attackerPower + defenderPower);
        double winChance = clamp(48 + diff * 70 + ("M01".equals(attackerId) ? 8 : 0), 18, 82);
        boolean victory = Math.random() * 100 <= winChance;

        int attackerLoss = (int) Math.round(attacker.getArmy() * randomFloat(0.03, 0.09));
        int defenderLoss = (int) Math.round(target.getGarrison() * randomFloat(0.16, 0.34));
        attacker.setArmy(Math.max(0, attacker.getArmy() - attackerLoss));
        defender.setArmy(Math.max(0, defender.getArmy() - defenderLoss));
        target.setGarrison(Math.max(0, target.getGarrison() - defenderLoss));
        attacker.setWarFatigue(clamp(attacker.getWarFatigue() + randomFloat(3, 8), 0, 100));
        defender.setWarFatigue(clamp(defender.getWarFatigue() + randomFloat(5, 12), 0, 100));

        if (victory) {
            String oldOwner = target.getOwnerId();
            target.setOwnerId(attackerId);
            target.setGarrison((double) Math.max(120, Math.round(attackerLoss * 0.75)));
            target.setAlert(clamp(target.getAlert() + 12, 0, 100));
            handleAiCapitalFall(state, attackerId, oldOwner, target);
            String attackerName = Nations.get(attackerId) != null ? Nations.get(attackerId).name() : "未知势力";
            String oldOwnerName = Nations.get(oldOwner) != null ? Nations.get(oldOwner).name() : "未知势力";
            addLog(state, "world", "世界战报",
                    attackerName + "攻占了" + target.getName() + "。旧主" + oldOwnerName + "损失惨重。",
                    target.getOwnerId().equals(state.getPlayerNationId()) || oldOwner.equals(state.getPlayerNationId()));
        } else {
            target.setAlert(clamp(target.getAlert() + 8, 0, 100));
            if (target.getOwnerId().equals(state.getPlayerNationId()) || "M01".equals(attackerId)) {
                String attackerName = Nations.get(attackerId) != null ? Nations.get(attackerId).name() : "未知势力";
                addLog(state, "world", "边境战报",
                        attackerName + "进攻" + target.getName() + "失败，守军暂时稳住了防线。");
            }
        }
    }

    /** AI 攻占首都处理（对应 handleAiCapitalFall） */
    private static void handleAiCapitalFall(GameState state, String attackerId, String oldOwner, NodeState target) {
        var ownerConfig = Nations.get(oldOwner);
        if (target.getCapital() == null || !target.getCapital() || ownerConfig == null) return;
        if (ownerConfig.revival() && state.getNations().get(oldOwner).getFaith() >= 2000) return;
        state.getNations().get(oldOwner).setAlive(false);
        for (NodeState node : state.getNodes().values()) {
            if (oldOwner.equals(node.getOwnerId())) {
                node.setOwnerId(attackerId);
            }
        }
        String attackerName = Nations.get(attackerId) != null ? Nations.get(attackerId).name() : "未知势力";
        addLog(state, "world", ownerConfig.name() + "灭亡",
                target.getName() + "失守，" + ownerConfig.name() + "被" + attackerName + "吞并。", true);
    }

    // ==================== 工具方法 ====================

    /** 公开的日志添加方法（供 GameEvents 等外部类调用） */
    public static void addLogPublic(GameState state, String type, String title, String text, boolean major) {
        addLog(state, type, title, text, major);
    }

    private static void addLog(GameState state, String type, String title, String text) {
        addLog(state, type, title, text, false);
    }

    private static void addLog(GameState state, String type, String title, String text, boolean major) {
        GameLog log = new GameLog();
        log.setId(cryptoId());
        log.setDay(state.getDay());
        log.setType(type);
        log.setTitle(title);
        log.setText(text);
        log.setMajor(major);
        state.getLogs().add(log);
    }

    /** 将数字或数字字符串转为 int，无法解析时返回默认值 */
    private static int parseInt(Object value, int defaultValue) {
        if (value == null) return defaultValue;
        if (value instanceof Number n) return n.intValue();
        try {
            return Integer.parseInt(String.valueOf(value).trim());
        } catch (NumberFormatException e) {
            return defaultValue;
        }
    }
}
