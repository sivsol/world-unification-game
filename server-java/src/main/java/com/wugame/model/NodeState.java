package com.wugame.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.Data;

/**
 * 地图节点状态（对应 JS 中 state.nodes[nodeId]）。
 *
 * 前 13 个字段来自 gameData.js 的 MAP_NODES 静态数据，
 * 后 3 个字段（ownerId/originalOwnerId/besieged/damaged）由 createNewGame 动态生成。
 */
@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class NodeState {

    /** 节点 id */
    private String id;

    /** 初始所属国家 id */
    private String nationId;

    /** 节点名称 */
    private String name;

    /** 是否首都 */
    private Boolean capital = false;

    /** 地形：平原/山地/森林/沼泽等 */
    private String terrain;

    /** 土地规模 */
    private Integer land;

    /** 驻军数量 */
    private Double garrison;

    /** 防御值 */
    private Double defense;

    /** 警戒值 */
    private Double alert;

    /** 开发度 */
    private Double development;

    /** 粮食潜力 */
    private Double foodPotential;

    /** 矿石潜力 */
    private Double orePotential;

    /** 战略价值 */
    private Integer strategicValue;

    /** 地图 x 坐标 */
    private Integer x;

    /** 地图 y 坐标 */
    private Integer y;

    /** 当前占领国家 id（初始等于 nationId） */
    private String ownerId;

    /** 原始归属国家 id */
    private String originalOwnerId;

    /** 是否被围困 */
    private Boolean besieged = false;

    /** 破损度 */
    private Integer damaged = 0;
}
