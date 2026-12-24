package ru.botanic.shadow;

import org.bukkit.*;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.inventory.CraftItemEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;
import ru.botanic.RPGPlugin;

/** Install only on a disposable local test server, together with RPGPlugin. */
public class TridentLiveHarness extends JavaPlugin implements Listener {
    private RPGPlugin rpg;
    @Override public void onEnable() {
        rpg = (RPGPlugin) Bukkit.getPluginManager().getPlugin("RPGPlugin");
        Bukkit.getPluginManager().registerEvents(this, this);
        getCommand("tridenttest").setExecutor((sender, command, label, args) -> {
            Player p = Bukkit.getPlayerExact("SpearClient");
            Player target = Bukkit.getPlayerExact("SpearTarget");
            if (p == null || target == null) return true;
            if (args.length > 0 && args[0].equals("setup")) {
                var world = p.getWorld();
                for (int x=96;x<=106;x++) for (int z=96;z<=108;z++) {
                    world.getBlockAt(x,64,z).setType(Material.STONE);
                    for(int y=65;y<=68;y++) world.getBlockAt(x,y,z).setType(Material.AIR);
                }
                world.getBlockAt(102,65,100).setType(Material.CRAFTING_TABLE);
                p.setGameMode(GameMode.SURVIVAL);
                target.setGameMode(GameMode.SURVIVAL);
                p.teleport(new Location(world,100.5,65,100.5,0,0));
                target.teleport(new Location(world,100.5,65,105.5,180,0));
                p.setHealth(20); target.setHealth(20);
                p.setFoodLevel(20); target.setFoodLevel(20);
                p.setSaturation(0); target.setSaturation(0);
                p.setNoDamageTicks(0);target.setNoDamageTicks(0);
                p.getInventory().clear();target.getInventory().clear();
                rpg.getProfiles().resetProfile(p);
                rpg.getClasses().chooseClass(p,ru.botanic.model.RpgClass.SWORDSMAN);
                rpg.getXp().setXp(p,30000,"Live test");
                p.getInventory().addItem(new ItemStack(Material.DIAMOND,6),
                        new ItemStack(Material.IRON_SWORD),new ItemStack(Material.DIAMOND_SWORD),
                        new ItemStack(Material.NETHERITE_SWORD));
                getLogger().info("LIVE|SETUP|autoTridents=" + p.getInventory().all(Material.TRIDENT).size());
            } else if (args.length > 0 && args[0].equals("reset")) {
                target.setHealth(20);
                target.setNoDamageTicks(0);
                p.getInventory().setItemInMainHand(((org.bukkit.inventory.Recipe)Bukkit.getRecipe(rpg.key("shadow_trident_recipe"))).getResult());
                rpg.getProfiles().get(p).clearCooldown("shadow_spear");
            } else if (args.length > 0 && args[0].equals("recipe")) {
                p.openWorkbench(p.getWorld().getBlockAt(102,65,100).getLocation(),true);
            } else {
                getLogger().info("LIVE|CHECK|hp=" + target.getHealth() + "|charges=" +
                        rpg.shadows().charges(rpg.getProfiles().get(p),System.currentTimeMillis()) +
                        "|items=" + p.getInventory().all(Material.TRIDENT).size());
            }
            return true;
        });
    }
    @EventHandler public void join(PlayerJoinEvent e) {
        if (e.getPlayer().getName().startsWith("Spear")) e.getPlayer().setOp(true);
    }
    @EventHandler(priority=EventPriority.MONITOR) public void damage(EntityDamageByEntityEvent e) {
        getLogger().info("LIVE|DAMAGE|target=" + e.getEntity().getName() + "|raw=" + e.getDamage() +
                "|final=" + e.getFinalDamage() + "|cancelled=" + e.isCancelled());
    }
    @EventHandler(priority=EventPriority.MONITOR) public void craft(CraftItemEvent e) {
        getLogger().info("LIVE|CRAFT|player=" + e.getWhoClicked().getName() + "|cancelled=" + e.isCancelled());
    }
}
