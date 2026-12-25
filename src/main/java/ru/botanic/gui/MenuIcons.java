package ru.botanic.gui;

import org.bukkit.inventory.Inventory;
import ru.botanic.items.TwixModels;

/** Decorate our menu only, after the actions, recipes and skill icons have been built. */
final class MenuIcons {
    static void apply(Inventory inv, BotanicGuiHolder holder) {
        String screen=holder.getScreen();
        for (int slot=0; slot<inv.getSize(); slot++) {
            var item=inv.getItem(slot);
            if (item==null || item.getType().isAir() || item.getType().name().endsWith("_GLASS_PANE")) continue;
            if (item.getItemMeta().hasItemModel()) continue;
            if (screen.equals("recipe") && slot!=13 && slot!=31 && slot!=34 && slot!=49) continue;
            if (screen.equals("mage-recipe") && slot!=24 && slot!=40 && slot!=49) continue;
            String action=holder.getActions().getOrDefault(slot,"");
            String icon=switch(action) {
                case "choose:MAGE" -> "mage";
                case "choose:BOTANIC" -> "botanic";
                case "choose:SWORDSMAN" -> "swordsman";
                case "open:choose" -> "classes";
                case "open:branches" -> "branches";
                case "open:xp" -> "xp";
                case "open:levels" -> "levels";
                case "open:actives" -> "clock";
                default -> switch(item.getType()) {
                    case ARROW, OAK_SAPLING -> slot==49 ? "back" : "next";
                    case BOOK, WRITABLE_BOOK -> "guide";
                    case ENCHANTED_BOOK -> "spells";
                    case CRAFTING_TABLE -> "craft";
                    case EXPERIENCE_BOTTLE -> "xp";
                    case CLOCK -> "clock";
                    case COMPASS -> "compass";
                    case LIME_DYE -> "unlocked";
                    case GRAY_DYE, RED_DYE -> "locked";
                    case EMERALD -> "bound";
                    case NETHER_STAR -> "milestone";
                    case WHEAT -> "harvest";
                    case WHEAT_SEEDS -> "seed";
                    case MILK_BUCKET -> "animals";
                    case FISHING_ROD -> "fish";
                    case HAY_BLOCK -> "breed";
                    case DIAMOND_SWORD -> "pvp";
                    case ZOMBIE_HEAD -> "monster";
                    case DRAGON_HEAD -> "elite";
                    case WATER_BUCKET -> "water";
                    case OAK_PLANKS -> "wood";
                    case AMETHYST_SHARD -> "upgrade";
                    default -> null;
                };
            };
            if (icon!=null) TwixModels.icon(inv,slot,"menu/"+icon);
        }
    }
}
