
package com.nikkssy.library_management.config;

import io.swagger.v3.oas.annotations.OpenAPIDefinition;
import io.swagger.v3.oas.annotations.enums.SecuritySchemeType;
import io.swagger.v3.oas.annotations.info.Contact;
import io.swagger.v3.oas.annotations.info.Info;
import io.swagger.v3.oas.annotations.security.SecurityScheme;
import io.swagger.v3.oas.annotations.servers.Server;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.tags.Tag;

import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Single OpenAPI document.
 * Endpoints are grouped into sidebar modules by URL prefix.
 * Controllers do not need @Tag annotations.
 */
@Configuration
@OpenAPIDefinition(
        info = @Info(
                title = "Library Management API",
                version = "1.0",
                description = "REST APIs for the Library Management System. "
                        + "Authorize with a JWT access token to call protected endpoints.",
                contact = @Contact(
                        name = "Library Team",
                        email = "support@example.com"
                )
        ),
        servers = @Server(
                url = "http://localhost:8081",
                description = "Local Development"
        )
)
@SecurityScheme(
        name = "bearerAuth",
        type = SecuritySchemeType.HTTP,
        scheme = "bearer",
        bearerFormat = "JWT",
        description = "Paste your access token without the Bearer prefix."
)
public class OpenApiConfig {

        private record Module(
                String group,
                String tag,
                String description,
                String prefix
        ) {}

        // Sidebar groups
        private static final String MEMBER = "Member API";
        private static final String ADMIN = "Admin API";

        // Public endpoints that do not require JWT authentication
        private static final List<String> PUBLIC_PATHS = List.of(
                "/api/auth/signup",
                "/api/auth/login",
                "/api/auth/refresh-token",
                "/api/auth/logout",
                "/api/auth/forgot-password",
                "/api/auth/reset-password",
                "/api/auth/otp/email/resend",
                "/api/auth/otp/email/verify",
                "/api/auth/otp/phone/send",
                "/api/auth/otp/phone/verify",
                "/api/auth/otp/login/email/send",
                "/api/auth/otp/login/email/verify",
                "/api/auth/otp/login/phone/send",
                "/api/auth/otp/login/phone/verify",
                "/api/admin/auth/login",
                "/api/auth/registration/resume",
                "/api/admin/auth/refresh-token",
                "/api/admin/auth/logout",
                "/api/subscription-plans"
        );

        // Payment gateway webhooks authenticate through gateway signatures
        private static final List<String> PUBLIC_WEBHOOK_PATHS = List.of(
                "/api/payments/webhook/razorpay",
                "/api/payments/webhook/stripe"
        );

        private static final List<Module> MODULES = List.of(

                // ==================================
                // MEMBER API
                // ==================================

                new Module(
                        MEMBER,
                        "Authentication",
                        "Sign up, log in and refresh tokens.",
                        "/api/auth"
                ),

                new Module(
                        MEMBER,
                        "Books",
                        "Browse and search the catalogue.",
                        "/api/books"
                ),

                new Module(
                        MEMBER,
                        "Genres",
                        "List available genres.",
                        "/api/genres"
                ),

                new Module(
                        MEMBER,
                        "Plans",
                        "View subscription plans.",
                        "/api/subscription-plans"
                ),

                new Module(
                        MEMBER,
                        "My Subscription",
                        "Manage your own subscription.",
                        "/api/subscriptions"
                ),

                new Module(
                        MEMBER,
                        "Payments",
                        "Create and verify payments and receive payment gateway callbacks.",
                        "/api/payments"
                ),

                // ==================================
                // ADMIN API
                // ==================================

                new Module(
                        ADMIN,
                        "Admin Login",
                        "Administrator authentication.",
                        "/api/admin/auth"
                ),

                new Module(
                        ADMIN,
                        "Manage Books",
                        "Create, update and remove books.",
                        "/api/admin/books"
                ),

                new Module(
                        ADMIN,
                        "Manage Genres",
                        "Maintain genres.",
                        "/api/admin/genres"
                ),

                new Module(
                        ADMIN,
                        "Manage Plans",
                        "Maintain subscription plans.",
                        "/api/admin/subscription-plans"
                ),

                new Module(
                        ADMIN,
                        "Manage Subscriptions",
                        "Administer user subscriptions.",
                        "/api/admin/subscriptions"
                ),

                new Module(
                        ADMIN,
                        "Manage Users",
                        "Administer user accounts.",
                        "/api/admin/users"
                ),

                new Module(
                        ADMIN,
                        "Manage Payments",
                        "View and manage payment records.",
                        "/api/admin/payments"
                )
        );

        @Bean
        public OpenAPI openAPI() {
                return new OpenAPI()
                        .components(
                                new Components()
                                        .addSecuritySchemes(
                                                "bearerAuth",
                                                new io.swagger.v3.oas.models.security.SecurityScheme()
                                                        .type(io.swagger.v3.oas.models.security.SecurityScheme.Type.HTTP)
                                                        .scheme("bearer")
                                                        .bearerFormat("JWT")
                                        )
                        );
        }

        @Bean
        public OpenApiCustomizer moduleCustomizer() {

                return openApi -> {

                        if (openApi.getPaths() != null) {

                                openApi.getPaths().forEach((path, pathItem) -> {

                                        pathItem.readOperations().forEach(operation -> {

                                                // ==================================
                                                // AUTOMATIC TAG ASSIGNMENT
                                                // ==================================

                                                MODULES.stream()
                                                        .filter(module ->
                                                                path.equals(module.prefix())
                                                                        || path.startsWith(module.prefix() + "/")
                                                        )
                                                        .findFirst()
                                                        .ifPresent(module ->
                                                                operation.setTags(List.of(module.tag()))
                                                        );

                                                // ==================================
                                                // JWT SECURITY ASSIGNMENT
                                                // ==================================

                                                boolean publicEndpoint =
                                                        PUBLIC_PATHS.contains(path)
                                                                || PUBLIC_WEBHOOK_PATHS.contains(path);

                                                if (!publicEndpoint) {

                                                        operation.addSecurityItem(
                                                                new SecurityRequirement()
                                                                        .addList("bearerAuth")
                                                        );
                                                }
                                        });
                                });
                        }

                        // ==================================
                        // SWAGGER TAGS
                        // ==================================

                        List<Tag> tags = new ArrayList<>();

                        Map<String, List<String>> groups = new LinkedHashMap<>();

                        for (Module module : MODULES) {

                                tags.add(
                                        new Tag()
                                                .name(module.tag())
                                                .description(module.description())
                                );

                                groups.computeIfAbsent(
                                        module.group(),
                                        group -> new ArrayList<>()
                                ).add(module.tag());
                        }

                        openApi.setTags(tags);

                        // ==================================
                        // SWAGGER SIDEBAR GROUPS
                        // ==================================

                        List<Map<String, Object>> tagGroups = new ArrayList<>();

                        groups.forEach((name, groupTags) ->
                                tagGroups.add(
                                        Map.of(
                                                "name", name,
                                                "tags", groupTags
                                        )
                                )
                        );

                        openApi.addExtension("x-tagGroups", tagGroups);
                };
        }
}
