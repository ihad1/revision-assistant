package com.revision.controller;

import com.revision.common.Result;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.Map;

@RestController
@RequestMapping("/api")
public class HealthController {

    private final JdbcTemplate jdbcTemplate;

    public HealthController(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @GetMapping("/health")
    public Result<Map<String, Object>> health() {
        Map<String, Object> data = new LinkedHashMap<>();
        boolean dbUp = false;
        int tables = 0;
        try {
            Integer count = jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM information_schema.tables WHERE table_schema = DATABASE()",
                    Integer.class);
            tables = count == null ? 0 : count;
            dbUp = true;
        } catch (Exception e) {
            // 数据库不可用时只标记 db=fail，不影响接口返回
        }
        data.put("db", dbUp ? "ok" : "fail");
        data.put("tables", tables);
        data.put("model", "not_ready");
        return Result.ok(data);
    }

}
