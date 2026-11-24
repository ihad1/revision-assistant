package com.revision.pojo.vo;

import lombok.AllArgsConstructor;
import lombok.Data;

import java.nio.file.Path;

@Data
@AllArgsConstructor
public class FileContentVO {

    private Path path;
    private String contentType;
    private String fileName;
    private boolean inline;

}
