package com.nikkssy.library_management.dto.auth.response;

import com.nikkssy.library_management.entity.enums.Role;

import java.time.Instant;

public record UserResponse(

        Long id,
        String fullName,
        String username,
        String email,
        String phone,
        String countryCode,
        String country,
        String countrySortCode,
        Boolean emailVerified,
        Boolean phoneVerified,
        Boolean enabled,
        Role role,
        Instant createdAt,
        Instant updatedAt

) {}
