package test;

import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.entity.Player;
import ru.botanic.RPGPlugin;
import java.util.*;
import java.util.zip.ZipFile;
import java.io.IOException;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import ru.botanic.items.*;
import ru.botanic.mage.MageItems;
import ru.botanic.model.RpgClass;

/** Disposable Paper server only. Resets the test player's profile. */
public class TextureProbe extends JavaPlugin {
    private RPGPlugin plugin;
    private Player player;

    @Override public void onEnable() {
        plugin=(RPGPlugin)getServer().getPluginManager().getPlugin("RPGPlugin");
        getCommand("textureprobe").setExecutor((sender,cmd,label,args)->{
            if (!sender.isOp() || !(sender instanceof Player p) || !p.getName().equals("SpearClient")) return true;
            player=p;
            migrationRequiresPluginTagsAndPreservesVanilla();
            try { allItemsAndMenusMatchResourcePack(); }
            catch(IOException ex){throw new IllegalStateException(ex);}
            getLogger().info("TEXTURE_PASS 91 models and vanilla isolation");
            return true;
        });
    }
    void assertTrue(boolean value){if(!value)throw new AssertionError();}
    void assertFalse(boolean value){assertTrue(!value);}
    void assertNotNull(Object value,String label){if(value==null)throw new AssertionError(label);}
    void assertEquals(Object a,Object b,String... extra){
        if(!Objects.equals(a,b)) throw new AssertionError(a+" != "+b+Arrays.toString(extra));
    }

    void migrationRequiresPluginTagsAndPreservesVanilla() {
        var inv = getServer().createInventory(null,9);
        var staff = plugin.mage().items().create(MageItems.Staff.WOOD);
        staff.editMeta(meta -> meta.setItemModel(null));
        inv.setItem(0,staff);
        var vanilla = new ItemStack(Material.WOODEN_SHOVEL);
        vanilla.editMeta(meta -> meta.displayName(staff.getItemMeta().displayName()));
        inv.setItem(1,vanilla.clone());
        new TwixModels(plugin).migrate(inv);
        assertEquals(TwixModels.key("mage/staff_wood"),inv.getItem(0).getItemMeta().getItemModel());
        assertEquals(750,plugin.mage().items().mana(inv.getItem(0),MageItems.Staff.WOOD));
        assertEquals(vanilla,inv.getItem(1));
    }

    private void collect(Set<String> ids) {
        var inv=player.getOpenInventory().getTopInventory();
        var h=(ru.botanic.gui.BotanicGuiHolder)inv.getHolder();
        assertNotNull(h,"RPG menu");
        h.getActions().forEach((slot,action)->assertNotNull(inv.getItem(slot).getItemMeta().getItemModel(),h.getScreen()+"/"+action));
        if(h.getScreen().equals("mage-hub") || h.getScreen().equals("shadow-hub"))
            assertEquals(1L,h.getActions().values().stream().filter(a->a.equals("open:xp")||a.equals("open:levels")).count());
        for(var item:inv.getContents())
            if(item!=null && item.hasItemMeta() && item.getItemMeta().hasItemModel())
                ids.add(item.getItemMeta().getItemModel().getKey());
    }

    void allItemsAndMenusMatchResourcePack() throws IOException {
        Set<String> used = new HashSet<>();
        List<ItemStack> items = new ArrayList<>();
        for(var kind:BotanicItemType.values()) items.add(plugin.getItems().create(kind));
        for(var tier:MageItems.Staff.values()) items.add(plugin.mage().items().create(tier));
        items.add(plugin.mage().items().furnaceItem());
        items.add(plugin.getServer().getRecipe(plugin.key("shadow_trident_recipe")).getResult());
        for(var item:items) {
            var id = item.getItemMeta().getItemModel();
            assertEquals("twixrpg",id.getNamespace());
            assertTrue(used.add(id.getKey()));
        }
        assertEquals(14,used.size());
        for(var cls:RpgClass.values()) {
            plugin.getProfiles().resetProfile(player);
            assertTrue(plugin.getClasses().chooseClass(player,cls));
            var gui=plugin.getGui();
            gui.openChoose(player); collect(used);
            gui.openMain(player); collect(used);
            if(cls==RpgClass.BOTANIC) {
                gui.openXp(player); collect(used);
                gui.openBranches(player); collect(used);
                gui.openAbilityDetail(player,10); collect(used);
                gui.openItems(player); collect(used);
                gui.openRecipeDetail(player,"hoe2"); collect(used);
            }
            if(cls==RpgClass.MAGE) {
                gui.openRecipes(player); collect(used);
                for(String recipe:List.of("WOOD","furnace")) {
                    gui.openMageRecipe(player,recipe); collect(used);
                    assertFalse(player.getOpenInventory().getTopInventory().getItem(21).getItemMeta().hasItemModel());
                }
            }
            plugin.getGui().openAbilities(player);
            collect(used);
            plugin.getXp().setXp(player,85000,"test");
            plugin.getGui().openActives(player);
            collect(used);
            plugin.getGui().openLevels(player);
            collect(used);
        }
        try(var zip = new ZipFile("TwixRPG-1.21.11.zip")) {
            assertFalse(zip.stream().anyMatch(entry -> entry.getName().startsWith("assets/minecraft/")));
            for(String path:used) for(String file:List.of("items/"+path+".json","models/item/"+path+".json","textures/item/"+path+".png"))
                assertNotNull(zip.getEntry("assets/twixrpg/"+file),file);
            assertEquals(91,used.size(),used.toString());
        }
    }
}
