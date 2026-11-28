package com.nikkssy.library_management.config.mailDetails;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app.mail")
public record MailProperties(
        String fromName,
        String appName,
        String appUrl,
        String supportEmail,
        String address
) {}