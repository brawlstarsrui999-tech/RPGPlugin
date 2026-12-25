package ru.botanic.mage;

import ru.botanic.items.TwixModels;
import org.bukkit.*;
import org.bukkit.block.Furnace;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.Waterlogged;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.block.*;
import org.bukkit.event.inventory.*;
import org.bukkit.event.world.ChunkLoadEvent;
import org.bukkit.event.world.ChunkUnloadEvent;
import org.bukkit.inventory.*;
import org.bukkit.inventory.recipe.CraftingBookCategory;
import org.bukkit.persistence.PersistentDataType;
import ru.botanic.RPGPlugin;
import ru.botanic.Util;

import java.util.*;

public final class MageItems implements Listener {
    public enum Staff {
        WOOD("Деревянный", Material.WOODEN_SHOVEL, null, 1,750,"#EAC087"),
        STONE("Каменный",Material.STONE_SHOVEL,Material.COBBLESTONE,5,2000,"#AFC7DC"),
        IRON("Железный",Material.IRON_SHOVEL,Material.IRON_INGOT,10,5000,"#CFEAFF"),
        DIAMOND("Алмазный",Material.DIAMOND_SHOVEL,Material.DIAMOND,15,7500,"#52EFF8"),
        NETHERITE("Незеритовый",Material.NETHERITE_SHOVEL,Material.NETHERITE_INGOT,20,10000,"#AD91FF");

        public final String label, color;
        public final Material icon, ingredient;
        public final int level, capacity;
        Staff(String label, Material icon, Material ingredient, int level, int capacity, String color) {
            this.label=label; this.icon=icon; this.ingredient=ingredient; this.level=level; this.capacity=capacity; this.color=color;
        }
    }

    private final RPGPlugin plugin;
    private final NamespacedKey staffKey, manaKey, furnaceKey, chargeKey;
    private final Map<NamespacedKey,Integer> recipes = new HashMap<>();
    private final Set<Location> furnaces = new HashSet<>();
    private static final List<BlockFace> ADJACENT = List.of(BlockFace.UP,BlockFace.DOWN,BlockFace.NORTH,BlockFace.SOUTH,BlockFace.EAST,BlockFace.WEST);

    MageItems(RPGPlugin plugin) {
        this.plugin=plugin;
        staffKey=plugin.key("mage_staff");
        manaKey=plugin.key("mage_mana");
        furnaceKey=plugin.key("mage_furnace");
        chargeKey=plugin.key("mage_furnace_charge");
    }

    public Staff staff(ItemStack item) {
        if (item == null) return null;
        String id=item.getPersistentDataContainer().get(staffKey,PersistentDataType.STRING);
        for (Staff tier:Staff.values()) if(tier.name().equals(id) && item.getType()==tier.icon) return tier;
        return null;
    }

    public boolean allowed(Player p,int level) {
        var profile=plugin.getProfiles().get(p);
        return profile.isMage() && profile.getLevel()>=level;
    }

    public int capacity(Staff staff) {
        return Math.max(1,plugin.getConfig().getInt("mage.staff-capacity."+staff.name().toLowerCase(Locale.ROOT),staff.capacity));
    }
    public int chargeMana() { return Math.max(1,plugin.getConfig().getInt("mage.furnace.mana")); }
    public double chargeSeconds() { return Math.max(.5,plugin.getConfig().getDouble("mage.furnace.charge-seconds")); }

    public ItemStack create(Staff staff) {
        ItemStack item=new ItemStack(staff.icon);
        item.editMeta(meta -> {
            meta.setItemModel(TwixModels.key("mage/staff_"+staff.name()));
            meta.setUnbreakable(true);
            meta.setMaxStackSize(1);
            meta.setEnchantmentGlintOverride(true);
            meta.displayName(Util.mm("<"+staff.color+"><b>✦ "+staff.label+" посох"));
            meta.getPersistentDataContainer().set(staffKey,PersistentDataType.STRING,staff.name());
        });
        setMana(item,staff,capacity(staff));
        return item;
    }

    public int mana(ItemStack item,Staff staff) {
        return Math.clamp(item.getPersistentDataContainer().getOrDefault(manaKey,PersistentDataType.INTEGER,0),0,capacity(staff));
    }

    void setMana(ItemStack item,Staff staff,int amount) {
        int stored=Math.clamp(amount,0,capacity(staff));
        item.editMeta(meta -> {
            meta.getPersistentDataContainer().set(manaKey,PersistentDataType.INTEGER,stored);
            meta.lore(List.of(Util.mm("<gray>Только для Мага • уровень "+staff.level),
                    Util.mm("<aqua>✦ Мана <white>"+stored+" / "+capacity(staff)),
                    Util.mm("<gray>ПКМ • выбрать заклинание"),Util.mm("<gray>ЛКМ • применить заклинание")));
        });
    }

    public ItemStack furnaceItem() {
        var item=Util.item(Material.FURNACE,"<gradient:#50E8FF:#FFD47B><b>✦ Печь маны",
                "<gray>Только для Мага • уровень 15","<aqua>Посох + ведро воды • "+chargeMana()+" маны за "+MageRules.n(chargeSeconds())+" с",
                "<gray>Полный заряд • одно восстановление "+chargeMana()+" маны");
        item.editMeta(meta -> {
            meta.setItemModel(TwixModels.key("mage/furnace"));
            meta.getPersistentDataContainer().set(furnaceKey,PersistentDataType.BYTE,(byte)1);
        });
        return item;
    }

    void enable() {
        for (Staff staff:Staff.values()) {
            var ring=staff.ingredient==null ? new RecipeChoice.MaterialChoice(Tag.PLANKS) : new RecipeChoice.MaterialChoice(staff.ingredient);
            register("mage_staff_"+staff.name().toLowerCase(Locale.ROOT),create(staff),staff.icon,ring,staff.level);
        }
        register("mage_furnace",furnaceItem(),Material.FURNACE,new RecipeChoice.MaterialChoice(Material.NETHERITE_INGOT),15);
        for (World world:Bukkit.getWorlds()) for(Chunk chunk:world.getLoadedChunks()) load(chunk);
    }

    private void register(String id,ItemStack result,Material center,RecipeChoice ring,int level) {
        var key=plugin.key(id);
        recipes.put(key,level);
        var recipe=new ShapedRecipe(key,result).shape("RRR","RCR","RRR");
        recipe.setIngredient('R',ring);
        recipe.setIngredient('C',center);
        recipe.setCategory(CraftingBookCategory.EQUIPMENT);
        Bukkit.removeRecipe(key);
        Bukkit.addRecipe(recipe);
    }

    void disable() { recipes.keySet().forEach(Bukkit::removeRecipe); furnaces.clear(); }

    private Integer recipeLevel(Recipe recipe) {
        return recipe instanceof Keyed keyed ? recipes.get(keyed.getKey()) : null;
    }

    @EventHandler public void prepare(PrepareItemCraftEvent e) {
        Integer level=recipeLevel(e.getRecipe());
        if(level!=null && (!(e.getView().getPlayer() instanceof Player p) || !allowed(p,level)))
            e.getInventory().setResult(null);
    }
    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true) public void craft(CraftItemEvent e) {
        Integer level=recipeLevel(e.getRecipe());
        if(level!=null && (!(e.getWhoClicked() instanceof Player p) || !allowed(p,level))) e.setCancelled(true);
    }
    @EventHandler(ignoreCancelled=true) public void crafter(CrafterCraftEvent e) {
        if(recipeLevel(e.getRecipe())!=null) e.setCancelled(true);
    }

    private boolean tagged(Furnace f) { return f.getPersistentDataContainer().has(furnaceKey,PersistentDataType.BYTE); }
    private boolean furnaceItem(ItemStack item) {
        return item.getPersistentDataContainer().has(furnaceKey,PersistentDataType.BYTE);
    }
    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true) public void place(BlockPlaceEvent e) {
        if(furnaceItem(e.getItemInHand()) && !allowed(e.getPlayer(),15)) e.setCancelled(true);
    }
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true) public void placed(BlockPlaceEvent e) {
        if(!furnaceItem(e.getItemInHand()) || !(e.getBlockPlaced().getState() instanceof Furnace f)) return;
        f.getPersistentDataContainer().set(furnaceKey,PersistentDataType.BYTE,(byte)1);
        int stored=e.getItemInHand().getPersistentDataContainer().getOrDefault(chargeKey,PersistentDataType.INTEGER,0);
        f.customName(Util.mm("<aqua>✦ <gold>Печь маны"));
        f.update();
        var storage=f.getChunk().getPersistentDataContainer();
        storage.set(storageKey(f.getLocation(),"charge"),PersistentDataType.INTEGER,Math.clamp(stored,0,1000));
        storage.remove(storageKey(f.getLocation(),"ready"));
        furnaces.add(f.getLocation());
    }
    @EventHandler(ignoreCancelled=true) public void drop(BlockDropItemEvent e) {
        if(!(e.getBlockState() instanceof Furnace f) || !tagged(f)) return;
        var data=f.getChunk().getPersistentDataContainer();
        int charge=data.getOrDefault(storageKey(f.getLocation(),"charge"),PersistentDataType.INTEGER,0);
        data.remove(storageKey(f.getLocation(),"charge"));
        data.remove(storageKey(f.getLocation(),"ready"));
        furnaces.remove(f.getLocation());
        for(var drop:e.getItems()) if(drop.getItemStack().getType()==Material.FURNACE) {
            ItemStack item=furnaceItem();
            item.editMeta(meta -> meta.getPersistentDataContainer().set(chargeKey,PersistentDataType.INTEGER,charge));
            drop.setItemStack(item);
        }
    }
    @EventHandler public void chunk(ChunkLoadEvent e) { load(e.getChunk()); }
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true) public void unload(ChunkUnloadEvent e) {
        var chunk=e.getChunk();
        furnaces.removeIf(loc -> loc.getWorld()==chunk.getWorld() && loc.getBlockX()>>4==chunk.getX()
                && loc.getBlockZ()>>4==chunk.getZ());
    }
    private void load(Chunk chunk) {
        for(var state:chunk.getTileEntities()) if(state instanceof Furnace f && tagged(f)) furnaces.add(f.getLocation());
    }

    @EventHandler(ignoreCancelled=true) public void open(InventoryOpenEvent e) {
        if(e.getInventory().getHolder() instanceof Furnace f && tagged(f)
                && (!(e.getPlayer() instanceof Player p) || !allowed(p,15))) e.setCancelled(true);
    }

    boolean isMana(Inventory inv) { return inv!=null && inv.getHolder() instanceof Furnace f && tagged(f); }
    @EventHandler(ignoreCancelled=true) public void hopper(InventoryMoveItemEvent e) {
        if(isMana(e.getSource()) || isMana(e.getDestination())) e.setCancelled(true);
    }
    @EventHandler(ignoreCancelled=true) public void burn(FurnaceBurnEvent e) {
        if(e.getBlock().getState() instanceof Furnace f && tagged(f)) e.setCancelled(true);
    }
    @EventHandler(ignoreCancelled=true) public void smelt(FurnaceSmeltEvent e) {
        if(e.getBlock().getState() instanceof Furnace f && tagged(f)) e.setCancelled(true);
    }
    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true) public void click(InventoryClickEvent e) {
        if(!isMana(e.getView().getTopInventory())) return;
        if(!(e.getWhoClicked() instanceof Player p) || !allowed(p,15) || e.isShiftClick()
                || e.getAction()==InventoryAction.COLLECT_TO_CURSOR) { e.setCancelled(true); return; }
        if(e.getRawSlot()<0 || e.getRawSlot()>2) return;
        var cursor=e.getCursor();
        // Custom input must also work when the vanilla slot reports NOTHING.
        if((e.getRawSlot()==0 && staff(cursor)!=null || e.getRawSlot()==1 && cursor.getType()==Material.WATER_BUCKET)
                && (e.getClick()==ClickType.LEFT || e.getClick()==ClickType.RIGHT)) {
            e.setCancelled(true);
            var inventory=e.getView().getTopInventory();
            ItemStack previous=inventory.getItem(e.getRawSlot());
            if(previous!=null && !previous.getType().isAir()) return;
            inventory.setItem(e.getRawSlot(),cursor.asOne());
            e.getView().setCursor(cursor.getAmount()==1?new ItemStack(Material.AIR):cursor.asQuantity(cursor.getAmount()-1));
            return;
        }
        switch(e.getAction()) {
            case PLACE_ALL,PLACE_SOME,PLACE_ONE,SWAP_WITH_CURSOR -> {
                if(e.getRawSlot()==0 ? staff(cursor)==null : e.getRawSlot()!=1 || cursor.getType()!=Material.WATER_BUCKET)
                    e.setCancelled(true);
            }
            case HOTBAR_SWAP,HOTBAR_MOVE_AND_READD,CLONE_STACK -> e.setCancelled(true);
            default -> { }
        }
    }
    @EventHandler(ignoreCancelled=true) public void drag(InventoryDragEvent e) {
        if(isMana(e.getView().getTopInventory()) && (e.getRawSlots().stream().anyMatch(slot -> slot<3)
                || !(e.getWhoClicked() instanceof Player p) || !allowed(p,15))) e.setCancelled(true);
    }

    private NamespacedKey storageKey(Location location,String suffix) {
        return plugin.key("furnace_"+location.getBlockX()+"_"+location.getBlockY()+"_"+location.getBlockZ()+"_"+suffix);
    }

    void tick(long now) {
        var iter=furnaces.iterator();
        while(iter.hasNext()) {
            Location loc=iter.next();
            if(!loc.isChunkLoaded() || !(loc.getBlock().getState() instanceof Furnace furnace) || !tagged(furnace)) {
                iter.remove();
                continue;
            }
            var data=loc.getChunk().getPersistentDataContainer();
            NamespacedKey storedCharge=storageKey(loc,"charge");
            NamespacedKey storedReady=storageKey(loc,"ready");
            FurnaceInventory inventory=furnace.getInventory();
            ItemStack tool=inventory.getSmelting();
            Staff tier=staff(tool);
            int charge=data.getOrDefault(storedCharge,PersistentDataType.INTEGER,0);
            long ready=data.getOrDefault(storedReady,PersistentDataType.LONG,0L);
            boolean submerged=ADJACENT.stream().map(loc.getBlock()::getRelative).anyMatch(block ->
                    block.getType()==Material.WATER || block.getBlockData() instanceof Waterlogged water && water.isWaterlogged());
            ItemStack fuel=inventory.getFuel();
            boolean bucket=fuel!=null && fuel.getType()==Material.WATER_BUCKET && fuel.getAmount()==1;

            ItemStack output=inventory.getResult();
            boolean space=output==null || output.getType()==Material.BUCKET && output.getAmount()<output.getMaxStackSize();
            if(charge<1000 && (submerged || bucket && space)) {
                if(ready==0) {
                    ready=now+Math.round(chargeSeconds()*1000);
                    data.set(storedReady,PersistentDataType.LONG,ready);
                } else if(now>=ready) {
                    if(!submerged) {
                        inventory.setFuel(null);
                        inventory.setResult(output==null ? new ItemStack(Material.BUCKET) : output.asQuantity(output.getAmount()+1));
                    }
                    charge=1000;
                    data.set(storedCharge,PersistentDataType.INTEGER,charge);
                    data.remove(storedReady);
                    ready=0;
                }
            } else if(ready!=0) {
                ready=0;
                data.remove(storedReady);
            }
            if(charge==1000 && tier!=null && mana(tool,tier)<capacity(tier)) {
                setMana(tool,tier,mana(tool,tier)+chargeMana());
                inventory.setSmelting(tool);
                data.set(storedCharge,PersistentDataType.INTEGER,0);
                charge=0;

                loc.getWorld().spawnParticle(Particle.ENCHANT,loc.clone().add(.5,1,.5),24,.35,.3,.35,.1);
            }

            String status=charge==1000?"<green>Готово • "+chargeMana()+" маны":ready>0?"<gold>Зарядка • "+Util.fmtDuration(ready-now):bucket && !space?"<gold>Заберите пустые вёдра":"<gray>Нужна вода или ведро воды";
            for(var viewer:inventory.getViewers())
                if(viewer instanceof Player player) player.sendActionBar(Util.mm("<aqua>✦ Печь маны <dark_gray>◆ "+status));
        }
    }
}
