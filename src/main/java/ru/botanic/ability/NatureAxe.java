package ru.botanic.ability;

import org.bukkit.GameMode;
import org.bukkit.NamespacedKey;
import org.bukkit.Tag;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.*;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.world.StructureGrowEvent;
import org.bukkit.persistence.PersistentDataType;
import ru.botanic.RPGPlugin;
import ru.botanic.items.BotanicItemType;

import java.util.ArrayList;
import java.util.BitSet;
import java.util.List;

/** Placement belongs to the block, regardless of who placed it or who chops it. */
public final class NatureAxe implements Listener {
    private final RPGPlugin plugin;

    public NatureAxe(RPGPlugin plugin) {
        this.plugin = plugin;
    }

    // One bit per position in a 16³ section. The chunk saves its own data with the world.
    private NamespacedKey section(Block b) {
        return plugin.key("placed_logs_" + (b.getY() >> 4));
    }

    private static int index(Block b) {
        return ((b.getY() & 15) << 8) | ((b.getZ() & 15) << 4) | (b.getX() & 15);
    }

    boolean placed(Block b) {
        byte[] bits = b.getChunk().getPersistentDataContainer().get(section(b), PersistentDataType.BYTE_ARRAY);
        return bits != null && BitSet.valueOf(bits).get(index(b));
    }

    private void mark(Block b, boolean value) {
        var data = b.getChunk().getPersistentDataContainer();
        var key = section(b);
        byte[] bytes = data.get(key, PersistentDataType.BYTE_ARRAY);
        if (bytes == null && !value) return;
        var bits = bytes == null ? new BitSet() : BitSet.valueOf(bytes);
        int pos = index(b);
        if (bits.get(pos) == value) return;
        bits.set(pos, value);
        if (bits.isEmpty()) data.remove(key);
        else data.set(key, PersistentDataType.BYTE_ARRAY, bits.toByteArray());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void place(BlockPlaceEvent event) {
        Block b = event.getBlockPlaced();
        if (event.canBuild() && Tag.LOGS.isTagged(b.getType())) mark(b, true);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void drops(BlockDropItemEvent event) {
        var type = event.getBlockState().getType();
        if (!Tag.LOGS.isTagged(type) || placed(event.getBlock())) return;
        var player = event.getPlayer();
        var items = plugin.getItems();
        if (player.getGameMode() == GameMode.CREATIVE
                || items.typeOf(player.getInventory().getItemInMainHand()) != BotanicItemType.AXE_2
                || !items.canUse(player, BotanicItemType.AXE_2)) return;

        // Modify just the vanilla log drop. A cancelled break or suppressed drop yields nothing.
        for (var item : event.getItems()) {
            var stack = item.getItemStack();
            if (stack.getType() == type && stack.getAmount() == 1) {
                stack.setAmount(2);
                item.setItemStack(stack);
                break;
            }
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void broken(BlockBreakEvent event) {
        Block b = event.getBlock();
        if (!Tag.LOGS.isTagged(b.getType()) || !placed(b)) return;
        // BlockDropItemEvent still needs the marker this tick. Keep it if a new log replaces it.
        plugin.getServer().getScheduler().runTask(plugin, () -> {
            if (b.getWorld().isChunkLoaded(b.getX() >> 4, b.getZ() >> 4)
                    && !Tag.LOGS.isTagged(b.getType())) mark(b, false);
        });
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void grow(StructureGrowEvent event) {
        for (var state : event.getBlocks()) {
            if (Tag.LOGS.isTagged(state.getType())) mark(state.getBlock(), false);
        }
    }

    private void destroyed(List<Block> blocks) {
        for (Block b : blocks) if (Tag.LOGS.isTagged(b.getType())) mark(b, false);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void explode(BlockExplodeEvent event) { destroyed(event.blockList()); }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void explode(EntityExplodeEvent event) { destroyed(event.blockList()); }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void burn(BlockBurnEvent event) { mark(event.getBlock(), false); }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void extend(BlockPistonExtendEvent event) { move(event.getBlocks(), event.getDirection()); }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void retract(BlockPistonRetractEvent event) { move(event.getBlocks(), event.getDirection()); }

    private void move(List<Block> blocks, BlockFace direction) {
        // Read the whole line before writing destinations, which may overlap other sources.
        var targets = new ArrayList<Block>();
        for (var b : blocks) {
            if (!Tag.LOGS.isTagged(b.getType())) continue;
            if (placed(b)) targets.add(b.getRelative(direction));
            mark(b, false);
        }
        for (var target : targets) mark(target, true);
    }
}
