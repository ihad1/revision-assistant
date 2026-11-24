package com.revision.service.impl;

import com.revision.mapper.HealthMapper;
import com.revision.pojo.vo.HealthVO;
import com.revision.service.HealthService;
import org.springframework.stereotype.Service;

@Service
public class HealthServiceImpl implements HealthService {

    private final HealthMapper healthMapper;

    public HealthServiceImpl(HealthMapper healthMapper) {
        this.healthMapper = healthMapper;
    }

    @Override
    public HealthVO health() {
        HealthVO vo = new HealthVO();
        try {
            vo.setTables(healthMapper.countTables());
            vo.setDb("ok");
        } catch (Exception e) {
            // 数据库不可用时健康检查只标记状态，不影响接口返回
            vo.setTables(0);
            vo.setDb("fail");
        }
        vo.setModel("not_ready");
        return vo;
    }

}
