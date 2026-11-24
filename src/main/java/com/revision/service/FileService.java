package com.revision.service;

import com.revision.pojo.vo.DocFileVO;
import com.revision.pojo.vo.FileContentVO;
import com.revision.pojo.vo.FileStatusVO;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

public interface FileService {

    DocFileVO upload(Long courseId, MultipartFile file);

    List<DocFileVO> list(Long courseId);

    FileStatusVO status(Long fileId);

    void delete(Long fileId);

    FileContentVO content(Long fileId);

}
