package ru.botanic.ability;

import net.kyori.adventure.bossbar.BossBar;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.Tag;
import org.bukkit.TreeType;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Allay;
import org.bukkit.entity.Cat;
import org.bukkit.entity.Enemy;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.entity.Tameable;
import org.bukkit.entity.Wolf;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityPotionEffectEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import ru.botanic.RPGPlugin;
import ru.botanic.Util;
import ru.botanic.items.BotanicItemType;
import ru.botanic.profile.PlayerProfile;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public class NatureMagicAbilities implements Listener {
    /** L10 Дух Природы: работает 30 секунд, перезарядка 2 минуты (120 с), спокойный шаг работы 1,5 с (был 1 с). */
    public static final long SPIRIT_DURATION_MS = 30_000L;
    public static final long SPIRIT_COOLDOWN_MS = 120_000L;
    public static final long SPIRIT_WORK_INTERVAL_MS = 1_500L;

    /** L20 Ульта «Лес»: длительность 20 с, КД 2 мин (неизменно). */
    public static final long FOREST_DURATION_MS = 20_000L;
    public static final long FOREST_COOLDOWN_MS = 120_000L;

    private static final class SpiritSession {
        final UUID owner;
        final Location center;
        final LivingEntity entity;
        final long endAt;
        long lastWorkAt;
        boolean harvestTurn;

        SpiritSession(UUID owner, Location center, LivingEntity entity, long endAt) {
            this.owner = owner;
            this.center = center;
            this.entity = entity;
            this.endAt = endAt;
        }
    }

    private final RPGPlugin plugin;
    private final AbilityManager ab;

    private final Map<UUID, SpiritSession> spirits = new HashMap<>();
    private final Map<String, Long> spiritHarvestedAt = new HashMap<>();

    private final Map<UUID, Long> bloomEnd = new HashMap<>();
    private final Map<UUID, Location> bloomCenter = new HashMap<>();
    private final Map<UUID, Long> bloomLastPulse = new HashMap<>();

    private final Map<UUID, Long> forestEnd = new HashMap<>();
    private final Map<UUID, Long> forestLastPulse = new HashMap<>();

    private final Map<UUID, BossBar> bossBars = new HashMap<>();

    private final Set<UUID> internalPotion = new HashSet<>();
    private final Set<UUID> pendingPoisonHalve = new HashSet<>();
    private final Map<String, BlockData> tempVinesOriginal = new HashMap<>();

    public NatureMagicAbilities(RPGPlugin plugin, AbilityManager ab) {
        this.plugin = plugin;
        this.ab = ab;
    }

    /** Защищённый накладыватель эффектов для настоев плагина: L3 «Травник» не должен их усиливать! */
    public void runProtectedPotion(java.util.UUID playerUuid, Runnable action) {
        internalPotion.add(playerUuid);
        try {
            action.run();
        } finally {
            internalPotion.remove(playerUuid);
        }
    }

    // ==================== L3 ТРАВНИК ====================

    /** Чистый расчёт бонуса Травника: +20% длительности, +1 уровень (но максимум уровень II = amplifier 1). */
    public PotionEffect boostHerbalistEffect(PotionEffect base) {
        if (base == null) return null;
        int dur = (int) Math.round(base.getDuration() * 1.2);
        int amp = Math.min(1, base.getAmplifier() + 1);
        return new PotionEffect(base.getType(), Math.max(1, dur), amp, base.isAmbient(), base.hasParticles(), base.hasIcon());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPotionEffect(EntityPotionEffectEvent e) {
        if (!(e.getEntity() instanceof Player p)) return;
        if (internalPotion.contains(p.getUniqueId())) return;
        PotionEffect ne = e.getNewEffect();
        if (ne == null) return;
        if (e.getAction() == EntityPotionEffectEvent.Action.REMOVED
                || e.getAction() == EntityPotionEffectEvent.Action.CLEARED) return;

        // L3: ванильные выпитые зелья Регенерации и Ночного зрения
        if (ab.hasAbility(p, 3) && e.getCause() == EntityPotionEffectEvent.Cause.POTION_DRINK
                && (ne.getType().equals(PotionEffectType.REGENERATION) || ne.getType().equals(PotionEffectType.NIGHT_VISION))) {
            PotionEffectType type = ne.getType();
            UUID id = p.getUniqueId();
            Bukkit.getScheduler().runTask(plugin, () -> {
                if (!p.isOnline()) return;
                PotionEffect cur = p.getPotionEffect(type);
                if (cur == null) return;
                internalPotion.add(id);
                try {
                    p.addPotionEffect(boostHerbalistEffect(cur), true);
                } finally {
                    internalPotion.remove(id);
                }
            });
        }

        // L13: длительность Яда урезается вдвое (не чаще одного раза на одно применение эффекта)
        if (ab.hasAbility(p, 13) && ne.getType().equals(PotionEffectType.POISON)) {
            UUID id = p.getUniqueId();
            if (!pendingPoisonHalve.add(id)) return; // уменьшение уже запланировано на ближайший тик
            Bukkit.getScheduler().runTask(plugin, () -> {
                try {
                    if (!p.isOnline()) return;
                    PotionEffect cur = p.getPotionEffect(PotionEffectType.POISON);
                    if (cur == null) return;
                    internalPotion.add(id);
                    try {
                        p.removePotionEffect(PotionEffectType.POISON);
                        p.addPotionEffect(new PotionEffect(PotionEffectType.POISON,
                                Math.max(1, cur.getDuration() / 2), cur.getAmplifier(),
                                cur.isAmbient(), cur.hasParticles(), cur.hasIcon()), true);
                    } finally {
                        internalPotion.remove(id);
                    }
                } finally {
                    pendingPoisonHalve.remove(id);
                }
            });
        }
    }

    // ==================== L10 ДУХ ПРИРОДЫ (ПРИЗЫВ) ====================

    public boolean hasActiveSpirit(UUID ownerUuid) {
        SpiritSession s = spirits.get(ownerUuid);
        if (s == null) return false;
        if (System.currentTimeMillis() >= s.endAt) {
            endSpirit(ownerUuid);
            return false;
        }
        return true;
    }

    public int getSpiritRemainingSeconds(Player p) {
        SpiritSession s = spirits.get(p.getUniqueId());
        if (s == null) return 0;
        return (int) Math.max(0L, (s.endAt - System.currentTimeMillis() + 999L) / 1000L);
    }

    public boolean summonSpirit(Player p) {
        if (!ab.hasAbility(p, 10)) {
            p.sendActionBar(Util.mm("<red>✘ «Дух Природы» доступен Ботанику с 10 уровня!</red>"));
            return false;
        }
        long cdLeft = ab.cooldownRemaining(p, AbilityManager.CD_SPIRIT);
        if (cdLeft > 0) {
            p.sendActionBar(Util.mm("<yellow>Дух Природы перезаряжается: " + Util.fmtDuration(cdLeft) + "</yellow>"));
            return false;
        }

        if (spirits.containsKey(p.getUniqueId())) endSpirit(p.getUniqueId());

        Location center = p.getLocation().clone();
        Location spawnAt = center.clone().add(0.0, 1.6, 0.0);
        Allay allay = (Allay) p.getWorld().spawnEntity(spawnAt, org.bukkit.entity.EntityType.ALLAY);
        allay.setInvulnerable(true);
        allay.setPersistent(false);
        allay.setSilent(false);
        allay.customName(Util.mm("<green>✦ Дух Природы</green>"));
        allay.setCustomNameVisible(true);
        allay.getPersistentDataContainer().set(plugin.key("spirit"), PersistentDataType.STRING, p.getUniqueId().toString());

        long now = System.currentTimeMillis();
        ab.startCooldown(p, AbilityManager.CD_SPIRIT, SPIRIT_COOLDOWN_MS); // 2 минуты = 120 секунд
        SpiritSession session = new SpiritSession(p.getUniqueId(), center, allay, now + SPIRIT_DURATION_MS); // 30 секунд
        session.lastWorkAt = now; // первый рабочий цикл через спокойный шаг после стартовой посадки
        spirits.put(p.getUniqueId(), session);

        p.getWorld().spawnParticle(Particle.HAPPY_VILLAGER, spawnAt, 35);
        p.getWorld().spawnParticle(Particle.END_ROD, spawnAt, 15);
        p.getWorld().playSound(p.getLocation(), Sound.BLOCK_ENCHANTMENT_TABLE_USE, 0.8f, 1.25f);

        // сразу засевает пустые грядки рядом, чтобы помощь была видна с первой секунды
        spiritPlantAround(center, p.getUniqueId());
        updateBossBars(now);
        p.sendActionBar(Util.mm("<green>Дух Природы призван на 30 с!</green> <gray>Собирает урожай и сеет в радиусе 5.</gray>"));
        return true;
    }

    /** Дух собирает зрелые посевы в радиусе 5 блоков от точки призыва (сбрасывает урожай рядом). */
    public int spiritHarvestAround(Location center) {
        if (center == null || center.getWorld() == null) return 0;
        int harvested = 0;
        int cx = center.getBlockX(), cy = center.getBlockY(), cz = center.getBlockZ();
        World w = center.getWorld();
        ItemStack hoe = new ItemStack(Material.IRON_HOE);

        for (int dx = -5; dx <= 5; dx++) {
            for (int dz = -5; dz <= 5; dz++) {
                if (dx * dx + dz * dz > 25) continue;
                for (int dy = -4; dy <= 4; dy++) {
                    int bx = cx + dx, by = cy + dy, bz = cz + dz;
                    if (!w.isChunkLoaded(bx >> 4, bz >> 4)) continue;
                    Block b = w.getBlockAt(bx, by, bz);
                    if (!plugin.getFarm().isMatureCropBlock(b)) continue;
                    Location dropAt = b.getLocation().add(0.5, 0.3, 0.5);
                    for (ItemStack dropStack : b.getDrops(hoe)) {
                        w.dropItemNaturally(dropAt, dropStack);
                    }
                    w.spawnParticle(Particle.HAPPY_VILLAGER, dropAt, 5);
                    b.setType(Material.AIR, false);
                    spiritHarvestedAt.put(Util.posKey(b), System.currentTimeMillis());
                    harvested++;
                }
            }
        }
        return harvested;
    }

    /** Дух сажает семена пшеницы на свободные грядки FARMLAND в радиусе 5 (не трогая места, где только что сорвали). */
    public int spiritPlantAround(Location center, UUID planterUuid) {
        if (center == null || center.getWorld() == null) return 0;
        int planted = 0;
        long now = System.currentTimeMillis();
        int cx = center.getBlockX(), cy = center.getBlockY(), cz = center.getBlockZ();
        World w = center.getWorld();

        for (int dx = -5; dx <= 5; dx++) {
            for (int dz = -5; dz <= 5; dz++) {
                if (dx * dx + dz * dz > 25) continue;
                for (int dy = -4; dy <= 4; dy++) {
                    int bx = cx + dx, by = cy + dy, bz = cz + dz;
                    if (!w.isChunkLoaded(bx >> 4, bz >> 4)) continue;
                    Block soil = w.getBlockAt(bx, by, bz);
                    if (soil.getType() != Material.FARMLAND) continue;
                    Block cropPos = soil.getRelative(0, 1, 0);
                    if (cropPos.getType() != Material.AIR) continue;
                    Long lastCut = spiritHarvestedAt.get(Util.posKey(cropPos));
                    if (lastCut != null && now - lastCut < 4000L) continue;

                    cropPos.setBlockData(Material.WHEAT.createBlockData(), false);
                    plugin.getFarm().trackPlant(cropPos, planterUuid);
                    w.spawnParticle(Particle.COMPOSTER, cropPos.getLocation().add(0.5, 0.3, 0.5), 2);
                    planted++;
                }
            }
        }
        return planted;
    }

    private void endSpirit(UUID owner) {
        SpiritSession s = spirits.remove(owner);
        if (s != null && s.entity != null && s.entity.isValid()) {
            s.entity.getWorld().spawnParticle(Particle.CLOUD, s.entity.getLocation(), 12);
            s.entity.remove();
        }
        // Сразу обновляем/скрываем полоску на экране — бар не должен оставаться «сиротой» после духа
        updateBossBars(System.currentTimeMillis());
    }

    // ==================== L11 ГРИБЫ И ТОПОР ДЛЯ ДЕРЕВЬЕВ ====================

    public boolean growHugeMushroom(Player p, Block mushroom) {
        if (!ab.hasAbility(p, 11) || mushroom == null) return false;
        Material mt = mushroom.getType();
        if (mt != Material.RED_MUSHROOM && mt != Material.BROWN_MUSHROOM) return false;

        Material groundType = mushroom.getRelative(0, -1, 0).getType();
        boolean goodGround = groundType == Material.MYCELIUM || groundType == Material.DIRT || groundType == Material.GRASS_BLOCK;
        if (!goodGround) {
            p.sendActionBar(Util.mm("<yellow>Гриб растёт огромным только на земле, траве или мицелии!</yellow>"));
            return false;
        }

        TreeType type = mt == Material.RED_MUSHROOM ? TreeType.RED_MUSHROOM : TreeType.BROWN_MUSHROOM;
        BlockData original = mushroom.getBlockData().clone();
        mushroom.setType(Material.AIR, false);

        boolean ok = false;
        try {
            ok = mushroom.getWorld().generateTree(mushroom.getLocation(), type);
        } catch (Throwable ex) {
            ok = false;
        }
        if (!ok) {
            mushroom.setBlockData(original, false);
            p.sendActionBar(Util.mm("<yellow>Здесь мало места для огромного гриба — саженец цел!</yellow>"));
            return false;
        }
        mushroom.getWorld().spawnParticle(Particle.SPORE_BLOSSOM_AIR, mushroom.getLocation().add(0.5, 2.5, 0.5), 30);
        mushroom.getWorld().spawnParticle(Particle.HAPPY_VILLAGER, mushroom.getLocation().add(0.5, 1.5, 0.5), 15);
        mushroom.getWorld().playSound(mushroom.getLocation(), Sound.BLOCK_MOSS_PLACE, 1.0f, 0.9f);
        p.sendActionBar(Util.mm("<green>Грибной шёпот:</green> <yellow>гигантский гриб вырос мгновенно!</yellow>"));
        return true;
    }

    public boolean growSaplingWithAxe2(Player p, Block sapling) {
        if (!plugin.getItems().canUse(p, BotanicItemType.AXE_2) || sapling == null) return false;
        ItemStack hand = p.getInventory().getItemInMainHand();
        if (plugin.getItems().typeOf(hand) != BotanicItemType.AXE_2) return false;
        Material mt = sapling.getType();
        if (!isSaplingMaterial(mt)) return false;

        TreeType treeType = treeTypeForSapling(mt);
        if (treeType == null) {
            p.sendActionBar(Util.mm("<yellow>Этот тип саженца нельзя вырастить мгновенно сейчас.</yellow>"));
            return false;
        }

        BlockData saplingOriginal = sapling.getBlockData().clone();
        Block below = sapling.getRelative(0, -1, 0);
        BlockData belowOriginal = below.getBlockData().clone();
        boolean mudMangrove = mt == Material.MANGROVE_PROPAGULE;

        sapling.setType(Material.AIR, false);
        if (mudMangrove) {
            below.setType(Material.MUD, false);
        }

        boolean ok = false;
        try {
            ok = sapling.getWorld().generateTree(sapling.getLocation(), treeType);
        } catch (Throwable ex) {
            ok = false;
        }

        if (!ok) {
            // Полный откат: никакой «исчезнувший саженец» при отказе движка генерации!
            sapling.setBlockData(saplingOriginal, false);
            if (mudMangrove) below.setBlockData(belowOriginal, false);
            p.sendActionBar(Util.mm("<yellow>Дерево здесь не прижилось (мало места или нужна особая почва).</yellow> <gray>Саженец сохранён!</gray>"));
            return false;
        }

        plugin.getFarm().wearMainHand(p, 3);
        sapling.getWorld().spawnParticle(Particle.HAPPY_VILLAGER, sapling.getLocation().add(0.5, 2.0, 0.5), 25);
        sapling.getWorld().playSound(sapling.getLocation(), Sound.BLOCK_AZALEA_PLACE, 1.0f, 1.0f);
        p.sendActionBar(Util.mm("<green>Топор ×2:</green> <yellow>дерево выросло мгновенно!</yellow>"));
        return true;
    }

    public boolean isSaplingMaterial(Material m) {
        if (m == null) return false;
        String n = m.name();
        return n.endsWith("_SAPLING") || m == Material.MANGROVE_PROPAGULE
                || m == Material.AZALEA || m == Material.FLOWERING_AZALEA;
    }

    private TreeType treeTypeForSapling(Material m) {
        String n = m.name();
        return switch (n) {
            case "OAK_SAPLING" -> TreeType.TREE;
            case "SPRUCE_SAPLING" -> TreeType.REDWOOD;
            case "BIRCH_SAPLING" -> TreeType.BIRCH;
            case "JUNGLE_SAPLING" -> TreeType.JUNGLE;
            case "ACACIA_SAPLING" -> TreeType.ACACIA;
            case "DARK_OAK_SAPLING" -> TreeType.DARK_OAK;
            case "CHERRY_SAPLING" -> TreeType.CHERRY;
            case "PALE_OAK_SAPLING" -> TreeType.PALE_OAK;
            case "MANGROVE_PROPAGULE" -> TreeType.MANGROVE;
            case "AZALEA", "FLOWERING_AZALEA" -> TreeType.AZALEA;
            default -> null;
        };
    }

    /** Древесина ×2 при добыче брёвен топором ×2. */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onAxeBreakLogs(org.bukkit.event.block.BlockBreakEvent e) {
        Player p = e.getPlayer();
        Block b = e.getBlock();
        ItemStack hand = p.getInventory().getItemInMainHand();
        if (plugin.getItems().typeOf(hand) != BotanicItemType.AXE_2 || !plugin.getItems().canUse(p, BotanicItemType.AXE_2)) {
            return;
        }
        boolean isLog;
        try {
            isLog = Tag.LOGS.isTagged(b.getType());
        } catch (Throwable ex) {
            isLog = b.getType().name().contains("LOG") || b.getType().name().contains("STEM") || b.getType().name().contains("WOOD");
        }
        if (!isLog) return;

        // Отменяем ванильный дроп и сами выбрасываем ×2 стеков древесины!
        e.setDropItems(false);
        Collection<ItemStack> drops = b.getDrops(hand, p);
        List<ItemStack> doubled = new ArrayList<>();
        for (ItemStack s : drops) {
            if (s == null || s.getAmount() <= 0) continue;
            ItemStack c1 = s.clone();
            ItemStack c2 = s.clone();
            doubled.add(c1);
            doubled.add(c2);
        }
        Location dropLoc = b.getLocation().add(0.5, 0.4, 0.5);
        for (ItemStack st : doubled) {
            b.getWorld().dropItemNaturally(dropLoc, st);
        }
        // Прочность за сам блок тратит сам ванильный механизм ломания — не дублируем износ вдвойне.
    }

    // ==================== L13 СТОЙКОСТЬ К ЯДАМ ====================

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDamageResistances(EntityDamageEvent e) {
        if (!(e.getEntity() instanceof Player p)) return;

        // L13: −50% урона от яда и голода
        if (ab.hasAbility(p, 13) && (e.getCause() == EntityDamageEvent.DamageCause.POISON
                || e.getCause() == EntityDamageEvent.DamageCause.STARVATION)) {
            e.setDamage(e.getDamage() * 0.5);
        }
    }

    // ==================== L14 ЗЕЛЁНЫЙ ЩИТ ====================

    public boolean checkGreenShield(Player p) {
        if (!ab.hasAbility(p, 14) || p == null || !p.isOnline()) return false;
        double maxHp = p.getAttribute(Attribute.MAX_HEALTH) != null
                ? p.getAttribute(Attribute.MAX_HEALTH).getValue() : p.getMaxHealth();
        double hp = p.getHealth();
        if (hp <= 0.0 || hp >= maxHp * 0.30) return false;
        if (ab.isOnCooldown(p, AbilityManager.CD_SHIELD)) return false;
        return activateGreenShield(p);
    }

    private boolean activateGreenShield(Player p) {
        ab.startCooldown(p, AbilityManager.CD_SHIELD, 60_000L); // 60 секунд КД

        // Временные лианы кольцом вокруг игрока (только в пустые ячейки, с откатом через 3 с)
        Location center = p.getLocation();
        World w = p.getWorld();
        List<Block> placed = new ArrayList<>();
        List<BlockData> saved = new ArrayList<>();
        Set<String> seen = new HashSet<>();

        for (int i = 0; i < 20; i++) {
            double ang = (i / 20.0) * Math.PI * 2.0;
            int dx = (int) Math.round(Math.cos(ang) * 2.0);
            int dz = (int) Math.round(Math.sin(ang) * 2.0);
            for (int dy = 0; dy <= 1; dy++) {
                Block pos = w.getBlockAt(center.getBlockX() + dx, center.getBlockY() + dy, center.getBlockZ() + dz);
                String k = Util.posKey(pos);
                if (!seen.add(k)) continue;
                if (pos.getType() == Material.AIR) {
                    saved.add(pos.getBlockData().clone());
                    placed.add(pos);
                    pos.setBlockData(Material.VINE.createBlockData(), false);
                }
            }
        }

        for (int i = 0; i < placed.size(); i++) {
            tempVinesOriginal.put(Util.posKey(placed.get(i)), saved.get(i));
        }

        // Через 3 секунды (60 тиков) убираем ровно те лианы, что вырастили мы (и только если они всё ещё VINE)
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            for (int i = 0; i < placed.size(); i++) {
                Block b = placed.get(i);
                tempVinesOriginal.remove(Util.posKey(b));
                if (b.getType() == Material.VINE) {
                    b.setBlockData(saved.get(i), false);
                }
            }
        }, 60L);

        // Замедление врагов поблизости на 3 секунды (60 тиков)
        int slowed = 0;
        for (Entity en : w.getNearbyEntities(center, 6.0, 4.0, 6.0)) {
            if (en instanceof Enemy enemy && en.isValid() && !en.isDead()) {
                enemy.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 60, 1, true, true, true), true);
                slowed++;
            }
        }

        w.spawnParticle(Particle.HAPPY_VILLAGER, center.clone().add(0, 1, 0), 35);
        w.playSound(center, Sound.BLOCK_VINE_PLACE, 1.0f, 1.1f);
        p.sendActionBar(Util.mm("<green>Зелёный щит сработал!</green> <gray>Лианы на 3 с • Замедлено врагов: " + slowed + "</gray>"));
        return true;
    }

    // ==================== L15 ⭐ ЦВЕТЕНИЕ ====================

    public boolean activateBloom(Player p) {
        if (!ab.hasAbility(p, 15)) {
            p.sendActionBar(Util.mm("<red>✘ Ульта «Цветение» доступна с 15 уровня!</red>"));
            return false;
        }
        long cd = ab.cooldownRemaining(p, AbilityManager.CD_BLOOM);
        if (cd > 0) {
            p.sendActionBar(Util.mm("<#FF7EB6>Цветение ещё перезаряжается:</#FF7EB6> <yellow>" + Util.fmtDuration(cd) + "</yellow>"));
            return false;
        }
        long now = System.currentTimeMillis();
        UUID id = p.getUniqueId();
        ab.startCooldown(p, AbilityManager.CD_BLOOM, 300_000L); // 5 минут = 300 секунд
        bloomEnd.put(id, now + 15_000L); // 15 секунд действия
        bloomCenter.put(id, p.getLocation().clone());
        bloomLastPulse.put(id, 0L); // чтобы первый пульс прошёл сразу

        // Регенерация II (amplifier 1) на 15 секунд (300 тиков)
        p.addPotionEffect(new PotionEffect(PotionEffectType.REGENERATION, 300, 1, true, true, true), true);
        p.getWorld().spawnParticle(Particle.HAPPY_VILLAGER, p.getLocation().add(0, 1, 0), 80);
        p.getWorld().spawnParticle(Particle.CHERRY_LEAVES, p.getLocation().add(0, 1.5, 0), 60);
        p.getWorld().spawnParticle(Particle.TOTEM_OF_UNDYING, p.getLocation().add(0, 1, 0), 15);
        p.getWorld().playSound(p.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_CHIME, 1.0f, 1.4f);
        p.sendMessage(Util.mm("<#FF7EB6><b>✦ УЛЬТА «ЦВЕТЕНИЕ»!</b></#FF7EB6> <gray>На 15 секунд в радиусе 10 блоков рост культур</gray> <#FF7EB6>×3</#FF7EB6><gray>, ты получаешь</gray> <#FF7EB6>Регенерацию II!</#FF7EB6>"));
        pulseBloomGrowth(p);
        updateBossBars(now);
        return true;
    }

    public boolean isBloomActive(UUID uuid) {
        Long end = bloomEnd.get(uuid);
        return end != null && System.currentTimeMillis() < end;
    }

    /** +200% к бонусу роста при натуральных тиках = ровно ×3 скорости роста! */
    public double bloomBonusPercent(Block b) {
        if (b == null || bloomEnd.isEmpty()) return 0.0;
        long now = System.currentTimeMillis();
        double best = 0.0;
        for (Map.Entry<UUID, Long> en : bloomEnd.entrySet()) {
            if (now >= en.getValue()) continue;
            Location c = bloomCenter.get(en.getKey());
            if (c == null || !c.getWorld().equals(b.getWorld())) continue;
            double dx = b.getX() + 0.5 - (c.getBlockX() + 0.5);
            double dz = b.getZ() + 0.5 - (c.getBlockZ() + 0.5);
            if (dx * dx + dz * dz <= 100.0) {
                best = 200.0;
            }
        }
        return best;
    }

    /** Пульс «Цветения»: продвигает рост всех созревающих культур в радиусе 10. */
    public int pulseBloomGrowth(Player p) {
        if (p == null || p.getWorld() == null) return 0;
        Location c = p.getLocation();
        World w = p.getWorld();
        int cx = c.getBlockX(), cy = c.getBlockY(), cz = c.getBlockZ();
        int affected = 0;
        for (int dx = -10; dx <= 10; dx++) {
            for (int dz = -10; dz <= 10; dz++) {
                if (dx * dx + dz * dz > 100) continue;
                for (int dy = -4; dy <= 4; dy++) {
                    int bx = cx + dx, by = cy + dy, bz = cz + dz;
                    if (!w.isChunkLoaded(bx >> 4, bz >> 4)) continue;
                    Block b = w.getBlockAt(bx, by, bz);
                    if (!FarmingAbilities.GROWTH_CROPS.contains(b.getType())) continue;
                    if (b.getBlockData() instanceof org.bukkit.block.data.Ageable a && a.getAge() < a.getMaximumAge()) {
                        plugin.getFarm().applyGrowthCredit(b, 50.0); // +0.5 стадии каждую секунду (15 сек -> ~7.5 бонусных стадий)
                        affected++;
                    }
                }
            }
        }
        return affected;
    }

    // ==================== L16 СИМБИОЗ + ТРАВЯНОЙ КОРМ ====================

    public boolean hasSymbiosisPetOrSpiritNearby(Player p) {
        if (p == null) return false;
        if (hasActiveSpirit(p.getUniqueId())) return true;
        if (p.getWorld() == null) return false;
        var near = p.getWorld().getNearbyEntities(p.getLocation(), 32.0, 20.0, 32.0, en ->
                en instanceof Tameable t && t.isTamed() && t.getOwner() != null
                        && t.getOwner().getUniqueId().equals(p.getUniqueId()));
        return !near.isEmpty();
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onInteractEntity(PlayerInteractEntityEvent e) {
        if (e.getHand() != EquipmentSlot.HAND) return;
        Player p = e.getPlayer();
        ItemStack held = p.getInventory().getItemInMainHand();
        if (plugin.getItems().typeOf(held) != BotanicItemType.HERBAL_FEED) return;

        if (!plugin.getItems().canUse(p, BotanicItemType.HERBAL_FEED)) {
            e.setCancelled(true);
            plugin.getGuard().deny(p, BotanicItemType.HERBAL_FEED);
            return;
        }
        if (!(e.getRightClicked() instanceof LivingEntity target)) return;
        if (!(target instanceof Wolf || target instanceof Cat)) return;

        e.setCancelled(true);
        if (tryTameWithFeed(p, target)) {
            if (p.getGameMode() != GameMode.CREATIVE) {
                ItemStack rem = held.clone();
                rem.setAmount(Math.max(0, held.getAmount() - 1));
                p.getInventory().setItemInMainHand(rem.getAmount() <= 0 ? new ItemStack(Material.AIR) : rem);
            }
        }
    }

    /** Травяной корм: мгновенное приручение волка или кошки (проверка L16 и прав на корм — снаружи!). */
    public boolean tryTameWithFeed(Player p, LivingEntity target) {
        if (p == null || target == null || !ab.hasAbility(p, 16)) {
            p.sendActionBar(Util.mm("<red>✘ Травяным кормом приручают питомцев Ботаники 16+ ур. («Симбиоз»)!</red>"));
            return false;
        }
        if (!(target instanceof Wolf || target instanceof Cat)) {
            p.sendActionBar(Util.mm("<yellow>Травяной корм нравится только волкам и кошкам!</yellow>"));
            return false;
        }
        if (target instanceof Tameable t) {
            t.setTamed(true);
            t.setOwner(p);
        }
        if (target instanceof Wolf wolf) wolf.setAngry(false);
        target.setHealth(Math.min(target.getMaxHealth(), target.getHealth() + 10.0));
        target.getWorld().spawnParticle(Particle.HEART, target.getLocation().add(0, 0.8, 0), 14);
        if (target instanceof Cat) {
            target.getWorld().playSound(target.getLocation(), Sound.ENTITY_CAT_PURR, 1.0f, 1.1f);
        } else {
            target.getWorld().playSound(target.getLocation(), Sound.ENTITY_WOLF_AMBIENT, 1.0f, 1.15f);
        }
        // сразу пересчитываем статы симбиоза
        ab.refreshModifiers(p);
        p.sendActionBar(Util.mm("<green>Питомец приручен!</green> <yellow>Теперь рядом с тобой действует Симбиоз (+10% статов).</yellow>"));
        return true;
    }

    // ==================== L19 ПРИРОДНАЯ РЕГЕНЕРАЦИЯ ====================

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDamageCombatTag(EntityDamageEvent e) {
        if (e.getEntity() instanceof Player vp) {
            plugin.getProfiles().get(vp).setLastCombatAt(System.currentTimeMillis());
            if (ab.hasAbility(vp, 14)) {
                Bukkit.getScheduler().runTask(plugin, () -> {
                    if (vp.isOnline()) checkGreenShield(vp);
                });
            }
        }
        if (e instanceof EntityDamageByEntityEvent edb) {
            if (edb.getDamager() instanceof Player dp) {
                plugin.getProfiles().get(dp).setLastCombatAt(System.currentTimeMillis());
            } else if (edb.getDamager() instanceof Projectile pr && pr.getShooter() instanceof Player sp) {
                plugin.getProfiles().get(sp).setLastCombatAt(System.currentTimeMillis());
            }
        }
    }

    /** Один цикл природной регенерации (возвращает фактически исцелённое количество HP). */
    public double applyNatureRegenNow(Player p) {
        if (!ab.hasAbility(p, 19) || p == null) return 0.0;
        PlayerProfile pr = plugin.getProfiles().get(p);
        long now = System.currentTimeMillis();
        if (now - pr.getLastCombatAt() < 8000L) return 0.0; // в бою не восстанавливаемся

        pr.setLastRegenAt(now);
        Block below = p.getLocation().getBlock().getRelative(0, -1, 0);
        Material under = below.getType();
        boolean foliage = under == Material.GRASS_BLOCK || isLeaves(under);

        double amount = foliage ? 2.0 : 1.0;
        double maxHp = p.getAttribute(Attribute.MAX_HEALTH) != null ? p.getAttribute(Attribute.MAX_HEALTH).getValue() : p.getMaxHealth();
        double cur = p.getHealth();
        double next = Math.min(maxHp, cur + amount);
        double healed = Math.max(0.0, next - cur);
        if (healed > 0.0) {
            p.setHealth(next);
            p.getWorld().spawnParticle(Particle.HAPPY_VILLAGER, p.getLocation().add(0, 1, 0), 6);
        }
        return healed;
    }

    private boolean isLeaves(Material m) {
        try {
            if (Tag.LEAVES.isTagged(m)) return true;
        } catch (Throwable ignored) {}
        return m != null && m.name().endsWith("_LEAVES");
    }

    // ==================== L20 АВАТАР ПРИРОДЫ: УЛЬТА «ЛЕС» ====================

    public boolean activateForest(Player p) {
        if (!ab.hasAbility(p, 20)) {
            p.sendActionBar(Util.mm("<red>✘ Ульта «Лес» принадлежит только Аватару Природы (ур. 20)!</red>"));
            return false;
        }
        long cd = ab.cooldownRemaining(p, AbilityManager.CD_FOREST);
        if (cd > 0) {
            p.sendActionBar(Util.mm("<green>Ульта «Лес» перезаряжается: " + Util.fmtDuration(cd) + "</green>"));
            return false;
        }
        long now = System.currentTimeMillis();
        ab.startCooldown(p, AbilityManager.CD_FOREST, FOREST_COOLDOWN_MS); // КД ульты «Лес» — 120 секунд (2 мин)
        forestEnd.put(p.getUniqueId(), now + FOREST_DURATION_MS); // 20 секунд жизни Леса
        forestLastPulse.put(p.getUniqueId(), now);
        pulseForest(p);
        // Сразу даём бонус скорости (×2 бег по суше или ×5 плавание в воде) на 20 секунд
        ab.refreshModifiers(p);

        p.getWorld().spawnParticle(Particle.CHERRY_LEAVES, p.getLocation().add(0, 1.5, 0), 100);
        p.getWorld().playSound(p.getLocation(), Sound.BLOCK_AZALEA_PLACE, 1.0f, 0.8f);
        p.sendMessage(Util.mm("<gradient:#38F9D7:#FFD700><b>✦ УЛЬТА «ЛЕС» РАСЦВЕТАЕТ НА 20 СЕКУНД!</b></gradient>"));
        p.sendMessage(Util.mm("<green>Щиты, исцеление союзников и замедление врагов!</green> <aqua>Скорость: ×2 бег • ×5 плавание!</aqua>"));
        updateBossBars(now);
        return true;
    }

    public boolean isForestActive(UUID uuid) {
        Long end = forestEnd.get(uuid);
        return end != null && System.currentTimeMillis() < end;
    }

    /** Один импульс «Леса»: даёт лозы-щиты (Поглощение), лечит союзников (+2 HP) и замедляет врагов. */
    public int pulseForest(Player p) {
        if (p == null || p.getWorld() == null) return 0;
        Location c = p.getLocation();
        World w = p.getWorld();
        int alliesAffected = 0;
        for (Player ally : w.getPlayers()) {
            if (Math.abs(ally.getLocation().getBlockX() - c.getBlockX()) <= 10
                    && Math.abs(ally.getLocation().getBlockZ() - c.getBlockZ()) <= 10
                    && Math.abs(ally.getLocation().getBlockY() - c.getBlockY()) <= 10) {
                ally.addPotionEffect(new PotionEffect(PotionEffectType.ABSORPTION, 80, 1, true, true, true), true);
                ally.setAbsorptionAmount(Math.max(ally.getAbsorptionAmount(), 8.0));
                double maxHp = ally.getAttribute(Attribute.MAX_HEALTH) != null
                        ? ally.getAttribute(Attribute.MAX_HEALTH).getValue() : ally.getMaxHealth();
                if (ally.getHealth() < maxHp) {
                    double newHp = Math.min(maxHp, ally.getHealth() + 2.0); // +2 HP исцеления!
                    ally.setHealth(newHp);
                    w.spawnParticle(Particle.HEART, ally.getLocation().add(0, 2, 0), 4);
                }
                w.spawnParticle(Particle.HAPPY_VILLAGER, ally.getLocation().add(0, 0.5, 0), 12);
                alliesAffected++;
            }
        }
        for (Entity en : w.getNearbyEntities(c, 10.0, 6.0, 10.0)) {
            if (en instanceof Enemy enemy && en.isValid()) {
                enemy.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 60, 0, true, true, true), true);
            }
        }
        return alliesAffected;
    }

    // ==================== ОБЩИЙ ТИК (каждые 10 тиков = 0.5 с) ====================

    public void tickMagic() {
        long now = System.currentTimeMillis();

        // 1. Духи Природы (30 с, радиус 5, КД 2 мин, спокойный шаг работы 1,5 с)
        for (UUID ownerId : List.copyOf(spirits.keySet())) {
            SpiritSession s = spirits.get(ownerId);
            if (s == null) continue;
            if (now >= s.endAt) {
                endSpirit(ownerId); // также сразу скрывает бар через updateBossBars внутри endSpirit
                Player owner = Bukkit.getPlayer(ownerId);
                if (owner != null && owner.isOnline()) {
                    owner.sendActionBar(Util.mm("<gray>Дух Природы вернулся в лес... (перезарядка 2 мин)</gray>"));
                }
                continue;
            }
            // мягкое спокойное парение духа вокруг точки призыва
            if (s.entity != null && s.entity.isValid() && s.center.getWorld() != null) {
                double phase = now / 1300.0;
                Location orbit = s.center.clone().add(Math.cos(phase) * 1.2, 1.7 + Math.sin(phase * 2.0) * 0.2, Math.sin(phase) * 1.2);
                if (orbit.getWorld() != null && orbit.getWorld().isChunkLoaded(((int) orbit.getX()) >> 4, ((int) orbit.getZ()) >> 4)) {
                    s.entity.teleport(orbit);
                    s.entity.getWorld().spawnParticle(Particle.END_ROD, orbit, 1);
                }
            }
            if (now - s.lastWorkAt >= SPIRIT_WORK_INTERVAL_MS) {
                s.lastWorkAt = now;
                if (s.harvestTurn) {
                    spiritPlantAround(s.center, s.owner);
                    s.harvestTurn = false;
                } else {
                    spiritHarvestAround(s.center);
                    s.harvestTurn = true;
                }
            }
        }

        // 2. Активные ульты «Цветение» (15 с) и «Лес» (20 с) + BossBar прогресс
        for (UUID id : List.copyOf(bloomEnd.keySet())) {
            Long end = bloomEnd.get(id);
            if (end == null || now >= end) {
                bloomEnd.remove(id);
                bloomCenter.remove(id);
                bloomLastPulse.remove(id);
                Player p = Bukkit.getPlayer(id);
                if (p != null && p.isOnline()) {
                    p.sendActionBar(Util.mm("<#FF7EB6>«Цветение» завершилось — природа благодарит тебя!</#FF7EB6>"));
                }
                continue;
            }
            Player p = Bukkit.getPlayer(id);
            if (p != null && p.isOnline()) {
                bloomCenter.put(id, p.getLocation().clone());
                p.addPotionEffect(new PotionEffect(PotionEffectType.REGENERATION, 80, 1, true, true, true), true);
                Long last = bloomLastPulse.get(id);
                if (last == null || now - last >= 1000L) {
                    bloomLastPulse.put(id, now);
                    pulseBloomGrowth(p);
                    p.getWorld().spawnParticle(Particle.HAPPY_VILLAGER, p.getLocation().add(0, 1, 0), 20);
                    p.getWorld().spawnParticle(Particle.CHERRY_LEAVES, p.getLocation().add(0, 1.5, 0), 15);
                }
            }
        }

        for (UUID id : List.copyOf(forestEnd.keySet())) {
            Long end = forestEnd.get(id);
            if (end == null || now >= end) {
                forestEnd.remove(id);
                forestLastPulse.remove(id);
                Player p = Bukkit.getPlayer(id);
                if (p != null && p.isOnline()) {
                    // Мгновенно снимаем временную скорость ×2 / ×5 (симбиоз и прочие модификаторы не трогаются)
                    ab.refreshModifiers(p);
                    p.sendActionBar(Util.mm("<green>Ульта «Лес» завершена.</green>"));
                }
                continue;
            }
            Player p = Bukkit.getPlayer(id);
            if (p != null && p.isOnline()) {
                Long last = forestLastPulse.get(id);
                if (last == null || now - last >= 2000L) {
                    forestLastPulse.put(id, now);
                    pulseForest(p);
                }
            }
        }

        updateBossBars(now);

        // 3. L20 Аватар Природы: Регенерация I союзникам в ауре 15×15 + корона-ореол частиц
        for (Player av : Bukkit.getOnlinePlayers()) {
            if (!ab.hasAbility(av, 20)) continue;
            World w = av.getWorld();
            Location al = av.getLocation();
            for (Player ally : w.getPlayers()) {
                int dx = Math.abs(ally.getLocation().getBlockX() - al.getBlockX());
                int dz = Math.abs(ally.getLocation().getBlockZ() - al.getBlockZ());
                int dy = Math.abs(ally.getLocation().getBlockY() - al.getBlockY());
                if (dx <= 7 && dz <= 7 && dy <= 6) {
                    ally.addPotionEffect(new PotionEffect(PotionEffectType.REGENERATION, 80, 0, true, false, true), true);
                }
            }
            // уникальный живой ореол из лепестков и светлячков-корона над головой
            double phase = (now % 20000L) / 20000.0 * Math.PI * 2.0;
            for (int i = 0; i < 6; i++) {
                double a = phase + (i * Math.PI * 2.0 / 6.0);
                Location pl = new Location(w, al.getX() + Math.cos(a) * 1.25, al.getY() + 1.1, al.getZ() + Math.sin(a) * 1.25);
                w.spawnParticle(Particle.CHERRY_LEAVES, pl, 1);
            }
            w.spawnParticle(Particle.GLOW, al.add(0, 2.35, 0), 3);
        }

        // 4. L19 Природная регенерация — каждые 2 секунды вне боя (+2 HP на траве/листве, иначе +1 HP)
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (!ab.hasAbility(p, 19)) continue;
            PlayerProfile pr = plugin.getProfiles().get(p);
            if (now - pr.getLastRegenAt() >= 2000L) {
                applyNatureRegenNow(p);
            }
            // L14 Зелёный щит проверяется и пассивно при падении HP ниже 30%
            if (ab.hasAbility(p, 14)) checkGreenShield(p);
        }

        // L11 Мицелий → Ночное зрение 10 с (также в FarmingAbilities для быстроты)
    }

    /**
     * Единый менеджер боссбаров плагина:
     * — строго ОДИН объект BossBar на игрока (хранится в bossBars, никогда не перезаписывается новым без hide);
     * — обход включает И ключи bossBars (даже если карты активных эффектов уже очищены!);
     * — когда ни одно умение игрока не активно (now >= end), бар скрывается через p.hideBossBar(bar)
     *   и удаляется из bossBars, поэтому на экране и у клиента он исчезает полностью и без «сирот».
     */
    private void updateBossBars(long now) {
        Set<UUID> allIds = new HashSet<>();
        allIds.addAll(bossBars.keySet());
        allIds.addAll(spirits.keySet());
        allIds.addAll(bloomEnd.keySet());
        allIds.addAll(forestEnd.keySet());

        for (UUID id : allIds) {
            Player p = Bukkit.getPlayer(id);
            BossBar bar = bossBars.get(id);

            Long bloomUntil = bloomEnd.get(id);
            Long forestUntil = forestEnd.get(id);
            SpiritSession s = spirits.get(id);
            Long spiritUntil = (s != null) ? s.endAt : null;

            boolean bActive = bloomUntil != null && now < bloomUntil;
            boolean fActive = forestUntil != null && now < forestUntil;
            boolean sActive = spiritUntil != null && now < spiritUntil;

            if (p == null || !p.isOnline()) {
                bossBars.remove(id);
                if (bar != null) {
                    try { p.hideBossBar(bar); } catch (Throwable ignored) {}
                }
                continue;
            }

            if (!bActive && !fActive && !sActive) {
                bossBars.remove(id);
                if (bar != null) {
                    p.hideBossBar(bar);
                }
                continue;
            }

            String text;
            float prog;
            BossBar.Color col;
            if (fActive) {
                long left = Math.max(0L, forestUntil - now);
                float sec = (float) (left / 1000.0);
                prog = (float) Math.max(0.02, Math.min(1.0, left / (double) FOREST_DURATION_MS));
                text = String.format(java.util.Locale.ROOT, "<green>❖ Ульта «Лес» ❖</green> <white>%.1f с • ×2 бег • ×5 плавание</white>", sec);
                col = BossBar.Color.GREEN;
            } else if (bActive) {
                long left = Math.max(0L, bloomUntil - now);
                float sec = (float) (left / 1000.0);
                prog = (float) Math.max(0.02, Math.min(1.0, left / 15_000.0));
                text = String.format(java.util.Locale.ROOT, "<#FF7EB6>✿ Цветение ✿</#FF7EB6> <white>Осталось %.1f с</white> <#FF7EB6>• Рост ×3</#FF7EB6>", sec);
                col = BossBar.Color.PINK;
            } else {
                long left = Math.max(0L, spiritUntil - now);
                float sec = (float) (left / 1000.0);
                prog = (float) Math.max(0.02, Math.min(1.0, left / (double) SPIRIT_DURATION_MS));
                text = String.format(java.util.Locale.ROOT, "<green>✦ Дух Природы ✦</green> <white>Осталось %.1f с</white>", sec);
                col = BossBar.Color.GREEN;
            }

            boolean created = false;
            if (bar == null) {
                bar = BossBar.bossBar(Util.mm(text), prog, col, BossBar.Overlay.PROGRESS);
                bossBars.put(id, bar);
                created = true;
            }
            bar.name(Util.mm(text));
            bar.color(col);
            bar.progress(Math.max(0.0f, Math.min(1.0f, prog)));
            if (created || !isBarShownTo(p, bar)) {
                p.showBossBar(bar);
            }
        }
    }

    private boolean isBarShownTo(Player p, BossBar bar) {
        if (p == null || bar == null) return false;
        try {
            Iterable<? extends BossBar> active = p.activeBossBars();
            if (active != null) {
                for (BossBar b : active) {
                    if (bar == b || bar.equals(b)) return true;
                }
            }
        } catch (Throwable ignored) {}
        return false;
    }

    /** Для интеграционного харнесса: сколько боссбаров сейчас отслеживается плагином и есть ли бар у игрока. */
    public int trackedBossBarCount() { return bossBars.size(); }

    public boolean hasTrackedBossBar(UUID id) { return bossBars.containsKey(id); }

    public void refreshBossBarsNow() { updateBossBars(System.currentTimeMillis()); }

    public void clearPlayerActives(Player p, boolean quitting) {
        if (p == null) return;
        UUID id = p.getUniqueId();
        SpiritSession s = spirits.remove(id);
        if (s != null && s.entity != null && s.entity.isValid()) {
            try {
                s.entity.getWorld().spawnParticle(Particle.CLOUD, s.entity.getLocation(), 12);
            } catch (Throwable ignored) {}
            s.entity.remove();
        }
        bloomEnd.remove(id);
        bloomCenter.remove(id);
        bloomLastPulse.remove(id);
        forestEnd.remove(id);
        forestLastPulse.remove(id);
        BossBar bb = bossBars.remove(id);
        if (bb != null) {
            try { p.hideBossBar(bb); } catch (Throwable ignored) {}
        }
        // Подстраховка: снять и временные модификаторы скорости ульты «Лес» прямо при очистке активностей игрока
        try { ab.removeAllModifiers(p); } catch (Throwable ignored) {}
        internalPotion.remove(id);
    }

    /** Полная очистка временных сущностей/лиан/боссбаров при выключении сервера. */
    public void cleanupAllOnDisable() {
        for (UUID id : List.copyOf(spirits.keySet())) {
            endSpirit(id);
        }
        spirits.clear();
        // Прячем все наши бары у всех онлайн-игроков (и любые ранее показанные объекты из карты), затем очищаем карты
        Set<BossBar> allBars = new HashSet<>(bossBars.values());
        bossBars.clear();
        bloomEnd.clear();
        bloomCenter.clear();
        bloomLastPulse.clear();
        forestEnd.clear();
        forestLastPulse.clear();
        spiritHarvestedAt.clear();
        internalPotion.clear();
        pendingPoisonHalve.clear();
        for (Player p : Bukkit.getOnlinePlayers()) {
            for (BossBar bar : allBars) {
                try { p.hideBossBar(bar); } catch (Throwable ignored) {}
            }
        }
        // временные лианы «Зелёного щита», если сервер выключили в первые 3 секунды их жизни
        for (Map.Entry<String, BlockData> en : List.copyOf(tempVinesOriginal.entrySet())) {
            try {
                String[] parts = en.getKey().split("\\|");
                World vw = Bukkit.getWorld(UUID.fromString(parts[0]));
                if (vw == null) continue;
                Block vb = vw.getBlockAt(Integer.parseInt(parts[1]), Integer.parseInt(parts[2]), Integer.parseInt(parts[3]));
                if (vb.getType() == Material.VINE) vb.setBlockData(en.getValue(), false);
            } catch (Throwable ignored) {}
        }
        tempVinesOriginal.clear();

        // подстраховка на случай рестарта во время активного духа
        for (World w : Bukkit.getWorlds()) {
            for (Allay al : w.getEntitiesByClass(Allay.class)) {
                if (al.getPersistentDataContainer().has(plugin.key("spirit"), PersistentDataType.STRING)) {
                    al.remove();
                }
            }
        }
    }
}
