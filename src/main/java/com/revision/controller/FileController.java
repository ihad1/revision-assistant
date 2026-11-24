package com.revision.controller;

import com.revision.common.BizException;
import com.revision.common.ErrorCode;
import com.revision.common.Result;
import com.revision.pojo.vo.DocFileVO;
import com.revision.pojo.vo.FileContentVO;
import com.revision.pojo.vo.FileStatusVO;
import com.revision.service.FileService;
import org.springframework.core.io.FileSystemResource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.nio.charset.StandardCharsets;
import java.util.List;

@RestController
@RequestMapping("/api")
public class FileController {

    private final FileService fileService;

    public FileController(FileService fileService) {
        this.fileService = fileService;
    }

    @PostMapping("/courses/{id}/files")
    public Result<DocFileVO> upload(@PathVariable Long id, @RequestPart("file") MultipartFile file) {
        return Result.ok(fileService.upload(id, file));
    }

    @GetMapping("/courses/{id}/files")
    public Result<List<DocFileVO>> list(@PathVariable Long id) {
        return Result.ok(fileService.list(id));
    }

    @GetMapping("/files/{id}/status")
    public Result<FileStatusVO> status(@PathVariable Long id) {
        return Result.ok(fileService.status(id));
    }

    @DeleteMapping("/files/{id}")
    public Result<Void> delete(@PathVariable Long id) {
        fileService.delete(id);
        return Result.ok();
    }

    @GetMapping("/files/{id}/content")
    public ResponseEntity<?> content(@PathVariable Long id) {
        FileContentVO vo;
        try {
            vo = fileService.content(id);
        } catch (BizException e) {
            if (e.getCode() == ErrorCode.NOT_FOUND.getCode()) {
                return ResponseEntity.status(HttpStatus.NOT_FOUND)
                        .contentType(new MediaType("text", "plain", StandardCharsets.UTF_8))
                        .body(e.getMessage());
            }
            throw e;
        }
        ContentDisposition disposition = (vo.isInline()
                ? ContentDisposition.inline()
                : ContentDisposition.attachment())
                .filename(vo.getFileName(), StandardCharsets.UTF_8)
                .build();
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
                .contentType(MediaType.parseMediaType(vo.getContentType()))
                .body(new FileSystemResource(vo.getPath()));
    }

}
