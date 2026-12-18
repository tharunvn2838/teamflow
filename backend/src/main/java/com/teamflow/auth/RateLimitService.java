package com.teamflow.auth;

import com.teamflow.common.exception.BusinessException;
import com.teamflow.common.metrics.TeamFlowMetrics;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Thread-safe sliding-window rate limiter protecting sensitive authentication endpoints.
 */
@Service
@RequiredArgsConstructor
public class RateLimitService {

    private final AuthProperties authProperties;
    private final ConcurrentHashMap<String, Deque<Instant>> buckets = new ConcurrentHashMap<>();

    @Autowired(required = false)
    private TeamFlowMetrics metrics;

    public void checkLoginLimit(String clientKey) {
        enforce("login:" + sanitizeKey(clientKey), authProperties.getRateLimit().getLoginMaxRequests());
    }

    public void checkAuthLimit(String action, String clientKey) {
        enforce(action + ":" + sanitizeKey(clientKey), authProperties.getRateLimit().getAuthMaxRequests());
    }

    private void enforce(String bucketKey, int maxRequests) {
        int windowSeconds = Math.max(1, authProperties.getRateLimit().getWindowSeconds());
        Instant now = Instant.now();
        Instant cutoff = now.minusSeconds(windowSeconds);

        Deque<Instant> timestamps = buckets.computeIfAbsent(bucketKey, ignored -> new ArrayDeque<>());
        synchronized (timestamps) {
            while (!timestamps.isEmpty() && !timestamps.peekFirst().isAfter(cutoff)) {
                timestamps.pollFirst();
            }
            if (timestamps.size() >= maxRequests) {
                if (metrics != null) {
                    metrics.incrementAuthRateLimited();
                }
                throw new BusinessException(
                        "Too many authentication attempts. Please try again later.",
                        HttpStatus.TOO_MANY_REQUESTS,
                        "RATE_LIMIT_EXCEEDED");
            }
            timestamps.addLast(now);
        }
    }

    private String sanitizeKey(String clientKey) {
        return (clientKey == null || clientKey.isBlank()) ? "unknown" : clientKey.trim();
    }
}
