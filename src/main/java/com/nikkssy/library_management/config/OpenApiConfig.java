package com.nikkssy.library_management.config;

import io.swagger.v3.oas.annotations.OpenAPIDefinition;
import io.swagger.v3.oas.annotations.enums.SecuritySchemeType;
import io.swagger.v3.oas.annotations.info.Contact;
import io.swagger.v3.oas.annotations.info.Info;
import io.swagger.v3.oas.annotations.security.SecurityScheme;
import io.swagger.v3.oas.annotations.servers.Server;
import io.swagger.v3.oas.models.tags.Tag;

import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Single OpenAPI document. Endpoints are grouped into sidebar modules by URL prefix,
 * so controllers need no @Tag annotations. Add a row to MODULES to add a module.
 */
@Configuration
@OpenAPIDefinition(
        info = @Info(
                title = "Library Management API",
                version = "1.0",
                description = "REST APIs for the Library Management System. "
                        + "Authorize with a JWT access token to call protected endpoints.",
                contact = @Contact(name = "Library Team", email = "support@example.com")
        ),
        servers = @Server(url = "http://localhost:8081", description = "Local Development")
)
@SecurityScheme(
        name = "bearerAuth",
        type = SecuritySchemeType.HTTP,
        scheme = "bearer",
        bearerFormat = "JWT",
        description = "Paste your access token without the Bearer prefix."
)
public class OpenApiConfig {

        private record Module(String group, String tag, String description, String prefix) {}

        // Order here = order in the sidebar. Two sections, one level of modules each.
        private static final String MEMBER = "Member API";
        private static final String ADMIN = "Admin API";

        private static final List<Module> MODULES = List.of(
                new Module(MEMBER, "Authentication", "Sign up, log in and refresh tokens.", "/api/auth"),
                new Module(MEMBER, "Books", "Browse and search the catalogue.", "/api/books"),
                new Module(MEMBER, "Genres", "List available genres.", "/api/genres"),
                new Module(MEMBER, "Plans", "View subscription plans.", "/api/subscription-plans"),
                new Module(MEMBER, "My Subscription", "Manage your own subscription.", "/api/subscriptions"),

                new Module(ADMIN, "Admin Login", "Administrator authentication.", "/api/admin/auth"),
                new Module(ADMIN, "Manage Books", "Create, update and remove books.", "/api/admin/books"),
                new Module(ADMIN, "Manage Genres", "Maintain genres.", "/api/admin/genres"),
                new Module(ADMIN, "Manage Plans", "Maintain subscription plans.", "/api/admin/subscription-plans"),
                new Module(ADMIN, "Manage Subscriptions", "Administer user subscriptions.", "/api/admin/subscriptions"),
                new Module(ADMIN, "Manage Users", "Administer user accounts.", "/api/admin/users")
        );

        @Bean
        public OpenApiCustomizer moduleCustomizer() {
                return openApi -> {
                        if (openApi.getPaths() != null) {
                                openApi.getPaths().forEach((path, item) ->
                                        item.readOperations().forEach(op ->
                                                MODULES.stream()
                                                        .filter(m -> path.equals(m.prefix()) || path.startsWith(m.prefix() + "/"))
                                                        .findFirst()
                                                        .ifPresent(m -> op.setTags(List.of(m.tag())))));
                        }

                        List<Tag> tags = new ArrayList<>();
                        Map<String, List<String>> groups = new LinkedHashMap<>();
                        for (Module m : MODULES) {
                                tags.add(new Tag().name(m.tag()).description(m.description()));
                                groups.computeIfAbsent(m.group(), g -> new ArrayList<>()).add(m.tag());
                        }
                        openApi.setTags(tags);

                        // Scalar renders x-tagGroups as top-level sections in the left sidebar.
                        List<Map<String, Object>> tagGroups = new ArrayList<>();
                        groups.forEach((name, groupTags) -> tagGroups.add(Map.of("name", name, "tags", groupTags)));
                        openApi.addExtension("x-tagGroups", tagGroups);
                };
        }
}