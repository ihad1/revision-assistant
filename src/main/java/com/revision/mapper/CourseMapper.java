package com.revision.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.revision.pojo.entity.Course;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

@Mapper
public interface CourseMapper extends BaseMapper<Course> {

    @Select("SELECT * FROM course ORDER BY created_at DESC")
    List<Course> selectAllOrderByCreated();

    @Select("SELECT COUNT(*) FROM doc_file WHERE course_id = #{courseId}")
    int countFiles(@Param("courseId") Long courseId);

    @Select("SELECT COUNT(*) FROM doc_file WHERE course_id = #{courseId} AND status = 'SUCCESS'")
    int countSuccessFiles(@Param("courseId") Long courseId);

    @Select("SELECT COUNT(*) FROM chunk WHERE course_id = #{courseId}")
    int countChunks(@Param("courseId") Long courseId);

    @Select("SELECT COUNT(*) FROM qa_session WHERE course_id = #{courseId}")
    int countSessions(@Param("courseId") Long courseId);

}
