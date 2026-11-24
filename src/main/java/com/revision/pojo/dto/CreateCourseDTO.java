package com.revision.pojo.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

import java.time.LocalDate;

@Data
public class CreateCourseDTO {

    @NotBlank(message = "课程名称不能为空")
    private String name;

    private LocalDate examDate;

}
