package com.revision.pojo.entity;

import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("doc_file")
public class DocFile {

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long courseId;
    private String originalName;
    private String storedName;
    private String fileType;
    private Long fileSize;
    private String status;
    private int progress;
    private String stage;
    private int pageCount;
    private int emptyPages;
    private int chunkCount;
    private String errorMsg;

    @TableField(insertStrategy = FieldStrategy.NEVER, updateStrategy = FieldStrategy.NEVER)
    private LocalDateTime createdAt;

    @TableField(insertStrategy = FieldStrategy.NEVER, updateStrategy = FieldStrategy.NEVER)
    private LocalDateTime updatedAt;

}
