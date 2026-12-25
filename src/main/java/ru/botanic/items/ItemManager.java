package ru.botanic.items;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Color;
import org.bukkit.Material;
import static ru.botanic.model.AbilityCatalog.setting;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerItemConsumeEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.PotionMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.potion.PotionType;
import ru.botanic.RPGPlugin;
import ru.botanic.Util;
import ru.botanic.profile.PlayerProfile;

import java.util.ArrayList;
import java.util.List;

public class ItemManager implements Listener {
    private final RPGPlugin plugin;

    // Параметры эффектов (точные значения — единый источник для механики и лора).
    public static final int LIFE_JUICE_REGEN_DURATION = 200;   // 10 секунд
    public static final int LIFE_JUICE_REGEN_AMPLIFIER = 1;    // уровень II
    public static final int LIFE_JUICE_SATURATION_DURATION = 40; // 2 секунды насыщения (полная сытость)
    public static final int LIFE_JUICE_SATURATION_AMPLIFIER = 0; // уровень I

    public static final int SHIELD_ABSORPTION_DURATION = 600;  // 30 секунд
    public static final int SHIELD_ABSORPTION_AMPLIFIER = 1;   // Поглощение II = 8 HP = 4 сердца!

    public ItemManager(RPGPlugin plugin) {
        this.plugin = plugin;
    }

    public ItemStack create(BotanicItemType type) {
        return create(type, 1);
    }

    public ItemStack create(BotanicItemType type, int amount) {
        ItemStack stack = new ItemStack(type.getMaterial(), Math.max(1, amount));
        ItemMeta meta = stack.getItemMeta();
        if (meta == null) return stack;

        List<String> lore = new ArrayList<>();
        switch (type) {
            case HOE_2 -> {
                meta.displayName(Util.mm("<gradient:#7CFF8A:#2EFFA8><b>Мотыга ×2 Хранителя</b></gradient>").decoration(TextDecoration.ITALIC, false));
                lore.add("");
                lore.add("<gray>Искусный инструмент хранителя грядок.</gray>");
                lore.add("");
                lore.add("<white>✦ <green>Сбор ×2:</green> вдвое больше урожая!</white>");
                lore.add("<gray>   Удвоенные выпавшие ресурсы с посевов.</gray>");
                lore.add("<white>✦ <green>Охват 3×3:</green> ПКМ по земле — вспахивает</white>");
                lore.add("<gray>   сразу 9 грядок (зона 3×3), ПКМ по зрелой</gray>");
                lore.add("<gray>   культуре — сбор и пересадка зоны 3×3!</gray>");
                lore.add("<gray>   Работает только в руках Хранителя ур. 5+!</gray>");
            }
            case AXE_2 -> {
                meta.displayName(Util.mm("<gradient:#9BFF6B:#FFE066><b>Топор ×2 Природы</b></gradient>").decoration(TextDecoration.ITALIC, false));
                lore.add("");
                lore.add("<gray>Гроза леса и садовый молоток удачи.</gray>");
                lore.add("");
                lore.add("<white>✦ <yellow>Древесина ×2:</yellow> при рубке брёвен этим</white>");
                lore.add("<white>   топором выпадает <gold>в 2 раза больше</gold>!</white>");
                lore.add("<white>✦ <green>Рост мгновенный:</green> ПКМ топором по</white>");
                lore.add("<gray>   саженцу мгновенно выращивает дерево!</gray>");
                lore.add("<gray>   (расходует 3 прочности; не съедает</gray>");
                lore.add("<gray>    саженец, если места недостаточно).</gray>");
            }
            case NATURE_SPHERE -> {
                meta.displayName(Util.mm("<gradient:#38F9D7:#B5FF6B><b>Сфера Природы</b></gradient>").decoration(TextDecoration.ITALIC, false));
                lore.add("");
                lore.add("<gray>Легендарное сердце живого леса.</gray>");
                lore.add("");
                lore.add("<white>✦ <green>Мгновенный рост:</green> возьми Сферу</white>");
                lore.add("<white>   в любую руку и нажми <yellow>Shift+ПКМ</yellow>:</white>");
                lore.add("<white>   пшеница и овощи в радиусе <yellow>"+setting("sphere.radius")+" блоков</yellow></white>");
                lore.add("<white>   сразу становятся зрелыми!</white>");
                lore.add("<green>   Перезарядка "+setting("sphere.cooldown-seconds")+" с</green>");
                lore.add("<#FF7EB6>✦ Ульта «Лес» (ПКМ без Shift, "+setting("forest.duration-seconds")+" с):</#FF7EB6>");
                lore.add("<#FF7EB6>   щиты, лечение и замедление (КД "+setting("forest.cooldown-seconds")+" с).</#FF7EB6>");
                lore.add("<aqua>   Скорость: ×2 бег • ×5 плавание!</aqua>");
            }
            case COMPOST -> {
                meta.displayName(Util.mm("<gradient:#B5FF70:#6BDB4B><b>Компостер-самоучка</b></gradient>").decoration(TextDecoration.ITALIC, false));
                lore.add("");
                lore.add("<gray>Компостер не нужен — химия духа природы!</gray>");
                lore.add("");
                lore.add("<white>✦ <green>ПКМ с компостом в руке:</green> брожение</white>");
                lore.add("<white>   в руках за мгновение даёт:</white>");
                lore.add("<yellow>   → 1 костная мука сразу в инвентарь</yellow>");
                lore.add("<green>   → 10% шанс на +1 дополнительную!</green>");
                lore.add("<gray>   (крафт: 4 гнилой плоти + 4 любых листвы)</gray>");
            }
            case LIFE_JUICE -> {
                PotionMeta pm = (PotionMeta) meta;
                pm.setBasePotionType(PotionType.WATER);
                pm.setColor(Color.fromRGB(255, 92, 138));
                meta.setMaxStackSize(16);
                meta.displayName(Util.mm("<gradient:#FF6B9D:#FFC371><b>Сок жизни</b></gradient>").decoration(TextDecoration.ITALIC, false));
                lore.add("");
                lore.add("<gray>Живой нектар ягод и солнечной росы.</gray>");
                lore.add("");
                lore.add("<white>• Выпей (ПКМ):</white>");
                lore.add("<#FF7EB6>  ✦ Регенерация II на 10 секунд</#FF7EB6>");
                lore.add("<gold>  ✦ Насыщение на 2 секунды</gold>");
                lore.add("<gray>    (полная сытость — шкала голода!)</gray>");
            }
            case HERBAL_SHIELD -> {
                PotionMeta pm = (PotionMeta) meta;
                pm.setBasePotionType(PotionType.WATER);
                pm.setColor(Color.fromRGB(0, 230, 118));
                meta.setMaxStackSize(16);
                meta.displayName(Util.mm("<gradient:#00E676:#A8FFB2><b>Травяной щит</b></gradient>").decoration(TextDecoration.ITALIC, false));
                lore.add("");
                lore.add("<gray>Купол из мха, воска и живых корней.</gray>");
                lore.add("");
                lore.add("<white>• Выпей (ПКМ):</white>");
                lore.add("<green>  ✦ Поглощение II — щит <yellow>4 сердца (8 HP)</yellow></green>");
                lore.add("<green>  ✦ Длительность щита: <yellow>30 секунд</yellow></green>");
            }
            case HERBAL_FEED -> {
                meta.displayName(Util.mm("<gradient:#D4FF70:#5CE88A><b>Травяной корм</b></gradient>").decoration(TextDecoration.ITALIC, false));
                lore.add("");
                lore.add("<gray>Тёплая смесь зерна, яблока и душистых трав.</gray>");
                lore.add("");
                lore.add("<white>✦ <yellow>ПКМ по волку или кошке:</yellow> питомец</white>");
                lore.add("<white>   мгновенно приручается к тебе (100%)!</white>");
                lore.add("<green>   Также исцеляет его на 10 HP.</green>");
                lore.add("<gray>✦ Твой питомец рядом включает Симбиоз</gray>");
                lore.add("<gray>  (+10% ко всем характеристикам) с ур. 16.</gray>");
            }
        }

        lore.add("");
        lore.add("<red><b>✦ Только Ботаник</b></red> <gray>•</gray> <yellow>Мин. уровень: "
                + type.getMinLevel() + "</yellow>");
        meta.setItemModel(TwixModels.key("botanic/" + type.getId()));
        meta.lore(loreToComponents(lore));
        meta.getPersistentDataContainer().set(plugin.key("botanic_item"), PersistentDataType.STRING, type.getId());
        meta.getPersistentDataContainer().set(plugin.key("class_only"), PersistentDataType.STRING, "BOTANIC");
        if (type != BotanicItemType.COMPOST) {
            meta.setEnchantmentGlintOverride(true);
        }
        stack.setItemMeta(meta);
        return stack;
    }

    private List<Component> loreToComponents(List<String> lines) {
        List<Component> out = new ArrayList<>();
        for (String line : lines) {
            if (line == null || line.isEmpty()) {
                out.add(Component.text(" ").decoration(TextDecoration.ITALIC, false));
            } else {
                out.add(Util.mm(line));
            }
        }
        return out;
    }

    public BotanicItemType typeOf(ItemStack stack) {
        if (stack == null || stack.getType() == Material.AIR || !stack.hasItemMeta()) return null;
        String id = stack.getItemMeta().getPersistentDataContainer()
                .get(plugin.key("botanic_item"), PersistentDataType.STRING);
        return BotanicItemType.byId(id);
    }

    public boolean isBotanicItem(ItemStack stack) {
        return typeOf(stack) != null;
    }

    public PlayerProfile profileOf(Player p) {
        return plugin.getProfiles().get(p);
    }

    public boolean canUse(Player p, BotanicItemType t) {
        if (p == null || t == null) return false;
        PlayerProfile pr = profileOf(p);
        return pr.isBotanic() && pr.getLevel() >= t.getMinLevel();
    }

    public boolean canCraft(Player p, BotanicItemType t) {
        return canUse(p, t);
    }

    public void applyConsumableEffects(Player p, BotanicItemType t) {
        plugin.getAbilities().magic().runProtectedPotion(p.getUniqueId(), () -> applyConsumableEffectsInternal(p, t));
    }

    private void applyConsumableEffectsInternal(Player p, BotanicItemType t) {
        if (t == BotanicItemType.LIFE_JUICE) {
            p.addPotionEffect(new PotionEffect(PotionEffectType.REGENERATION,
                    LIFE_JUICE_REGEN_DURATION, LIFE_JUICE_REGEN_AMPLIFIER, true, true, true), true);
            p.addPotionEffect(new PotionEffect(PotionEffectType.SATURATION,
                    LIFE_JUICE_SATURATION_DURATION, LIFE_JUICE_SATURATION_AMPLIFIER, true, true, true), true);
            p.setFoodLevel(20);
            p.setSaturation(20.0f);
            p.getWorld().spawnParticle(org.bukkit.Particle.HAPPY_VILLAGER, p.getLocation().add(0, 1, 0), 20);
            p.getWorld().playSound(p.getLocation(), Sound.ENTITY_PLAYER_BURP, 0.7f, 1.3f);
            p.sendActionBar(Util.mm("<#FF7EB6>Сок жизни:</#FF7EB6> <green>Регенерация II</green> <gray>и</gray> <gold>сытость!</gold>"));
        } else if (t == BotanicItemType.HERBAL_SHIELD) {
            p.addPotionEffect(new PotionEffect(PotionEffectType.ABSORPTION,
                    SHIELD_ABSORPTION_DURATION, SHIELD_ABSORPTION_AMPLIFIER, true, true, true), true);
            p.setAbsorptionAmount(Math.max(p.getAbsorptionAmount(), 8.0));
            p.getWorld().spawnParticle(org.bukkit.Particle.HAPPY_VILLAGER, p.getLocation().add(0, 1, 0), 25);
            p.getWorld().playSound(p.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_CHIME, 0.9f, 1.2f);
            p.sendActionBar(Util.mm("<green>Травяной щит:</green> <yellow>щит 4 сердца (8 HP) на 30 с!</yellow>"));
        }
    }

    @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
    public void onConsume(PlayerItemConsumeEvent e) {
        BotanicItemType t = typeOf(e.getItem());
        if (t == null) return;
        Player p = e.getPlayer();
        if (!canUse(p, t)) {
            e.setCancelled(true);
            p.sendActionBar(Util.mm("<red>✘ Этот настой может выпить только Ботаник ур. "
                    + t.getMinLevel() + "+</red>"));
            return;
        }
        if (t == BotanicItemType.LIFE_JUICE || t == BotanicItemType.HERBAL_SHIELD) {
            // Не отменяем событие: Bukkit сам списывает 1 флакон и возвращает стеклянную бутылку.
            // Базовый тип WATER в PotionMeta не даёт ванильных эффектов — накладываем точные свои.
            applyConsumableEffects(p, t);
        }
    }
}
