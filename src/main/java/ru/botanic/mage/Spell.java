package ru.botanic.mage;

import org.bukkit.Material;
import java.util.Locale;

public enum Spell {
    FIREFLY(1, "Светлячок", 75, 30, Material.GLOWSTONE_DUST, "Ночное зрение на 60 с"),
    FIREBALL(3, "Фаербол", 250, 15, Material.FIRE_CHARGE, "Огненный шар • 5 HP до брони"),
    BUILD_FLIGHT(5, "Строительный полёт", 300, 60, Material.ELYTRA, "Полёт на 5 мин • бой завершает полёт"),
    FEATHER(7, "Перо ветра", 150, 40, Material.FEATHER, "Медленное падение на 20 с"),
    MAGNET(9, "Магнитная сфера", 125, 30, Material.ENDER_PEARL, "Притягивает предметы в радиусе 8 блоков"),
    COMBAT_FLIGHT(10, "Боевой полёт", 450, 30, Material.SHULKER_SHELL, "Левитация на 15 с и плавный спуск"),
    BARRIER(12, "Магический барьер", 350, 60, Material.SHIELD, "−30% входящего урона на 5 с"),
    RIFT(15, "Разлом пространства", 550, 60, Material.CRYING_OBSIDIAN, "Шаг до 10 блоков • взрыв через 1 с • 12 HP"),
    RUNE(17, "Рунический след", 0, 0, Material.AMETHYST_SHARD, "Метка на 8 с • следующий Фаербол или Разлом +2 HP"),
    RESONANCE(20, "Волна резонанса", 2000, 90, Material.ECHO_SHARD, "Через 1,5 с • 10 ударов по 10 HP • до двух на цель • огненные потоки по 8 HP");

    public final int level, mana, cooldown;
    public final String title, description;
    public final Material icon;

    Spell(int level, String title, int mana, int cooldown, Material icon, String description) {
        this.level = level;
        this.title = title;
        this.mana = mana;
        this.cooldown = cooldown;
        this.icon = icon;
        this.description = description;
    }

    public String key() { return "mage_" + name().toLowerCase(Locale.ROOT); }
    private static final int[] PRACTICE_LEVELS = {2, 4, 6, 8, 11, 13, 14, 16, 18, 19};

    public int bonus(int level) {
        int bonus = 0;
        for (int rank : PRACTICE_LEVELS) if (rank > this.level && rank <= level) bonus++;
        return bonus;
    }
}
