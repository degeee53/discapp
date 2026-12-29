package local.selfdisc.app;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;

/** All the rules of the day. No Android code in here, so it can be tested on a laptop. */
final class Flow {
    enum Phase { IDLE, BIBLE, QUIET, PLAN, WORK, DONE }

    interface Store {
        String get(String key);
        void put(String key, String value);
    }

    static final int MORNING_HOUR = 7;
    static final int MIN_TASKS = 3;
    static final int TRIAL_DAYS = 7;
    static final long MINUTE = 60_000L;
    static final long QUIET_MS = 15 * MINUTE;
    static final long TEST_QUIET_MS = MINUTE;
    static final long TEST_LIMIT_MS = 15 * MINUTE;
    static final long EXIT_WAIT_MS = 60 * MINUTE;

    private final Store store;
    private final ZoneId zone;

    Flow(Store store, ZoneId zone) {
        this.store = store;
        this.zone = zone;
    }

    Phase phase() {
        String saved = store.get("phase");
        return saved.isEmpty() ? Phase.IDLE : Phase.valueOf(saved);
    }

    boolean locked() {
        Phase phase = phase();
        return phase != Phase.IDLE && phase != Phase.DONE;
    }

    boolean testing() {
        return number("testEnds") > 0;
    }

    boolean testedOnce() {
        return number("tested") == 1;
    }

    boolean trialOn() {
        return number("lastDay") > 0;
    }

    long trialLastDay() {
        return number("lastDay");
    }

    /** Moves time-based state forward. Safe to call as often as needed. */
    void update(long now) {
        if (testing()) {
            if (now < number("testEnds")) {
                endQuietIfDue(now);
                return;
            }
            stopTest();
        }

        long exitAt = number("exitAt");
        if (locked() && exitAt > 0 && now >= exitAt) {
            put("exitAt", 0);
            setPhase(Phase.DONE);
        }

        if (trialOn()) {
            ZonedDateTime time = Instant.ofEpochMilli(now).atZone(zone);
            long today = time.toLocalDate().toEpochDay();
            // Before 7 still belongs to the previous day.
            long routineDay = time.getHour() < MORNING_HOUR ? today - 1 : today;
            if (routineDay > trialLastDay()) {
                put("lastDay", 0);
                put("exitAt", 0);
                setPhase(Phase.IDLE);
            } else if (routineDay > number("handledDay")) {
                put("handledDay", routineDay);
                beginMorning();
            }
        }

        endQuietIfDue(now);
    }

    void startTest(long now) {
        if (locked() || trialOn()) return;
        beginMorning();
        put("testEnds", now + TEST_LIMIT_MS);
    }

    void stopTest() {
        if (!testing()) return;
        put("testEnds", 0);
        put("exitAt", 0);
        setPhase(Phase.IDLE);
    }

    /** The first locked morning is always the next 7:00, never this moment. */
    boolean startTrial(long now) {
        if (!testedOnce() || trialOn() || locked()) return false;
        stopTest();
        ZonedDateTime time = Instant.ofEpochMilli(now).atZone(zone);
        LocalDate first = time.getHour() < MORNING_HOUR
                ? time.toLocalDate() : time.toLocalDate().plusDays(1);
        put("handledDay", first.toEpochDay() - 1);
        put("lastDay", first.toEpochDay() + TRIAL_DAYS - 1);
        setPhase(Phase.IDLE);
        return true;
    }

    void cancelTrial() {
        if (locked()) return;
        put("lastDay", 0);
        setPhase(Phase.IDLE);
    }

    boolean submitNote(String passage, String note, long now) {
        if (phase() != Phase.BIBLE || passage.trim().isEmpty() || note.trim().isEmpty()) return false;
        put("quietEnds", now + (testing() ? TEST_QUIET_MS : QUIET_MS));
        setPhase(Phase.QUIET);
        return true;
    }

    long quietLeft(long now) {
        return Math.max(0, number("quietEnds") - now);
    }

    boolean startWork(String lines) {
        if (phase() != Phase.PLAN) return false;
        String[] tasks = lines.lines().map(String::trim).filter(line -> !line.isEmpty())
                .distinct().toArray(String[]::new);
        if (tasks.length < MIN_TASKS) return false;
        for (int i = 0; i < tasks.length; i++) {
            store.put("task" + i, tasks[i]);
            put("done" + i, 0);
        }
        put("taskCount", tasks.length);
        setPhase(Phase.WORK);
        return true;
    }

    int taskCount() {
        return (int) number("taskCount");
    }

    String task(int index) {
        return store.get("task" + index);
    }

    boolean isDone(int index) {
        return number("done" + index) == 1;
    }

    int doneCount() {
        int count = 0;
        for (int i = 0; i < taskCount(); i++) {
            if (isDone(i)) count++;
        }
        return count;
    }

    int required() {
        return (taskCount() + 1) / 2;
    }

    boolean completeTask(int index, String proof, boolean hasPhoto) {
        if (phase() != Phase.WORK && phase() != Phase.DONE) return false;
        if (index < 0 || index >= taskCount() || isDone(index)) return false;
        if (proof.trim().isEmpty() || !hasPhoto) return false;
        put("done" + index, 1);
        if (phase() == Phase.WORK && doneCount() >= required()) {
            put("exitAt", 0);
            if (testing()) put("tested", 1);
            setPhase(Phase.DONE);
        }
        return true;
    }

    void requestExit(long now) {
        if (locked() && !testing() && number("exitAt") == 0) put("exitAt", now + EXIT_WAIT_MS);
    }

    void cancelExit() {
        put("exitAt", 0);
    }

    long exitLeft(long now) {
        long at = number("exitAt");
        return at == 0 ? 0 : Math.max(0, at - now);
    }

    private void beginMorning() {
        put("taskCount", 0);
        put("exitAt", 0);
        put("quietEnds", 0);
        setPhase(Phase.BIBLE);
    }

    private void endQuietIfDue(long now) {
        if (phase() == Phase.QUIET && quietLeft(now) == 0) setPhase(Phase.PLAN);
    }

    private void setPhase(Phase phase) {
        store.put("phase", phase.name());
    }

    private long number(String key) {
        String value = store.get(key);
        return value.isEmpty() ? 0 : Long.parseLong(value);
    }

    private void put(String key, long value) {
        store.put(key, Long.toString(value));
    }
}
