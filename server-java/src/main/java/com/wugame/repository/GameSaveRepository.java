package com.wugame.repository;

import com.wugame.entity.GameSave;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

/**
 * 游戏存档数据访问层。
 */
public interface GameSaveRepository extends JpaRepository<GameSave, UUID> {

    /** 按更新时间倒序列出存档 */
    List<GameSave> findAllByOrderByUpdatedAtDesc();
}
