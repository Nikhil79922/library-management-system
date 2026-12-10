package com.nikkssy.library_management.dto.users;

import com.nikkssy.library_management.entity.enums.Role;

public record UserListResponse(
        Long id,
        String fullName,
        String username,
        String email,
        Boolean enabled,
        Role role
) {}
