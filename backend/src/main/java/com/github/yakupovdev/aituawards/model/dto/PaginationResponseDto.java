package com.github.yakupovdev.aituawards.model.dto;

import org.springframework.data.domain.Page;

import java.util.List;
import java.util.function.Function;

public record PaginationResponseDto<T>(
        List<T> data,
        PageInfo pagination
) {

    public static <T> PaginationResponseDto<T> from(Page<T> page) {
        return new PaginationResponseDto<>(
                page.getContent(),
                new PageInfo(page.getNumber(), page.getSize(), page.getTotalElements(), page.getTotalPages())
        );
    }

    public static <S, T> PaginationResponseDto<T> from(Page<S> page, Function<? super S, ? extends T> mapper) {
        return from(page.map(mapper));
    }

    public record PageInfo(
            int page,
            int size,
            long totalElements,
            int totalPages
    ) {
    }
}
