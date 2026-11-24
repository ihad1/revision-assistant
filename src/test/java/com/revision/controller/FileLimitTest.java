package com.revision.controller;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Comparator;
import java.util.stream.Stream;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "app.upload-dir=target/test-uploads-limit",
        "app.model-dir=target/no-model",
        "app.limits.max-file-size=1024",
        "app.limits.max-files-per-course=3",
        "app.limits.max-total-size-per-course=1500"
})
@AutoConfigureMockMvc
@Transactional
class FileLimitTest {

    private static final Path UPLOAD_DIR = Paths.get("target/test-uploads-limit");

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

    private byte[] pdfBytes(int size) {
        byte[] out = new byte[size];
        out[0] = 0x25;
        out[1] = 0x50;
        out[2] = 0x44;
        out[3] = 0x46;
        return out;
    }

    private void upload(long courseId, byte[] content) throws Exception {
        mockMvc.perform(multipart("/api/courses/" + courseId + "/files")
                        .file(new MockMultipartFile("file", "a.pdf", "application/pdf", content)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));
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
    void fileTooLarge_returns1003() throws Exception {
        long courseId = createCourse("大文件");
        mockMvc.perform(multipart("/api/courses/" + courseId + "/files")
                        .file(new MockMultipartFile("file", "big.pdf", "application/pdf", pdfBytes(2048))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(1003));
    }

    @Test
    void totalSizeExceeded_returns1004() throws Exception {
        long courseId = createCourse("总量超限");
        upload(courseId, pdfBytes(800));
        mockMvc.perform(multipart("/api/courses/" + courseId + "/files")
                        .file(new MockMultipartFile("file", "b.pdf", "application/pdf", pdfBytes(800))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(1004));
    }

    @Test
    void fileCountExceeded_returns1004() throws Exception {
        long courseId = createCourse("数量超限");
        upload(courseId, pdfBytes(100));
        upload(courseId, pdfBytes(100));
        upload(courseId, pdfBytes(100));
        mockMvc.perform(multipart("/api/courses/" + courseId + "/files")
                        .file(new MockMultipartFile("file", "d.pdf", "application/pdf", pdfBytes(100))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(1004));
    }

}
