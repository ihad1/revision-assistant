package com.revision.controller;

import com.revision.common.Result;
import com.revision.pojo.vo.HealthVO;
import com.revision.service.HealthService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
public class HealthController {

    private final HealthService healthService;

    public HealthController(HealthService healthService) {
        this.healthService = healthService;
    }

    @GetMapping("/health")
    public Result<HealthVO> health() {
        return Result.ok(healthService.health());
    }

}
