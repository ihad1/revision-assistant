package com.revision.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.revision.common.BizException;
import com.revision.common.ErrorCode;
import com.revision.config.AppProperties;
import com.revision.mapper.ChunkMapper;
import com.revision.mapper.CourseMapper;
import com.revision.mapper.DocFileMapper;
import com.revision.pojo.entity.Chunk;
import com.revision.pojo.entity.Course;
import com.revision.pojo.entity.DocFile;
import com.revision.service.EmbeddingService;
import com.revision.service.IndexService;
import com.revision.service.RetrievalService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
class RetrievalServiceTest {

    @Autowired
    private RetrievalService retrievalService;

    @Autowired
    private IndexService indexService;

    @Autowired
    private EmbeddingService embeddingService;

    @Autowired
    private CourseMapper courseMapper;

    @Autowired
    private DocFileMapper docFileMapper;

    @Autowired
    private ChunkMapper chunkMapper;

    @Autowired
    private AppProperties appProperties;

    private final List<Long> courseIds = new ArrayList<>();

    private Long createCourse(String name) {
        Course course = new Course();
        course.setName(name);
        courseMapper.insert(course);
        courseIds.add(course.getId());
        return course.getId();
    }

    private Long createSuccessFile(Long courseId, String originalName) {
        DocFile file = new DocFile();
        file.setCourseId(courseId);
        file.setOriginalName(originalName);
        file.setStoredName("stored.pdf");
        file.setFileType("pdf");
        file.setFileSize(1024L);
        file.setStatus("SUCCESS");
        file.setProgress(100);
        file.setStage("完成");
        docFileMapper.insert(file);
        return file.getId();
    }

    private Chunk insertChunk(Long courseId, Long fileId, int pageNo, int seq, String content) {
        float[] vector = embeddingService.embed(content);
        Chunk chunk = new Chunk();
        chunk.setCourseId(courseId);
        chunk.setFileId(fileId);
        chunk.setPageNo(pageNo);
        chunk.setSeq(seq);
        chunk.setContent(content);
        chunk.setCharCount(content.length());
        chunk.setEmbedding(toBytes(vector));
        chunk.setDim(vector.length);
        chunkMapper.insert(chunk);
        return chunk;
    }

    private byte[] toBytes(float[] vector) {
        ByteBuffer buffer = ByteBuffer.allocate(vector.length * 4);
        for (float v : vector) {
            buffer.putFloat(v);
        }
        return buffer.array();
    }

    @AfterEach
    void cleanup() {
        for (Long courseId : courseIds) {
            chunkMapper.delete(new QueryWrapper<Chunk>().eq("course_id", courseId));
            docFileMapper.delete(new QueryWrapper<DocFile>().eq("course_id", courseId));
            courseMapper.deleteById(courseId);
            indexService.evict(courseId);
        }
        courseIds.clear();
    }

    @Test
    void retrieve_returnsMostRelevantChunkWithCitation() {
        Long courseId = createCourse("检索命中");
        Long fileId = createSuccessFile(courseId, "第三章.pdf");
        insertChunk(courseId, fileId, 1, 0,
                "截断误差是指舍入之前先截断有效数字所产生的误差，属于舍入误差的一种。");
        insertChunk(courseId, fileId, 2, 1,
                "矩阵的秩是其线性无关行向量的最大个数，用于判断线性方程组解的情况。");

        RetrievalService.RetrievalResult result =
                retrievalService.retrieve(courseId, "截断误差是指舍入之前先截断有效数字");

        assertThat(result.isEmpty()).isFalse();
        assertThat(result.bestScore()).isGreaterThan(appProperties.getRetrieval().getThreshold());
        RetrievalService.RetrievedChunk top = result.chunks().get(0);
        assertThat(top.fileId()).isEqualTo(fileId);
        assertThat(top.fileName()).isEqualTo("第三章.pdf");
        assertThat(top.fileType()).isEqualTo("pdf");
        assertThat(top.pageNo()).isEqualTo(1);
        assertThat(top.content()).contains("截断误差");
        assertThat(top.score()).isEqualTo(result.bestScore());
    }

    @Test
    void retrieve_unrelatedQuestion_returnsEmptyBelowThreshold() {
        Long courseId = createCourse("检索无关");
        Long fileId = createSuccessFile(courseId, "微观经济学.pdf");
        insertChunk(courseId, fileId, 1, 0,
                "截断误差是指舍入之前先截断有效数字所产生的误差，属于舍入误差的一种。");

        RetrievalService.RetrievalResult result =
                retrievalService.retrieve(courseId, "宫保鸡丁的做法和食材准备");

        assertThat(result.isEmpty()).isTrue();
        assertThat(result.bestScore()).isLessThan(appProperties.getRetrieval().getThreshold());
    }

    @Test
    void retrieve_noSuccessFile_throws3003() {
        Long courseId = createCourse("无可用课件");
        DocFile file = new DocFile();
        file.setCourseId(courseId);
        file.setOriginalName("pending.pdf");
        file.setStoredName("pending.pdf");
        file.setFileType("pdf");
        file.setFileSize(10L);
        file.setStatus("PENDING");
        file.setProgress(0);
        docFileMapper.insert(file);

        assertThatThrownBy(() -> retrievalService.retrieve(courseId, "任意问题"))
                .isInstanceOf(BizException.class)
                .satisfies(e -> assertThat(((BizException) e).getCode())
                        .isEqualTo(ErrorCode.NO_AVAILABLE_FILE.getCode()));
    }

    @Test
    void retrieve_limitsResultsToTopK() {
        Long courseId = createCourse("检索topK");
        Long fileId = createSuccessFile(courseId, "误差分析.pdf");
        for (int i = 0; i < 7; i++) {
            insertChunk(courseId, fileId, i + 1, i,
                    "误差分析第" + i + "节：讨论截断误差、舍入误差以及数值稳定性的相关内容。");
        }

        RetrievalService.RetrievalResult result = retrievalService.retrieve(courseId, "误差分析");

        assertThat(result.chunks()).hasSize(appProperties.getRetrieval().getTopK());
    }

    @Test
    void indexCache_isEvictedAndReloaded() {
        Long courseId = createCourse("索引缓存");
        Long fileId = createSuccessFile(courseId, "缓存.pdf");
        insertChunk(courseId, fileId, 1, 0, "第一条用于建立索引的课件文本内容。");

        assertThat(indexService.getIndex(courseId).size()).isEqualTo(1);

        insertChunk(courseId, fileId, 2, 1, "第二条在索引缓存建立之后写入的课件文本内容。");
        assertThat(indexService.getIndex(courseId).size()).isEqualTo(1);

        indexService.evict(courseId);
        assertThat(indexService.getIndex(courseId).size()).isEqualTo(2);
    }

}
