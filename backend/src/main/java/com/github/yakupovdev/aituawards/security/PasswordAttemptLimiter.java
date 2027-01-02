package com.github.yakupovdev.aituawards.security;

import com.github.yakupovdev.aituawards.exception.TooManyRequestsException;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.HashMap;
import java.util.Map;

@Component
public class PasswordAttemptLimiter {

    private static final int ACCOUNT_LIMIT = 10;
    private static final int SOURCE_LIMIT = 60;
    private static final int MAX_KEYS = 50_000;
    private static final long CLEANUP_INTERVAL_NANOS = Duration.ofSeconds(30).toNanos();
    private static final long WINDOW_NANOS = Duration.ofMinutes(5).toNanos();

    private final Map<String, Window> accounts = new HashMap<>();
    private final Map<String, Window> sources = new HashMap<>();
    private long lastCleanup = System.nanoTime();

    public synchronized void check(String account, String source) {
        long now = System.nanoTime();
        if (now - lastCleanup >= CLEANUP_INTERVAL_NANOS) {
            removeExpired(accounts, now);
            removeExpired(sources, now);
            lastCleanup = now;
        }
        recordAttempt(sources, source, SOURCE_LIMIT, now);
        recordAttempt(accounts, account, ACCOUNT_LIMIT, now);
    }

    private void recordAttempt(Map<String, Window> windows, String key, int limit, long now) {
        Window window = windows.get(key);
        if (window == null && windows.size() >= MAX_KEYS) {
            throw limited();
        }
        if (window == null || window.isExpired(now)) {
            window = new Window(now);
            windows.put(key, window);
        }
        if (window.attempts >= limit) {
            throw limited();
        }
        window.attempts++;
    }

    private void removeExpired(Map<String, Window> windows, long now) {
        windows.values().removeIf(window -> window.isExpired(now));
    }

    private TooManyRequestsException limited() {
        return new TooManyRequestsException("Too many password attempts. Try again in a few minutes.");
    }

    private static class Window {
        private final long startedAt;
        private int attempts;

        Window(long startedAt) {
            this.startedAt = startedAt;
        }

        boolean isExpired(long now) {
            return now - startedAt >= WINDOW_NANOS;
        }
    }
}
