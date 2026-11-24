package com.revision.pojo.dto;

import jakarta.validation.constraints.Size;
import lombok.Data;

import java.time.LocalDate;

@Data
public class UpdateCourseDTO {

    @Size(min = 1, max = 100, message = "课程名称长度需在 1 到 100 个字符之间")
    private String name;

    private LocalDate examDate;

}
