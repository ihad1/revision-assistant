package com.revision.pojo.vo;

import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Data
public class CourseDetailVO {

    private Long id;
    private String name;
    private LocalDate examDate;
    private Integer fileCount;
    private Integer chunkCount;
    private Integer sessionCount;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

}
