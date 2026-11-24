package com.revision.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class CourseControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    private long createCourse(String name, String examDate) throws Exception {
        String body = examDate == null
                ? "{\"name\":\"" + name + "\"}"
                : "{\"name\":\"" + name + "\",\"examDate\":\"" + examDate + "\"}";
        String response = mockMvc.perform(post("/api/courses")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn().getResponse().getContentAsString();
        JsonNode node = objectMapper.readTree(response);
        return node.path("data").path("id").asLong();
    }

    @Test
    void create_success() throws Exception {
        mockMvc.perform(post("/api/courses")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"离散数学\",\"examDate\":\"2026-01-10\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.id").isNumber())
                .andExpect(jsonPath("$.data.name").value("离散数学"))
                .andExpect(jsonPath("$.data.examDate").value("2026-01-10"))
                .andExpect(jsonPath("$.data.fileCount").value(0))
                .andExpect(jsonPath("$.data.successFileCount").value(0))
                .andExpect(jsonPath("$.data.chunkCount").value(0))
                .andExpect(jsonPath("$.data.sessionCount").value(0))
                .andExpect(jsonPath("$.data.createdAt").exists())
                .andExpect(jsonPath("$.data.updatedAt").exists());
    }

    @Test
    void create_blankName_returnsParamError() throws Exception {
        mockMvc.perform(post("/api/courses")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"  \"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(1001))
                .andExpect(jsonPath("$.message").value(containsString("name")));
    }

    @Test
    void list_containsCreatedCourse() throws Exception {
        long id = createCourse("线性代数", null);
        mockMvc.perform(get("/api/courses"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data[*].id", hasItem((int) id)));
    }

    @Test
    void detail_success() throws Exception {
        long id = createCourse("概率论", "2026-02-01");
        mockMvc.perform(get("/api/courses/" + id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.id").value((int) id))
                .andExpect(jsonPath("$.data.name").value("概率论"))
                .andExpect(jsonPath("$.data.examDate").value("2026-02-01"))
                .andExpect(jsonPath("$.data.fileCount").value(0))
                .andExpect(jsonPath("$.data.successFileCount").value(0))
                .andExpect(jsonPath("$.data.chunkCount").value(0))
                .andExpect(jsonPath("$.data.sessionCount").value(0))
                .andExpect(jsonPath("$.data.updatedAt").exists());
    }

    @Test
    void detail_notFound_returns2001() throws Exception {
        mockMvc.perform(get("/api/courses/99999999"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(2001));
    }

    @Test
    void update_success_updatesOnlyProvidedFields() throws Exception {
        long id = createCourse("数据结构", "2026-03-01");
        mockMvc.perform(put("/api/courses/" + id)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"数据结构与算法\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.name").value("数据结构与算法"))
                .andExpect(jsonPath("$.data.examDate").value("2026-03-01"));
    }

    @Test
    void update_clearsExamDateWhenNullProvided() throws Exception {
        long id = createCourse("物理", "2026-05-01");
        mockMvc.perform(put("/api/courses/" + id)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"examDate\":null}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.examDate").value(nullValue()))
                .andExpect(jsonPath("$.data.name").value("物理"));
    }

    @Test
    void update_nullName_returnsParamError() throws Exception {
        long id = createCourse("化学", null);
        mockMvc.perform(put("/api/courses/" + id)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":null}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(1001));
    }

    @Test
    void update_blankName_returnsParamError() throws Exception {
        long id = createCourse("操作系统", null);
        mockMvc.perform(put("/api/courses/" + id)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(1001));
    }

    @Test
    void update_notFound_returns2001() throws Exception {
        mockMvc.perform(put("/api/courses/99999999")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"任意\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(2001));
    }

    @Test
    void delete_thenDetailNotFound() throws Exception {
        long id = createCourse("计算机网络", null);
        mockMvc.perform(delete("/api/courses/" + id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));
        mockMvc.perform(get("/api/courses/" + id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(2001));
    }

    @Test
    void delete_notFound_returns2001() throws Exception {
        mockMvc.perform(delete("/api/courses/99999999"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(2001));
    }

    @Test
    void malformedJson_returnsParamError() throws Exception {
        mockMvc.perform(post("/api/courses")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{not-valid-json"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(1001));
    }

    @Test
    void nonNumericId_returnsParamError() throws Exception {
        mockMvc.perform(get("/api/courses/abc"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(1001));
    }

    @Test
    void unknownRoute_returns2001() throws Exception {
        mockMvc.perform(get("/api/not-exists"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(2001));
    }

}
