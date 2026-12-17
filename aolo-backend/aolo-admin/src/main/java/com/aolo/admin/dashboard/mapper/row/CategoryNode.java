package com.aolo.admin.dashboard.mapper.row;

import lombok.Data;

/**
 * 看板/导出只读分类节点（Phase 3.4：商品域迁出后 BFF 只读聚合使用）。
 */
@Data
public class CategoryNode {

    private Long id;
    private Long parentId;
    private String name;
}
