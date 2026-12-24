package ru.botanic.shadow;

import org.bukkit.configuration.ConfigurationSection;
import java.util.UUID;

/** Постоянная часть профиля. Долг копий не зависит от предмета и текущего лимита. */
public final class ShadowData {
    private String token;
    private int spent;
    private long next;
    private int remainder;
    private long soulUntil;

    public void load(ConfigurationSection y) {
        token = y.getString("shadow.trident");
        spent = Math.max(0, y.getInt("shadow.spent"));
        next = y.getLong("shadow.next");
        remainder = Math.max(0, y.getInt("shadow.crop-remainder"));
        soulUntil = y.getLong("shadow.soul-until");
    }

    public void save(ConfigurationSection y) {
        if (token != null) y.set("shadow.trident", token);
        if (spent > 0) {
            y.set("shadow.spent", spent);
            y.set("shadow.next", next);
        }
        if (remainder > 0) y.set("shadow.crop-remainder", remainder);
        if (soulUntil > 0) y.set("shadow.soul-until", soulUntil);
    }

    String issue(UUID owner) {
        if (token != null) return null;
        token = owner + "/" + UUID.randomUUID();
        return token;
    }

    boolean issued() { return token != null; }
    boolean owns(UUID owner, String id) {
        return token != null && token.equals(id) && token.startsWith(owner + "/");
    }

    int available(int capacity, long now, long period) {
        if (spent > 0 && now >= next) {
            int restored = (int) Math.min(spent, 1 + (now - next) / period);
            spent -= restored;
            next = spent == 0 ? 0 : next + restored * period;
        }
        return Math.max(0, capacity - spent);
    }

    boolean spend(int capacity, long now, long period) {
        if (available(capacity, now, period) == 0) return false;
        if (spent++ == 0) next = now + period;
        return true;
    }

    public long next() { return next; }
    public long crop(long xp, int divisor) {
        long total = xp + remainder;
        remainder = (int) (total % divisor);
        return total / divisor;
    }
    public void clearRemainder() { remainder = 0; }
    void wound(long end) { soulUntil = end; }
    boolean wounded(long now) {
        if (now >= soulUntil) soulUntil = 0;
        return soulUntil != 0;
    }
}
