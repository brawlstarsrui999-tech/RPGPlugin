package ru.botanic.shadow;

import org.bukkit.Material;
import org.bukkit.attribute.Attribute;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.block.BlockFace;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.junit.jupiter.api.*;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;
import ru.botanic.RPGPlugin;
import ru.botanic.gui.BotanicGuiHolder;
import ru.botanic.model.RpgClass;

import static org.junit.jupiter.api.Assertions.*;

class ServerTest {
    private ServerMock server;
    private RPGPlugin plugin;
    private PlayerMock p;

    @BeforeEach void start() {
        server = MockBukkit.mock();
        plugin = MockBukkit.load(RPGPlugin.class);
        p = server.addPlayer();
    }
    @AfterEach void stop() { MockBukkit.unmock(); }

    @Test void joinOpensChoiceAfterFifteenSeconds() {
        var chosen = server.addPlayer();
        plugin.getClasses().chooseClass(chosen, RpgClass.BOTANIC);
        server.getScheduler().performTicks(299);
        assertNull(p.getOpenInventory().getTopInventory());
        server.getScheduler().performTicks(1);
        assertEquals("choose", ((BotanicGuiHolder)p.getOpenInventory().getTopInventory().getHolder()).getScreen());
        assertNull(chosen.getOpenInventory().getTopInventory());
    }

    @Test void menusAndClassLock() {
        plugin.getGui().openMain(p);
        assertEquals(Material.NETHERITE_SWORD, p.getOpenInventory().getItem(24).getType());
        assertTrue(plugin.getClasses().chooseClass(p, RpgClass.SWORDSMAN));
        assertFalse(plugin.getClasses().chooseClass(p, RpgClass.BOTANIC));
        plugin.getGui().openMain(p);
        assertEquals("shadow-hub", ((BotanicGuiHolder)p.getOpenInventory().getTopInventory().getHolder()).getScreen());
        plugin.getGui().openAbilities(p);
        var inv = p.getOpenInventory().getTopInventory();
        assertEquals("shadow", ((BotanicGuiHolder)inv.getHolder()).getScreen());
        for (int slot : new int[]{29,31,33}) assertEquals(Material.GRAY_DYE, inv.getItem(slot).getType());
        plugin.getGui().openXp(p);
        assertEquals("shadow-levels", ((BotanicGuiHolder)p.getOpenInventory().getTopInventory().getHolder()).getScreen());
    }

    @Test void dashAndLanding() {
        plugin.getClasses().chooseClass(p, RpgClass.SWORDSMAN);
        plugin.getXp().setXp(p, 16000, "Тест");
        p.setOnGround(true);
        p.setSneaking(true);
        var sword = new ItemStack(Material.IRON_SWORD);
        p.getInventory().setItemInMainHand(sword);
        var swap = new org.bukkit.event.player.PlayerSwapHandItemsEvent(p, null, sword);
        swap.callEvent();
        assertTrue(swap.isCancelled());
        assertTrue(plugin.getProfiles().get(p).getCooldownRemaining("shadow_dash") > 0);
        assertTrue(p.getVelocity().length() > .9);
        var fall = new org.bukkit.event.entity.EntityDamageEvent(p,
                org.bukkit.event.entity.EntityDamageEvent.DamageCause.FALL, 8);
        fall.callEvent();
        assertEquals(6, fall.getDamage());
    }

    @Test void botanicStillHasItsOwnGifts() {
        assertTrue(plugin.getClasses().chooseClass(p, RpgClass.BOTANIC));
        plugin.getXp().addXp(p, 30_000, "Тест");
        assertTrue(plugin.getProfiles().get(p).getClaimedGifts().contains("level_10"));
        assertFalse(p.getInventory().contains(Material.TRIDENT));
        assertTrue(plugin.getAbilities().hasAbility(p, 10));
    }

    @Test void tridentAndCooldownsSurviveRelogAndLevelChanges() {
        plugin.getClasses().chooseClass(p, RpgClass.SWORDSMAN);
        plugin.getXp().addXp(p, 30_000, "Тест");
        var pr = plugin.getProfiles().get(p);
        assertFalse(plugin.getAbilities().hasAbility(p, 10));
        assertEquals(1, p.getInventory().all(Material.TRIDENT).size());
        assertTrue(pr.shadow().spend(2, System.currentTimeMillis(), 60_000));
        pr.startCooldown("shadow_spear", 2000);
        pr.startCooldown("shadow_slash", 120_000);
        pr.startCooldown("victim_test", 259_200_000);
        p.disconnect();
        p.reconnect();
        var reloaded = plugin.getProfiles().get(p);
        assertNotSame(pr, reloaded);
        assertEquals(10, reloaded.getLevel());
        assertEquals(1, plugin.shadows().charges(reloaded, System.currentTimeMillis()));
        assertTrue(reloaded.getCooldownRemaining("shadow_slash") > 0);
        assertTrue(reloaded.getCooldownRemaining("victim_test") > 0);
        plugin.getXp().setXp(p, 0, "Тест");
        plugin.getXp().setXp(p, 85_000, "Тест");
        assertEquals(1, p.getInventory().all(Material.TRIDENT).size());
        assertEquals(3, plugin.shadows().charges(reloaded, System.currentTimeMillis()));
        plugin.getGui().openMain(p);
        assertEquals(Material.TRIDENT, p.getOpenInventory().getItem(29).getType());
    }

    @Test void fullInventoryDefersGrantAndCopiesAreRemoved() {
        plugin.getClasses().chooseClass(p, RpgClass.SWORDSMAN);
        for (int i = 0; i < 36; i++) p.getInventory().setItem(i, new ItemStack(Material.STONE));
        plugin.getXp().setXp(p, 30_000, "Тест");
        assertFalse(plugin.getProfiles().get(p).shadow().issued());
        p.getInventory().clear(0);
        plugin.getGui().openMain(p);
        var item = p.getInventory().getItem(0);
        assertEquals(Material.TRIDENT, item.getType());
        p.getInventory().setItem(1, item.clone());
        var guard = new ShadowTrident(plugin);
        guard.audit(p, plugin.getProfiles().get(p));
        assertEquals(1, p.getInventory().all(Material.TRIDENT).size());
        var other = server.addPlayer();
        other.getInventory().setItem(0, item.clone());
        assertFalse(guard.equipped(other, plugin.getProfiles().get(other)));
        guard.audit(other, plugin.getProfiles().get(other));
        assertFalse(other.getInventory().contains(Material.TRIDENT));
    }

    @Test void soulExpiryRestoresMaximumOnly() {
        var pr = plugin.getProfiles().get(p);
        pr.shadow().wound(System.currentTimeMillis() + 60_000);
        server.getScheduler().performTicks(2);
        var hp = p.getAttribute(Attribute.MAX_HEALTH);
        assertEquals(16, hp.getValue());
        p.setHealth(9);
        p.disconnect();
        p.reconnect();
        pr = plugin.getProfiles().get(p);
        assertEquals(16, hp.getValue());
        pr.shadow().wound(System.currentTimeMillis() + 60_000);
        server.getScheduler().performTicks(2);
        assertEquals(16, hp.getValue());
        pr.shadow().wound(1);
        server.getScheduler().performTicks(2);
        assertEquals(20, hp.getValue());
        assertEquals(9, p.getHealth());
    }

    @Test void rightClickStartsOnlyOneCooldown() {
        plugin.getClasses().chooseClass(p, RpgClass.SWORDSMAN);
        plugin.getXp().setXp(p, 6000, "Тест");
        ItemStack sword = new ItemStack(Material.IRON_SWORD);
        p.getInventory().setItemInMainHand(sword);
        var pr = plugin.getProfiles().get(p);
        for (int i=0; i<2; i++) {
            new PlayerInteractEvent(p, Action.RIGHT_CLICK_AIR, sword, null, BlockFace.SELF, EquipmentSlot.HAND).callEvent();
            assertTrue(pr.getCooldownRemaining("shadow_slash") > 104_000);
        }
    }
}
