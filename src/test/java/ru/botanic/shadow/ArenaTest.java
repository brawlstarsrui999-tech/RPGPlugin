package ru.botanic.shadow;

import com.destroystokyo.paper.event.player.PlayerLaunchProjectileEvent;
import org.bukkit.*;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Entity;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent.DamageCause;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;
import org.junit.jupiter.api.*;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;
import org.mockbukkit.mockbukkit.entity.TridentMock;
import org.mockbukkit.mockbukkit.world.WorldMock;
import ru.botanic.RPGPlugin;
import ru.botanic.model.RpgClass;

import java.util.*;
import java.util.function.Predicate;

import static org.junit.jupiter.api.Assertions.*;

class ArenaTest {
    private ServerMock server;
    private RPGPlugin plugin;
    private PlayerMock p;
    private Arena arena;

    // MockBukkit не реализует эти перегрузки rayTrace. Стена поперёк Z, цели в порядке добавления.
    static class Arena extends WorldMock {
        final List<Entity> targets = new ArrayList<>();
        final BoundingBox wall = new BoundingBox(-10, 60, 4, 10, 80, 5);

        @Override public RayTraceResult rayTraceBlocks(Location a, Vector d, double range, FluidCollisionMode mode, boolean passable) {
            return wall.rayTrace(a.toVector(), d, range);
        }

        @Override public RayTraceResult rayTrace(Location a, Vector d, double range, FluidCollisionMode mode,
                                                boolean passable, double size, Predicate<? super Entity> filter) {
            var result = rayTraceBlocks(a,d,range,mode,passable);
            double best = result == null ? range : result.getHitPosition().distance(a.toVector());
            for (Entity t : targets) {
                if (!filter.test(t)) continue;
                var collision = t.getBoundingBox().rayTrace(a.toVector(),d,best);
                if (collision != null) {
                    result = new RayTraceResult(collision.getHitPosition(), t);
                    best = collision.getHitPosition().distance(a.toVector());
                }
            }
            return result;
        }

        @Override public Collection<Entity> getNearbyEntities(BoundingBox box) {
            return targets.stream().filter(t -> t.getBoundingBox().overlaps(box)).toList();
        }
    }

    private PlayerMock target(double x, double z, boolean cancel) {
        PlayerMock t = new PlayerMock(server, "Target" + arena.targets.size()) {
            @Override public BoundingBox getBoundingBox() {
                return BoundingBox.of(getLocation().add(0,.9,0), .3,.9,.3);
            }
            // В MockBukkit damage(double, Entity) напрямую меняет HP без события.
            @Override @SuppressWarnings("removal") public void damage(double value, Entity source) {
                var event = new EntityDamageByEntityEvent(source, this, DamageCause.ENTITY_ATTACK, value);
                event.setCancelled(cancel);
                if (event.callEvent()) super.damage(event.getFinalDamage(), source);
            }
        };
        server.addPlayer(t);
        t.teleport(new Location(arena, x, 65, z));
        arena.targets.add(t);
        return t;
    }

    @BeforeEach void start() {
        server = MockBukkit.mock();
        arena = new Arena();
        arena.setName("arena");
        arena.setPVP(true);
        server.addWorld(arena);
        plugin = MockBukkit.load(RPGPlugin.class);
        p = server.addPlayer();
        p.teleport(new Location(arena,0,65,0));
        plugin.getClasses().chooseClass(p, RpgClass.SWORDSMAN);
        plugin.getXp().setXp(p, 30000, "Тест");
        p.getInventory().setItemInMainHand(new ShadowTrident(plugin).create());
    }

    @AfterEach void stop() { MockBukkit.unmock(); }

    private void slash() {
        var sword = new ItemStack(Material.IRON_SWORD);
        p.getInventory().setItemInMainHand(sword);
        new PlayerInteractEvent(p, Action.RIGHT_CLICK_AIR, sword, null, BlockFace.SELF, EquipmentSlot.HAND).callEvent();
        server.getScheduler().performTicks(8);
    }

    @Test void slashHitsOnceIgnoresWallAndCancelledTargets() {
        var victim = target(0,2,false);
        var second = target(1.2,3,false);
        for(var t:List.of(victim,second)) {
            t.getAttribute(org.bukkit.attribute.Attribute.MAX_HEALTH).setBaseValue(40);
            t.setHealth(40);
        }
        var denied = target(-1,2,true);
        var behind = target(0,5,false);
        slash();
        assertEquals(16.25, victim.getHealth());
        assertEquals(16.25, second.getHealth());
        assertEquals(20, denied.getHealth());
        assertEquals(0, denied.getVelocity().length());
        assertEquals(20, behind.getHealth());
    }

    @Test void allyAndSelfAreImmune() {
        var ally = target(0, 2, false);
        var team = server.getScoreboardManager().getMainScoreboard().registerNewTeam("partners");
        team.addEntry(p.getName());
        team.addEntry(ally.getName());
        slash();
        assertEquals(20, ally.getHealth());
        assertEquals(20, p.getHealth());
    }

    @Test void bladeLocksPositionAndCutsSoulOnlyOnConfirmedHit() {
        var main = target(0, 2, false);
        var escaped = target(.6, 3, false);
        var denied = target(-.7, 2, true);
        plugin.getConfig().set("swordsman.blade.charge-seconds", 1);
        plugin.getXp().setXp(p, 55_000, "Тест");
        p.getInventory().setItemInMainHand(new ItemStack(Material.IRON_SWORD));
        main.getAttribute(org.bukkit.attribute.Attribute.MAX_HEALTH).setBaseValue(40);
        main.setHealth(40);
        main.damage(2, p);
        assertEquals(37.84, main.getHealth(), 1e-6);
        long now = System.currentTimeMillis() + 1100;
        plugin.shadows().tick(now);
        assertTrue(plugin.shadows().bladeStatus(p, now).startsWith("Удар"));
        escaped.teleport(new Location(arena, 3,65,2));
        p.teleport(new Location(arena, 1,65,0,90,0));
        plugin.shadows().tick(now + 2999);
        assertEquals(37.84, main.getHealth(), 1e-6);
        plugin.shadows().tick(now + 3000);
        assertEquals(15.34, main.getHealth(), 1e-6);
        assertEquals(36, main.getAttribute(org.bukkit.attribute.Attribute.MAX_HEALTH).getValue());
        for (var t : List.of(escaped, denied)) {
            assertEquals(20, t.getHealth());
            assertEquals(20, t.getAttribute(org.bukkit.attribute.Attribute.MAX_HEALTH).getValue());
        }
        assertFalse(plugin.shadows().bladeStatus(p, now + 3000).startsWith("Удар"));
    }

    @Test void pvpRewardRequiresPlayTimeAndRespectsPairLimit() {
        var other = target(0,2,false);
        other.setKiller(p);
        var source = org.bukkit.damage.DamageSource.builder(org.bukkit.damage.DamageType.PLAYER_ATTACK)
                .withCausingEntity(p).build();
        var pr = plugin.getProfiles().get(p);
        for (int ticks : new int[]{71_999, 72_000, 90_000}) {
            other.setStatistic(Statistic.PLAY_ONE_MINUTE, ticks);
            new org.bukkit.event.entity.PlayerDeathEvent(other, source, new ArrayList<>(), 0, null, true).callEvent();
            assertEquals(ticks < 72000 ? 30000 : 30750, pr.getXp());
        }
        assertTrue(pr.getCooldownRemaining("victim_" + other.getUniqueId()) > 0);
    }

    @Test void softBlocksBreakWithoutLootAndHardBlocksRemain() {
        server.setSpawnRadius(0);
        p.setGameMode(GameMode.SURVIVAL);
        var soft = arena.getBlockAt(0, 66, 4);
        soft.setType(Material.DIRT);
        new Protection(plugin).cut(p, soft);
        assertEquals(Material.AIR, soft.getType());
        var hard = arena.getBlockAt(0, 66, 4);
        hard.setType(Material.OBSIDIAN);
        new Protection(plugin).cut(p, hard);
        assertEquals(Material.OBSIDIAN, hard.getType());
    }

    @Test void tridentDropsNormallyAtDeath() {
        var tool = p.getInventory().getItemInMainHand();
        var source = org.bukkit.damage.DamageSource.builder(org.bukkit.damage.DamageType.GENERIC).build();
        var drops = new ArrayList<>(List.of(tool, tool.clone()));
        var event = new org.bukkit.event.entity.PlayerDeathEvent(p, source, drops, 0, null, true);
        event.setKeepInventory(false);
        event.callEvent();
        assertEquals(2,event.getDrops().size());
        assertTrue(event.getItemsToKeep().isEmpty());
    }

    @Test void worldPvpOff() {
        var other = target(0,2,false);
        arena.setPVP(false);
        slash();
        assertEquals(20, other.getHealth());
    }

    @Test void releaseWithoutVanillaLaunchFiresAndShortDrawDoesNot() {
        var target = target(0,2,false);
        var tool = p.getInventory().getItemInMainHand();
        for (int ticks : new int[]{5,10}) {
            new PlayerInteractEvent(p,Action.RIGHT_CLICK_AIR,tool,null,BlockFace.SELF,EquipmentSlot.HAND).callEvent();
            new io.papermc.paper.event.player.PlayerStopUsingItemEvent(p,tool,ticks).callEvent();
            server.getScheduler().performTicks(1);
            assertEquals(ticks < 10 ? 20 : 2.5, target.getHealth());
        }
    }

    @Test void spearDoesNotDamageProtectedTargetsOrPassWalls() {
        var denied = target(0,2,true);
        var behind = target(0,5,false);
        plugin.shadows().shoot(p);
        assertEquals(20,denied.getHealth());
        assertEquals(20,behind.getHealth());
    }

    @Test void throwOneAtNearestEnemyAndBlockSecondLaunch() {
        var far = target(0,3,false);
        var close = target(0,2,false);
        var pr = plugin.getProfiles().get(p);
        var item = p.getInventory().getItemInMainHand();
        assertEquals(Material.TRIDENT, item.getType());
        assertEquals(2, plugin.shadows().charges(pr,System.currentTimeMillis()));
        for (int i=0; i<2; i++) {
            var event = new PlayerLaunchProjectileEvent(p, item, new TridentMock(server, UUID.randomUUID()));
            assertFalse(event.callEvent());
            assertFalse(event.shouldConsume());
        }
        assertEquals(1, plugin.shadows().charges(pr,System.currentTimeMillis()));
        assertEquals(2.5, close.getHealth());
        assertEquals(20, far.getHealth());
    }
}
