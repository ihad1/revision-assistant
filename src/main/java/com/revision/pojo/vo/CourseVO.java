package com.revision.pojo.vo;

import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Data
public class CourseVO {

    private Long id;
    private String name;
    private LocalDate examDate;
    private Integer fileCount;
    private Integer chunkCount;
    private LocalDateTime createdAt;

}
