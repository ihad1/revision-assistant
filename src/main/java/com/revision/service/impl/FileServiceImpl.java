package com.revision.service.impl;

import com.revision.common.BizException;
import com.revision.common.ErrorCode;
import com.revision.config.AppProperties;
import com.revision.mapper.ChunkMapper;
import com.revision.mapper.CourseMapper;
import com.revision.mapper.DocFileMapper;
import com.revision.pojo.entity.Course;
import com.revision.pojo.entity.DocFile;
import com.revision.pojo.vo.DocFileVO;
import com.revision.pojo.vo.FileContentVO;
import com.revision.pojo.vo.FileStatusVO;
import com.revision.service.FileService;
import com.revision.service.IndexService;
import com.revision.service.ParseService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Slf4j
@Service
public class FileServiceImpl implements FileService {

    private static final Set<String> SUPPORTED_TYPES = Set.of("pdf", "ppt", "pptx");
    private static final byte[] PDF_MAGIC = {0x25, 0x50, 0x44, 0x46};
    private static final byte[] PPT_MAGIC = {(byte) 0xD0, (byte) 0xCF, 0x11, (byte) 0xE0,
            (byte) 0xA1, (byte) 0xB1, 0x1A, (byte) 0xE1};
    private static final byte[] PPTX_MAGIC = {0x50, 0x4B, 0x03, 0x04};

    private final DocFileMapper docFileMapper;
    private final ChunkMapper chunkMapper;
    private final CourseMapper courseMapper;
    private final AppProperties appProperties;
    private final ParseService parseService;
    private final IndexService indexService;

    public FileServiceImpl(DocFileMapper docFileMapper, ChunkMapper chunkMapper,
                           CourseMapper courseMapper, AppProperties appProperties,
                           ParseService parseService, IndexService indexService) {
        this.docFileMapper = docFileMapper;
        this.chunkMapper = chunkMapper;
        this.courseMapper = courseMapper;
        this.appProperties = appProperties;
        this.parseService = parseService;
        this.indexService = indexService;
    }

    @Override
    public DocFileVO upload(Long courseId, MultipartFile file) {
        log.info("uploadFile courseId={}, fileName={}, size={}", courseId,
                file == null ? null : file.getOriginalFilename(),
                file == null ? 0 : file.getSize());
        requireCourse(courseId);
        if (file == null || file.isEmpty()) {
            throw new BizException(ErrorCode.PARAM_ERROR, "文件不能为空");
        }
        String originalName = file.getOriginalFilename();
        String ext = extensionOf(originalName);
        if (!SUPPORTED_TYPES.contains(ext)) {
            throw new BizException(ErrorCode.UNSUPPORTED_TYPE, "仅支持 PDF、PPT、PPTX 文件");
        }
        if (!magicMatches(file, ext)) {
            throw new BizException(ErrorCode.UNSUPPORTED_TYPE, "文件内容与扩展名不符");
        }
        long size = file.getSize();
        AppProperties.Limits limits = appProperties.getLimits();
        if (size > limits.getMaxFileSize()) {
            throw new BizException(ErrorCode.FILE_TOO_LARGE, "单个文件不能超过 30MB");
        }
        if (docFileMapper.countByCourse(courseId) >= limits.getMaxFilesPerCourse()) {
            throw new BizException(ErrorCode.QUOTA_EXCEEDED,
                    "该课程文件数已达上限 " + limits.getMaxFilesPerCourse() + " 个");
        }
        if (docFileMapper.sumSizeByCourse(courseId) + size > limits.getMaxTotalSizePerCourse()) {
            throw new BizException(ErrorCode.QUOTA_EXCEEDED, "该课程文件总大小超过 500MB 上限");
        }

        String storedName = UUID.randomUUID() + "." + ext;
        Path dir = Paths.get(appProperties.getUploadDir(), String.valueOf(courseId));
        Path target = dir.resolve(storedName);
        try {
            Files.createDirectories(dir);
            file.transferTo(target);
        } catch (IOException e) {
            log.error("save file failed target={}", target, e);
            throw new BizException(ErrorCode.INTERNAL_ERROR, "文件保存失败");
        }

        DocFile doc = new DocFile();
        doc.setCourseId(courseId);
        doc.setOriginalName(originalName);
        doc.setStoredName(storedName);
        doc.setFileType(ext);
        doc.setFileSize(size);
        doc.setStatus("PENDING");
        doc.setProgress(0);
        doc.setStage("等待解析");
        try {
            docFileMapper.insert(doc);
        } catch (RuntimeException e) {
            deleteQuietly(target);
            throw e;
        }
        log.info("uploadFile saved id={}, storedName={}", doc.getId(), storedName);
        parseService.parse(doc.getId());
        return toVO(docFileMapper.selectById(doc.getId()));
    }

    @Override
    public List<DocFileVO> list(Long courseId) {
        log.info("listFiles courseId={}", courseId);
        requireCourse(courseId);
        return docFileMapper.selectByCourse(courseId).stream()
                .map(this::toVO)
                .toList();
    }

    @Override
    public FileStatusVO status(Long fileId) {
        log.info("getFileStatus fileId={}", fileId);
        DocFile doc = requireFile(fileId);
        FileStatusVO vo = new FileStatusVO();
        vo.setId(doc.getId());
        vo.setStatus(doc.getStatus());
        vo.setProgress(doc.getProgress());
        vo.setStage(doc.getStage());
        vo.setErrorMsg(doc.getErrorMsg());
        vo.setPageCount(doc.getPageCount());
        vo.setChunkCount(doc.getChunkCount());
        vo.setEmptyPages(doc.getEmptyPages());
        return vo;
    }

    @Override
    public void delete(Long fileId) {
        log.info("deleteFile fileId={}", fileId);
        DocFile doc = requireFile(fileId);
        chunkMapper.deleteByFile(fileId);
        docFileMapper.deleteById(fileId);
        indexService.evict(doc.getCourseId());
        Path path = Paths.get(appProperties.getUploadDir(),
                String.valueOf(doc.getCourseId()), doc.getStoredName());
        deleteQuietly(path);
    }

    @Override
    public FileContentVO content(Long fileId) {
        log.info("getFileContent fileId={}", fileId);
        DocFile doc = requireFile(fileId);
        Path path = Paths.get(appProperties.getUploadDir(),
                String.valueOf(doc.getCourseId()), doc.getStoredName());
        if (!Files.exists(path)) {
            throw new BizException(ErrorCode.NOT_FOUND, "文件不存在");
        }
        boolean inline = "pdf".equals(doc.getFileType());
        return new FileContentVO(path, contentTypeOf(doc.getFileType()), doc.getOriginalName(), inline);
    }

    private Course requireCourse(Long courseId) {
        Course course = courseMapper.selectById(courseId);
        if (course == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "课程不存在");
        }
        return course;
    }

    private DocFile requireFile(Long fileId) {
        DocFile doc = docFileMapper.selectById(fileId);
        if (doc == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "文件不存在");
        }
        return doc;
    }

    private String extensionOf(String name) {
        if (name == null) {
            return "";
        }
        int dot = name.lastIndexOf('.');
        if (dot < 0 || dot == name.length() - 1) {
            return "";
        }
        return name.substring(dot + 1).toLowerCase();
    }

    private boolean magicMatches(MultipartFile file, String ext) {
        byte[] head;
        try (InputStream in = file.getInputStream()) {
            head = in.readNBytes(8);
        } catch (IOException e) {
            throw new BizException(ErrorCode.INTERNAL_ERROR, "读取文件失败");
        }
        return switch (ext) {
            case "pdf" -> startsWith(head, PDF_MAGIC);
            case "ppt" -> startsWith(head, PPT_MAGIC);
            case "pptx" -> startsWith(head, PPTX_MAGIC);
            default -> false;
        };
    }

    private boolean startsWith(byte[] head, byte[] magic) {
        if (head.length < magic.length) {
            return false;
        }
        for (int i = 0; i < magic.length; i++) {
            if (head[i] != magic[i]) {
                return false;
            }
        }
        return true;
    }

    private String contentTypeOf(String fileType) {
        return switch (fileType) {
            case "pdf" -> "application/pdf";
            case "ppt" -> "application/vnd.ms-powerpoint";
            case "pptx" -> "application/vnd.openxmlformats-officedocument.presentationml.presentation";
            default -> "application/octet-stream";
        };
    }

    private void deleteQuietly(Path path) {
        try {
            Files.deleteIfExists(path);
        } catch (IOException e) {
            log.warn("delete file failed path={}", path, e);
        }
    }

    private DocFileVO toVO(DocFile doc) {
        DocFileVO vo = new DocFileVO();
        vo.setId(doc.getId());
        vo.setCourseId(doc.getCourseId());
        vo.setFileName(doc.getOriginalName());
        vo.setFileType(doc.getFileType());
        vo.setFileSize(doc.getFileSize());
        vo.setPageCount(doc.getPageCount());
        vo.setChunkCount(doc.getChunkCount());
        vo.setEmptyPages(doc.getEmptyPages());
        vo.setStatus(doc.getStatus());
        vo.setProgress(doc.getProgress());
        vo.setStage(doc.getStage());
        vo.setErrorMsg(doc.getErrorMsg());
        vo.setCreatedAt(doc.getCreatedAt());
        return vo;
    }

}
