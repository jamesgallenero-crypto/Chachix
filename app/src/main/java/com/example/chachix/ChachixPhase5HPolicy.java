package com.example.chachix;

/** Pure, offline-testable alert thresholds and recent order window. */
final class ChachixPhase5HPolicy {
    private ChachixPhase5HPolicy() { }

    /** 0 healthy (>5), 1 low (1..5), 2 out (0 or less). */
    static int stockLevel(long units) {
        return units <= 0 ? 2 : units <= 5 ? 1 : 0;
    }

    static boolean isRecent(long eventMs, long nowMs, long maxAgeMs) {
        if (maxAgeMs <= 0) return false;
        // Ignore events in the distant past or more than 5 minutes in the future.
        return eventMs > 0 && eventMs <= nowMs + 300_000L &&
                nowMs - eventMs <= maxAgeMs;
    }
}
