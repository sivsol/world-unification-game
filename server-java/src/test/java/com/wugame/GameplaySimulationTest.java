package com.wugame;

import com.wugame.engine.GameEngine;
import com.wugame.engine.GameEvents;
import com.wugame.model.GameState;
import com.wugame.model.NationState;
import com.wugame.model.NodeState;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 完整游戏流程模拟测试。
 * 模拟真实玩法：建号 → 建造 → 研究 → 分配工人 → 改税 → 编队 → 外交 → 国家行动 → 战斗 → 路线 → 事件 → 推进，
 * 捕获异常、NaN、资源越界、空指针等隐藏问题。
 */
class GameplaySimulationTest {

    private final List<String> errors = new ArrayList<>();

    private void check(GameState state, String phase) {
        // 通用一致性检查
        for (NationState nation : state.getNations().values()) {
            assertFinite(nation.getPopulation(), phase + " pop");
            assertFinite(nation.getFood(), phase + " food");
            assertFinite(nation.getGold(), phase + " gold");
            assertFinite(nation.getWood(), phase + " wood");
            assertFinite(nation.getStone(), phase + " stone");
            assertFinite(nation.getOre(), phase + " ore");
            assertFinite(nation.getKnowledge(), phase + " knowledge");
            assertFinite(nation.getArmy(), phase + " army");
            assertFinite(nation.getStability(), phase + " stability");
            assertFinite(nation.getHappiness(), phase + " happiness");
            assertFinite(nation.getMorale(), phase + " morale");
            assertFinite(nation.getWarFatigue(), phase + " warFatigue");
            assertTrue(nation.getStability() >= 0 && nation.getStability() <= 100, phase + " stability range");
            assertTrue(nation.getHappiness() >= 0 && nation.getHappiness() <= 100, phase + " happiness range");
            assertTrue(nation.getMorale() >= 0 && nation.getMorale() <= 100, phase + " morale range");
        }
    }

    private void assertFinite(Double value, String label) {
        if (value != null && (Double.isNaN(value) || Double.isInfinite(value))) {
            errors.add(label + " 不是有限数: " + value);
        }
    }

    @Test
    void fullGameplaySimulation() {
        GameState state = GameEngine.createNewGame("N01", "standard");
        NationState player = state.getNations().get("N01");
        check(state, "开局");

        // 给玩家足够资源以便尝试各种操作
        player.setGold(5000.0);
        player.setWood(5000.0);
        player.setStone(5000.0);
        player.setOre(5000.0);
        player.setKnowledge(3000.0);
        player.setFood(8000.0);

        // 1. 建造农田/伐木场/市场/学馆（覆盖不同建造）
        for (String bid : new String[]{"farm", "lumberCamp", "market", "academy"}) {
            state = GameEngine.startConstruction(state, bid);
            check(state, "建造" + bid);
        }

        // 2. 推进 3 天让建筑完工
        for (int i = 0; i < 3; i++) {
            state = GameEngine.advanceOneDay(state);
        }
        check(state, "建造完工后");

        // 3. 分配工人（数字形式）
        state = GameEngine.updateBuildingWorkers(state, "farm", 200);
        state = GameEngine.updateBuildingWorkers(state, "lumberCamp", 100);
        check(state, "分配工人");

        // 4. 研究科技
        for (String techId : new String[]{"landSurvey", "agriculture", "taxSystem"}) {
            state = GameEngine.startResearch(state, techId);
            check(state, "研究" + techId);
        }
        // 推进 5 天完成研究
        for (int i = 0; i < 5; i++) {
            state = GameEngine.advanceOneDay(state);
        }
        check(state, "研究完成后");

        // 5. 改变税收政策
        state = GameEngine.updatePolicy(state, "taxPolicy", "high");
        check(state, "改税 high");
        state = GameEngine.updatePolicy(state, "taxPolicy", "standard");

        // 6. 编队调整（字符串数字模拟前端）
        state = GameEngine.updateFormation(state, "front.soldiers", "300");
        state = GameEngine.updateFormationType(state, "defensive");
        check(state, "编队调整");

        // 7. 外交行动（找盟友改善关系）
        NationState target = null;
        for (NationState n : state.getNations().values()) {
            if (!"N01".equals(n.getId()) && !"M01".equals(n.getId())) { target = n; break; }
        }
        assertNotNull(target);
        state = GameEngine.performDiplomacyAction(state, target.getId(), "improve");
        check(state, "外交 improve");

        // 8. 国家行动（征兵/庆典）
        state = GameEngine.performNationalAction(state, "festival", null);
        check(state, "国家行动 festival");

        // 9. 尝试攻击相邻节点
        List<NodeState> targets = GameEngine.getAdjacentTargets(state, "N01");
        if (!targets.isEmpty()) {
            state = GameEngine.resolvePlayerAttack(state, targets.get(0).getId(), "normal");
            check(state, "攻击 " + targets.get(0).getId());
        }

        // 10. 选择路线（conquest）
        state = GameEngine.setRoute(state, "conquest");
        check(state, "选择路线");

        // 11. 长距离推进（模拟 30 天，覆盖 AI 行动、事件、胜负判定）
        for (int i = 0; i < 30; i++) {
            state = GameEngine.advanceOneDay(state);
            check(state, "推进第" + (i + 1) + "天");
            // 处理待处理事件（选第一个选项）
            if (state.getPendingEvent() != null && !state.getPendingEvent().getOptions().isEmpty()) {
                state = GameEvents.resolvePendingEventChoice(state, state.getPendingEvent().getOptions().get(0).getId());
            }
        }

        // 12. 推进天数不应为负或异常
        assertTrue(state.getDay() > 0, "游戏天数应递增");

        // 输出发现的错误
        if (!errors.isEmpty()) {
            fail("游戏流程中发现 " + errors.size() + " 个问题:\n" + String.join("\n", errors));
        }
    }

    @Test
    void aiNationsDevelopWithoutCrash() {
        // 模拟 AI 国家独立发展 50 天，确保 AI 行动/事件不崩溃
        GameState state = GameEngine.createNewGame("N02", "hard");
        for (int i = 0; i < 50; i++) {
            state = GameEngine.advanceOneDay(state);
            check(state, "AI推演第" + (i + 1) + "天");
            if (state.getPendingEvent() != null && !state.getPendingEvent().getOptions().isEmpty()) {
                state = GameEvents.resolvePendingEventChoice(state, state.getPendingEvent().getOptions().get(0).getId());
            }
        }
        // 至少应有一些国家存活或游戏结束，但不能有异常数值
        for (NationState nation : state.getNations().values()) {
            assertNotNull(nation.getId());
        }
    }

    @Test
    void saveRoundTripPreservesState() throws Exception {
        // 模拟序列化往返（对应 JSONB 存档）
        com.fasterxml.jackson.databind.ObjectMapper mapper = new com.fasterxml.jackson.databind.ObjectMapper();
        GameState state = GameEngine.createNewGame("N01", "standard");
        // 做些操作让状态非初始
        state.getNations().get("N01").setGold(9999.0);
        state = GameEngine.startConstruction(state, "farm");
        double expectedGold = state.getNations().get("N01").getGold(); // 9999 - 45 (farm 消耗)
        int expectedQueue = state.getNations().get("N01").getConstructionQueue().size();

        String json = mapper.writeValueAsString(state);
        GameState restored = mapper.readValue(json, GameState.class);

        assertEquals(state.getDay(), restored.getDay());
        assertEquals(state.getPlayerNationId(), restored.getPlayerNationId());
        assertEquals(expectedGold, restored.getNations().get("N01").getGold(), 0.001);
        assertEquals(expectedQueue, restored.getNations().get("N01").getConstructionQueue().size());
        assertEquals(state.getNodes().size(), restored.getNodes().size());
        // 验证建造队列内容完整（buildingId/remainingDays/totalDays）
        assertEquals("farm", restored.getNations().get("N01").getConstructionQueue().get(0).get("buildingId"));
        assertNotNull(restored.getNations().get("N01").getConstructionQueue().get(0).get("remainingDays"));
    }
}
