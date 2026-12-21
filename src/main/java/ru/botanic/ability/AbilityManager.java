package ru.botanic.ability;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import ru.botanic.RPGPlugin;
import ru.botanic.Util;
import ru.botanic.items.BotanicItemType;
import ru.botanic.model.Progression;
import ru.botanic.profile.PlayerProfile;

import java.util.List;
import java.util.Random;

public class AbilityManager implements Listener {
    public static final String CD_SPIRIT = "spirit";
    public static final String CD_BLOOM = "bloom";
    public static final String CD_FOREST = "forest";
    public static final String CD_SHIELD = "green_shield";
    public static final String CD_SPHERE = "sphere";

    private final RPGPlugin plugin;
    private final FarmingAbilities farm;
    private final NatureMagicAbilities magic;
    private Random rng = new Random();

    private final NamespacedKey modQuickHands;
    private final NamespacedKey modSymHealth;
    private final NamespacedKey modSymSpeed;
    private final NamespacedKey modSymDamage;
    private final NamespacedKey modSymAttackSpeed;

    public AbilityManager(RPGPlugin plugin) {
        this.plugin = plugin;
        this.farm = new FarmingAbilities(plugin, this);
        this.magic = new NatureMagicAbilities(plugin, this);
        this.modQuickHands = plugin.key("quick_hands_speed");
        this.modSymHealth = plugin.key("symbiosis_health");
        this.modSymSpeed = plugin.key("symbiosis_speed");
        this.modSymDamage = plugin.key("symbiosis_damage");
        this.modSymAttackSpeed = plugin.key("symbiosis_attack_speed");
    }

    public FarmingAbilities farm() { return farm; }
    public NatureMagicAbilities magic() { return magic; }

    public Random getRng() { return rng; }
    public void setRng(Random rng) { this.rng = (rng != null ? rng : new Random()); }

    public boolean isBotanic(Player p) {
        return p != null && plugin.getProfiles().get(p).isBotanic();
    }

    public boolean hasAbility(Player p, int level) {
        if (p == null) return false;
        PlayerProfile pr = plugin.getProfiles().get(p);
        return pr.isBotanic() && pr.getLevel() >= level;
    }

    public boolean isOnCooldown(Player p, String key) {
        return plugin.getProfiles().get(p).getCooldownRemaining(key) > 0L;
    }

    public long cooldownRemaining(Player p, String key) {
        return plugin.getProfiles().get(p).getCooldownRemaining(key);
    }

    public void startCooldown(Player p, String key, long durationMillis) {
        plugin.getProfiles().get(p).startCooldown(key, durationMillis);
    }

    public void clearCooldown(Player p, String key) {
        plugin.getProfiles().get(p).clearCooldown(key);
    }

    /** Периодический вызов раз в 10 тиков (0.5 сек) из главной задачи плагина. */
    public void tick() {
        farm.tickFarming();
        magic.tickMagic();
        for (Player p : Bukkit.getOnlinePlayers()) {
            updateModifiers(p);
        }
    }

    public void refreshModifiers(Player p) {
        updateModifiers(p);
    }

    private void updateModifiers(Player p) {
        if (p == null || !p.isOnline()) return;

        // L8 «Быстрые руки» — +10% к скорости ломания блоков (работа с землёй и урожаем)
        AttributeInstance breakAttr = p.getAttribute(Attribute.BLOCK_BREAK_SPEED);
        if (breakAttr != null) {
            double amount = hasAbility(p, 8) ? Math.max(0.05, breakAttr.getBaseValue()) * 0.10 : 0.0;
            applyModifierIfNeeded(breakAttr, modQuickHands, amount);
        }

        // L16 «Симбиоз» — +10% ко всем характеристикам при питомце рядом или активном духе
        boolean sym = hasAbility(p, 16) && magic.hasSymbiosisPetOrSpiritNearby(p);
        double hpAdd = 0, spdAdd = 0, dmgAdd = 0, aspdAdd = 0;
        if (sym) {
            AttributeInstance hp = p.getAttribute(Attribute.MAX_HEALTH);
            AttributeInstance sp = p.getAttribute(Attribute.MOVEMENT_SPEED);
            AttributeInstance dm = p.getAttribute(Attribute.ATTACK_DAMAGE);
            AttributeInstance as = p.getAttribute(Attribute.ATTACK_SPEED);
            if (hp != null) hpAdd = hp.getBaseValue() * 0.10;
            if (sp != null) spdAdd = sp.getBaseValue() * 0.10;
            if (dm != null) dmgAdd = dm.getBaseValue() * 0.10;
            if (as != null) aspdAdd = as.getBaseValue() * 0.10;
        }
        applyModifierIfNeeded(p.getAttribute(Attribute.MAX_HEALTH), modSymHealth, hpAdd);
        applyModifierIfNeeded(p.getAttribute(Attribute.MOVEMENT_SPEED), modSymSpeed, spdAdd);
        applyModifierIfNeeded(p.getAttribute(Attribute.ATTACK_DAMAGE), modSymDamage, dmgAdd);
        applyModifierIfNeeded(p.getAttribute(Attribute.ATTACK_SPEED), modSymAttackSpeed, aspdAdd);

        if (!sym) {
            // при снятии здоровья сверх максимума аккуратно ограничиваем HP
            AttributeInstance hp = p.getAttribute(Attribute.MAX_HEALTH);
            if (hp != null && p.getHealth() > hp.getValue()) {
                p.setHealth(Math.max(1.0, hp.getValue()));
            }
        }
    }

    private void applyModifierIfNeeded(AttributeInstance inst, NamespacedKey key, double amount) {
        if (inst == null) return;
        AttributeModifier found = null;
        for (AttributeModifier m : inst.getModifiers()) {
            if (m.getKey() != null && key.equals(m.getKey())) {
                found = m;
                break;
            }
        }
        if (amount == 0.0) {
            if (found != null) inst.removeModifier(found);
            return;
        }
        if (found == null || Math.abs(found.getAmount() - amount) > 1e-7) {
            if (found != null) inst.removeModifier(found);
            inst.addTransientModifier(new AttributeModifier(key, amount, AttributeModifier.Operation.ADD_NUMBER));
        }
    }

    public void clearPlayerAbilities(Player p, boolean quitting) {
        if (p == null) return;
        farm.clearTrackedByPlayer(p.getUniqueId(), quitting);
        magic.clearPlayerActives(p, quitting);
        removeAllModifiers(p);
        p.sendActionBar(Util.mm(""));
    }

    public void removeAllModifiers(Player p) {
        if (p == null) return;
        Attribute[] attrs = {Attribute.MAX_HEALTH, Attribute.MOVEMENT_SPEED, Attribute.ATTACK_DAMAGE,
                Attribute.ATTACK_SPEED, Attribute.BLOCK_BREAK_SPEED};
        NamespacedKey[] keys = {modSymHealth, modSymSpeed, modSymDamage, modSymAttackSpeed, modQuickHands};
        for (int i = 0; i < attrs.length; i++) {
            AttributeInstance inst = p.getAttribute(attrs[i]);
            if (inst == null) continue;
            for (AttributeModifier m : List.copyOf(inst.getModifiers())) {
                if (m.getKey() != null && keys[i].equals(m.getKey())) {
                    inst.removeModifier(m);
                }
            }
        }
    }

    /** Единая точка запуска активных умений (используют и команды, и GUI-кнопки). */
    public boolean castNamed(Player p, String rawName) {
        if (p == null || rawName == null) return false;
        String n = rawName.toLowerCase();
        switch (n) {
            case "spirit", "dusha", "summon" -> { return magic.summonSpirit(p); }
            case "bloom", "cvetenie", "flowering" -> { return magic.activateBloom(p); }
            case "forest", "les", "лес" -> { return magic.activateForest(p); }
            default -> {
                p.sendMessage(Util.mm("<yellow>Доступные умения для призыва: <green>spirit</green>, "
                        + "<pink>bloom</pink> (Цветение), <green>forest</green> («Лес»).</yellow>"));
                return false;
            }
        }
    }

    /**
     * Единый обработчик ПКМ основной рукой (приоритет HIGH, ignoreCancelled=true).
     * Благодаря одному роутеру инструменты и способности не мешают друг другу!
     */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPlayerInteract(PlayerInteractEvent e) {
        Player p = e.getPlayer();

        // 0. Сфера Природы (в основной ИЛИ второй руке!) + Shift + ПКМ → мгновенный рост (L20).
        // Проверяем ДО фильтра руки, чтобы Сфера работала и во второй руке (кулдаун 2 с исключает дубль).
        if (p.isSneaking() && e.getAction().isRightClick() && hasAbility(p, 20)) {
            boolean sphereInMain = plugin.getItems().typeOf(p.getInventory().getItemInMainHand()) == BotanicItemType.NATURE_SPHERE;
            boolean sphereInOff = plugin.getItems().typeOf(p.getInventory().getItemInOffHand()) == BotanicItemType.NATURE_SPHERE;
            boolean sphereIsThis = plugin.getItems().typeOf(e.getItem()) == BotanicItemType.NATURE_SPHERE;
            if (sphereInMain || sphereInOff || sphereIsThis) {
                // Сфера работает, если она хотя бы в одной руке, а эта рука пустая или тоже со Сферой
                ItemStack here = e.getHand() == EquipmentSlot.OFF_HAND
                        ? p.getInventory().getItemInOffHand() : p.getInventory().getItemInMainHand();
                BotanicItemType hereType = plugin.getItems().typeOf(here);
                if (hereType == null || hereType == BotanicItemType.NATURE_SPHERE) {
                    e.setCancelled(true);
                    farm.activateNatureSphere(p);
                    return;
                }
            }
        }

        if (e.getHand() != EquipmentSlot.HAND) return;

        // 1. Классовые предметы — строгая проверка владельца и уровня (дублирует ClassItemGuard)
        BotanicItemType itemType = plugin.getItems().typeOf(e.getItem());
        if (itemType != null) {
            if (!plugin.getItems().canUse(p, itemType)) {
                e.setCancelled(true);
                plugin.getGuard().deny(p, itemType);
                return;
            }
            switch (itemType) {
                case COMPOST -> {
                    if (e.getAction().isRightClick()) {
                        e.setCancelled(true);
                        farm.processCompost(p);
                    }
                    return;
                }
                case HOE_2 -> {
                    if (e.getAction() == org.bukkit.event.block.Action.RIGHT_CLICK_BLOCK
                            && e.getClickedBlock() != null && !p.isSneaking()) {
                        e.setCancelled(true);
                        farm.useHoe2(p, e.getClickedBlock(), e.getBlockFace());
                    }
                    return;
                }
                case AXE_2 -> {
                    if (e.getAction() == org.bukkit.event.block.Action.RIGHT_CLICK_BLOCK
                            && e.getClickedBlock() != null && !p.isSneaking()) {
                        Block blk = e.getClickedBlock();
                        try {
                            if (org.bukkit.Tag.SAPLINGS.isTagged(blk.getType()) || blk.getType() == Material.AZALEA
                                    || blk.getType() == Material.FLOWERING_AZALEA || blk.getType().name().endsWith("PROPAGULE")) {
                                e.setCancelled(true);
                                magic.growSaplingWithAxe2(p, blk);
                            }
                        } catch (Throwable ignored) {
                            if (blk.getType().name().endsWith("_SAPLING")) {
                                e.setCancelled(true);
                                magic.growSaplingWithAxe2(p, blk);
                            }
                        }
                    }
                    return;
                }
                case NATURE_SPHERE -> {
                    if (e.getAction().isRightClick()) {
                        e.setCancelled(true);
                        if (p.isSneaking()) {
                            farm.activateNatureSphere(p);
                        } else {
                            magic.activateForest(p);
                        }
                    }
                    return;
                }
                default -> { }
            }
        }

        // L15 «Цветение» (ульта): Shift+ПКМ — когда Сфера Природы или Компост НЕ в руке.
        // (Не мешаем посадке семян на грядку приседом.)
        if (p.isSneaking() && e.getAction().isRightClick() && hasAbility(p, 15)) {
            ItemStack heldMain = p.getInventory().getItemInMainHand();
            boolean plantOnFarm = e.getClickedBlock() != null
                    && e.getClickedBlock().getType() == Material.FARMLAND
                    && heldMain != null && isSeedLike(heldMain.getType());
            if (!plantOnFarm) {
                e.setCancelled(true);
                magic.activateBloom(p);
                return;
            }
        }

        // 2. L12 «Удобрение-мастер»: костная мука на цепочку из 4 культур (цель + 3 ближайшие)
        if (e.getAction() == org.bukkit.event.block.Action.RIGHT_CLICK_BLOCK
                && e.getItem() != null && e.getItem().getType() == Material.BONE_MEAL
                && e.getClickedBlock() != null && hasAbility(p, 12)) {
            Block clicked = e.getClickedBlock();
            if (farm.hasFertilizableNear(clicked)) {
                e.setCancelled(true);
                farm.applyBoneMealChain(p, clicked);
            }
            return;
        }

        // 3. L6 «Пчелиный друг» — бонусный мёд стеклянной бутылочкой
        if (e.getAction() == org.bukkit.event.block.Action.RIGHT_CLICK_BLOCK
                && e.getClickedBlock() != null && hasAbility(p, 6)) {
            ItemStack held = p.getInventory().getItemInMainHand();
            if (held != null && held.getType() == Material.GLASS_BOTTLE) {
                farm.tryBeehiveBonus(p, e.getClickedBlock());
            }
        }

        // 4. L8 «Быстрые руки»: мгновенный сбор и пересадка ПКМ по зрелому посеву (не приседая)
        if (e.getAction() == org.bukkit.event.block.Action.RIGHT_CLICK_BLOCK
                && e.getClickedBlock() != null && hasAbility(p, 8) && !p.isSneaking()) {
            Block blk = e.getClickedBlock();
            // не перехватываем ПКМ мотыгой по земле, если клик пришёлся не по зрелой культуре
            if (farm.isMatureCropBlock(blk)) {
                e.setCancelled(true);
                farm.fastHarvestReplant(p, blk);
                return;
            }
        }

        // 5. L4 «Корневое чутьё»: ПКМ по грядке (не приседая) подсвечивает зрелые посевы
        if (e.getAction() == org.bukkit.event.block.Action.RIGHT_CLICK_BLOCK
                && e.getClickedBlock() != null && hasAbility(p, 4) && !p.isSneaking()) {
            if (e.getClickedBlock().getType() == Material.FARMLAND) {
                farm.useRootSense(p, e.getClickedBlock());
            }
        }

        // 6. L11 «Грибной шёпот»: ПКМ по маленькому грибу мгновенно выращивает огромный
        if (e.getAction() == org.bukkit.event.block.Action.RIGHT_CLICK_BLOCK
                && e.getClickedBlock() != null && hasAbility(p, 11) && !p.isSneaking()) {
            Material mt = e.getClickedBlock().getType();
            if (mt == Material.RED_MUSHROOM || mt == Material.BROWN_MUSHROOM) {
                // если в руке обычная костная мука — тоже мгновенно бесплатно растим!
                e.setCancelled(true);
                magic.growHugeMushroom(p, e.getClickedBlock());
            }
        }

        // 7. L18 «Мастер-садовник» (гидропоника) — ручная посадка на любой блок
        if (e.getAction() == org.bukkit.event.block.Action.RIGHT_CLICK_BLOCK
                && e.getClickedBlock() != null && hasAbility(p, 18) && !p.isSneaking()) {
            farm.tryHydroponicPlant(p, e.getClickedBlock(), e.getBlockFace(), e);
        }
    }

    private boolean isSeedLike(Material m) {
        return m == Material.WHEAT_SEEDS || m == Material.CARROT || m == Material.POTATO || m == Material.BEETROOT_SEEDS;
    }

    public boolean hasAbilityAtLevelOrLessXp(Player p, int level) {
        return isBotanic(p) && plugin.getProfiles().get(p).getXp() >= Progression.thresholdOfLevel(level);
    }
}
