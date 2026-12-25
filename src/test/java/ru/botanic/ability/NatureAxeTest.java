package ru.botanic.ability;

import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.event.block.*;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.junit.jupiter.api.*;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;
import ru.botanic.RPGPlugin;
import ru.botanic.items.BotanicItemType;
import ru.botanic.model.Progression;
import ru.botanic.model.RpgClass;

import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class NatureAxeTest {
    ServerMock server;
    RPGPlugin plugin;
    PlayerMock player;
    NatureAxe axe;
    Block log;

    @BeforeEach void setup() {
        server = MockBukkit.mock();
        plugin = MockBukkit.load(RPGPlugin.class);
        player = server.addPlayer();
        plugin.getClasses().chooseClass(player, RpgClass.BOTANIC);
        plugin.getXp().setXp(player, Progression.thresholdOfLevel(10), "test");
        player.getInventory().setItemInMainHand(plugin.getItems().create(BotanicItemType.AXE_2));
        log = player.getWorld().getBlockAt(-1, 67, -1);
        log.setType(Material.OAK_LOG);
        axe = new NatureAxe(plugin);
    }

    @AfterEach void close() { MockBukkit.unmock(); }

    private BlockPlaceEvent placeEvent() {
        return new BlockPlaceEvent(log, log.getState(), log.getRelative(BlockFace.DOWN),
                new ItemStack(log.getType()), server.addPlayer(), true, EquipmentSlot.HAND);
    }

    private int drops() {
        var item = log.getWorld().dropItem(log.getLocation(), new ItemStack(log.getType()));
        axe.drops(new BlockDropItemEvent(log, log.getState(), player, List.of(item)));
        return item.getItemStack().getAmount();
    }

    @Test void placementByAnotherPlayerAndStrippingPreventBonus() {
        assertEquals(2, drops());
        placeEvent().callEvent();
        assertTrue(new NatureAxe(plugin).placed(log));
        assertEquals(1, drops());
        log.setType(Material.STRIPPED_OAK_LOG);
        assertEquals(1, drops());
        var cancelled = new BlockBreakEvent(log, player);
        cancelled.setCancelled(true);
        cancelled.callEvent();
        server.getScheduler().performOneTick();
        assertTrue(axe.placed(log));
        axe.broken(new BlockBreakEvent(log, player));
        assertEquals(1, drops());
        log.setType(Material.AIR);
        server.getScheduler().performOneTick();
        log.setType(Material.OAK_LOG);
        assertEquals(2, drops());
    }

    @Test void pistonPreservesMixedOriginsAcrossChunkBoundary() {
        var denied = placeEvent();
        denied.setCancelled(true);
        denied.callEvent();
        assertFalse(axe.placed(log));
        placeEvent().callEvent();
        Block next = log.getRelative(BlockFace.EAST);
        next.setType(Material.OAK_LOG);
        assertFalse(axe.placed(log.getRelative(0, 16, 0)));
        var piston = log.getRelative(BlockFace.WEST);
        axe.extend(new BlockPistonExtendEvent(piston, List.of(log, next), BlockFace.EAST));
        assertFalse(axe.placed(log));
        assertTrue(axe.placed(next));
        assertFalse(axe.placed(next.getRelative(BlockFace.EAST)));
        axe.retract(new BlockPistonRetractEvent(piston, List.of(next), BlockFace.WEST));
        assertTrue(axe.placed(log));
        assertFalse(axe.placed(next));
    }
}
