
package com.nikkssy.library_management.services.helper.redis;

import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
@RequiredArgsConstructor
public class RedisScriptExecutor {

    private final StringRedisTemplate redisTemplate;

    public <T> T execute(
            RedisScript<T> script,
            List<String> keys,
            Object... args
    ) {
        return redisTemplate.execute(script, keys, args);
    }
}
