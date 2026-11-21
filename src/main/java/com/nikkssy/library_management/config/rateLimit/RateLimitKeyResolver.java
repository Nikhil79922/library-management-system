
package com.nikkssy.library_management.config.rateLimit;

import org.springframework.stereotype.Component;

@Component
public class RateLimitKeyResolver {

    private static final String KEY_PREFIX = "rate-limit:";

    public String resolve(String policyName, String identifier) {
        return KEY_PREFIX + policyName + ":" + identifier;
    }

    public String resolveUser(String policyName, Long userId) {
        return resolve(policyName, "user:" + userId);
    }

    public String resolveIp(String policyName, String ipAddress) {
        return resolve(policyName, "ip:" + ipAddress);
    }
}
