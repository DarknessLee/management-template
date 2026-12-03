package com.mgmt.module.file;

import com.mgmt.common.BizException;
import com.mgmt.common.I18n;
import com.mgmt.common.PageResult;
import com.mgmt.common.Result;
import com.mgmt.module.file.dto.FileStatsVO;
import com.mgmt.module.file.dto.FileVO;
import com.mgmt.security.OperationLog;
import com.mgmt.security.RequirePermission;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.InvalidMediaTypeException;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/files")
@Tag(name = "文件管理", description = "文件的上传、下载与批量删除")
@RequiredArgsConstructor
public class FileController {

    private final FileService fileService;

    @Operation(summary = "分页查询文件列表")
    @GetMapping
    @RequirePermission("file:view")
    public Result<PageResult<FileVO>> page(@RequestParam(defaultValue = "1") long page,
                                           @RequestParam(defaultValue = "10") long size,
                                           @RequestParam(required = false) String keyword,
                                           @RequestParam(required = false) String type) {
        return Result.ok(fileService.page(page, size, keyword, type));
    }

    @Operation(summary = "文件统计")
    @GetMapping("/stats")
    @RequirePermission("file:view")
    public Result<FileStatsVO> stats() {
        return Result.ok(fileService.stats());
    }

    @Operation(summary = "上传文件")
    @PostMapping
    @RequirePermission("file:edit")
    @OperationLog(module = "文件管理", action = "上传文件")
    public Result<FileVO> upload(@RequestParam("file") MultipartFile file) {
        return Result.ok(fileService.store(file));
    }

    /**
     * 通过接口下载而不是直接暴露静态地址：文件名可带中文，且 Content-Disposition 强制附件下载。
     */
    @Operation(summary = "下载文件")
    @GetMapping("/{id}/download")
    @RequirePermission("file:view")
    public ResponseEntity<byte[]> download(@PathVariable Long id) {
        FileService.FileDownload download = fileService.download(id);
        ContentDisposition disposition = ContentDisposition.attachment()
                .filename(download.filename(), StandardCharsets.UTF_8)
                .build();
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
                .contentType(mediaTypeOf(download.contentType()))
                .body(download.content());
    }

    /**
     * 在线预览：与下载使用同一份文件内容，但 Content-Disposition 为 inline，
     * 浏览器可直接渲染图片或 PDF。
     */
    @GetMapping("/{id}/preview")
    @RequirePermission("file:view")
    public ResponseEntity<byte[]> preview(@PathVariable Long id) {
        FileService.FileDownload download = fileService.download(id);
        ContentDisposition disposition = ContentDisposition.inline()
                .filename(download.filename(), StandardCharsets.UTF_8)
                .build();
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
                .contentType(mediaTypeOf(download.contentType()))
                .body(download.content());
    }

    /**
     * 批量打包下载：流式写出 zip，避免多个大文件同时读入内存。
     */
    @Operation(summary = "批量打包下载文件")
    @GetMapping("/batch-download")
    @RequirePermission("file:view")
    @OperationLog(module = "文件管理", action = "批量下载文件")
    public ResponseEntity<StreamingResponseBody> downloadBatch(@RequestParam List<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            throw new BizException(400, I18n.get("file.downloadRequired"));
        }
        ContentDisposition disposition = ContentDisposition.attachment()
                .filename("files-" + LocalDate.now() + ".zip", StandardCharsets.UTF_8)
                .build();
        StreamingResponseBody body = outputStream -> fileService.writeZip(ids, outputStream);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
                .contentType(MediaType.parseMediaType("application/zip"))
                .body(body);
    }

    @Operation(summary = "批量删除文件")
    @DeleteMapping("/batch")
    @RequirePermission("file:edit")
    @OperationLog(module = "文件管理", action = "批量删除文件")
    public Result<Void> deleteBatch(@RequestBody List<Long> ids) {
        fileService.deleteBatch(ids);
        return Result.ok();
    }

    @DeleteMapping("/{id}")
    @RequirePermission("file:edit")
    @OperationLog(module = "文件管理", action = "删除文件")
    public Result<Void> delete(@PathVariable Long id) {
        fileService.delete(id);
        return Result.ok();
    }

    /**
     * MIME 来自客户端，可能不是合法格式；解析失败时退回二进制流，避免下载接口 500。
     */
    private MediaType mediaTypeOf(String contentType) {
        try {
            return MediaType.parseMediaType(contentType);
        } catch (InvalidMediaTypeException e) {
            return MediaType.APPLICATION_OCTET_STREAM;
        }
    }
}
