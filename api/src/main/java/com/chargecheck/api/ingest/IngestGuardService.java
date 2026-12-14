package com.chargecheck.api.ingest;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

/**
 * Handles API key authentication, Redis per-key rate limiting, and fast eventId deduplication.
 */
@Service
public class IngestGuardService {

    private static final String DEDUP_PREFIX = "ingest:dedup:";
    private static final String RATE_LIMIT_PREFIX = "ingest:ratelimit:";

    private final IngestProperties properties;
    private final StringRedisTemplate redisTemplate;

    public IngestGuardService(IngestProperties properties, StringRedisTemplate redisTemplate) {
        this.properties = properties;
        this.redisTemplate = redisTemplate;
    }

    public void authenticate(String apiKey) {
        if (apiKey == null || apiKey.isBlank() || properties.apiKeys() == null
                || !properties.apiKeys().contains(apiKey)) {
            throw new IngestException(HttpStatus.UNAUTHORIZED, "Missing or invalid X-API-Key");
        }
    }

    public void enforceRateLimit(String apiKey) {
        String key = RATE_LIMIT_PREFIX + sha256Hex(apiKey);
        Long count = redisTemplate.opsForValue().increment(key);
        if (count != null && count == 1L) {
            redisTemplate.expire(key, properties.rateLimitWindow());
        }
        if (count != null && count > properties.rateLimitPerWindow()) {
            long retryAfter = Math.max(1L, properties.rateLimitWindow().toSeconds());
            throw new IngestException(HttpStatus.TOO_MANY_REQUESTS, "Rate limit exceeded", retryAfter, null);
        }
    }

    public boolean claimEventId(String eventId) {
        Boolean acquired = redisTemplate.opsForValue()
                .setIfAbsent(DEDUP_PREFIX + eventId, "1", properties.dedupTtl());
        return Boolean.TRUE.equals(acquired);
    }

    public void releaseEventId(String eventId) {
        redisTemplate.delete(DEDUP_PREFIX + eventId);
    }

    private static String sha256Hex(String value) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 unavailable", ex);
        }
    }
}
