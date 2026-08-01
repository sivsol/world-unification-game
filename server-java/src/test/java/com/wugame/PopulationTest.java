package com.wugame;

import com.wugame.engine.GameEngine;
import com.wugame.model.GameState;
import com.wugame.model.NationState;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 人口/工人分配回归测试：
 * 1. 字符串数字解析：前端 input 传字符串，后端不应把值归零
 * 2. 粮食不足时人口不应继续增长
 */
class PopulationTest {

    private GameState newGame() {
        return GameEngine.createNewGame("N01", "standard");
    }

    @Test
    void updateWorkersAcceptsStringNumber() {
        GameState state = newGame();
        NationState player = state.getNations().get("N01");

        // 先造一个建筑（农田）并等它完工，让建筑等级>0 从而有工人容量
        player.setGold(1000.0);
        player.setWood(1000.0);
        GameState afterBuild = GameEngine.startConstruction(state, "farm");
        // 模拟推进 2 天让建筑完工
        GameState afterComplete = GameEngine.advanceOneDay(afterBuild);
        afterComplete = GameEngine.advanceOneDay(afterComplete);
        NationState playerAfter = afterComplete.getNations().get("N01");
        assertEquals(1, playerAfter.getBuildings().getOrDefault("farm", 0), "农田应已完工");

        // 分配工人（容量 = 1级 * 500 = 500），前端会传字符串 "200"
        GameState afterAssign = GameEngine.updateBuildingWorkers(afterComplete, "farm", 200);
        NationState playerAssigned = afterAssign.getNations().get("N01");
        assertEquals(200, playerAssigned.getBuildingWorkers().getOrDefault("farm", 0), "分配 200 工人应生效");
    }

    @Test
    void populationDoesNotGrowWhenFoodDepleted() {
        GameState state = newGame();
        NationState player = state.getNations().get("N01");
        player.setFood(0.0);  // 粮食耗尽

        double before = player.getPopulation();
        GameEngine.advanceOneDay(state);
        double after = player.getPopulation();

        assertTrue(after <= before, "粮食不足时人口不应增长（before=" + before + ", after=" + after + "）");
    }

    @Test
    void formationSoldiersAcceptsStringNumber() {
        GameState state = newGame();
        // 前端传 "123" 字符串，应解析为 123 而非 0
        GameState afterUpdate = GameEngine.updateFormation(state, "front.soldiers", "123");
        assertEquals(123, afterUpdate.getFormation().getFront().getSoldiers(), "字符串兵力应被正确解析");
    }
}
