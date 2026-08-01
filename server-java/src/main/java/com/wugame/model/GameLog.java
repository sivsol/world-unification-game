package com.wugame.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.Data;

/**
 * 游戏日志（对应 JS 中 state.logs 元素）。
 */
@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class GameLog {

    /** 日志 id */
    private String id;

    /** 游戏日 */
    private Integer day;

    /** 类型：system/event/battle 等 */
    private String type;

    /** 标题 */
    private String title;

    /** 正文 */
    private String text;

    /** 是否重大 */
    private Boolean major = false;

    /** AI 文案提供方标记 */
    private String aiTextProvider;

    /** AI 文案失败原因 */
    private String aiTextReason;
}
