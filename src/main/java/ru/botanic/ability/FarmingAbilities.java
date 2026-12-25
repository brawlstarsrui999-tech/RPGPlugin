package ru.botanic.ability;

import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.Tag;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.Ageable;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.Levelled;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Bee;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockFadeEvent;
import org.bukkit.event.block.BlockFromToEvent;
import org.bukkit.event.block.BlockGrowEvent;
import org.bukkit.event.block.BlockPhysicsEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityTargetLivingEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerItemConsumeEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import ru.botanic.RPGPlugin;
import ru.botanic.Util;
import ru.botanic.items.BotanicItemType;
import ru.botanic.profile.PlayerProfile;
import ru.botanic.xp.XPManager;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.logging.Level;

public class FarmingAbilities implements Listener {
    /** Культуры, при сборе которых в зрелом виде начисляется +10 XP и работают фермерские бонусы. */
    public static final Set<Material> HARVEST_CROPS = EnumSet.of(
            Material.WHEAT, Material.CARROTS, Material.POTATOES, Material.BEETROOTS, Material.NETHER_WART
    );

    /** Все посевы, на которые распространяются ауры роста L1 / L5 / L15 / L20. */
    public static final Set<Material> GROWTH_CROPS = EnumSet.of(
            Material.WHEAT, Material.CARROTS, Material.POTATOES, Material.BEETROOTS,
            Material.NETHER_WART, Material.COCOA, Material.SWEET_BERRY_BUSH,
            Material.MELON_STEM, Material.PUMPKIN_STEM
    );

    private static final Map<Material, Material> SEED_TO_CROP = Map.of(
            Material.WHEAT_SEEDS, Material.WHEAT,
            Material.CARROT, Material.CARROTS,
            Material.POTATO, Material.POTATOES,
            Material.BEETROOT_SEEDS, Material.BEETROOTS
    );

    private static final Set<Material> ANY_SEED_ITEMS = EnumSet.of(
            Material.WHEAT_SEEDS, Material.CARROT, Material.POTATO, Material.BEETROOT_SEEDS, Material.NETHER_WART
    );

    private final RPGPlugin plugin;
    private final AbilityManager ab;

    private final Map<String, UUID> plantedBy = new HashMap<>();
    private final Set<String> hydroponic = new HashSet<>();
    private final Map<String, Double> growthCredits = new HashMap<>();
    private final Map<UUID, Double> dropCredits = new HashMap<>();
    private final Map<String, Long> lastHarvestHandled = new HashMap<>();
    private final Map<String, Long> rootHighlights = new HashMap<>();

    private long lastSlowCleanup = 0L;

    public FarmingAbilities(RPGPlugin plugin, AbilityManager ab) {
        this.plugin = plugin;
        this.ab = ab;
    }

    public boolean isCropMaterial(Material m) { return HARVEST_CROPS.contains(m); }
    public boolean isMatureCropBlock(Block b) {
        if (b == null || !HARVEST_CROPS.contains(b.getType())) return false;
        return plugin.getXpManager().isMatureCrop(b, b.getBlockData());
    }

    public int countTrackedCrops() { return plantedBy.size(); }
    public int countHydroponicCrops() { return hydroponic.size(); }

    public void trackPlant(Block cropBlock, UUID planterUuid) {
        if (cropBlock == null || planterUuid == null) return;
        plantedBy.put(Util.posKey(cropBlock), planterUuid);
    }

    public UUID getPlanter(Block cropBlock) {
        return cropBlock == null ? null : plantedBy.get(Util.posKey(cropBlock));
    }

    public void markHydroponic(Block cropBlock) {
        if (cropBlock != null) hydroponic.add(Util.posKey(cropBlock));
    }

    public boolean isHydroponic(Block b) {
        return b != null && hydroponic.contains(Util.posKey(b));
    }

    // ==================== ПОСАДКА И ТРЕКИНГ ====================

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBlockPlace(BlockPlaceEvent e) {
        Player p = e.getPlayer();
        if (!ab.hasAbility(p, 1)) return;

        Block cb = null;
        if (GROWTH_CROPS.contains(e.getBlock().getType())) {
            cb = e.getBlock();
        } else if (ANY_SEED_ITEMS.contains(e.getItemInHand().getType())) {
            Block above = e.getBlock().getRelative(0, 1, 0);
            if (GROWTH_CROPS.contains(above.getType())) cb = above;
        }
        if (cb == null || !(cb.getBlockData() instanceof Ageable)) return;

        trackPlant(cb, p.getUniqueId());
        if (cb.getRelative(0, -1, 0).getType() != Material.FARMLAND) {
            hydroponic.add(Util.posKey(cb));
        }
        plugin.getXpManager().tryPlantXpInternal(p, cb, true);
    }

    /** Подстраховка ванильной посадки семян по ПКМ по грядке (проверка реального блока через 1 тик). */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onSeedInteractMonitor(PlayerInteractEvent e) {
        if (e.getHand() != EquipmentSlot.HAND || e.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        Block clicked = e.getClickedBlock();
        if (clicked == null || clicked.getType() != Material.FARMLAND) return;
        ItemStack held = e.getItem();
        if (held == null || !ANY_SEED_ITEMS.contains(held.getType())) return;
        Player p = e.getPlayer();
        if (!ab.hasAbility(p, 1)) return;
        if (e.isCancelled()) return;

        Block above = clicked.getRelative(0, 1, 0);
        Location expectedLoc = above.getLocation();
        UUID planterId = p.getUniqueId();
        Bukkit.getScheduler().runTask(plugin, () -> {
            Player player = Bukkit.getPlayer(planterId);
            if (player == null) return;
            Block check = expectedLoc.getBlock();
            if (GROWTH_CROPS.contains(check.getType()) && check.getBlockData() instanceof Ageable) {
                trackPlant(check, planterId);
                if (check.getRelative(0, -1, 0).getType() != Material.FARMLAND) {
                    hydroponic.add(Util.posKey(check));
                }
                plugin.getXpManager().tryPlantXpInternal(player, check, true);
            }
        });
    }

    /** L18: ПКМ с семенами по камню / любому блоку или по грядке в Нижнем мире / Энде. */
    public boolean tryHydroponicPlant(Player p, Block clicked, BlockFace face, PlayerInteractEvent event) {
        if (!ab.hasAbility(p, 18) || clicked == null) return false;
        ItemStack hand = p.getInventory().getItemInMainHand();
        if (hand == null) return false;
        Material cropMat = SEED_TO_CROP.get(hand.getType());
        if (cropMat == null) return false;

        World envWorld = clicked.getWorld();
        // Гидропоника ставит посев на верхнюю грань любого ТВЁРДОГО блока (кроме грядки),
        // в любом мире — Верхний, Нижний мир (Ад), Край (Энд).
        if (face != null && face != BlockFace.UP) return false;
        if (clicked.getType() == Material.FARMLAND || !clicked.getType().isSolid()) return false;

        Block placeAt = clicked.getRelative(0, 1, 0);
        if (placeAt.getType() != Material.AIR) return false;

        if (event != null) event.setCancelled(true);
        placeAt.setBlockData(cropMat.createBlockData(), false);
        plantedBy.put(Util.posKey(placeAt), p.getUniqueId());
        hydroponic.add(Util.posKey(placeAt));

        if (p.getGameMode() != GameMode.CREATIVE) {
            int amount = hand.getAmount() - 1;
            ItemStack remain = hand.clone();
            remain.setAmount(Math.max(1, amount));
            p.getInventory().setItemInMainHand(amount <= 0 ? new ItemStack(Material.AIR) : remain);
        }

        plugin.getXpManager().tryPlantXpInternal(p, placeAt, true);
        envWorld.spawnParticle(Particle.HAPPY_VILLAGER, placeAt.getLocation().add(0.5, 0.6, 0.5), 8);
        envWorld.playSound(placeAt.getLocation(), Sound.BLOCK_GRASS_PLACE, 1.0f, 1.1f);
        p.swingMainHand();
        return true;
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onPhysics(BlockPhysicsEvent e) {
        if (hydroponic.isEmpty()) return;
        if (hydroponic.contains(Util.posKey(e.getBlock()))) {
            e.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onFade(BlockFadeEvent e) {
        if (e.getBlock().getType() != Material.FARMLAND || hydroponic.isEmpty()) return;
        Block above = e.getBlock().getRelative(0, 1, 0);
        if (hydroponic.contains(Util.posKey(above))) {
            e.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onFromTo(BlockFromToEvent e) {
        if (hydroponic.isEmpty()) return;
        if (hydroponic.contains(Util.posKey(e.getToBlock()))) {
            e.setCancelled(true);
        }
    }

    // ==================== РОСТ И АУРЫ (L1, L5, L15, L20) ====================

    public double getGrowthBonusPercent(Block b) {
        if (b == null || !GROWTH_CROPS.contains(b.getType()) || !(b.getBlockData() instanceof Ageable)) {
            return 0.0;
        }
        double own = 0.0;
        UUID planterId = plantedBy.get(Util.posKey(b));
        if (planterId != null) {
            Player planter = Bukkit.getPlayer(planterId);
            if (planter != null && ab.hasAbility(planter, 1)) {
                own = plugin.getConfig().getDouble("growth.l1-percent", 5.0);
            }
        }

        double aura = 0.0;
        for (Player pl : Bukkit.getOnlinePlayers()) {
            if (!pl.getWorld().equals(b.getWorld()) || !ab.isBotanic(pl)) continue;
            int lvl = plugin.getProfiles().get(pl).getLevel();
            if (lvl < 5) continue;
            int dx = Math.abs(b.getX() - pl.getLocation().getBlockX());
            int dz = Math.abs(b.getZ() - pl.getLocation().getBlockZ());
            int dy = Math.abs(b.getY() - pl.getLocation().getBlockY());
            if (lvl >= 20 && dx <= 7 && dz <= 7 && dy <= 8) {
                aura = Math.max(aura, plugin.getConfig().getDouble("growth.l20-percent", 25.0));
            } else if (dx <= 2 && dz <= 2 && dy <= 4) {
                aura = Math.max(aura, plugin.getConfig().getDouble("growth.l5-percent", 15.0));
            }
        }

        double ult = plugin.getAbilities().magic().bloomBonusPercent(b);
        return own + aura + ult;
    }

    /** Накопитель дробного прогресса роста: ровно B% дополнительных стадий за N событий роста. */
    public void applyGrowthCredit(Block block, double bonusPercent) {
        if (block == null || bonusPercent <= 0.0) return;
        if (!(block.getBlockData() instanceof Ageable a)) return;
        String key = Util.posKey(block);
        if (a.getAge() >= a.getMaximumAge()) {
            growthCredits.remove(key);
            return;
        }
        double c = growthCredits.getOrDefault(key, 0.0) + bonusPercent / 100.0;
        c = Math.round(c * 100000.0) / 100000.0;
        int steps = (int) Math.floor(c + 1e-9);
        if (steps > 0) {
            int newAge = Math.min(a.getMaximumAge(), a.getAge() + steps);
            int delta = newAge - a.getAge();
            a.setAge(newAge);
            block.setBlockData(a, false);
            c = Math.max(0.0, c - steps);
            try {
                block.getWorld().spawnParticle(Particle.HAPPY_VILLAGER,
                        block.getLocation().add(0.5, 0.7, 0.5), Math.min(6, 2 + delta));
            } catch (Throwable ignored) {}
        }
        a = (block.getBlockData() instanceof Ageable cur ? cur : a);
        if (a.getAge() >= a.getMaximumAge()) {
            growthCredits.remove(key);
        } else {
            growthCredits.put(key, c);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onBlockGrow(BlockGrowEvent e) {
        double bonus = getGrowthBonusPercent(e.getBlock());
        if (bonus <= 0.0) return;
        Block b = e.getBlock();
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (b.getBlockData() instanceof Ageable) applyGrowthCredit(b, bonus);
        });
    }

    // ==================== СБОР УРОЖАЯ И БОНУСЫ ====================

    public boolean isMature(Block b, BlockData data) {
        if (b == null || data == null || !HARVEST_CROPS.contains(b.getType())) return false;
        return data instanceof Ageable a && a.getAge() >= a.getMaximumAge();
    }

    /** Чистый расчёт бонусов сбора (не спавнит предметы в мир — только считает список ItemStack). */
    public List<ItemStack> computeHarvestBonuses(Player p, Block b, BlockData preData, Collection<ItemStack> baseDrops) {
        List<ItemStack> bonus = new ArrayList<>();
        if (p == null || preData == null || !ab.hasAbility(p, 1) || !isMature(b, preData)) {
            return bonus;
        }
        Material type = b.getType();

        // L5 «Хранитель Грядки» — 3% шанс двойного дропа
        if (ab.hasAbility(p, 5) && ab.getRng().nextDouble() < 0.03) {
            if (baseDrops != null && !baseDrops.isEmpty()) {
                for (ItemStack s : baseDrops) {
                    if (s != null && s.getAmount() > 0) bonus.add(s.clone());
                }
            }
            if (bonus.isEmpty()) bonus.add(new ItemStack(mainYieldMaterial(type), 1));
        }

        // L7 «Сборщик семян» — 15% семена этой культуры + 5% редкие семена
        if (ab.hasAbility(p, 7)) {
            if (ab.getRng().nextDouble() < 0.15) {
                bonus.add(new ItemStack(seedMaterialFor(type), 1));
            }
            if (ab.getRng().nextDouble() < 0.05) {
                bonus.add(randomRareSeed());
            }
        }

        // L17 «Сборщик даров» — 10% «Дар Природы» (изумруд, золотое яблоко, редкие семена)
        if (ab.hasAbility(p, 17) && ab.getRng().nextDouble() < 0.10) {
            int pick = ab.getRng().nextInt(3);
            switch (pick) {
                case 0 -> bonus.add(new ItemStack(Material.EMERALD, 1));
                case 1 -> bonus.add(new ItemStack(Material.GOLDEN_APPLE, 1));
                default -> bonus.add(randomRareSeed());
            }
        }

        // L20 «Аватар Природы» — +10% к дропу (накопитель: 0.10 за сбор -> +1 урожай каждые 10 сборов)
        if (ab.hasAbility(p, 20)) {
            UUID id = p.getUniqueId();
            double c = dropCredits.getOrDefault(id, 0.0) + plugin.getConfig().getDouble("growth.l20-drop-percent", 10.0) / 100.0;
            c = Math.round(c * 100000.0) / 100000.0;
            int extra = (int) Math.floor(c + 1e-9);
            if (extra > 0) {
                c = Math.max(0.0, c - extra);
                for (int i = 0; i < extra; i++) {
                    bonus.add(new ItemStack(mainYieldMaterial(type), 1));
                }
            }
            dropCredits.put(id, c);
        }
        return bonus;
    }

    /** Прямой вызов логики сбора: начисляет XP (если культура зрелая) и возвращает бонусы (без спавна в мир). */
    public List<ItemStack> processHarvestDirect(Player p, Block b, BlockData preData, Collection<ItemStack> baseDrops) {
        List<ItemStack> bonuses = computeHarvestBonuses(p, b, preData, baseDrops);
        if (isMature(b, preData)) {
            plugin.getXpManager().awardMatureHarvest(p, b, preData);
        }
        return bonuses;
    }

    private Material seedMaterialFor(Material crop) {
        return switch (crop) {
            case WHEAT -> Material.WHEAT_SEEDS;
            case CARROTS -> Material.CARROT;
            case POTATOES -> Material.POTATO;
            case BEETROOTS -> Material.BEETROOT_SEEDS;
            case NETHER_WART -> Material.NETHER_WART;
            default -> Material.WHEAT_SEEDS;
        };
    }

    private Material mainYieldMaterial(Material crop) {
        return switch (crop) {
            case WHEAT -> Material.WHEAT;
            case CARROTS -> Material.CARROT;
            case POTATOES -> Material.POTATO;
            case BEETROOTS -> Material.BEETROOT;
            case NETHER_WART -> Material.NETHER_WART;
            default -> Material.WHEAT;
        };
    }

    private ItemStack randomRareSeed() {
        int i = ab.getRng().nextInt(3);
        Material m = switch (i) {
            case 0 -> Material.MELON_SEEDS;
            case 1 -> Material.PUMPKIN_SEEDS;
            default -> Material.BEETROOT_SEEDS;
        };
        return new ItemStack(m, 1);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onBlockBreak(BlockBreakEvent e) {
        Block b = e.getBlock();
        Player p = e.getPlayer();
        String key = Util.posKey(b);
        plantedBy.remove(key);
        hydroponic.remove(key);
        growthCredits.remove(key);

        if (!ab.isBotanic(p)) return;
        BlockData pre = b.getBlockData().clone();
        if (!isMature(b, pre)) return;

        long now = System.currentTimeMillis();
        Long prev = lastHarvestHandled.get(key);
        if (prev != null && now - prev < 300L) return;
        lastHarvestHandled.put(key, now);

        ItemStack hand = p.getInventory().getItemInMainHand();
        List<ItemStack> base = new ArrayList<>(b.getDrops(hand, p));
        List<ItemStack> bonuses = processHarvestDirect(p, b, pre, base);

        // Мотыга ×2 даёт двойной базовый урожай и при левом клике по зрелому посеву!
        if (plugin.getItems().typeOf(hand) == BotanicItemType.HOE_2 && plugin.getItems().canUse(p, BotanicItemType.HOE_2)) {
            e.setDropItems(false);
            for (ItemStack d : doubleStacks(base)) {
                b.getWorld().dropItemNaturally(b.getLocation().add(0.5, 0.4, 0.5), d);
            }
            b.getWorld().playSound(b.getLocation(), Sound.BLOCK_GRASS_PLACE, 1.0f, 1.2f);
        }
        for (ItemStack bonusItem : bonuses) {
            b.getWorld().dropItemNaturally(b.getLocation().add(0.5, 0.4, 0.5), bonusItem);
        }
        spawnHarvestParticles(p, b);
    }

    private void spawnHarvestParticles(Player p, Block b) {
        try {
            b.getWorld().spawnParticle(Particle.HAPPY_VILLAGER, b.getLocation().add(0.5, 0.6, 0.5), 4);
        } catch (Throwable ignored) {}
    }

    private List<ItemStack> doubleStacks(Collection<ItemStack> base) {
        List<ItemStack> out = new ArrayList<>();
        for (ItemStack s : base) {
            if (s == null || s.getAmount() <= 0) continue;
            int doubled = Math.max(2, s.getAmount() * 2);
            int maxStack = Math.max(1, s.getMaxStackSize());
            int remaining = doubled;
            while (remaining > 0) {
                int put = Math.min(remaining, maxStack);
                ItemStack c = s.clone();
                c.setAmount(put);
                out.add(c);
                remaining -= put;
            }
        }
        return out;
    }

    /** L8: быстрый сбор зрелой культуры с мгновенной пересадкой на корню (ПКМ). */
    public boolean fastHarvestReplant(Player p, Block b) {
        if (!ab.hasAbility(p, 8) || b == null || !isMatureCropBlock(b)) return false;
        BlockData pre = b.getBlockData().clone();
        String key = Util.posKey(b);
        lastHarvestHandled.put(key, System.currentTimeMillis());

        ItemStack hand = p.getInventory().getItemInMainHand();
        List<ItemStack> base = new ArrayList<>(b.getDrops(hand, p));
        List<ItemStack> bonuses = processHarvestDirect(p, b, pre, base);

        // пересаживаем тот же посев с нулевой стадии (без потери блока грядки!)
        BlockData freshBd = b.getBlockData();
        if (freshBd instanceof Ageable fa) {
            fa.setAge(0);
            b.setBlockData(fa, false);
        }
        plantedBy.put(key, p.getUniqueId());

        for (ItemStack s : base) {
            if (s != null && s.getAmount() > 0) plugin.getXpManager().giveOrDrop(p, s.clone());
        }
        for (ItemStack s : bonuses) {
            if (s != null && s.getAmount() > 0) plugin.getXpManager().giveOrDrop(p, s.clone());
        }
        b.getWorld().spawnParticle(Particle.HAPPY_VILLAGER, b.getLocation().add(0.5, 0.5, 0.5), 10);
        b.getWorld().playSound(b.getLocation(), Sound.BLOCK_GRASS_PLACE, 0.9f, 1.3f);
        p.swingMainHand();
        return true;
    }

    /** Мотыга ×2: ПКМ собирает/пересаживает зрелые посевы 3×3 с ×2 урожаем либо пашет 3×3 земли. */
    public int useHoe2(Player p, Block clicked, BlockFace face) {
        if (!plugin.getItems().canUse(p, BotanicItemType.HOE_2) || clicked == null) return 0;
        ItemStack hand = p.getInventory().getItemInMainHand();
        if (plugin.getItems().typeOf(hand) != BotanicItemType.HOE_2) return 0;

        Block anchor = clicked;
        if (!isMatureCropBlock(anchor)) {
            Block above = clicked.getRelative(0, 1, 0);
            if (isMatureCropBlock(above)) anchor = above;
        }

        int affected = 0;
        if (isMatureCropBlock(anchor)) {
            int ax = anchor.getX(), ay = anchor.getY(), az = anchor.getZ();
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    Block cb = clicked.getWorld().getBlockAt(ax + dx, ay, az + dz);
                    BlockData pre = cb.getBlockData().clone();
                    if (!isMature(cb, pre)) continue;
                    lastHarvestHandled.put(Util.posKey(cb), System.currentTimeMillis());
                    List<ItemStack> baseRaw = new ArrayList<>(cb.getDrops(hand, p));
                    List<ItemStack> baseDoubled = doubleStacks(baseRaw);
                    List<ItemStack> bonuses = processHarvestDirect(p, cb, pre, baseRaw);
                    BlockData fresh = cb.getBlockData();
                    if (fresh instanceof Ageable fa) {
                        fa.setAge(0);
                        cb.setBlockData(fa, false);
                    }
                    plantedBy.put(Util.posKey(cb), p.getUniqueId());
                    for (ItemStack s : baseDoubled) plugin.getXpManager().giveOrDrop(p, s);
                    for (ItemStack s : bonuses) plugin.getXpManager().giveOrDrop(p, s);
                    cb.getWorld().spawnParticle(Particle.HAPPY_VILLAGER, cb.getLocation().add(0.5, 0.5, 0.5), 8);
                    affected++;
                }
            }
            clicked.getWorld().playSound(clicked.getLocation(), Sound.BLOCK_GRASS_PLACE, 1.0f, 1.25f);
        } else {
            // Вспашка сразу 3×3 на обычной земле/траве
            int cx = clicked.getX(), cy = clicked.getY(), cz = clicked.getZ();
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    Block t = clicked.getWorld().getBlockAt(cx + dx, cy, cz + dz);
                    if (!isTillable(t.getType())) continue;
                    Block above = t.getRelative(0, 1, 0);
                    Block below = t.getRelative(0, -1, 0);
                    if (!above.getType().isAir() || !below.getType().isSolid()) continue;
                    t.setBlockData(Material.FARMLAND.createBlockData(), true);
                    t.getWorld().spawnParticle(Particle.COMPOSTER, t.getLocation().add(0.5, 0.9, 0.5), 3);
                    affected++;
                }
            }
            if (affected > 0) {
                clicked.getWorld().playSound(clicked.getLocation(), Sound.BLOCK_GRASS_PLACE, 1.0f, 1.0f);
            }
        }
        if (affected > 0) {
            wearMainHand(p, 1);
        }
        return affected;
    }

    private boolean isTillable(Material m) {
        if (m == Material.GRASS_BLOCK || m == Material.DIRT) return true;
        try {
            return Tag.DIRT.isTagged(m) && m != Material.FARMLAND && m != Material.DIRT_PATH && m != Material.MYCELIUM;
        } catch (Throwable ignored) {
            return m == Material.DIRT || m == Material.GRASS_BLOCK;
        }
    }

    public void wearMainHand(Player p, int amount) {
        if (p.getGameMode() == GameMode.CREATIVE) return;
        ItemStack st = p.getInventory().getItemInMainHand();
        if (st.getType() == Material.AIR) return;
        int maxDurability = st.getType().getMaxDurability();
        if (maxDurability <= 0) return;
        if (st.getItemMeta() instanceof org.bukkit.inventory.meta.Damageable dm) {
            int next = dm.getDamage() + amount;
            if (next >= maxDurability) {
                p.getInventory().setItemInMainHand(new ItemStack(Material.AIR));
                p.getWorld().playSound(p.getLocation(), Sound.BLOCK_ANVIL_PLACE, 0.6f, 1.5f);
                return;
            }
            dm.setDamage(next);
            st.setItemMeta(dm);
            p.getInventory().setItemInMainHand(st);
        }
    }

    // ==================== L2 КОМПОСТ ====================

    /** ПКМ с «Самоучка-компостом» — возвращает список выданной костной муки (размер 1 или 2). */
    public List<ItemStack> processCompost(Player p) {
        List<ItemStack> out = new ArrayList<>();
        if (p == null) return out;
        if (!plugin.getItems().canUse(p, BotanicItemType.COMPOST)) {
            p.sendActionBar(Util.mm("<red>✘ Компостом может пользоваться только Ботаник ур. 2+!</red>"));
            return out;
        }
        ItemStack held = p.getInventory().getItemInMainHand();
        if (plugin.getItems().typeOf(held) != BotanicItemType.COMPOST) {
            return out; // если в руке не наш компост — не тратим чужие вещи
        }
        int boneMealCount = 1 + (ab.getRng().nextDouble() < 0.10 ? 1 : 0);
        out.add(new ItemStack(Material.BONE_MEAL, boneMealCount));
        plugin.getXpManager().giveOrDrop(p, new ItemStack(Material.BONE_MEAL, boneMealCount));

        // списываем ровно 1 самоучка-компост из основной руки
        ItemStack remain = held.clone();
        remain.setAmount(Math.max(0, held.getAmount() - 1));
        p.getInventory().setItemInMainHand(remain.getAmount() <= 0 ? new ItemStack(Material.AIR) : remain);

        p.getWorld().spawnParticle(Particle.COMPOSTER, p.getLocation().add(0, 1.2, 0), 18);
        p.getWorld().spawnParticle(Particle.HAPPY_VILLAGER, p.getLocation().add(0, 1.2, 0), 8);
        p.getWorld().playSound(p.getLocation(), Sound.BLOCK_COMPOSTER_READY, 1.0f, 1.2f);
        p.sendActionBar(Util.mm("<green>Компостер-самоучка:</green> <yellow>+" + boneMealCount + " костной муки!</yellow>"));
        return out;
    }

    // ==================== L4 КОРНЕВОЕ ЧУТЬЁ ====================

    public List<Block> useRootSense(Player p, Block farmland) {
        List<Block> found = new ArrayList<>();
        if (!ab.hasAbility(p, 4) || farmland == null) return found;
        int cx = farmland.getX(), cy = farmland.getY(), cz = farmland.getZ();
        long until = System.currentTimeMillis() + 5000L;
        for (int dx = -6; dx <= 6; dx++) {
            for (int dz = -6; dz <= 6; dz++) {
                for (int dy = -2; dy <= 2; dy++) {
                    if (dx * dx + dz * dz > 36) continue;
                    Block b = farmland.getWorld().getBlockAt(cx + dx, cy + dy, cz + dz);
                    if (isMatureCropBlock(b)) {
                        found.add(b);
                        rootHighlights.put(Util.posKey(b), until);
                    }
                }
            }
        }
        found.sort(Comparator.comparingInt(Block::getX).thenComparingInt(Block::getZ));
        farmland.getWorld().spawnParticle(Particle.COMPOSTER, farmland.getLocation().add(0.5, 1.0, 0.5), 16);
        farmland.getWorld().playSound(farmland.getLocation(), Sound.BLOCK_SPORE_BLOSSOM_PLACE, 0.8f, 1.2f);
        for (Block b : found) {
            b.getWorld().spawnParticle(Particle.HAPPY_VILLAGER, b.getLocation().add(0.5, 1.3, 0.5), 6);
        }
        p.sendActionBar(Util.mm("<green>Корневое чутьё:</green> <yellow>зрелых посевов рядом — " + found.size() + "</yellow> <gray>(подсветка 5 с)</gray>"));
        return found;
    }

    // ==================== L6 ПЧЕЛЫ И МЁД ====================

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBeeTarget(EntityTargetLivingEntityEvent e) {
        if (!(e.getEntity() instanceof Bee)) return;
        if (e.getTarget() instanceof Player p && ab.hasAbility(p, 6)) {
            e.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
    public void onHoneyDrink(PlayerItemConsumeEvent e) {
        if (e.getItem().getType() != Material.HONEY_BOTTLE) return;
        Player p = e.getPlayer();
        if (!ab.hasAbility(p, 6)) return;
        // Лечение ровно 1 сердца (2 HP) от мёда
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (!p.isOnline() || !ab.hasAbility(p, 6)) return;
            double maxHp = p.getAttribute(org.bukkit.attribute.Attribute.MAX_HEALTH) != null
                    ? p.getAttribute(org.bukkit.attribute.Attribute.MAX_HEALTH).getValue() : p.getMaxHealth();
            double newHp = Math.min(maxHp, p.getHealth() + 2.0);
            if (newHp > p.getHealth()) {
                p.setHealth(newHp);
            }
            p.getWorld().spawnParticle(Particle.HEART, p.getLocation().add(0, 1.5, 0), 5);
            p.sendActionBar(Util.mm("<gold>Мёд природы:</gold> <red>+1 сердце (+2 HP)</red>"));
        });
    }

    /** Бонусная бутылочка мёда (+1 к ванильной) при сборе из полного улья с ур. 6. */
    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = false)
    public void onBeeDamage(org.bukkit.event.entity.EntityDamageByEntityEvent e) {
        if (e.getDamager() instanceof Bee && e.getEntity() instanceof Player p && ab.hasAbility(p, 6)) {
            e.setCancelled(true);
        }
    }

    public boolean tryBeehiveBonus(Player p, Block hive) {
        if (!ab.hasAbility(p, 6) || p == null || hive == null) return false;
        Material mt = hive.getType();
        if (mt != Material.BEEHIVE && mt != Material.BEE_NEST) return false;
        BlockData bd = hive.getBlockData();
        int honeyLevel, maxHoney;
        if (bd instanceof org.bukkit.block.data.type.Beehive bh) {
            honeyLevel = bh.getHoneyLevel();
            maxHoney = bh.getMaximumHoneyLevel();
        } else if (bd instanceof Levelled lvl) {
            honeyLevel = lvl.getLevel();
            maxHoney = lvl.getMaximumLevel();
        } else {
            return false;
        }
        if (honeyLevel < maxHoney) return false;
        if (plugin.getItems().typeOf(p.getInventory().getItemInMainHand()) != null) return false;

        plugin.getXpManager().giveOrDrop(p, new ItemStack(Material.HONEY_BOTTLE, 1));
        hive.getWorld().spawnParticle(Particle.DRIPPING_HONEY, hive.getLocation().add(0.5, 0.5, 0.5), 12);
        hive.getWorld().playSound(hive.getLocation(), Sound.BLOCK_BEEHIVE_DRIP, 1.0f, 1.1f);
        calmBeesNear(p);
        p.sendActionBar(Util.mm("<yellow>Пчелиный друг:</yellow> <gold>+1 дополнительная бутылочка мёда!</gold>"));
        return true;
    }

    public void calmBeesNear(Player p) {
        if (p == null || p.getWorld() == null) return;
        Collection<Entity> near = p.getWorld().getNearbyEntities(p.getLocation(), 16.0, 10.0, 16.0, en -> en instanceof Bee);
        for (Entity en : near) {
            if (en instanceof Bee bee) {
                Entity tgt = bee.getTarget();
                if (tgt instanceof Player tp && ab.hasAbility(tp, 6)) {
                    bee.setTarget(null);
                    bee.setAnger(0);
                }
            }
        }
    }

    // ==================== L12 УДОБРЕНИЕ-МАСТЕР ====================

    public boolean hasFertilizableNear(Block clicked) {
        if (clicked == null) return false;
        Block primary = clicked.getBlockData() instanceof Ageable ? clicked : clicked.getRelative(0, 1, 0);
        if (primary.getBlockData() instanceof Ageable && GROWTH_CROPS.contains(primary.getType())) return true;
        int px = primary.getX(), py = primary.getY(), pz = primary.getZ();
        for (int dx = -3; dx <= 3; dx++) {
            for (int dz = -3; dz <= 3; dz++) {
                for (int dy = -1; dy <= 1; dy++) {
                    if (dx == 0 && dz == 0) continue;
                    if (Math.abs(dx) + Math.abs(dz) + Math.abs(dy) > 3) continue;
                    Block nb = primary.getWorld().getBlockAt(px + dx, py + dy, pz + dz);
                    if (nb.getBlockData() instanceof Ageable && GROWTH_CROPS.contains(nb.getType())) return true;
                }
            }
        }
        return false;
    }

    /**
     * Костная мука цепочкой на 4 культуры: цель (primary) и до 3 ближайших соседних посевов.
     * Прямое изменение стадии Ageable не вызывает повторные PlayerInteractEvent — рекурсия исключена!
     */
    public List<Block> applyBoneMealChain(Player p, Block clickedOrCrop) {
        List<Block> fertilized = new ArrayList<>();
        if (p == null || clickedOrCrop == null || !ab.hasAbility(p, 12)) return fertilized;

        Block primary = clickedOrCrop.getBlockData() instanceof Ageable ? clickedOrCrop : clickedOrCrop.getRelative(0, 1, 0);
        if (!(primary.getBlockData() instanceof Ageable) || !GROWTH_CROPS.contains(primary.getType())) {
            primary = findNearestFertilizable(clickedOrCrop);
            if (primary == null) return fertilized;
        }

        List<Block> orderedTargets = new ArrayList<>();
        orderedTargets.add(primary);

        List<Block> candidates = new ArrayList<>();
        int px = primary.getX(), py = primary.getY(), pz = primary.getZ();
        for (int dx = -3; dx <= 3; dx++) {
            for (int dz = -3; dz <= 3; dz++) {
                for (int dy = -1; dy <= 1; dy++) {
                    if (dx == 0 && dz == 0) continue;
                    int dist = Math.abs(dx) + Math.abs(dz) + Math.abs(dy);
                    if (dist > 3) continue;
                    Block nb = primary.getWorld().getBlockAt(px + dx, py + dy, pz + dz);
                    if (nb.getBlockData() instanceof Ageable && GROWTH_CROPS.contains(nb.getType())) {
                        candidates.add(nb);
                    }
                }
            }
        }
        candidates.sort(Comparator.comparingInt((Block b) ->
                Math.abs(b.getX() - px) + Math.abs(b.getZ() - pz) + Math.abs(b.getY() - py))
                .thenComparingInt(Block::getX).thenComparingInt(Block::getZ));

        for (Block c : candidates) {
            if (orderedTargets.size() >= 4) break;
            if (!orderedTargets.contains(c)) orderedTargets.add(c);
        }

        for (Block target : orderedTargets) {
            BlockData bd = target.getBlockData();
            if (bd instanceof Ageable a) {
                int step = Math.max(1, Math.min(3, (a.getMaximumAge() + 1) / 2));
                a.setAge(Math.min(a.getMaximumAge(), a.getAge() + step));
                target.setBlockData(a, false);
                fertilized.add(target);
                target.getWorld().spawnParticle(Particle.HAPPY_VILLAGER,
                        target.getLocation().add(0.5, 0.5, 0.5), 12);
            }
        }
        primary.getWorld().playSound(primary.getLocation(), Sound.ITEM_BONE_MEAL_USE, 1.0f, 1.1f);
        ItemStack heldBone = p.getInventory().getItemInMainHand();
        if (p.getGameMode() != GameMode.CREATIVE && heldBone.getType() == Material.BONE_MEAL) {
            ItemStack rem = heldBone.clone();
            rem.setAmount(Math.max(0, heldBone.getAmount() - 1));
            p.getInventory().setItemInMainHand(rem.getAmount() <= 0 ? new ItemStack(Material.AIR) : rem);
        }
        p.sendActionBar(Util.mm("<green>Удобрение-мастер:</green> <yellow>удобрено посевов цепочкой: "
                + fertilized.size() + " (цель + до 3 соседних)</yellow>"));
        return fertilized;
    }

    private Block findNearestFertilizable(Block origin) {
        Block best = null;
        int bestD = Integer.MAX_VALUE;
        for (int dx = -3; dx <= 3; dx++) {
            for (int dz = -3; dz <= 3; dz++) {
                for (int dy = -1; dy <= 2; dy++) {
                    Block b = origin.getWorld().getBlockAt(origin.getX() + dx, origin.getY() + dy, origin.getZ() + dz);
                    if (b.getBlockData() instanceof Ageable && GROWTH_CROPS.contains(b.getType())) {
                        int d = Math.abs(dx) + Math.abs(dz) + Math.abs(dy);
                        if (d < bestD) { bestD = d; best = b; }
                    }
                }
            }
        }
        return best;
    }

    // ==================== L8 МОДИФИКАТОР В AbilityManager, L18 Л20 ====================

    /** L20 «Сфера природы»: мгновенный рост пшеницы и всех овощей в радиусе 10 блоков, КД 2 с. */
    public int activateNatureSphere(Player p) {
        if (!ab.hasAbility(p, 20)) return -1;
        ItemStack hand = p.getInventory().getItemInMainHand();
        ItemStack off = p.getInventory().getItemInOffHand();
        if (plugin.getItems().typeOf(hand) != BotanicItemType.NATURE_SPHERE
                && plugin.getItems().typeOf(off) != BotanicItemType.NATURE_SPHERE) {
            p.sendActionBar(Util.mm("<yellow>Возьми «Сферу Природы» в руку (основную или вторую)!</yellow>"));
            return -1;
        }
        long left = ab.cooldownRemaining(p, AbilityManager.CD_SPHERE);
        if (left > 0) {
            p.sendActionBar(Util.mm("<gray>Сфера Природы перезаряжается: <yellow>" + String.format(java.util.Locale.ROOT, "%.1f", left / 1000.0) + " с</yellow></gray>"));
            return -1;
        }

        int grown = 0;
        int particlesLeft = 80;
        int cx = p.getLocation().getBlockX();
        int cy = p.getLocation().getBlockY();
        int cz = p.getLocation().getBlockZ();
        World w = p.getWorld();
        Set<Material> veggies = EnumSet.of(Material.WHEAT, Material.CARROTS, Material.POTATOES, Material.BEETROOTS);

        int radius=Math.clamp(plugin.getConfig().getInt("botanic.sphere.radius"),0,32);
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                for (int dy = -radius; dy <= radius; dy++) {
                    if (dx * dx + dy * dy + dz * dz > radius*radius) continue;
                    int wx = cx + dx, wy = cy + dy, wz = cz + dz;
                    if (!w.isChunkLoaded(wx >> 4, wz >> 4)) continue;
                    Block b = w.getBlockAt(wx, wy, wz);
                    if (!veggies.contains(b.getType())) continue;
                    if (b.getBlockData() instanceof Ageable a && a.getAge() < a.getMaximumAge()) {
                        a.setAge(a.getMaximumAge());
                        b.setBlockData(a, false);
                        grown++;
                        if (particlesLeft > 0) {
                            particlesLeft -= 2;
                            w.spawnParticle(Particle.HAPPY_VILLAGER, b.getLocation().add(0.5, 0.6, 0.5), 5);
                        }
                    }
                }
            }
        }

        ab.startCooldown(p, AbilityManager.CD_SPHERE, Math.max(0,Math.round(1000*plugin.getConfig().getDouble("botanic.sphere.cooldown-seconds"))));
        w.spawnParticle(Particle.CHERRY_LEAVES, p.getLocation().add(0, 1.2, 0), 30);
        w.spawnParticle(Particle.GLOW, p.getLocation().add(0, 1.2, 0), 15);
        w.playSound(p.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_CHIME, 1.0f, 1.15f);
        p.sendActionBar(Util.mm("<gradient:#38F9D7:#B5FF6B>Сфера Природы</gradient> <gray>• мгновенно созрело посевов:</gray> <yellow><b>" + grown + "</b></yellow>"));
        return grown;
    }

    // ==================== ТАЙМЕР И СОХРАНЕНИЯ ====================

    public void tickFarming() {
        long now = System.currentTimeMillis();

        // подсветка созревших посевов от Корневого чутья
        if (!rootHighlights.isEmpty()) {
            var it = rootHighlights.entrySet().iterator();
            while (it.hasNext()) {
                var en = it.next();
                if (en.getValue() < now) {
                    it.remove();
                    continue;
                }
                String k = en.getKey();
                int[] xyz = xyzFromPosKey(k);
                if (xyz == null) continue;
                World w = Bukkit.getWorld(UUID.fromString(k.split("\\|")[0]));
                if (w != null && w.isChunkLoaded(xyz[0] >> 4, xyz[2] >> 4)) {
                    Block b = w.getBlockAt(xyz[0], xyz[1], xyz[2]);
                    if (isMatureCropBlock(b)) {
                        w.spawnParticle(Particle.END_ROD, b.getLocation().add(0.5, 1.25, 0.5), 3);
                    } else {
                        it.remove();
                    }
                }
            }
        }

        // пчелы не агрятся на Хранителей ур. 6+
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (ab.hasAbility(p, 6)) calmBeesNear(p);
            // L11 мицелий -> Ночное зрение 10 с (200 тиков)
            if (ab.hasAbility(p, 11)) {
                Block below = p.getLocation().getBlock().getRelative(0, -1, 0);
                Block feet = p.getLocation().getBlock();
                if (below.getType() == Material.MYCELIUM || feet.getType() == Material.MYCELIUM) {
                    p.addPotionEffect(new PotionEffect(PotionEffectType.NIGHT_VISION, 200, 0, true, false, true), true);
                }
            }
        }

        // периодическая самоочистка битых гидропонных записей (раз в 2 сек)
        if (now - lastSlowCleanup > 2000L) {
            lastSlowCleanup = now;
            var it = hydroponic.iterator();
            while (it.hasNext()) {
                String key = it.next();
                Block b = safeBlockAt(key);
                if (b == null) continue; // чанк не загружен — не трогаем!
                if (!GROWTH_CROPS.contains(b.getType()) || !(b.getBlockData() instanceof Ageable)) {
                    it.remove();
                    plantedBy.remove(key);
                }
            }
        }
    }

    private int[] xyzFromPosKey(String key) {
        try {
            String[] p = key.split("\\|");
            return new int[]{Integer.parseInt(p[1]), Integer.parseInt(p[2]), Integer.parseInt(p[3])};
        } catch (Exception e) {
            return null;
        }
    }

    private Block safeBlockAt(String posKey) {
        try {
            String[] p = posKey.split("\\|");
            World w = Bukkit.getWorld(UUID.fromString(p[0]));
            int x = Integer.parseInt(p[1]), y = Integer.parseInt(p[2]), z = Integer.parseInt(p[3]);
            if (w == null || !w.isChunkLoaded(x >> 4, z >> 4)) return null;
            return w.getBlockAt(x, y, z);
        } catch (Exception e) {
            return null;
        }
    }

    public void clearTrackedByPlayer(UUID uuid, boolean quitting) {
        // На выход игрока из мира записи его посевов оставляем — чтобы +5% и гидропоника продолжали работать!
    }

    private File cropsFile() {
        File dir = new File(plugin.getDataFolder(), "data");
        if (!dir.exists()) dir.mkdirs();
        return new File(dir, "crops.yml");
    }

    public void saveCropsData() {
        YamlConfiguration y = new YamlConfiguration();
        List<String> plantedList = new ArrayList<>();
        for (Map.Entry<String, UUID> en : plantedBy.entrySet()) {
            String pk = en.getKey();
            plantedList.add(pk + ";" + en.getValue().toString());
        }
        y.set("planted", plantedList);
        y.set("hydroponic", new ArrayList<>(hydroponic));
        try {
            y.save(cropsFile());
        } catch (IOException ex) {
            plugin.getLogger().log(Level.WARNING, "Не удалось сохранить crops.yml", ex);
        }
    }

    public void loadCropsData() {
        plantedBy.clear();
        hydroponic.clear();
        File f = cropsFile();
        if (!f.exists()) return;
        YamlConfiguration y = YamlConfiguration.loadConfiguration(f);
        for (String line : y.getStringList("planted")) {
            String[] parts = line.split(";");
            if (parts.length == 2) {
                try {
                    UUID planter = UUID.fromString(parts[1]);
                    plantedBy.put(parts[0], planter);
                } catch (Exception ignored) {}
            }
        }
        hydroponic.addAll(y.getStringList("hydroponic"));
    }
}
