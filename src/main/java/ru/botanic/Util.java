package ru.botanic;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.Ageable;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class Util {
    public static final MiniMessage MM = MiniMessage.miniMessage();

    private Util() {}

    public static Component mm(String mini) {
        return MM.deserialize(mini).decoration(TextDecoration.ITALIC, false);
    }

    public static Component plain(String s) {
        return Component.text(s).decoration(TextDecoration.ITALIC, false);
    }

    public static ItemStack item(Material material, String nameMini, String... loreMini) {
        return item(material, mm(nameMini), List.of(loreMini), false);
    }

    public static ItemStack item(Material material, String nameMini, List<String> loreMini) {
        return item(material, mm(nameMini), loreMini, false);
    }

    public static ItemStack item(Material material, String nameMini, List<String> loreMini, boolean glint) {
        return item(material, mm(nameMini), loreMini, glint);
    }

    public static ItemStack item(Material material, Component name, List<String> loreMini, boolean glint) {
        ItemStack stack = new ItemStack(material, 1);
        ItemMeta meta = stack.getItemMeta();
        if (meta != null) {
            meta.displayName(name.decoration(TextDecoration.ITALIC, false));
            List<Component> lore = new ArrayList<>();
            if (loreMini != null) {
                for (String line : loreMini) {
                    if (line == null || line.isEmpty()) {
                        lore.add(Component.text(" ").decoration(TextDecoration.ITALIC, false));
                    } else {
                        lore.add(mm(line));
                    }
                }
            }
            meta.lore(lore);
            if (glint) {
                meta.setEnchantmentGlintOverride(true);
            }
            stack.setItemMeta(meta);
        }
        return stack;
    }

    public static ItemStack filler(Material pane) {
        ItemStack stack = new ItemStack(pane, 1);
        ItemMeta meta = stack.getItemMeta();
        if (meta != null) {
            meta.displayName(Component.text(" ").decoration(TextDecoration.ITALIC, false));
            stack.setItemMeta(meta);
        }
        return stack;
    }

    public static String fmtNum(long n) {
        String raw = String.valueOf(Math.abs(n));
        StringBuilder sb = new StringBuilder();
        int count = 0;
        for (int i = raw.length() - 1; i >= 0; i--) {
            if (count > 0 && count % 3 == 0) sb.insert(0, ' ');
            sb.insert(0, raw.charAt(i));
            count++;
        }
        return (n < 0 ? "-" : "") + sb.toString();
    }

    public static String fmtDuration(long millis) {
        long totalSec = Math.max(0L, (millis + 999L) / 1000L);
        long min = totalSec / 60L;
        long sec = totalSec % 60L;
        if (min > 0) {
            return String.format(Locale.ROOT, "%d:%02d", min, sec);
        }
        return totalSec + " с";
    }

    public static String posKey(Block b) {
        return b.getWorld().getUID().toString() + "|" + b.getX() + "|" + b.getY() + "|" + b.getZ();
    }

    public static String posKey(Location loc) {
        int x = (int) Math.floor(loc.getX());
        int y = (int) Math.floor(loc.getY());
        int z = (int) Math.floor(loc.getZ());
        return loc.getWorld().getUID().toString() + "|" + x + "|" + y + "|" + z;
    }

    public static Block blockFromKey(String key) {
        try {
            String[] parts = key.split("\\|");
            if (parts.length != 4) return null;
            World w = Bukkit.getWorld(java.util.UUID.fromString(parts[0]));
            if (w == null) return null;
            return w.getBlockAt(Integer.parseInt(parts[1]), Integer.parseInt(parts[2]), Integer.parseInt(parts[3]));
        } catch (Exception ignored) {
            return null;
        }
    }

    public static boolean isMatureData(org.bukkit.block.data.BlockData data) {
        return data instanceof Ageable a && a.getAge() >= a.getMaximumAge();
    }

    public static int maturity(Block b) {
        return b.getBlockData() instanceof Ageable a ? a.getAge() : -1;
    }

    public static Component chatLine(String mini) {
        return mm("<gray>" + mini + "</gray>");
    }
}
