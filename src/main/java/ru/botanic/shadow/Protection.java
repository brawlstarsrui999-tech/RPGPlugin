package ru.botanic.shadow;

import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.TileState;
import org.bukkit.entity.*;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.plugin.Plugin;
import org.bukkit.scoreboard.Scoreboard;
import ru.botanic.RPGPlugin;

import java.lang.reflect.Method;
import java.util.UUID;

/** Необязательные зависимости не входят в JAR. При ошибке интеграции запрещаем действие. */
public final class Protection {
    private final RPGPlugin plugin;
    private final Plugin clan = Bukkit.getPluginManager().getPlugin("ClanPlugin");
    private final Plugin guard = Bukkit.getPluginManager().getPlugin("WorldGuard");
    private Object manager;
    private Method byPlayer;
    private boolean warned;

    public Protection(RPGPlugin plugin) {
        this.plugin = plugin;
        if (clan != null) {
            try {
                manager = clan.getClass().getMethod("getClanManager").invoke(clan);
                byPlayer = manager.getClass().getMethod("getPlayerClan", UUID.class);
            } catch (ReflectiveOperationException | RuntimeException e) { warn(e); }
        }
    }

    private void warn(Exception e) {
        if (!warned) plugin.getLogger().warning("Защитная проверка не прошла, действие запрещено: " + e);
        warned = true;
    }

    private boolean sameClan(Player a, Player b) {
        if (clan == null) return false;
        if (!clan.isEnabled() || byPlayer == null) return true;
        try {
            // ClanManager возвращает объект из единой Map<String, Clan>.
            Object first = byPlayer.invoke(manager, a.getUniqueId());
            return first != null && first.equals(byPlayer.invoke(manager, b.getUniqueId()));
        } catch (ReflectiveOperationException | RuntimeException e) {
            warn(e);
            return true;
        }
    }

    private boolean sameTeam(Scoreboard board, Entity a, Entity b) {
        var team = board.getEntityTeam(a);
        return team != null && team.equals(board.getEntityTeam(b));
    }

    boolean opponents(Player a, Player b) {
        if (a.equals(b) || !a.getWorld().getPVP() || a.getWorld() != b.getWorld()) return false;
        return !sameTeam(Bukkit.getScoreboardManager().getMainScoreboard(), a, b)
                && !sameTeam(a.getScoreboard(), a, b) && !sameTeam(b.getScoreboard(), a, b)
                && !sameClan(a, b);
    }

    public boolean enemy(Player p, Entity target) {
        if (!(target instanceof LivingEntity t) || t.isDead() || !t.isValid() || t.isInvulnerable()
                || p.equals(t) || !p.canSee(t)) return false;
        if (t instanceof Player other)
            return other.getGameMode() != GameMode.CREATIVE && other.getGameMode() != GameMode.SPECTATOR
                    && opponents(p, other);
        if (t instanceof Tameable pet && pet.isTamed()) return false;
        if (sameTeam(Bukkit.getScoreboardManager().getMainScoreboard(), p, t)) return false;
        return t instanceof Enemy || plugin.getXp().isNeutralMob(t)
                || t instanceof Mob mob && p.equals(mob.getTarget());
    }

    // Даже владелец региона / администратор не должен разрушать его копьями.
    public boolean outsideRegions(Location at) {
        if (guard == null) return true;
        if (!guard.isEnabled()) return false;
        try {
            var loader = guard.getClass().getClassLoader();
            Class<?> wg = loader.loadClass("com.sk89q.worldguard.WorldGuard");
            Object platform = wg.getMethod("getPlatform").invoke(wg.getMethod("getInstance").invoke(null));
            Object container = platform.getClass().getMethod("getRegionContainer").invoke(platform);
            Object query = container.getClass().getMethod("createQuery").invoke(container);
            Object location = loader.loadClass("com.sk89q.worldedit.bukkit.BukkitAdapter")
                    .getMethod("adapt", Location.class).invoke(null, at);
            Object regions = query.getClass().getMethod("getApplicableRegions",
                    loader.loadClass("com.sk89q.worldedit.util.Location")).invoke(query, location);
            Class<?> set = loader.loadClass("com.sk89q.worldguard.protection.ApplicableRegionSet");
            return !(boolean) set.getMethod("isVirtual").invoke(regions)
                    && (int) set.getMethod("size").invoke(regions) == 0;
        } catch (ReflectiveOperationException | RuntimeException e) {
            warn(e);
            return false;
        }
    }

    void impact(Player p, Block block) {
        if (!plugin.rules().mayBreak(block.getType().name())) return;
        breakAllowed(p, block);
    }

    void cut(Player p, Block block) {
        Material type = block.getType();
        if (!plugin.getConfig().getStringList("swordsman.slash.allowed-blocks").contains(type.name())
                || type.getHardness() < 0 || type.getHardness() > plugin.rules().value("slash.max-hardness")) return;
        breakAllowed(p, block);
    }

    private void breakAllowed(Player p, Block block) {
        Material type = block.getType();
        if (block.getState() instanceof TileState
                || type.getHardness() < 0 || p.getGameMode() != GameMode.SURVIVAL) return;
        Location loc = block.getLocation();
        Location spawn = block.getWorld().getSpawnLocation();
        int radius = Bukkit.getSpawnRadius();
        if (radius > 0 && Math.max(Math.abs(spawn.getX() - loc.getX()), Math.abs(spawn.getZ() - loc.getZ())) <= radius) return;
        if (!outsideRegions(loc)) return;
        var check = new BlockBreakEvent(block, p);
        check.setDropItems(false);
        check.setExpToDrop(0);
        if (check.callEvent() && block.getType() == type) block.setType(Material.AIR, false);
    }
}
