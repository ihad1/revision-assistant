package com.revision.controller;

import com.revision.common.Result;
import com.revision.pojo.dto.CreateCourseDTO;
import com.revision.pojo.dto.UpdateCourseDTO;
import com.revision.pojo.vo.CourseDetailVO;
import com.revision.pojo.vo.CourseVO;
import com.revision.service.CourseService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/courses")
public class CourseController {

    private final CourseService courseService;

    public CourseController(CourseService courseService) {
        this.courseService = courseService;
    }

    @PostMapping
    public Result<CourseVO> create(@Valid @RequestBody CreateCourseDTO dto) {
        return Result.ok(courseService.create(dto));
    }

    @GetMapping
    public Result<List<CourseVO>> list() {
        return Result.ok(courseService.list());
    }

    @GetMapping("/{id}")
    public Result<CourseDetailVO> detail(@PathVariable Long id) {
        return Result.ok(courseService.detail(id));
    }

    @PutMapping("/{id}")
    public Result<CourseVO> update(@PathVariable Long id, @Valid @RequestBody UpdateCourseDTO dto) {
        return Result.ok(courseService.update(id, dto));
    }

    @DeleteMapping("/{id}")
    public Result<Void> delete(@PathVariable Long id) {
        courseService.delete(id);
        return Result.ok();
    }

}
