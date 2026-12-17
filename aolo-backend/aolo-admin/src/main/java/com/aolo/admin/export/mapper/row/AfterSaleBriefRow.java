package com.aolo.admin.export.mapper.row;

import lombok.Data;

/**
 * 子订单售后状态摘要行（Phase 3.5：BFF 只读查询，按 id 倒序取首条即最新售后）。
 */
@Data
public class AfterSaleBriefRow {

    private Long orderSubId;
    private String status;
}
