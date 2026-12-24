package com.slotflow.api.controller;

import com.slotflow.common.api.Result;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.connection.RedisConnection;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.Map;

@Slf4j
@RestController
@RequiredArgsConstructor
public class HealthController {

    private final JdbcTemplate jdbcTemplate;
    private final StringRedisTemplate stringRedisTemplate;

    @GetMapping("/health")
    public Result<Map<String, Object>> health() {
        Map<String, Object> status = new LinkedHashMap<>();
        status.put("service", "app-api");
        status.put("mysql", checkMysql());
        status.put("redis", checkRedis());
        boolean allUp = "UP".equals(status.get("mysql")) && "UP".equals(status.get("redis"));
        status.put("status", allUp ? "UP" : "DEGRADED");
        return Result.ok(status);
    }

    private String checkMysql() {
        try {
            Integer result = jdbcTemplate.queryForObject("SELECT 1", Integer.class);
            return (result != null && result == 1) ? "UP" : "DOWN";
        } catch (Exception ex) {
            log.warn("MySQL health check failed: {}", ex.getMessage());
            return "DOWN";
        }
    }

    private String checkRedis() {
        try {
            String pong = stringRedisTemplate.execute((RedisConnection conn) -> conn.ping());
            return "PONG".equalsIgnoreCase(pong) ? "UP" : "DOWN";
        } catch (Exception ex) {
            log.warn("Redis health check failed: {}", ex.getMessage());
            return "DOWN";
        }
    }
}
