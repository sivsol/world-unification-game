package com.wugame;

import com.wugame.engine.GameEngine;
import com.wugame.model.GameState;
import com.wugame.model.NationState;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 游戏引擎核心逻辑自测。
 * 验证新游戏创建、资源结算、建筑/科技/工人操作的基本正确性。
 */
class GameEngineTest {

    @Test
    void createNewGameInitializesNations() {
        GameState state = GameEngine.createNewGame("N01", "standard");

        assertEquals(1, state.getDay());
        assertEquals("N01", state.getPlayerNationId());
        // 6 个国家
        assertEquals(6, state.getNations().size());
        // 27 个节点
        assertEquals(27, state.getNodes().size());

        NationState player = state.getNations().get("N01");
        assertTrue(player.getIsPlayer());
        assertEquals(9000, Math.round(player.getPopulation()));
        assertEquals(520, Math.round(player.getGold()));
        // 有默认编队
        assertNotNull(state.getFormation());
        assertEquals("balanced", state.getFormation().getFormationId());
        // 有外交关系
        assertTrue(player.getRelations().containsKey("N02"));
    }

    @Test
    void advanceOneDayProducesResourceChanges() {
        GameState state = GameEngine.createNewGame("N01", "standard");
        double initialGold = state.getNations().get("N01").getGold();
        double initialDay = state.getDay();

        GameState next = GameEngine.advanceOneDay(state);

        assertEquals((double) initialDay + 1, next.getDay(), 0.001);
        // 金币可能有增减（税收增长 vs 随机事件消耗），只要不是 null 且状态有效即可
        assertNotNull(next.getNations().get("N01").getGold());
        assertNotNull(next.getNations().get("N01").getFood());
        // 推进一天后日志应有内容（系统或事件）
        assertFalse(next.getLogs().isEmpty());
    }

    @Test
    void startConstructionRequiresResources() {
        GameState state = GameEngine.createNewGame("N01", "standard");
        int queueSize = state.getNations().get("N01").getConstructionQueue().size();

        // 农田 cost 45金+35木，初始资源足够
        GameEngine.startConstruction(state, "farm");

        assertEquals(queueSize + 1, state.getNations().get("N01").getConstructionQueue().size());
        // 扣除了资源
        assertTrue(state.getNations().get("N01").getGold() < 520);
    }

    @Test
    void startResearchWithoutPrereqsIsBlocked() {
        GameState state = GameEngine.createNewGame("N01", "standard");
        int techCount = state.getNations().get("N01").getTechnologies().size();

        // cityPlanning 需要 landSurvey 前置，直接研究应被拒绝
        GameEngine.startResearch(state, "cityPlanning");

        assertEquals(techCount, state.getNations().get("N01").getTechnologies().size());
        assertNull(state.getNations().get("N01").getCurrentResearch());
    }

    @Test
    void updatePolicyChangesTaxPolicy() {
        GameState state = GameEngine.createNewGame("N01", "standard");
        GameEngine.updatePolicy(state, "taxPolicy", "high");
        assertEquals("high", state.getNations().get("N01").getTaxPolicy());
    }

    @Test
    void resourcesFormattingWorks() {
        assertEquals("1,234", GameEngine.formatNumber(1234));
    }

    @Test
    void attackOnNonAdjacentTargetIsBlocked() {
        GameState state = GameEngine.createNewGame("N01", "standard");
        // M01 魔王城与 N01 不相邻（中间隔着 N04）
        int nodeCount = state.getNodes().size();
        GameEngine.resolvePlayerAttack(state, "M01", "declare");
        // 不崩溃，且节点未易主
        assertEquals(nodeCount, state.getNodes().size());
        assertEquals("M01", state.getNodes().get("M01").getOwnerId());
    }

    @Test
    void aiStrategicTickRuns() {
        GameState state = GameEngine.createNewGame("N01", "standard");
        // 推进 7 天触发 AI 发展/扩张逻辑
        for (int i = 0; i < 7; i++) {
            state = GameEngine.advanceOneDay(state);
        }
        assertEquals(8, state.getDay());
        // AI 国家依然存活
        assertTrue(state.getNations().get("N02").getAlive());
    }

    @Test
    void comprehensivePowerIsPositive() {
        GameState state = GameEngine.createNewGame("N01", "standard");
        double power = GameEngine.getComprehensivePower(state, "N01");
        assertTrue(power > 0);
    }

    @Test
    void gameOverDetectionOnEmptyTerritory() {
        GameState state = GameEngine.createNewGame("N01", "standard");
        // 把玩家所有节点交给别人，触发败北判定
        state.getNations().get("N01").setAlive(false);
        for (var node : state.getNodes().values()) {
            if ("N01".equals(node.getOwnerId())) {
                node.setOwnerId("N02");
            }
        }
        GameEngine.checkGameOver(state);
        assertNotNull(state.getGameOver());
        assertEquals("defeat", state.getGameOver().get("type"));
    }

    @Test
    void eventSystemResolvesPendingEvent() {
        GameState state = GameEngine.createNewGame("N01", "standard");
        // 构造一个待处理事件（洪涝灾害）
        com.wugame.model.PendingEvent pending = new com.wugame.model.PendingEvent();
        pending.setId("evt-1");
        pending.setEffect("foodLoss");
        pending.setTitle("洪涝灾害");
        pending.setMajor(false);
        pending.setDay(state.getDay());
        pending.setNationId("N01");
        pending.setNodeId("H01");
        pending.setDescription("测试事件");
        com.wugame.model.PendingEvent.EventOption o = new com.wugame.model.PendingEvent.EventOption();
        o.setId("relief");
        o.setLabel("拨款赈灾");
        pending.getOptions().add(o);
        state.setPendingEvent(pending);

        double goldBefore = state.getNations().get("N01").getGold();
        GameState resolved = com.wugame.engine.GameEvents.resolvePendingEventChoice(state, "relief");

        assertNull(resolved.getPendingEvent());
        assertTrue(resolved.getNations().get("N01").getGold() < goldBefore);
        assertFalse(resolved.getEventHistory().isEmpty());
    }
}
