package com.wugame.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.Data;

/**
 * 玩家编队（对应 JS 中 state.formation）。
 * 分为前/中/后三军，每军指定兵种、兵力、武器与护甲。
 */
@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class FormationState {

    /** 阵型 id（balanced/offensive/defensive 等） */
    private String formationId = "balanced";

    /** 前军 */
    private FormationSlot front;

    /** 中军 */
    private FormationSlot middle;

    /** 后军 */
    private FormationSlot back;

    /** 预备兵力 */
    private Integer reserve = 0;

    /**
     * 编队单军配置。
     */
    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class FormationSlot {
        /** 兵种 id */
        private String unitId;

        /** 兵力数量 */
        private Integer soldiers;

        /** 武器等级 */
        private String weapon = "standard";

        /** 护甲等级 */
        private String armor = "standard";
    }
}
