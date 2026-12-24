package ru.botanic.shadow;

/** Один непрерывный бой. Время вне боя и вне сервера не заряжает меч. */
final class Combat {
    private long start, last;
    long boostedUntil;
    long strikeAt;
    Zone zone;

    void touch(long now, long idle) {
        if (!active(now, idle)) start = now;
        last = now;
    }

    boolean active(long now, long idle) { return last != 0 && now - last < idle; }
    long elapsed(long now, long idle) { return active(now, idle) ? now - start : 0; }
    void consume(long now, long idle) {
        zone = null;
        start = active(now, idle) ? now : 0;
    }
    double speed(long now, double passive, double boost) {
        return Math.max(passive, boostedUntil > now ? boost : 0);
    }
}
