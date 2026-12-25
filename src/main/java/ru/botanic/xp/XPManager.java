package ru.botanic.xp;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.block.data.Ageable;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Animals;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Enemy;
import org.bukkit.entity.Fish;
import org.bukkit.entity.Player;
import org.bukkit.entity.Squid;
import org.bukkit.entity.Tameable;
import org.bukkit.entity.Villager;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityBreedEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.player.PlayerFishEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import ru.botanic.RPGPlugin;
import ru.botanic.Util;
import ru.botanic.items.BotanicItemType;
import ru.botanic.model.AbilityCatalog;
import ru.botanic.model.Progression;
import ru.botanic.profile.PlayerProfile;

import java.time.Duration;
import java.time.LocalDate;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

public class XPManager implements Listener {
    public static final int[] THRESHOLDS = Progression.THRESHOLDS;

    /** Материалы культур, посев и созревание которых учитываются в фермерстве Ботаника. */
    public static final Set<Material> CROP_BLOCKS = EnumSet.of(
            Material.WHEAT, Material.CARROTS, Material.POTATOES, Material.BEETROOTS,
            Material.NETHER_WART, Material.COCOA, Material.SWEET_BERRY_BUSH,
            Material.MELON_STEM, Material.PUMPKIN_STEM
    );

    /** Основные посевы с плоской грядки (для семян/посадки). */
    public static final Set<Material> BASIC_CROPS = EnumSet.of(
            Material.WHEAT, Material.CARROTS, Material.POTATOES, Material.BEETROOTS
    );

    private static final Set<EntityType> NEUTRAL_TYPES = EnumSet.of(
            EntityType.BEE, EntityType.WOLF, EntityType.PIGLIN, EntityType.ZOMBIFIED_PIGLIN,
            EntityType.ENDERMAN, EntityType.IRON_GOLEM, EntityType.POLAR_BEAR,
            EntityType.LLAMA, EntityType.TRADER_LLAMA
    );

    private final RPGPlugin plugin;

    public XPManager(RPGPlugin plugin) {
        this.plugin = plugin;
    }

    public static int levelForXp(long xp) { return Progression.levelForXp(xp); }

    private long dailyLimit() {
        return Math.max(0L, plugin.getConfig().getLong("xp.daily-limit", 4500L));
    }

    public String dailyProgress(PlayerProfile profile) {
        long today = LocalDate.now().toEpochDay();
        return "<gray>Сегодня • <gold>" + Util.fmtNum(profile.earnedOn(today)) + " / "
                + Util.fmtNum(dailyLimit()) + " XP</gold> <gray>• Сброс в 00:00</gray>";
    }

    public long harvestXp() { return plugin.getConfig().getLong("xp.harvest", 10); }
    public long plantXp() { return plugin.getConfig().getLong("xp.plant", 4); }
    public long passiveXp() { return plugin.getConfig().getLong("xp.passive", 5); }
    public long fishXp() { return plugin.getConfig().getLong("xp.fishing", 10); }
    public long breedXp() { return plugin.getConfig().getLong("xp.breeding", 10); }
    public long playerKillXp() { return plugin.getConfig().getLong("xp.player-kill", 250); }
    public long hostileBaseXp() { return plugin.getConfig().getLong("xp.hostile-base", 30); }
    public long hostileDivisor() { return Math.max(1L, plugin.getConfig().getLong("xp.hostile-divisor", 3)); }
    public long hostileRewardXp() { return hostileBaseXp() / hostileDivisor(); }

    public boolean isBotanic(Player p) {
        return p != null && plugin.getProfiles().get(p).isBotanic();
    }

    public boolean hasAbility(Player p, int level) {
        return p != null && p.isOnline() && plugin.getProfiles().get(p).isBotanic()
                && plugin.getProfiles().get(p).getLevel() >= level;
    }

    /** Начисляет опыт выбранному классу (с порогами уровней 1–20, празднованием уровней и подарками ступеней). */
    public void addXp(Player p, long amount, String reason) {
        if (p == null || amount == 0 || plugin.getProfiles().get(p).getClassId() == null) return;
        PlayerProfile pr = plugin.getProfiles().get(p);
        int oldLvl = pr.getLevel();
        if (amount > 0) {
            long limit = dailyLimit();
            amount = pr.creditDailyXp(LocalDate.now().toEpochDay(), amount, limit);
            if (amount == 0) return;
            if (pr.earnedToday() == limit) {
                p.sendMessage(Util.mm("<gold>✦ Дневной лимит достигнут • " + Util.fmtNum(limit)
                        + " XP</gold> <gray>Опыт снова начисляется с 00:00 по времени сервера.</gray>"));
            }
        } else {
            // Spending or losing XP never replenishes the daily allowance.
            pr.setXp(pr.getXp() + amount);
        }
        int newLvl = pr.getLevel();

        plugin.getProfiles().syncClassPdc(p);

        if (amount > 0) {
            p.sendActionBar(Util.mm("<green><b>+" + fmtXpCompact(amount) + " XP</b></green>"
                    + (reason != null && !reason.isEmpty() ? " <gray>•</gray> <white>" + reason + "</white>" : "")
                    + " <dark_gray>|</dark_gray> <yellow>Ур. " + newLvl + "</yellow>"));
            try {
                p.getWorld().playSound(p.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.45f,
                        1.0f + (float) ((pr.getXp() % 7) * 0.07));
            } catch (Throwable ignored) {}
        }

        if (pr.isSwordsman()) {
            if (newLvl != oldLvl) {
                plugin.shadows().levelChanged(p, oldLvl);
                plugin.getProfiles().save(pr);
            }
        } else if (pr.isMage()) {
            if(newLvl > oldLvl) {
                p.sendMessage(Util.mm("<aqua>✦ Маг <gold>• Уровень " + newLvl + " <gray>• /rpg"));
                int passive=plugin.mage().rules().passiveLevel();
                if(oldLvl<passive && newLvl>=passive) p.sendMessage(Util.mm("<light_purple>✧ Открыто пассивное умение Поток маны"));
                for(var spell:ru.botanic.mage.Spell.values()) if(spell.level>oldLvl && spell.level<=newLvl)
                    p.sendMessage(Util.mm("<gold>✧ Открыто заклинание <white>"+spell.title));
                plugin.getProfiles().save(pr);
            }
        } else if (newLvl > oldLvl) {
            handleLevelUp(p, pr, oldLvl, newLvl, reason);
        }
    }

    public void setXp(Player p, long newXp, String reason) {
        if (p == null) return;
        PlayerProfile pr = plugin.getProfiles().get(p);
        int old = pr.getLevel();
        pr.setXp(Math.max(0L, newXp));
        if(pr.isMage() && pr.getLevel()<old) {
            plugin.mage().clear(p);
            if(pr.getSelectedSpell().level>pr.getLevel()) pr.setSelectedSpell(ru.botanic.mage.Spell.FIREFLY);
        }
        if (pr.isSwordsman()) {
            pr.shadow().clearRemainder();
            plugin.shadows().levelChanged(p, old);
        }
        plugin.getProfiles().syncClassPdc(p);
        plugin.getRecipes().syncForPlayer(p);
        plugin.getAbilities().refreshModifiers(p);
        plugin.getProfiles().save(pr);
    }

    private void handleLevelUp(Player p, PlayerProfile pr, int oldLvl, int newLvl, String lastReason) {
        boolean milestoneCrossed = false;
        for (int lvl = oldLvl + 1; lvl <= newLvl; lvl++) {
            if (Progression.isMilestone(lvl)) milestoneCrossed = true;
        }

        String titleColor = milestoneCrossed ? "<gradient:#FFD700:#B8FF6B>" : "<gradient:#B9FF8C:#4EE5A2>";
        try {
            p.showTitle(Title.title(
                    Util.mm(titleColor + (milestoneCrossed ? "★ " : "") + newLvl + " УРОВЕНЬ!</gradient>")
                            .decoration(TextDecoration.ITALIC, false),
                    Util.mm("<green>Класс Ботаник</green> <gray>•</gray> <white>" + AbilityCatalog.plainMilestoneName(newLvl) + "</white>"),
                    Title.Times.times(Duration.ofMillis(250), Duration.ofSeconds(2), Duration.ofMillis(600))));
        } catch (Throwable ignored) {}

        try {
            p.getWorld().playSound(p.getLocation(), milestoneCrossed ? Sound.UI_TOAST_CHALLENGE_COMPLETE : Sound.ENTITY_PLAYER_LEVELUP,
                    1.0f, 1.0f);
        } catch (Throwable ignored) {}
        try {
            Location pl = p.getLocation().add(0, 1.2, 0);
            p.getWorld().spawnParticle(Particle.HAPPY_VILLAGER, pl, 45);
            p.getWorld().spawnParticle(Particle.CHERRY_LEAVES, pl, 35);
            if (milestoneCrossed) p.getWorld().spawnParticle(Particle.TOTEM_OF_UNDYING, pl, 25);
        } catch (Throwable ignored) {}

        p.sendMessage(Component.text(" "));
        p.sendMessage(Util.mm("<green>✦</green><dark_green>━━━━━━━━━━</dark_green> <white><b>Новый уровень Ботаника!</b></white> <dark_green>━━━━━━━━━━</dark_green> <green>✦</green>"));
        p.sendMessage(Util.mm("<gray>Теперь твой уровень:</gray> <yellow><b>" + newLvl + "</b></yellow> <gray>из 20</gray>"));
        for (int lvl = oldLvl + 1; lvl <= newLvl; lvl++) {
            // Подарки ступеней — выдаются ровно один раз за историю профиля (не фармятся сбросом!)
            giveLevelGiftsOnce(p, pr, lvl);
        }
        p.sendMessage(Util.mm("<gray>Подробно о новых силах:</gray> <green>/rpg</green> <gray>→ «Умения»</gray>"));
        p.sendMessage(Component.text(" "));

        plugin.getRecipes().syncForPlayer(p);
        plugin.getAbilities().refreshModifiers(p);
        plugin.getProfiles().save(pr);
    }

    private void giveLevelGiftsOnce(Player p, PlayerProfile pr, int lvl) {
        String mark = "level_" + lvl;
        if (pr.getClaimedGifts().contains(mark)) return;
        boolean granted = false;
        switch (lvl) {
            case 5 -> {
                giveOrDrop(p, plugin.getItems().create(BotanicItemType.HOE_2, 1));
                granted = true;
            }
            case 10 -> {
                giveOrDrop(p, plugin.getItems().create(BotanicItemType.AXE_2, 1));
                granted = true;
            }
            case 15 -> {
                giveOrDrop(p, plugin.getItems().create(BotanicItemType.LIFE_JUICE, 2));
                giveOrDrop(p, plugin.getItems().create(BotanicItemType.HERBAL_SHIELD, 2));
                granted = true;
            }
            case 16 -> {
                giveOrDrop(p, plugin.getItems().create(BotanicItemType.HERBAL_FEED, 8));
                granted = true;
            }
            case 20 -> {
                giveOrDrop(p, plugin.getItems().create(BotanicItemType.NATURE_SPHERE, 1));
                granted = true;
            }
            default -> { }
        }
        if (granted) {
            pr.getClaimedGifts().add(mark);
            p.sendMessage(Util.mm("<light_purple>❖ Подарок ступени (" + lvl + " ур.) уже лежит в твоём инвентаре!</light_purple>"));
        }
    }

    public void giveOrDrop(Player p, ItemStack item) {
        if (item == null || item.getAmount() <= 0) return;
        var rest = p.getInventory().addItem(item);
        for (ItemStack left : rest.values()) {
            p.getWorld().dropItemNaturally(p.getLocation(), left);
        }
    }

    public static String fmtXpCompact(long amount) {
        return Util.fmtNum(amount);
    }

    public boolean isMatureCrop(Block block, BlockData data) {
        if (block == null) return false;
        BlockData bd = data != null ? data : block.getBlockData();
        return CROP_BLOCKS.contains(bd.getMaterial()) && bd instanceof Ageable a && a.getAge() >= a.getMaximumAge();
    }

    public boolean isCropMaterial(Material m) {
        return CROP_BLOCKS.contains(m);
    }

    /** Вызов при реальном/смоделированном сборе зрелой культуры. Возвращает true, если начислен опыт. */
    public boolean awardMatureHarvest(Player p, Block block, BlockData data) {
        if (p == null || !p.isOnline() || (!isBotanic(p) && !plugin.getProfiles().get(p).isSwordsman())) return false;
        if (!isMatureCrop(block, data)) return false;
        plugin.getProfiles().get(p).incHarvested(1L);
        cropXp(p, harvestXp(), "Сбор зрелого урожая");
        return true;
    }

    private void cropXp(Player p, long amount, String reason) {
        PlayerProfile pr = plugin.getProfiles().get(p);
        if (pr.isSwordsman()) amount = pr.shadow().crop(amount, Math.max(1, plugin.rules().integer("xp.crop-divisor")));
        addXp(p, amount, reason);
    }

    public boolean awardPlanting(Player p, Block cropBlock) {
        if (p == null || !p.isOnline() || (!isBotanic(p) && !plugin.getProfiles().get(p).isSwordsman())) return false;
        return tryPlantXpInternal(p, cropBlock, true);
    }

    public boolean tryPlantXpInternal(Player p, Block cropBlock, boolean countStat) {
        if (cropBlock == null || !isCropMaterial(cropBlock.getType())) return false;
        String key = Util.posKey(cropBlock);
        long now = System.currentTimeMillis();
        long cdSec = plugin.getConfig().getLong("plant-xp-cooldown-seconds", 30);
        Long prev = plantCooldowns.get(key);
        if (prev != null && now - prev < cdSec * 1000L) return false;
        plantCooldowns.put(key, now);
        if (countStat) plugin.getProfiles().get(p).incPlanted(1L);
        cropXp(p, plantXp(), "Посадка культуры");
        return true;
    }

    private final java.util.Map<String, Long> plantCooldowns = new java.util.HashMap<>();
    private final java.util.Map<java.util.UUID, Long> lastMobXpAt = new java.util.HashMap<>();

    public boolean isPassiveMob(Entity e) {
        if (e == null) return false;
        if (e instanceof Tameable t && t.isTamed()) return false;
        if (e instanceof Enemy) return false;
        if (e instanceof Animals) return true;
        if (e instanceof Villager) return true;
        if (e instanceof Squid) return true;
        if (e instanceof Fish) return true;
        return false;
    }

    public boolean isNeutralMob(Entity e) {
        if (NEUTRAL_TYPES.contains(e.getType())) {
            if (e instanceof Tameable t && t.isTamed()) return false;
            return true;
        }
        return false;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onEntityDeath(EntityDeathEvent e) {
        if (e.getEntity() instanceof Player victim) {
            Player killer = victim.getKiller();
            if (killer != null && killer.getUniqueId() != victim.getUniqueId() && hasAbility(killer, 1)) {
                addXp(killer, playerKillXp(), "Победа над игроком");
            }
            return;
        }
        org.bukkit.entity.LivingEntity entity = e.getEntity();
        Player killer = entity.getKiller();
        if (killer == null || !hasAbility(killer, 1)) return;
        // Не даём опыт за убийство своих/чужих прирученных питомцев (анти-эксплойт)
        if (entity instanceof Tameable t && t.isTamed()) return;
        // Мягкий анти-спам: опыт за убийство мобов — не чаще ~1 раза в секунду на игрока.
        long now = System.currentTimeMillis();
        Long lastMobXp = lastMobXpAt.get(killer.getUniqueId());
        if (lastMobXp != null && now - lastMobXp < 1000L) return;
        lastMobXpAt.put(killer.getUniqueId(), now);

        plugin.getProfiles().get(killer).incMobKills(1L);
        if (isNeutralMob(entity) || (entity instanceof Enemy)) {
            addXp(killer, hostileRewardXp(), "Враг/нейтрал (" + hostileBaseXp() + "÷" + hostileDivisor() + ")");
        } else if (isPassiveMob(entity)) {
            addXp(killer, passiveXp(), "Мирный моб");
        } else {
            addXp(killer, hostileRewardXp(), "Враг/нейтрал (" + hostileBaseXp() + "÷" + hostileDivisor() + ")");
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onFish(PlayerFishEvent e) {
        if (e.getState() != PlayerFishEvent.State.CAUGHT_FISH && e.getState() != PlayerFishEvent.State.CAUGHT_ENTITY) {
            return;
        }
        if (hasAbility(e.getPlayer(), 1)) {
            addXp(e.getPlayer(), fishXp(), "Улов рыбалки");
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBreed(EntityBreedEvent e) {
        Player breeder = null;
        if (e.getBreeder() instanceof Player bp) breeder = bp;
        if (breeder == null && e.getEntity() instanceof Player p2) breeder = p2;
        if (breeder != null && hasAbility(breeder, 1)) {
            addXp(breeder, breedXp(), "Разведение животных");
        }
    }

}
