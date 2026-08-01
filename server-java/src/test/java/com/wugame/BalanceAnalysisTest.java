package com.wugame;

import com.wugame.engine.GameEngine;
import com.wugame.engine.GameEvents;
import com.wugame.model.GameState;
import com.wugame.model.NationState;
import org.junit.jupiter.api.Test;

/**
 * 数值平衡分析：输出各国 100 天发展的关键数值曲线。
 * 通过观察资源/人口/兵力/稳定度的走向，发现不平衡点。
 */
class BalanceAnalysisTest {

    @Test
    void printNationDevelopmentCurves() {
        String[] nations = {"N01", "N02", "N03", "N04", "N05"};
        for (String playerNation : nations) {
            GameState state = GameEngine.createNewGame(playerNation, "standard");
            System.out.println("\n===== 玩家=" + playerNation + " =====");
            // 玩家给予初始资源，模拟正常发展
            NationState player = state.getNations().get(playerNation);
            player.setGold(1000.0);
            player.setWood(1000.0);
            player.setStone(500.0);

            // 先建造基础建筑
            for (String bid : new String[]{"farm", "lumberCamp"}) {
                GameEngine.startConstruction(state, bid);
            }

            int[] checkpoints = {1, 10, 30, 60, 100};
            int checkpointIdx = 0;
            for (int day = 1; day <= 100; day++) {
                state = GameEngine.advanceOneDay(state);
                if (state.getPendingEvent() != null && !state.getPendingEvent().getOptions().isEmpty()) {
                    state = GameEvents.resolvePendingEventChoice(state, state.getPendingEvent().getOptions().get(0).getId());
                }
                if (checkpointIdx < checkpoints.length && day == checkpoints[checkpointIdx]) {
                    printSnapshot(state, playerNation, day);
                    checkpointIdx++;
                }
            }
        }
    }

    private void printSnapshot(GameState state, String playerId, int day) {
        NationState player = state.getNations().get(playerId);
        StringBuilder sb = new StringBuilder();
        sb.append(String.format("D%-4d 人%-8.0f 食%-8.0f 金%-8.0f 军%-8.0f 稳%-5.0f 幸%-5.0f 战%-5.0f",
                day,
                player.getPopulation(),
                player.getFood(),
                player.getGold(),
                player.getArmy(),
                player.getStability(),
                player.getHappiness(),
                player.getWarFatigue()));

        // 统计魔王城兵力作为对照
        NationState demon = state.getNations().get("M01");
        sb.append(String.format(" | 魔王军%-8.0f 魔食%-8.0f", demon.getArmy(), demon.getFood()));

        // 统计存活国家数
        long alive = state.getNations().values().stream().filter(n -> Boolean.TRUE.equals(n.getAlive())).count();
        sb.append(" | 存活" + alive);

        // 玩家拥有的节点数
        long owned = state.getNodes().values().stream().filter(n -> playerId.equals(n.getOwnerId())).count();
        sb.append(" 领地" + owned);

        System.out.println(sb);
    }
}
