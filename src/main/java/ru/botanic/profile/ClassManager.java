package ru.botanic.profile;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.title.Title;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import ru.botanic.RPGPlugin;
import ru.botanic.Util;
import ru.botanic.model.RpgClass;

import java.time.Duration;

public class ClassManager {
    private final RPGPlugin plugin;

    public ClassManager(RPGPlugin plugin) {
        this.plugin = plugin;
    }

    public boolean isBotanic(Player p) {
        return p != null && plugin.getProfiles().get(p).isBotanic();
    }

    public String getChosenClassId(Player p) {
        return p == null ? null : plugin.getProfiles().get(p).getClassId();
    }

    /**
     * Попытка выбора класса. Игрок может выбрать ровно ОДИН класс один раз.
     */
    public boolean chooseClass(Player p, RpgClass cls) {
        if (p == null || cls == null) return false;
        PlayerProfile pr = plugin.getProfiles().get(p);

        if (pr.getClassId() != null) {
            RpgClass have = RpgClass.byId(pr.getClassId());
            String haveName = have != null ? have.getDisplayName() : pr.getClassId();
            p.sendActionBar(Util.mm("<gold>✔ Твой класс уже выбран: " + haveName + "</gold>"));
            p.sendMessage(Util.mm("<gold>✔ Ты уже выбрал класс <b>" + haveName
                    + "</b>. Каждый игрок выбирает только один класс.</gold>"));
            p.getWorld().playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 0.6f, 1.1f);
            return false;
        }

        if (!cls.isEnabled()) {
            String soonMsg = cls.getDisplayName() + " скоро появится! Уже доступны Ботаник и Мечник.";
            p.sendActionBar(Util.mm("<light_purple>" + cls.getDisplayName() + "</light_purple> <gray>—</gray> <yellow>Скоро!</yellow>"));
            p.sendMessage(Util.mm("<yellow>✦</yellow> <white>" + soonMsg + "</white>"));
            p.getWorld().playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 0.7f, 0.8f);
            return false;
        }

        pr.setClassId(cls.getId());
        pr.setXp(Math.max(0L, pr.getXp()));
        plugin.getProfiles().syncClassPdc(p);
        plugin.getRecipes().syncForPlayer(p);
        plugin.getAbilities().refreshModifiers(p);
        plugin.getProfiles().refreshTabTitle(p);

        if (pr.isMage()) {
            p.sendMessage(Util.mm("<gradient:#47E6FF:#FFD585><b>✦ Маг</b></gradient> <white>Открой /rpg, чтобы увидеть рецепты посохов и заклинания."));
            p.playSound(p.getLocation(),Sound.BLOCK_AMETHYST_BLOCK_CHIME,1,1.25f);
            plugin.getProfiles().save(pr);
            return true;
        }
        if (pr.isSwordsman()) {
            plugin.shadows().levelChanged(p, 0);
            plugin.getProfiles().save(pr);
            p.sendMessage(Util.mm("<light_purple>◆ Мечник</light_purple> <white>Бейся мечом и открывай магию теней. Твой путь и умения — /rpg.</white>"));
            return true;
        }
        if (!pr.isWelcomeKitGiven()) {
            giveStarterKit(p);
            pr.setWelcomeKitGiven(true);
        }
        plugin.getProfiles().save(pr);

        try {
            p.showTitle(Title.title(
                    Util.mm("<gradient:#7CFC00:#38F9D7><b>✦ БОТАНИК ✦</b></gradient>").decoration(TextDecoration.ITALIC, false),
                    Util.mm("<white>Твой путь хранителя Природы начался!</white>"),
                    Title.Times.times(Duration.ofMillis(300), Duration.ofSeconds(3), Duration.ofMillis(800))));
            p.getWorld().playSound(p.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 1.0f, 1.0f);
            Location pl = p.getLocation().add(0, 1.0, 0);
            p.getWorld().spawnParticle(Particle.HAPPY_VILLAGER, pl, 60);
            p.getWorld().spawnParticle(Particle.CHERRY_LEAVES, pl, 40);
        } catch (Throwable ignored) {}

        sendWelcomeGuide(p);
        return true;
    }

    private void giveStarterKit(Player p) {
        giveOne(p, new ItemStack(Material.IRON_HOE, 1));
        giveOne(p, new ItemStack(Material.WHEAT_SEEDS, 24));
        giveOne(p, new ItemStack(Material.BREAD, 8));
    }

    private void giveOne(Player p, ItemStack st) {
        for (ItemStack left : p.getInventory().addItem(st).values()) {
            p.getWorld().dropItemNaturally(p.getLocation(), left);
        }
    }

    public void sendWelcomeGuide(Player p) {
        p.sendMessage(Component.text(" "));
        p.sendMessage(Util.mm("<green>✦</green><dark_green>━━━━━━━━━━━━━━</dark_green> <gradient:#7CFC00:#38F9D7><b>ДОБРО ПОЖАЛОВАТЬ, БОТАНИК!</b></gradient> <dark_green>━━━━━━━━━━━━━━</dark_green> <green>✦</green>"));
        p.sendMessage(Util.mm("<gray>Ты выбрал класс <green><b>Ботаник</b></green> навсегда. Впереди <yellow>20 уровней</yellow> магии природы!</gray>"));
        p.sendMessage(Util.mm("<white>• <yellow>/rpg</yellow> — красивое меню пути, умения, ветки, рецепты и предметы.</white>"));
        p.sendMessage(Util.mm("<white>• <green>Опыт</green>: +10 за зрелый урожай, +4 за посадку, +10 за разведение</white>"));
        p.sendMessage(Util.mm("<white>  и рыбалку, +250 за убийство игрока.</white>"));
        p.sendMessage(Util.mm("<white>• <green>Подарок новичка</green> (мотыга, семена, хлеб) уже ждёт в инвентаре.</white>"));
        p.sendMessage(Util.mm("<white>• Дойди до <yellow>уровня 2</yellow> (750 XP) — откроется рецепт Самоучка-компоста!</white>"));
        p.sendMessage(Util.mm("<green>✦</green><dark_green>━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━</dark_green> <green>✦</green>"));
        p.sendMessage(Component.text(" "));
    }
}
