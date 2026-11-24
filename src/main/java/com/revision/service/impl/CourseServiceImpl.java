package com.revision.service.impl;

import com.revision.common.BizException;
import com.revision.common.ErrorCode;
import com.revision.mapper.CourseMapper;
import com.revision.pojo.dto.CreateCourseDTO;
import com.revision.pojo.dto.UpdateCourseDTO;
import com.revision.pojo.entity.Course;
import com.revision.pojo.vo.CourseDetailVO;
import com.revision.pojo.vo.CourseVO;
import com.revision.service.CourseService;
import com.revision.service.IndexService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.List;

@Slf4j
@Service
public class CourseServiceImpl implements CourseService {

    private final CourseMapper courseMapper;
    private final IndexService indexService;

    public CourseServiceImpl(CourseMapper courseMapper, IndexService indexService) {
        this.courseMapper = courseMapper;
        this.indexService = indexService;
    }

    @Override
    public CourseVO create(CreateCourseDTO dto) {
        log.info("createCourse name={}", dto.getName());
        Course course = new Course();
        course.setName(dto.getName());
        course.setExamDate(dto.getExamDate());
        courseMapper.insert(course);
        return toVO(courseMapper.selectById(course.getId()));
    }

    @Override
    public List<CourseVO> list() {
        log.info("listCourses");
        return courseMapper.selectAllOrderByCreated().stream()
                .map(this::toVO)
                .toList();
    }

    @Override
    public CourseDetailVO detail(Long id) {
        log.info("getCourseDetail id={}", id);
        CourseDetailVO vo = new CourseDetailVO();
        fill(vo, requireCourse(id));
        return vo;
    }

    @Override
    public CourseVO update(Long id, UpdateCourseDTO dto) {
        log.info("updateCourse id={}, namePresent={}, examDatePresent={}",
                id, dto.isNamePresent(), dto.isExamDatePresent());
        Course course = requireCourse(id);
        if (dto.isNamePresent()) {
            course.setName(dto.getName());
        }
        if (dto.isExamDatePresent()) {
            course.setExamDate(dto.getExamDate());
        }
        courseMapper.updateById(course);
        return toVO(courseMapper.selectById(id));
    }

    @Override
    public void delete(Long id) {
        log.info("deleteCourse id={}", id);
        requireCourse(id);
        courseMapper.deleteById(id);
        indexService.evict(id);
    }

    private Course requireCourse(Long id) {
        Course course = courseMapper.selectById(id);
        if (course == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "课程不存在");
        }
        return course;
    }

    private CourseVO toVO(Course course) {
        CourseVO vo = new CourseVO();
        fill(vo, course);
        return vo;
    }

    private void fill(CourseVO vo, Course course) {
        vo.setId(course.getId());
        vo.setName(course.getName());
        vo.setExamDate(course.getExamDate());
        vo.setFileCount(courseMapper.countFiles(course.getId()));
        vo.setSuccessFileCount(courseMapper.countSuccessFiles(course.getId()));
        vo.setChunkCount(courseMapper.countChunks(course.getId()));
        vo.setSessionCount(courseMapper.countSessions(course.getId()));
        vo.setCreatedAt(course.getCreatedAt());
        vo.setUpdatedAt(course.getUpdatedAt());
    }

}
