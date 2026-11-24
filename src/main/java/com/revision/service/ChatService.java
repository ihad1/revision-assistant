package com.revision.service;

import com.revision.pojo.dto.ChatDTO;
import com.revision.pojo.vo.QaMessageVO;
import com.revision.pojo.vo.QaSessionVO;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.List;

public interface ChatService {

    SseEmitter chat(Long courseId, ChatDTO dto);

    List<QaSessionVO> sessions(Long courseId);

    List<QaMessageVO> messages(Long sessionId);

    void deleteSession(Long sessionId);

}
