package com.revision.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.revision.pojo.entity.QaMessage;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface QaMessageMapper extends BaseMapper<QaMessage> {

    @Delete("DELETE FROM qa_message WHERE session_id = #{sessionId}")
    int deleteBySession(@Param("sessionId") Long sessionId);

    @Delete("DELETE m FROM qa_message m JOIN qa_session s ON s.id = m.session_id "
            + "WHERE s.course_id = #{courseId}")
    int deleteByCourse(@Param("courseId") Long courseId);

}
