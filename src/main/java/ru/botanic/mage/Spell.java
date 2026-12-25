package ru.botanic.mage;

import org.bukkit.Material;
import java.util.Locale;

public enum Spell {
    FIREFLY(1, "Светлячок", Material.GLOWSTONE_DUST),
    FIREBALL(3, "Фаербол", Material.FIRE_CHARGE),
    BUILD_FLIGHT(5, "Строительный полёт", Material.ELYTRA),
    FEATHER(7, "Перо ветра", Material.FEATHER),
    MAGNET(9, "Магнитная сфера", Material.ENDER_PEARL),
    COMBAT_FLIGHT(10, "Боевой полёт", Material.SHULKER_SHELL),
    BARRIER(12, "Магический барьер", Material.SHIELD),
    RIFT(15, "Разлом пространства", Material.CRYING_OBSIDIAN),
    RUNE(17, "Рунический след", Material.AMETHYST_SHARD),
    RESONANCE(20, "Волна резонанса", Material.ECHO_SHARD);

    public final int level;
    public final String title;
    public final Material icon;

    Spell(int level, String title, Material icon) {
        this.level = level;
        this.title = title;
        this.icon = icon;
    }

    public String key() { return "mage_" + name().toLowerCase(Locale.ROOT); }
    private static final int[] PRACTICE_LEVELS = {2, 4, 6, 8, 11, 13, 14, 16, 18, 19};

    public int bonus(int level) {
        int bonus = 0;
        for (int rank : PRACTICE_LEVELS) if (rank > this.level && rank <= level) bonus++;
        return bonus;
    }
}
