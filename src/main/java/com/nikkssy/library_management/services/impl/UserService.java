package com.nikkssy.library_management.services.impl;

import com.nikkssy.library_management.dto.users.UserListResponse;
import com.nikkssy.library_management.dto.users.UserResponse;
import com.nikkssy.library_management.dto.commonRes.PageResponse;
import org.springframework.data.domain.Pageable;

public interface UserService {

    UserResponse getCurrentUser(Long userId);

    PageResponse<UserListResponse> getAllUsers(Pageable pageable);

    void disableUser(Long userId);

    void enableUser(Long userId);

}
