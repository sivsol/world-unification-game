package com.wugame.entity;

import com.wugame.model.GameState;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Data;
import org.hibernate.annotations.ColumnTransformer;

import java.time.Instant;
import java.util.UUID;

/**
 * 游戏存档实体，映射 game_saves 表。
 * state 为 JSONB，整局状态序列化存储（与 Node 版契约一致）。
 */
@Entity
@Table(name = "game_saves")
@Data
public class GameSave {

    @Id
    @Column(name = "id")
    private UUID id;

    @Column(name = "name")
    private String name;

    @Column(name = "player_nation_id")
    private String playerNationId;

    @Column(name = "difficulty_id")
    private String difficultyId;

    /**
     * 整局游戏状态，存 JSON 字符串。
     * stateJson 已由 GameService 用 ObjectMapper 序列化为合法 JSON，
     * 通过 {@code ?::jsonb} 转换写入 jsonb 列，避免 Hibernate 二次编码。
     */
    @ColumnTransformer(write = "?::jsonb")
    @Column(name = "state", columnDefinition = "jsonb")
    private String stateJson;

    @Column(name = "created_at")
    private Instant createdAt;

    @Column(name = "updated_at")
    private Instant updatedAt;

    /** state 的 Java 对象视图（由 stateJson 转换），不入库 */
    public transient GameState state;
}
