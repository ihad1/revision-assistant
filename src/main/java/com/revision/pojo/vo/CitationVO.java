package com.revision.pojo.vo;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class CitationVO {

    private Long fileId;
    private String fileName;
    private String fileType;
    private Integer page;
    private String snippet;

}
