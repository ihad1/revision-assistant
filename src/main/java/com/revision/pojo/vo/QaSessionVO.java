package com.revision.pojo.vo;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class QaSessionVO {

    private Long id;
    private Long courseId;
    private String title;
    private int messageCount;
    private LocalDateTime lastMessageAt;
    private LocalDateTime createdAt;

}
