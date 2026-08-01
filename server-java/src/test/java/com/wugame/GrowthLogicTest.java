package com.wugame;

import com.wugame.engine.GameEngine;
import com.wugame.model.GameState;
import com.wugame.model.NationState;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 每日国家增长逻辑回归测试：
 * 1. 人口下降时稳定/幸福度应联动下降
 * 2. 税收政策应影响金币收入和幸福/稳定
 * 3. 建筑加成（幸福度）应生效
 */
class GrowthLogicTest {

    private GameState newGame() {
        return GameEngine.createNewGame("N01", "standard");
    }

    @Test
    void populationDropReducesStabilityAndHappiness() {
        GameState state = newGame();
        NationState player = state.getNations().get("N01");

        // 粮食耗尽触发人口持续下降；连续推进 3 天累计惩罚
        player.setFood(0.0);
        double beforeStability = player.getStability();
        double beforeHappiness = player.getHappiness();
        double beforePopulation = player.getPopulation();

        for (int i = 0; i < 3; i++) {
            GameEngine.advanceOneDay(state);
        }

        double afterPopulation = player.getPopulation();
        assertTrue(afterPopulation < beforePopulation, "缺粮时人口应下降");

        // 人口累计下降后，稳定/幸福应低于原值（惩罚累计，足以覆盖随机事件扰动）
        double afterStability = player.getStability();
        double afterHappiness = player.getHappiness();
        assertTrue(afterStability < beforeStability,
                "人口下降时稳定度应下降（before=" + beforeStability + ", after=" + afterStability + "）");
        assertTrue(afterHappiness < beforeHappiness,
                "人口下降时幸福度应下降（before=" + beforeHappiness + ", after=" + afterHappiness + "）");
    }

    @Test
    void harshTaxReducesHappinessAndStability() {
        GameState state = newGame();
        NationState player = state.getNations().get("N01");

        // 设置苛税：happiness -0.22, stability -0.15
        player.setTaxPolicy("harsh");
        double beforeHappiness = player.getHappiness();
        double beforeStability = player.getStability();

        GameEngine.advanceOneDay(state);

        assertTrue(player.getHappiness() < beforeHappiness, "苛税应降低幸福度");
        assertTrue(player.getStability() < beforeStability, "苛税应降低稳定度");
    }

    @Test
    void reliefTaxImprovesHappiness() {
        GameState state = newGame();
        NationState player = state.getNations().get("N01");

        // 设置免税/救济：happiness +0.1, stability +0.05
        player.setTaxPolicy("relief");
        double beforeHappiness = player.getHappiness();
        double beforeStability = player.getStability();

        GameEngine.advanceOneDay(state);

        assertTrue(player.getHappiness() > beforeHappiness, "免税应提高幸福度");
        assertTrue(player.getStability() > beforeStability, "免税应提高稳定度");
    }
}
