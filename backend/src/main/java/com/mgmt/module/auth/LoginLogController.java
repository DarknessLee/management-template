package com.mgmt.module.auth;

import com.mgmt.common.BizException;
import com.mgmt.common.I18n;
import com.mgmt.common.PageResult;
import com.mgmt.common.Result;
import com.mgmt.module.auth.dto.LoginLogStatsVO;
import com.mgmt.module.auth.dto.LoginSecurityVO;
import com.mgmt.module.auth.dto.LoginTrendVO;
import com.mgmt.module.auth.entity.LoginLog;
import com.mgmt.security.OperationLog;
import com.mgmt.security.RequirePermission;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 登录日志只读接口，与操作日志共用 logs:view 权限。
 */
@RestController
@RequestMapping("/login-logs")
@Tag(name = "登录日志", description = "用户登录记录的查询")
@RequiredArgsConstructor
public class LoginLogController {

    private final LoginLogService loginLogService;
    private final LoginLogExcelService loginLogExcelService;

    @GetMapping("/export")
    @RequirePermission("logs:view")
    @OperationLog(module = "登录日志", action = "导出日志")
    public ResponseEntity<byte[]> export(
            @RequestParam(required = false) String username,
            @RequestParam(required = false) Integer success,
            @RequestParam(required = false) @DateTimeFormat(pattern = "yyyy-MM-dd HH:mm:ss") LocalDateTime startTime,
            @RequestParam(required = false) @DateTimeFormat(pattern = "yyyy-MM-dd HH:mm:ss") LocalDateTime endTime) {
        byte[] data = loginLogExcelService.export(username, success, startTime, endTime);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=\"login-logs-" + LocalDate.now() + ".xlsx\"")
                .contentType(MediaType.parseMediaType(
                        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .body(data);
    }

    /**
     * 手动清理指定时间之前的登录日志，分批删除，返回删除条数。
     */
    @DeleteMapping("/clean")
    @RequirePermission("logs:clean")
    @OperationLog(module = "登录日志", action = "清理日志")
    public Result<Integer> clean(
            @RequestParam @DateTimeFormat(pattern = "yyyy-MM-dd HH:mm:ss") LocalDateTime before) {
        if (before.isAfter(LocalDateTime.now())) {
            throw new BizException(I18n.get("log.cleanTimeFuture"));
        }
        return Result.ok(loginLogService.deleteBefore(before, 1000));
    }

    @GetMapping
    @RequirePermission("logs:view")
    public Result<PageResult<LoginLog>> page(
            @RequestParam(defaultValue = "1") long page,
            @RequestParam(defaultValue = "10") long size,
            @RequestParam(required = false) String username,
            @RequestParam(required = false) Integer success,
            @RequestParam(required = false) @DateTimeFormat(pattern = "yyyy-MM-dd HH:mm:ss") LocalDateTime startTime,
            @RequestParam(required = false) @DateTimeFormat(pattern = "yyyy-MM-dd HH:mm:ss") LocalDateTime endTime) {
        return Result.ok(loginLogService.page(page, size, username, success, startTime, endTime));
    }

    @GetMapping("/security")
    @RequirePermission("logs:view")
    public Result<LoginSecurityVO> security() {
        return Result.ok(loginLogService.security());
    }

    @GetMapping("/stats")
    @RequirePermission("logs:view")
    public Result<LoginLogStatsVO> stats() {
        return Result.ok(loginLogService.stats());
    }

    /**
     * 近 N 天每日登录成功/失败次数，供登录日志趋势图使用。
     */
    @GetMapping("/trend")
    @RequirePermission("logs:view")
    public Result<List<LoginTrendVO>> trend(@RequestParam(defaultValue = "7") int days) {
        return Result.ok(loginLogService.trend(days));
    }

    @PostMapping("/unlock")
    @RequirePermission("logs:unlock")
    @OperationLog(module = "登录日志", action = "解锁账号")
    public Result<Long> unlock(@RequestParam String username) {
        return Result.ok(loginLogService.unlock(username));
    }
}
