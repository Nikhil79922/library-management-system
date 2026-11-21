
package com.nikkssy.library_management.init;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

import com.nikkssy.library_management.services.helper.ratelimit.impl.RateLimitLuaScripts;
import com.nikkssy.library_management.services.helper.redis.RedisScriptExecutor;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Component
@RequiredArgsConstructor
@Slf4j
public class RedisConnectionTest implements ApplicationRunner {

    private final StringRedisTemplate redisTemplate;
    private final RedisScriptExecutor redisScriptExecutor;

    @Override
    public void run(ApplicationArguments args) {

        redisTemplate.opsForValue().set(
                "library:redis:test",
                "connected",
                Duration.ofMinutes(1)
        );

        String result = redisTemplate.opsForValue()
                .get("library:redis:test");

        List<?> luaResults =  redisScriptExecutor.execute(
                    RateLimitLuaScripts.SLIDING_WINDOW_LOG,
                    List.of("rate-limit:test:user-1"),
                    "60000",
                    "5",
                    java.util.UUID.randomUUID().toString()
            );


        boolean allowed =
                ((Number) luaResults.get(0)).longValue() == 1;

        long attempts =
                ((Number) luaResults.get(1)).longValue();

        long remainingAttempts =
                ((Number) luaResults.get(2)).longValue();

        long retryAfterMillis =
                ((Number) luaResults.get(3)).longValue();

        log.info("Allowed: {}", allowed);
        log.info("Attempts in current window: {}", attempts);
        log.info("Remaining attempts: {}", remainingAttempts);
        log.info("Retry after: {} ms", retryAfterMillis);



        List<?> luaResults2 = redisScriptExecutor.execute(
                RateLimitLuaScripts.TOKEN_BUCKET,
                List.of("rate-limit:token-bucket:user-1"),
                "10",       // Bucket capacity
                "2",        // Refill rate: 2 tokens/second
                "1",        // Request cost
                "300000"    // Idle TTL: 5 minutes
        );

        boolean allowed2 = ((Number) luaResults2.get(0)).longValue() == 1;

        double availableTokens2 =
                ((Number) luaResults2.get(1)).doubleValue();

        long retryAfterMillis2 =
                ((Number) luaResults2.get(2)).longValue();

        System.out.println("Allowed: " + allowed2);
        System.out.println("Available tokens: " + availableTokens2);
        System.out.println("Retry after: " + retryAfterMillis2 + " ms");

        log.info("Redis connected successfully: {}", result);
    }
}
