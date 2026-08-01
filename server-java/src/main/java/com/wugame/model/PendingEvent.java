package com.wugame.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.Data;

import java.util.ArrayList;
import java.util.List;

/**
 * 待处理事件（对应 JS 中 state.pendingEvent 与 eventHistory 元素）。
 * 玩家遇到事件后需从 options 中选择一个选项，由 resolvePendingEventChoice 结算。
 */
@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class PendingEvent {

    /** 事件实例 id */
    private String id;

    /** 事件模板 id */
    private String eventId;

    /** 事件效果描述 */
    private String effect;

    /** 标题 */
    private String title;

    /** 类型（event/major/ai 等） */
    private String type;

    /** 是否重大事件 */
    private Boolean major = false;

    /** 发生日 */
    private Integer day;

    /** 关联节点 id */
    private String nodeId;

    /** 关联国家 id */
    private String nationId;

    /** 事件描述 */
    private String description;

    /** 可选选项 */
    private List<EventOption> options = new ArrayList<>();

    /**
     * 事件选项。
     */
    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class EventOption {
        /** 选项 id */
        private String id;

        /** 选项标签 */
        private String label;

        /** 选项描述 */
        private String description;
    }
}
