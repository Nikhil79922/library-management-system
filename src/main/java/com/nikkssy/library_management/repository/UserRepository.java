package com.nikkssy.library_management.repository;

import com.nikkssy.library_management.dto.users.UserListResponse;
import com.nikkssy.library_management.entity.Users;
import com.nikkssy.library_management.entity.enums.Role;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface UserRepository extends JpaRepository<Users, Long> {

    Optional<Users> findByUsernameIgnoreCaseOrEmailIgnoreCase(
            String username,
            String email
    );

    Page<Users> findAll(Pageable pageable);

    boolean existsByRole(Role role);

    Optional<Users> findByCountryCodeAndPhone(String countryCode, String phone);

    boolean existsByCountryCodeAndPhone(String countryCode, String phone);

    @Query("""
    SELECT new com.nikkssy.library_management.dto.Users.UserListResponse(
        u.id,
        u.fullName,
        u.username,
        u.email,
        u.enabled,
        u.role
    )
    FROM Users u
    WHERE u.role = :role
    """)
    Page<UserListResponse> findAllUserList(
            @Param("role") Role role,
            Pageable pageable
    );

    Optional<Users> findByEmailIgnoreCase(String email);

    Optional<Users> findByUsernameIgnoreCase(String username);

    boolean existsByUsername(String username);


    boolean existsByEmail(String email);


    Optional<Users> findByEmail(String email);

    Optional<Users> findByUsername(String username);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
        SELECT u
        FROM Users u
        WHERE u.username = :username
        """)
    Optional<Users> findByUsernameForUpdate(String username);
}


