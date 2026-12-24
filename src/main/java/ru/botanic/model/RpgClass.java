package ru.botanic.model;

import org.bukkit.Material;

/**
 * Расширяемый реестр классов. Чтобы позже добавить Мага и Воина, достаточно:
 * 1) выставить enabled = true в нужной константе;
 * 2) добавить их список умений/рецептов и ветку обработчиков (как у BOTANIC).
 */
public enum RpgClass {
    BOTANIC("BOTANIC", "Ботаник", "Botanic", "Фермер • PvE • Хранитель Природы",
            true, Material.FLOWERING_AZALEA, "#7CFC00"),
    SWORDSMAN("SWORDSMAN", "Мечник", "Swordsman", "Ближний бой • Магия теней",
            true, Material.NETHERITE_SWORD, "#BF86FF"),
    MAGE("MAGE", "Маг", "Mage", "Стихии • Заклинания • Дальний бой",
            false, Material.AMETHYST_SHARD, "#B784FF"),
    WARRIOR("WARRIOR", "Воин", "Warrior", "Ближний бой • Сталь • Защита команды",
            false, Material.IRON_SWORD, "#FF6B6B");

    private final String id;
    private final String displayName;
    private final String englishName;
    private final String tagline;
    private final boolean enabled;
    private final Material icon;
    private final String colorHex;

    RpgClass(String id, String displayName, String englishName, String tagline,
             boolean enabled, Material icon, String colorHex) {
        this.id = id;
        this.displayName = displayName;
        this.englishName = englishName;
        this.tagline = tagline;
        this.enabled = enabled;
        this.icon = icon;
        this.colorHex = colorHex;
    }

    public String getId() { return id; }
    public String getDisplayName() { return displayName; }
    public String getEnglishName() { return englishName; }
    public String getTagline() { return tagline; }
    public boolean isEnabled() { return enabled; }
    public Material getIcon() { return icon; }
    public String getColorHex() { return colorHex; }

    public static RpgClass byId(String raw) {
        if (raw == null) return null;
        for (RpgClass c : values()) {
            if (c.id.equalsIgnoreCase(raw) || c.name().equalsIgnoreCase(raw)
                    || c.englishName.equalsIgnoreCase(raw) || c.displayName.equalsIgnoreCase(raw)) {
                return c;
            }
        }
        return null;
    }
}
