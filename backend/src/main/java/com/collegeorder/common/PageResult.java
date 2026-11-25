package com.collegeorder.common;

import java.util.List;
import java.util.function.Function;
import org.springframework.data.domain.Page;

/**
 * 分页结果。对外不直接暴露 Spring Data 的 Page 结构。
 */
public record PageResult<T>(List<T> items, long total, int page, int size) {

    public static <E, T> PageResult<T> of(Page<E> page, Function<E, T> mapper) {
        return new PageResult<>(
                page.getContent().stream().map(mapper).toList(),
                page.getTotalElements(),
                page.getNumber() + 1,
                page.getSize());
    }

    /**
     * 已经批量装配好视图时用这个重载：让调用方一次查完关联数据，
     * 而不是在 mapper 里逐条查询（列表接口的 N+1 大多出在这里）。
     */
    public static <T> PageResult<T> of(Page<?> page, List<T> items) {
        return new PageResult<>(items, page.getTotalElements(), page.getNumber() + 1, page.getSize());
    }
}
