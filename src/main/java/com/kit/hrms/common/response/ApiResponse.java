package com.kit.hrms.common.response;

/** Success body for one record or a list that is not paged. */
public record ApiResponse<T>(T data) {

    public static <T> ApiResponse<T> of(T data) {
        return new ApiResponse<>(data);
    }
}
