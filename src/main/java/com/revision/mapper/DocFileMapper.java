package com.revision.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.revision.pojo.entity.DocFile;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.List;

@Mapper
public interface DocFileMapper extends BaseMapper<DocFile> {

    @Select("SELECT * FROM doc_file WHERE course_id = #{courseId} ORDER BY created_at DESC, id DESC")
    List<DocFile> selectByCourse(@Param("courseId") Long courseId);

    @Select("SELECT COUNT(*) FROM doc_file WHERE course_id = #{courseId}")
    int countByCourse(@Param("courseId") Long courseId);

    @Select("SELECT COALESCE(SUM(file_size), 0) FROM doc_file WHERE course_id = #{courseId}")
    long sumSizeByCourse(@Param("courseId") Long courseId);

    @Update("UPDATE doc_file SET status = #{status}, progress = #{progress}, stage = #{stage} WHERE id = #{id}")
    int updateProgress(@Param("id") Long id,
                       @Param("status") String status,
                       @Param("progress") int progress,
                       @Param("stage") String stage);

    @Update("UPDATE doc_file SET page_count = #{pageCount}, empty_pages = #{emptyPages}, progress = #{progress} WHERE id = #{id}")
    int updatePageInfo(@Param("id") Long id,
                       @Param("pageCount") int pageCount,
                       @Param("emptyPages") int emptyPages,
                       @Param("progress") int progress);

    @Update("UPDATE doc_file SET chunk_count = #{chunkCount}, progress = #{progress} WHERE id = #{id}")
    int updateChunkCount(@Param("id") Long id,
                         @Param("chunkCount") int chunkCount,
                         @Param("progress") int progress);

    @Update("UPDATE doc_file SET status = 'FAILED', error_msg = #{errorMsg} WHERE id = #{id}")
    int markFailed(@Param("id") Long id, @Param("errorMsg") String errorMsg);

    @Delete("DELETE FROM doc_file WHERE course_id = #{courseId}")
    int deleteByCourse(@Param("courseId") Long courseId);

}
