package com.revision.pojo.vo;

import lombok.Data;

@Data
public class FileStatusVO {

    private Long id;
    private String status;
    private int progress;
    private String stage;
    private String errorMsg;
    private int pageCount;
    private int chunkCount;
    private int emptyPages;

}
