package com.roomtherapy.backend.global.security.ratelimit;

import com.roomtherapy.backend.global.error.BusinessException;
import com.roomtherapy.backend.global.error.ErrorCode;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;

/**
 * Redis 원자적 카운터(INCR + EXPIRE) 기반의 슬라이딩/고정 윈도우 Rate Limiter
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class RateLimitService {

    private final RedisTemplate<String, Object> redisTemplate;

    public void checkRateLimit(String key, int maxRequests, Duration window) {
        Long count = redisTemplate.opsForValue().increment(key);
        if (count != null && count == 1L) {
            redisTemplate.expire(key, window);
        }
        if (count != null && count > maxRequests) {
            log.warn("Rate Limit 초과 차단 - key={}, count={}, limit={}", key, count, maxRequests);
            throw new BusinessException(ErrorCode.TOO_MANY_REQUESTS);
        }
    }
}
