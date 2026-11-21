
package com.nikkssy.library_management.exception;

import lombok.Getter;

@Getter
public class RateLimitExceededException extends RuntimeException {

    private final long retryAfterMillis;

    public RateLimitExceededException(long retryAfterMillis) {
        super("Rate limit exceeded. Please try again later.");
        this.retryAfterMillis = retryAfterMillis;
    }
}
