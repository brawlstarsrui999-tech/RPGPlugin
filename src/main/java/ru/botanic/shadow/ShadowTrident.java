package ru.botanic.shadow;

import com.destroystokyo.paper.event.player.PlayerLaunchProjectileEvent;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.entity.Trident;
import org.bukkit.event.*;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.entity.ProjectileLaunchEvent;
import org.bukkit.event.inventory.*;
import org.bukkit.event.player.*;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import ru.botanic.RPGPlugin;
import ru.botanic.Util;
import ru.botanic.profile.PlayerProfile;

import java.util.List;

final class ShadowTrident implements Listener {
    private final RPGPlugin plugin;
    private final NamespacedKey key;

    ShadowTrident(RPGPlugin plugin) {
        this.plugin = plugin;
        key = plugin.key("shadow_trident");
    }

    private String id(ItemStack stack) {
        if (stack == null || stack.getType() != Material.TRIDENT) return null;
        return stack.getPersistentDataContainer().get(key, PersistentDataType.STRING);
    }

    boolean bound(ItemStack stack) { return id(stack) != null; }

    boolean equipped(Player p, PlayerProfile pr) {
        ItemStack held = p.getInventory().getItemInMainHand();
        return pr.isSwordsman() && pr.getLevel() >= plugin.rules().spearLevel
                && held.getAmount() == 1 && pr.shadow().owns(p.getUniqueId(), id(held));
    }

    void grant(Player p, PlayerProfile pr) {
        if (!pr.isSwordsman() || pr.getLevel() < plugin.rules().spearLevel || pr.shadow().issued()) return;
        int slot = p.getInventory().firstEmpty();
        if (slot < 0 || slot >= p.getInventory().getStorageContents().length) {
            p.sendMessage(Util.mm("<yellow>Освободи слот и открой /rpg, чтобы получить трезубец.</yellow>"));
            return;
        }
        ItemStack tool = Util.item(Material.TRIDENT, "<light_purple><b>Проводник теней</b>",
                List.of("<gray>Только для Мечника • " + p.getName(), "<white>Основная рука • Натяни до конца и отпусти"),
                true);
        tool.editMeta(meta -> {
            meta.setUnbreakable(true);
            meta.getPersistentDataContainer().set(key, PersistentDataType.STRING, pr.shadow().issue(p.getUniqueId()));
            meta.getPersistentDataContainer().set(plugin.key("class_only"), PersistentDataType.STRING, "SWORDSMAN");
        });
        p.getInventory().setItem(slot, tool);
        p.sendMessage(Util.mm("<light_purple>◆ Получен Проводник теней. Натяни трезубец и отпусти ПКМ."));
    }

    void audit(Player p, PlayerProfile pr) {
        boolean found = false;
        var inv = p.getInventory();
        for (int i = 0; i < inv.getSize(); i++) {
            ItemStack stack = inv.getItem(i);
            String token = id(stack);
            if (token == null) continue;
            if (found || !pr.shadow().owns(p.getUniqueId(), token)) inv.setItem(i, null);
            else {
                found = true;
                if (stack.getAmount() != 1) stack.setAmount(1);
            }
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void use(PlayerInteractEvent e) {
        if (!bound(e.getItem())) return;
        Player p = e.getPlayer();
        if (e.getHand() != EquipmentSlot.HAND || !equipped(p, plugin.getProfiles().get(p))) e.setCancelled(true);
        else if (e.getAction().isRightClick()) e.setUseInteractedBlock(Event.Result.DENY);
    }

    // Paper 1.21.11 вызывает это событие только после полного натяжения,
    // до расходования предмета и до попытки добавить снаряд в мир.
    @EventHandler(priority = EventPriority.HIGHEST)
    public void launch(PlayerLaunchProjectileEvent e) {
        if (!(e.getProjectile() instanceof Trident) || !bound(e.getItemStack())) return;
        boolean allowed = !e.isCancelled();
        e.setShouldConsume(false);
        e.setCancelled(true);
        Player p = e.getPlayer();
        if (allowed && id(e.getItemStack()).equals(id(p.getInventory().getItemInMainHand())))
            plugin.shadows().shoot(p);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void projectile(ProjectileLaunchEvent e) {
        if (e.getEntity() instanceof Trident t && bound(t.getItemStack())) e.setCancelled(true);
    }

    @EventHandler
    public void drop(PlayerDropItemEvent e) {
        if (bound(e.getItemDrop().getItemStack())) e.setCancelled(true);
    }

    @EventHandler
    public void frame(PlayerInteractEntityEvent e) {
        if (bound(e.getPlayer().getInventory().getItem(e.getHand()))) e.setCancelled(true);
    }

    @EventHandler
    public void creative(InventoryCreativeEvent e) {
        if (bound(e.getCursor()) || bound(e.getCurrentItem())) e.setCancelled(true);
    }

    @EventHandler
    public void move(InventoryClickEvent e) {
        var inv = e.getWhoClicked().getInventory();
        boolean swap = e.getHotbarButton() >= 0 && bound(inv.getItem(e.getHotbarButton()))
                || e.getClick() == ClickType.SWAP_OFFHAND && bound(inv.getItemInOffHand());
        if (!swap && !bound(e.getCursor()) && !bound(e.getCurrentItem())) return;
        if (e.isShiftClick() || e.getClickedInventory() != inv || e.getAction() == InventoryAction.CLONE_STACK
                || e.getAction().name().startsWith("DROP") || e.getAction().name().contains("BUNDLE"))
            e.setCancelled(true);
    }

    @EventHandler
    public void drag(InventoryDragEvent e) {
        if (bound(e.getOldCursor())) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void keep(PlayerDeathEvent e) {
        if (e.getKeepInventory()) return;
        var pr = plugin.getProfiles().get(e.getPlayer());
        e.getDrops().removeIf(stack -> {
            if (!bound(stack)) return false;
            if (pr.shadow().owns(pr.getUuid(), id(stack)) && e.getItemsToKeep().stream().noneMatch(this::bound))
                e.getItemsToKeep().add(stack);
            return true;
        });
    }
}
