package com.revision.pojo.vo;

import lombok.Data;

import java.time.LocalDate;

@Data
public class CourseVO {

    private Long id;
    private String name;
    private LocalDate examDate;

}
