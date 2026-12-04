package com.aolo.common.request;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.Data;

/**
 * 通用分页参数。
 */
@Data
public class PageQuery {

    @Min(value = 1, message = "pageNum 不能小于 1")
    private Integer pageNum = 1;

    @Min(value = 1, message = "pageSize 不能小于 1")
    @Max(value = 100, message = "pageSize 不能大于 100")
    private Integer pageSize = 20;

    /**
     * 控制器使用 PageQuery 时未统一加 @Valid，这里兜底限制边界，避免超大分页。
     */
    public void setPageNum(Integer pageNum) {
        this.pageNum = pageNum == null || pageNum < 1 ? 1 : pageNum;
    }

    public void setPageSize(Integer pageSize) {
        this.pageSize = pageSize == null || pageSize < 1 ? 20 : Math.min(pageSize, 100);
    }
}
