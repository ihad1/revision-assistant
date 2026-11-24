package com.revision.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.revision.pojo.entity.Chunk;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;
import java.util.Map;

@Mapper
public interface ChunkMapper extends BaseMapper<Chunk> {

    int batchInsert(@Param("list") List<Chunk> list);

    List<Map<String, Object>> selectVectorsByCourse(@Param("courseId") Long courseId);

    List<Map<String, Object>> selectDetailByIds(@Param("ids") List<Long> ids);

    @Delete("DELETE FROM chunk WHERE course_id = #{courseId}")
    int deleteByCourse(@Param("courseId") Long courseId);

    @Delete("DELETE FROM chunk WHERE file_id = #{fileId}")
    int deleteByFile(@Param("fileId") Long fileId);

}
