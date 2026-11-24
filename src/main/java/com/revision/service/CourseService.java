package com.revision.service;

import com.revision.pojo.dto.CreateCourseDTO;
import com.revision.pojo.dto.UpdateCourseDTO;
import com.revision.pojo.vo.CourseDetailVO;
import com.revision.pojo.vo.CourseVO;

import java.util.List;

public interface CourseService {

    CourseVO create(CreateCourseDTO dto);

    List<CourseVO> list();

    CourseDetailVO detail(Long id);

    CourseVO update(Long id, UpdateCourseDTO dto);

    void delete(Long id);

}
