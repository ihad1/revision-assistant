package com.revision.controller;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Comparator;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasItem;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "app.upload-dir=target/test-uploads-main",
        "app.model-dir=target/no-model"
})
@AutoConfigureMockMvc
@Transactional
class FileControllerTest {

    private static final Path UPLOAD_DIR = Paths.get("target/test-uploads-main");

    @Autowired
    private MockMvc mockMvc;

    private long createCourse(String name) throws Exception {
        String response = mockMvc.perform(post("/api/courses")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"" + name + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn().getResponse().getContentAsString();
        return new com.fasterxml.jackson.databind.ObjectMapper()
                .readTree(response).path("data").path("id").asLong();
    }

    private byte[] pdfBytes(String text) {
        byte[] body = text.getBytes();
        byte[] out = new byte[4 + body.length];
        out[0] = 0x25;
        out[1] = 0x50;
        out[2] = 0x44;
        out[3] = 0x46;
        System.arraycopy(body, 0, out, 4, body.length);
        return out;
    }

    private byte[] pptxBytes(String text) {
        byte[] body = text.getBytes();
        byte[] out = new byte[4 + body.length];
        out[0] = 0x50;
        out[1] = 0x4B;
        out[2] = 0x03;
        out[3] = 0x04;
        System.arraycopy(body, 0, out, 4, body.length);
        return out;
    }

    private long upload(long courseId, String fileName, String contentType, byte[] content) throws Exception {
        String response = mockMvc.perform(multipart("/api/courses/" + courseId + "/files")
                        .file(new MockMultipartFile("file", fileName, contentType, content)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.id").isNumber())
                .andReturn().getResponse().getContentAsString();
        return new com.fasterxml.jackson.databind.ObjectMapper()
                .readTree(response).path("data").path("id").asLong();
    }

    @AfterEach
    void cleanUploadDir() throws IOException {
        if (!Files.exists(UPLOAD_DIR)) {
            return;
        }
        try (Stream<Path> walk = Files.walk(UPLOAD_DIR)) {
            walk.sorted(Comparator.reverseOrder()).forEach(p -> {
                try {
                    Files.deleteIfExists(p);
                } catch (IOException ignored) {
                }
            });
        }
    }

    @Test
    void upload_pdf_success_pendingAndStored() throws Exception {
        long courseId = createCourse("离散数学");
        byte[] content = pdfBytes("hello");
        String response = mockMvc.perform(multipart("/api/courses/" + courseId + "/files")
                        .file(new MockMultipartFile("file", "chapter1.pdf", "application/pdf", content)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.id").isNumber())
                .andExpect(jsonPath("$.data.courseId").value((int) courseId))
                .andExpect(jsonPath("$.data.fileName").value("chapter1.pdf"))
                .andExpect(jsonPath("$.data.fileType").value("pdf"))
                .andExpect(jsonPath("$.data.fileSize").value(content.length))
                .andExpect(jsonPath("$.data.status").value("PENDING"))
                .andExpect(jsonPath("$.data.progress").value(0))
                .andExpect(jsonPath("$.data.stage").value("等待解析"))
                .andExpect(jsonPath("$.data.pageCount").value(0))
                .andExpect(jsonPath("$.data.chunkCount").value(0))
                .andExpect(jsonPath("$.data.createdAt").exists())
                .andReturn().getResponse().getContentAsString();
        assertThat(response).contains("chapter1.pdf");

        Path courseDir = UPLOAD_DIR.resolve(String.valueOf(courseId));
        assertThat(Files.exists(courseDir)).isTrue();
        try (Stream<Path> files = Files.list(courseDir)) {
            assertThat(files.count()).isEqualTo(1);
        }
    }

    @Test
    void upload_pptx_success() throws Exception {
        long courseId = createCourse("数据结构");
        mockMvc.perform(multipart("/api/courses/" + courseId + "/files")
                        .file(new MockMultipartFile("file", "slides.pptx",
                                "application/vnd.openxmlformats-officedocument.presentationml.presentation",
                                pptxBytes("slides"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.fileType").value("pptx"));
    }

    @Test
    void upload_unsupportedExtension_returns1002() throws Exception {
        long courseId = createCourse("英语");
        mockMvc.perform(multipart("/api/courses/" + courseId + "/files")
                        .file(new MockMultipartFile("file", "notes.docx",
                                "application/msword", pdfBytes("x"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(1002));
    }

    @Test
    void upload_magicMismatch_returns1002() throws Exception {
        long courseId = createCourse("物理");
        mockMvc.perform(multipart("/api/courses/" + courseId + "/files")
                        .file(new MockMultipartFile("file", "fake.pdf",
                                "application/pdf", "not a pdf".getBytes())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(1002));
    }

    @Test
    void upload_empty_returns1001() throws Exception {
        long courseId = createCourse("化学");
        mockMvc.perform(multipart("/api/courses/" + courseId + "/files")
                        .file(new MockMultipartFile("file", "empty.pdf", "application/pdf", new byte[0])))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(1001));
    }

    @Test
    void upload_courseNotFound_returns2001() throws Exception {
        mockMvc.perform(multipart("/api/courses/99999999/files")
                        .file(new MockMultipartFile("file", "a.pdf", "application/pdf", pdfBytes("x"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(2001));
    }

    @Test
    void upload_missingPart_returns1001() throws Exception {
        long courseId = createCourse("毛概");
        mockMvc.perform(multipart("/api/courses/" + courseId + "/files"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(1001));
    }

    @Test
    void list_containsUploadedFile() throws Exception {
        long courseId = createCourse("线代");
        long fileId = upload(courseId, "a.pdf", "application/pdf", pdfBytes("a"));
        mockMvc.perform(get("/api/courses/" + courseId + "/files"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data[*].id", hasItem((int) fileId)));
    }

    @Test
    void list_courseNotFound_returns2001() throws Exception {
        mockMvc.perform(get("/api/courses/99999999/files"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(2001));
    }

    @Test
    void status_success() throws Exception {
        long courseId = createCourse("概率论");
        long fileId = upload(courseId, "a.pdf", "application/pdf", pdfBytes("a"));
        mockMvc.perform(get("/api/files/" + fileId + "/status"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.id").value((int) fileId))
                .andExpect(jsonPath("$.data.status").value("PENDING"))
                .andExpect(jsonPath("$.data.progress").value(0))
                .andExpect(jsonPath("$.data.pageCount").value(0))
                .andExpect(jsonPath("$.data.chunkCount").value(0));
    }

    @Test
    void status_notFound_returns2001() throws Exception {
        mockMvc.perform(get("/api/files/99999999/status"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(2001));
    }

    @Test
    void content_pdf_inline_andBytesMatch() throws Exception {
        long courseId = createCourse("计网");
        byte[] content = pdfBytes("pdf-body-content");
        long fileId = upload(courseId, "net.pdf", "application/pdf", content);
        MvcResult result = mockMvc.perform(get("/api/files/" + fileId + "/content"))
                .andExpect(status().isOk())
                .andExpect(content().contentType("application/pdf"))
                .andExpect(header().string("Content-Disposition", containsString("inline")))
                .andReturn();
        assertThat(result.getResponse().getContentAsByteArray()).isEqualTo(content);
    }

    @Test
    void content_pptx_attachment() throws Exception {
        long courseId = createCourse("数据库");
        long fileId = upload(courseId, "db.pptx",
                "application/vnd.openxmlformats-officedocument.presentationml.presentation",
                pptxBytes("slide"));
        mockMvc.perform(get("/api/files/" + fileId + "/content"))
                .andExpect(status().isOk())
                .andExpect(content().contentType(
                        "application/vnd.openxmlformats-officedocument.presentationml.presentation"))
                .andExpect(header().string("Content-Disposition", containsString("attachment")));
    }

    @Test
    void content_notFound_returns404PlainText() throws Exception {
        mockMvc.perform(get("/api/files/99999999/content"))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.TEXT_PLAIN))
                .andExpect(content().string("文件不存在"));
    }

    @Test
    void delete_thenStatusNotFound() throws Exception {
        long courseId = createCourse("算法");
        long fileId = upload(courseId, "a.pdf", "application/pdf", pdfBytes("a"));
        mockMvc.perform(delete("/api/files/" + fileId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));
        mockMvc.perform(get("/api/files/" + fileId + "/status"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(2001));
        Path courseDir = UPLOAD_DIR.resolve(String.valueOf(courseId));
        try (Stream<Path> files = Files.list(courseDir)) {
            assertThat(files.count()).isZero();
        }
    }

    @Test
    void delete_notFound_returns2001() throws Exception {
        mockMvc.perform(delete("/api/files/99999999"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(2001));
    }

}
