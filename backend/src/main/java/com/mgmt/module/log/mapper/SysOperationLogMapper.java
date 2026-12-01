package com.mgmt.module.log.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.mgmt.module.log.entity.SysOperationLog;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

public interface SysOperationLogMapper extends BaseMapper<SysOperationLog> {

    /**
     * 近 7 天操作日志按模块聚合并限制数量，用于仪表盘分布图。
     */
    @Select("""
            SELECT module AS name, COUNT(*) AS cnt
            FROM sys_operation_log
            WHERE create_time >= #{start}
            GROUP BY module
            ORDER BY cnt DESC
            LIMIT 6
            """)
    List<Map<String, Object>> countByModule(@Param("start") LocalDateTime start);

    /**
     * 近 7 天每日操作次数及成功数量，用于仪表盘趋势图。
     * 只返回有数据的日期，缺失日期在 Service 里补 0。
     */
    @Select("""
            SELECT DATE(create_time) AS day,
                   COUNT(*) AS total,
                   SUM(CASE WHEN success = 1 THEN 1 ELSE 0 END) AS successCnt
            FROM sys_operation_log
            WHERE create_time >= #{start}
            GROUP BY DATE(create_time)
            ORDER BY day
            """)
    List<Map<String, Object>> countOperationByDay(@Param("start") LocalDateTime start);

    /**
     * 日志中出现过的业务模块，用于前端模块筛选下拉。
     */
    @Select("SELECT DISTINCT module FROM sys_operation_log ORDER BY module")
    List<String> listModules();

    /**
     * 分批删除过期日志。带上 LIMIT 后，InnoDB 命中 create_time 索引扫到足够行数就停止，
     * 不会一次锁住整张表；没有 ORDER BY 也能工作，排序反而会让索引利用变差。
     */
    @Delete("DELETE FROM sys_operation_log WHERE create_time < #{before} LIMIT #{batchSize}")
    int deleteBefore(@Param("before") LocalDateTime before, @Param("batchSize") int batchSize);
}
