package com.inventory.dto;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Generic API response wrapper.
 * Written without @Builder because Lombok @Builder + generic type parameter
 * requires explicit annotation processing — static factory methods are simpler.
 */
@Getter
@Setter
@NoArgsConstructor
public class ApiResponse<T> {

    private boolean success;
    private String  message;
    private T       data;
    private long    timestamp;
    private int     status;

    private ApiResponse(boolean success, String message, T data, int status) {
        this.success   = success;
        this.message   = message;
        this.data      = data;
        this.timestamp = System.currentTimeMillis();
        this.status    = status;
    }

    public static <T> ApiResponse<T> ok(T data) {
        return new ApiResponse<>(true, "OK", data, 200);
    }

    public static <T> ApiResponse<T> ok(String message, T data) {
        return new ApiResponse<>(true, message, data, 200);
    }

    public static <T> ApiResponse<T> created(String message, T data) {
        return new ApiResponse<>(true, message, data, 201);
    }

    public static <T> ApiResponse<T> error(String message, int status) {
        return new ApiResponse<>(false, message, null, status);
    }
}
