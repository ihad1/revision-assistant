package com.revision.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.revision.pojo.entity.DocFile;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

@Mapper
public interface DocFileMapper extends BaseMapper<DocFile> {

    @Select("SELECT * FROM doc_file WHERE course_id = #{courseId} ORDER BY created_at DESC, id DESC")
    List<DocFile> selectByCourse(@Param("courseId") Long courseId);

    @Select("SELECT COUNT(*) FROM doc_file WHERE course_id = #{courseId}")
    int countByCourse(@Param("courseId") Long courseId);

    @Select("SELECT COALESCE(SUM(file_size), 0) FROM doc_file WHERE course_id = #{courseId}")
    long sumSizeByCourse(@Param("courseId") Long courseId);

}
