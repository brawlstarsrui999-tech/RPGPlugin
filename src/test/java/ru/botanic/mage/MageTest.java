package ru.botanic.mage;

import org.bukkit.Material;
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
}
