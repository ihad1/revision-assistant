package com.revision.pojo.vo;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class DocFileVO {

    private Long id;
    private Long courseId;
    private String fileName;
    private String fileType;
    private Long fileSize;
    private int pageCount;
    private int chunkCount;
    private int emptyPages;
    private String status;
    private int progress;
    private String stage;
    private String errorMsg;
    private LocalDateTime createdAt;

}
