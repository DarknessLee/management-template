package com.mgmt.module.user.dto;

import jakarta.validation.constraints.NotEmpty;
import lombok.Data;

import java.util.List;

@Data
public class UserBatchDeptRequest {

    @NotEmpty(message = "请选择用户")
    private List<Long> ids;

    /** 目标部门，0 或空表示清空部门 */
    private Long deptId;
}
