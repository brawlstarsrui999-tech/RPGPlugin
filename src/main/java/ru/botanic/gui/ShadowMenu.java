package ru.botanic.gui;

import ru.botanic.items.TwixModels;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import ru.botanic.RPGPlugin;
import ru.botanic.Util;
import ru.botanic.model.Progression;
import ru.botanic.shadow.ShadowRules;

import java.util.ArrayList;
import java.util.List;

final class ShadowMenu {
    private final RPGPlugin plugin;
    private final GUIManager gui;
    private final ShadowRules rules;

    ShadowMenu(RPGPlugin plugin, GUIManager gui) {
        this.plugin = plugin;
        this.gui = gui;
        rules = plugin.rules();
    }

    private String n(double value) {
        return (value == (int) value ? String.valueOf((int) value) : String.valueOf(value)).replace('.', ',');
    }

    private String seconds(String key) { return n(rules.value(key + "-seconds")) + " с"; }

    private Inventory base(BotanicGuiHolder holder, String title) {
        var inv = gui.createBase(holder, "<gradient:#C99DFF:#965AFF><b>" + title + "</b></gradient>", true);
        var border = Util.filler(Material.PURPLE_STAINED_GLASS_PANE);
        for (int i = 0; i < 54; i++)
            if (i < 9 || i >= 45 || i % 9 == 0 || i % 9 == 8) inv.setItem(i, border);
        return inv;
    }

    void open(Player p) {
        var h = new BotanicGuiHolder("shadow-hub", null);
        var inv = base(h, "Меню Мечника ❖ Твоя тень");
        var pr = plugin.getProfiles().get(p);
        var head = Util.item(Material.PLAYER_HEAD, "<gradient:#D49CFF:#9966FF><b>" + p.getName() + "</b></gradient>",
                "<gray>Класс • <light_purple>Мечник", "<gray>Уровень • <yellow>" + pr.getLevel(),
                "<gray>Опыт • <gold>" + Util.fmtNum(pr.getXp()) + " XP", plugin.getXp().dailyProgress(pr));
        head.editMeta(org.bukkit.inventory.meta.SkullMeta.class, meta -> meta.setOwningPlayer(p));
        inv.setItem(13, head);
        gui.putButton(inv,h,20,Material.ENCHANTED_BOOK,"<light_purple><b>Умения Мечника",List.of("<gray>Разрез, копья и Тьморез","","<white>» Открыть"),"open:abilities");
        inv.setItem(29,Util.item(Material.TRIDENT,"<aqua><b>Проводник теней","<gray>Натяни трезубец и отпусти ПКМ","<gray>Навык открывается на уровне " + rules.spearLevel,
                "<gray>Крафт • 6 алмазов, три меча", "<gray>Алмаз Алмаз Алмаз",
                "<gray>Железный меч • Алмазный меч • Незеритовый меч", "<gray>Алмаз Алмаз Алмаз"));
        TwixModels.icon(inv,29,"shadow/trident");
        gui.putButton(inv,h,22,Material.EXPERIENCE_BOTTLE,"<light_purple><b>Опыт и 20 уровней",List.of("<gray>Награды за бой и урожай","","<white>» Таблица"),"open:xp");
        gui.putButton(inv,h,33,Material.CLOCK,"<gold><b>Активные умения и КД",List.of("<gray>Копья, таймеры и заряд Тьмореза","","<white>» Открыть"),"open:actives");
        inv.setItem(40,Util.item(Material.WRITABLE_BOOK,"<white><b>Памятка Мечника","<gray>Ур. " + rules.integer("dash-level") + " • Крадись и нажми смену рук с мечом для рывка",
                "<gray>Ур. " + rules.integer("landing-level") + " • С мечом урон от падения ниже на " + n(rules.value("landing-reduction-percent")) + "%"));
        gui.putButton(inv,h,49,Material.GRASS_BLOCK,"<gray>Классы",List.of("<gray>Все классы сервера"),"open:choose");
        MenuIcons.apply(inv,h);
        p.openInventory(inv);
    }

    void skills(Player p) {
        var h = new BotanicGuiHolder("shadow", null);
        var inv = base(h, "Мечник ✦ Магия теней");
        gui.putButton(inv, h, 40, Material.EXPERIENCE_BOTTLE, "<gold>Все уровни и награды",
                List.of("<gray>Таблица урона и источники опыта"), "open:levels");
        gui.putButton(inv, h, 49, Material.ARROW, "<light_purple>« Назад", List.of(), "open:main");
        draw(p, inv);
        MenuIcons.apply(inv,h);
        p.openInventory(inv);
    }

    void refresh(Player p) {
        var inv = p.getOpenInventory().getTopInventory();
        if (inv.getHolder() instanceof BotanicGuiHolder h && h.getScreen().equals("shadow")) draw(p, inv);
    }

    private void skill(Inventory inv, int slot, Material icon, String model, String name, int need, int level,
                       double damage, String status, String... description) {
        boolean active = level >= need;
        List<String> lore = new ArrayList<>();
        lore.add(active ? "<green>Открыто • Ур. " + need : "<red>Закрыто • Требуется уровень " + need);
        if (active) {
            lore.add("<white>Урон до брони • <light_purple>" + n(damage) + " HP");
            lore.add("<yellow>" + status);
        }
        for (String s : description) lore.add("<gray>" + s);
        inv.setItem(slot, Util.item(active ? icon : Material.GRAY_DYE, "<light_purple><b>" + name, lore, active));
        TwixModels.icon(inv,slot,"shadow/" + (level >= rules.awakening ? "void_" : "") + model);
    }

    void draw(Player p, Inventory inv) {
        var pr = plugin.getProfiles().get(p);
        int level = pr.getLevel();
        var r = rules.rank(level);
        long now = System.currentTimeMillis();
        String xp = Util.fmtNum(pr.getXp()) + (level == Progression.MAX_LEVEL ? " XP • Максимум"
                : " / " + Util.fmtNum(rules.rank(level + 1).xp()) + " XP");
        inv.setItem(13, Util.item(Material.NETHERITE_SWORD, "<light_purple><b>Мечник • Ур. " + level,
                "<gold>" + xp, "<gray>Обычные удары мечом +" + n(r.sword()) + "%",
                "<gray>Скорость с мечом в бою +" + n(r.speed()) + "%",
                "<gray>Действует сильнейший бонус скорости"));
        TwixModels.icon(inv,13,"shadow/sword");
        long slash = pr.getCooldownRemaining("shadow_slash");
        skill(inv, 29, Material.IRON_SWORD, "slash", r.slashName(), rules.slashLevel, level, r.slash(),
                slash > 0 ? "Откат • " + Util.fmtDuration(slash) : "Готов",
                "ПКМ мечом • " + n(rules.value("slash.distance")) + " блоков • КД " + seconds("slash.cooldown"),
                "Ур. " + rules.integer("slash.step-level") + " • Теневой шаг +" + n(rules.value("boost-percent")) + "% на " + seconds("slash.step"),
                "Ур. " + rules.integer("slash.slow-level") + " • Замедление на " + seconds("slash.slow"));
        int charges = plugin.shadows().charges(pr, now);
        long interval = pr.getCooldownRemaining("shadow_spear");
        skill(inv, 31, Material.TRIDENT, "spear", r.spearName(), rules.spearLevel, level, r.spear(),
                "Копья • " + charges + "/" + r.capacity() + (charges < r.capacity() ? " • +1 через " + Util.fmtDuration(pr.shadow().next()-now) : ""),
                "Полностью натяни Проводник теней",
                "Отпусти ПКМ • Урон за одно копьё",
                "Дальность " + n((level < rules.spearLevel ? rules.rank(rules.spearLevel) : r).range())
                        + " • Интервал " + seconds("spear.interval"),
                "По одному каждые " + seconds("spear.restore"),
                "Ур. " + rules.integer("spear.mark-level") + " • Метка на " + seconds("spear.mark"),
                interval > 0 ? "Откат • " + Util.fmtDuration(interval) : "Основная рука");
        skill(inv, 33, Material.AMETHYST_SHARD, "blade", r.bladeName(), rules.bladeLevel, level, r.blade(),
                plugin.shadows().bladeStatus(p, now),
                "Зарядка в бою • " + seconds(rules.bladeKey(r, "charge")) + " • Сброс через " + seconds("blade.idle") + " тишины",
                "Наведи взгляд на врага в " + n(rules.value("blade.detect")) + " блоках",
                "Ромб • Удар через " + seconds(rules.bladeKey(r, "delay")) + " по зоне " + n(rules.value(rules.bladeKey(r, "width"))) + "×" + n(rules.value(rules.bladeKey(r, "length"))),
                "Игроку −" + n(rules.value("blade.soul-hp")) + " макс. HP на " + seconds("blade.soul"),
                "Ур. " + rules.integer("blade.step-level") + " • Скорость +" + n(rules.value("boost-percent")) + "% на " + seconds("blade.step"));
    }

    void levels(Player p) {
        var h = new BotanicGuiHolder("shadow-levels", null);
        var inv = base(h, "Мечник ✦ Опыт и уровни");
        int current = plugin.getProfiles().get(p).getLevel();
        for (int i = 1; i <= Progression.MAX_LEVEL; i++) {
            var r = rules.rank(i);
            boolean star = Progression.isMilestone(i);
            var lines = new ArrayList<String>();
            lines.add("<gold>" + Util.fmtNum(r.xp()) + " XP всего");
            lines.add("<gray>Урон меча +" + n(r.sword()) + "% • Скорость +" + n(r.speed()) + "%");
            if (i == rules.integer("dash-level")) lines.add("<light_purple>Теневой рывок • приседание + смена рук");
            if (i == rules.integer("landing-level")) lines.add("<light_purple>Мягкая поступь • защита от падения с мечом");
            if (i == 1) lines.add("<white>Путь Мечника");
            if (r.slash() > 0) lines.add("<white>" + r.slashName() + " • " + n(r.slash()) + " HP");
            if (r.spear() > 0) lines.add("<white>" + r.spearName() + " • " + n(r.spear()) + " HP × " + r.capacity() + " • " + n(r.range()) + " бл.");
            if (r.blade() > 0) lines.add("<white>" + r.bladeName() + " • " + n(r.blade()) + " HP");
            if (i == rules.integer("slash.step-level")) lines.add("<light_purple>Теневой шаг");
            if (i == rules.spearLevel) lines.add("<light_purple>Проводник теней");
            if (i == rules.integer("spear.mark-level")) lines.add("<light_purple>Тёмная метка");
            if (i == rules.integer("slash.slow-level")) lines.add("<light_purple>Замедление разрезом");
            if (i == rules.integer("blade.step-level")) lines.add("<light_purple>Ускорение от Тьмореза");
            if (i == rules.awakening) lines.add("<light_purple>Пробуждение трёх навыков");
            int slot = 11 + (i-1)/5*9 + (i-1)%5;
            inv.setItem(slot, Util.item(i > current ? Material.GRAY_DYE : star ? Material.NETHER_STAR : Material.AMETHYST_SHARD,
                    (star ? "<gold>★ " : "<light_purple>") + "Уровень " + i, lines, i == current));
            String model = switch(i) {
                case 3, 9, 14 -> "speed";
                case 12, 18 -> "spear";
                case 6 -> "slash";
                default -> "sword";
            };
            if(i==rules.slashLevel) model="slash";
            if(i==rules.spearLevel) model="spear";
            if(i==rules.bladeLevel) model="blade";
            if(i==rules.integer("dash-level")) model="dash";
            if(i==rules.integer("landing-level")) model="landing";
            if(i==rules.integer("slash.step-level")) model="step";
            if(i==rules.integer("spear.mark-level")) model="mark";
            if(i==rules.integer("slash.slow-level")) model="slow";
            if(i==rules.integer("blade.step-level")) model="haste";
            if(i==rules.awakening) model="awakening";
            TwixModels.icon(inv,slot,"shadow/"+model);
        }
        inv.setItem(47, Util.item(Material.BOOK, "<gold>Источники опыта",
                "<gray>Игрок • " + rules.integer("xp.player") + " XP",
                "<gray>Жертва наиграла от " + n(rules.value("xp.victim-play-seconds")/3600) + " ч",
                "<gray>Повтор через " + n(rules.value("xp.repeat-seconds")/86400) + " дн.",
                "<gray>Враги и нейтралы • " + rules.integer("xp.mob") + " XP",
                "<gray>Посадка и урожай • 1/" + rules.integer("xp.crop-divisor") + " опыта Ботаника"));
        var elites = new ArrayList<String>();
        for (String row : List.of("WITHER_SKELETON Скелет-иссушитель","STRAY Зимогор","IRON_GOLEM Железный голем",
                "WITHER Иссушитель","ENDER_DRAGON Эндер-дракон","WARDEN Хранитель","RAVAGER Разоритель","PIGLIN_BRUTE Брутальный пиглин")) {
            String[] parts = row.split(" ", 2);
            elites.add("<gray>" + parts[1] + " • <yellow>" + rules.integer("xp.elite." + parts[0]) + " XP");
        }
        inv.setItem(51, Util.item(Material.DRAGON_HEAD, "<gold>Элитные мобы", elites));
        gui.putButton(inv, h, 49, Material.ARROW, "<light_purple>Назад", List.of(), "open:main");
        MenuIcons.apply(inv,h);
        p.openInventory(inv);
    }
}
