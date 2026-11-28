
package com.nikkssy.library_management.config.auditing;

import com.nikkssy.library_management.model.CustomUserDetails;
import org.springframework.data.domain.AuditorAware;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;

import java.util.*;

@Component
public class SpringSecurityAuditorAware
        implements AuditorAware<Long> {

    @Override
    public Optional<Long> getCurrentAuditor() {

        Authentication authentication =
                SecurityContextHolder.getContext().getAuthentication();

        if (authentication == null
                || !authentication.isAuthenticated()
                || authentication instanceof AnonymousAuthenticationToken) {
            return Optional.empty();
        }

        Object principal = authentication.getPrincipal();

        // Username/password authentication
        if (principal instanceof CustomUserDetails userDetails) {
            return Optional.of(userDetails.getUser().getId());
        }

        // JWT authentication
        if (principal instanceof Jwt jwt) {
            Number userId = jwt.getClaim("userId");

            return Optional.ofNullable(userId)
                    .map(Number::longValue);
        }

        return Optional.empty();
    }
}
//class Employee {
//    private String name;
//    private String department;
//    private int salary;
//
//    public String getName() {
//        return name;
//    }
//
//    public void setName(String name) {
//        this.name = name;
//    }
//
//    public String getDepartment() {
//        return department;
//    }
//
//    public void setDepartment(String department) {
//        this.department = department;
//    }
//
//    public int getSalary() {
//        return salary;
//    }
//
//    public void setSalary(int salary) {
//        this.salary = salary;
//    }
//
//    // Constructor, getters
//    public Employee(String name, String department, int salary) {}
//
//}