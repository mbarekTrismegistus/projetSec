package ma.enset.securitylab;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Component;

@Component
public class LoginAttemptLimiter {
    static final int MAX_FAILURES = 5;
    static final Duration WINDOW = Duration.ofMinutes(5);
    static final Duration LOCK_DURATION = Duration.ofMinutes(1);

    private final Clock clock;
    private final ConcurrentHashMap<String, Attempt> attempts = new ConcurrentHashMap<>();

    public LoginAttemptLimiter() {
        this(Clock.systemUTC());
    }

    LoginAttemptLimiter(Clock clock) {
        this.clock = clock;
    }

    boolean isBlocked(String username) {
        Attempt attempt = attempts.get(username);
        return attempt != null && attempt.lockedUntil() != null
                && clock.instant().isBefore(attempt.lockedUntil());
    }

    boolean recordFailure(String username) {
        Instant now = clock.instant();
        Attempt attempt = attempts.compute(username, (key, previous) -> {
            if (previous == null || !now.isBefore(previous.windowEnd())
                    || previous.lockedUntil() != null && !now.isBefore(previous.lockedUntil())) {
                return new Attempt(1, now.plus(WINDOW), null);
            }
            if (previous.lockedUntil() != null) return previous;
            int failures = previous.failures() + 1;
            return new Attempt(failures, previous.windowEnd(),
                    failures >= MAX_FAILURES ? now.plus(LOCK_DURATION) : null);
        });
        return attempt.lockedUntil() != null && now.isBefore(attempt.lockedUntil());
    }

    void reset(String username) {
        attempts.remove(username);
    }

    private record Attempt(int failures, Instant windowEnd, Instant lockedUntil) {}
}
