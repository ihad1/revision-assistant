package com.revision.pojo.dto;

import com.fasterxml.jackson.annotation.JsonSetter;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.time.LocalDate;

@Data
public class UpdateCourseDTO {

    @Size(min = 1, max = 100, message = "课程名称长度需在 1 到 100 个字符之间")
    private String name;

    private LocalDate examDate;

    private boolean namePresent;
    private boolean examDatePresent;

    @JsonSetter("name")
    public void setName(String name) {
        this.name = name;
        this.namePresent = true;
    }

    @JsonSetter("examDate")
    public void setExamDate(LocalDate examDate) {
        this.examDate = examDate;
        this.examDatePresent = true;
    }

    @AssertTrue(message = "课程名称不能为 null")
    public boolean isNamePresentValid() {
        return !namePresent || name != null;
    }

}
