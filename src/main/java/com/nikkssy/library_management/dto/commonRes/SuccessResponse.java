package com.nikkssy.library_management.dto.commonRes;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.LocalDateTime;

public record SuccessResponse<T>(

        @Schema(description = "Whether the operation succeeded")
        boolean success,

        @Schema(description = "Response message")
        String message,

        @Schema(description = "Response payload")
        T data,

        @Schema(description = "Response timestamp")
        LocalDateTime timestamp,

        @Schema(description = "HTTP status code")
        int statusCode
) {}
