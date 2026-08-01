package com.wugame.engine;

import com.wugame.data.EventConfig;
import com.wugame.data.GameRules;
import com.wugame.data.Nations;
import com.wugame.model.GameState;
import com.wugame.model.NationState;
import com.wugame.model.NodeState;
import com.wugame.model.PendingEvent;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 事件系统（对应 shared/gameEngine.js 的事件相关函数）。
 * 包含：玩家事件触发与结算、AI 随机事件触发与结算、事件情报记录。
 *
 * 与 GameEngine 分离，保持各职责单一。需要访问 GameEngine 的部分工具方法。
 */
public final class GameEvents {

    private GameEvents() {
    }

    /** 玩家事件冷却范围 */
    private static final int[] PLAYER_MINOR_EVENT_COOLDOWN = {2, 5};
    private static final int[] PLAYER_MAJOR_EVENT_COOLDOWN = {5, 10};
    /** AI 事件冷却范围 */
    private static final int[] AI_EVENT_MISS_COOLDOWN = {1, 3};
    private static final int[] AI_EVENT_EMPTY_COOLDOWN = {2, 5};
    private static final int[] AI_GLOBAL_EVENT_COOLDOWN_PEACE = {1, 2};
    private static final int[] AI_GLOBAL_EVENT_COOLDOWN_ACTIVE_ROUTE = {1, 2};

    // ==================== 触发入口 ====================

    /**
     * 随机事件触发总入口（对应 maybeTriggerRandomEvents）。
     * 玩家事件优先；如有待处理玩家事件则不再触发 AI 事件。
     */
    public static void maybeTriggerRandomEvents(GameState state) {
        maybeTriggerPlayerRandomEvent(state);
        if (state.getPendingEvent() != null) return;
        maybeTriggerAiNationRandomEvents(state);
    }

    /** 触发玩家随机事件（对应 maybeTriggerPlayerRandomEvent） */
    private static void maybeTriggerPlayerRandomEvent(GameState state) {
        NationState player = state.getNations().get(state.getPlayerNationId());
        if (state.getPendingEvent() != null) return;
        int cooldown = Math.min(player.getEventCooldown(), PLAYER_MINOR_EVENT_COOLDOWN[1]);
        if (state.getDay() - player.getLastEventDay() < cooldown) return;

        EventConfig.EventTemplate event = choosePlayerEvent(state, state.getPlayerNationId());
        if (event == null) return;

        PendingEvent pending = createInteractiveEvent(state, event, state.getPlayerNationId());
        if (Boolean.TRUE.equals(pending.getMajor()) && Boolean.TRUE.equals(state.getPauseOnMajorEvent())) {
            state.setPendingEvent(pending);
            state.setPaused(true);
        } else {
            autoResolvePlayerEvent(state, pending);
        }
        player.setLastEventDay(state.getDay());
        player.setEventCooldown(Boolean.TRUE.equals(pending.getMajor())
                ? randomInt(PLAYER_MAJOR_EVENT_COOLDOWN[0], PLAYER_MAJOR_EVENT_COOLDOWN[1])
                : randomInt(PLAYER_MINOR_EVENT_COOLDOWN[0], PLAYER_MINOR_EVENT_COOLDOWN[1]));
    }

    /** 触发 AI 国家随机事件（对应 maybeTriggerAiNationRandomEvents） */
    private static void maybeTriggerAiNationRandomEvents(GameState state) {
        int lastAiEventDay = state.getLastAiEventDay() == null ? 0 : state.getLastAiEventDay();
        int aiEventCooldown = Math.min(state.getAiEventCooldown() == null ? 2 : state.getAiEventCooldown(),
                AI_GLOBAL_EVENT_COOLDOWN_PEACE[1]);
        if (state.getDay() - lastAiEventDay < aiEventCooldown) return;

        List<String> aiNationIds = new ArrayList<>();
        for (NationState nation : state.getNations().values()) {
            if (!nation.getId().equals(state.getPlayerNationId()) && Boolean.TRUE.equals(nation.getAlive())) {
                aiNationIds.add(nation.getId());
            }
        }
        shuffle(aiNationIds);

        int maxEventsPerDay = state.getRoute() != null ? 2 : 1;
        int triggered = 0;

        for (String nationId : aiNationIds) {
            if (triggered >= maxEventsPerDay) break;
            NationState nation = state.getNations().get(nationId);
            int lastEventDay = nation.getLastEventDay() == null ? 0 : nation.getLastEventDay();
            int eventCooldown = Math.min(nation.getEventCooldown() == null ? 6 : nation.getEventCooldown(),
                    GameRules.AI_INITIAL_EVENT_COOLDOWN[1]);
            if (state.getDay() - lastEventDay < eventCooldown) continue;

            if (Math.random() > getAiRandomEventChance(state, nationId)) {
                nation.setLastEventDay(state.getDay());
                nation.setEventCooldown(randomInt(AI_EVENT_MISS_COOLDOWN[0], AI_EVENT_MISS_COOLDOWN[1]));
                continue;
            }

            EventConfig.EventTemplate event = chooseAiEvent(state, nationId);
            if (event == null) {
                nation.setLastEventDay(state.getDay());
                nation.setEventCooldown(randomInt(AI_EVENT_EMPTY_COOLDOWN[0], AI_EVENT_EMPTY_COOLDOWN[1]));
                continue;
            }

            NodeState node = pickEventNode(state, nationId, event);
            applyAiRandomEvent(state, nationId, event, node);
            nation.setLastEventDay(state.getDay());
            nation.setEventCooldown(getAiEventCooldown(event));
            state.setLastAiEventDay(state.getDay());
            state.setAiEventCooldown(state.getRoute() != null
                    ? randomInt(AI_GLOBAL_EVENT_COOLDOWN_ACTIVE_ROUTE[0], AI_GLOBAL_EVENT_COOLDOWN_ACTIVE_ROUTE[1])
                    : randomInt(AI_GLOBAL_EVENT_COOLDOWN_PEACE[0], AI_GLOBAL_EVENT_COOLDOWN_PEACE[1]));
            triggered++;
        }
    }

    // ==================== 事件选择 ====================

    /** 玩家事件条件判断（对应 EVENT_POOL 的 condition） */
    private static boolean playerEventCondition(GameState state, EventConfig.EventTemplate event, NodeState node) {
        NationState nation = state.getNations().get(state.getPlayerNationId());
        return switch (event.effect()) {
            case "foodLoss" -> List.of("平原", "沿河").contains(node.getTerrain());
            case "oreLoss" -> node.getOrePotential() >= 75 || "地下".equals(node.getTerrain());
            case "harvest" -> node.getFoodPotential() >= 70 && nation.getStability() >= 55;
            case "bandits" -> node.getAlert() < 45;
            case "rebellion" -> nation.getStability() < 45 && nation.getHappiness() < 50;
            case "caravan" -> nation.getDiplomacy() >= 55;
            case "demonRaid" -> List.of("E03", "D02", "A05", "R02").contains(node.getId());
            case "pilgrimage" -> "N05".equals(state.getPlayerNationId());
            default -> false;
        };
    }

    /** AI 事件条件判断（对应 AI_EVENT_POOL 的 condition） */
    private static boolean aiEventCondition(GameState state, EventConfig.EventTemplate event, String nationId, NodeState node) {
        NationState nation = state.getNations().get(nationId);
        return switch (event.effect()) {
            case "aiGranaryRelief" -> !"M01".equals(nationId) && nation.getFood() < nation.getPopulation() * 0.28;
            case "aiCivilUnrest" -> !"M01".equals(nationId) && nation.getStability() < 52 && nation.getHappiness() < 58;
            case "aiBorderLockdown" -> !"M01".equals(nationId) && node != null && node.getAlert() < 55;
            case "aiTradeBoom" -> !"M01".equals(nationId) && nation.getDiplomacy() >= 55;
            case "aiRecruitmentDrive" -> !"M01".equals(nationId) && nation.getStability() >= 55
                    && nation.getArmy() < nation.getPopulation() * 0.22;
            case "aiScholarCouncil" -> !"M01".equals(nationId) && nation.getKnowledge() >= 120;
            case "humanTradeCharter" -> "N01".equals(nationId);
            case "elfForestRite" -> "N02".equals(nationId);
            case "beastClanMigration" -> "N03".equals(nationId);
            case "dwarfRuneForge" -> "N04".equals(nationId);
            case "holyPilgrimage" -> "N05".equals(nationId);
            case "demonMuster" -> "M01".equals(nationId);
            case "demonMiasma" -> "M01".equals(nationId) && state.getDay() >= 30;
            default -> false;
        };
    }

    /** 选择玩家事件（加权随机） */
    private static EventConfig.EventTemplate choosePlayerEvent(GameState state, String nationId) {
        List<EventConfig.EventTemplate> candidates = new ArrayList<>();
        List<NodeState> ownedNodes = GameEngine.getOwnedNodes(state, nationId);
        if (ownedNodes.isEmpty()) return null;

        for (NodeState node : ownedNodes) {
            for (EventConfig.EventTemplate event : EventConfig.PLAYER_EVENTS) {
                if (playerEventCondition(state, event, node)) {
                    candidates.add(event);
                }
            }
        }
        return pickWeighted(candidates);
    }

    /** 选择 AI 事件（加权随机） */
    private static EventConfig.EventTemplate chooseAiEvent(GameState state, String nationId) {
        List<EventConfig.EventTemplate> candidates = new ArrayList<>();
        List<NodeState> ownedNodes = GameEngine.getOwnedNodes(state, nationId);
        if (ownedNodes.isEmpty()) return null;

        for (NodeState node : ownedNodes) {
            for (EventConfig.EventTemplate event : EventConfig.AI_EVENTS) {
                if (aiEventCondition(state, event, nationId, node)) {
                    candidates.add(event);
                }
            }
        }
        return pickWeighted(candidates);
    }

    /** 加权随机选取 */
    private static EventConfig.EventTemplate pickWeighted(List<EventConfig.EventTemplate> candidates) {
        if (candidates.isEmpty()) return null;
        double total = 0;
        for (EventConfig.EventTemplate c : candidates) {
            total += c.weight();
        }
        double roll = Math.random() * total;
        for (EventConfig.EventTemplate c : candidates) {
            roll -= c.weight();
            if (roll <= 0) return c;
        }
        return candidates.get(candidates.size() - 1);
    }

    /** 为事件挑选一个符合条件的节点 */
    private static NodeState pickEventNode(GameState state, String nationId, EventConfig.EventTemplate event) {
        List<NodeState> ownedNodes = GameEngine.getOwnedNodes(state, nationId);
        for (NodeState node : ownedNodes) {
            if (playerEventCondition(state, event, node)) return node;
        }
        return ownedNodes.isEmpty() ? null : ownedNodes.get(0);
    }

    /** AI 事件发生概率（对应 getAiRandomEventChance） */
    private static double getAiRandomEventChance(GameState state, String nationId) {
        NationState nation = state.getNations().get(nationId);
        double chance = "M01".equals(nationId) ? 0.68 : 0.52;
        if (!nation.getAtWarWith().isEmpty()) chance += 0.08;
        if ("conquest".equals(state.getRoute())) chance += "M01".equals(nationId) ? 0.08 : 0.04;
        if ("demon".equals(state.getRoute()) && "M01".equals(nationId)) chance += 0.08;
        if (nation.getStability() < 45 || nation.getFood() < nation.getPopulation() * 0.18) chance += 0.08;
        return GameEngine.clamp(chance, 0.25, 0.82);
    }

    /** AI 事件冷却（对应 getAiEventCooldown） */
    private static int getAiEventCooldown(EventConfig.EventTemplate event) {
        int min = Math.max(2, (int) Math.floor(event.minDay() * 0.55));
        int max = Math.max(min + 1, (int) Math.ceil(event.maxDay() * 0.65));
        return randomInt(min, max);
    }

    // ==================== 玩家事件结算 ====================

    /**
     * 创建交互事件（对应 createInteractiveEvent）。
     */
    private static PendingEvent createInteractiveEvent(GameState state, EventConfig.EventTemplate event, String nationId) {
        PendingEvent pending = new PendingEvent();
        pending.setId(UUID.randomUUID().toString());
        pending.setEventId(event.id());
        pending.setEffect(event.effect());
        pending.setTitle(event.name());
        pending.setType(event.type());
        pending.setMajor(isMajorEffect(event.effect()));
        pending.setDay(state.getDay());
        pending.setNationId(nationId);

        NodeState node = pickEventNode(state, nationId, event);
        pending.setNodeId(node != null ? node.getId() : null);

        String description = buildEventDescription(event, node);
        pending.setDescription(description);
        pending.setOptions(buildEventOptions(event));
        return pending;
    }

    private static boolean isMajorEffect(String effect) {
        return "rebellion".equals(effect) || "demonRaid".equals(effect);
    }

    private static String buildEventDescription(EventConfig.EventTemplate event, NodeState node) {
        String nodeName = node != null ? node.getName() : "边境";
        return switch (event.effect()) {
            case "foodLoss" -> nodeName + "遭遇洪涝，田地与道路被水淹没。地方官请求国库拨款赈灾，也有人建议先保住粮仓与军需。";
            case "oreLoss" -> nodeName + "的矿脉发生坍塌，矿工被困，工坊要求尽快恢复开采。";
            case "harvest" -> nodeName + "迎来丰收。粮仓很快堆满，商人与农户都在等待王令。";
            case "bandits" -> nodeName + "附近出现盗匪和逃兵，他们袭击商队，也可能被敌国间谍利用。";
            case "rebellion" -> "高税、饥荒或战争疲劳让民怨聚集，几座城镇开始传出反抗口号。若处理不当，局势会继续恶化。";
            case "caravan" -> "一支跨国商队抵达边境，带来了货物、消息和来自其他国家的试探。";
            case "demonRaid" -> nodeName + "附近发现魔族小股部队。它们不像要攻城，更像是在试探防线。";
            case "pilgrimage" -> "朝圣者抵达圣地，信众希望得到祝福，教会也可以借机扩大影响。";
            default -> nodeName + "发生了一件需要裁决的事件。";
        };
    }

    private static List<PendingEvent.EventOption> buildEventOptions(EventConfig.EventTemplate event) {
        List<PendingEvent.EventOption> options = new ArrayList<>();
        switch (event.effect()) {
            case "foodLoss" -> options.addAll(options("relief", "拨款赈灾", "花费金币，减少粮食损失，提高幸福与稳定。",
                    "protectGranary", "保住粮仓", "粮食损失较低，但当地发展和幸福下降。",
                    "localSelfHelp", "地方自救", "国库无消耗，但损失更不可控。"));
            case "oreLoss" -> options.addAll(options("rescue", "全力救援", "消耗金币和木材，减少损失，提高稳定。",
                    "resume", "尽快复工", "保住矿物产出，但稳定和幸福下降。",
                    "seal", "封闭矿段", "矿物损失较高，但降低后续风险。"));
            case "harvest" -> options.addAll(options("store", "国家收粮", "花费金币，获得更多粮食与稳定。",
                    "trade", "开放贸易", "获得金币和外交影响力，粮食收益较少。",
                    "celebrate", "举行庆典", "粮食收益中等，幸福上升。"));
            case "bandits" -> options.addAll(options("suppress", "派兵清剿", "消耗少量兵力和金币，提高警戒。",
                    "recruitBandits", "招安可用者", "获得少量兵力，但稳定略降。",
                    "payOff", "花钱息事", "损失金币，避免短期动乱。"));
            case "rebellion" -> options.addAll(options("concession", "安抚让步", "花费金币，恢复幸福和稳定。",
                    "crackdown", "强力镇压", "短期稳定，但增加战争疲劳和人口损失。",
                    "investigate", "追查幕后", "花费金币，温和恢复稳定。"));
            case "caravan" -> options.addAll(options("fairTrade", "公平交易", "获得金币并提升外交影响力。",
                    "heavyTariff", "征收重税", "获得更多金币，但外交影响力下降。",
                    "escort", "派兵护送", "花费金币，提升外交和警戒。"));
            case "demonRaid" -> options.addAll(options("intercept", "主动迎击", "发生小规模伤亡，提高士气和警戒。",
                    "fortify", "固守城池", "提高警戒和城防，粮食略有损失。",
                    "requestAlliance", "通报各国", "提高外交影响力，推动讨魔合作。"));
            case "pilgrimage" -> options.addAll(options("blessPeople", "赐福民众", "消耗少量信仰，提高幸福和稳定。",
                    "collectDonation", "接受捐献", "获得金币和信仰。",
                    "missionary", "组织传教团", "提升信仰与外交影响力。"));
            default -> options.add(option("default", "谨慎处理", "获得中等结果。"));
        }
        return options;
    }

    private static List<PendingEvent.EventOption> options(String id1, String label1, String desc1,
                                                          String id2, String label2, String desc2,
                                                          String id3, String label3, String desc3) {
        return List.of(option(id1, label1, desc1), option(id2, label2, desc2), option(id3, label3, desc3));
    }

    private static PendingEvent.EventOption option(String id, String label, String description) {
        PendingEvent.EventOption o = new PendingEvent.EventOption();
        o.setId(id);
        o.setLabel(label);
        o.setDescription(description);
        return o;
    }

    /**
     * 自动处理玩家事件（对应 autoResolvePlayerEvent）。
     */
    private static void autoResolvePlayerEvent(GameState state, PendingEvent pending) {
        String autoChoiceId = EventConfig.AUTO_CHOICE_BY_EFFECT.getOrDefault(pending.getEffect(), "default");
        String choiceId = pending.getOptions().stream()
                .map(PendingEvent.EventOption::getId)
                .filter(id -> id.equals(autoChoiceId))
                .findFirst()
                .orElse(pending.getOptions().get(0).getId());

        String resultText = applyEventChoiceEffect(state, pending, choiceId);
        recordEventHistory(state, pending, choiceId, resultText + "（普通事件已自动按预案处理，可在事件记录中回看。）", true);
    }

    /**
     * 玩家事件选择结算（对应 resolvePendingEventChoice）。
     */
    public static GameState resolvePendingEventChoice(GameState state, String choiceId) {
        PendingEvent pending = state.getPendingEvent();
        if (pending == null) return state;

        String finalChoiceId = pending.getOptions().stream()
                .map(PendingEvent.EventOption::getId)
                .filter(id -> id.equals(choiceId))
                .findFirst()
                .orElse(pending.getOptions().get(0).getId());

        String resultText = applyEventChoiceEffect(state, pending, finalChoiceId);
        recordEventHistory(state, pending, finalChoiceId, resultText, false);

        PendingEvent.EventOption chosen = pending.getOptions().stream()
                .filter(o -> o.getId().equals(finalChoiceId))
                .findFirst()
                .orElse(pending.getOptions().get(0));

        GameEngine.addLogPublic(state, "event", pending.getTitle() + "：" + chosen.getLabel(),
                resultText, Boolean.TRUE.equals(pending.getMajor()));
        state.setPendingEvent(null);
        GameEngine.checkGameOver(state);
        return state;
    }

    private static void recordEventHistory(GameState state, PendingEvent pending, String choiceId, String resultText, boolean autoResolved) {
        Map<String, Object> record = new LinkedHashMap<>();
        record.put("id", pending.getId());
        record.put("eventId", pending.getEventId());
        record.put("effect", pending.getEffect());
        record.put("title", pending.getTitle());
        record.put("type", pending.getType());
        record.put("major", pending.getMajor());
        record.put("day", pending.getDay());
        record.put("nodeId", pending.getNodeId());
        record.put("nationId", pending.getNationId());
        record.put("description", pending.getDescription());
        record.put("resolvedDay", state.getDay());
        record.put("choiceId", choiceId);
        record.put("choiceLabel", choiceId);
        record.put("resultText", resultText);
        record.put("autoResolved", autoResolved);
        state.getEventHistory().add(0, record);
        while (state.getEventHistory().size() > 80) {
            state.getEventHistory().remove(state.getEventHistory().size() - 1);
        }
    }

    // ==================== 玩家事件效果 ====================

    /** 事件效果结算（对应 applyEventChoiceEffect） */
    private static String applyEventChoiceEffect(GameState state, PendingEvent pending, String choiceId) {
        NationState nation = state.getNations().get(pending.getNationId() != null ? pending.getNationId() : state.getPlayerNationId());
        NodeState node = state.getNodes().get(pending.getNodeId());
        return switch (pending.getEffect()) {
            case "foodLoss" -> resolveFoodLossChoice(nation, node, choiceId);
            case "oreLoss" -> resolveOreLossChoice(nation, node, choiceId);
            case "harvest" -> resolveHarvestChoice(nation, node, choiceId);
            case "bandits" -> resolveBanditChoice(nation, node, choiceId);
            case "rebellion" -> resolveRebellionChoice(nation, choiceId);
            case "caravan" -> resolveCaravanChoice(nation, node, choiceId);
            case "demonRaid" -> resolveDemonRaidChoice(state, nation, node, choiceId);
            case "pilgrimage" -> resolvePilgrimageChoice(nation, choiceId);
            default -> {
                nation.setStability(GameEngine.clamp(nation.getStability() + 1, 0, 100));
                yield "事件已经谨慎处理，国家状态略有好转。";
            }
        };
    }

    private static String resolveFoodLossChoice(NationState nation, NodeState node, String choiceId) {
        if ("relief".equals(choiceId)) {
            double gold = Math.min(nation.getGold(), randomInt(60, 130));
            nation.setGold(nation.getGold() - gold);
            double loss = Math.round(nation.getFood() * randomFloat(0.015, 0.035));
            nation.setFood(Math.max(0, nation.getFood() - loss));
            nation.setHappiness(GameEngine.clamp(nation.getHappiness() + 4, 0, 100));
            nation.setStability(GameEngine.clamp(nation.getStability() + 2, 0, 100));
            node.setDevelopment(GameEngine.clamp(node.getDevelopment() - 1, 0, 100));
            return "国库拨出 " + GameEngine.formatNumber((int) gold) + " 金币赈灾，粮食损失 " + GameEngine.formatNumber((int) loss)
                    + "。民众记住了这次救济，幸福与稳定上升。";
        }
        if ("protectGranary".equals(choiceId)) {
            double loss = Math.round(nation.getFood() * randomFloat(0.02, 0.045));
            nation.setFood(Math.max(0, nation.getFood() - loss));
            nation.setHappiness(GameEngine.clamp(nation.getHappiness() - 2, 0, 100));
            node.setDevelopment(GameEngine.clamp(node.getDevelopment() - 5, 0, 100));
            return "军需粮仓保住了，粮食损失 " + GameEngine.formatNumber((int) loss) + "，但地方恢复缓慢，幸福与发展度下降。";
        }
        double loss = Math.round(nation.getFood() * randomFloat(0.05, 0.1));
        nation.setFood(Math.max(0, nation.getFood() - loss));
        nation.setHappiness(GameEngine.clamp(nation.getHappiness() - 4, 0, 100));
        node.setDevelopment(GameEngine.clamp(node.getDevelopment() - 6, 0, 100));
        return "地方自救效果有限，粮食损失 " + GameEngine.formatNumber((int) loss) + "，当地发展与民心都受损。";
    }

    private static String resolveOreLossChoice(NationState nation, NodeState node, String choiceId) {
        if ("rescue".equals(choiceId)) {
            double gold = Math.min(nation.getGold(), randomInt(45, 90));
            double wood = Math.min(nation.getWood(), randomInt(30, 70));
            nation.setGold(nation.getGold() - gold);
            nation.setWood(Math.max(0, nation.getWood() - wood));
            double loss = Math.round(nation.getOre() * randomFloat(0.015, 0.035));
            nation.setOre(Math.max(0, nation.getOre() - loss));
            nation.setStability(GameEngine.clamp(nation.getStability() + 2, 0, 100));
            return "救援队消耗金币 " + GameEngine.formatNumber((int) gold) + "、木材 " + GameEngine.formatNumber((int) wood)
                    + "，矿物损失控制在 " + GameEngine.formatNumber((int) loss) + "，矿工家属的愤怒被安抚。";
        }
        if ("resume".equals(choiceId)) {
            double loss = Math.round(nation.getOre() * randomFloat(0.01, 0.025));
            nation.setOre(Math.max(0, nation.getOre() - loss));
            nation.setHappiness(GameEngine.clamp(nation.getHappiness() - 4, 0, 100));
            nation.setStability(GameEngine.clamp(nation.getStability() - 3, 0, 100));
            return "矿场很快复工，矿物只损失 " + GameEngine.formatNumber((int) loss) + "，但强行复工激起不满，幸福与稳定下降。";
        }
        double loss = Math.round(nation.getOre() * randomFloat(0.05, 0.1));
        nation.setOre(Math.max(0, nation.getOre() - loss));
        node.setOrePotential(GameEngine.clamp(node.getOrePotential() - 4, 0, 100));
        nation.setStability(GameEngine.clamp(nation.getStability() + 1, 0, 100));
        return "危险矿段被封闭，矿物损失 " + GameEngine.formatNumber((int) loss) + "，该城矿物潜力下降，但长期风险降低。";
    }

    private static String resolveHarvestChoice(NationState nation, NodeState node, String choiceId) {
        if ("store".equals(choiceId)) {
            double cost = Math.min(nation.getGold(), randomInt(40, 90));
            nation.setGold(nation.getGold() - cost);
            double gain = Math.round(ownedFoodBase(node) * randomFloat(0.18, 0.32));
            nation.setFood(nation.getFood() + gain);
            nation.setStability(GameEngine.clamp(nation.getStability() + 2, 0, 100));
            return "国家收购余粮，花费 " + GameEngine.formatNumber((int) cost) + " 金币，粮食增加 " + GameEngine.formatNumber((int) gain)
                    + "，粮仓让民心安定。";
        }
        if ("trade".equals(choiceId)) {
            double foodGain = Math.round(ownedFoodBase(node) * randomFloat(0.08, 0.16));
            double goldGain = randomInt(60, 150);
            nation.setFood(nation.getFood() + foodGain);
            nation.setGold(nation.getGold() + goldGain);
            nation.setDiplomacy(GameEngine.clamp(nation.getDiplomacy() + 3, 0, 100));
            return "商路被打开，粮食增加 " + GameEngine.formatNumber((int) foodGain) + "，金币增加 " + GameEngine.formatNumber((int) goldGain)
                    + "，外交影响力上升。";
        }
        double gain = Math.round(ownedFoodBase(node) * randomFloat(0.1, 0.2));
        nation.setFood(nation.getFood() + gain);
        nation.setHappiness(GameEngine.clamp(nation.getHappiness() + 5, 0, 100));
        return "庆典让丰收变成了全国的好消息，粮食增加 " + GameEngine.formatNumber((int) gain) + "，幸福明显上升。";
    }

    private static String resolveBanditChoice(NationState nation, NodeState node, String choiceId) {
        if ("suppress".equals(choiceId)) {
            double gold = Math.min(nation.getGold(), randomInt(30, 70));
            double loss = Math.round(nation.getArmy() * randomFloat(0.002, 0.006));
            nation.setGold(nation.getGold() - gold);
            nation.setArmy(Math.max(0, nation.getArmy() - loss));
            node.setAlert(GameEngine.clamp(node.getAlert() + 10, 0, 100));
            return "军队清剿盗匪，消耗 " + GameEngine.formatNumber((int) gold) + " 金币，损失 " + GameEngine.formatNumber((int) loss)
                    + " 名士兵，目标区域警戒提高。";
        }
        if ("recruitBandits".equals(choiceId)) {
            double recruits = randomInt(30, 90);
            nation.setArmy(nation.getArmy() + recruits);
            nation.setStability(GameEngine.clamp(nation.getStability() - 2, 0, 100));
            node.setAlert(GameEngine.clamp(node.getAlert() + 3, 0, 100));
            return "部分盗匪被招安，军队增加 " + GameEngine.formatNumber((int) recruits) + "，但民众对这批人的纪律仍有疑虑，稳定略降。";
        }
        double loss = Math.round(nation.getGold() * randomFloat(0.035, 0.075));
        nation.setGold(Math.max(0, nation.getGold() - loss));
        node.setAlert(GameEngine.clamp(node.getAlert() + 2, 0, 100));
        return "地方用钱摆平了盗匪，金币损失 " + GameEngine.formatNumber((int) loss) + "。短期平静了，但隐患仍在。";
    }

    private static String resolveRebellionChoice(NationState nation, String choiceId) {
        if ("concession".equals(choiceId)) {
            double gold = Math.min(nation.getGold(), randomInt(80, 180));
            nation.setGold(nation.getGold() - gold);
            nation.setHappiness(GameEngine.clamp(nation.getHappiness() + 8, 0, 100));
            nation.setStability(GameEngine.clamp(nation.getStability() + 7, 0, 100));
            nation.setWarFatigue(GameEngine.clamp(nation.getWarFatigue() - 3, 0, 100));
            return "你以减免、赈济和公开承诺换取平静，花费 " + GameEngine.formatNumber((int) gold) + " 金币，幸福与稳定回升。";
        }
        if ("crackdown".equals(choiceId)) {
            double popLoss = Math.round(nation.getPopulation() * randomFloat(0.002, 0.006));
            nation.setPopulation(Math.max(0, nation.getPopulation() - popLoss));
            nation.setStability(GameEngine.clamp(nation.getStability() + 4, 0, 100));
            nation.setHappiness(GameEngine.clamp(nation.getHappiness() - 8, 0, 100));
            nation.setWarFatigue(GameEngine.clamp(nation.getWarFatigue() + 7, 0, 100));
            return "镇压迅速压住了苗头，人口损失 " + GameEngine.formatNumber((int) popLoss)
                    + "，稳定短期回升，但幸福下降、战争疲劳上升。";
        }
        double gold = Math.min(nation.getGold(), randomInt(50, 120));
        nation.setGold(nation.getGold() - gold);
        nation.setStability(GameEngine.clamp(nation.getStability() + 3, 0, 100));
        nation.setDiplomacy(GameEngine.clamp(nation.getDiplomacy() + 1, 0, 100));
        return "调查组追查煽动者，消耗 " + GameEngine.formatNumber((int) gold) + " 金币。局势暂时缓和，稳定小幅恢复。";
    }

    private static String resolveCaravanChoice(NationState nation, NodeState node, String choiceId) {
        if ("fairTrade".equals(choiceId)) {
            double gain = randomInt(60, 140);
            nation.setGold(nation.getGold() + gain);
            nation.setDiplomacy(GameEngine.clamp(nation.getDiplomacy() + 4, 0, 100));
            return "公平交易带来 " + GameEngine.formatNumber((int) gain) + " 金币，商队称赞你的信誉，外交影响力上升。";
        }
        if ("heavyTariff".equals(choiceId)) {
            double gain = randomInt(110, 240);
            nation.setGold(nation.getGold() + gain);
            nation.setDiplomacy(GameEngine.clamp(nation.getDiplomacy() - 3, 0, 100));
            return "重税让国库增加 " + GameEngine.formatNumber((int) gain) + " 金币，但商队将不满带去了其他国家。";
        }
        double cost = Math.min(nation.getGold(), randomInt(35, 80));
        nation.setGold(nation.getGold() - cost);
        nation.setDiplomacy(GameEngine.clamp(nation.getDiplomacy() + 6, 0, 100));
        node.setAlert(GameEngine.clamp(node.getAlert() + 4, 0, 100));
        return "护送商队消耗 " + GameEngine.formatNumber((int) cost) + " 金币，外交影响力与边境警戒提高。";
    }

    private static String resolveDemonRaidChoice(GameState state, NationState nation, NodeState node, String choiceId) {
        if ("intercept".equals(choiceId)) {
            double soldierLoss = Math.round(nation.getArmy() * randomFloat(0.006, 0.015));
            nation.setArmy(Math.max(0, nation.getArmy() - soldierLoss));
            nation.setMorale(GameEngine.clamp(nation.getMorale() + 5, 0, 100));
            node.setAlert(GameEngine.clamp(node.getAlert() + 12, 0, 100));
            return "边军主动迎击，损失 " + GameEngine.formatNumber((int) soldierLoss) + " 名士兵，但打退了魔族斥候，士气和警戒提高。";
        }
        if ("fortify".equals(choiceId)) {
            double foodLoss = randomInt(40, 100);
            nation.setFood(Math.max(0, nation.getFood() - foodLoss));
            node.setAlert(GameEngine.clamp(node.getAlert() + 14, 0, 100));
            node.setDefense(GameEngine.clamp(node.getDefense() + 3, 0, 120));
            return "守军收缩防线，粮食损失 " + GameEngine.formatNumber((int) foodLoss)
                    + "，但" + node.getName() + "警戒和城防提高。";
        }
        nation.setDiplomacy(GameEngine.clamp(nation.getDiplomacy() + 6, 0, 100));
        for (String other : nation.getRelations().keySet()) {
            if (!"M01".equals(other)) {
                nation.getRelations().put(other, GameEngine.clamp(nation.getRelations().get(other) + 3, -100, 100));
            }
        }
        if (state.getRoute() == null) state.setRoute("demon");
        return "你将魔族动向通报各国。外交影响力提高，各国对魔王城的警戒更深，讨魔路线开始浮现。";
    }

    private static String resolvePilgrimageChoice(NationState nation, String choiceId) {
        if ("blessPeople".equals(choiceId)) {
            double cost = Math.min(nation.getFaith(), randomInt(20, 45));
            nation.setFaith(Math.max(0, nation.getFaith() - cost));
            nation.setHappiness(GameEngine.clamp(nation.getHappiness() + 6, 0, 100));
            nation.setStability(GameEngine.clamp(nation.getStability() + 4, 0, 100));
            return "圣职者为民众赐福，消耗信仰 " + GameEngine.formatNumber((int) cost) + "，幸福与稳定上升。";
        }
        if ("collectDonation".equals(choiceId)) {
            double faithGain = randomInt(15, 45);
            double goldGain = randomInt(60, 150);
            nation.setFaith(nation.getFaith() + faithGain);
            nation.setGold(nation.getGold() + goldGain);
            return "朝圣捐献充实了圣库，信仰增加 " + GameEngine.formatNumber((int) faithGain)
                    + "，金币增加 " + GameEngine.formatNumber((int) goldGain) + "。";
        }
        double faithGain = randomInt(25, 60);
        nation.setFaith(nation.getFaith() + faithGain);
        nation.setDiplomacy(GameEngine.clamp(nation.getDiplomacy() + 4, 0, 100));
        return "传教团带着圣徽前往各地，信仰增加 " + GameEngine.formatNumber((int) faithGain) + "，外交影响力提高。";
    }

    private static double ownedFoodBase(NodeState node) {
        return 400 + (node != null && node.getFoodPotential() != null ? node.getFoodPotential() : 40) * 10;
    }

    // ==================== AI 事件效果 ====================

    /**
     * 应用 AI 随机事件（对应 applyAiRandomEvent）。
     */
    private static void applyAiRandomEvent(GameState state, String nationId, EventConfig.EventTemplate event, NodeState node) {
        Map<String, Object> result = resolveAiEventEffect(state, nationId, event, node);
        recordAiEventIntel(state, nationId, event, node, result);
    }

    /**
     * AI 事件效果结算（对应 resolveAiEventEffect）。
     */
    private static Map<String, Object> resolveAiEventEffect(GameState state, String nationId,
                                                            EventConfig.EventTemplate event, NodeState node) {
        NationState nation = state.getNations().get(nationId);
        String nationName = Nations.get(nationId) != null ? Nations.get(nationId).name() : "未知势力";
        String text;
        String publicText;
        boolean major = false;

        switch (event.effect()) {
            case "aiGranaryRelief" -> {
                double gold = Math.min(nation.getGold(), randomInt(35, 90));
                double foodGain = randomInt(100, 240) + Math.round(ownedFoodBase(node) * randomFloat(0.03, 0.07));
                nation.setGold(Math.max(0, nation.getGold() - gold));
                nation.setFood(Math.max(0, nation.getFood() + foodGain));
                nation.setStability(GameEngine.clamp(nation.getStability() + 1, 0, 100));
                nation.setHappiness(GameEngine.clamp(nation.getHappiness() + 1, 0, 100));
                text = nationName + "调拨粮仓，消耗 " + GameEngine.formatNumber((int) gold) + " 金币，粮食增加 "
                        + GameEngine.formatNumber((int) foodGain) + "，民心略微安定。";
                publicText = nationName + "正在补充粮仓，短期粮食压力有所缓和。";
            }
            case "aiCivilUnrest" -> {
                double goldLoss = Math.round(nation.getGold() * randomFloat(0.015, 0.04));
                double popLoss = Math.round(nation.getPopulation() * randomFloat(0.001, 0.0035));
                nation.setGold(Math.max(0, nation.getGold() - goldLoss));
                nation.setPopulation(Math.max(0, nation.getPopulation() - popLoss));
                nation.setStability(GameEngine.clamp(nation.getStability() - 3, 0, 100));
                nation.setHappiness(GameEngine.clamp(nation.getHappiness() - 2, 0, 100));
                nation.setWarFatigue(GameEngine.clamp(nation.getWarFatigue() + 2, 0, 100));
                if (node != null) node.setAlert(GameEngine.clamp(node.getAlert() + 5, 0, 100));
                major = nation.getStability() < 35;
                text = nationName + "爆发地方骚动，金币损失 " + GameEngine.formatNumber((int) goldLoss)
                        + "，人口流失 " + GameEngine.formatNumber((int) popLoss) + "，稳定下降。";
                publicText = nationName + "内部出现骚动，国内稳定受到影响。";
            }
            case "aiBorderLockdown" -> {
                double gold = Math.min(nation.getGold(), randomInt(25, 70));
                nation.setGold(Math.max(0, nation.getGold() - gold));
                if (node != null) {
                    node.setAlert(GameEngine.clamp(node.getAlert() + randomInt(8, 16), 0, 100));
                    node.setDefense(GameEngine.clamp(node.getDefense() + randomInt(1, 3), 0, 120));
                }
                nation.setHappiness(GameEngine.clamp(nation.getHappiness() - 1, 0, 100));
                text = nationName + "在" + (node != null ? node.getName() : "边境") + "实施边境戒严，消耗 "
                        + GameEngine.formatNumber((int) gold) + " 金币，警戒与城防上升。";
                publicText = nationName + "加强了边境戒备。";
            }
            case "aiTradeBoom" -> {
                double goldGain = randomInt(70, 180);
                double foodGain = randomInt(40, 120);
                nation.setGold(nation.getGold() + goldGain);
                nation.setFood(nation.getFood() + foodGain);
                nation.setDiplomacy(GameEngine.clamp(nation.getDiplomacy() + 2, 0, 100));
                if (!"M01".equals(nationId)) changeRelationSimple(state, nationId, state.getPlayerNationId(), 1);
                text = nationName + "商路繁荣，金币增加 " + GameEngine.formatNumber((int) goldGain)
                        + "，粮食增加 " + GameEngine.formatNumber((int) foodGain) + "，外交影响力略升。";
                publicText = nationName + "近期贸易活跃，国库收入有所增加。";
            }
            case "aiRecruitmentDrive" -> {
                double recruits = Math.max(35, Math.round(nation.getPopulation() * randomFloat(0.006, 0.014)));
                double foodCost = Math.min(nation.getFood(), randomInt(60, 160));
                nation.setArmy(Math.max(0, nation.getArmy() + recruits));
                nation.setFood(Math.max(0, nation.getFood() - foodCost));
                nation.setMorale(GameEngine.clamp(nation.getMorale() + 2, 0, 100));
                nation.setHappiness(GameEngine.clamp(nation.getHappiness() - 1, 0, 100));
                text = nationName + "进行征兵动员，军队增加 " + GameEngine.formatNumber((int) recruits)
                        + "，消耗粮食 " + GameEngine.formatNumber((int) foodCost) + "。";
                publicText = nationName + "正在扩充军队，边境军力有所增长。";
            }
            case "aiScholarCouncil" -> {
                double gold = Math.min(nation.getGold(), randomInt(25, 80));
                double knowledgeGain = randomInt(18, 55);
                nation.setGold(Math.max(0, nation.getGold() - gold));
                nation.setKnowledge(Math.max(0, nation.getKnowledge() + knowledgeGain));
                if (nation.getCurrentResearch() != null) {
                    int remaining = ((Number) nation.getCurrentResearch().getOrDefault("remainingDays", 0)).intValue();
                    if (remaining > 1) nation.getCurrentResearch().put("remainingDays", remaining - 1);
                }
                text = nationName + "召开学者议会，消耗 " + GameEngine.formatNumber((int) gold)
                        + " 金币，知识增加 " + GameEngine.formatNumber((int) knowledgeGain) + "。";
                publicText = nationName + "的研究机构近期较为活跃。";
            }
            case "humanTradeCharter" -> {
                double goldGain = randomInt(100, 220);
                double foodGain = randomInt(90, 180);
                nation.setGold(nation.getGold() + goldGain);
                nation.setFood(nation.getFood() + foodGain);
                nation.setDiplomacy(GameEngine.clamp(nation.getDiplomacy() + 3, 0, 100));
                changeRelationSimple(state, nationId, state.getPlayerNationId(), 1);
                text = nationName + "签发王都商约，金币增加 " + GameEngine.formatNumber((int) goldGain)
                        + "，粮食增加 " + GameEngine.formatNumber((int) foodGain) + "，外交影响力提高。";
                publicText = nationName + "通过新商约扩大了贸易收益。";
            }
            case "elfForestRite" -> {
                double knowledgeGain = randomInt(28, 70);
                double crystalGain = randomInt(20, 55);
                nation.setKnowledge(Math.max(0, nation.getKnowledge() + knowledgeGain));
                nation.setMagicCrystal(Math.max(0, nation.getMagicCrystal() + crystalGain));
                nation.setHappiness(GameEngine.clamp(nation.getHappiness() + 2, 0, 100));
                if (node != null) node.setAlert(GameEngine.clamp(node.getAlert() + 2, 0, 100));
                text = nationName + "举行古林仪式，知识增加 " + GameEngine.formatNumber((int) knowledgeGain)
                        + "，魔晶增加 " + GameEngine.formatNumber((int) crystalGain) + "。";
                publicText = nationName + "的森林仪式增强了奥术储备。";
            }
            case "beastClanMigration" -> {
                double popGain = Math.max(40, Math.round(nation.getPopulation() * randomFloat(0.012, 0.028)));
                double recruits = randomInt(55, 150);
                double foodCost = Math.min(nation.getFood(), randomInt(80, 210));
                nation.setPopulation(Math.max(0, nation.getPopulation() + popGain));
                nation.setArmy(Math.max(0, nation.getArmy() + recruits));
                nation.setFood(Math.max(0, nation.getFood() - foodCost));
                nation.setHappiness(GameEngine.clamp(nation.getHappiness() + 2, 0, 100));
                nation.setStability(GameEngine.clamp(nation.getStability() - 1, 0, 100));
                text = nationName + "接纳部族迁徙，人口增加 " + GameEngine.formatNumber((int) popGain)
                        + "，军队增加 " + GameEngine.formatNumber((int) recruits)
                        + "，粮食消耗 " + GameEngine.formatNumber((int) foodCost) + "。";
                publicText = nationName + "有新的部族加入，人口与兵源有所增长。";
            }
            case "dwarfRuneForge" -> {
                double oreCost = Math.min(nation.getOre(), randomInt(45, 110));
                double weaponGain = randomInt(70, 150);
                double armorGain = randomInt(55, 130);
                nation.setOre(Math.max(0, nation.getOre() - oreCost));
                nation.setWeapons(Math.max(0, nation.getWeapons() + weaponGain));
                nation.setArmor(Math.max(0, nation.getArmor() + armorGain));
                nation.setMorale(GameEngine.clamp(nation.getMorale() + 2, 0, 100));
                text = nationName + "启动符文锻炉，矿物消耗 " + GameEngine.formatNumber((int) oreCost)
                        + "，武器增加 " + GameEngine.formatNumber((int) weaponGain)
                        + "，护甲增加 " + GameEngine.formatNumber((int) armorGain) + "。";
                publicText = nationName + "的军工产出增强，装备储备上升。";
            }
            case "holyPilgrimage" -> {
                double faithGain = randomInt(45, 95);
                double goldGain = randomInt(55, 140);
                nation.setFaith(Math.max(0, nation.getFaith() + faithGain));
                nation.setGold(Math.max(0, nation.getGold() + goldGain));
                nation.setStability(GameEngine.clamp(nation.getStability() + 2, 0, 100));
                nation.setDiplomacy(GameEngine.clamp(nation.getDiplomacy() + 2, 0, 100));
                changeRelationSimple(state, nationId, state.getPlayerNationId(), 1);
                text = nationName + "组织圣谕巡礼，信仰增加 " + GameEngine.formatNumber((int) faithGain)
                        + "，金币增加 " + GameEngine.formatNumber((int) goldGain) + "，稳定与外交提高。";
                publicText = nationName + "的朝圣活动扩大了宗教影响。";
            }
            case "demonMuster" -> {
                double armyGain = Math.max(160, Math.round(nation.getArmy() * randomFloat(0.025, 0.05)));
                double oreCost = Math.min(nation.getOre(), randomInt(80, 180));
                nation.setArmy(Math.max(0, nation.getArmy() + armyGain));
                nation.setOre(Math.max(0, nation.getOre() - oreCost));
                nation.setMorale(GameEngine.clamp(nation.getMorale() + 2, 0, 100));
                if (node != null) {
                    node.setGarrison(Math.max(node.getGarrison(), Math.round(node.getGarrison() + armyGain * 0.55)));
                }
                major = true;
                text = nationName + "完成深渊军团整编，军队增加 " + GameEngine.formatNumber((int) armyGain)
                        + "，矿物消耗 " + GameEngine.formatNumber((int) oreCost) + "，士气上升。";
                publicText = "魔王城深处传出战鼓，恶魔军团规模继续扩大。";
            }
            case "demonMiasma" -> {
                double armyGain = Math.max(80, Math.round(nation.getArmy() * randomFloat(0.01, 0.025)));
                double knowledgeGain = randomInt(12, 35);
                nation.setArmy(Math.max(0, nation.getArmy() + armyGain));
                nation.setKnowledge(Math.max(0, nation.getKnowledge() + knowledgeGain));
                nation.setMorale(GameEngine.clamp(nation.getMorale() + 1, 0, 100));
                if (node != null) {
                    for (String neighborId : GameEngine.getNeighborIds(node.getId())) {
                        NodeState neighbor = state.getNodes().get(neighborId);
                        if (neighbor == null || "M01".equals(neighbor.getOwnerId())) continue;
                        neighbor.setAlert(GameEngine.clamp(neighbor.getAlert() + 4, 0, 100));
                        NationState owner = state.getNations().get(neighbor.getOwnerId());
                        if (owner != null) owner.setMorale(GameEngine.clamp(owner.getMorale() - 1, 0, 100));
                    }
                }
                major = true;
                text = nationName + "周边魔瘴外溢，军队增加 " + GameEngine.formatNumber((int) armyGain)
                        + "，知识增加 " + GameEngine.formatNumber((int) knowledgeGain) + "，邻近城池警戒上升。";
                publicText = "魔王城外的魔瘴变浓，邻近国家纷纷提高警戒。";
            }
            default -> {
                nation.setStability(GameEngine.clamp(nation.getStability() + 1, 0, 100));
                text = nationName + "完成了一次内部调整，稳定略有上升。";
                publicText = nationName + "内部出现新的动向。";
            }
        }

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("text", text);
        result.put("publicText", publicText);
        result.put("major", major);
        return result;
    }

    /** 记录 AI 事件情报（对应 recordAiEventIntel） */
    private static void recordAiEventIntel(GameState state, String nationId, EventConfig.EventTemplate event,
                                           NodeState node, Map<String, Object> result) {
        String nationName = Nations.get(nationId) != null ? Nations.get(nationId).name() : "未知势力";
        String title = nationName + "：" + event.name();
        String publicText = (String) result.get("publicText");
        String text = (String) result.get("text");
        boolean major = (Boolean) result.get("major");

        Map<String, Object> intel = new LinkedHashMap<>();
        intel.put("id", UUID.randomUUID().toString());
        intel.put("day", state.getDay());
        intel.put("type", event.type());
        intel.put("eventId", event.id());
        intel.put("nationId", nationId);
        intel.put("nodeId", node != null ? node.getId() : null);
        intel.put("title", title);
        intel.put("text", publicText != null ? publicText : text);
        intel.put("resultText", text);
        intel.put("major", major);
        intel.put("resolvedDay", state.getDay());
        intel.put("choiceId", "ai-auto");
        intel.put("choiceLabel", "自动结算");

        if (state.getAiIntel() == null) state.setAiIntel(new LinkedHashMap<>());
        state.getAiIntel().put(nationId, intel);
        state.getEventHistory().add(0, intel);
        while (state.getEventHistory().size() > 80) {
            state.getEventHistory().remove(state.getEventHistory().size() - 1);
        }

        if (isAiIntelVisible(state, nationId, major)) {
            GameEngine.addLogPublic(state, major ? "world" : "intel", title,
                    publicText != null ? publicText : text, major);
        }
    }

    /** 判断 AI 情报是否可见（对应 isAiIntelVisible） */
    private static boolean isAiIntelVisible(GameState state, String nationId, boolean major) {
        if (major || "M01".equals(nationId)) return true;
        NationState player = state.getNations().get(state.getPlayerNationId());
        if (player.getAllies().contains(nationId) || player.getAtWarWith().contains(nationId)) return true;
        if (player.getRelations().getOrDefault(nationId, 0) >= 50) return true;
        return sharesBorder(state, state.getPlayerNationId(), nationId);
    }

    /** 是否接壤（对应 sharesBorder） */
    private static boolean sharesBorder(GameState state, String a, String b) {
        List<NodeState> aNodes = GameEngine.getOwnedNodes(state, a);
        List<NodeState> bNodes = GameEngine.getOwnedNodes(state, b);
        for (NodeState nodeA : aNodes) {
            for (String neighborId : GameEngine.getNeighborIds(nodeA.getId())) {
                for (NodeState nodeB : bNodes) {
                    if (neighborId.equals(nodeB.getId())) return true;
                }
            }
        }
        return false;
    }

    private static void changeRelationSimple(GameState state, String a, String b, int delta) {
        NationState nationA = state.getNations().get(a);
        NationState nationB = state.getNations().get(b);
        if (nationA == null || nationB == null) return;
        nationA.getRelations().put(b, GameEngine.clamp(nationA.getRelations().getOrDefault(b, 0) + delta, -100, 100));
        nationB.getRelations().put(a, GameEngine.clamp(nationB.getRelations().getOrDefault(a, 0) + delta, -100, 100));
    }

    // ==================== 工具 ====================

    private static int randomInt(int min, int max) {
        return min + (int) (Math.random() * (max - min + 1));
    }

    private static double randomFloat(double min, double max) {
        return min + Math.random() * (max - min);
    }

    private static void shuffle(List<String> items) {
        for (int i = items.size() - 1; i > 0; i--) {
            int j = randomInt(0, i);
            String temp = items.get(i);
            items.set(i, items.get(j));
            items.set(j, temp);
        }
    }
}
