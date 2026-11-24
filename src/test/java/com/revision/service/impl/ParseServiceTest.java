package com.revision.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.revision.mapper.ChunkMapper;
import com.revision.mapper.CourseMapper;
import com.revision.mapper.DocFileMapper;
import com.revision.pojo.entity.Chunk;
import com.revision.pojo.entity.Course;
import com.revision.pojo.entity.DocFile;
import com.revision.pojo.vo.DocFileVO;
import com.revision.service.FileService;
import com.revision.service.ParseService;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockMultipartFile;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

@SpringBootTest(properties = "app.upload-dir=target/test-parse-uploads")
class ParseServiceTest {

    private static final Path UPLOAD_DIR = Paths.get("target/test-parse-uploads");
    private static final String LONG_TEXT = "Truncation error refers to the error caused by keeping only a limited number of "
            + "significant digits before rounding in numerical computation. ";
    private static final String LONG_TEXT_2 = "Round-off error comes from the finite precision used to store real numbers "
            + "inside a computer during floating point arithmetic operations. ";

    @Autowired
    private ParseService parseService;

    @Autowired
    private FileService fileService;

    @Autowired
    private CourseMapper courseMapper;

    @Autowired
    private DocFileMapper docFileMapper;

    @Autowired
    private ChunkMapper chunkMapper;

    private final List<Long> courseIds = new ArrayList<>();
    private final List<Long> fileIds = new ArrayList<>();

    private Long createCourse(String name) {
        Course course = new Course();
        course.setName(name);
        courseMapper.insert(course);
        courseIds.add(course.getId());
        return course.getId();
    }

    private DocFile insertFile(Long courseId, String ext) {
        String storedName = UUID.randomUUID() + "." + ext;
        DocFile file = new DocFile();
        file.setCourseId(courseId);
        file.setOriginalName("source." + ext);
        file.setStoredName(storedName);
        file.setFileType(ext);
        file.setFileSize(0L);
        file.setStatus("PENDING");
        file.setProgress(0);
        file.setStage("等待解析");
        docFileMapper.insert(file);
        fileIds.add(file.getId());
        return file;
    }

    private void writePdf(Path file, List<String> pageTexts) throws IOException {
        Files.write(file, pdfBytes(pageTexts));
    }

    private byte[] pdfBytes(List<String> pageTexts) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (PDDocument doc = new PDDocument()) {
            for (String text : pageTexts) {
                PDPage page = new PDPage();
                doc.addPage(page);
                if (text != null && !text.isEmpty()) {
                    try (PDPageContentStream cs = new PDPageContentStream(doc, page)) {
                        cs.beginText();
                        cs.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA), 10);
                        cs.newLineAtOffset(40, 700);
                        cs.showText(text);
                        cs.endText();
                    }
                }
            }
            doc.save(out);
        }
        return out.toByteArray();
    }

    private DocFile awaitTerminal(Long fileId) throws InterruptedException {
        long deadline = System.currentTimeMillis() + 20000;
        DocFile file = null;
        while (System.currentTimeMillis() < deadline) {
            file = docFileMapper.selectById(fileId);
            if (file != null && ("SUCCESS".equals(file.getStatus()) || "FAILED".equals(file.getStatus()))) {
                return file;
            }
            Thread.sleep(100);
        }
        return file;
    }

    @AfterEach
    void cleanup() throws IOException {
        for (Long fileId : fileIds) {
            chunkMapper.delete(new QueryWrapper<Chunk>().eq("file_id", fileId));
            docFileMapper.deleteById(fileId);
        }
        for (Long courseId : courseIds) {
            courseMapper.deleteById(courseId);
        }
        fileIds.clear();
        courseIds.clear();
        if (Files.exists(UPLOAD_DIR)) {
            try (Stream<Path> walk = Files.walk(UPLOAD_DIR)) {
                walk.sorted(Comparator.reverseOrder()).forEach(p -> {
                    try {
                        Files.deleteIfExists(p);
                    } catch (IOException ignored) {
                    }
                });
            }
        }
    }

    @Test
    void parse_success_populatesCountsAndChunks() throws Exception {
        Long courseId = createCourse("解析成功");
        DocFile file = insertFile(courseId, "pdf");
        Path dir = UPLOAD_DIR.resolve(String.valueOf(courseId));
        Files.createDirectories(dir);
        writePdf(dir.resolve(file.getStoredName()), Arrays.asList(LONG_TEXT, null, LONG_TEXT_2));

        parseService.parse(file.getId());
        DocFile done = awaitTerminal(file.getId());

        assertThat(done).isNotNull();
        assertThat(done.getStatus()).isEqualTo("SUCCESS");
        assertThat(done.getProgress()).isEqualTo(100);
        assertThat(done.getPageCount()).isEqualTo(3);
        assertThat(done.getEmptyPages()).isEqualTo(1);
        assertThat(done.getChunkCount()).isGreaterThanOrEqualTo(1);

        List<Chunk> chunks = chunkMapper.selectList(
                new QueryWrapper<Chunk>().eq("file_id", file.getId()).orderByAsc("seq"));
        assertThat(chunks).hasSize(done.getChunkCount());
        for (int i = 0; i < chunks.size(); i++) {
            Chunk chunk = chunks.get(i);
            assertThat(chunk.getSeq()).isEqualTo(i);
            assertThat(chunk.getCourseId()).isEqualTo(courseId);
            assertThat(chunk.getFileId()).isEqualTo(file.getId());
            assertThat(chunk.getDim()).isEqualTo(512);
            assertThat(chunk.getEmbedding()).hasSize(2048);
            assertThat(chunk.getContent()).isNotBlank();
            assertThat(chunk.getCharCount()).isEqualTo(chunk.getContent().length());
            assertThat(chunk.getPageNo()).isGreaterThanOrEqualTo(1);
            assertThat(norm(chunk.getEmbedding())).isCloseTo(1.0, within(1e-3));
        }
    }

    @Test
    void parse_missingFile_marksFailed() throws Exception {
        Long courseId = createCourse("解析失败");
        DocFile file = insertFile(courseId, "pdf");

        parseService.parse(file.getId());
        DocFile done = awaitTerminal(file.getId());

        assertThat(done).isNotNull();
        assertThat(done.getStatus()).isEqualTo("FAILED");
        assertThat(done.getErrorMsg()).isNotBlank();
        assertThat(done.getProgress()).isLessThanOrEqualTo(30);
    }

    @Test
    void upload_triggersAsyncParseToSuccess() throws Exception {
        Long courseId = createCourse("上传触发解析");
        byte[] pdf = pdfBytes(List.of(LONG_TEXT, LONG_TEXT_2));
        MockMultipartFile multipart = new MockMultipartFile("file", "auto.pdf", "application/pdf", pdf);

        DocFileVO uploaded = fileService.upload(courseId, multipart);
        fileIds.add(uploaded.getId());

        DocFile done = awaitTerminal(uploaded.getId());

        assertThat(done).isNotNull();
        assertThat(done.getStatus()).isEqualTo("SUCCESS");
        assertThat(done.getChunkCount()).isGreaterThanOrEqualTo(1);
        assertThat(done.getPageCount()).isEqualTo(2);
    }

    private double norm(byte[] embedding) {
        ByteBuffer buffer = ByteBuffer.wrap(embedding);
        double sum = 0;
        while (buffer.hasRemaining()) {
            float v = buffer.getFloat();
            sum += (double) v * v;
        }
        return Math.sqrt(sum);
    }

}
