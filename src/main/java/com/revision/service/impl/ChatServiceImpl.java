package com.revision.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.revision.ai.DeepSeekClient;
import com.revision.common.BizException;
import com.revision.common.ErrorCode;
import com.revision.mapper.CourseMapper;
import com.revision.mapper.QaMessageMapper;
import com.revision.mapper.QaSessionMapper;
import com.revision.pojo.dto.ChatDTO;
import com.revision.pojo.entity.Course;
import com.revision.pojo.entity.QaMessage;
import com.revision.pojo.entity.QaSession;
import com.revision.pojo.vo.CitationVO;
import com.revision.pojo.vo.QaMessageVO;
import com.revision.pojo.vo.QaSessionVO;
import com.revision.service.ChatService;
import com.revision.service.RetrievalService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.MediaType;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Slf4j
@Service
public class ChatServiceImpl implements ChatService {

    private static final String SYSTEM_PROMPT = """
            你是一个学习助手。请严格根据下面提供的课件片段回答问题。
            如果片段中没有相关信息，直接回答「课件中没有找到相关内容。」，
            禁止用你自己的知识补充。
            回答末尾用【片段N】标注你依据的片段。""";
    private static final String REFUSED_MESSAGE = "课件中没有找到相关内容。";
    private static final String NO_FILE_MESSAGE = "还没有可用的课件，请先上传课件";
    private static final String ERROR_MESSAGE = "模型调用失败，请稍后重试";
    private static final Pattern CITATION_PATTERN = Pattern.compile("【片段(\\d+)】");
    private static final int TITLE_LENGTH = 20;
    private static final int SNIPPET_LENGTH = 100;
    private static final long SSE_TIMEOUT = 120_000L;

    private final QaSessionMapper qaSessionMapper;
    private final QaMessageMapper qaMessageMapper;
    private final CourseMapper courseMapper;
    private final RetrievalService retrievalService;
    private final DeepSeekClient deepSeekClient;
    private final ObjectMapper objectMapper;
    private final ThreadPoolTaskExecutor chatExecutor;

    public ChatServiceImpl(QaSessionMapper qaSessionMapper,
                           QaMessageMapper qaMessageMapper,
                           CourseMapper courseMapper,
                           RetrievalService retrievalService,
                           DeepSeekClient deepSeekClient,
                           ObjectMapper objectMapper,
                           @Qualifier("chatExecutor") ThreadPoolTaskExecutor chatExecutor) {
        this.qaSessionMapper = qaSessionMapper;
        this.qaMessageMapper = qaMessageMapper;
        this.courseMapper = courseMapper;
        this.retrievalService = retrievalService;
        this.deepSeekClient = deepSeekClient;
        this.objectMapper = objectMapper;
        this.chatExecutor = chatExecutor;
    }

    @Override
    public SseEmitter chat(Long courseId, ChatDTO dto) {
        log.info("chat courseId={}, sessionId={}, questionLength={}", courseId,
                dto.getSessionId(), dto.getQuestion() == null ? 0 : dto.getQuestion().length());
        requireCourse(courseId);
        QaSession session = dto.getSessionId() == null
                ? null
                : requireSession(dto.getSessionId(), courseId);
        SseEmitter emitter = new SseEmitter(SSE_TIMEOUT);
        chatExecutor.execute(() -> handle(emitter, courseId, session, dto.getQuestion()));
        return emitter;
    }

    private void handle(SseEmitter emitter, Long courseId, QaSession session, String question) {
        try {
            if (session == null) {
                session = createSession(courseId, question);
            }
            send(emitter, "session", Map.of("sessionId", session.getId()));

            saveMessage(session.getId(), "user", question, null, null);

            RetrievalService.RetrievalResult result;
            try {
                result = retrievalService.retrieve(courseId, question);
            } catch (BizException e) {
                if (e.getCode() == ErrorCode.NO_AVAILABLE_FILE.getCode()) {
                    refuse(emitter, session.getId(), 0.0, "NO_FILE", NO_FILE_MESSAGE);
                    return;
                }
                throw e;
            }
            if (result.isEmpty()) {
                log.info("chat refused sessionId={}, bestScore={}", session.getId(), result.bestScore());
                refuse(emitter, session.getId(), result.bestScore(), "NOT_FOUND", REFUSED_MESSAGE);
                return;
            }

            StringBuilder answer = new StringBuilder();
            try {
                String userPrompt = buildUserPrompt(question, result.chunks());
                deepSeekClient.streamChat(SYSTEM_PROMPT, userPrompt, token -> {
                    answer.append(token);
                    send(emitter, "token", Map.of("text", token));
                });
            } catch (UncheckedIOException e) {
                log.info("chat client disconnected sessionId={}", session.getId());
                return;
            }

            List<CitationVO> citations = extractCitations(answer.toString(), result.chunks());
            send(emitter, "citations", Map.of("citations", citations));
            saveMessage(session.getId(), "assistant", answer.toString(),
                    toJson(citations), result.bestScore());
            send(emitter, "done", Map.of());
            log.info("chat done sessionId={}, answerLength={}, citations={}",
                    session.getId(), answer.length(), citations.size());
        } catch (UncheckedIOException e) {
            log.info("chat client disconnected courseId={}", courseId);
        } catch (Exception e) {
            log.error("chat failed courseId={}", courseId, e);
            try {
                send(emitter, "error", Map.of("message", ERROR_MESSAGE));
            } catch (UncheckedIOException ignored) {
                log.info("chat client disconnected while sending error courseId={}", courseId);
            }
        } finally {
            emitter.complete();
        }
    }

    @Override
    public List<QaSessionVO> sessions(Long courseId) {
        log.info("listSessions courseId={}", courseId);
        requireCourse(courseId);
        return qaSessionMapper.selectVOByCourse(courseId);
    }

    @Override
    public List<QaMessageVO> messages(Long sessionId) {
        log.info("listMessages sessionId={}", sessionId);
        requireSession(sessionId);
        return qaMessageMapper.selectList(new QueryWrapper<QaMessage>()
                        .eq("session_id", sessionId)
                        .orderByAsc("id"))
                .stream()
                .map(this::toVO)
                .toList();
    }

    @Override
    public void deleteSession(Long sessionId) {
        log.info("deleteSession sessionId={}", sessionId);
        requireSession(sessionId);
        qaMessageMapper.deleteBySession(sessionId);
        qaSessionMapper.deleteById(sessionId);
    }

    private void refuse(SseEmitter emitter, Long sessionId, double bestScore,
                        String reason, String message) {
        send(emitter, "refused", Map.of(
                "reason", reason,
                "message", message,
                "bestScore", bestScore));
        saveMessage(sessionId, "assistant", REFUSED_MESSAGE, "[]", bestScore);
        send(emitter, "done", Map.of());
    }

    private QaSession createSession(Long courseId, String question) {
        QaSession session = new QaSession();
        session.setCourseId(courseId);
        session.setTitle(titleOf(question));
        qaSessionMapper.insert(session);
        log.info("createSession id={}, courseId={}", session.getId(), courseId);
        return session;
    }

    private void saveMessage(Long sessionId, String role, String content,
                             String citations, Double bestScore) {
        QaMessage message = new QaMessage();
        message.setSessionId(sessionId);
        message.setRole(role);
        message.setContent(content);
        message.setCitations(citations);
        message.setBestScore(bestScore);
        qaMessageMapper.insert(message);
    }

    private String buildUserPrompt(String question, List<RetrievalService.RetrievedChunk> chunks) {
        StringBuilder prompt = new StringBuilder("课件片段：\n");
        for (int i = 0; i < chunks.size(); i++) {
            RetrievalService.RetrievedChunk chunk = chunks.get(i);
            prompt.append("【片段").append(i + 1).append("】（来自 ")
                    .append(chunk.fileName()).append(" 第").append(chunk.pageNo()).append("页）\n")
                    .append(chunk.content())
                    .append("\n\n");
        }
        prompt.append("问题：").append(question);
        return prompt.toString();
    }

    private List<CitationVO> extractCitations(String answer,
                                              List<RetrievalService.RetrievedChunk> chunks) {
        Matcher matcher = CITATION_PATTERN.matcher(answer);
        Set<Integer> indices = new LinkedHashSet<>();
        while (matcher.find()) {
            int index = Integer.parseInt(matcher.group(1));
            if (index >= 1 && index <= chunks.size()) {
                indices.add(index);
            }
        }
        List<CitationVO> citations = new ArrayList<>(indices.size());
        for (Integer index : indices) {
            RetrievalService.RetrievedChunk chunk = chunks.get(index - 1);
            citations.add(new CitationVO(chunk.fileId(), chunk.fileName(), chunk.fileType(),
                    chunk.pageNo(), snippet(chunk.content())));
        }
        return citations;
    }

    private String snippet(String content) {
        if (content == null) {
            return "";
        }
        String flat = content.replaceAll("\\s+", " ").trim();
        return flat.length() > SNIPPET_LENGTH ? flat.substring(0, SNIPPET_LENGTH) : flat;
    }

    private String titleOf(String question) {
        String trimmed = question == null ? "" : question.trim();
        return trimmed.length() > TITLE_LENGTH ? trimmed.substring(0, TITLE_LENGTH) : trimmed;
    }

    private String toJson(List<CitationVO> citations) {
        try {
            return objectMapper.writeValueAsString(citations);
        } catch (IOException e) {
            log.warn("serialize citations failed", e);
            return "[]";
        }
    }

    private QaMessageVO toVO(QaMessage message) {
        QaMessageVO vo = new QaMessageVO();
        vo.setId(message.getId());
        vo.setSessionId(message.getSessionId());
        vo.setRole(message.getRole());
        vo.setContent(message.getContent());
        vo.setCitations(parseCitations(message.getCitations()));
        vo.setBestScore(message.getBestScore());
        vo.setCreatedAt(message.getCreatedAt());
        return vo;
    }

    private List<CitationVO> parseCitations(String json) {
        if (json == null || json.isBlank()) {
            return null;
        }
        try {
            return objectMapper.readValue(json, new TypeReference<List<CitationVO>>() {
            });
        } catch (IOException e) {
            log.warn("parse citations failed", e);
            return null;
        }
    }

    private void send(SseEmitter emitter, String name, Object data) {
        try {
            String json = objectMapper.writeValueAsString(data);
            emitter.send(SseEmitter.event().name(name).data(json, MediaType.APPLICATION_JSON));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private Course requireCourse(Long courseId) {
        Course course = courseMapper.selectById(courseId);
        if (course == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "课程不存在");
        }
        return course;
    }

    private QaSession requireSession(Long sessionId) {
        QaSession session = qaSessionMapper.selectById(sessionId);
        if (session == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "会话不存在");
        }
        return session;
    }

    private QaSession requireSession(Long sessionId, Long courseId) {
        QaSession session = requireSession(sessionId);
        if (!courseId.equals(session.getCourseId())) {
            throw new BizException(ErrorCode.NOT_FOUND, "会话不存在");
        }
        return session;
    }

}
