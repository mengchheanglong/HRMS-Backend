package com.kit.hrms.common.response;

import java.util.List;
import org.springframework.data.domain.Page;

/** Success body for a paged list. */
public record PagedResponse<T>(List<T> data, PageMeta meta) {

    public static <T> PagedResponse<T> of(Page<T> page) {
        return new PagedResponse<>(page.getContent(), new PageMeta(
                page.getNumber(), page.getSize(), page.getTotalElements(), page.getTotalPages()));
    }

    public record PageMeta(int page, int size, long totalElements, int totalPages) {
    }
}
