package com.revision.pojo.vo;

import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

@Data
public class QaMessageVO {

    private Long id;
    private Long sessionId;
    private String role;
    private String content;
    private List<CitationVO> citations;
    private Double bestScore;
    private LocalDateTime createdAt;

}
