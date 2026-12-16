package com.aolo.notify.web;

import java.util.List;

/**
 * 分页响应（与核心单体 PageResult 字段一致：{pageNum,pageSize,total,list}）。
 */
public record PageResult<T>(long pageNum, long pageSize, long total, List<T> list) {

    public static <T> PageResult<T> of(long pageNum, long pageSize, long total, List<T> list) {
        return new PageResult<>(pageNum, pageSize, total, list);
    }
}
