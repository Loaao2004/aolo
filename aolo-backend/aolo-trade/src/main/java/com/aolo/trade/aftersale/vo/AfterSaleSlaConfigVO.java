package com.aolo.trade.aftersale.vo;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 售后 SLA 阈值配置返回对象。
 */
@Data
public class AfterSaleSlaConfigVO {

    /** 预警阈值（小时）。 */
    private Integer warnHours;

    /** 超时阈值（小时）。 */
    private Integer overdueHours;

    /** 最后修改的平台账号 ID。 */
    private Long updateBy;

    private LocalDateTime updateTime;

    public static AfterSaleSlaConfigVO of(Integer warnHours, Integer overdueHours,
                                          Long updateBy, LocalDateTime updateTime) {
        AfterSaleSlaConfigVO vo = new AfterSaleSlaConfigVO();
        vo.setWarnHours(warnHours);
        vo.setOverdueHours(overdueHours);
        vo.setUpdateBy(updateBy);
        vo.setUpdateTime(updateTime);
        return vo;
    }
}
