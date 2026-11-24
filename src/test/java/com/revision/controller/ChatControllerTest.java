package com.revision.controller;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.revision.ai.DeepSeekClient;
import com.revision.common.BizException;
import com.revision.common.ErrorCode;
import com.revision.mapper.CourseMapper;
import com.revision.mapper.QaMessageMapper;
import com.revision.mapper.QaSessionMapper;
import com.revision.pojo.entity.QaMessage;
import com.revision.pojo.entity.QaSession;
import com.revision.service.RetrievalService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.nullValue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "app.upload-dir=target/test-chat-uploads",
        "app.model-dir=target/no-model"
})
@AutoConfigureMockMvc
class ChatControllerTest {

    private static final ObjectMapper JSON = new ObjectMapper();

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private CourseMapper courseMapper;

    @Autowired
    private QaSessionMapper qaSessionMapper;

    @Autowired
    private QaMessageMapper qaMessageMapper;

    @MockitoBean
    private RetrievalService retrievalService;

    @MockitoBean
    private DeepSeekClient deepSeekClient;

    private final List<Long> courseIds = new ArrayList<>();

    @AfterEach
    void cleanup() {
        for (Long courseId : courseIds) {
            List<QaSession> sessions = qaSessionMapper.selectList(
                    new QueryWrapper<QaSession>().eq("course_id", courseId));
            for (QaSession session : sessions) {
                qaMessageMapper.delete(new QueryWrapper<QaMessage>()
                        .eq("session_id", session.getId()));
            }
            qaSessionMapper.delete(new QueryWrapper<QaSession>().eq("course_id", courseId));
            courseMapper.deleteById(courseId);
        }
        courseIds.clear();
    }

    private long createCourse(String name) throws Exception {
        String response = mockMvc.perform(post("/api/courses")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"" + name + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn().getResponse().getContentAsString();
        long id = JSON.readTree(response).path("data").path("id").asLong();
        courseIds.add(id);
        return id;
    }

    private void mockDeepSeekTokens(List<String> tokens) {
        doAnswer(invocation -> {
            Consumer<String> consumer = invocation.getArgument(2);
            tokens.forEach(consumer);
            return null;
        }).when(deepSeekClient).streamChat(anyString(), anyString(), any());
    }

    private String runChat(long courseId, String jsonBody) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/courses/" + courseId + "/chat")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonBody))
                .andExpect(status().isOk())
                .andExpect(request().asyncStarted())
                .andReturn();
        result.getAsyncResult(15000);
        return result.getResponse().getContentAsString(StandardCharsets.UTF_8);
    }

    private boolean hasEvent(String body, String name) {
        return body.lines().anyMatch(line -> {
            if (!line.startsWith("event:")) {
                return false;
            }
            return line.substring("event:".length()).trim().equals(name);
        });
    }

    private QaSession onlySession(long courseId) {
        List<QaSession> sessions = qaSessionMapper.selectList(
                new QueryWrapper<QaSession>().eq("course_id", courseId));
        assertThat(sessions).hasSize(1);
        return sessions.get(0);
    }

    private List<QaMessage> messagesOf(long sessionId) {
        return qaMessageMapper.selectList(new QueryWrapper<QaMessage>()
                .eq("session_id", sessionId).orderByAsc("id"));
    }

    private RetrievalService.RetrievedChunk chunk() {
        return new RetrievalService.RetrievedChunk(1L, 2L, "第三章.pdf", "pdf", 3,
                "截断误差是指舍入之前先截断有效数字所产生的误差。", 0.91);
    }

    @Test
    void chat_success_streamsEventsAndPersistsMessages() throws Exception {
        long courseId = createCourse("数值分析");
        when(retrievalService.retrieve(anyLong(), anyString()))
                .thenReturn(new RetrievalService.RetrievalResult(List.of(chunk()), 0.91));
        mockDeepSeekTokens(List.of("截断误差", "是指", "【片段1】"));

        String question = "截断误差是指什么？这个问题超过二十个字用来验证会话标题是否被正确截取";
        String body = runChat(courseId, "{\"question\":\"" + question + "\"}");

        assertThat(hasEvent(body, "session")).isTrue();
        assertThat(hasEvent(body, "token")).isTrue();
        assertThat(hasEvent(body, "citations")).isTrue();
        assertThat(hasEvent(body, "done")).isTrue();
        assertThat(body).contains("\"sessionId\":");
        assertThat(body).contains("截断误差");
        assertThat(body).contains("\"fileId\":2");
        assertThat(body).contains("第三章.pdf");

        QaSession session = onlySession(courseId);
        assertThat(session.getTitle()).isEqualTo(question.substring(0, 20));
        List<QaMessage> messages = messagesOf(session.getId());
        assertThat(messages).hasSize(2);
        assertThat(messages.get(0).getRole()).isEqualTo("user");
        assertThat(messages.get(0).getContent()).isEqualTo(question);
        assertThat(messages.get(1).getRole()).isEqualTo("assistant");
        assertThat(messages.get(1).getContent()).isEqualTo("截断误差是指【片段1】");
        assertThat(messages.get(1).getBestScore()).isEqualTo(0.91);
        com.fasterxml.jackson.databind.JsonNode stored =
                JSON.readTree(messages.get(1).getCitations());
        assertThat(stored.size()).isEqualTo(1);
        assertThat(stored.get(0).path("fileId").asLong()).isEqualTo(2L);
        assertThat(stored.get(0).path("fileName").asText()).isEqualTo("第三章.pdf");
        assertThat(stored.get(0).path("page").asInt()).isEqualTo(3);
        assertThat(stored.get(0).path("snippet").asText()).contains("截断误差");
    }

    @Test
    void chat_noRelevantChunk_refusedAndPersisted() throws Exception {
        long courseId = createCourse("无关问题");
        when(retrievalService.retrieve(anyLong(), anyString()))
                .thenReturn(new RetrievalService.RetrievalResult(List.of(), 0.31));
        mockDeepSeekTokens(List.of("不应出现"));

        String body = runChat(courseId, "{\"question\":\"宫保鸡丁怎么做\"}");

        assertThat(hasEvent(body, "session")).isTrue();
        assertThat(hasEvent(body, "refused")).isTrue();
        assertThat(hasEvent(body, "done")).isTrue();
        assertThat(hasEvent(body, "token")).isFalse();
        assertThat(body).contains("\"reason\":\"NOT_FOUND\"");
        assertThat(body).contains("\"bestScore\":0.31");
        verify(deepSeekClient, never()).streamChat(any(), any(), any());

        QaSession session = onlySession(courseId);
        List<QaMessage> messages = messagesOf(session.getId());
        assertThat(messages).hasSize(2);
        assertThat(messages.get(1).getRole()).isEqualTo("assistant");
        assertThat(messages.get(1).getContent()).isEqualTo("课件中没有找到相关内容。");
        assertThat(messages.get(1).getCitations()).isEqualTo("[]");
        assertThat(messages.get(1).getBestScore()).isEqualTo(0.31);
    }

    @Test
    void chat_noAvailableFile_refusedAndPersisted() throws Exception {
        long courseId = createCourse("无课件");
        when(retrievalService.retrieve(anyLong(), anyString()))
                .thenThrow(new BizException(ErrorCode.NO_AVAILABLE_FILE));

        String body = runChat(courseId, "{\"question\":\"随便问问\"}");

        assertThat(hasEvent(body, "refused")).isTrue();
        assertThat(hasEvent(body, "done")).isTrue();
        assertThat(body).contains("\"reason\":\"NO_FILE\"");
        assertThat(body).contains("还没有可用的课件");
        assertThat(body).doesNotContain("\"reason\":\"NOT_FOUND\"");

        QaSession session = onlySession(courseId);
        List<QaMessage> messages = messagesOf(session.getId());
        assertThat(messages).hasSize(2);
        assertThat(messages.get(1).getContent()).isEqualTo("课件中没有找到相关内容。");
        assertThat(messages.get(1).getCitations()).isEqualTo("[]");
        assertThat(messages.get(1).getBestScore()).isEqualTo(0.0);
    }

    @Test
    void chat_modelFailure_emitsErrorEvent() throws Exception {
        long courseId = createCourse("模型失败");
        when(retrievalService.retrieve(anyLong(), anyString()))
                .thenReturn(new RetrievalService.RetrievalResult(List.of(chunk()), 0.91));
        doAnswer(invocation -> {
            throw new DeepSeekClient.DeepSeekException("boom");
        }).when(deepSeekClient).streamChat(anyString(), anyString(), any());

        String body = runChat(courseId, "{\"question\":\"会失败的问题\"}");

        assertThat(hasEvent(body, "session")).isTrue();
        assertThat(hasEvent(body, "error")).isTrue();
        assertThat(body).contains("模型调用失败，请稍后重试");

        QaSession session = onlySession(courseId);
        assertThat(messagesOf(session.getId())).hasSize(1);
    }

    @Test
    void chat_existingSession_appendsMessages() throws Exception {
        long courseId = createCourse("连续对话");
        when(retrievalService.retrieve(anyLong(), anyString()))
                .thenReturn(new RetrievalService.RetrievalResult(List.of(chunk()), 0.91));
        mockDeepSeekTokens(List.of("答案【片段1】"));

        runChat(courseId, "{\"question\":\"第一个问题\"}");
        QaSession session = onlySession(courseId);

        String body = runChat(courseId, "{\"sessionId\":" + session.getId()
                + ",\"question\":\"第二个问题\"}");

        assertThat(hasEvent(body, "session")).isTrue();
        assertThat(body).contains("\"sessionId\":" + session.getId());
        assertThat(onlySession(courseId).getId()).isEqualTo(session.getId());
        assertThat(messagesOf(session.getId())).hasSize(4);
    }

    @Test
    void chat_emptyQuestion_returns1001() throws Exception {
        long courseId = createCourse("空问题");
        mockMvc.perform(post("/api/courses/" + courseId + "/chat")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"question\":\"\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(1001));
    }

    @Test
    void chat_courseNotFound_returns2001() throws Exception {
        mockMvc.perform(post("/api/courses/99999999/chat")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"question\":\"你好\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(2001));
    }

    @Test
    void chat_sessionOfAnotherCourse_returns2001() throws Exception {
        long courseA = createCourse("课程A");
        long courseB = createCourse("课程B");
        when(retrievalService.retrieve(anyLong(), anyString()))
                .thenReturn(new RetrievalService.RetrievalResult(List.of(chunk()), 0.91));
        mockDeepSeekTokens(List.of("答案【片段1】"));
        runChat(courseA, "{\"question\":\"第一个问题\"}");
        long sessionId = onlySession(courseA).getId();

        mockMvc.perform(post("/api/courses/" + courseB + "/chat")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sessionId\":" + sessionId + ",\"question\":\"串会话\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(2001));
    }

    @Test
    void sessions_returnsMessageCountAndLastMessageAt() throws Exception {
        long courseId = createCourse("会话列表");
        when(retrievalService.retrieve(anyLong(), anyString()))
                .thenReturn(new RetrievalService.RetrievalResult(List.of(chunk()), 0.91));
        mockDeepSeekTokens(List.of("答案【片段1】"));
        runChat(courseId, "{\"question\":\"会话列表问题\"}");
        QaSession session = onlySession(courseId);

        mockMvc.perform(get("/api/courses/" + courseId + "/sessions"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data[0].id").value(session.getId()))
                .andExpect(jsonPath("$.data[0].courseId").value((int) courseId))
                .andExpect(jsonPath("$.data[0].title").value("会话列表问题"))
                .andExpect(jsonPath("$.data[0].messageCount").value(2))
                .andExpect(jsonPath("$.data[0].lastMessageAt").exists())
                .andExpect(jsonPath("$.data[0].createdAt").exists());
    }

    @Test
    void sessions_courseNotFound_returns2001() throws Exception {
        mockMvc.perform(get("/api/courses/99999999/sessions"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(2001));
    }

    @Test
    void messages_returnsPersistedMessagesWithCitations() throws Exception {
        long courseId = createCourse("消息列表");
        when(retrievalService.retrieve(anyLong(), anyString()))
                .thenReturn(new RetrievalService.RetrievalResult(List.of(chunk()), 0.91));
        mockDeepSeekTokens(List.of("答案【片段1】"));
        runChat(courseId, "{\"question\":\"消息列表问题\"}");
        QaSession session = onlySession(courseId);

        mockMvc.perform(get("/api/sessions/" + session.getId() + "/messages"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.length()").value(2))
                .andExpect(jsonPath("$.data[0].id").isNumber())
                .andExpect(jsonPath("$.data[0].sessionId").value(session.getId()))
                .andExpect(jsonPath("$.data[0].role").value("user"))
                .andExpect(jsonPath("$.data[0].content").value("消息列表问题"))
                .andExpect(jsonPath("$.data[0].citations").value(nullValue()))
                .andExpect(jsonPath("$.data[0].bestScore").value(nullValue()))
                .andExpect(jsonPath("$.data[1].sessionId").value(session.getId()))
                .andExpect(jsonPath("$.data[1].role").value("assistant"))
                .andExpect(jsonPath("$.data[1].content").value("答案【片段1】"))
                .andExpect(jsonPath("$.data[1].bestScore").value(0.91))
                .andExpect(jsonPath("$.data[1].citations[0].fileId").value(2))
                .andExpect(jsonPath("$.data[1].citations[0].fileName").value("第三章.pdf"))
                .andExpect(jsonPath("$.data[1].citations[0].fileType").value("pdf"))
                .andExpect(jsonPath("$.data[1].citations[0].page").value(3));
    }

    @Test
    void messages_sessionNotFound_returns2001() throws Exception {
        mockMvc.perform(get("/api/sessions/99999999/messages"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(2001));
    }

    @Test
    void deleteSession_removesMessages() throws Exception {
        long courseId = createCourse("删除会话");
        when(retrievalService.retrieve(anyLong(), anyString()))
                .thenReturn(new RetrievalService.RetrievalResult(List.of(chunk()), 0.91));
        mockDeepSeekTokens(List.of("答案【片段1】"));
        runChat(courseId, "{\"question\":\"删除会话问题\"}");
        QaSession session = onlySession(courseId);
        assertThat(messagesOf(session.getId())).hasSize(2);

        mockMvc.perform(delete("/api/sessions/" + session.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        mockMvc.perform(get("/api/sessions/" + session.getId() + "/messages"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(2001));
        assertThat(qaSessionMapper.selectById(session.getId())).isNull();
        assertThat(messagesOf(session.getId())).isEmpty();
    }

    @Test
    void deleteSession_notFound_returns2001() throws Exception {
        mockMvc.perform(delete("/api/sessions/99999999"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(2001));
    }

}
