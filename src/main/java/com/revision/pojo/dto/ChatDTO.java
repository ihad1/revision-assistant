package com.revision.pojo.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class ChatDTO {

    private Long sessionId;

    @NotBlank(message = "问题不能为空")
    private String question;

}
