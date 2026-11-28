package com.nikkssy.library_management.dto.auth.request;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;

public record ResendRegistrationOtpRequest(

        @NotBlank(message = "Email is required")
        @Email(message = "Please provide a valid email")
        String email

) {}