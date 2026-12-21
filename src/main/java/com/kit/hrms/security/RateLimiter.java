package com.kit.hrms.security;

import com.kit.hrms.common.exception.RateLimitedException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Component;

/** Fixed-window counters in memory. This is enough while one API instance runs. */
@Component
public class RateLimiter {

    private static final int CLEANUP_SIZE = 10_000;

    private final Map<String, Window> windows = new ConcurrentHashMap<>();
    private final Clock clock;

    public RateLimiter(Clock clock) {
        this.clock = clock;
    }

    /** @param key action and caller, for example {@code login:203.0.113.7} */
    public void check(String key, int limit, Duration period) {
        Instant now = clock.instant();
        if (windows.size() > CLEANUP_SIZE) {
            windows.values().removeIf(window -> !now.isBefore(window.endsAt()));
        }
        Window window = windows.compute(key, (ignored, current) -> current == null || !now.isBefore(current.endsAt())
                ? new Window(1, now.plus(period)) : new Window(current.count() + 1, current.endsAt()));
        if (window.count() > limit) {
            throw new RateLimitedException(Duration.between(now, window.endsAt()));
        }
    }

    private record Window(int count, Instant endsAt) {
    }
}
