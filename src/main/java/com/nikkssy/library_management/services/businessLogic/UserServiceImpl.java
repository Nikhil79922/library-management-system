package com.nikkssy.library_management.services.businessLogic;

import com.nikkssy.library_management.dto.Users.UserListResponse;
import com.nikkssy.library_management.dto.Users.UserResponse;
import com.nikkssy.library_management.dto.commonRes.PageResponse;
import com.nikkssy.library_management.entity.Users;
import com.nikkssy.library_management.entity.enums.Role;
import com.nikkssy.library_management.exception.NotFoundException;
import com.nikkssy.library_management.exception.UserStatusException;
import com.nikkssy.library_management.mapper.UserMapper;
import com.nikkssy.library_management.repository.UserRepository;
import com.nikkssy.library_management.services.impl.UserService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class UserServiceImpl implements UserService {

    private final UserRepository userRepository;
    private final UserMapper userMapper;

    @Override
    public UserResponse getCurrentUser(Long userId) {
       Users userDetails= userRepository.findById(userId).orElseThrow(
                () -> new NotFoundException("User not found with userId: " + userId)
        );
       return userMapper.toResponse(userDetails);
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<UserListResponse> getAllUsers(Pageable pageable) {
        Page<UserListResponse> users =
                userRepository.findAllUserList(Role.USER,pageable);

        return PageResponse.from(users);
    }
    @Override
    @Transactional
    public void disableUser(Long userId) {

        Users user = userRepository.findById(userId)
                .orElseThrow(() ->
                        new NotFoundException("User not found with id: " + userId)
                );

        if (!user.getEnabled()) {
            throw new UserStatusException("User is already disabled");
        }

        user.setEnabled(false);
    }

    @Override
    @Transactional
    public void enableUser(Long userId) {

        Users user = userRepository.findById(userId)
                .orElseThrow(() ->
                        new NotFoundException("User not found with id: " + userId)
                );

        if (user.getEnabled()) {
            throw new UserStatusException("User is already enabled");
        }

        user.setEnabled(true);
    }
}
