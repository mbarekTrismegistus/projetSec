package ma.enset.securitylab;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;

class LoginAttemptLimiterTest {
    @Test
    void lockExpiresAndSuccessfulLoginCanResetCounter() {
        AtomicReference<Instant> now = new AtomicReference<>(Instant.parse("2026-12-30T12:00:00Z"));
        Clock clock = new Clock() {
            @Override public ZoneId getZone() { return ZoneOffset.UTC; }
            @Override public Clock withZone(ZoneId zone) { return this; }
            @Override public Instant instant() { return now.get(); }
        };
        LoginAttemptLimiter limiter = new LoginAttemptLimiter(clock);

        for (int attempt = 0; attempt < 4; attempt++) {
            assertFalse(limiter.recordFailure("alice"));
        }
        assertTrue(limiter.recordFailure("alice"));
        assertTrue(limiter.isBlocked("alice"));
        now.set(now.get().plusSeconds(61));
        assertFalse(limiter.isBlocked("alice"));
        assertFalse(limiter.recordFailure("alice"));
        limiter.reset("alice");
        assertFalse(limiter.isBlocked("alice"));
        for (int attempt = 0; attempt < 4; attempt++) {
            assertFalse(limiter.recordFailure("alice"));
        }
        assertTrue(limiter.recordFailure("alice"));
    }
}
