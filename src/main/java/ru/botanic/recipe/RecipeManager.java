package ru.botanic.recipe;

import org.bukkit.Bukkit;
import org.bukkit.Keyed;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.Tag;
import org.bukkit.block.Block;
import org.bukkit.block.Crafter;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.CrafterCraftEvent;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.CraftItemEvent;
import org.bukkit.event.inventory.PrepareItemCraftEvent;
import org.bukkit.inventory.CraftingInventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.Recipe;
import org.bukkit.inventory.RecipeChoice;
import org.bukkit.inventory.ShapedRecipe;
import org.bukkit.inventory.ShapelessRecipe;
import ru.botanic.RPGPlugin;
import ru.botanic.Util;
import ru.botanic.items.BotanicItemType;
import ru.botanic.profile.PlayerProfile;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class RecipeManager implements Listener {
    public static class CustomRecipe {
        private final NamespacedKey key;
        private final BotanicItemType type;
        private final int minLevel;
        private final String title;
        private final boolean shaped;
        private final String[] shape; // null для бесформенных рецептов
        private final Map<Character, Material> chars; // материалы символов для shaped; для shapeless индексы ниже
        private final List<Material> shapelessTypes; // null для shaped; для особого compost — см. isCompost()
        private final String[] gridPreview; // 9 элементов по клеткам 3×3 (какие Material изображаются)

        public CustomRecipe(NamespacedKey key, BotanicItemType type, int minLevel, String title,
                            boolean shaped, String[] shape, Map<Character, Material> chars,
                            List<Material> shapelessTypes, String[] gridPreview) {
            this.key = key;
            this.type = type;
            this.minLevel = minLevel;
            this.title = title;
            this.shaped = shaped;
            this.shape = shape;
            this.chars = chars;
            this.shapelessTypes = shapelessTypes;
            this.gridPreview = gridPreview;
        }

        public NamespacedKey key() { return key; }
        public BotanicItemType type() { return type; }
        public int minLevel() { return minLevel; }
        public String title() { return title; }
        public boolean isShaped() { return shaped; }
        public String[] gridPreview() { return gridPreview; }

        public boolean isCompost() { return type == BotanicItemType.COMPOST; }

        /** Иконки для визуальной 3×3 сетки в GUI «Рецепт». */
        public List<ItemStack> previewStacks() {
            List<ItemStack> list = new ArrayList<>();
            for (String token : gridPreview) {
                if (token == null || token.equals(" ")) {
                    list.add(null);
                } else if (token.equals("LEAF")) {
                    list.add(new ItemStack(Material.OAK_LEAVES));
                } else if (token.equals("POTION")) {
                    ItemStack water = new ItemStack(Material.POTION);
                    org.bukkit.inventory.meta.PotionMeta pm = (org.bukkit.inventory.meta.PotionMeta) water.getItemMeta();
                    if (pm != null) {
                        pm.setBasePotionType(org.bukkit.potion.PotionType.WATER);
                        pm.setColor(org.bukkit.Color.fromRGB(80, 160, 255));
                        water.setItemMeta(pm);
                    }
                    list.add(water);
                } else {
                    Material m = Material.valueOf(token);
                    list.add(new ItemStack(m));
                }
            }
            return list;
        }
    }

    private final RPGPlugin plugin;
    private final LinkedHashMap<String, CustomRecipe> byId = new LinkedHashMap<>();
    private final List<CustomRecipe> ordered = new ArrayList<>();
    private final Map<java.util.UUID, Long> lastHint = new java.util.HashMap<>();

    public RecipeManager(RPGPlugin plugin) {
        this.plugin = plugin;
        initDefinitions();
    }

    private void initDefinitions() {
        byId.clear();
        ordered.clear();

        // 1. Компост (ур. 2): ровно 4 гнилой плоти (4 угла) + 4 любых листвы (4 стороны) в кольце 3×3.
        // Бесформенный рецепт засчитывает их в любом порядке внутри 8 ячеек!
        addDef(new CustomRecipe(plugin.key("compost"), BotanicItemType.COMPOST, 2,
                "Самоучка-компост (4 гнилой плоти + 4 листвы)", false, null, null, null,
                new String[]{"ROTTEN_FLESH", "LEAF", "ROTTEN_FLESH",
                        "LEAF", " ", "LEAF",
                        "ROTTEN_FLESH", "LEAF", "ROTTEN_FLESH"}));

        // 2. Мотыга ×2 (ур. 5): строго незеритовая мотыга в ЦЕНТРЕ, 8 незеритовых слитков вокруг
        addDef(new CustomRecipe(plugin.key("hoe2"), BotanicItemType.HOE_2, 5,
                "Мотыга ×2 Хранителя (ур. 5)", true,
                new String[]{"iii", "ihi", "iii"},
                Map.of('i', Material.NETHERITE_INGOT, 'h', Material.NETHERITE_HOE),
                null,
                new String[]{"NETHERITE_INGOT", "NETHERITE_INGOT", "NETHERITE_INGOT",
                        "NETHERITE_INGOT", "NETHERITE_HOE", "NETHERITE_INGOT",
                        "NETHERITE_INGOT", "NETHERITE_INGOT", "NETHERITE_INGOT"}));

        // 3. Топор ×2 (ур. 10): строго незеритовый топор в ЦЕНТРЕ, 8 незеритовых слитков вокруг
        addDef(new CustomRecipe(plugin.key("axe2"), BotanicItemType.AXE_2, 10,
                "Топор ×2 Природы (ур. 10)", true,
                new String[]{"iii", "iai", "iii"},
                Map.of('i', Material.NETHERITE_INGOT, 'a', Material.NETHERITE_AXE),
                null,
                new String[]{"NETHERITE_INGOT", "NETHERITE_INGOT", "NETHERITE_INGOT",
                        "NETHERITE_INGOT", "NETHERITE_AXE", "NETHERITE_INGOT",
                        "NETHERITE_INGOT", "NETHERITE_INGOT", "NETHERITE_INGOT"}));

        // 4. Сфера природы (ур. 20): Сердце Моря в центре, 8 изумрудов вокруг
        addDef(new CustomRecipe(plugin.key("nature_sphere"), BotanicItemType.NATURE_SPHERE, 20,
                "Сфера природы (ур. 20)", true,
                new String[]{"eee", "ehe", "eee"},
                Map.of('e', Material.EMERALD, 'h', Material.HEART_OF_THE_SEA),
                null,
                new String[]{"EMERALD", "EMERALD", "EMERALD",
                        "EMERALD", "HEART_OF_THE_SEA", "EMERALD",
                        "EMERALD", "EMERALD", "EMERALD"}));

        // 5. Сок жизни (ур. 9)
        addDef(new CustomRecipe(plugin.key("life_juice"), BotanicItemType.LIFE_JUICE, 9,
                "Сок жизни (ур. 9)", false, null, null,
                List.of(Material.POTION, Material.GOLDEN_CARROT, Material.SWEET_BERRIES),
                new String[]{"POTION", "GOLDEN_CARROT", "SWEET_BERRIES",
                        " ", " ", " ",
                        " ", " ", " "}));

        // 6. Травяной щит (ур. 9)
        addDef(new CustomRecipe(plugin.key("herbal_shield"), BotanicItemType.HERBAL_SHIELD, 9,
                "Травяной щит (ур. 9)", false, null, null,
                List.of(Material.POTION, Material.HONEYCOMB, Material.MOSS_BLOCK),
                new String[]{"POTION", "HONEYCOMB", "MOSS_BLOCK",
                        " ", " ", " ",
                        " ", " ", " "}));

        // 7. Травяной корм (ур. 16)
        addDef(new CustomRecipe(plugin.key("herbal_feed"), BotanicItemType.HERBAL_FEED, 16,
                "Травяной корм (ур. 16)", false, null, null,
                List.of(Material.WHEAT, Material.APPLE, Material.DANDELION),
                new String[]{"WHEAT", "APPLE", "DANDELION",
                        " ", " ", " ",
                        " ", " ", " "}));
    }

    /** Стандартная сетка 3×3 (9 ItemStack) для GUI-превью и проверки крафта. */
    public ItemStack[] standardMatrix(CustomRecipe cr) {
        ItemStack[] arr = new ItemStack[9];
        if (cr == null) return arr;
        List<ItemStack> icons = cr.previewStacks();
        for (int i = 0; i < 9 && i < icons.size(); i++) {
            ItemStack st = icons.get(i);
            arr[i] = st != null ? st.clone() : null;
        }
        return arr;
    }

    private void addDef(CustomRecipe cr) {
        byId.put(cr.type.getId(), cr);
        ordered.add(cr);
    }

    public List<CustomRecipe> all() {
        return Collections.unmodifiableList(ordered);
    }

    public CustomRecipe byType(BotanicItemType type) {
        return byId.get(type.getId());
    }

    public CustomRecipe byKey(NamespacedKey key) {
        if (key == null || !key.getNamespace().equals(plugin.getName().toLowerCase())) {
            // проверяем все на случай регистра (Bukkit namespace всегда lowercase)
            for (CustomRecipe cr : ordered) {
                if (cr.key.equals(key)) return cr;
            }
            return null;
        }
        for (CustomRecipe cr : ordered) {
            if (cr.key.equals(key)) return cr;
        }
        return null;
    }

    public boolean isOurKey(NamespacedKey key) {
        return byKey(key) != null;
    }

    public void registerRecipes() {
        for (CustomRecipe cr : ordered) {
            Bukkit.removeRecipe(cr.key);
            ItemStack result = plugin.getItems().create(cr.type, 1);
            if (cr.isShaped()) {
                ShapedRecipe sr = new ShapedRecipe(cr.key, result);
                sr.shape(cr.shape);
                for (Map.Entry<Character, Material> en : cr.chars.entrySet()) {
                    sr.setIngredient(en.getKey(), en.getValue());
                }
                sr.setGroup("botanic_class");
                Bukkit.addRecipe(sr);
            } else if (cr.isCompost()) {
                ShapelessRecipe sl = new ShapelessRecipe(cr.key, result);
                for (int i = 0; i < 4; i++) sl.addIngredient(Material.ROTTEN_FLESH);
                List<Material> leaves = new ArrayList<>();
                try {
                    for (Material m : Tag.LEAVES.getValues()) {
                        if (m != null) leaves.add(m);
                    }
                } catch (Throwable ignored) {}
                if (leaves.isEmpty()) leaves.add(Material.OAK_LEAVES);
                RecipeChoice.MaterialChoice leavesChoice = new RecipeChoice.MaterialChoice(leaves);
                for (int i = 0; i < 4; i++) sl.addIngredient(leavesChoice);
                sl.setGroup("botanic_class");
                Bukkit.addRecipe(sl);
            } else {
                ShapelessRecipe sl = new ShapelessRecipe(cr.key, result);
                for (Material m : cr.shapelessTypes) {
                    sl.addIngredient(m);
                }
                sl.setGroup("botanic_class");
                Bukkit.addRecipe(sl);
            }
        }
    }

    public void unregisterRecipes() {
        for (CustomRecipe cr : ordered) {
            Bukkit.removeRecipe(cr.key);
        }
    }

    public boolean canCraft(Player p, CustomRecipe cr) {
        if (p == null || cr == null) return false;
        PlayerProfile pr = plugin.getProfiles().get(p);
        return pr.isBotanic() && pr.getLevel() >= cr.minLevel;
    }

    private boolean nonEmpty(ItemStack s) {
        return s != null && s.getType() != Material.AIR && s.getAmount() > 0;
    }

    public boolean matchMatrix(CustomRecipe cr, ItemStack[] matrix) {
        if (cr == null || matrix == null) return false;
        if (cr.isShaped()) {
            if (matrix.length < 9) return false; // полные 3×3 рецепты
            for (int r = 0; r < 3; r++) {
                for (int c = 0; c < 3; c++) {
                    char ch = cr.shape[r].charAt(c);
                    ItemStack slot = matrix[r * 3 + c];
                    if (ch == ' ') {
                        if (nonEmpty(slot)) return false;
                    } else {
                        if (!nonEmpty(slot)) return false;
                        Material need = cr.chars.get(ch);
                        if (need == null || slot.getType() != need) return false;
                    }
                }
            }
            return true;
        }
        if (cr.isCompost()) {
            int flesh = 0, leaves = 0, total = 0;
            for (ItemStack s : matrix) {
                if (!nonEmpty(s)) continue;
                total++;
                Material m = s.getType();
                if (m == Material.ROTTEN_FLESH) {
                    flesh++;
                } else if (isLeafMaterial(m)) {
                    leaves++;
                } else {
                    return false;
                }
            }
            return total == 8 && flesh == 4 && leaves == 4;
        }
        int total = 0;
        List<ItemStack> filledSlots = new ArrayList<>();
        for (ItemStack s : matrix) {
            if (!nonEmpty(s)) continue;
            total++;
            filledSlots.add(s);
        }
        if (total != cr.shapelessTypes.size()) return false;

        // Сопоставляем каждое требуемое ингредиент-соответствие с отдельной ячейкой сетки.
        boolean[] used = new boolean[filledSlots.size()];
        for (Material neededMat : cr.shapelessTypes) {
            boolean found = false;
            for (int i = 0; i < filledSlots.size(); i++) {
                if (used[i]) continue;
                ItemStack cell = filledSlots.get(i);
                if (cell.getType() != neededMat) continue;
                // Ванильный флакон POTION для рецепта должен быть обычным (например водой) —
                // свои зелья «Сок жизни» и «Травяной щит» нельзя бесконечно перерабатывать сами в себя!
                if (neededMat == Material.POTION && plugin.getItems().isBotanicItem(cell)) continue;
                used[i] = true;
                found = true;
                break;
            }
            if (!found) return false;
        }
        return true;
    }

    private boolean isLeafMaterial(Material m) {
        try {
            if (Tag.LEAVES.isTagged(m)) return true;
        } catch (Throwable ignored) {}
        return m != null && m.name().endsWith("_LEAVES");
    }

    public CustomRecipe identifyInMatrix(ItemStack[] matrix) {
        for (CustomRecipe cr : ordered) {
            if (matchMatrix(cr, matrix)) return cr;
        }
        return null;
    }

    private void hintDenied(Player p, CustomRecipe cr) {
        long now = System.currentTimeMillis();
        Long prev = lastHint.get(p.getUniqueId());
        if (prev != null && now - prev < 2500L) return;
        lastHint.put(p.getUniqueId(), now);
        p.sendActionBar(Util.mm(plugin.getProfiles().get(p).isBotanic()
                ? "<red>✘ Этот рецепт откроется у Ботаника на уровне " + cr.minLevel + "!</red>"
                : "<red>✘ Рецепт класса «Ботаник» — доступен только Ботаникам!</red>"));
        p.getWorld().playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 0.6f, 0.8f);
    }

    private static NamespacedKey keyOf(Recipe r) {
        return (r instanceof org.bukkit.Keyed k) ? k.getKey() : null;
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = false)
    public void onPrepare(PrepareItemCraftEvent e) {
        CraftingInventory inv = e.getInventory();
        CustomRecipe cr = byKey(e.getRecipe() != null ? keyOf(e.getRecipe()) : null);
        ItemStack existingResult = inv.getResult();
        boolean oursInSlot = plugin.getItems().isBotanicItem(existingResult);

        if (cr == null) {
            CustomRecipe byMat = identifyInMatrix(inv.getMatrix());
            if (byMat != null) cr = byMat;
        }
        if (cr == null && !oursInSlot) return;

        Player viewer = e.getView().getPlayer() instanceof Player pl ? pl : null;
        ItemStack[] matrix = inv.getMatrix();
        CustomRecipe verifyCr = cr != null ? cr : identifyInMatrix(matrix);
        boolean matrixOk = verifyCr != null && matchMatrix(verifyCr, matrix);

        if (viewer == null || verifyCr == null || !canCraft(viewer, verifyCr) || !matrixOk) {
            inv.setResult(null);
            if (viewer != null && verifyCr != null && matrixOk && !canCraft(viewer, verifyCr)) {
                hintDenied(viewer, verifyCr);
            }
            return;
        }
        inv.setResult(plugin.getItems().create(verifyCr.type, 1));
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = false)
    public void onCraft(CraftItemEvent e) {
        CustomRecipe cr = e.getRecipe() != null ? byKey(keyOf(e.getRecipe())) : null;
        BotanicItemType inResult = plugin.getItems().typeOf(e.getCurrentItem());
        if (cr == null && inResult != null) cr = byType(inResult);
        if (cr == null) cr = identifyInMatrix(e.getInventory().getMatrix());
        if (cr == null) return;

        Player p = e.getWhoClicked() instanceof Player pl ? pl : null;
        boolean clickBlocked = e.getClick() == ClickType.NUMBER_KEY || e.getClick() == ClickType.DOUBLE_CLICK
                || e.getClick() == ClickType.SWAP_OFFHAND;
        if (p == null || !canCraft(p, cr) || clickBlocked) {
            e.setCancelled(true);
            if (p != null) hintDenied(p, cr);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onAutoCraft(CrafterCraftEvent e) {
        Recipe r = e.getRecipe();
        if (r != null && isOurKey(keyOf(r))) {
            e.setCancelled(true);
        }
    }

    public void syncForPlayer(Player p) {
        if (p == null) return;
        PlayerProfile pr = plugin.getProfiles().get(p);
        if (!pr.isBotanic()) {
            List<NamespacedKey> keys = new ArrayList<>();
            for (CustomRecipe cr : ordered) keys.add(cr.key);
            p.undiscoverRecipes(keys);
            return;
        }
        for (CustomRecipe cr : ordered) {
            if (pr.getLevel() >= cr.minLevel) {
                p.discoverRecipe(cr.key);
            }
        }
    }
}
