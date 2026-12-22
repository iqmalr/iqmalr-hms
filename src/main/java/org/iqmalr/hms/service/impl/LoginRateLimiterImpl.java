package org.iqmalr.hms.service.impl;

import org.iqmalr.hms.service.LoginRateLimiter;
import org.iqmalr.hms.constant.Constant;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

import java.time.Duration;

// shortcut: keyed by remote address, so behind a reverse proxy configure forwarded-headers handling or all clients share one bucket.
@Component
@RequiredArgsConstructor
public class LoginRateLimiterImpl implements LoginRateLimiter {
    private final StringRedisTemplate redis;

    @Override
    public void checkAllowed(String ip) {
        String value = redis.opsForValue().get(Constant.LOGIN_FAIL_KEY_PREFIX + ip);
        if (value != null && Long.parseLong(value) >= Constant.LOGIN_MAX_FAILURES) {
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, Constant.TOO_MANY_LOGIN);
        }
    }

    @Override
    public void recordFailure(String ip) {
        String key = Constant.LOGIN_FAIL_KEY_PREFIX + ip;
        Long count = redis.opsForValue().increment(key);
        if (count != null && count == 1) {
            redis.expire(key, Duration.ofSeconds(Constant.LOGIN_WINDOW_SECONDS));
        }
    }
}
