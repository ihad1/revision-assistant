package com.revision.controller;

import com.revision.common.Result;
import com.revision.pojo.dto.ChatDTO;
import com.revision.pojo.vo.QaMessageVO;
import com.revision.pojo.vo.QaSessionVO;
import com.revision.service.ChatService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.List;

@RestController
@RequestMapping("/api")
public class ChatController {

    private final ChatService chatService;

    public ChatController(ChatService chatService) {
        this.chatService = chatService;
    }

    @PostMapping("/courses/{id}/chat")
    public SseEmitter chat(@PathVariable Long id, @Valid @RequestBody ChatDTO dto) {
        return chatService.chat(id, dto);
    }

    @GetMapping("/courses/{id}/sessions")
    public Result<List<QaSessionVO>> sessions(@PathVariable Long id) {
        return Result.ok(chatService.sessions(id));
    }

    @GetMapping("/sessions/{id}/messages")
    public Result<List<QaMessageVO>> messages(@PathVariable Long id) {
        return Result.ok(chatService.messages(id));
    }

    @DeleteMapping("/sessions/{id}")
    public Result<Void> deleteSession(@PathVariable Long id) {
        chatService.deleteSession(id);
        return Result.ok();
    }

}
