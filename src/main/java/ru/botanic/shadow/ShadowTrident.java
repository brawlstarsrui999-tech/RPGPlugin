package ru.botanic.shadow;

import ru.botanic.items.TwixModels;
import com.destroystokyo.paper.event.player.PlayerLaunchProjectileEvent;
import io.papermc.paper.event.player.PlayerStopUsingItemEvent;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.entity.Trident;
import org.bukkit.event.*;
import org.bukkit.event.entity.ProjectileLaunchEvent;
import org.bukkit.event.block.CrafterCraftEvent;
import org.bukkit.event.inventory.*;
import org.bukkit.event.player.*;
import org.bukkit.inventory.*;
import org.bukkit.persistence.PersistentDataType;
import ru.botanic.RPGPlugin;
import ru.botanic.Util;
import ru.botanic.profile.PlayerProfile;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

final class ShadowTrident implements Listener {
    private final RPGPlugin plugin;
    private final NamespacedKey key;
    private final NamespacedKey recipeKey;
    // Only an uninterrupted, permitted use of the main-hand item may fire.
    private final Map<UUID, ItemStack> drawing = new HashMap<>();

    ShadowTrident(RPGPlugin plugin) {
        this.plugin = plugin;
        key = plugin.key("shadow_trident");
        recipeKey = plugin.key("shadow_trident_recipe");
    }

    boolean bound(ItemStack stack) {
        return stack != null && stack.getType() == Material.TRIDENT
                && stack.getPersistentDataContainer().has(key, PersistentDataType.STRING);
    }

    boolean equipped(Player p, PlayerProfile pr) {
        return pr.isSwordsman() && pr.getLevel() >= plugin.rules().spearLevel
                && bound(p.getInventory().getItemInMainHand());
    }

    ItemStack create() {
        ItemStack tool = Util.item(Material.TRIDENT, "<light_purple><b>Проводник теней</b>",
                List.of("<gray>Только для класса Мечник", "<gray>Навык открывается на уровне " + plugin.rules().spearLevel,
                        "<white>Основная рука • Натяни и отпусти ПКМ"), true);
        tool.editMeta(meta -> {
            meta.setUnbreakable(true);
            meta.setItemModel(TwixModels.key("shadow/trident"));
            meta.getPersistentDataContainer().set(key, PersistentDataType.STRING, "crafted");
            meta.getPersistentDataContainer().set(plugin.key("class_only"), PersistentDataType.STRING, "SWORDSMAN");
        });
        return tool;
    }

    void registerRecipe() {
        Bukkit.removeRecipe(recipeKey);
        ShapedRecipe recipe = new ShapedRecipe(recipeKey, create());
        recipe.shape("DDD", "IAN", "DDD");
        recipe.setIngredient('D', Material.DIAMOND);
        recipe.setIngredient('I', Material.IRON_SWORD);
        recipe.setIngredient('A', Material.DIAMOND_SWORD);
        recipe.setIngredient('N', Material.NETHERITE_SWORD);
        recipe.setGroup("swordsman_class");
        Bukkit.addRecipe(recipe);
    }

    void disable() {
        drawing.clear();
        Bukkit.removeRecipe(recipeKey);
    }

    private boolean recipe(Recipe recipe) {
        return recipe instanceof org.bukkit.Keyed keyed && keyed.getKey().equals(recipeKey);
    }

    private boolean swordsman(org.bukkit.entity.HumanEntity player) {
        return player instanceof Player p && plugin.getProfiles().get(p).isSwordsman();
    }

    @EventHandler
    public void prepare(PrepareItemCraftEvent e) {
        if (!recipe(e.getRecipe())) return;
        boolean allowed = e.getViewers().stream().allMatch(this::swordsman)
                && !e.getViewers().isEmpty();
        if (!allowed) e.getInventory().setResult(null);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void craft(CraftItemEvent e) {
        if (recipe(e.getRecipe()) && !swordsman(e.getWhoClicked())) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void autoCraft(CrafterCraftEvent e) {
        if (recipe(e.getRecipe()) || bound(e.getResult())) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void use(PlayerInteractEvent e) {
        if (!bound(e.getItem()) || !e.getAction().isRightClick()) return;
        Player p = e.getPlayer();
        if (e.getHand() == EquipmentSlot.HAND
                && equipped(p, plugin.getProfiles().get(p)) && e.useItemInHand() != Event.Result.DENY)
            drawing.put(p.getUniqueId(), e.getItem().clone());
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void guard(PlayerInteractEvent e) {
        if (!bound(e.getItem())) return;
        if (e.getHand() != EquipmentSlot.HAND || !equipped(e.getPlayer(), plugin.getProfiles().get(e.getPlayer()))) {
            e.setCancelled(true);
            e.getPlayer().sendActionBar(Util.mm("<red>Нужен Мечник уровня " + plugin.rules().spearLevel));
        }
    }

    // Primary Paper event. Cancel only the vanilla projectile, retain the item.
    @EventHandler(priority = EventPriority.HIGHEST)
    public void launch(PlayerLaunchProjectileEvent e) {
        if (!(e.getProjectile() instanceof Trident) || !bound(e.getItemStack())) return;
        boolean allowed = !e.isCancelled();
        e.setShouldConsume(false);
        e.setCancelled(true);
        if (allowed) {
            drawing.remove(e.getPlayer().getUniqueId());
            plugin.shadows().shoot(e.getPlayer());
        }
    }

    // Paper may report release without a vanilla projectile launch.
    // Both paths share the same cooldown and cannot spend twice.
    @EventHandler
    public void release(PlayerStopUsingItemEvent e) {
        Player p = e.getPlayer();
        ItemStack started = drawing.remove(p.getUniqueId());
        if (started == null || !started.isSimilar(e.getItem()) || !bound(e.getItem())
                || e.getTicksHeldFor() < plugin.rules().integer("spear.draw-ticks")) return;
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (p.isOnline() && started.isSimilar(p.getInventory().getItemInMainHand()))
                plugin.shadows().shoot(p);
        });
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void projectile(ProjectileLaunchEvent e) {
        if (e.getEntity() instanceof Trident t && bound(t.getItemStack())) e.setCancelled(true);
    }

    void clear(Player p) { drawing.remove(p.getUniqueId()); }
    @EventHandler public void quit(PlayerQuitEvent e) { clear(e.getPlayer()); }
    @EventHandler public void held(PlayerItemHeldEvent e) { clear(e.getPlayer()); }
    @EventHandler public void swap(PlayerSwapHandItemsEvent e) { clear(e.getPlayer()); }
    @EventHandler public void world(PlayerChangedWorldEvent e) { clear(e.getPlayer()); }
}
