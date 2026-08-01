package com.wugame;

import com.wugame.engine.GameEngine;
import com.wugame.model.GameState;
import com.wugame.model.NationState;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 建造系统回归测试：
 * 1. 队列中在建的同类型建筑应计入等级，防止超出上限（bug: 重复建造）
 * 2. 推进天数后，未完工的建筑应保留在队列中（bug: 推进后建筑消失）
 */
class ConstructionTest {

    private GameState newGame() {
        return GameEngine.createNewGame("N01", "standard");
    }

    @Test
    void startConstructionBlocksDuplicateBeyondCap() {
        GameState state = newGame();
        NationState player = state.getNations().get("N01");

        // 农田 maxLevel=5，科技上限 BASE=1（无科技）
        // 先给足资源，建造第一个农田应成功
        player.setGold(1000.0);
        player.setWood(1000.0);

        GameState afterFirst = GameEngine.startConstruction(state, "farm");
        assertEquals(1, afterFirst.getNations().get("N01").getConstructionQueue().size(), "第一个农田应进入队列");

        // 再次建造：队列已有 1 个在建 + 0 已完工 = effectiveLevel 1 >= 科技上限 1
        GameState afterSecond = GameEngine.startConstruction(afterFirst, "farm");
        int queueSize = afterSecond.getNations().get("N01").getConstructionQueue().size();
        assertEquals(1, queueSize, "达到科技上限后不应重复进入队列");
    }

    @Test
    void advanceDayKeepsUnfinishedBuildingsInQueue() {
        GameState state = newGame();
        NationState player = state.getNations().get("N01");
        player.setGold(1000.0);
        player.setWood(1000.0);

        // 建造一个 2 天的建筑
        GameState afterBuild = GameEngine.startConstruction(state, "farm");
        NationState after = afterBuild.getNations().get("N01");
        assertEquals(1, after.getConstructionQueue().size());
        Map<String, Object> item = after.getConstructionQueue().get(0);
        assertEquals(2, ((Number) item.get("remainingDays")).intValue());

        // 推进 1 天：remainingDays 2 -> 1，未完工，应保留在队列
        GameState afterDay1 = GameEngine.advanceOneDay(afterBuild);
        NationState afterDay1Nation = afterDay1.getNations().get("N01");
        assertEquals(1, afterDay1Nation.getConstructionQueue().size(), "推进 1 天后未完工建筑应保留在队列");
        Map<String, Object> itemAfterDay1 = afterDay1Nation.getConstructionQueue().get(0);
        assertEquals(1, ((Number) itemAfterDay1.get("remainingDays")).intValue());
        assertEquals(0, afterDay1Nation.getBuildings().getOrDefault("farm", 0), "未完工不应增加建筑等级");

        // 再推进 1 天：remainingDays 1 -> 0，完工，应从队列移除并 +1 等级
        GameState afterDay2 = GameEngine.advanceOneDay(afterDay1);
        NationState afterDay2Nation = afterDay2.getNations().get("N01");
        assertEquals(0, afterDay2Nation.getConstructionQueue().size(), "完工后应从队列移除");
        assertEquals(1, afterDay2Nation.getBuildings().getOrDefault("farm", 0), "完工后建筑等级 +1");
    }
}
