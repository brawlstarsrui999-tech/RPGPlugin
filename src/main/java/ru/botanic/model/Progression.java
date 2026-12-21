package ru.botanic.model;

public final class Progression {
    /** Накопительный опыт, необходимый для достижения уровня (индекс 0 = 1 уровень). */
    public static final int[] THRESHOLDS = {
            0,      // 1
            750,    // 2
            1500,   // 3
            3000,   // 4
            6000,   // 5  ⭐ Садовод
            8000,   // 6
            11000,  // 7
            16000,  // 8
            20000,  // 9
            30000,  // 10 ⭐ Друид / Biomant
            35000,  // 11
            40000,  // 12
            43000,  // 13
            45000,  // 14
            55000,  // 15 ⭐ Биомант / Avatar
            63000,  // 16
            65000,  // 17
            66000,  // 18
            70000,  // 19
            85000   // 20 ⭐ Аватар Природы / Druid 20
    };

    public static final int MAX_LEVEL = 20;

    private Progression() {}

    public static int levelForXp(long xp) {
        int lvl = 1;
        for (int i = 0; i < THRESHOLDS.length; i++) {
            if (xp >= THRESHOLDS[i]) lvl = i + 1;
        }
        return lvl;
    }

    public static long thresholdOfLevel(int level) {
        if (level <= 1) return 0;
        if (level > THRESHOLDS.length) return THRESHOLDS[THRESHOLDS.length - 1];
        return THRESHOLDS[level - 1];
    }

    public static long nextThreshold(long currentXp) {
        int lvl = levelForXp(currentXp);
        if (lvl >= MAX_LEVEL) return -1;
        return THRESHOLDS[lvl]; // следующий порог (lvl — это индекс следующего уровня - 1)
    }

    public static float segmentProgress(long xp) {
        int lvl = levelForXp(xp);
        if (lvl >= MAX_LEVEL) return 1.0f;
        long base = thresholdOfLevel(lvl);
        long top = thresholdOfLevel(lvl + 1);
        if (top <= base) return 1.0f;
        float f = (float) ((xp - base) / (double) (top - base));
        return Math.max(0f, Math.min(1f, f));
    }

    public static boolean isMilestone(int level) {
        return level == 5 || level == 10 || level == 15 || level == 20;
    }

    /** Текстовая шкала XP из 10 символов. */
    public static String bar(float progress, int segments) {
        int filled = Math.round(Math.max(0f, Math.min(1f, progress)) * segments);
        StringBuilder sb = new StringBuilder("<green>");
        for (int i = 0; i < filled; i++) sb.append("▰");
        sb.append("</green><gray>");
        for (int i = filled; i < segments; i++) sb.append("▱");
        sb.append("</gray>");
        return sb.toString();
    }
}
