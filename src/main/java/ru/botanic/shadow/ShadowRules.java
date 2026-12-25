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
        double scale = config.getDouble("damage-multiplier", 2.5);
        if (!Double.isFinite(scale) || scale <= 0) throw new IllegalArgumentException("swordsman.damage-multiplier > 0");
        slashLevel = unlock(slash);
        spearLevel = unlock(spear);
        bladeLevel = unlock(blade);
        for (int i = 0; i < ranks.length; i++) {
            long threshold = xp.get(i).longValue();
            if (i == 0 ? threshold != 0 : threshold <= ranks[i - 1].xp())
                throw new IllegalArgumentException("swordsman.xp-levels: ожидается 0 и строго возрастающие пороги");
            ranks[i] = new Rank(threshold, sword.get(i), speed.get(i), slash.get(i)*scale, spear.get(i)*scale,
                    blade.get(i)*scale, capacity.get(i).intValue(), range.get(i), i + 1 >= awakening);
        }
    }

    /** Обновляет только настройки, совпадающие с балансом первого выпуска. */
    public static boolean upgrade(org.bukkit.configuration.file.FileConfiguration config) {
        String root = "swordsman.";
        if (config.contains(root + "balance-version", true) || !config.contains("swordsman", true)) return false;
        var defaults = config.getDefaults();
        if (defaults == null) return false;
        var previous = java.util.Map.of("slash.distance", 7., "slash.width", 3., "slash.cooldown-seconds", 120.,
                "spear.restore-seconds", 60., "spear.interval-seconds", 2., "blade.detect", 5.,
                "blade.width", 2., "blade.length", 4., "blade.charge-seconds", 120.);
        previous.forEach((key, value) -> {
            String path = root + key;
            if (config.contains(path, true) && config.getDouble(path) == value)
                config.set(path, defaults.get(path));
        });
        for (String key : List.of("slash-hp", "spear-hp", "blade-hp", "range")) {
            String path = root + key;
            int increase = key.equals("range") ? 2 : 1;
            var old = defaults.getDoubleList(path).stream().map(v -> v > 0 ? v - increase : v).toList();
            if (config.getDoubleList(path).equals(old)) config.set(path, defaults.get(path));
        }
        config.set(root + "balance-version", 2);
        return true;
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

    public String bladeKey(Rank rank, String parameter) {
        return (rank.awake() ? "blade.awakened." : "blade.") + parameter;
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
