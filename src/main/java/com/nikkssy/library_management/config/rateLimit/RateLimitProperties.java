package com.nikkssy.library_management.config.rateLimit;

import com.nikkssy.library_management.dto.ratelimit.RateLimitPolicy;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.Map;

@ConfigurationProperties(prefix = "app.rate-limit")
public record RateLimitProperties(
        Map<String, RateLimitPolicy> policies
) {
}