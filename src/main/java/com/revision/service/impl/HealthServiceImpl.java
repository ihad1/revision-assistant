package com.revision.service.impl;

import com.revision.mapper.HealthMapper;
import com.revision.pojo.vo.HealthVO;
import com.revision.service.EmbeddingService;
import com.revision.service.HealthService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Slf4j
@Service
public class HealthServiceImpl implements HealthService {

    private final HealthMapper healthMapper;
    private final EmbeddingService embeddingService;

    public HealthServiceImpl(HealthMapper healthMapper, EmbeddingService embeddingService) {
        this.healthMapper = healthMapper;
        this.embeddingService = embeddingService;
    }

    @Override
    public HealthVO health() {
        log.info("healthCheck");
        HealthVO vo = new HealthVO();
        try {
            vo.setTables(healthMapper.countTables());
            vo.setDb("ok");
        } catch (Exception e) {
            // 数据库不可用时健康检查只标记状态，不影响接口返回
            vo.setTables(0);
            vo.setDb("fail");
        }
        vo.setModel(embeddingService.isAvailable() ? "ok" : "fail");
        return vo;
    }

}
