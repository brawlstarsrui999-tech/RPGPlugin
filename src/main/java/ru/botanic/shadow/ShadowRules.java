package ru.botanic.shadow;

import org.bukkit.configuration.ConfigurationSection;
import ru.botanic.model.Progression;

import java.util.List;

public final class ShadowRules {
    public record Rank(long xp, double sword, double speed, double slash, double spear,
                       double blade, int capacity, double range, boolean awake) {
        public String slashName() { return awake ? "Пустотный разрез" : "Теневой разрез"; }
        public String spearName() { return awake ? "Град пустоты" : "Град теней"; }
        public String bladeName() { return awake ? "Пустотный рассекатель" : "Тьморез"; }
    }

    private final ConfigurationSection config;
    private final Rank[] ranks = new Rank[Progression.MAX_LEVEL];
    public final int slashLevel, spearLevel, bladeLevel, awakening;

    public ShadowRules(ConfigurationSection config) {
        this.config = config;
        awakening = integer("awakening-level");
        var xp = column("xp-levels");
        var sword = column("sword-percent");
        var speed = column("speed-percent");
        var slash = column("slash-hp");
        var spear = column("spear-hp");
        var blade = column("blade-hp");
        var capacity = column("capacity");
        var range = column("range");
        slashLevel = unlock(slash);
        spearLevel = unlock(spear);
        bladeLevel = unlock(blade);
        for (int i = 0; i < ranks.length; i++) {
            long threshold = xp.get(i).longValue();
            if (i == 0 ? threshold != 0 : threshold <= ranks[i - 1].xp())
                throw new IllegalArgumentException("swordsman.xp-levels: ожидается 0 и строго возрастающие пороги");
            ranks[i] = new Rank(threshold, sword.get(i), speed.get(i), slash.get(i), spear.get(i),
                    blade.get(i), capacity.get(i).intValue(), range.get(i), i + 1 >= awakening);
        }
    }

    private List<Double> column(String key) {
        var values = config.getDoubleList(key);
        if (values.size() != ranks.length || values.stream().anyMatch(d -> !Double.isFinite(d) || d < 0))
            throw new IllegalArgumentException("swordsman." + key + ": нужно 20 неотрицательных чисел");
        return values;
    }

    private int unlock(List<Double> values) {
        for (int i = 0; i < values.size(); i++) if (values.get(i) > 0) return i + 1;
        throw new IllegalArgumentException("Нет уровня открытия навыка");
    }

    public Rank rank(int level) { return ranks[level - 1]; }
    public int level(long xp) {
        int i = 1;
        while (i < ranks.length && xp >= ranks[i].xp()) i++;
        return i;
    }

    public double value(String key) { return Math.max(0, config.getDouble(key)); }
    public int integer(String key) { return Math.max(0, config.getInt(key)); }
    public long millis(String key) { return Math.max(1, Math.round(value(key + "-seconds") * 1000)); }
    boolean mayBreak(String material) {
        return config.getBoolean("spear.break-blocks") && config.getStringList("spear.allowed-blocks").contains(material);
    }
    int reward(String type, boolean ordinary) {
        String key = "xp.elite." + type;
        return config.contains(key) ? integer(key) : ordinary ? integer("xp.mob") : 0;
    }
}
