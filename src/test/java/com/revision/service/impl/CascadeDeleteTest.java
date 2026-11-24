package com.revision.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.revision.mapper.ChunkMapper;
import com.revision.mapper.CourseMapper;
import com.revision.mapper.DocFileMapper;
import com.revision.mapper.QaMessageMapper;
import com.revision.mapper.QaSessionMapper;
import com.revision.pojo.entity.Chunk;
import com.revision.pojo.entity.Course;
import com.revision.pojo.entity.DocFile;
import com.revision.pojo.entity.QaMessage;
import com.revision.pojo.entity.QaSession;
import com.revision.service.CourseService;
import com.revision.service.FileService;
import com.revision.service.IndexService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

@SpringBootTest(properties = {
        "app.upload-dir=target/test-cascade-uploads",
        "app.model-dir=target/no-model"
})
class CascadeDeleteTest {

    private static final Path UPLOAD_DIR = Paths.get("target/test-cascade-uploads");

    @Autowired
    private CourseService courseService;

    @Autowired
    private FileService fileService;

    @Autowired
    private IndexService indexService;

    @Autowired
    private CourseMapper courseMapper;

    @Autowired
    private DocFileMapper docFileMapper;

    @Autowired
    private ChunkMapper chunkMapper;

    @Autowired
    private QaSessionMapper qaSessionMapper;

    @Autowired
    private QaMessageMapper qaMessageMapper;

    private final List<Long> courseIds = new ArrayList<>();

    @AfterEach
    void cleanup() throws IOException {
        for (Long courseId : courseIds) {
            for (QaSession session : qaSessionMapper.selectList(
                    new QueryWrapper<QaSession>().eq("course_id", courseId))) {
                qaMessageMapper.delete(new QueryWrapper<QaMessage>()
                        .eq("session_id", session.getId()));
            }
            qaSessionMapper.delete(new QueryWrapper<QaSession>().eq("course_id", courseId));
            chunkMapper.delete(new QueryWrapper<Chunk>().eq("course_id", courseId));
            docFileMapper.delete(new QueryWrapper<DocFile>().eq("course_id", courseId));
            courseMapper.deleteById(courseId);
            indexService.evict(courseId);
        }
        courseIds.clear();
        deleteRecursively(UPLOAD_DIR);
    }

    private Long createCourse(String name) {
        Course course = new Course();
        course.setName(name);
        courseMapper.insert(course);
        courseIds.add(course.getId());
        return course.getId();
    }

    private DocFile insertFile(Long courseId) {
        DocFile file = new DocFile();
        file.setCourseId(courseId);
        file.setOriginalName("cascade.pdf");
        file.setStoredName(UUID.randomUUID() + ".pdf");
        file.setFileType("pdf");
        file.setFileSize(100L);
        file.setStatus("SUCCESS");
        file.setProgress(100);
        file.setStage("完成");
        docFileMapper.insert(file);
        return file;
    }

    private void insertChunk(Long courseId, Long fileId, int seq) {
        Chunk chunk = new Chunk();
        chunk.setCourseId(courseId);
        chunk.setFileId(fileId);
        chunk.setPageNo(seq + 1);
        chunk.setSeq(seq);
        chunk.setContent("级联删除测试用的课件文本内容第 " + seq + " 段。");
        chunk.setCharCount(chunk.getContent().length());
        chunk.setEmbedding(new byte[512 * 4]);
        chunk.setDim(512);
        chunkMapper.insert(chunk);
    }

    private QaSession insertSession(Long courseId) {
        QaSession session = new QaSession();
        session.setCourseId(courseId);
        session.setTitle("级联删除会话");
        qaSessionMapper.insert(session);
        return session;
    }

    private void insertMessage(Long sessionId, String role, String content) {
        QaMessage message = new QaMessage();
        message.setSessionId(sessionId);
        message.setRole(role);
        message.setContent(content);
        qaMessageMapper.insert(message);
    }

    private long countChunksByFile(Long fileId) {
        return chunkMapper.selectCount(new QueryWrapper<Chunk>().eq("file_id", fileId));
    }

    private long countMessagesBySession(Long sessionId) {
        return qaMessageMapper.selectCount(new QueryWrapper<QaMessage>()
                .eq("session_id", sessionId));
    }

    private void deleteRecursively(Path root) throws IOException {
        if (!Files.exists(root)) {
            return;
        }
        try (Stream<Path> walk = Files.walk(root)) {
            walk.sorted(Comparator.reverseOrder()).forEach(path -> {
                try {
                    Files.deleteIfExists(path);
                } catch (IOException ignored) {
                }
            });
        }
    }

    @Test
    void deleteFile_removesChunksDiskFileAndIndex() throws IOException {
        Long courseId = createCourse("删文件级联");
        DocFile file = insertFile(courseId);
        Path courseDir = UPLOAD_DIR.resolve(String.valueOf(courseId));
        Files.createDirectories(courseDir);
        Files.writeString(courseDir.resolve(file.getStoredName()), "pdf-content");
        insertChunk(courseId, file.getId(), 0);
        insertChunk(courseId, file.getId(), 1);
        assertThat(indexService.getIndex(courseId).size()).isEqualTo(2);

        fileService.delete(file.getId());

        assertThat(docFileMapper.selectById(file.getId())).isNull();
        assertThat(countChunksByFile(file.getId())).isZero();
        assertThat(Files.exists(courseDir.resolve(file.getStoredName()))).isFalse();
        assertThat(indexService.getIndex(courseId).size()).isZero();
    }

    @Test
    void deleteCourse_removesFilesChunksSessionsMessagesAndDiskDir() throws IOException {
        Long courseId = createCourse("删课程级联");
        DocFile file = insertFile(courseId);
        Path courseDir = UPLOAD_DIR.resolve(String.valueOf(courseId));
        Files.createDirectories(courseDir);
        Files.writeString(courseDir.resolve(file.getStoredName()), "pdf-content");
        insertChunk(courseId, file.getId(), 0);
        insertChunk(courseId, file.getId(), 1);
        QaSession session = insertSession(courseId);
        insertMessage(session.getId(), "user", "问题");
        insertMessage(session.getId(), "assistant", "回答");
        assertThat(indexService.getIndex(courseId).size()).isEqualTo(2);

        courseService.delete(courseId);

        assertThat(courseMapper.selectById(courseId)).isNull();
        assertThat(docFileMapper.selectById(file.getId())).isNull();
        assertThat(countChunksByFile(file.getId())).isZero();
        assertThat(qaSessionMapper.selectById(session.getId())).isNull();
        assertThat(countMessagesBySession(session.getId())).isZero();
        assertThat(Files.exists(courseDir)).isFalse();
        assertThat(indexService.getIndex(courseId).size()).isZero();
    }

    @Test
    void deleteCourse_missingUploadDir_doesNotThrow() {
        Long courseId = createCourse("无磁盘目录");

        assertThatCode(() -> courseService.delete(courseId)).doesNotThrowAnyException();
        assertThat(courseMapper.selectById(courseId)).isNull();
    }

}
