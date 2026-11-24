package com.revision.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.revision.pojo.entity.QaSession;
import com.revision.pojo.vo.QaSessionVO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

@Mapper
public interface QaSessionMapper extends BaseMapper<QaSession> {

    List<QaSessionVO> selectVOByCourse(@Param("courseId") Long courseId);

}
