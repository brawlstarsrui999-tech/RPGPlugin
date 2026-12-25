package ru.botanic.items;

import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.event.*;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import ru.botanic.RPGPlugin;

import java.util.Locale;

/** Only plugin factories, our GUI slots and validated legacy PDC items receive models. */
public final class TwixModels implements Listener {
    private final RPGPlugin plugin;

    public TwixModels(RPGPlugin plugin) { this.plugin = plugin; }

    public static NamespacedKey key(String path) {
        return new NamespacedKey("twixrpg", path.toLowerCase(Locale.ROOT));
    }

    public static void icon(Inventory inventory, int slot, String path) {
        ItemStack item = inventory.getItem(slot);
        if (item == null) return;
        item.editMeta(meta -> meta.setItemModel(key(path)));
        inventory.setItem(slot, item);
    }

    private boolean update(ItemStack item) {
        if (item == null || item.getType().isAir() || item.getPersistentDataContainer().isEmpty()) return false;
        var tags = item.getPersistentDataContainer();
        var botanic = plugin.getItems().typeOf(item);
        var staff = plugin.mage().items().staff(item);
        String path;
        if (botanic != null && botanic.getMaterial() == item.getType()) path = "botanic/" + botanic.getId();
        else if (staff != null) path = "mage/staff_" + staff.name();
        else if (item.getType() == Material.FURNACE && tags.has(plugin.key("mage_furnace"), PersistentDataType.BYTE))
            path = "mage/furnace";
        else if (item.getType() == Material.TRIDENT && tags.has(plugin.key("shadow_trident"), PersistentDataType.STRING))
            path = "shadow/trident";
        else return false;
        var model = key(path);
        if (model.equals(item.getItemMeta().getItemModel())) return false;
        item.editMeta(meta -> meta.setItemModel(model));
        return true;
    }

    public void migrate(Inventory inventory) {
        for (int slot = 0; slot < inventory.getSize(); slot++) {
            ItemStack item = inventory.getItem(slot);
            if (update(item)) inventory.setItem(slot, item);
        }
    }

    @EventHandler public void join(PlayerJoinEvent event) { migrate(event.getPlayer().getInventory()); }

    @EventHandler(ignoreCancelled=true) public void open(InventoryOpenEvent event) {
        migrate(event.getInventory());
    }

    @EventHandler(ignoreCancelled=true) public void pickup(EntityPickupItemEvent event) {
        ItemStack item = event.getItem().getItemStack();
        if (update(item)) event.getItem().setItemStack(item);
    }
}
