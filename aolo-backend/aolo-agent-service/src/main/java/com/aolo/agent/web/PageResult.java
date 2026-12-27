package com.aolo.agent.web;

import java.util.List;

/**
 * 分页响应结构（与前端约定的 list/total 口径一致）。
 */
public record PageResult<T>(List<T> list, long total, int pageNum, int pageSize) {

    public static <T> PageResult<T> of(List<T> list, long total, int pageNum, int pageSize) {
        return new PageResult<>(list, total, pageNum, pageSize);
    }
}
