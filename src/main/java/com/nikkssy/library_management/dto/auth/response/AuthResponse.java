
package com.nikkssy.library_management.dto.auth.response;

import com.nikkssy.library_management.dto.Users.UserResponse;

public record AuthResponse(
        String accessToken,
        String tokenType,
        UserResponse user
) {}
