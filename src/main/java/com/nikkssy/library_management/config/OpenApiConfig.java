
package com.nikkssy.library_management.config;

import io.swagger.v3.oas.annotations.OpenAPIDefinition;
import io.swagger.v3.oas.annotations.enums.SecuritySchemeType;
import io.swagger.v3.oas.annotations.info.Contact;
import io.swagger.v3.oas.annotations.info.Info;
import io.swagger.v3.oas.annotations.security.SecurityScheme;
import io.swagger.v3.oas.annotations.servers.Server;

import org.springdoc.core.models.GroupedOpenApi;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@OpenAPIDefinition(
        info = @Info(
                title = "Library Management API",
                version = "1.0",
                description = "REST APIs for the Library Management System.",
                contact = @Contact(
                        name = "Library Team",
                        email = "support@example.com"
                )
        ),
        servers = {
                @Server(
                        url = "http://localhost:8081",
                        description = "Local Development"
                )
        }
)
@SecurityScheme(
        name = "bearerAuth",
        type = SecuritySchemeType.HTTP,
        scheme = "bearer",
        bearerFormat = "JWT",
        description = "Paste your access token without the Bearer prefix."
)
public class OpenApiConfig {

        private static final String BASE =
                "com.nikkssy.library_management.controllers.";

        /*
         * AUTHENTICATION
         */

        @Bean
        public GroupedOpenApi userAuthApi() {
                return GroupedOpenApi.builder()
                        .group("user-auth")
                        .displayName("User Authentication")
                        .packagesToScan(BASE + "authController")
                        .pathsToMatch("/api/auth/**")
                        .build();
        }

        @Bean
        public GroupedOpenApi adminAuthApi() {
                return GroupedOpenApi.builder()
                        .group("admin-auth")
                        .displayName("Admin Authentication")
                        .packagesToScan(BASE + "authController")
                        .pathsToMatch("/api/admin/auth/**")
                        .build();
        }

        /*
         * BOOK MANAGEMENT
         */

        @Bean
        public GroupedOpenApi publicBooksApi() {
                return GroupedOpenApi.builder()
                        .group("public-books")
                        .displayName("Public - Books")
                        .packagesToScan(BASE + "bookController")
                        .pathsToMatch("/api/books/**")
                        .build();
        }

        @Bean
        public GroupedOpenApi adminBooksApi() {
                return GroupedOpenApi.builder()
                        .group("admin-books")
                        .displayName("Admin - Books")
                        .packagesToScan(BASE + "bookController")
                        .pathsToMatch("/api/admin/books/**")
                        .build();
        }

        /*
         * GENRE MANAGEMENT
         */

        @Bean
        public GroupedOpenApi publicGenresApi() {
                return GroupedOpenApi.builder()
                        .group("public-genres")
                        .displayName("Public - Genres")
                        .packagesToScan(BASE + "genreController")
                        .pathsToMatch("/api/genres/**")
                        .build();
        }

        @Bean
        public GroupedOpenApi adminGenresApi() {
                return GroupedOpenApi.builder()
                        .group("admin-genres")
                        .displayName("Admin - Genres")
                        .packagesToScan(BASE + "genreController")
                        .pathsToMatch("/api/admin/genres/**")
                        .build();
        }

        /*
         * SUBSCRIPTION PLAN MANAGEMENT
         */

        @Bean
        public GroupedOpenApi publicSubscriptionPlansApi() {
                return GroupedOpenApi.builder()
                        .group("public-subscription-plans")
                        .displayName("Public - Subscription Plans")
                        .packagesToScan(BASE + "subscriptionPlanController")
                        .pathsToMatch("/api/subscription-plans/**")
                        .build();
        }

        @Bean
        public GroupedOpenApi adminSubscriptionPlansApi() {
                return GroupedOpenApi.builder()
                        .group("admin-subscription-plans")
                        .displayName("Admin - Subscription Plans")
                        .packagesToScan(BASE + "subscriptionPlanController")
                        .pathsToMatch("/api/admin/subscription-plans/**")
                        .build();
        }

        /*
         * USER MANAGEMENT
         */

        @Bean
        public GroupedOpenApi usersApi() {
                return GroupedOpenApi.builder()
                        .group("admin-users")
                        .displayName("Admin - User Management")
                        .pathsToMatch("/api/admin/users/**")
                        .build();
        }
}
