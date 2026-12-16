package com.aolo.notify.web;

/**
 * 通用分页参数（与单体 PageQuery 同口径：默认 pageNum=1 / pageSize=20，pageSize 上限 100）。
 */
public class PageQuery {

    private Integer pageNum = 1;
    private Integer pageSize = 20;

    public Integer getPageNum() {
        return pageNum;
    }

    public void setPageNum(Integer pageNum) {
        this.pageNum = pageNum == null || pageNum < 1 ? 1 : pageNum;
    }

    public Integer getPageSize() {
        return pageSize;
    }

    public void setPageSize(Integer pageSize) {
        this.pageSize = pageSize == null || pageSize < 1 ? 20 : Math.min(pageSize, 100);
    }
}
