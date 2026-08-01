package com.wugame;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * 世界统一模拟器 Java 后端入口。
 * 提供与 Node.js 版相同契约的 REST 接口，前端 Vue3 无需改动。
 */
@SpringBootApplication
public class WorldUnificationApplication {

    public static void main(String[] args) {
        SpringApplication.run(WorldUnificationApplication.class, args);
    }
}
