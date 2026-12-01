package com.mgmt.module.auth.dto;

import lombok.Data;

/**
 * 每日登录成功/失败次数，用于登录日志趋势图。
 */
@Data
public class LoginTrendVO {

    /**
     * 日期，格式 yyyy-MM-dd。
     */
    private String date;

    private long success;

    private long failed;
}
