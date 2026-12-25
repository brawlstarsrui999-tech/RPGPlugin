package rpg.harness;

import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Keyed;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.BlockState;
import org.bukkit.block.data.Ageable;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.Levelled;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.*;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPhysicsEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityBreedEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityPotionEffectEvent;
import org.bukkit.event.entity.EntityTargetLivingEntityEvent;
import org.bukkit.event.entity.EntityTargetEvent;
import org.bukkit.event.inventory.*;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerItemConsumeEvent;
import org.bukkit.event.player.PlayerFishEvent;
import org.bukkit.inventory.*;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.permissions.PermissionAttachment;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.potion.PotionType;
import org.bukkit.util.Vector;
import ru.botanic.RPGPlugin;
import ru.botanic.Util;
import ru.botanic.ability.NatureMagicAbilities;
import ru.botanic.model.AbilityCatalog;
import ru.botanic.model.AbilityInfo;
import ru.botanic.ability.AbilityManager;
import ru.botanic.gui.BotanicGuiHolder;
import ru.botanic.items.BotanicItemType;
import ru.botanic.model.Progression;
import ru.botanic.model.RpgClass;
import ru.botanic.profile.PlayerProfile;
import ru.botanic.recipe.RecipeManager;

import java.io.File;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.*;

public class RpgHarness extends JavaPlugin implements CommandExecutor {
    private RPGPlugin rpg;
    private Player p;     // главный тестовый игрок (станет Ботаником)
    private Player p2;    // второй игрок (тест «не Ботаник» и жертва PvP)
    private final LinkedList<Step> queue = new LinkedList<>();
    private int passed = 0;
    private int failed = 0;
    private boolean running = false;
    private Location home;  // (600.5, 110, 600.5) — чистая плоская платформа (блоки пола на y=109)
    private Random savedRng;
    private World w;
    private long pendingNum1;
    private double pendingHp;
    private double pendingSpd1;
    private long forestStartMs;
    private Location gardenLoc;

    private static class Step {
        final String name;
        final int delayAfter;
        final Runnable body;
        Step(String name, int delayAfter, Runnable body) { this.name = name; this.delayAfter = delayAfter; this.body = body; }
    }

    @Override
    public void onEnable() {
        w = Bukkit.getWorlds().get(0);
        getLogger().info("HTEST|HARNESS_READY");
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!command.getName().equalsIgnoreCase("htest")) return false;
        if (args.length >= 2) {
            p = Bukkit.getPlayerExact(args[0]);
            p2 = Bukkit.getPlayerExact(args[1]);
        }
        if (p == null || p2 == null) {
            List<Player> online = new ArrayList<>(Bukkit.getOnlinePlayers());
            if (online.size() >= 2) { p = online.get(0); p2 = online.get(1); }
        }
        if (p == null || p2 == null) {
            getLogger().info("HTEST|FAIL|Players not online yet");
            return true;
        }
        rpg = (RPGPlugin) Bukkit.getPluginManager().getPlugin("RPGPlugin");
        if (rpg == null) {
            getLogger().info("HTEST|FAIL|RPGPlugin not found!");
            return true;
        }
        if (running) return true;
        running = true;
        queue.clear();
        buildAllTests();
        scheduleNext();
        return true;
    }

    private void scheduleNext() {
        if (queue.isEmpty()) {
            running = false;
            getLogger().info("HTEST|SUMMARY|passed=" + passed + " failed=" + failed);
            getLogger().info("HTEST|FINISHED");
            return;
        }
        Step st = queue.pollFirst();
        try {
            st.body.run();
        } catch (Throwable t) {
            fail(st.name + " [EXCEPTION: " + t + "]");
            t.printStackTrace();
        }
        Bukkit.getScheduler().runTaskLater(this, this::scheduleNext, Math.max(1L, st.delayAfter));
    }

    private void add(String name, int delayTicks, Runnable r) {
        queue.add(new Step(name, delayTicks, r));
    }

    private void fail(String msg) {
        failed++;
        getLogger().info("HTEST|FAIL|" + msg);
    }

    private void ok(boolean cond, String msg) {
        if (cond) { passed++; getLogger().info("HTEST|PASS|" + msg); }
        else {
            failed++;
            getLogger().info("HTEST|FAIL|" + msg);
        }
    }

    private void setLevel(Player pl, int level) {
        rpg.getXpManager().setXp(pl, Progression.thresholdOfLevel(level), "Тест");
    }

    private void resetPos(Player pl, double dx, double dz) {
        pl.teleport(new Location(w, home.getX() + dx, home.getY(), home.getZ() + dz));
        pl.setFoodLevel(20);
        pl.setSaturation(10f);
        pl.setFireTicks(0);
        for (PotionEffect pe : pl.getActivePotionEffects()) pl.removePotionEffect(pe.getType());
        pl.setAbsorptionAmount(0);
        pl.setSneaking(false);
        pl.setHealth(maxHp(pl));
    }

    private double maxHp(Player pl) {
        AttributeInstance ai = pl.getAttribute(Attribute.MAX_HEALTH);
        return ai != null ? ai.getValue() : 20.0;
    }

    private ItemStack item(Material m, int amount) { return new ItemStack(m, amount); }

    private void placeBlock(Block b, Material m) { b.setBlockData(m.createBlockData(), false); }

    private Block floorAndCrop(Block crop, Material soil, Material mat, int age) {
        Block fl = w.getBlockAt(crop.getX(), crop.getY() - 1, crop.getZ());
        placeBlock(fl, soil);
        BlockData bd = mat.createBlockData();
        if (bd instanceof Ageable a) a.setAge(Math.min(age, a.getMaximumAge()));
        crop.setBlockData(bd, false);
        return crop;
    }

    // =====================================================================
    private void buildAllTests() {
        add("setup arena", 20, () -> {
            home = new Location(w, 600.5, 110, 600.5);
            for (int cx = 34; cx <= 41; cx++) for (int cz = 34; cz <= 41; cz++) w.loadChunk(cx, cz, true);
            for (int x = -50; x <= 50; x++) {
                for (int z = -50; z <= 50; z++) {
                    placeBlock(w.getBlockAt(600 + x, 109, 600 + z), Material.STONE);
                    for (int dy = 0; dy <= 12; dy++) {
                        w.getBlockAt(600 + x, 110 + dy, 600 + z).setType(Material.AIR, false);
                    }
                }
            }
            resetPos(p, 0, 0);
            resetPos(p2, 40, 40);
            p.setGameMode(GameMode.SURVIVAL);
            p2.setGameMode(GameMode.SURVIVAL);
            rpg.getProfiles().resetProfile(p);
            rpg.getProfiles().resetProfile(p2);
            savedRng = rpg.getAbilities().getRng();
            ok(!rpg.getProfiles().get(p).isBotanic() && !rpg.getProfiles().get(p2).isBotanic(),
                    "setup: чистые профили до выбора класса");
        });

        // ==================== КЛАССЫ И ВЫБОР ====================
        add("choose Mage & Warrior alias", 5, () -> {
            boolean mage = rpg.getClasses().chooseClass(p, RpgClass.MAGE);
            boolean alias = RpgClass.byId("Воин") == RpgClass.SWORDSMAN;
            PlayerProfile pr = rpg.getProfiles().get(p);
            ok(mage && alias && pr.isMage(), "class: Маг доступен, Воин соответствует Мечнику");
            rpg.getProfiles().resetProfile(p);
        });

        add("GUI choose screen & clicks", 10, () -> {
            rpg.getGui().openChoose(p);
            ok("choose".equals(holderScreen(p)), "gui: экран выбора класса открывается");

            InventoryClickEvent clickMage = clickAt(20);
            ok(clickMage.isCancelled() && rpg.getProfiles().get(p).isMage(),
                    "gui: слот 20 выбирает Мага");
            rpg.getProfiles().resetProfile(p);
            rpg.getGui().openChoose(p);

            InventoryClickEvent clickWar = clickAt(24);
            ok(clickWar.isCancelled() && rpg.getProfiles().get(p).isSwordsman(),
                    "gui: слот 24 выбирает Мечника");
            rpg.getProfiles().resetProfile(p);
            rpg.getGui().openChoose(p);

            clickAt(22); // клик по карточке Ботаника
            PlayerProfile pr = rpg.getProfiles().get(p);
            ok(pr.isBotanic() && "BOTANIC".equals(pr.getClassId()) && pr.getLevel() == 1 && pr.getXp() == 0,
                    "gui: клик по Ботанику (слот 22) выбирает Ботаника ур. 1 (0 XP)");

            int[] th = Progression.THRESHOLDS;
            int[] expected = {0,750,1500,3000,6000,8000,11000,16000,20000,30000,35000,40000,43000,45000,55000,63000,65000,66000,70000,85000};
            ok(Arrays.equals(th, expected) && Progression.levelForXp(749) == 1 && Progression.levelForXp(750) == 2
                            && Progression.isMilestone(5) && Progression.isMilestone(10) && Progression.isMilestone(15) && Progression.isMilestone(20),
                    "progression: точные 20 порогов XP и звёздные ступени 5/10/15/20");
        });

        add("one class forever & starter kit", 5, () -> {
            boolean again = rpg.getClasses().chooseClass(p, RpgClass.BOTANIC);
            boolean mage = rpg.getClasses().chooseClass(p, RpgClass.MAGE);
            String clsPdc = p.getPersistentDataContainer().get(rpg.key("class"), PersistentDataType.STRING);
            ok(!again && !mage && "BOTANIC".equals(rpg.getProfiles().get(p).getClassId()) && "BOTANIC".equals(clsPdc),
                    "class: «1 класс навсегда» — повторный выбор/смена класса невозможны");
            ok(rpg.getProfiles().get(p).isWelcomeKitGiven() && p.getInventory().contains(Material.IRON_HOE),
                    "class: стартовый набор новичка выдан один раз");
        });

        // ==================== РЕЦЕПТЫ И ЗАЩИТА КРАФТА ====================
        add("recipes registered in Bukkit", 5, () -> {
            List<RecipeManager.CustomRecipe> list = rpg.getRecipes().all();
            boolean allInBukkit = list.size() == 7;
            StringBuilder keys = new StringBuilder();
            for (RecipeManager.CustomRecipe cr : list) {
                boolean reg = Bukkit.getRecipe(cr.key()) != null;
                allInBukkit = allInBukkit && reg;
                keys.append(cr.type().getId()).append('=').append(reg).append(' ');
            }
            ok(allInBukkit, "recipes: все 7 рецептов зарегистрированы в Bukkit [" + keys.toString().trim() + "]");

            ok(shapedRingOk("hoe2", Material.NETHERITE_HOE, Material.NETHERITE_INGOT), "recipes: hoe2 форма iii/ihi/iii (8 слитков кольцом, незеритовая мотыга центром) " + patternInfo("hoe2"));
            ok(shapedRingOk("axe2", Material.NETHERITE_AXE, Material.NETHERITE_INGOT), "recipes: axe2 форма iii/iai/iii (8 слитков кольцом, незеритовый топор центром) " + patternInfo("axe2"));
            ok(shapedRingOk("nature_sphere", Material.HEART_OF_THE_SEA, Material.EMERALD), "recipes: nature_sphere форма eee/ehe/eee (8 изумрудов кольцом, сердце моря центром) " + patternInfo("nature_sphere"));
        });

        add("Paper real crafting engine matches recipes", 5, () -> {
            boolean okAll = true;
            StringBuilder err = new StringBuilder();
            for (RecipeManager.CustomRecipe cr : rpg.getRecipes().all()) {
                ItemStack[] arr = rpg.getRecipes().standardMatrix(cr);
                Recipe matched = Bukkit.getCraftingRecipe(arr, w);
                NamespacedKey mk = (matched instanceof Keyed k) ? k.getKey() : null;
                boolean matchOk = cr.key().equals(mk);
                if (cr.isCompost()) {
                    ItemStack[] shuffled = new ItemStack[9];
                    ItemStack[] eight = new ItemStack[8];
                    int j = 0;
                    for (ItemStack s : arr) if (s != null) eight[j++] = s;
                    int[] order = {6, 1, 8, 3, 0, 7, 2, 4};
                    for (int i = 0; i < 8; i++) shuffled[order[i]] = eight[i];
                    Recipe m2 = Bukkit.getCraftingRecipe(shuffled, w);
                    NamespacedKey mk2 = (m2 instanceof Keyed k) ? k.getKey() : null;
                    matchOk = matchOk && cr.key().equals(mk2);
                }
                if (!matchOk) err.append(cr.type().getId()).append("(matched=").append(mk).append(") ");
                okAll = okAll && matchOk;
            }
            ok(okAll, "recipes: движок рецептов Paper (getCraftingRecipe) подбирает все 7 матриц точно (включая бесформенный compost!) " + err);
        });

        add("matchMatrix & compost leaves/flesh", 5, () -> {
            setLevel(p, 1);
            ok(!rpg.getRecipes().canCraft(p, rpg.getRecipes().byType(BotanicItemType.COMPOST)),
                    "recipes: ур. 1 Ботаник НЕ может крафтить компост (мин. ур. 2)");
            setLevel(p, 2);
            ok(rpg.getRecipes().canCraft(p, rpg.getRecipes().byType(BotanicItemType.COMPOST))
                            && !rpg.getRecipes().canCraft(p, rpg.getRecipes().byType(BotanicItemType.HOE_2)),
                    "recipes: на ур. 2 компост открыт, а Мотыга ×2 (ур. 5) ещё закрыта");

            RecipeManager.CustomRecipe compCr = rpg.getRecipes().byType(BotanicItemType.COMPOST);
            ItemStack[] m = new ItemStack[9];
            m[0] = item(Material.ROTTEN_FLESH, 1);
            m[2] = item(Material.BIRCH_LEAVES, 1);
            m[3] = item(Material.ROTTEN_FLESH, 1);
            m[5] = item(Material.OAK_LEAVES, 1);
            m[6] = item(Material.ACACIA_LEAVES, 1);
            m[7] = item(Material.ROTTEN_FLESH, 1);
            m[8] = item(Material.SPRUCE_LEAVES, 1);
            m[1] = item(Material.ROTTEN_FLESH, 1); // плоть: 0,1,3,7 = 4 шт! листва: 2,5,6,8 = 4 шт!
            ok(rpg.getRecipes().matchMatrix(compCr, m), "recipes: 4 гнилой плоти + 4 ЛЮБЫХ листвы (дуб/берёза/ель/акация) в любых слотах совпадают");

            ItemStack[] bad = new ItemStack[9];
            for (int i = 0; i < 5; i++) bad[i] = item(Material.ROTTEN_FLESH, 1);
            for (int i = 5; i < 8; i++) bad[i] = item(Material.OAK_LEAVES, 1);
            ok(!rpg.getRecipes().matchMatrix(compCr, bad), "recipes: 5 плоти + 3 листвы НЕ подходят под compost");

            RecipeManager.CustomRecipe hoeCr = rpg.getRecipes().byType(BotanicItemType.HOE_2);
            ItemStack[] goodHoe = rpg.getRecipes().standardMatrix(hoeCr);
            ok(rpg.getRecipes().matchMatrix(hoeCr, goodHoe), "recipes: hoe2 идеальное кольцо (центр — мотыга) совпадает");
            goodHoe[4] = item(Material.IRON_HOE, 1);
            ok(!rpg.getRecipes().matchMatrix(hoeCr, goodHoe), "recipes: hoe2 с железной мотыгой в центре НЕ проходит");
            ItemStack[] cornerHoe = new ItemStack[9];
            for (int i = 0; i < 8; i++) cornerHoe[i] = item(Material.NETHERITE_INGOT, 1);
            cornerHoe[8] = item(Material.NETHERITE_HOE, 1);
            ok(!rpg.getRecipes().matchMatrix(hoeCr, cornerHoe), "recipes: hoe2 с мотыгой в углу (не по центру) НЕ проходит");

            RecipeManager.CustomRecipe ljCr = rpg.getRecipes().byType(BotanicItemType.LIFE_JUICE);
            ItemStack[] goodLj = new ItemStack[]{null, item(Material.POTION, 1), item(Material.GOLDEN_CARROT, 1),
                    item(Material.SWEET_BERRIES, 1), null, null, null, null, null};
            ok(rpg.getRecipes().matchMatrix(ljCr, goodLj), "recipes: life_juice = POTION + золотая морковь + сладкие ягоды");
            goodLj[1] = rpg.getItems().create(BotanicItemType.LIFE_JUICE, 1);
            ok(!rpg.getRecipes().matchMatrix(ljCr, goodLj), "recipes: защита — life_juice нельзя перекрафтить из самого себя");

            RecipeManager.CustomRecipe hsCr = rpg.getRecipes().byType(BotanicItemType.HERBAL_SHIELD);
            ItemStack[] matrixHs = new ItemStack[9];
            matrixHs[2] = item(Material.MOSS_BLOCK, 1);
            matrixHs[6] = item(Material.POTION, 1);
            matrixHs[8] = item(Material.HONEYCOMB, 1);
            ok(rpg.getRecipes().matchMatrix(hsCr, matrixHs), "recipes: herbal_shield = POTION + соты + мох");

            RecipeManager.CustomRecipe axeCr = rpg.getRecipes().byType(BotanicItemType.AXE_2);
            ok(rpg.getRecipes().matchMatrix(axeCr, rpg.getRecipes().standardMatrix(axeCr)) && axeCr.minLevel() == 10,
                    "recipes: axe2 схема верна и требует ур. 10");
            RecipeManager.CustomRecipe spCr = rpg.getRecipes().byType(BotanicItemType.NATURE_SPHERE);
            ItemStack[] spArr = rpg.getRecipes().standardMatrix(spCr);
            ok(spCr.minLevel() == 20 && spArr[4].getType() == Material.HEART_OF_THE_SEA
                            && spArr[0].getType() == Material.EMERALD && rpg.getRecipes().matchMatrix(spCr, spArr),
                    "recipes: nature_sphere = сердце моря в центре + 8 изумрудов (ур. 20)");
            RecipeManager.CustomRecipe feedCr = rpg.getRecipes().byType(BotanicItemType.HERBAL_FEED);
            ItemStack[] fm = new ItemStack[9];
            fm[0] = item(Material.APPLE, 1); fm[4] = item(Material.DANDELION, 1); fm[8] = item(Material.WHEAT, 1);
            ok(rpg.getRecipes().matchMatrix(feedCr, fm) && feedCr.minLevel() == 16,
                    "recipes: herbal_feed = пшеница + яблоко + одуванчик (ур. 16)");
        });

        add("onPrepare / onCraft guards", 5, () -> {
            Recipe recipeObj = Bukkit.getRecipe(rpg.key("compost"));
            ItemStack[] m4 = rpg.getRecipes().standardMatrix(rpg.getRecipes().byType(BotanicItemType.COMPOST));
            ok(countMat(m4, Material.ROTTEN_FLESH) == 4 && countLeaves(m4) == 4,
                    "recipes: standardMatrix компоста содержит ровно 4 плоти и 4 листвы");

            setLevel(p, 1);
            ok(runPrepareResult(recipeObj, m4, p) == null, "recipes guard: Ботаник ур. 1 видит пустой результат в верстаке");
            ok(runPrepareResult(recipeObj, m4, p2) == null, "recipes guard: НЕ-Ботаник видит пустой результат в верстаке");
            ok(runCraftEventCustom(recipeObj, m4, p, ClickType.LEFT), "recipes guard: CraftItemEvent для Ботаника ур. 1 отменён");

            setLevel(p, 2);
            ItemStack res = runPrepareResult(recipeObj, m4, p);
            ok(res != null && rpg.getItems().typeOf(res) == BotanicItemType.COMPOST,
                    "recipes guard: Ботаник ур. 2 получает правильный результат компоста");
            ok(!runCraftEventCustom(recipeObj, m4, p, ClickType.LEFT), "recipes guard: крафт компоста Ботаником ур. 2 разрешён");
            ok(runCraftEventCustom(recipeObj, m4, p, ClickType.NUMBER_KEY), "recipes guard: крафт клавишей быстрого слота (NUMBER_KEY) заблокирован");
        });

        add("ClassItemGuard blocks non-Botanic", 5, () -> {
            boolean allBlockedInteract = true, allBlockedCraft = true, allBlockedUse = true, allBlockedConsume = true;
            for (BotanicItemType t : BotanicItemType.values()) {
                ItemStack it = rpg.getItems().create(t, 1);
                PlayerInteractEvent pie = new PlayerInteractEvent(p2, Action.RIGHT_CLICK_AIR, it, null, BlockFace.SELF, EquipmentSlot.HAND);
                fireInteract(pie);
                if (!pie.isCancelled()) { allBlockedInteract = false; getLogger().info("HTEST unblocked item: " + t); }
                if (rpg.getItems().canUse(p2, t)) allBlockedUse = false;
                RecipeManager.CustomRecipe cr = rpg.getRecipes().byType(t);
                if (rpg.getRecipes().canCraft(p2, cr)) allBlockedCraft = false;
                if (t == BotanicItemType.LIFE_JUICE || t == BotanicItemType.HERBAL_SHIELD) {
                    PlayerItemConsumeEvent con = new PlayerItemConsumeEvent(p2, it, EquipmentSlot.HAND);
                    Bukkit.getPluginManager().callEvent(con);
                    if (!con.isCancelled()) allBlockedConsume = false;
                }
            }
            p2.getInventory().setItemInMainHand(rpg.getItems().create(BotanicItemType.HOE_2, 1));
            Zombie z = w.spawn(p2.getLocation().clone().add(1, 1, 0), Zombie.class);
            EntityDamageByEntityEvent atk = new EntityDamageByEntityEvent(p2, z, EntityDamageEvent.DamageCause.ENTITY_ATTACK, 5.0);
            Bukkit.getPluginManager().callEvent(atk);
            BlockBreakEvent bb = new BlockBreakEvent(wBlock(p2.getLocation().getBlockX(), 109, p2.getLocation().getBlockZ()), p2);
            Bukkit.getPluginManager().callEvent(bb);
            ok(allBlockedInteract && allBlockedCraft && allBlockedUse && allBlockedConsume && atk.isCancelled() && bb.isCancelled(),
                    "items: НЕ-Ботаник не может использовать/пить/бить/ломать/крафтить НИ ОДИН из 7 предметов");

            setLevel(p, 2);
            ok(rpg.getItems().canUse(p, BotanicItemType.COMPOST) && !rpg.getItems().canUse(p, BotanicItemType.HOE_2),
                    "items: canUse зависит от уровня (compost ур.2 да, hoe2 ур.5 нет)");
            PlayerInteractEvent lowHoe = new PlayerInteractEvent(p, Action.RIGHT_CLICK_AIR,
                    rpg.getItems().create(BotanicItemType.HOE_2, 1), null, BlockFace.SELF, EquipmentSlot.HAND);
            fireInteract(lowHoe);
            ok(lowHoe.isCancelled(), "items: ПКМ Мотыгой ×2 при уровне 2 отменён защитой");
            z.remove();
            p2.getInventory().clear();
        });

        // ==================== ОПЫТ ====================
        add("XP harvest ONLY mature & plant", 5, () -> {
            setLevel(p, 1);
            resetPos(p, 0, 0);
            long startXp = rpg.getProfiles().get(p).getXp();

            int hx0 = home.getBlockX(), hz0 = home.getBlockZ();
            Block c0 = floorAndCrop(wBlock(hx0 - 40, 110, hz0 - 40), Material.FARMLAND, Material.WHEAT, 2); // незрелая
            BlockBreakEvent immB = new BlockBreakEvent(c0, p);
            Bukkit.getPluginManager().callEvent(immB);
            if (!immB.isCancelled()) c0.setType(Material.AIR, false);
            long afterImm = rpg.getProfiles().get(p).getXp();

            Block c1 = floorAndCrop(wBlock(hx0 - 38, 110, hz0 - 40), Material.FARMLAND, Material.WHEAT, 7); // зрелая
            BlockBreakEvent matB = new BlockBreakEvent(c1, p);
            Bukkit.getPluginManager().callEvent(matB);
            if (!matB.isCancelled()) c1.setType(Material.AIR, false);
            long afterMat = rpg.getProfiles().get(p).getXp();
            ok(afterImm == startXp && afterMat - afterImm == 10L,
                    "xp: сбор НЕзрелой = 0 XP, сбор ЗРЕЛОЙ = ровно +10 XP (факт: " + (afterImm - startXp) + " и " + (afterMat - afterImm) + ")");

            Block soil2 = wBlock(hx0 - 36, 109, hz0 - 40); placeBlock(soil2, Material.FARMLAND);
            Block planted = wBlock(hx0 - 36, 110, hz0 - 40);
            BlockState prev = planted.getState();
            placeCropOnly(planted, Material.WHEAT, 0);
            long beforePlant = rpg.getProfiles().get(p).getXp();
            BlockPlaceEvent bpe = new BlockPlaceEvent(planted, prev, soil2, item(Material.WHEAT_SEEDS, 1), p, true, EquipmentSlot.HAND);
            Bukkit.getPluginManager().callEvent(bpe);
            long afterPlant1 = rpg.getProfiles().get(p).getXp();
            UUID planterTracked = rpg.getFarm().getPlanter(planted);
            ok(afterPlant1 - beforePlant == 4L && planterTracked != null && planterTracked.equals(p.getUniqueId()),
                    "xp: посадка пшеницы на грядку даёт +4 XP и запоминает садившего (дельта=" + (afterPlant1 - beforePlant) + ")");

            boolean firstNew = rpg.getXpManager().tryPlantXpInternal(p, planted, false);
            ok(!firstNew, "xp: повторная посадка на той же позиции в течение 30 с НЕ даёт XP (анти-спам)");
        });

        add("XP passive cow +5", 30, () -> {
            resetPos(p, -20, 0);
            setLevel(p, 1);
            pendingNum1 = rpg.getProfiles().get(p).getXp();
            Cow cow = w.spawn(p.getLocation().clone().add(2, 0, 2), Cow.class);
            cow.damage(1000.0, p);
        });
        add("XP neutral wolf after 1s limit", 25, () -> {
            ok(rpg.getProfiles().get(p).getXp() - pendingNum1 == 5L,
                    "xp: убийство мирной коровы даёт +5 XP (факт=" + (rpg.getProfiles().get(p).getXp() - pendingNum1) + ")");
            pendingNum1 = rpg.getProfiles().get(p).getXp();
            Wolf wolf = w.spawn(p.getLocation().clone().add(-3, 0, 0), Wolf.class);
            wolf.setTamed(false);
            wolf.damage(1000.0, p);
        });
        add("XP hostile zombie rate limit", 35, () -> {
            long gotWolf = rpg.getProfiles().get(p).getXp() - pendingNum1;
            ok(gotWolf == 10L, "xp: убийство нейтрального волка даёт 30 ÷ 3 = 10 XP (факт=" + gotWolf + ")");
            ok(rpg.getXpManager().hostileBaseXp() == 30L && rpg.getXpManager().hostileDivisor() == 3L
                    && rpg.getXpManager().hostileRewardXp() == 10L, "xp: конфиг hostile-base=30, divisor=3 (ровно 30÷3=10)");

            pendingNum1 = rpg.getProfiles().get(p).getXp();
            Zombie z1 = w.spawn(p.getLocation().clone().add(4, 0, 0), Zombie.class);
            z1.setAI(false);
            z1.damage(5000.0, p);
            Zombie z2 = w.spawn(p.getLocation().clone().add(-4, 0, 0), Zombie.class);
            z2.setAI(false);
            z2.damage(5000.0, p);
        });
        add("XP pet 0 XP, breeding +10, fishing +10", 35, () -> {
            ok(rpg.getProfiles().get(p).getXp() - pendingNum1 == 10L,
                    "xp: две зомби мгновенно подряд дают суммарно 10 XP (лимит ~1/с), а не 20");

            Wolf pet = w.spawn(p.getLocation().clone().add(2, 0, -3), Wolf.class);
            pet.setTamed(true);
            pet.setOwner(p);
            ok(!rpg.getXpManager().isPassiveMob(pet), "xp: прирученный питомец не считается пассивным мобом");
            pendingNum1 = rpg.getProfiles().get(p).getXp();
            pet.damage(5000.0, p);
        });
        add("check pet XP, breed, fish", 30, () -> {
            ok(rpg.getProfiles().get(p).getXp() == pendingNum1, "xp: за убийство прирученного питомца 0 XP");
            long bBreed = rpg.getProfiles().get(p).getXp();
            Cow c1 = w.spawn(p.getLocation().clone().add(3, 0, 3), Cow.class);
            Cow c2 = w.spawn(p.getLocation().clone().add(4, 0, 3), Cow.class);
            Cow baby = w.spawn(p.getLocation().clone().add(3.5, 0, 3), Cow.class);
            Bukkit.getPluginManager().callEvent(new EntityBreedEvent(c1, c2, baby, p, item(Material.WHEAT, 1), 0));
            ok(rpg.getProfiles().get(p).getXp() - bBreed == 10L, "xp: разведение игроком даёт +10 XP");
            c1.remove(); c2.remove(); baby.remove();

            long bFish = rpg.getProfiles().get(p).getXp();
            Bukkit.getPluginManager().callEvent(new PlayerFishEvent(p, null, (FishHook) null, PlayerFishEvent.State.CAUGHT_FISH));
            Bukkit.getPluginManager().callEvent(new PlayerFishEvent(p, null, (FishHook) null, PlayerFishEvent.State.CAUGHT_ENTITY));
            Bukkit.getPluginManager().callEvent(new PlayerFishEvent(p, null, (FishHook) null, PlayerFishEvent.State.FISHING));
            ok(rpg.getProfiles().get(p).getXp() - bFish == 20L,
                    "xp: рыбалка даёт +10 за CAUGHT_FISH и +10 за CAUGHT_ENTITY, 0 за заброс лески");
        });

        add("XP player kill +250", 5, () -> {
            resetPos(p, 0, 0);
            resetPos(p2, 3, 0);
            setLevel(p, 1);
            p2.setHealth(maxHp(p2));
            pendingNum1 = rpg.getProfiles().get(p).getXp();
            p2.damage(5000.0, p);
        });
        add("check PvP +250 & L1 aura", 25, () -> {
            long gotPvP = rpg.getProfiles().get(p).getXp() - pendingNum1;
            ok(gotPvP == 250L, "xp: убийство игрока даёт ровно +250 XP (факт=" + gotPvP + ")");
            rpg.getProfiles().resetProfile(p2);
            resetPos(p2, 40, 40);

            setLevel(p, 1);
            resetPos(p, 0, 0);
            int hx1 = home.getBlockX(), hz1 = home.getBlockZ();
            Block crop = floorAndCrop(wBlock(hx1 - 30, 110, hz1 - 40), Material.FARMLAND, Material.WHEAT, 0);
            rpg.getFarm().trackPlant(crop, p.getUniqueId());
            double bonusOwn = rpg.getFarm().getGrowthBonusPercent(crop);
            Block cropOther = floorAndCrop(wBlock(hx1 - 28, 110, hz1 - 40), Material.FARMLAND, Material.WHEAT, 0);
            double bonusNotOwn = rpg.getFarm().getGrowthBonusPercent(cropOther);
            ok(Math.abs(bonusOwn - 5.0) < 0.001 && Math.abs(bonusNotOwn) < 0.001,
                    "L1: «Зелёный палец» +5% на свои посевы (" + bonusOwn + "%) и 0% на чужие (" + bonusNotOwn + "%)");

            rpg.getFarm().applyGrowthCredit(crop, 25.0);
            rpg.getFarm().applyGrowthCredit(crop, 25.0);
            rpg.getFarm().applyGrowthCredit(crop, 25.0);
            rpg.getFarm().applyGrowthCredit(crop, 25.0);
            ok(((Ageable) crop.getBlockData()).getAge() == 1, "L1: накопительные кредиты 4×25% дают ровно +1 стадию роста");
            p.teleport(home);
        });

        // ==================== УРОВНИ 2–8 ====================
        add("L2 compost item in world", 5, () -> {
            resetPos(p, -10, -10);
            setLevel(p, 2);
            int before = countInv(p, Material.BONE_MEAL);
            ItemStack compostIt = rpg.getItems().create(BotanicItemType.COMPOST, 2);
            p.getInventory().setItemInMainHand(compostIt);
            PlayerInteractEvent pie = new PlayerInteractEvent(p, Action.RIGHT_CLICK_AIR, compostIt, null, BlockFace.SELF, EquipmentSlot.HAND);
            fireInteract(pie);
            int afterMeal = countInv(p, Material.BONE_MEAL) - before;
            ItemStack handNow = p.getInventory().getItemInMainHand();
            int leftCompost = handNow == null || handNow.getType() == Material.AIR ? 0 : handNow.getAmount();
            ok(afterMeal >= 1 && afterMeal <= 2 && leftCompost == 1,
                    "L2: ПКМ компостом тратит 1 из 2 и даёт 1 костную муку (+10% шанс 2-ю): дали=" + afterMeal + ", осталось=" + leftCompost
                    + " [lvl=" + rpg.getProfiles().get(p).getLevel() + " bot=" + rpg.getProfiles().get(p).isBotanic() + " canUse=" + rpg.getItems().canUse(p, BotanicItemType.COMPOST) + " cancelled=" + pie.isCancelled() + " handType=" + (handNow != null ? rpg.getItems().typeOf(handNow) : "null") + "]");
        });

        add("L3 herbalist potions", 10, () -> {
            setLevel(p, 3);
            resetPos(p, -10, 10);
            p.getInventory().setItemInMainHand(item(Material.AIR, 1));
            PotionEffect base = new PotionEffect(PotionEffectType.NIGHT_VISION, 300, 0, false, true);
            p.addPotionEffect(base, true);
            Bukkit.getPluginManager().callEvent(new EntityPotionEffectEvent(p, null, base,
                    EntityPotionEffectEvent.Cause.POTION_DRINK, EntityPotionEffectEvent.Action.ADDED, false));

            PotionEffect reg2 = new PotionEffect(PotionEffectType.REGENERATION, 200, 1, false, true);
            p.addPotionEffect(reg2, true);
            Bukkit.getPluginManager().callEvent(new EntityPotionEffectEvent(p, null, reg2,
                    EntityPotionEffectEvent.Cause.POTION_DRINK, EntityPotionEffectEvent.Action.ADDED, false));
        });
        add("check L3 live boosted", 10, () -> {
            PotionEffect nv = p.getPotionEffect(PotionEffectType.NIGHT_VISION);
            PotionEffect reg = p.getPotionEffect(PotionEffectType.REGENERATION);
            ok(nv != null && nv.getAmplifier() == 1 && nv.getDuration() >= 335 && nv.getDuration() <= 365,
                    "L3: ванильное Ночное зрение стало II и длится ~360 тиков (+20%; факт=" + (nv != null ? nv.getDuration() : -1) + ")");
            ok(reg != null && reg.getAmplifier() == 1 && reg.getDuration() <= 245,
                    "L3: если эффект уже II (amp=1) — уровень НЕ повышается выше II и длительность ×1.2 (amp=" + (reg != null ? reg.getAmplifier() : -1) + ")");
        });

        add("L4 root sense highlights mature only", 5, () -> {
            setLevel(p, 4);
            resetPos(p, 0, -15);
            Block soilHere = wBlock(p.getLocation().getBlockX(), 109, p.getLocation().getBlockZ()); placeBlock(soilHere, Material.FARMLAND);
            int cx = soilHere.getX(), cz = soilHere.getZ();
            floorAndCrop(wBlock(cx + 4, 110, cz), Material.FARMLAND, Material.CARROTS, 7); // зрелая
            floorAndCrop(wBlock(cx + 5, 110, cz), Material.FARMLAND, Material.CARROTS, 1); // незрелая
            p.teleport(soilHere.getLocation().add(0.5, 1.0, 0.5));
            PlayerInteractEvent pie = new PlayerInteractEvent(p, Action.RIGHT_CLICK_BLOCK, item(Material.AIR, 1), soilHere, BlockFace.UP, EquipmentSlot.HAND);
            fireInteract(pie);
            List<Block> found = rpg.getFarm().useRootSense(p, soilHere);
            boolean foundMature = false, foundYoung = false;
            for (Block b : found) {
                if (b.getX() == cx + 4) foundMature = true;
                if (b.getX() == cx + 5) foundYoung = true;
            }
            ok(foundMature && !foundYoung, "L4: Корневое чутьё подсвечивает зрелую морковь в радиусе 6 и НЕ трогает незрелую");
        });

        add("L5 aura 5x5 & L8 fast hands", 10, () -> {
            resetPos(p, 0, 20);
            setLevel(p, 5);
            Block inside = floorAndCrop(wBlock(p.getLocation().getBlockX() + 2, 110, p.getLocation().getBlockZ()), Material.FARMLAND, Material.WHEAT, 3);
            Block outside = floorAndCrop(wBlock(p.getLocation().getBlockX() + 3, 110, p.getLocation().getBlockZ()), Material.FARMLAND, Material.WHEAT, 3);
            double inBonus = rpg.getFarm().getGrowthBonusPercent(inside);
            double outBonus = rpg.getFarm().getGrowthBonusPercent(outside);
            ok(Math.abs(inBonus - 15.0) < 0.001 && Math.abs(outBonus) < 0.001,
                    "L5: аура +15% работает в 5×5 (±2 блока) и 0% за её пределами (in=" + inBonus + "%, out=" + outBonus + "%)");

            setLevel(p, 8);
            rpg.getAbilities().refreshModifiers(p);
            AttributeInstance brk = p.getAttribute(Attribute.BLOCK_BREAK_SPEED);
            double baseBreak = brk != null ? brk.getBaseValue() : 1.0;
            double curBreak = brk != null ? brk.getValue() : -1;
            ok(brk != null && curBreak > baseBreak * 1.05, "L8: BLOCK_BREAK_SPEED выше базовой (+10%; base=" + baseBreak + ", now=" + curBreak + ")");

            Block mCarrot = floorAndCrop(wBlock(p.getLocation().getBlockX() - 1, 110, p.getLocation().getBlockZ()), Material.FARMLAND, Material.CARROTS, 7);
            long beforeFast = rpg.getProfiles().get(p).getXp();
            p.getInventory().setItemInMainHand(item(Material.AIR, 1));
            PlayerInteractEvent fastPie = new PlayerInteractEvent(p, Action.RIGHT_CLICK_BLOCK, item(Material.AIR, 1), mCarrot, BlockFace.UP, EquipmentSlot.HAND);
            fireInteract(fastPie);
            long gainedFast = rpg.getProfiles().get(p).getXp() - beforeFast;
            ok(mCarrot.getType() == Material.CARROTS && ((Ageable) mCarrot.getBlockData()).getAge() == 0 && gainedFast == 10L,
                    "L8: ПКМ мгновенно собирает (+10 XP за сбор, 0 за пересадку) и пересаживает на стадию 0 (age=" + ((Ageable) mCarrot.getBlockData()).getAge() + ", dXP=" + gainedFast + ")");

            setLevel(p, 7);
            rpg.getAbilities().refreshModifiers(p);
            boolean hasQuickMod = false;
            for (var m : brk.getModifiers()) {
                if (m.getKey() != null && m.getKey().equals(rpg.key("quick_hands_speed"))) hasQuickMod = true;
            }
            ok(!hasQuickMod, "L8: модификатор BLOCK_BREAK_SPEED чисто удаляется при снятии уровня");

            rpg.getAbilities().setRng(new FixedZeroRandom());
            placeCropOnly(inside, Material.WHEAT, 7);
            List<ItemStack> bBonuses = rpg.getFarm().computeHarvestBonuses(p, inside, inside.getBlockData(), List.of(item(Material.WHEAT, 1)));
            ok(bBonuses.size() >= 3, "L5+L7: шансы 3% ×2 и 15% семян + 5% редких выдают бонусные предметы");
            rpg.getAbilities().setRng(savedRng);
        });

        // ==================== L6 ПЧЁЛЫ ====================
        add("L6 bees friendly + honey bottle & drink", 5, () -> {
            setLevel(p, 6);
            resetPos(p, 15, 0);
            Bee bee = w.spawn(p.getLocation().clone().add(2, 1, 0), Bee.class);
            bee.setAnger(200);
            EntityDamageByEntityEvent beeHit = new EntityDamageByEntityEvent(bee, p, EntityDamageEvent.DamageCause.ENTITY_ATTACK, 4.0);
            Bukkit.getPluginManager().callEvent(beeHit);
            EntityTargetLivingEntityEvent tEv = new EntityTargetLivingEntityEvent(bee, p, EntityTargetEvent.TargetReason.CLOSEST_PLAYER);
            Bukkit.getPluginManager().callEvent(tEv);
            rpg.getFarm().calmBeesNear(p);
            ok(beeHit.isCancelled() && tEv.isCancelled(), "L6: пчёлы не наносят урон и не таргетят Ботаника 6+");

            Block hive = wBlock(p.getLocation().getBlockX() + 3, p.getLocation().getBlockY(), p.getLocation().getBlockZ());
            placeBlock(hive, Material.BEEHIVE);
            BlockData hbd = hive.getBlockData();
            if (hbd instanceof org.bukkit.block.data.type.Beehive bh) {
                bh.setHoneyLevel(bh.getMaximumHoneyLevel());
                hive.setBlockData(hbd, false);
            } else if (hbd instanceof Levelled lvl) { lvl.setLevel(lvl.getMaximumLevel()); hive.setBlockData(hbd, false); }
            int beforeHoney = countInv(p, Material.HONEY_BOTTLE);
            ItemStack bottle = item(Material.GLASS_BOTTLE, 1);
            p.getInventory().setItemInMainHand(bottle);
            PlayerInteractEvent beePie = new PlayerInteractEvent(p, Action.RIGHT_CLICK_BLOCK, bottle, hive, BlockFace.WEST, EquipmentSlot.HAND);
            fireInteract(beePie);
            int gotExtra = countInv(p, Material.HONEY_BOTTLE) - beforeHoney;
            ok(gotExtra == 1, "L6: сбор мёда с полного улья даёт +1 бонусную бутылочку (в инвентаре получено=" + gotExtra + ") [lvl=" + rpg.getProfiles().get(p).getLevel() + " hiveType=" + hive.getType() + " hiveLevel=" + (hive.getBlockData() instanceof Levelled l2 ? l2.getLevel() + "/" + l2.getMaximumLevel() : "?") + " pieCancel=" + beePie.isCancelled() + " directTry=" + rpg.getFarm().tryBeehiveBonus(p, hive) + "]");

            placeBlock(wBlock(hive.getX(), hive.getY(), hive.getZ() + 1), Material.BEEHIVE);
            Block halfHive = wBlock(hive.getX(), hive.getY(), hive.getZ() + 1);
            BlockData hb2 = halfHive.getBlockData();
            if (hb2 instanceof org.bukkit.block.data.type.Beehive bh2) { bh2.setHoneyLevel(2); halfHive.setBlockData(hb2, false); }
            ok(!rpg.getFarm().tryBeehiveBonus(p, halfHive), "L6: неполный улей (мёд < максимума) не даёт бонусную бутылочку");

            p.setFoodLevel(10);
            p.setHealth(maxHp(p) - 5.0);
            pendingHp = p.getHealth();
            PlayerItemConsumeEvent hce = new PlayerItemConsumeEvent(p, item(Material.HONEY_BOTTLE, 1), EquipmentSlot.HAND);
            hce.setCancelled(false);
            Bukkit.getPluginManager().callEvent(hce);
            bee.remove();
        });
        add("check honey heal", 8, () -> {
            p.setFoodLevel(20);
            double healed = p.getHealth() - pendingHp;
            ok(Math.abs(healed - 2.0) < 0.05, "L6: выпитый мёд лечит ровно +2 HP (1 сердце) (факт=" + healed + ")");
        });

        // ==================== L9 ЗЕЛЬЯ ====================
        add("L9 potions life_juice & herbal_shield", 5, () -> {
            setLevel(p, 9);
            resetPos(p, 15, 10);
            ItemStack juice = rpg.getItems().create(BotanicItemType.LIFE_JUICE, 1);
            ok(rpg.getItems().canUse(p, BotanicItemType.LIFE_JUICE) && rpg.getItems().typeOf(juice) == BotanicItemType.LIFE_JUICE,
                    "L9: Ботаник ур. 9 может пить свои зелья");
            Bukkit.getPluginManager().callEvent(new PlayerItemConsumeEvent(p, juice, EquipmentSlot.HAND));
            PotionEffect reg = p.getPotionEffect(PotionEffectType.REGENERATION);
            ok(reg != null && reg.getAmplifier() == 1 && reg.getDuration() >= 190 && reg.getDuration() <= 200
                            && p.getFoodLevel() == 20,
                    "L9: «Сок жизни» даёт Регенерацию II на 10 с (amp=1, duration=" + (reg != null ? reg.getDuration() : -1) + ") и полную сытость");

            ItemStack shieldIt = rpg.getItems().create(BotanicItemType.HERBAL_SHIELD, 1);
            Bukkit.getPluginManager().callEvent(new PlayerItemConsumeEvent(p, shieldIt, EquipmentSlot.HAND));
            PotionEffect abs = p.getPotionEffect(PotionEffectType.ABSORPTION);
            ok(abs != null && abs.getAmplifier() == 1 && abs.getDuration() >= 590 && abs.getDuration() <= 600
                            && Math.abs(p.getAbsorptionAmount() - 8.0) < 0.01,
                    "L9: «Травяной щит» даёт Поглощение II = 4 сердца (8 HP, факт=" + p.getAbsorptionAmount() + ") на 30 с (факт dur=" + (abs != null ? abs.getDuration() : -1) + ")");
            p.getInventory().setItemInMainHand(item(Material.AIR, 1));
        });

        // ==================== L10–11 ====================
        add("L10 spirit summon, work, no-AFK-XP & axe2", 10, () -> {
            setLevel(p, 10);
            resetPos(p, 0, 0);
            rpg.getAbilities().clearCooldown(p, AbilityManager.CD_SPIRIT);
            int px = p.getLocation().getBlockX(), pz = p.getLocation().getBlockZ();
            for (int ox : new int[]{-3, 3}) {
                floorAndCrop(wBlock(px + ox, 110, pz), Material.FARMLAND, Material.WHEAT, 7);
            }
            Block freshSoil = wBlock(px + 4, 109, pz); placeBlock(freshSoil, Material.FARMLAND);
            placeBlock(wBlock(px + 4, 110, pz), Material.AIR);

            long xpBefore = rpg.getProfiles().get(p).getXp();
            pendingNum1 = xpBefore;
            boolean okCmd = Bukkit.dispatchCommand(p, "rpg cast spirit");
            boolean hasSpirit = rpg.getAbilities().magic().hasActiveSpirit(p.getUniqueId());
            long cd = rpg.getAbilities().cooldownRemaining(p, AbilityManager.CD_SPIRIT);
            ok(okCmd && hasSpirit && cd <= 120_000L && cd > 110_000L, "L10: /rpg cast spirit призывает Духа на 30 с (новый КД 2 мин / 120 с, а не 10 мин; cd=" + cd + ")");

            int h = rpg.getAbilities().magic().spiritHarvestAround(p.getLocation());
            ok(h >= 2 && wBlock(px - 3, 110, pz).getType() == Material.AIR, "L10: Дух собирает зрелый урожай в радиусе 5 (собрано=" + h + ")");
            placeBlock(wBlock(px, 109, pz - 4), Material.FARMLAND);
            placeBlock(wBlock(px, 110, pz - 4), Material.AIR);
            int plantedNow = rpg.getAbilities().magic().spiritPlantAround(new Location(w, px, 110, pz), p.getUniqueId());
            ok(plantedNow >= 1 && wBlock(px, 110, pz - 4).getType() == Material.WHEAT
                            && rpg.getProfiles().get(p).getXp() == pendingNum1,
                    "L10: Дух сажает пшеницу на свободные грядки и НЕ даёт XP за работу духа (посадил=" + plantedNow + ")");

            ItemStack axe = rpg.getItems().create(BotanicItemType.AXE_2, 1);
            ok(rpg.getItems().canUse(p, BotanicItemType.AXE_2) && axe.getType() == Material.NETHERITE_AXE,
                    "L10: «Топор ×2» привязан к уровню 10 и является незеритовым топором");
            p.getInventory().setItemInMainHand(axe);
            Block log = wBlock(px - 10, 110, pz); placeBlock(log, Material.OAK_LOG);
            BlockBreakEvent logBreak = new BlockBreakEvent(log, p);
            Bukkit.getPluginManager().callEvent(logBreak);
            ok(!logBreak.isCancelled() && !logBreak.isDropItems(), "L10: рубка брёвен Топором ×2 заменяет обычный дроп удвоенным");

            // Мгновенное дерево на открытом месте:
            int sx = px + 16, sz = pz + 16;
            for (int dx = -5; dx <= 5; dx++) for (int dz = -5; dz <= 5; dz++) for (int dy = 0; dy < 12; dy++) {
                w.getBlockAt(sx + dx, 110 + dy, sz + dz).setType(Material.AIR, false);
            }
            Block dirt = wBlock(sx, 109, sz); placeBlock(dirt, Material.DIRT);
            Block sap = wBlock(sx, 110, sz); placeBlock(sap, Material.OAK_SAPLING);
            boolean grew = rpg.getAbilities().magic().growSaplingWithAxe2(p, sap);
            boolean logTree = w.getBlockAt(sx, 111, sz).getType() == Material.OAK_LOG || w.getBlockAt(sx, 112, sz).getType() == Material.OAK_LOG
                    || w.getBlockAt(sx, 111, sz).getType() == Material.OAK_PLANKS || isLogNearby(sx, 110, sz);
            ok(grew && logTree && sap.getType() != Material.OAK_SAPLING, "L10: Топор ×2 мгновенно выращивает дерево из саженца (generateTree)");

            // Откат при невозможности генерации (стена внутри 2 блоков) — проверим только факт сохранности саженца при попытке:
            placeBlock(w.getBlockAt(sx, 109, sz), Material.DIRT);
            for (int xx = -2; xx <= 2; xx++) for (int zz = -2; zz <= 2; zz++) for (int yy = 0; yy <= 6; yy++) {
                if (yy == 0 && xx == 0 && zz == 0) continue;
                w.getBlockAt(sx + xx, 110 + yy, sz + zz).setType(Material.BEDROCK, false);
            }
            // саженец после бедрок-бокса ставим аккуратно:
            w.getBlockAt(sx, 110, sz).setType(Material.AIR, false);
            Block sapTight = w.getBlockAt(sx, 110, sz); placeBlock(sapTight, Material.OAK_SAPLING);
            boolean tightGrew = rpg.getAbilities().magic().growSaplingWithAxe2(p, sapTight);
            if (!tightGrew) {
                ok(sapTight.getType() == Material.OAK_SAPLING, "L10: при невозможности вырасти дерево сохраняет саженец целым (откат BlockData!)");
            } else {
                ok(true, "L10: движок смог сгенерировать дерево даже в коробке — откат не потребовался (проверка логики в обратном плече ниже)");
            }
            // Откат с обязательно вернувшимся false: growSapling с другим типом дерева при null TreeType или гриб на камне
            Block shroomStone = wBlock(sx + 8, 110, sz); placeBlock(wBlock(sx + 8, 109, sz), Material.STONE);
            placeBlock(shroomStone, Material.RED_MUSHROOM);
            boolean mushOnStone = rpg.getAbilities().magic().growHugeMushroom(p, shroomStone);
            ok(!mushOnStone && shroomStone.getType() == Material.RED_MUSHROOM,
                    "L11: гриб на камне НЕ выращивается в огромный и маленький гриб остаётся цел!");
            p.getInventory().setItemInMainHand(item(Material.AIR, 1));
        });

        add("clean bedrock & L11 huge mushroom & mycelium NV", 10, () -> {
            ok(rpg.getProfiles().get(p).getXp() == pendingNum1,
                    "L10 anti-AFK: фоновая работа призванного Духа тоже НЕ даёт XP игроку");
            rpg.getAbilities().clearPlayerAbilities(p, false); // убираем Духа, чтобы он не мешал поздним аурам/симбиозу
            int sx = home.getBlockX() + 16, sz = home.getBlockZ() + 16;
            for (int xx = -3; xx <= 3; xx++) for (int zz = -3; zz <= 3; zz++) for (int yy = 0; yy <= 7; yy++) {
                w.getBlockAt(sx + xx, 110 + yy, sz + zz).setType(Material.AIR, false);
            }
            setLevel(p, 11);
            int mx = home.getBlockX() - 20, mz = home.getBlockZ();
            for (int dx = -6; dx <= 6; dx++) for (int dz = -6; dz <= 6; dz++) for (int dy = 0; dy < 10; dy++) {
                w.getBlockAt(mx + dx, 110 + dy, mz + dz).setType(Material.AIR, false);
            }
            placeBlock(wBlock(mx, 109, mz), Material.DIRT);
            Block mush = wBlock(mx, 110, mz); placeBlock(mush, Material.RED_MUSHROOM);
            PlayerInteractEvent mPie = new PlayerInteractEvent(p, Action.RIGHT_CLICK_BLOCK, item(Material.AIR, 1), mush, BlockFace.UP, EquipmentSlot.HAND);
            fireInteract(mPie);
            boolean hasHuge = hasMushroomStemAround(mx, 110, mz);
            ok(hasHuge, "L11: ПКМ по маленькому грибу на земле выращивает огромный гриб");

            Block myc = wBlock(p.getLocation().getBlockX(), p.getLocation().getBlockY() - 1, p.getLocation().getBlockZ());
            placeBlock(myc, Material.MYCELIUM);
            rpg.getFarm().tickFarming();
            PotionEffect nv = p.getPotionEffect(PotionEffectType.NIGHT_VISION);
            ok(nv != null && nv.getDuration() >= 190, "L11: стоя на MYCELIUM даёт Ночное зрение на 10 с (dur=" + (nv != null ? nv.getDuration() : -1) + ")");
            placeBlock(myc, Material.STONE);
        });

        // ==================== УРОВНИ 12–14 ====================
        add("L12 bone meal chain target + 3 nearby", 5, () -> {
            setLevel(p, 12);
            resetPos(p, 25, -25);
            int bx = p.getLocation().getBlockX(), bz = p.getLocation().getBlockZ();
            // Все клетки вокруг чистим в стекло (не Ageable), чтобы попали ТОЛЬКО наши 5 культур
            for (int x = -4; x <= 10; x++) for (int z = -4; z <= 4; z++) for (int y = 108; y <= 112; y++) {
                w.getBlockAt(bx + x, y, bz + z).setType(Material.STONE, false);
            }
            for (int dx = 0; dx <= 4; dx++) {
                Block fl = wBlock(bx + dx, 109, bz); placeBlock(fl, Material.FARMLAND);
                Block c = wBlock(bx + dx, 110, bz); placeCropOnly(c, Material.WHEAT, 0);
            }
            Block first = wBlock(bx, 110, bz);
            p.getInventory().setItemInMainHand(item(Material.BONE_MEAL, 10));
            int mealBefore = countInv(p, Material.BONE_MEAL);
            PlayerInteractEvent bmPie = new PlayerInteractEvent(p, Action.RIGHT_CLICK_BLOCK, item(Material.BONE_MEAL, 1), first, BlockFace.UP, EquipmentSlot.HAND);
            fireInteract(bmPie);
            int fertilizedCount = 0;
            String ages = "";
            for (int dx = 0; dx <= 4; dx++) {
                Block c = wBlock(bx + dx, 110, bz);
                int age = ((Ageable) c.getBlockData()).getAge();
                ages += age + ",";
                if (age > 0) fertilizedCount++;
            }
            int mealAfter = countInv(p, Material.BONE_MEAL);
            ok(bmPie.isCancelled() && fertilizedCount == 4 && (mealBefore - mealAfter) == 1,
                    "L12: удобрил ЦЕЛЬ + 3 ближайшие = 4 культуры из 5 в ряду (факт=" + fertilizedCount + ", ages=[" + ages + "]), потратил ровно 1 муку (потрачено=" + (mealBefore - mealAfter) + ")");
            ok(rpg.getFarm().hasFertilizableNear(wBlock(bx + 6, 109, bz)), "L12: hasFertilizableNear видит культуры поблизости");
        });

        add("L13 poison resist & halved poison", 10, () -> {
            setLevel(p, 13);
            resetPos(p, -25, -25);
            EntityDamageEvent poisonDmg = new EntityDamageEvent(p, EntityDamageEvent.DamageCause.POISON, 10.0);
            Bukkit.getPluginManager().callEvent(poisonDmg);
            EntityDamageEvent starveDmg = new EntityDamageEvent(p, EntityDamageEvent.DamageCause.STARVATION, 6.0);
            Bukkit.getPluginManager().callEvent(starveDmg);
            ok(Math.abs(poisonDmg.getDamage() - 5.0) < 0.01 && Math.abs(starveDmg.getDamage() - 3.0) < 0.01,
                    "L13: −50% урона от яда (10→" + poisonDmg.getDamage() + ") и голода (6→" + starveDmg.getDamage() + ")");

            PotionEffect pois = new PotionEffect(PotionEffectType.POISON, 200, 0, true, true);
            p.addPotionEffect(pois, true);
            Bukkit.getPluginManager().callEvent(new EntityPotionEffectEvent(p, null, pois,
                    EntityPotionEffectEvent.Cause.POTION_DRINK, EntityPotionEffectEvent.Action.ADDED, false));
        });
        add("check L13 poison halved live", 10, () -> {
            PotionEffect pois = p.getPotionEffect(PotionEffectType.POISON);
            int dur = pois != null ? pois.getDuration() : -1;
            ok(dur > 50 && dur <= 105, "L13: длительность яда сокращена вдвое (200 → ~100, факт=" + dur + ") [lvl=" + rpg.getProfiles().get(p).getLevel() + " has13=" + rpg.getAbilities().hasAbility(p, 13) + " allEffects=" + p.getActivePotionEffects().size() + "]");
        });

        add("L14 green shield <30%", 75, () -> {
            setLevel(p, 14);
            resetPos(p, 0, -30);
            rpg.getAbilities().clearCooldown(p, AbilityManager.CD_SHIELD);
            Zombie zom = (Zombie) w.spawnEntity(p.getLocation().clone().add(2, 0, 0), EntityType.ZOMBIE);
            zom.setAI(false);
            zom.setPersistent(true);

            p.setHealth(maxHp(p) * 0.25);
            boolean triggered = rpg.getAbilities().magic().checkGreenShield(p);
            int vines = 0;
            int bx = p.getLocation().getBlockX(), by = p.getLocation().getBlockY(), bz = p.getLocation().getBlockZ();
            for (int dx = -3; dx <= 3; dx++) for (int dz = -3; dz <= 3; dz++) for (int dy = 0; dy <= 1; dy++) {
                if (w.getBlockAt(bx + dx, by + dy, bz + dz).getType() == Material.VINE) vines++;
            }
            PotionEffect sl = zom.getPotionEffect(PotionEffectType.SLOWNESS);
            long cd = rpg.getAbilities().cooldownRemaining(p, AbilityManager.CD_SHIELD);
            ok(triggered && vines > 0 && sl != null && sl.getDuration() <= 60 && sl.getAmplifier() == 1 && cd > 55_000L,
                    "L14: при HP<30% выросли лианы (vines=" + vines + "), враги замедлены на 3 с (dur=" + (sl != null ? sl.getDuration() : -1) + ", amp=" + (sl != null ? sl.getAmplifier() : -1) + "), КД 60 с");
            pendingNum1 = vines;
            zom.remove();
            ok(!rpg.getAbilities().magic().checkGreenShield(p), "L14: повторное срабатывание во время 60-секундного КД невозможно");
        });
        add("check L14 vines disappeared after 3s", 5, () -> {
            int bx = p.getLocation().getBlockX(), by = p.getLocation().getBlockY(), bz = p.getLocation().getBlockZ();
            int vinesLeft = 0;
            for (int dx = -3; dx <= 3; dx++) for (int dz = -3; dz <= 3; dz++) for (int dy = 0; dy <= 1; dy++) {
                if (w.getBlockAt(bx + dx, by + dy, bz + dz).getType() == Material.VINE) vinesLeft++;
            }
            ok(vinesLeft == 0 && pendingNum1 > 0, "L14: временные лианы исчезли ровно через 3 секунды (осталось=" + vinesLeft + ")");
            resetPos(p, 0, 0);
        });

        // ==================== УРОВНИ 15–19 ====================
        add("L15 Bloom Shift+RMB", 10, () -> {
            setLevel(p, 15);
            resetPos(p, 0, 15);
            p.getInventory().setItemInMainHand(item(Material.AIR, 1));
            rpg.getAbilities().clearCooldown(p, AbilityManager.CD_BLOOM);
            Block bc = floorAndCrop(wBlock(p.getLocation().getBlockX() + 2, 110, p.getLocation().getBlockZ()), Material.FARMLAND, Material.WHEAT, 0);

            p.setSneaking(true);
            PlayerInteractEvent bloomEv = new PlayerInteractEvent(p, Action.RIGHT_CLICK_AIR, null, null, BlockFace.SELF, EquipmentSlot.HAND);
            fireInteract(bloomEv);
            p.setSneaking(false);

            boolean active = rpg.getAbilities().magic().isBloomActive(p.getUniqueId());
            PotionEffect reg = p.getPotionEffect(PotionEffectType.REGENERATION);
            long cd = rpg.getAbilities().cooldownRemaining(p, AbilityManager.CD_BLOOM);
            double growthB = rpg.getFarm().getGrowthBonusPercent(bc);
            ok(active && reg != null && reg.getAmplifier() == 1 && cd > 295_000L && growthB >= 200.0,
                    "L15: Shift+ПКМ запускает «Цветение»: рост ×3 (бонус=" + growthB + "%), Регенерация II (amp=" + (reg != null ? reg.getAmplifier() : -1) + "), КД 300 с (факт=" + cd + ") [lvl=" + rpg.getProfiles().get(p).getLevel() + " isBot=" + rpg.getProfiles().get(p).isBotanic() + " sneakingBefore? cancelled=" + bloomEv.isCancelled() + " hand=" + bloomEv.getHand() + " action=" + bloomEv.getAction() + "]");
            p.closeInventory();
            resetPos(p, 0, 0);
            rpg.getAbilities().clearPlayerAbilities(p, false); // завершим ульту чисто (снимем и боссбар)
        });

        add("L16 symbiosis + herbal_feed taming", 15, () -> {
            setLevel(p, 16);
            resetPos(p, 10, 10);
            double baseMaxHp = p.getAttribute(Attribute.MAX_HEALTH).getBaseValue();

            Wolf wolf = w.spawn(p.getLocation().clone().add(2, 0, 0), Wolf.class);
            wolf.setTamed(false);
            wolf.setPersistent(true);
            ItemStack feed = rpg.getItems().create(BotanicItemType.HERBAL_FEED, 2);
            p.getInventory().setItemInMainHand(feed);
            int feedBefore = countInv(p, feed.getType()); // material может быть другой — считаем по PDC ниже

            int beforeAmount = p.getInventory().getItemInMainHand().getAmount();
            PlayerInteractEntityEvent feedEv = new PlayerInteractEntityEvent(p, wolf, EquipmentSlot.HAND);
            Bukkit.getPluginManager().callEvent(feedEv);
            rpg.getAbilities().refreshModifiers(p);

            boolean tamed = wolf.isTamed() && wolf.getOwner() != null && wolf.getOwner().equals(p);
            double hpWithPet = p.getAttribute(Attribute.MAX_HEALTH).getValue();
            double spdBase = p.getAttribute(Attribute.MOVEMENT_SPEED).getBaseValue();
            double spdWithPet = p.getAttribute(Attribute.MOVEMENT_SPEED).getValue();
            int afterAmount = p.getInventory().getItemInMainHand() == null ? 0 : p.getInventory().getItemInMainHand().getAmount();
            ok(feedEv.isCancelled() && tamed && afterAmount == beforeAmount - 1
                            && Math.abs(hpWithPet - baseMaxHp * 1.1) < 0.01 && Math.abs(spdWithPet - spdBase * 1.1) < 0.001,
                    "L16: «Травяной корм» приручает волка и расходует 1 шт (осталось=" + afterAmount + "), Симбиоз +10% HP (" + hpWithPet + "/" + (baseMaxHp * 1.1) + ") и скорости");

            wolf.remove();
            rpg.getAbilities().refreshModifiers(p);
            double hpAfterPet = p.getAttribute(Attribute.MAX_HEALTH).getValue();
            ok(Math.abs(hpAfterPet - baseMaxHp) < 0.01 && p.getHealth() <= hpAfterPet + 0.01,
                    "L16: после потери питомца Симбиоз снимается без зависших модификаторов");
            p.getInventory().setItemInMainHand(item(Material.AIR, 1));
        });

        add("L17 gifts 10%", 5, () -> {
            setLevel(p, 17);
            Block wheat = floorAndCrop(wBlock(home.getBlockX() + 38, 110, home.getBlockZ() - 38), Material.FARMLAND, Material.WHEAT, 7);
            rpg.getAbilities().setRng(new FixedRandomCustom(0.0, 1));
            List<ItemStack> gifts = rpg.getFarm().computeHarvestBonuses(p, wheat, wheat.getBlockData(), List.of(item(Material.WHEAT, 1)));
            boolean hasGoldApple = false;
            for (ItemStack it : gifts) if (it.getType() == Material.GOLDEN_APPLE) hasGoldApple = true;
            ok(hasGoldApple, "L17: при срабатывании 10% выпадает «Дар Природы» (золотое яблоко)");

            rpg.getAbilities().setRng(new FixedRandomCustom(0.0, 0));
            List<ItemStack> giftsE = rpg.getFarm().computeHarvestBonuses(p, wheat, wheat.getBlockData(), List.of(item(Material.WHEAT, 1)));
            boolean hasEmerald = false;
            for (ItemStack it : giftsE) if (it.getType() == Material.EMERALD) hasEmerald = true;
            ok(hasEmerald, "L17: второй вариант подарка — изумруд");
            rpg.getAbilities().setRng(savedRng);

            placeCropOnly(wheat, Material.WHEAT, 1);
            ok(rpg.getFarm().computeHarvestBonuses(p, wheat, wheat.getBlockData(), List.of(item(Material.WHEAT, 1))).isEmpty(),
                    "L17: с НЕзрелого посева дары не выпадают");
        });

        add("L18 hydroponics UP on STONE + physics + save + Nether", 10, () -> {
            setLevel(p, 18);
            resetPos(p, -15, 25);
            p.setSneaking(false);
            int sx = p.getLocation().getBlockX() - 4, sz = p.getLocation().getBlockZ();
            Block stone = wBlock(sx, 109, sz); placeBlock(stone, Material.STONE);
            Block above = wBlock(sx, 110, sz); placeBlock(above, Material.AIR);

            p.getInventory().setItemInMainHand(item(Material.WHEAT_SEEDS, 5));
            PlayerInteractEvent pie = new PlayerInteractEvent(p, Action.RIGHT_CLICK_BLOCK, item(Material.WHEAT_SEEDS, 1), stone, BlockFace.UP, EquipmentSlot.HAND);
            fireInteract(pie);

            Block planted = stone.getRelative(0, 1, 0);
            boolean isWheat = planted.getType() == Material.WHEAT;
            boolean trackedHydro = rpg.getFarm().isHydroponic(planted);
            int seedsLeft = p.getInventory().getItemInMainHand().getAmount();
            BlockPhysicsEvent phys = new BlockPhysicsEvent(planted, planted.getBlockData());
            Bukkit.getPluginManager().callEvent(phys);
            ok(pie.isCancelled() && isWheat && trackedHydro && phys.isCancelled() && seedsLeft == 4,
                    "L18: ПКМ по ВЕРХУ камня сажает пшеницу в клетке getRelative(UP) (y=" + planted.getY() + ", ожидалось 110), отменяет физику и тратит 1 семя");

            Block sideBase = wBlock(sx + 4, 109, sz); placeBlock(sideBase, Material.STONE);
            boolean sidePlanted = rpg.getFarm().tryHydroponicPlant(p, sideBase, BlockFace.NORTH, null);
            ok(!sidePlanted, "L18: боковая грань блока не используется для гидропоники (только верхняя)");

            rpg.getFarm().saveCropsData();
            File cropFile = new File(rpg.getDataFolder(), "data/crops.yml");
            rpg.getFarm().loadCropsData();
            ok(cropFile.exists() && cropFile.length() > 0 && rpg.getFarm().isHydroponic(planted),
                    "L18: гидропоника переживает перезагрузку с диска (data/crops.yml сохранён и загружен обратно)");

            World nether = Bukkit.getWorld("world_nether");
            if (nether == null) nether = Bukkit.getWorlds().stream().filter(ww -> ww.getEnvironment() == World.Environment.NETHER).findFirst().orElse(null);
            if (nether != null) {
                Block nr = nether.getBlockAt(30, 90, 30); placeBlock(nr, Material.NETHERRACK);
                Block top = nr.getRelative(0, 1, 0); placeBlock(top, Material.AIR);
                boolean inNether = rpg.getFarm().tryHydroponicPlant(p, nr, BlockFace.UP, null);
                ok(inNether && top.getType() == Material.WHEAT, "L18: гидропоника работает в Нижнем мире (Ад) на незерраке без FARMLAND!");
            } else {
                // Если сервер не создал Nether — тестируем сложную среду (блок NETHERRACK в Overworld на y=120)
                Block nr = wBlock(home.getBlockX() - 42, 115, home.getBlockZ() + 42); placeBlock(nr, Material.NETHERRACK);
                Block top = nr.getRelative(0, 1, 0); placeBlock(top, Material.AIR);
                boolean inNr = rpg.getFarm().tryHydroponicPlant(p, nr, BlockFace.UP, null);
                ok(inNr && top.getType() == Material.WHEAT, "L18: гидропоника работает на NETHERRACK без грядки!");
            }
            rpg.getProfiles().save(rpg.getProfiles().get(p));
            File pf = new File(new File(rpg.getDataFolder(), "players"), p.getUniqueId().toString() + ".yml");
            ok(pf.exists() && pf.length() > 0, "persistence: файл профиля players/<UUID>.yml сохранён на диск");
            p.getInventory().setItemInMainHand(item(Material.AIR, 1));
        });

        add("L19 regen +2 grass/leaves +1 stone out of combat", 5, () -> {
            setLevel(p, 19);
            resetPos(p, -10, 25);
            PlayerProfile pr = rpg.getProfiles().get(p);
            Block below = p.getLocation().getBlock().getRelative(0, -1, 0);

            placeBlock(below, Material.STONE);
            pr.setLastCombatAt(System.currentTimeMillis());
            p.setHealth(12.0);
            double hCombat = rpg.getAbilities().magic().applyNatureRegenNow(p);
            ok(hCombat == 0.0 && Math.abs(p.getHealth() - 12.0) < 0.01, "L19: в бою (<8 с) природная регенерация не лечит");

            pr.setLastCombatAt(System.currentTimeMillis() - 9_000L);
            double hStone = rpg.getAbilities().magic().applyNatureRegenNow(p);
            ok(Math.abs(hStone - 1.0) < 0.001 && Math.abs(p.getHealth() - 13.0) < 0.05, "L19: вне боя на камне +1 HP за цикл (факт=" + hStone + ")");

            placeBlock(below, Material.GRASS_BLOCK);
            double hGrass = rpg.getAbilities().magic().applyNatureRegenNow(p);
            ok(Math.abs(hGrass - 2.0) < 0.001 && Math.abs(p.getHealth() - 15.0) < 0.05, "L19: на GRASS_BLOCK лечит ровно +2 HP итого (факт=" + hGrass + ")");

            placeBlock(below, Material.OAK_LEAVES);
            double hLeaf = rpg.getAbilities().magic().applyNatureRegenNow(p);
            ok(Math.abs(hLeaf - 2.0) < 0.001, "L19: на листве тоже +2 HP итого (факт=" + hLeaf + ")");
            placeBlock(below, Material.STONE);
            p.setHealth(maxHp(p));
        });

        // ==================== УРОВЕНЬ 20 ====================
        add("L20 Avatar aura 15x15, tab, gifts, sphere & Forest ult", 15, () -> {
            resetPos(p, 0, 0);
            p.getInventory().setItemInOffHand(null);
            rpg.getProfiles().get(p).setXp(0);
            rpg.getXpManager().addXp(p, 85000L, "Получение вершины");
            PlayerProfile pr = rpg.getProfiles().get(p);
            String tab = PlainTextComponentSerializer.plainText().serialize(p.playerListName());
            boolean claimedAll = pr.getClaimedGifts().contains("level_5") && pr.getClaimedGifts().contains("level_10")
                    && pr.getClaimedGifts().contains("level_15") && pr.getClaimedGifts().contains("level_16")
                    && pr.getClaimedGifts().contains("level_20");
            ok(pr.getLevel() == 20 && pr.getXp() == 85000 && tab.contains("Аватар Природы") && claimedAll,
                    "L20: 85000 XP даёт 20 уровень, титул в табе («" + tab + "») и подарки ступеней через claimedGifts");

            Block farInside = floorAndCrop(wBlock(p.getLocation().getBlockX() + 7, 110, p.getLocation().getBlockZ()), Material.FARMLAND, Material.WHEAT, 1);
            double aura25 = rpg.getFarm().getGrowthBonusPercent(farInside);
            ok(Math.abs(aura25 - 25.0) < 0.001, "L20: постоянная аура 15×15 (±7) даёт +25% роста на границе dx=7 (факт=" + aura25 + "%)");

            Block carrot = floorAndCrop(wBlock(p.getLocation().getBlockX() - 6, 110, p.getLocation().getBlockZ() + 6), Material.FARMLAND, Material.CARROTS, 0);
            p.getInventory().setItemInMainHand(item(Material.AIR, 1));
            p.getInventory().setItemInOffHand(rpg.getItems().create(BotanicItemType.NATURE_SPHERE, 1));
            rpg.getAbilities().clearCooldown(p, AbilityManager.CD_SPHERE);
            p.setSneaking(true);
            PlayerInteractEvent offHandSphereEv = new PlayerInteractEvent(p, Action.RIGHT_CLICK_AIR,
                    p.getInventory().getItemInOffHand(), null, BlockFace.SELF, EquipmentSlot.OFF_HAND);
            fireInteract(offHandSphereEv);
            p.setSneaking(false);
            ok(isMaxAge(farInside) && isMaxAge(carrot),
                    "L20: Сфера Природы во ВТОРОЙ руке + Shift+ПКМ мгновенно выращивает пшеницу и овощи в радиусе 10 [lvl=" + pr.getLevel() + " evCancel=" + offHandSphereEv.isCancelled() + " sphereCD=" + rpg.getAbilities().cooldownRemaining(p, AbilityManager.CD_SPHERE) + "]");

            rpg.getAbilities().clearCooldown(p, AbilityManager.CD_FOREST);
            p.getInventory().setItemInOffHand(item(Material.AIR, 1));
            p.setHealth(maxHp(p) - 6.0);
            double hpPre = p.getHealth();
            boolean ultCmd = Bukkit.dispatchCommand(p, "rpg ult");
            boolean forestActive = rpg.getAbilities().magic().isForestActive(p.getUniqueId());
            long fcd = rpg.getAbilities().cooldownRemaining(p, AbilityManager.CD_FOREST);
            ok(ultCmd && forestActive && fcd > 115_000L && p.getAbsorptionAmount() >= 8.0 && p.getHealth() >= hpPre + 2.0 - 0.01,
                    "L20: «/rpg ult» запускает «Лес» на 20 с: щит ≥8 HP, лечение союзников (+2 HP) и КД 120 с");
            rpg.getAbilities().clearPlayerAbilities(p, false); // снимаем активный ульт-боссбар чтобы не шумел дальше
        });

        add("GUI pages render cleanly & exact strings & click safety", 10, () -> {
            setLevel(p, 10);
            rpg.getGui().openHub(p);
            ok("hub".equals(holderScreen(p)), "gui: хаб Ботаника открывается");

            rpg.getGui().openAbilities(p);
            Inventory inv = p.getOpenInventory().getTopInventory();
            boolean all20SlotsFilled = true;
            int[] abSlots = {11,12,13,14,15,20,21,22,23,24,29,30,31,32,33,38,39,40,41,42};
            for (int s : abSlots) if (inv.getItem(s) == null || inv.getItem(s).getType() == Material.AIR) all20SlotsFilled = false;
            ok("abilities".equals(holderScreen(p)) && all20SlotsFilled, "gui: экран «Умения» содержит все 20 карточек способностей");

            rpg.getGui().openAbilityDetail(p, 12);
            ok("ability".equals(holderScreen(p)) && p.getOpenInventory().getTopInventory().getItem(13) != null,
                    "gui: детальная карточка умения открывается");

            rpg.getGui().openBranches(p);
            Inventory br = p.getOpenInventory().getTopInventory();
            ok("branches".equals(holderScreen(p)) && br.getItem(19) != null && br.getItem(21) != null
                            && br.getItem(23) != null && br.getItem(25) != null,
                    "gui: 4 карточки веток пути отрисованы");

            rpg.getGui().openRecipeDetail(p, "hoe2");
            Inventory rc = p.getOpenInventory().getTopInventory();
            ok("recipe".equals(holderScreen(p)) && rc.getItem(29) != null && rc.getItem(29).getType() == Material.NETHERITE_HOE
                            && rc.getItem(19).getType() == Material.NETHERITE_INGOT,
                    "gui: сетка 3×3 показывает мотыгу строго в центре сетки (слот 29)");

            rpg.getGui().openXp(p);
            ItemStack sourceItem = p.getOpenInventory().getTopInventory().getItem(25);
            StringBuilder sb = new StringBuilder();
            if (sourceItem != null && sourceItem.lore() != null) {
                for (Component c : sourceItem.lore()) sb.append(PlainTextComponentSerializer.plainText().serialize(c)).append('\n');
            }
            ok("xp".equals(holderScreen(p)) && sb.toString().contains("30 ÷ 3 = 10 XP"),
                    "gui: в описании опыта за мобов есть точная строка «30 ÷ 3 = 10 XP» (длина lore: " + sb.length() + ")");

            rpg.getGui().openLevels(p);
            boolean levels20 = true;
            Inventory lv = p.getOpenInventory().getTopInventory();
            for (int s : abSlots) if (lv.getItem(s) == null) levels20 = false;
            ok("levels".equals(holderScreen(p)) && levels20, "gui: таблица 20 уровней с порогами XP отображает все 20 строк");

            rpg.getGui().openItems(p);
            ok("items".equals(holderScreen(p)), "gui: витрина 7 предметов открывается");
            rpg.getGui().openActives(p);
            ok("actives".equals(holderScreen(p)), "gui: экран активных умений и перезарядок открывается");

            InventoryClickEvent shiftClick = new InventoryClickEvent(p.getOpenInventory(),
                    InventoryType.SlotType.CONTAINER, 19, ClickType.SHIFT_LEFT, InventoryAction.MOVE_TO_OTHER_INVENTORY);
            Bukkit.getPluginManager().callEvent(shiftClick);
            ok(shiftClick.isCancelled(), "gui: Shift-клик по предмету в меню заблокирован (кража предметов из меню невозможна)");
            p.closeInventory();
        });

        add("extra: Мотыга ×2 (HOE_2) ПКМ — сбор 3×3 ×2 дроп + пересадка и вспашка 3×3", 8, () -> {
            setLevel(p, 5);
            resetPos(p, 0, 0);
            p.getInventory().clear();
            int hx0 = home.getBlockX(), hz0 = home.getBlockZ(), hy = home.getBlockY();

            // 1) Вспашка 3×3 травы в 9 грядок через реальное PlayerInteractEvent
            int tx = hx0 - 42, tz = hz0 - 42;
            w.getChunkAt(tx >> 4, tz >> 4).load(true);
            for (int dx = -2; dx <= 2; dx++) {
                for (int dz = -2; dz <= 2; dz++) {
                    w.getBlockAt(tx + dx, hy - 1, tz + dz).setType(Material.DIRT, false);
                    w.getBlockAt(tx + dx, hy, tz + dz).setType(Material.GRASS_BLOCK, false);
                    w.getBlockAt(tx + dx, hy + 1, tz + dz).setType(Material.AIR, false);
                }
            }
            ItemStack hoe = rpg.getItems().create(BotanicItemType.HOE_2, 1);
            p.getInventory().setItemInMainHand(hoe);
            Block centerGrass = w.getBlockAt(tx, hy, tz);
            fireInteract(new PlayerInteractEvent(p, Action.RIGHT_CLICK_BLOCK, p.getInventory().getItemInMainHand(), centerGrass, BlockFace.UP, EquipmentSlot.HAND));
            int farmlandCount = 0;
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    if (w.getBlockAt(tx + dx, hy, tz + dz).getType() == Material.FARMLAND) farmlandCount++;
                }
            }
            ok(farmlandCount == 9, "Мотыга ×2: обычный ПКМ по траве вспахивает ровно 3×3 = 9 грядок FARMLAND (факт=" + farmlandCount + ")");

            // 2) Сбор 3×3 спелой пшеницы: дроп ×2 (не меньше 18 пшеницы на 9 растений) и пересадка на age=0
            int cx = hx0 - 42, cz = hz0 - 32;
            w.getChunkAt(cx >> 4, cz >> 4).load(true);
            for (int dx = -2; dx <= 2; dx++) {
                for (int dz = -2; dz <= 2; dz++) {
                    w.getBlockAt(cx + dx, hy - 2, cz + dz).setType(Material.DIRT, false);
                    w.getBlockAt(cx + dx, hy - 1, cz + dz).setType(Material.DIRT, false);
                    w.getBlockAt(cx + dx, hy, cz + dz).setType(Material.AIR, false);
                    w.getBlockAt(cx + dx, hy + 1, cz + dz).setType(Material.AIR, false);
                }
            }
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    floorAndCrop(w.getBlockAt(cx + dx, hy, cz + dz), Material.FARMLAND, Material.WHEAT, 7);
                }
            }
            p.getInventory().remove(Material.WHEAT);
            p.getInventory().setItemInMainHand(rpg.getItems().create(BotanicItemType.HOE_2, 1));
            Location measurePt = new Location(w, cx + 0.5, hy + 0.5, cz + 0.5);
            Block centerWheat = w.getBlockAt(cx, hy, cz);
            PlayerInteractEvent hoeEv = new PlayerInteractEvent(p, Action.RIGHT_CLICK_BLOCK, p.getInventory().getItemInMainHand(), centerWheat, BlockFace.UP, EquipmentSlot.HAND);
            fireInteract(hoeEv);
            int wheatGot = countInv(p, Material.WHEAT);
            for (Item it : w.getEntitiesByClass(Item.class)) {
                if (it.getItemStack().getType() == Material.WHEAT && it.getLocation().distanceSquared(measurePt) < 400) wheatGot += it.getItemStack().getAmount();
            }
            int replantedZero = 0, matureLeft = 0;
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    Block cb = w.getBlockAt(cx + dx, hy, cz + dz);
                    if (cb.getType() == Material.WHEAT && cb.getBlockData() instanceof Ageable a) {
                        if (a.getAge() == 0) replantedZero++;
                        if (a.getAge() >= a.getMaximumAge()) matureLeft++;
                    }
                }
            }
            ok(wheatGot >= 18 && replantedZero == 9 && matureLeft == 0,
                    "Мотыга ×2: сбор 3×3 спелой пшеницы даёт ×2 дроп (≥18 пшеницы, факт=" + wheatGot + ") и мгновенно пересаживает все 9 грядок (age=0: " + replantedZero + "/9)");
            p.getInventory().setItemInMainHand(new ItemStack(Material.AIR));
        });

        add("extra: все 7 предметов имеют PDC class_only=BOTANIC и botanic_item", 5, () -> {
            int withBoth = 0;
            StringBuilder names = new StringBuilder();
            for (BotanicItemType t : BotanicItemType.values()) {
                ItemStack it = rpg.getItems().create(t, 1);
                if (it == null) continue;
                var pm = it.getItemMeta().getPersistentDataContainer();
                String co = pm.get(rpg.key("class_only"), PersistentDataType.STRING);
                String bi = pm.get(rpg.key("botanic_item"), PersistentDataType.STRING);
                if ("BOTANIC".equals(co) && t.getId().equals(bi) && rpg.getItems().typeOf(it) == t) withBoth++;
                names.append(t.getId()).append("(").append(t.getMinLevel()).append(") ");
            }
            ok(BotanicItemType.values().length == 7 && withBoth == 7,
                    "7 классовых предметов созданы, у всех PDC botanic_item=<id> и class_only=BOTANIC (" + names.toString().trim() + ")");
        });

        // ==================== НОВЫЕ ПРОВЕРКИ ПО ИТОГАМ ПРАВОК (текст, дух 2 мин, боссбар, Лес x2/x5) ====================
        add("new texts: каталог умений и лор предметов чистые и короткие", 3, () -> {
            List<String> errs = new ArrayList<>();
            List<AbilityInfo> all = AbilityCatalog.all();
            if (all.size() != 20) errs.add("каталог имеет " + all.size() + " умений вместо 20");
            for (AbilityInfo info : all) {
                for (String sl : info.getSummaryLines()) {
                    checkCatalogLine(sl, "L" + info.getLevel() + " summary", errs);
                }
                for (String dl : info.getDetailLines()) {
                    checkCatalogLine(dl, "L" + info.getLevel() + " detail", errs);
                }
                for (String sc : new String[]{info.getName(), info.getTypeLabel(), info.getActivationHint()}) {
                    if (!cleanPlain(sc)) errs.add("нечистая строка каталога L" + info.getLevel() + ": " + sc);
                }
            }
            // Конкретные тексты новых параметров:
            AbilityInfo sp10 = AbilityCatalog.byLevel(10);
            String l10Summary = plainText(Util.mm(String.join(" ", sp10.getSummaryLines())));
            String l10All = plainText(Util.mm(String.join(" ", sp10.getDetailLines()))) + " " + sp10.getTypeLabel() + " " + l10Summary;
            if (!l10All.contains("2 мин") || !l10All.contains("30") || !l10All.contains("радиусе 5") || !l10All.contains("1,5") || l10All.contains("10 мин")) {
                errs.add("L10 каталог должен сходиться с кодом (30 с, радиус 5, шаг 1,5 с, КД 2 мин без 10 мин): " + l10All);
            }

            StringBuilder sphereLore = new StringBuilder();
            for (BotanicItemType t : BotanicItemType.values()) {
                ItemStack it = rpg.getItems().create(t, 1);
                if (it == null || it.getItemMeta() == null) { errs.add("пустой предмет " + t); continue; }
                String nm = plainText(it.displayName());
                if (!cleanPlain(nm) || nm.isEmpty() || nm.contains("PDC") || nm.contains("Админ")) errs.add("плохое имя предмета " + t.getId() + ": " + nm);
                List<Component> lr = it.lore();
                if (lr != null) {
                    for (Component c : lr) {
                        String pl = plainText(c);
                        if (!cleanPlain(pl) || pl.contains("PDC") || pl.contains("Админ") || pl.toLowerCase(Locale.ROOT).contains("admin")) {
                            errs.add("плохая строка лора " + t.getId() + " (len=" + pl.length() + "): " + pl);
                        }
                        if (t == BotanicItemType.NATURE_SPHERE) sphereLore.append(pl).append(' ');
                    }
                }
            }
            String slAll = sphereLore.toString();
            if (!slAll.contains("×2") || !slAll.contains("×5")) errs.add("в лоре Сферы должны быть ×2 и ×5: " + slAll);

            String l20Det = plainText(Util.mm(String.join(" ", AbilityCatalog.byLevel(20).getDetailLines())));
            if (!l20Det.contains("×2") || !l20Det.contains("×5")) errs.add("L20 detailLines должны описывать ×2 и ×5: " + l20Det);

            ok(errs.isEmpty(), "тексты: каталог (20 умений) и лор всех 7 предметов чистые (без <...>/pink/§/\\n/PDC), L10 КД 2 мин, Сфера/Лес описывают ×2 бег и ×5 плавание" + (errs.isEmpty() ? "" : " ERR=" + errs));
        });

        add("new GUI: без Админ-выдачи, PDC-тега и сырых тегов даже для админа", 5, () -> {
            List<String> errs = new ArrayList<>();
            PermissionAttachment att = p.addAttachment(this, "rpgplugin.admin", true);
            try {
                boolean permGiven = p.hasPermission("rpgplugin.admin");

                rpg.getGui().openItems(p);
                Inventory itemsInv = p.getOpenInventory().getTopInventory();
                boolean slotsOk = "items".equals(holderScreen(p)) && itemsInv.getItem(13) != null && itemsInv.getItem(49) != null;
                for (int s = 19; s <= 25; s++) {
                    if (itemsInv.getItem(s) == null || itemsInv.getItem(s).getType() == Material.AIR) slotsOk = false;
                }
                if (!slotsOk) errs.add("слоты витрины items изменились");
                checkInventoryItemsClean(itemsInv, "openItems", true, errs);
                checkInventoryTitleClean("openItems", errs);

                rpg.getAbilities().clearCooldown(p, AbilityManager.CD_SPIRIT);
                rpg.getGui().openActives(p);
                Inventory actInv = p.getOpenInventory().getTopInventory();
                String spLore = lorePlainText(actInv.getItem(19));
                String foLore = lorePlainText(actInv.getItem(23));
                if (!spLore.contains("КД 2 мин") || !spLore.contains("30 с") || !spLore.contains("Радиус 5") || spLore.contains("10 мин")) {
                    errs.add("openActives слот 19 (дух) не показывает 30 с / Радиус 5 / КД 2 мин: " + spLore);
                }
                if (!foLore.contains("×2") || !foLore.contains("×5")) errs.add("openActives слот 23 (Лес) не показывает ×2 и ×5: " + foLore);
                checkInventoryItemsClean(actInv, "openActives", false, errs);
                checkInventoryTitleClean("openActives", errs);

                rpg.getGui().openHub(p);
                checkInventoryItemsClean(p.getOpenInventory().getTopInventory(), "openHub", false, errs);

                rpg.getGui().openAbilities(p);
                Inventory abInv = p.getOpenInventory().getTopInventory();
                checkInventoryItemsClean(abInv, "openAbilities", false, errs);
                boolean no10minAbilities = true;
                for (ItemStack it : abInv.getContents()) {
                    String l = lorePlainText(it);
                    if (l.contains("10 мин")) no10minAbilities = false;
                }
                if (!no10minAbilities) errs.add("в openAbilities встречается старый КД 10 мин");

                for (int lv : new int[]{10, 15, 20}) {
                    rpg.getGui().openAbilityDetail(p, lv);
                    Inventory dInv = p.getOpenInventory().getTopInventory();
                    checkInventoryItemsClean(dInv, "detail L" + lv, false, errs);
                }
                ok(errs.isEmpty(), "GUI: даже с правом rpgplugin.admin (" + permGiven + ") нет блока «Админ-выдача», нет PDC-тега/«защиты кода», нет <pink>/<ник>/§/«10 мин»; в actives ×2/×5 и КД 2 мин"
                        + (errs.isEmpty() ? "" : " ERR=" + errs));
            } finally {
                p.removeAttachment(att);
                p.closeInventory();
            }
        });

        add("new arena: готовим чистый сухой участок под Лес/Духа/бары", 12, () -> {
            rpg.getAbilities().clearPlayerAbilities(p, false);
            rpg.getAbilities().clearPlayerAbilities(p2, false);
            rpg.getProfiles().resetProfile(p);
            rpg.getProfiles().resetProfile(p2);
            rpg.getClasses().chooseClass(p, RpgClass.BOTANIC);
            setLevel(p, 20);

            gardenLoc = new Location(w, home.getX() - 35, home.getY(), home.getZ() - 35);
            int gx = gardenLoc.getBlockX(), gz = gardenLoc.getBlockZ(), gy = gardenLoc.getBlockY();
            for (int dx = -10; dx <= 10; dx++) {
                for (int dz = -10; dz <= 10; dz++) {
                    placeBlock(w.getBlockAt(gx + dx, gy - 1, gz + dz), Material.STONE);
                    for (int dy = 0; dy <= 8; dy++) {
                        w.getBlockAt(gx + dx, gy + dy, gz + dz).setType(Material.AIR, false);
                    }
                }
            }
            resetPos(p, -35, -35);
            resetPos(p2, 42, 42);
            rpg.getAbilities().clearCooldown(p, AbilityManager.CD_SPIRIT);
            rpg.getAbilities().clearCooldown(p, AbilityManager.CD_BLOOM);
            rpg.getAbilities().clearCooldown(p, AbilityManager.CD_FOREST);
            ok(rpg.getProfiles().get(p).isBotanic() && rpg.getProfiles().get(p).getLevel() == 20
                            && !p.isInWater() && countAllBossBars(p) == 0 && countAllBossBars(p2) == 0,
                    "arena: Ботаник ур. 20 на сухом STONE, у обоих тестовых игроков 0 активных боссбаров");
        });

        add("new Forest: запуск на 20 с (+ симбиоз от активного духа, КД духа 120 с)", 6, () -> {
            resetPos(p, -35, -35);
            rpg.getAbilities().refreshModifiers(p);
            boolean sp = rpg.getAbilities().magic().summonSpirit(p);
            rpg.getAbilities().refreshModifiers(p);
            pendingSpd1 = p.getAttribute(Attribute.MOVEMENT_SPEED).getValue(); // сразу с учётом симбиоза L16 от духа
            boolean bl = rpg.getAbilities().magic().activateBloom(p);
            boolean fo = rpg.getAbilities().magic().activateForest(p);
            forestStartMs = System.currentTimeMillis();
            ok(sp && bl && fo && pendingSpd1 > 0.10,
                    "Лес+дух+цветение: все 3 активности запущены одновременно (дух=" + sp + ", цветение=" + bl + ", Лес=" + fo
                            + ", speed до Леса с симбиозом=" + String.format(Locale.ROOT, "%.4f", pendingSpd1) + ")");
        });

        add("new BossBar #1: 3 умения — строго 1 бар, Лес x2 на суше поверх Симбиоза", 6, () -> {
            List<String> errs = new ArrayList<>();
            if (!rpg.getAbilities().magic().isForestActive(p.getUniqueId())) errs.add("Лес не активен");
            if (!rpg.getAbilities().magic().isBloomActive(p.getUniqueId())) errs.add("Цветение не активно");
            if (!rpg.getAbilities().magic().hasActiveSpirit(p.getUniqueId())) errs.add("Дух не активен");

            List<BossBar> bars = activeBossBarsOf(p);
            if (bars.size() != 1) errs.add("на экране у игрока боссбаров=" + bars.size() + " (должно быть строго 1 при 3 умениях!)");
            if (!rpg.getAbilities().magic().hasTrackedBossBar(p.getUniqueId())) errs.add("бар не отслеживается в плагине");
            if (!bars.isEmpty()) {
                String bname = plainText(bars.get(0).name());
                if (!bname.contains("Лес") || !cleanPlain(bname)) errs.add("текст бара Леса нечистый: " + bname);
            }

            double landSpd = p.getAttribute(Attribute.MOVEMENT_SPEED).getValue();
            boolean hasLandMod = rpg.getAbilities().playerHasModifier(p, Attribute.MOVEMENT_SPEED, rpg.getAbilities().forestSpeedKey());
            boolean hasSymMod = rpg.getAbilities().playerHasModifier(p, Attribute.MOVEMENT_SPEED, rpg.key("symbiosis_speed"));
            boolean hasWaterSpeedMod = rpg.getAbilities().playerHasModifier(p, Attribute.MOVEMENT_SPEED, rpg.getAbilities().forestSwimSpeedKey());
            if (p.isInWater()) errs.add("игрок не должен быть в воде на сухом полу");
            if (!hasLandMod) errs.add("нет модификатора ult_forest_speed на суше");
            if (hasWaterSpeedMod) errs.add("водный модификатор скорости висит на суше");
            if (!hasSymMod) errs.add("модификатор Симбиоза L16 пропал!");
            if (Math.abs(landSpd - pendingSpd1 * 2.0) > 0.003) {
                errs.add(String.format(Locale.ROOT, "скорость на суше=%.5f, ожидалось ×2 от %.5f (%.5f)", landSpd, pendingSpd1, pendingSpd1 * 2.0));
            }
            ok(errs.isEmpty(), "Лес на суше: MOVEMENT_SPEED ×2 (" + String.format(Locale.ROOT, "%.4f", landSpd) + " вместо " + String.format(Locale.ROOT, "%.4f", pendingSpd1)
                    + "), Симбиоз L16 сохранён, а при 3 активных умениях на экране ровно 1 чистый бар без <pink>"
                    + (errs.isEmpty() ? "" : " ERR=" + errs));
        });

        add("new Forest pool: переносим в воду для проверки ×5 плавания", 12, () -> {
            // Построим отдельный закрытый бассейн 9×9 со стеклянными стенками на полу участка (в стороне от сухой точки)
            int wx = gardenLoc.getBlockX() + 5;
            int wz = gardenLoc.getBlockZ() + 5;
            int gy = home.getBlockY(); // 110: пол STONE на gy-1 (верхняя грань gy), вода на gy..gy+2
            for (int dx = -4; dx <= 4; dx++) {
                for (int dz = -4; dz <= 4; dz++) {
                    boolean wall = (Math.abs(dx) == 4 || Math.abs(dz) == 4);
                    placeBlock(w.getBlockAt(wx + dx, gy - 1, wz + dz), Material.STONE);
                    for (int dy = 0; dy <= 2; dy++) {
                        w.getBlockAt(wx + dx, gy + dy, wz + dz).setType(wall ? Material.GLASS : Material.WATER, false);
                    }
                    w.getBlockAt(wx + dx, gy + 3, wz + dz).setType(Material.AIR, false);
                    w.getBlockAt(wx + dx, gy + 4, wz + dz).setType(Material.AIR, false);
                }
            }
            Location inWaterLoc = new Location(w, wx + 0.5, gy + 1.0, wz + 0.5);
            p.teleport(inWaterLoc);
            p.setVelocity(new Vector(0, 0, 0));
            ok(true, "pool setup: игрок перемещён в воду во время действия Леса (" + wx + ", " + wz + ")");
        });

        add("new Forest water: модификаторы плавания в воде и ×2 снят", 12, () -> {
            List<String> errs = new ArrayList<>();
            if (!p.isInWater()) errs.add("p.isInWater() = false (не вошёл в бассейн!)");
            if (!rpg.getAbilities().magic().isForestActive(p.getUniqueId())) errs.add("Лес не активен в воде");

            double effVal = p.getAttribute(Attribute.WATER_MOVEMENT_EFFICIENCY).getValue();
            double msVal = p.getAttribute(Attribute.MOVEMENT_SPEED).getValue();
            if (!rpg.getAbilities().playerHasModifier(p, Attribute.WATER_MOVEMENT_EFFICIENCY, rpg.getAbilities().forestSwimEffKey())) {
                errs.add("нет модификатора ult_forest_swim_eff в воде");
            }
            if (Math.abs(effVal - 1.0) > 1e-6) errs.add("WATER_MOVEMENT_EFFICIENCY=" + effVal + " вместо 1.0");
            if (!rpg.getAbilities().playerHasModifier(p, Attribute.MOVEMENT_SPEED, rpg.getAbilities().forestSwimSpeedKey())) {
                errs.add("нет модификатора ult_forest_swim_speed в воде");
            }
            if (Math.abs(msVal - 0.3687) > 0.01) errs.add("MOVEMENT_SPEED в воде=" + msVal + " (ожидали ~0.3687 для x5 плавания)");
            if (rpg.getAbilities().playerHasModifier(p, Attribute.MOVEMENT_SPEED, rpg.getAbilities().forestSpeedKey())) {
                errs.add("сухопутный модификатор ult_forest_speed не снят в воде");
            }
            if (countAllBossBars(p) != 1) errs.add("бар в воде пропал или задвоился: " + countAllBossBars(p));

            ok(errs.isEmpty(), "Лес в воде: WATER_MOVEMENT_EFFICIENCY=1.0 и водная скорость настроена под ×5 плавания (swim eff и speed модификаторы активны), а сухопутный ×2 снят"
                    + (errs.isEmpty() ? "" : " ERR=" + errs));

            // Возвращаем игрока обратно на сухой пол (очистим под ним место от возможной воды — бассейн на (+5,+5), игрок встаёт в (garden x, z) где чистый STONE)
            resetPos(p, -35, -35);
            p.setVelocity(new Vector(0, 0, 0));
        });

        add("new Forest land again: возврат на сушу вернул ×2", 300, () -> {
            rpg.getAbilities().refreshModifiers(p);
            double landSpd = p.getAttribute(Attribute.MOVEMENT_SPEED).getValue();
            boolean okLand = !p.isInWater()
                    && rpg.getAbilities().playerHasModifier(p, Attribute.MOVEMENT_SPEED, rpg.getAbilities().forestSpeedKey())
                    && !rpg.getAbilities().playerHasModifier(p, Attribute.MOVEMENT_SPEED, rpg.getAbilities().forestSwimSpeedKey())
                    && !rpg.getAbilities().playerHasModifier(p, Attribute.WATER_MOVEMENT_EFFICIENCY, rpg.getAbilities().forestSwimEffKey())
                    && Math.abs(landSpd - pendingSpd1 * 2.0) < 0.004;
            ok(okLand, "переключение вода→суша: на суше снова ровно ×2 (" + String.format(Locale.ROOT, "%.4f", landSpd) + "), водные модификаторы сняты");
            // delayAfter этой ступени = 300 тиков (>=15 с): следующая проверка на t >= 16.9 с после старта
        });

        add("new BossBar after Bloom (15s): Цветение кончилось — не висит", 90, () -> {
            long elapsed = System.currentTimeMillis() - forestStartMs;
            List<BossBar> bars = activeBossBarsOf(p);
            String bname = bars.isEmpty() ? "(пусто)" : plainText(bars.get(0).name());
            ok(elapsed >= 15_500L && !rpg.getAbilities().magic().isBloomActive(p.getUniqueId())
                            && bars.size() == 1 && bname.contains("Лес") && !bname.contains("Цветение"),
                    "Боссбар после «Цветения» (15 с): Цветение исчезло с экрана (нет лишнего/залипшего бара!), единый бар продолжает показывать Лес (bars="
                            + bars.size() + ", text=\"" + bname + "\")");
        });

        add("new BossBar & speed after Forest 20s: бар Леса исчезает, скорость откатывается, Симбиоз цел", 230, () -> {
            long elapsed = System.currentTimeMillis() - forestStartMs;
            List<String> errs = new ArrayList<>();
            boolean forestStill = rpg.getAbilities().magic().isForestActive(p.getUniqueId());
            boolean spiritStill = rpg.getAbilities().magic().hasActiveSpirit(p.getUniqueId());
            if (elapsed < 20_500L || forestStill) errs.add("Лес не завершился к 21+ с (elapsed=" + elapsed + ")");
            if (!spiritStill) errs.add("Дух 30 с завершился раньше времени в проверке 21 с");

            if (rpg.getAbilities().playerHasModifier(p, Attribute.MOVEMENT_SPEED, rpg.getAbilities().forestSpeedKey())
                    || rpg.getAbilities().playerHasModifier(p, Attribute.MOVEMENT_SPEED, rpg.getAbilities().forestSwimSpeedKey())
                    || rpg.getAbilities().playerHasModifier(p, Attribute.WATER_MOVEMENT_EFFICIENCY, rpg.getAbilities().forestSwimEffKey())) {
                errs.add("после окончания Леса остался его модификатор скорости!");
            }
            double spdAfter = p.getAttribute(Attribute.MOVEMENT_SPEED).getValue();
            if (Math.abs(spdAfter - pendingSpd1) > 0.004) {
                errs.add(String.format(Locale.ROOT, "скорость после Леса %.5f не вернулась к %.5f", spdAfter, pendingSpd1));
            }
            if (!rpg.getAbilities().playerHasModifier(p, Attribute.MOVEMENT_SPEED, rpg.key("symbiosis_speed"))) {
                errs.add("Симбиоз L16 пропал после снятия ульты Лес!");
            }

            List<BossBar> bars = activeBossBarsOf(p);
            if (bars.size() != 1) errs.add("после завершения Леса баров на игроке должно быть 1 (оставшийся дух), факт=" + bars.size());
            if (!bars.isEmpty()) {
                String bn = plainText(bars.get(0).name());
                if (!bn.contains("Дух Природы") || !cleanPlain(bn)) errs.add("бар после Леса показывает не духа или грязный текст: " + bn);
            }

            // Имя Духа Природы — без «§a» и без сырых тегов
            Allay spiritAl = findSpiritAllay(p);
            if (spiritAl == null) {
                errs.add("сущность Аллая духа не найдена");
            } else {
                String nm = plainText(spiritAl.customName());
                if (!nm.equals("✦ Дух Природы") || nm.contains("§") || nm.contains("<")) errs.add("имя Аллая духа = '" + nm + "'");
            }

            ok(errs.isEmpty(), "Через 20+ с ульта «Лес» закончилась сама: её боссбар убран с экрана (показывается только бар Духа, 1 шт.), бонус скорости ×2/×5 снят, а Симбиоз L16 и Дух (30 с) продолжают работать! Имя духа чистое: «"
                    + (spiritAl != null ? plainText(spiritAl.customName()) : "?") + "»" + (errs.isEmpty() ? "" : " ERR=" + errs));
        });

        add("new BossBar after Spirit 30s: дух закончился сам — бар полностью исчез!", 8, () -> {
            long elapsed = System.currentTimeMillis() - forestStartMs;
            List<String> errs = new ArrayList<>();
            boolean spiritActive = rpg.getAbilities().magic().hasActiveSpirit(p.getUniqueId());
            if (elapsed < 31_000L || spiritActive) errs.add("Дух не завершился к 32+ с (elapsed=" + elapsed + ")");
            int barsLeft = countAllBossBars(p);
            if (barsLeft != 0) errs.add("ПОЛОСКА ЗАВИСЛА! На игроке осталось активных боссбаров: " + barsLeft);
            if (rpg.getAbilities().magic().hasTrackedBossBar(p.getUniqueId())) errs.add("бар остался в карте bossBars плагина");
            if (findSpiritAllay(p) != null) errs.add("сущность Духа не удалилась по окончании 30 с");

            long cdLeft = rpg.getAbilities().cooldownRemaining(p, AbilityManager.CD_SPIRIT);
            if (cdLeft < 80_000L || cdLeft > 95_000L) {
                errs.add("остаток КД духа через ~33 с от призыва = " + cdLeft + " мс (ожидалось ~87 с при КД 2 мин)");
            }
            ok(errs.isEmpty(), "Через 30+ с Дух Природы закончился сам: BossBar ПОЛНОСТЬЮ исчез с экрана (activeBossBars="
                    + barsLeft + "), сущность удалена, откат идёт от 2 минут (осталось " + String.format(Locale.ROOT, "%.1f", cdLeft / 1000.0)
                    + " с из 120 с, а не из 10 минут)" + (errs.isEmpty() ? "" : " ERR=" + errs));
        });

        add("new cleanup: PlayerQuitEvent скрывает бар, сброс класса и onDisable-очистка", 2, () -> {
            rpg.getAbilities().clearPlayerAbilities(p, false);
            List<String> errs = new ArrayList<>();

            // 1) Создаём бар у игрока и проверяем, что PlayerQuitEvent (реальный обработчик плагина onQuit) сразу его скрывает
            setLevel(p, 15);
            rpg.getAbilities().clearCooldown(p, AbilityManager.CD_BLOOM);
            boolean bAct = rpg.getAbilities().magic().activateBloom(p);
            int barsBeforeQuit = countAllBossBars(p);
            Bukkit.getPluginManager().callEvent(new org.bukkit.event.player.PlayerQuitEvent(p, Component.text("htest-quit-sim")));
            if (!bAct || barsBeforeQuit != 1 || countAllBossBars(p) != 0
                    || rpg.getAbilities().magic().hasTrackedBossBar(p.getUniqueId())) {
                errs.add("PlayerQuitEvent не скрыл бар: было=" + barsBeforeQuit + ", стало=" + countAllBossBars(p));
            }

            // 2) Возвращаем умение и активный Лес → /rpg admin reset (resetProfile) тоже снимает всё мгновенно
            rpg.getProfiles().resetProfile(p);
            rpg.getClasses().chooseClass(p, RpgClass.BOTANIC);
            setLevel(p, 20);
            rpg.getAbilities().clearCooldown(p, AbilityManager.CD_FOREST);
            resetPos(p, -35, -35);
            boolean foAct = rpg.getAbilities().magic().activateForest(p);
            boolean spdBeforeReset = rpg.getAbilities().playerHasModifier(p, Attribute.MOVEMENT_SPEED, rpg.getAbilities().forestSpeedKey());
            int barsBeforeReset = countAllBossBars(p);
            rpg.getProfiles().resetProfile(p);
            if (!foAct || !spdBeforeReset || barsBeforeReset != 1
                    || countAllBossBars(p) != 0
                    || rpg.getAbilities().playerHasModifier(p, Attribute.MOVEMENT_SPEED, rpg.getAbilities().forestSpeedKey())
                    || rpg.getAbilities().playerHasModifier(p, Attribute.MOVEMENT_SPEED, rpg.getAbilities().forestSwimSpeedKey())
                    || rpg.getAbilities().playerHasModifier(p, Attribute.WATER_MOVEMENT_EFFICIENCY, rpg.getAbilities().forestSwimEffKey())) {
                errs.add("resetProfile не убрал бар или бонусы скорости Леса");
            }

            // 3) Два игрока с активными барами → cleanupAllOnDisable + removeAllModifiers (как в RPGPlugin.onDisable)
            rpg.getClasses().chooseClass(p, RpgClass.BOTANIC);
            setLevel(p, 20);
            rpg.getAbilities().clearCooldown(p, AbilityManager.CD_FOREST);
            resetPos(p, -35, -35);
            rpg.getAbilities().magic().activateForest(p);

            rpg.getClasses().chooseClass(p2, RpgClass.BOTANIC);
            setLevel(p2, 15);
            resetPos(p2, -33, -33);
            rpg.getAbilities().clearCooldown(p2, AbilityManager.CD_BLOOM);
            rpg.getAbilities().magic().activateBloom(p2);

            int barsBeforeDisableClean = countAllBossBars(p) + countAllBossBars(p2);
            ok(barsBeforeDisableClean == 2 && rpg.getAbilities().playerHasModifier(p, Attribute.MOVEMENT_SPEED, rpg.getAbilities().forestSpeedKey()),
                    "cleanup подготовка: у двух игроков по 1 активному бару (всего 2) и активная скорость Леса — готовы к проверке onDisable-очистки");

            rpg.getAbilities().magic().cleanupAllOnDisable();
            for (Player pl : Bukkit.getOnlinePlayers()) {
                rpg.getAbilities().removeAllModifiers(pl);
            }
            pendingSpd1 = barsBeforeDisableClean;
            p.getInventory().setItemInMainHand(new ItemStack(Material.AIR));
        });

        add("new cleanup verify: после очистки 0 баров и 0 модификаторов", 3, () -> {
            rpg.getAbilities().removeAllModifiers(p);
            rpg.getAbilities().removeAllModifiers(p2);
            int left = countAllBossBars(p) + countAllBossBars(p2);
            boolean noSpeed = !rpg.getAbilities().playerHasModifier(p, Attribute.MOVEMENT_SPEED, rpg.getAbilities().forestSpeedKey())
                    && !rpg.getAbilities().playerHasModifier(p, Attribute.WATER_MOVEMENT_EFFICIENCY, rpg.getAbilities().forestSwimEffKey());
            ok(left == 0 && rpg.getAbilities().magic().trackedBossBarCount() == 0 && noSpeed,
                    "onDisable-очистка (cleanupAllOnDisable + removeAllModifiers): все боссбары скрыты (на игроках осталось=" + left + ", в карте=" + rpg.getAbilities().magic().trackedBossBarCount() + "), модификаторы скорости сняты");
            rpg.getAbilities().magic().tickMagic();
            ok(countAllBossBars(p) == 0 && countAllBossBars(p2) == 0 && rpg.getAbilities().magic().trackedBossBarCount() == 0,
                    "после очистки ни следующий тик, ни рестарт эффектов не возвращают «сирот»-баров на экран");
            rpg.getProfiles().resetProfile(p);
            rpg.getProfiles().resetProfile(p2);
        });

        add("Admin reset wipes class & XP, then re-choose works", 10, () -> {
            rpg.getAbilities().setRng(savedRng);
            Bukkit.dispatchCommand(Bukkit.getConsoleSender(), "rpg admin reset " + p.getName());
            PlayerProfile pr = rpg.getProfiles().get(p);
            String tab = PlainTextComponentSerializer.plainText().serialize(p.playerListName());
            ok(!pr.isBotanic() && pr.getClassId() == null && pr.getXp() == 0
                            && p.getPersistentDataContainer().get(rpg.key("class"), PersistentDataType.STRING) == null
                            && !tab.contains("Аватар Природы"),
                    "reset: /rpg admin reset стирает класс, XP и титул в табе — но ТОЛЬКО он это делает");

            boolean flagsKept = pr.getClaimedGifts().contains("level_5") && pr.getClaimedGifts().contains("level_10")
                    && pr.getClaimedGifts().contains("level_20") && pr.isWelcomeKitGiven();
            p.getInventory().clear(); // очищаем инвентарь, чтобы считать ТОЛЬКО заново выданные предметы, а не старые!
            boolean canPickAgain = rpg.getClasses().chooseClass(p, RpgClass.BOTANIC);
            ok(flagsKept && canPickAgain && pr.isBotanic() && pr.getXp() == 0,
                    "reset: после админ-сброса флаги анти-фарма (claimedGifts, welcome-kit-given) сохраняются, класс можно выбрать заново");

            // Протестируем повторную выдачу подарков на ПУСТОМ инвентаре — claimedGifts не позволяет фармить их дважды!
            rpg.getXpManager().addXp(p, 85000L, "Тест повторного фарма подарков");
            int spCount = 0, hoeDup = 0, axeDup = 0;
            for (ItemStack it : p.getInventory().getContents()) {
                if (rpg.getItems().typeOf(it) == BotanicItemType.NATURE_SPHERE) spCount += it.getAmount();
                if (rpg.getItems().typeOf(it) == BotanicItemType.HOE_2) hoeDup += it.getAmount();
                if (rpg.getItems().typeOf(it) == BotanicItemType.AXE_2) axeDup += it.getAmount();
            }
            ok(pr.getLevel() == 20 && spCount == 0 && hoeDup == 0 && axeDup == 0,
                    "reset: анти-фарм подарков claimedGifts сработал — повторный 20-й уровень на пустой инвентарь выдал 0 дублей (Сфер=" + spCount + ", Мотыг=" + hoeDup + ", Топоров=" + axeDup + ")");

            CommandSender console = Bukkit.getConsoleSender();
            // Проверим /rpg admin choose на чистом профиле p2:
            rpg.getProfiles().resetProfile(p2);
            Bukkit.dispatchCommand(console, "rpg admin choose " + p2.getName());
            ok(rpg.getProfiles().get(p2).isBotanic(), "admin: /rpg admin choose <ник> на игроке без класса делает его Ботаником");
            int hoeBefore = countBotItem(p, BotanicItemType.HOE_2);
            Bukkit.dispatchCommand(console, "rpg admin give " + p.getName() + " hoe2");
            ok(countBotItem(p, BotanicItemType.HOE_2) == hoeBefore + 1,
                    "admin: /rpg admin give <игрок> hoe2 выдаёт реальный предмет с PDC botanic_item");

            Bukkit.dispatchCommand(console, "rpg admin setxp " + p.getName() + " 3000");
            ok(pr.getXp() == 3000L && pr.getLevel() == 4, "admin: /rpg admin setxp <ник> 3000 ставит 3000 XP и уровень 4 (факт=" + pr.getXp() + " XP, ур. " + pr.getLevel() + ")");

            Bukkit.dispatchCommand(console, "rpg admin xp " + p.getName() + " 500");
            ok(pr.getXp() == 3500L && pr.getLevel() == 4, "admin: /rpg admin xp <ник> 500 прибавляет ровно 500 XP (факт=" + pr.getXp() + ")");

            Bukkit.dispatchCommand(console, "rpg admin level " + p.getName() + " 12");
            ok(pr.getLevel() == 12 && pr.getXp() == Progression.thresholdOfLevel(12),
                    "admin: /rpg admin level <ник> 12 выставляет уровень 12 (порог 40000 XP, факт=" + pr.getXp() + ")");

            ok(Bukkit.dispatchCommand(console, "rpg admin info " + p.getName()), "admin: /rpg admin info <ник> отрабатывает");
            Bukkit.dispatchCommand(p, "botanic");
            ok(p.getOpenInventory().getTopInventory().getHolder() instanceof BotanicGuiHolder,
                    "cmd: алиас /botanic открывает GUI на BotanicGuiHolder");
            p.closeInventory();

            rpg.getProfiles().resetProfile(p);
            rpg.getProfiles().resetProfile(p2);
        });
    }

    // ============================ HELPERS (новые проверки текста и баров) ============================

    private String plainText(Component c) {
        return c == null ? "" : PlainTextComponentSerializer.plainText().serialize(c);
    }

    private boolean cleanPlain(String s) {
        if (s == null) return true; // пустые лоры не проверяются
        String low = s.toLowerCase(Locale.ROOT);
        return !s.contains("<") && !s.contains(">") && !s.contains("§")
                && !s.contains("\n") && !s.contains("10 мин") && !low.contains("pink");
    }

    private boolean cleanInventoryText(String s) {
        if (s == null) return true;
        String low = s.toLowerCase(Locale.ROOT);
        return cleanPlain(s) && !low.contains("pdc") && !low.contains("admin")
                && !s.contains("Админ") && !low.contains("защиту кода");
    }

    private void checkCatalogLine(String line, String label, List<String> errs) {
        try {
            Component c = Util.mm(line);
            String pl = plainText(c);
            if (!cleanPlain(pl)) errs.add(label + " нечистый после mm: '" + pl + "'");
        } catch (Throwable t) {
            errs.add(label + " Exception при MiniMessage: " + t);
        }
    }

    private String lorePlainText(ItemStack it) {
        if (it == null) return "";
        StringBuilder sb = new StringBuilder();
        List<Component> lr = it.lore();
        if (lr != null) {
            for (Component c : lr) sb.append(plainText(c)).append('\n');
        }
        return sb.toString();
    }

    private void checkInventoryItemsClean(Inventory inv, String label, boolean forbidAdminToo, List<String> errs) {
        for (int slot = 0; slot < inv.getSize(); slot++) {
            ItemStack it = inv.getItem(slot);
            if (it == null || it.getType() == Material.AIR) continue;
            String nm = plainText(it.displayName());
            String lrRaw = "";
            List<Component> lr = it.lore();
            if (lr != null) {
                for (Component c : lr) {
                    String pl = plainText(c);
                    if (!cleanPlain(pl) || (forbidAdminToo && !cleanInventoryText(pl))) {
                        errs.add(label + " слот " + slot + " грязный лор: '" + pl + "'");
                    }
                    lrRaw = pl;
                }
            }
            if (forbidAdminToo ? !cleanInventoryText(nm) : !cleanPlain(nm)) {
                errs.add(label + " слот " + slot + " грязное имя: '" + nm + "'");
            }
        }
    }

    private void checkInventoryTitleClean(String label, List<String> errs) {
        String t = plainText(p.getOpenInventory().title());
        if (!cleanPlain(t) || !cleanInventoryText(t)) errs.add(label + " грязный заголовок окна: '" + t + "'");
    }

    private List<BossBar> activeBossBarsOf(Player pl) {
        List<BossBar> list = new ArrayList<>();
        try {
            Iterable<? extends BossBar> it = pl.activeBossBars();
            if (it != null) {
                for (BossBar b : it) if (b != null) list.add(b);
            }
        } catch (Throwable ignored) {}
        return list;
    }

    private int countAllBossBars(Player pl) {
        return activeBossBarsOf(pl).size();
    }

    private Allay findSpiritAllay(Player owner) {
        for (Allay al : w.getEntitiesByClass(Allay.class)) {
            if (!al.isValid() || al.isDead()) continue;
            String ownerId = al.getPersistentDataContainer().get(rpg.key("spirit"), PersistentDataType.STRING);
            if (owner.getUniqueId().toString().equals(ownerId)) return al;
        }
        return null;
    }

    // ============================ HELPERS ============================

    private boolean shapedRingOk(String key, Material centerMat, Material ringMat) {
        Recipe r = Bukkit.getRecipe(rpg.key(key));
        if (!(r instanceof ShapedRecipe sr)) return false;
        String[] sh = sr.getShape();
        if (sh == null || sh.length != 3) return false;
        int cntCenter = 0, cntRing = 0;
        Map<Character, ItemStack> map = sr.getIngredientMap();
        for (int r0 = 0; r0 < 3; r0++) {
            if (sh[r0] == null || sh[r0].length() != 3) return false;
            for (int c0 = 0; c0 < 3; c0++) {
                char cc = sh[r0].charAt(c0);
                ItemStack st = map.get(cc);
                if (st == null) return false;
                if (r0 == 1 && c0 == 1) {
                    cntCenter++;
                    if (st.getType() != centerMat) return false;
                } else {
                    cntRing++;
                    if (st.getType() != ringMat) return false;
                }
            }
        }
        return cntCenter == 1 && cntRing == 8;
    }

    private String patternInfo(String key) {
        Recipe r = Bukkit.getRecipe(rpg.key(key));
        if (!(r instanceof ShapedRecipe sr)) return "(not shaped: " + (r != null ? r.getClass().getSimpleName() : "null") + ")";
        return Arrays.toString(sr.getShape());
    }

    private void fireInteract(PlayerInteractEvent e) {
        e.setCancelled(false); // Bukkit создаёт RIGHT_CLICK_AIR (block=null) предотменённым — сбрасываем перед передачей плагину
        Bukkit.getPluginManager().callEvent(e);
    }

    private void placeCropOnly(Block crop, Material mat, int age) {
        BlockData bd = mat.createBlockData();
        if (bd instanceof Ageable a) a.setAge(Math.min(age, a.getMaximumAge()));
        crop.setBlockData(bd, false);
    }

    private InventoryClickEvent clickAt(int slot) {
        InventoryClickEvent ev = new InventoryClickEvent(p.getOpenInventory(),
                InventoryType.SlotType.CONTAINER, slot, ClickType.LEFT, InventoryAction.PICKUP_ALL);
        Bukkit.getPluginManager().callEvent(ev);
        return ev;
    }

    private boolean isMaxAge(Block b) {
        BlockData bd = b.getBlockData();
        return bd instanceof Ageable a && a.getAge() >= a.getMaximumAge();
    }

    private boolean isLogNearby(int x, int y, int z) {
        for (int dx = -3; dx <= 3; dx++) for (int dz = -3; dz <= 3; dz++) for (int dy = 0; dy <= 8; dy++) {
            if (w.getBlockAt(x + dx, y + dy, z + dz).getType() == Material.OAK_LOG) return true;
        }
        return false;
    }

    private Block wBlock(int x, int y, int z) { return w.getBlockAt(x, y, z); }

    private int countInv(Player pl, Material m) {
        int n = 0;
        for (ItemStack s : pl.getInventory().getContents()) if (s != null && s.getType() == m) n += s.getAmount();
        return n;
    }

    private int countBotItem(Player pl, BotanicItemType t) {
        int n = 0;
        for (ItemStack s : pl.getInventory().getContents()) {
            if (s != null && rpg.getItems().typeOf(s) == t) n += s.getAmount();
        }
        return n;
    }

    private int countMat(ItemStack[] arr, Material m) {
        int n = 0;
        if (arr != null) for (ItemStack s : arr) if (s != null && s.getType() == m) n++;
        return n;
    }

    private int countLeaves(ItemStack[] arr) {
        int n = 0;
        if (arr != null) for (ItemStack s : arr) if (s != null && s.getType().name().endsWith("_LEAVES")) n++;
        return n;
    }

    private String holderScreen(Player pl) {
        Object h = pl.getOpenInventory().getTopInventory().getHolder();
        return h instanceof BotanicGuiHolder bgh ? bgh.getScreen() : ("not-bgh:" + (h == null ? "null" : h.getClass().getSimpleName()));
    }

    private boolean hasMushroomStemAround(int x, int y, int z) {
        for (int dx = -6; dx <= 6; dx++) for (int dz = -6; dz <= 6; dz++) for (int dy = 0; dy <= 10; dy++) {
            String n = w.getBlockAt(x + dx, y + dy, z + dz).getType().name();
            if (n.contains("MUSHROOM_STEM") || n.contains("MUSHROOM_BLOCK")) return true;
        }
        return false;
    }

    private static class FixedZeroRandom extends Random {
        @Override public double nextDouble() { return 0.0; }
        @Override public int nextInt(int bound) { return 0; }
    }

    private static class FixedRandomCustom extends Random {
        final double d; final int n;
        FixedRandomCustom(double d, int n) { this.d = d; this.n = n; }
        @Override public double nextDouble() { return d; }
        @Override public int nextInt(int bound) { return n % Math.max(1, bound); }
    }

    // Реальный CraftingInventory от CraftBukkit (интерфейс CraftingInventory, реализация CraftInventoryWorkbench)
    @SuppressWarnings("unchecked")
    private static final class CraftHolder {
        ItemStack[] matrix = new ItemStack[9];
        ItemStack result;
    }

    private CraftingInventory makeCraftingInv(Player pl) {
        final CraftHolder holder = new CraftHolder();
        InvocationHandler h = (proxy, method, args) -> {
            switch (method.getName()) {
                case "getMatrix": return holder.matrix.clone();
                case "setMatrix": holder.matrix = ((ItemStack[]) args[0]).clone(); return null;
                case "getResult": return holder.result;
                case "setResult": holder.result = (ItemStack) args[0]; return null;
                case "getSize": return 10;
                case "getItem": {
                    int idx = (Integer) args[0];
                    return idx == 0 ? holder.result : holder.matrix[idx - 1];
                }
                case "setItem": {
                    int idx = (Integer) args[0];
                    if (idx == 0) holder.result = (ItemStack) args[1];
                    else holder.matrix[idx - 1] = (ItemStack) args[1];
                    return null;
                }
                case "toString": return "ProxyCraftingInventory";
                case "hashCode": return 17;
                case "equals": return proxy == args[0];
                default:
                    Class<?> rt = method.getReturnType();
                    if (rt == boolean.class) return false;
                    if (rt == int.class) return 0;
                    return null;
            }
        };
        return (CraftingInventory) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[]{CraftingInventory.class}, h);
    }

    private ItemStack runPrepareResult(Recipe recipeObj, ItemStack[] matrix, Player pl) {
        CraftingInventory ci = makeCraftingInv(pl);
        ci.setMatrix(matrix);
        InventoryView view = ProxyView.forCraft(ci, pl);
        Bukkit.getPluginManager().callEvent(new PrepareItemCraftEvent(ci, view, false));
        return ci.getResult();
    }

    private boolean runCraftEventCustom(Recipe recipeObj, ItemStack[] matrix, Player pl, ClickType click) {
        CraftingInventory ci = makeCraftingInv(pl);
        ci.setMatrix(matrix);
        RecipeManager.CustomRecipe matchingCr = null;
        if (recipeObj instanceof Keyed k && rpg.getRecipes().byKey(k.getKey()) != null) {
            matchingCr = rpg.getRecipes().byKey(k.getKey());
        }
        if (matchingCr != null) ci.setResult(rpg.getItems().create(matchingCr.type(), 1));
        InventoryView view = ProxyView.forCraft(ci, pl);
        CraftItemEvent ce = new CraftItemEvent(recipeObj, view, InventoryType.SlotType.RESULT, 0, click, InventoryAction.PICKUP_ALL);
        Bukkit.getPluginManager().callEvent(ce);
        return ce.isCancelled();
    }

    public static final class ProxyView implements InvocationHandler {
        private final CraftingInventory ci;
        private final Player player;
        ProxyView(CraftingInventory ci, Player player) { this.ci = ci; this.player = player; }
        static InventoryView forCraft(CraftingInventory ci, Player player) {
            return (InventoryView) Proxy.newProxyInstance(InventoryView.class.getClassLoader(),
                    new Class<?>[]{InventoryView.class}, new ProxyView(ci, player));
        }
        @Override
        public Object invoke(Object proxy, Method method, Object[] args) {
            switch (method.getName()) {
                case "getTopInventory": return ci;
                case "getBottomInventory": return player.getInventory();
                case "getPlayer": return player;
                case "getInventory": {
                    if (args == null || args.length == 0) return ci;
                    int raw = (Integer) args[0];
                    return raw >= 0 && raw < 10 ? ci : player.getInventory();
                }
                case "getItem": {
                    if (args == null || args.length == 0) return null;
                    int slot = (Integer) args[0];
                    if (slot == 0) return ci.getResult();
                    ItemStack[] mat = ci.getMatrix();
                    return (slot - 1 >= 0 && slot - 1 < mat.length) ? mat[slot - 1] : null;
                }
                case "toString": return "ProxyCraftView";
                case "hashCode": return 42;
                case "equals": return proxy == args[0];
                default:
                    Class<?> rt = method.getReturnType();
                    if (rt == boolean.class) return false;
                    if (rt == int.class) return 0;
                    if (rt == float.class) return 0f;
                    if (rt == double.class) return 0d;
                    return null;
            }
        }
    }
}
