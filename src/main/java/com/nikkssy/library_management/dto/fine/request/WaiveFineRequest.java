package com.nikkssy.library_management.dto.fine.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

@Schema(description = "Why a fine is being waived")
public record WaiveFineRequest(

        @Schema(description = "Kept on the fine for audit. Only admins see it", example = "Member was in hospital")
        @NotBlank(message = "Reason is required")
        @Size(max = 500, message = "Reason cannot exceed 500 characters")
        String reason
) {}
