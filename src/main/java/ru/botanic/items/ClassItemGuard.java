package ru.botanic.items;

import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerItemConsumeEvent;
import org.bukkit.inventory.ItemStack;
import ru.botanic.RPGPlugin;
import ru.botanic.Util;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Жёсткая привязка предметов к классу Ботаник (а не просто красивые строчки в лоре).
 * Работает на приоритете LOWEST: отменяет событие ДО того, как сработают остальные
 * обработчики умения, выпивания зелий, вспашки или рубки деревьев.
 */
public class ClassItemGuard implements Listener {
    private final RPGPlugin plugin;
    private final Map<UUID, Long> lastDenySound = new HashMap<>();

    public ClassItemGuard(RPGPlugin plugin) {
        this.plugin = plugin;
    }

    public void deny(Player p, BotanicItemType type) {
        String what = plugin.getProfiles().get(p).isBotanic()
                ? "<red>✘ Нужен Ботаник ур. " + type.getMinLevel() + " для использования этого предмета!</red>"
                : "<red>✘ Только класс «Ботаник» может использовать этот предмет!</red>";
        p.sendActionBar(Util.mm(what));
        long now = System.currentTimeMillis();
        Long prev = lastDenySound.get(p.getUniqueId());
        if (prev == null || now - prev > 600L) {
            lastDenySound.put(p.getUniqueId(), now);
            p.getWorld().playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 0.7f, 0.8f);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onInteract(PlayerInteractEvent e) {
        BotanicItemType t = plugin.getItems().typeOf(e.getItem());
        if (t == null) return;
        if (!plugin.getItems().canUse(e.getPlayer(), t)) {
            e.setCancelled(true);
            deny(e.getPlayer(), t);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onInteractEntity(org.bukkit.event.player.PlayerInteractEntityEvent e) {
        ItemStack hand = e.getPlayer().getInventory().getItemInMainHand();
        BotanicItemType t = plugin.getItems().typeOf(hand);
        if (t == null) return;
        if (!plugin.getItems().canUse(e.getPlayer(), t)) {
            e.setCancelled(true);
            deny(e.getPlayer(), t);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onConsume(PlayerItemConsumeEvent e) {
        BotanicItemType t = plugin.getItems().typeOf(e.getItem());
        if (t == null) return;
        if (!plugin.getItems().canUse(e.getPlayer(), t)) {
            e.setCancelled(true);
            deny(e.getPlayer(), t);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onAttack(EntityDamageByEntityEvent e) {
        if (!(e.getDamager() instanceof Player p)) return;
        ItemStack hand = p.getInventory().getItemInMainHand();
        BotanicItemType t = plugin.getItems().typeOf(hand);
        if (t == BotanicItemType.HOE_2 || t == BotanicItemType.AXE_2) {
            if (!plugin.getItems().canUse(p, t)) {
                e.setCancelled(true);
                deny(p, t);
            }
        }
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent e) {
        BotanicItemType t = plugin.getItems().typeOf(e.getPlayer().getInventory().getItemInMainHand());
        if (t == null) return;
        if (!plugin.getItems().canUse(e.getPlayer(), t)) {
            e.setCancelled(true);
            deny(e.getPlayer(), t);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent e) {
        BotanicItemType t = plugin.getItems().typeOf(e.getItemInHand());
        if (t == null) return;
        if (!plugin.getItems().canUse(e.getPlayer(), t)) {
            e.setCancelled(true);
            deny(e.getPlayer(), t);
        }
    }
}
