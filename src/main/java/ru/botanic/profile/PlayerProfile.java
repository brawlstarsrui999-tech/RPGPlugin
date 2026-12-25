package ru.botanic.profile;

import ru.botanic.model.Progression;
import ru.botanic.shadow.ShadowData;
import ru.botanic.shadow.ShadowRules;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public class PlayerProfile {
    private final UUID uuid;
    private String name;
    private String classId; // null пока класс не выбран; "BOTANIC" и т.д. после выбора
    private long xp;
    private long xpDay = Long.MIN_VALUE;
    private long earnedToday;

    public void restoreDailyXp(long day, long earned) {
        xpDay = day;
        earnedToday = Math.max(0L, earned);
    }

    public long xpDay() { return xpDay; }
    public long earnedToday() { return earnedToday; }
    public long earnedOn(long day) { return xpDay == day ? earnedToday : 0L; }

    public long creditDailyXp(long day, long amount, long limit) {
        long earned = earnedOn(day);
        long gain = Math.min(amount, Math.min(limit - earned, Long.MAX_VALUE - xp));
        if (gain <= 0) return 0;
        restoreDailyXp(day, earned + gain);
        xp += gain;
        return gain;
    }
    private final ShadowData shadow = new ShadowData();
    private final ShadowRules rules;
    public ShadowData shadow() { return shadow; }
    public boolean isMage() { return "MAGE".equals(classId); }
    private ru.botanic.mage.Spell selectedSpell = ru.botanic.mage.Spell.FIREFLY;
    public ru.botanic.mage.Spell getSelectedSpell() { return selectedSpell; }
    public void setSelectedSpell(ru.botanic.mage.Spell spell) { selectedSpell = spell; }

    public boolean isSwordsman() { return "SWORDSMAN".equals(classId); }
    private final Map<String, Long> cooldowns = new HashMap<>();
    private final Set<String> claimedGifts = new HashSet<>();
    private boolean welcomeKitGiven;
    private long totalHarvested;
    private long totalPlanted;
    private long totalMobKills;
    private long createdAt;

    private long lastCombatAt;
    private long lastRegenAt;

    public PlayerProfile(UUID uuid, String name) { this(uuid, name, null); }

    public PlayerProfile(UUID uuid, String name, ShadowRules rules) {
        this.rules = rules;
        this.uuid = uuid;
        this.name = name != null ? name : uuid.toString().substring(0, 8);
        this.createdAt = System.currentTimeMillis();
        this.lastCombatAt = this.createdAt;
        this.lastRegenAt = this.createdAt;
    }

    public UUID getUuid() { return uuid; }
    public String getName() { return name; }
    public void setName(String name) { if (name != null) this.name = name; }

    public String getClassId() { return classId; }
    public void setClassId(String classId) { this.classId = classId; }
    public boolean isBotanic() { return "BOTANIC".equals(classId); }

    public long getXp() { return xp; }
    public void setXp(long xp) { this.xp = Math.max(0L, xp); }

    public int getLevel() { return isSwordsman() && rules != null ? rules.level(xp) : Progression.levelForXp(xp); }

    public Map<String, Long> getCooldowns() { return cooldowns; }

    public long getCooldownRemaining(String key) {
        Long end = cooldowns.get(key);
        if (end == null) return 0L;
        long left = end - System.currentTimeMillis();
        if (left <= 0) {
            cooldowns.remove(key);
            return 0L;
        }
        return left;
    }

    public void startCooldown(String key, long durationMillis) {
        cooldowns.put(key, System.currentTimeMillis() + durationMillis);
    }

    public void clearCooldown(String key) {
        cooldowns.remove(key);
    }

    public void clearAllCooldowns() {
        cooldowns.clear();
    }

    public Set<String> getClaimedGifts() { return claimedGifts; }

    public boolean isWelcomeKitGiven() { return welcomeKitGiven; }
    public void setWelcomeKitGiven(boolean v) { this.welcomeKitGiven = v; }

    public long getTotalHarvested() { return totalHarvested; }
    public void incHarvested(long n) { this.totalHarvested += n; }

    public long getTotalPlanted() { return totalPlanted; }
    public void incPlanted(long n) { this.totalPlanted += n; }

    public long getTotalMobKills() { return totalMobKills; }
    public void incMobKills(long n) { this.totalMobKills += n; }

    public long getCreatedAt() { return createdAt; }
    public void setCreatedAt(long createdAt) { this.createdAt = createdAt; }

    public long getLastCombatAt() { return lastCombatAt; }
    public void setLastCombatAt(long t) { this.lastCombatAt = t; }

    public long getLastRegenAt() { return lastRegenAt; }
    public void setLastRegenAt(long t) { this.lastRegenAt = t; }
}
