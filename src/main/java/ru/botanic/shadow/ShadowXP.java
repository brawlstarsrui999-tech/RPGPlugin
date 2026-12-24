package ru.botanic.shadow;

import org.bukkit.Statistic;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.player.PlayerHarvestBlockEvent;
import ru.botanic.RPGPlugin;
import ru.botanic.profile.PlayerProfile;

final class ShadowXP implements Listener {
    private final RPGPlugin plugin;
    private final ShadowRules rules;
    private final Protection protection;

    ShadowXP(RPGPlugin plugin, Protection protection) {
        this.plugin = plugin;
        this.rules = plugin.rules();
        this.protection = protection;
    }

    static boolean eligible(long playTicks, long requiredSeconds, long remaining) {
        return playTicks >= requiredSeconds * 20L && remaining == 0;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void death(EntityDeathEvent e) {
        LivingEntity victim = e.getEntity();
        Player p = victim.getKiller();
        if (p == null || victim instanceof Tameable pet && pet.isTamed()) return;
        PlayerProfile pr = plugin.getProfiles().get(p);
        if (!pr.isSwordsman()) return;
        if (victim instanceof Player other) {
            String key = "victim_" + other.getUniqueId();
            if (!protection.opponents(p, other) || !eligible(other.getStatistic(Statistic.PLAY_ONE_MINUTE),
                    rules.integer("xp.victim-play-seconds"), pr.getCooldownRemaining(key))) return;
            pr.startCooldown(key, rules.millis("xp.repeat"));
            plugin.getXp().addXp(p, rules.integer("xp.player"), "Победа над игроком");
            plugin.getProfiles().save(pr);
        } else {
            boolean neutral = plugin.getXp().isNeutralMob(victim) || switch (victim.getType()) {
                case DOLPHIN, PANDA, GOAT, FOX -> true;
                default -> false;
            };
            int amount = rules.reward(victim.getType().name(), neutral || victim instanceof Enemy);
            if (amount <= 0) return;
            pr.incMobKills(1);
            plugin.getXp().addXp(p, amount, "Охота");
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void plant(BlockPlaceEvent e) {
        if (e.canBuild() && plugin.getProfiles().get(e.getPlayer()).isSwordsman())
            plugin.getXp().tryPlantXpInternal(e.getPlayer(), e.getBlockPlaced(), true);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void harvest(BlockBreakEvent e) {
        if (e.isDropItems() && plugin.getProfiles().get(e.getPlayer()).isSwordsman())
            plugin.getXp().awardMatureHarvest(e.getPlayer(), e.getBlock(), e.getBlock().getBlockData());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void pick(PlayerHarvestBlockEvent e) {
        if (plugin.getProfiles().get(e.getPlayer()).isSwordsman())
            plugin.getXp().awardMatureHarvest(e.getPlayer(), e.getHarvestedBlock(), e.getHarvestedBlock().getBlockData());
    }
}
