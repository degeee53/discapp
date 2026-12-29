package local.selfdisc.locktest;

import android.os.SystemClock;

/** Deliberately memory-only: a reboot or crash always ends the test lock. */
final class LockState {
    private static final long TEST_MS = 2 * 60 * 1000L;

    private static long endsAt;
    static boolean serviceConnected;
    static int blockedCount;
    static String lastBlocked = "none";

    private LockState() {}

    static void start() {
        endsAt = SystemClock.elapsedRealtime() + TEST_MS;
        blockedCount = 0;
        lastBlocked = "none";
    }

    static void stop() {
        endsAt = 0;
    }

    static long secondsLeft() {
        return Math.max(0, (endsAt - SystemClock.elapsedRealtime() + 999) / 1000);
    }
}
