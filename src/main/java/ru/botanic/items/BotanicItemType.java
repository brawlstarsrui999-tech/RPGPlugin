package ru.botanic.items;

import org.bukkit.Material;

public enum BotanicItemType {
    HOE_2("hoe2", Material.NETHERITE_HOE, 5),
    AXE_2("axe2", Material.NETHERITE_AXE, 10),
    NATURE_SPHERE("nature_sphere", Material.HEART_OF_THE_SEA, 20),
    COMPOST("compost", Material.COMPOSTER, 2),
    LIFE_JUICE("life_juice", Material.POTION, 9),
    HERBAL_SHIELD("herbal_shield", Material.POTION, 9),
    HERBAL_FEED("herbal_feed", Material.WHEAT, 16);

    private final String id;
    private final Material material;
    private final int minLevel;

    BotanicItemType(String id, Material material, int minLevel) {
        this.id = id;
        this.material = material;
        this.minLevel = minLevel;
    }

    public String getId() { return id; }
    public Material getMaterial() { return material; }
    public int getMinLevel() { return minLevel; }

    public static BotanicItemType byId(String raw) {
        if (raw == null) return null;
        for (BotanicItemType t : values()) {
            if (t.id.equalsIgnoreCase(raw) || t.name().equalsIgnoreCase(raw)) return t;
        }
        // удобные короткие алиасы для админов и тестов
        switch (raw.toLowerCase()) {
            case "sphere", "sfera" -> { return NATURE_SPHERE; }
            case "hoe" -> { return HOE_2; }
            case "axe" -> { return AXE_2; }
            case "shield" -> { return HERBAL_SHIELD; }
            case "juice" -> { return LIFE_JUICE; }
            case "feed" -> { return HERBAL_FEED; }
            default -> { return null; }
        }
    }
}
