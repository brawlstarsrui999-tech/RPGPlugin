package ru.botanic.mage;

import org.bukkit.Material;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.event.inventory.CraftItemEvent;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryAction;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.inventory.ItemStack;
import org.junit.jupiter.api.*;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;
import org.mockbukkit.mockbukkit.inventory.SimpleInventoryViewMock;
import org.mockbukkit.mockbukkit.inventory.WorkbenchInventoryMock;
import ru.botanic.RPGPlugin;
import ru.botanic.model.RpgClass;

import java.util.Arrays;
import static org.junit.jupiter.api.Assertions.*;

class MageTest {
    private ServerMock server;
    private RPGPlugin plugin;
    private PlayerMock player;

    @BeforeEach void start() {
        server=MockBukkit.mock();
        plugin=MockBukkit.load(RPGPlugin.class);
        player=server.addPlayer();
    }
    @AfterEach void stop() { MockBukkit.unmock(); }

    @Test void recipesMatchMaterialsAndEnforceClassAndLevel() {
        var view=new SimpleInventoryViewMock(player,new WorkbenchInventoryMock(player),
                player.getInventory(),InventoryType.WORKBENCH) {
            @Override public int convertSlot(int slot) { return slot; }
        };
        player.openInventory(view);
        for(var staff:MageItems.Staff.values()) {
            var grid=new ItemStack[9];
            Arrays.setAll(grid,i->new ItemStack(i==4?staff.icon:staff.ingredient==null?Material.BIRCH_PLANKS:staff.ingredient));
            var recipe=server.getCraftingRecipe(grid,player.getWorld());
            assertNotNull(recipe);
            assertEquals(staff,plugin.mage().items().staff(recipe.getResult()));
            assertEquals(staff.capacity,plugin.mage().items().mana(recipe.getResult(),staff));
            assertTrue(recipe.getResult().getItemMeta().isUnbreakable());
        }
        var furnace=server.getRecipe(plugin.key("mage_furnace"));
        assertNotNull(furnace);
        assertFalse(take(furnace,view));
        plugin.getClasses().chooseClass(player,RpgClass.MAGE);
        assertFalse(take(furnace,view));
        plugin.getXp().setXp(player,55000,"Test");
        assertTrue(take(furnace,view));
    }

    private boolean take(org.bukkit.inventory.Recipe recipe,SimpleInventoryViewMock view) {
        return new CraftItemEvent(recipe,view,InventoryType.SlotType.RESULT,0,
                ClickType.SHIFT_LEFT,InventoryAction.MOVE_TO_OTHER_INVENTORY).callEvent();
    }

    @Test void manaBelongsToItemAndSpellCooldownSurvivesRelog() {
        plugin.getClasses().chooseClass(player,RpgClass.MAGE);
        var items=plugin.mage().items();
        var first=items.create(MageItems.Staff.WOOD);
        var second=first.clone();
        items.setMana(first,MageItems.Staff.WOOD,25);
        var loaded=ItemStack.deserialize(first.serialize());
        assertEquals(25,items.mana(loaded,MageItems.Staff.WOOD));
        assertEquals(750,items.mana(second,MageItems.Staff.WOOD));
        player.getInventory().setItemInMainHand(first);
        assertFalse(plugin.mage().cast(player));
        assertEquals(25,items.mana(first,MageItems.Staff.WOOD));
        assertEquals(0,plugin.getProfiles().get(player).getCooldownRemaining(Spell.FIREFLY.key()));
        plugin.getProfiles().get(player).startCooldown(Spell.FIREFLY.key(),30000);
        player.disconnect();
        player.reconnect();
        player.getInventory().setItemInMainHand(second);
        assertFalse(plugin.mage().cast(player));
        assertTrue(plugin.getProfiles().get(player).getCooldownRemaining(Spell.FIREFLY.key())>0);
        assertEquals(750,items.mana(second,MageItems.Staff.WOOD));
    }

    @Test void magicDamageAndCustomCosts() {
        var rules=plugin.mage().rules();
        assertEquals(15,rules.damage(Spell.FIREBALL));
        assertEquals(36,rules.damage(Spell.RIFT));
        assertEquals(6,rules.damage(Spell.RUNE));
        assertEquals(30,rules.damage(Spell.RESONANCE));
        assertEquals(24,rules.fireDamage());
        plugin.getConfig().set("mage.damage-multiplier",1.5);
        plugin.getConfig().set("mage.spells.fireball.damage-hp",6);
        assertEquals(9,rules.damage(Spell.FIREBALL));
        plugin.getConfig().set("mage.spells.firefly.mana",1);
        plugin.getConfig().set("mage.spells.firefly.cooldown-seconds",2.5);
        assertEquals(2500,rules.cooldown(Spell.FIREFLY));
        assertEquals(1,rules.cost(Spell.FIREFLY));
    }

    @Test void passiveOnlyWhileHoldingStaffFromLevelTwelve() {
        plugin.getClasses().chooseClass(player,RpgClass.MAGE);
        var items=plugin.mage().items();
        var tier=MageItems.Staff.WOOD;
        var staff=items.create(tier);
        items.setMana(staff,tier,680);
        var inv=player.getInventory();
        inv.setItemInMainHand(staff);
        plugin.getXp().setXp(player,35000,"test");
        server.getScheduler().performTicks(300);
        assertEquals(680,items.mana(inv.getItemInMainHand(),tier));
        plugin.getXp().setXp(player,40000,"test");
        server.getScheduler().performTicks(298);
        assertEquals(680,items.mana(inv.getItemInMainHand(),tier));
        server.getScheduler().performTicks(2);
        assertEquals(730,items.mana(inv.getItemInMainHand(),tier));
        inv.setHeldItemSlot(1);
        server.getScheduler().performTicks(300);
        assertEquals(730,items.mana(inv.getItem(0),tier));
        inv.setHeldItemSlot(0);
        server.getScheduler().performTicks(300);
        assertEquals(750,items.mana(inv.getItemInMainHand(),tier));
    }

    private void fly(Spell mode) {
        plugin.getClasses().chooseClass(player,RpgClass.MAGE);
        plugin.getXp().setXp(player,30000,"test");
        plugin.getProfiles().get(player).setSelectedSpell(mode);
        player.getInventory().setItemInMainHand(plugin.mage().items().create(MageItems.Staff.WOOD));
        assertTrue(plugin.mage().cast(player));
    }

    @Test @SuppressWarnings("removal") void environmentStopsBuildingOnlyOnActualDamage() {
        fly(Spell.BUILD_FLIGHT);
        var fire = new EntityDamageEvent(player,EntityDamageEvent.DamageCause.FIRE,2);
        fire.setCancelled(true);
        fire.callEvent();
        assertTrue(player.isFlying());
        fire.setCancelled(false);
        fire.callEvent();
        assertFalse(player.isFlying());
        assertFalse(player.getAllowFlight());
        long left=plugin.getProfiles().get(player).getCooldownRemaining(Spell.BUILD_FLIGHT.key());
        assertTrue(left>149000 && left<=150000);
    }

    @Test @SuppressWarnings("removal") void hittingAnotherPlayerEndsBuilding() {
        fly(Spell.BUILD_FLIGHT);
        new EntityDamageByEntityEvent(player,server.addPlayer(),EntityDamageEvent.DamageCause.ENTITY_ATTACK,2).callEvent();
        assertFalse(player.isFlying());
        assertFalse(player.getAllowFlight());
    }

    @Test @SuppressWarnings("removal") void combatFlightSurvivesBothHits() {
        fly(Spell.COMBAT_FLIGHT);
        var other=server.addPlayer();
        new EntityDamageByEntityEvent(player,other,EntityDamageEvent.DamageCause.ENTITY_ATTACK,2).callEvent();
        new EntityDamageByEntityEvent(other,player,EntityDamageEvent.DamageCause.ENTITY_ATTACK,2).callEvent();
        assertTrue(player.hasPotionEffect(PotionEffectType.LEVITATION));
        assertEquals(0,plugin.getProfiles().get(player).getCooldownRemaining(Spell.BUILD_FLIGHT.key()));
    }
}
