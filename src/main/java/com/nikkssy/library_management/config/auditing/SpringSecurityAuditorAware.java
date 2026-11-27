
package com.nikkssy.library_management.config.auditing;

import com.nikkssy.library_management.model.CustomUserDetails;
import io.prometheus.metrics.model.registry.Collector;
import jakarta.persistence.criteria.CriteriaBuilder;
import org.springframework.data.domain.AuditorAware;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

import java.util.*;
import java.util.stream.Collectors;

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

        if (principal instanceof CustomUserDetails userDetails) {
            return Optional.of(userDetails.getUser().getId());
        }

        List<Employee> employees = List.of(
                new Employee("Amit", "IT", 70000),
                new Employee("Rahul", "HR", 50000),
                new Employee("Priya", "IT", 90000),
                new Employee("Sneha", "HR", 90000),
                new Employee("Vikram", "Finance", 80000)
        );
        Map<String, Optional<Integer>> maxMap  = employees.stream()
                        .collect(Collectors.groupingBy(
                        x-> x.getDepartment(),
                                Collectors.mapping(
                                        Employee::getSalary,
                                        Collectors.maxBy(Comparator.naturalOrder())
                                )

                        ));

        Map<String, Optional<Integer>> minMap  = employees.stream()
                .collect(Collectors.groupingBy(
                        x-> x.getDepartment(),
                        Collectors.mapping(
                                Employee::getSalary,
                                Collectors.minBy(Comparator.naturalOrder())
                        )
                ));
        Map<String, Integer> diffMap  = employees.stream()
                .collect(Collectors.toMap(
                        x-> x.getDepartment(),
                      x -> maxMap.get(x.getDepartment()).orElse(0) -  minMap.get(x.getDepartment()).orElse(0)
                ));

        return Optional.empty();
    }
}

class Employee {
    private String name;
    private String department;
    private int salary;

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getDepartment() {
        return department;
    }

    public void setDepartment(String department) {
        this.department = department;
    }

    public int getSalary() {
        return salary;
    }

    public void setSalary(int salary) {
        this.salary = salary;
    }

    // Constructor, getters
    public Employee(String name, String department, int salary) {}

}