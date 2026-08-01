package com.wugame.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.Data;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 单个国家状态（对应 JS 中 state.nations[nationId]）。
 *
 * 字段与 shared/gameData.js 中 NATIONS 的 starting 结构 + gameEngine.js createNewGame
 * 中组装的结构保持一致。数值字段使用 int/double 与 JS 数字语义对齐。
 */
@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class NationState {

    /** 国家 id */
    private String id;

    /** 是否存活 */
    private Boolean alive = true;

    /** 是否为玩家 */
    private Boolean isPlayer = false;

    /** 交战国家列表 */
    private List<String> atWarWith = new ArrayList<>();

    /** 同盟国家列表 */
    private List<String> allies = new ArrayList<>();

    /** 外交关系，key 为国家 id，值为关系数值 */
    private Map<String, Integer> relations = new LinkedHashMap<>();

    /** 战略路线 */
    private String route;

    /** 税收政策 */
    private String taxPolicy = "standard";

    /** 建筑等级，key 为建筑 id，值为等级 */
    private Map<String, Integer> buildings = new LinkedHashMap<>();

    /** 建筑工人分配，key 为建筑 id，值为工人数 */
    private Map<String, Integer> buildingWorkers = new LinkedHashMap<>();

    /** 已研发科技列表 */
    private List<String> technologies = new ArrayList<>();

    /** 建造队列 */
    private List<Map<String, Object>> constructionQueue = new ArrayList<>();

    /** 当前研究项目 */
    private Map<String, Object> currentResearch;

    /** 行动冷却，key 为行动 id，值为剩余冷却天数 */
    private Map<String, Integer> actionCooldowns = new LinkedHashMap<>();

    /** 赐福剩余天数 */
    private Integer blessingDays = 0;

    /** 贸易对象 */
    private List<String> tradeFocus = new ArrayList<>();

    /** 禁运对象 */
    private List<String> embargoes = new ArrayList<>();

    /** 上次事件日 */
    private Integer lastEventDay = 0;

    /** 事件冷却天数 */
    private Integer eventCooldown = 7;

    // ---- 资源与经济（来自 NATIONS.starting） ----

    private Double population;
    private Double food;
    private Double gold;
    private Double wood;
    private Double stone;
    private Double ore;
    private Double magicCrystal;
    private Double beastResource;
    private Double runeAlloy;
    private Double weapons;
    private Double armor;
    private Double faith;
    private Double knowledge;
    private Double army;
    private Double stability;
    private Double happiness;
    private Double diplomacy;
    private Double morale;
    private Double warFatigue;

    /** 成长倍率（由难度与是否玩家决定） */
    private Double growthFactor;
}
