package ru.botanic.gui;

import ru.botanic.items.TwixModels;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;
import ru.botanic.RPGPlugin;
import ru.botanic.Util;
import ru.botanic.items.BotanicItemType;
import ru.botanic.model.AbilityCatalog;
import static ru.botanic.model.AbilityCatalog.setting;
import ru.botanic.model.AbilityInfo;
import ru.botanic.model.Progression;
import ru.botanic.model.RpgClass;
import ru.botanic.profile.PlayerProfile;
import ru.botanic.recipe.RecipeManager;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class GUIManager implements Listener {
    private static final int[] ABILITY_SLOTS = {
            11, 12, 13, 14, 15,
            20, 21, 22, 23, 24,
            29, 30, 31, 32, 33,
            38, 39, 40, 41, 42
    };

    private final RPGPlugin plugin;
    private final ShadowMenu shadowMenu;
    private final MageMenu mageMenu;

    public GUIManager(RPGPlugin plugin) {
        this.plugin = plugin;
        this.shadowMenu = new ShadowMenu(plugin, this);
        this.mageMenu = new MageMenu(plugin,this);
    }

    public void refreshShadow(Player p) { shadowMenu.refresh(p); }

    public void openMageRecipe(Player p,String id) {
        if(plugin.getProfiles().get(p).isMage()) mageMenu.recipe(p,id);
    }

    public void openMageSpells(Player p) {
        if(plugin.getProfiles().get(p).isMage()) mageMenu.spells(p);
    }

    public void openMain(Player p) {
        if(plugin.getProfiles().get(p).isMage()) { mageMenu.hub(p); return; }
        if (plugin.getProfiles().get(p).isSwordsman()) shadowMenu.open(p);
        else if (plugin.getProfiles().get(p).isBotanic()) openHub(p);
        else openChoose(p);
    }

    // ==================== ЭКРАН 1: ВЫБОР КЛАССА ====================

    public void openChoose(Player p) {
        BotanicGuiHolder h = new BotanicGuiHolder("choose", null);
        Inventory inv = createBase(h, "<gradient:#7CFC00:#38F9D7><b>Выбор Класса</b></gradient> <gray>❖ Путь Хранителя</gray>", true);

        ItemStack info = Util.item(Material.BOOK, "<gradient:#7CFC00:#4EE5A2><b>Выбери свой путь</b></gradient>",
                List.of("<gray>У каждого игрока может быть только</gray>",
                        "<yellow><b>ОДИН класс — навсегда!</b></yellow>",
                        "",
                        "<green>✔ Ботаник</green> <gray>— урожай, эликсиры и магия природы</gray>",
                        "<light_purple>✔ Мечник</light_purple> <gray>— ближний бой, копья и магия теней</gray>",
                        "<aqua>✔ Маг</aqua> <gray>— посохи, мана и заклинания</gray>"), true);
        inv.setItem(13, info);

        PlayerProfile pr = plugin.getProfiles().get(p);
        inv.setItem(20, buildClassCard(p, RpgClass.MAGE, pr));
        inv.setItem(22, buildClassCard(p, RpgClass.BOTANIC, pr));
        h.getActions().put(20, "choose:MAGE");
        h.getActions().put(22, "choose:BOTANIC");

        // Декоративные зелёные рамки вокруг карточек
        for (int s : new int[]{19, 21, 23, 25, 29, 31, 33}) {
            inv.setItem(s, Util.filler(Material.LIME_STAINED_GLASS_PANE));
        }

        putButton(inv, h, 24, Material.NETHERITE_SWORD, "<gradient:#D49CFF:#9966FF><b>Мечник</b></gradient>",
                List.of("<white>Ближний бой • Магия теней", "<gray>Разрез, летающие копья и Тьморез",
                        "<gray>Опыт за битвы и выращивание культур",
                        pr.getClassId() == null ? "<yellow>Нажми для выбора навсегда" : "<gray>Класс уже выбран"),
                true, "choose:SWORDSMAN");
        ItemStack xpBtn = Util.item(Material.EXPERIENCE_BOTTLE, "<aqua><b>Опыт и таблица 20 уровней</b></aqua>",
                List.of("<gray>Посмотреть, за что дают опыт Ботанику</gray>",
                        "<gray>и сколько XP нужно на каждый уровень.</gray>"), true);
        inv.setItem(40, xpBtn);
        h.getActions().put(40, "open:xp");

        if (pr.isMage()) {
            putButton(inv,h,49,Material.ARROW,"<aqua>Меню Мага",List.of(),"open:main");
            inv.setItem(40,Util.item(Material.EXPERIENCE_BOTTLE,"<gold>Опыт Мага"));
        } else if (pr.isSwordsman()) {
            putButton(inv, h, 49, Material.ARROW, "<light_purple>Меню Мечника", List.of(), "open:main");
            inv.setItem(40, Util.item(Material.EXPERIENCE_BOTTLE, "<yellow>Опыт Мечника"));
        } else if (pr.isBotanic()) {
            inv.setItem(49, Util.item(Material.OAK_SAPLING, "<green>➜ Вернуться в меню Ботаника</green>",
                    List.of("<gray>Ты уже выбрал класс Ботаник.</gray>")));
            h.getActions().put(49, "open:hub");
        }

        MenuIcons.apply(inv,h);
        p.openInventory(inv);
    }

    private ItemStack buildClassCard(Player p, RpgClass cls, PlayerProfile pr) {
        if (cls == RpgClass.BOTANIC) {
            boolean chosenByMe = pr.isBotanic();
            List<String> lore = new ArrayList<>();
            lore.add("<gray>" + cls.getTagline() + "</gray>");
            lore.add("");
            lore.add("<green>✦ 20 уровней с уникальными умениями</green>");
            lore.add("<green>✦ Ауры роста, мгновенный урожай и мёд</green>");
            lore.add("<green>✦ Эликсиры, грибы и магия цветения</green>");
            lore.add("<green>✦ Дух-помощник и живой питомец</green>");
            lore.add("<green>✦ Мотыга ×2, Топор ×2, Сфера Природы</green>");
            lore.add("<green>✦ Вершина: «Аватар Природы»</green>");
            lore.add("");
            if (chosenByMe) {
                lore.add("<gold>✔ Ты уже выбрал Ботаника!</gold>");
                lore.add("<gray>Нажми — открыть главное меню.</gray>");
            } else if (pr.getClassId() != null) {
                lore.add("<gray>Твой класс уже выбран.</gray>");
            } else {
                lore.add("<yellow><b>» Нажми, чтобы стать Ботаником!</b></yellow>");
                lore.add("<gray>(Выбор класса — только один раз)</gray>");
            }
            ItemStack card = Util.item(Material.FLOWERING_AZALEA,
                    "<gradient:#7CFC00:#38F9D7><b>Ботаник</b></gradient> <green>[Botanic]</green>", lore, true);
            return card;
        }
        if (cls == RpgClass.MAGE) {
            return Util.item(cls.getIcon(),
                    "<gradient:#47E6FF:#FFD585><b>Маг</b></gradient> <aqua>[Mage]</aqua>",
                    List.of("<gray>" + cls.getTagline() + "</gray>", "",
                            "<aqua>✦ Пять посохов и Печь маны",
                            "<light_purple>✦ Фаербол, полёт и разлом пространства",
                            "<gold>✦ Вершина • Волна резонанса", "",
                            pr.getClassId()==null?"<yellow>» Нажми, чтобы стать Магом":"<gray>Класс уже выбран"), true);
        }
        throw new IllegalArgumentException(cls.name());
    }

    // ==================== ЭКРАН 2: ХАБ БОТАНИКА ====================

    public void openHub(Player p) {
        if(plugin.getProfiles().get(p).isMage()) { mageMenu.hub(p); return; }
        if (plugin.getProfiles().get(p).isSwordsman()) { shadowMenu.open(p); return; }
        BotanicGuiHolder h = new BotanicGuiHolder("hub", null);
        Inventory inv = createBase(h, "<green><b>Меню Ботаника</b></green> <gray>❖ Твоя Природа</gray>", false);

        PlayerProfile pr = plugin.getProfiles().get(p);
        int lvl = pr.getLevel();
        long curXp = pr.getXp();
        long nextXp = Progression.nextThreshold(curXp);
        float seg = Progression.segmentProgress(curXp);

        List<String> headLore = new ArrayList<>();
        headLore.add("<gray>Класс:</gray> <green><b>Ботаник</b></green> <dark_gray>|</dark_gray> <gray>Уровень:</gray> <yellow><b>" + lvl + "</b></yellow>");
        headLore.add("<gray>Ступень пути:</gray> " + AbilityCatalog.milestoneNameForLevel(lvl));
        if (lvl >= 20) headLore.add("<gold>✦ Ступень: «Аватар Природы»</gold>");
        headLore.add("");
        headLore.add(Progression.bar(seg, 10) + " <yellow>" + Math.round(seg * 100) + "%</yellow>");
        if (nextXp > 0) {
            headLore.add("<gray>Опыт: <yellow>" + Util.fmtNum(curXp) + "</yellow> / " + Util.fmtNum(nextXp)
                    + " <gray>(нужно ещё " + Util.fmtNum(Math.max(0L, nextXp - curXp)) + " XP)</gray>");
        } else {
            headLore.add("<gray>Опыт: <gold>" + Util.fmtNum(curXp) + " XP (МАКСИМУМ!)</gold>");
        }
        headLore.add("");
        headLore.add(plugin.getXp().dailyProgress(pr));
        headLore.add("<gray>Умений открыто:</gray> <green>" + Math.min(20, lvl) + "/20</green>");

        ItemStack head = new ItemStack(Material.PLAYER_HEAD);
        ItemMeta hm = head.getItemMeta();
        if (hm instanceof SkullMeta sm) {
            sm.setOwningPlayer(p);
            sm.displayName(Util.mm("<gradient:#7CFC00:#38F9D7><b>" + p.getName() + "</b></gradient>"));
            List<Component> cl = new ArrayList<>();
            for (String s : headLore) cl.add(s.isEmpty() ? Component.text(" ").decoration(TextDecoration.ITALIC, false) : Util.mm(s));
            sm.lore(cl);
            head.setItemMeta(sm);
        }
        inv.setItem(13, head);

        int unlockedRecipes = 0;
        for (RecipeManager.CustomRecipe cr : plugin.getRecipes().all()) {
            if (plugin.getRecipes().canCraft(p, cr)) unlockedRecipes++;
        }

        putButton(inv, h, 20, Material.ENCHANTED_BOOK, "<green><b>Умения Ботаника</b></green>",
                List.of("<gray>Все 20 способностей в одной энциклопедии.</gray>",
                        "<yellow>Открыто: " + Math.min(20, lvl) + " из 20</yellow>", "", "<white>» Открыть</white>"), "open:abilities");
        putButton(inv, h, 22, Material.FLOWERING_AZALEA, "<gradient:#B5FF70:#4EE5A2><b>Ветки и ступени пути</b></gradient>",
                List.of("<gray>Садовод • Друид • Биомант • Аватар</gray>",
                        "<gray>Наглядные 4 ступени мощи природы.</gray>", "", "<white>» Открыть</white>"), true, "open:branches");
        putButton(inv, h, 24, Material.CRAFTING_TABLE, "<yellow><b>Рецепты класса</b></yellow>",
                List.of("<gray>Сетки крафта 3×3 для всех предметов</gray>",
                        "<gray>и зелий Ботаника.</gray>",
                        "<green>Доступно тебе: " + unlockedRecipes + " / 7</green>", "<white>» Смотреть сетки</white>"), "open:recipes");
        putButton(inv, h, 29, Material.NETHERITE_HOE, "<aqua><b>Предметы Ботаника</b></aqua>",
                List.of("<gray>Витрина классовых инструментов, зелий</gray>",
                        "<gray>и артефактов (строго только Ботаник!).</gray>", "", "<white>» Витрина</white>"), "open:items");
        TwixModels.icon(inv,29,"botanic/hoe2");
        putButton(inv, h, 31, Material.EXPERIENCE_BOTTLE, "<light_purple><b>Опыт и 20 уровней</b></light_purple>",
                List.of("<gray>За что дают опыт, сколько XP нужно</gray>",
                        "<gray>на каждый из 20 уровней.</gray>", "", "<white>» Таблица</white>"), true, "open:xp");
        putButton(inv, h, 33, Material.CLOCK, "<gold><b>Активные умения и КД</b></gold>",
                List.of("<gray>Призыв Духа, Цветение, ульта «Лес»,</gray>",
                        "<gray>таймеры перезарядок и кнопки запуска.</gray>", "", "<white>» Управление</white>"), "open:actives");

        putButton(inv, h, 40, Material.WRITABLE_BOOK, "<white><b>Памятка Ботаника</b></white>",
                List.of("<gray>Короткий гайд: как качаться быстрее,</gray>",
                        "<gray>какие клавиши для ульт и предметов.</gray>", "<yellow>Нажми — гайд в чат!</yellow>"), "help");

        putButton(inv, h, 49, Material.GRASS_BLOCK, "<gray>Классы (информация)</gray>",
                List.of("<gray>Все классы сервера.</gray>"), "open:choose");
        MenuIcons.apply(inv,h);
        p.openInventory(inv);
    }

    // ==================== ЭКРАН 3: 20 УМЕНИЙ ====================

    public void openAbilities(Player p) {
        if(plugin.getProfiles().get(p).isMage()) { mageMenu.spells(p); return; }
        if (plugin.getProfiles().get(p).isSwordsman()) { shadowMenu.skills(p); return; }
        BotanicGuiHolder h = new BotanicGuiHolder("abilities", null);
        Inventory inv = createBase(h, "<gradient:#7CFC00:#38F9D7><b>Ботаник</b></gradient> <gray>❖</gray> <yellow><b>Все умения (20)</b></yellow>", true);

        int lvl = plugin.getProfiles().get(p).getLevel();
        // зелёная рамка слева и справа от сетки 5×4
        for (int s : new int[]{10, 19, 28, 37, 16, 25, 34, 43}) {
            inv.setItem(s, Util.filler(Material.LIME_STAINED_GLASS_PANE));
        }

        for (int i = 0; i < 20; i++) {
            AbilityInfo info = AbilityCatalog.all().get(i);
            int slot = ABILITY_SLOTS[i];
            boolean unlocked = lvl >= info.getLevel();
            List<String> lore = new ArrayList<>();
            lore.add(unlocked ? "<green>✔ ОТКРЫТО</green>" : "<gray>✦ Откроется на уровне " + info.getLevel() + "</gray>");
            lore.add("<gray>" + info.getTypeLabel() + "</gray>");
            lore.add("<gray>Ветка:</gray> <white>" + info.getBranchLabel() + "</white>");
            lore.add("");
            for (String line : info.getSummaryLines()) lore.add("<white>" + line + "</white>");
            lore.add("");
            lore.add("<yellow>» Нажми для подробностей</yellow>");

            ItemStack icon = Util.item(info.getIcon(), info.prettyTitle(), lore, unlocked);
            inv.setItem(slot, icon);
            TwixModels.icon(inv, slot, "botanic/skill_" + info.getLevel());
            h.getActions().put(slot, "ability:" + info.getLevel());
        }

        inv.setItem(45, Util.item(Material.LIME_DYE, "<green>Сияющие иконки = открыты</green>"));
        inv.setItem(53, Util.item(Material.GRAY_DYE, "<gray>Обычные иконки = закрыты</gray>"));
        putBack(inv, h, 49, "open:main");
        MenuIcons.apply(inv,h);
        p.openInventory(inv);
    }

    // ==================== ДЕТАЛЬНАЯ КАРТОЧКА УМЕНИЯ ====================

    public void openAbilityDetail(Player p, int level) {
        AbilityInfo info = AbilityCatalog.byLevel(level);
        if (info == null) { openAbilities(p); return; }
        BotanicGuiHolder h = new BotanicGuiHolder("ability", String.valueOf(level));
        Inventory inv = createBase(h, "<yellow><b>Ур. " + level + "</b></yellow> <gray>—</gray> <green>" + info.getName() + "</green>", true);

        int lvl = plugin.getProfiles().get(p).getLevel();
        boolean unlocked = lvl >= level;
        List<String> lore = new ArrayList<>();
        lore.add(unlocked ? "<green>✔ Умение открыто на твоём уровне!</green>" : "<gray>✦ Требуется Ботаник уровня " + level + "</gray>");
        lore.add("");
        lore.addAll(info.getDetailLines());
        ItemStack mainIcon = Util.item(info.getIcon(), info.prettyTitle(), lore, unlocked);
        inv.setItem(13, mainIcon);
        TwixModels.icon(inv, 13, "botanic/skill_" + level);

        putButton(inv, h, 20, Material.COMPASS, "<aqua><b>Тип и как использовать</b></aqua>",
                List.of("<white>" + info.getTypeLabel() + "</white>",
                        "",
                        info.getActivationHint()), false, "none");
        h.getActions().remove(20);

        putButton(inv, h, 24, Material.BOOK, "<light_purple><b>Принадлежность к пути</b></light_purple>",
                List.of("<white>" + info.getBranchLabel() + "</white>",
                        "",
                        "<gray>Все умения открываются линейно —</gray>",
                        "<gray>дойди до нужного уровня и получишь всё!</gray>"), false, "none");
        h.getActions().remove(24);

        if (level == 10 || level == 15 || level == 20) {
            String castName = level == 10 ? "spirit" : (level == 15 ? "bloom" : "forest");
            String cdKey = level == 10 ? AbilityManagerHolder.spiritCd() : (level == 15 ? AbilityManagerHolder.bloomCd() : AbilityManagerHolder.forestCd());
            long cd = ab().cooldownRemaining(p, cdKey);
            String status = unlocked
                    ? (cd <= 0 ? "<green>✔ Готово к применению!</green>" : "<red>КД: " + Util.fmtDuration(cd) + "</red>")
                    : "<gray>Недоступно — нужен ур. " + level + "</gray>";
            putButton(inv, h, 31, level == 10 ? Material.AMETHYST_SHARD : (level == 15 ? Material.PINK_PETALS : Material.NETHER_STAR),
                    "<gold><b>Нажми — применить сейчас!</b></gold>",
                    List.of(status, "", "<gray>Кнопка вызывает умение без нажатия клавиш.</gray>"), true, "cast:" + castName);
        } else {
            inv.setItem(31, Util.filler(Material.LIME_STAINED_GLASS_PANE));
        }

        putBack(inv, h, 49, "open:abilities");
        MenuIcons.apply(inv,h);
        p.openInventory(inv);
    }

    private static final class AbilityManagerHolder {
        static String spiritCd() { return ru.botanic.ability.AbilityManager.CD_SPIRIT; }
        static String bloomCd() { return ru.botanic.ability.AbilityManager.CD_BLOOM; }
        static String forestCd() { return ru.botanic.ability.AbilityManager.CD_FOREST; }
    }

    // ==================== ЭКРАН 4: ВЕТКИ ====================

    public void openBranches(Player p) {
        if(plugin.getProfiles().get(p).isMage()) { mageMenu.levels(p); return; }
        if (plugin.getProfiles().get(p).isSwordsman()) { shadowMenu.levels(p); return; }
        BotanicGuiHolder h = new BotanicGuiHolder("branches", null);
        Inventory inv = createBase(h, "<gradient:#B5FF70:#38F9D7><b>Ветки пути Ботаника</b></gradient>", false);
        int lvl = plugin.getProfiles().get(p).getLevel();

        inv.setItem(13, Util.item(Material.BOOK, "<gradient:#7CFC00:#38F9D7><b>Один путь — все ступени вместе</b></gradient>",
                List.of("<gray>Путь Ботаника линейный от 1 до 20 уровня:</gray>",
                        "<white>ты получаешь <yellow>все умения подряд</yellow> и не</white>",
                        "<white>теряешь ни одной ветки при выборе!</white>",
                        "",
                        "<gray>Как названы ступени в описании:</gray>",
                        "<green>• Ботаник 0–5</green> <gray>→ фермерские пассивки</gray>",
                        "<aqua>• Biomant ур. 10</aqua> <gray>→ призывы и ауры</gray>",
                        "<#FF7EB6>• Avatar ур. 15</#FF7EB6> <gray>→ магия и ульты</gray>",
                        "<gold>• Druid ур. 20</gold> <gray>→ всё + поддержка</gray>",
                        "",
                        "<gray>Карточки ниже показывают оба названия</gray>",
                        "<gray>из текста умений и из итоговой сводки.</gray>"), true));

        inv.setItem(20, arrowItem());
        inv.setItem(22, arrowItem());
        inv.setItem(24, arrowItem());

        // Карточка 1: Садовод (ур. 5)
        branchCard(inv, h, 19, 5, lvl, "<gradient:#A8E063:#56AB2F><b>1. Садовод ★</b></gradient>",
                List.of("<gray>Ступень «Садовод» открывается на ур. 5.</gray>",
                        "<gray>В сводке это этап:</gray>",
                        "<green><b>Botanic ур. 0–5</b> → ферм-пассивки!</green>",
                        "",
                        "<white>Внутри ступени (ур. 1–5):</white>",
                        "<gray>1 Зелёный палец • 2 Компост-самоучка</gray>",
                        "<gray>3 Травник • 4 Корневое чутьё</gray>",
                        "<yellow>5 Хранитель Грядки (аура 5×5, Мотыга ×2)</yellow>"));

        // Карточка 2: Друид (ур. 10) + Biomant в сводке
        branchCard(inv, h, 21, 10, lvl, "<gradient:#7CF7A0:#C6FFDD><b>2. Друид ★</b></gradient>",
                List.of("<gray>Открывается на уровне 10!</gray>",
                        "<gray>В тексте умения ур. 10: ветка</gray>",
                        "<aqua><b>«Друид»</b></aqua>",
                        "<gray>В итоговой сводке ступени 10:</gray>",
                        "<aqua><b>«Biomant (ур. 10): призывы и ауры»</b></aqua>",
                        "",
                        "<gray>Это одна ступень призыва и аур:</gray>",
                        "<gray>ур. 6–9 пчёлы, семена, зелья; ур. 10 —</gray>",
                        "<yellow>«Дух Природы» и «Топор ×2»!</yellow>"));

        // Карточка 3: Биомант (ур. 15) + Avatar в сводке
        branchCard(inv, h, 23, 15, lvl, "<gradient:#FF9A9E:#FECFEF><b>3. Биомант ★</b></gradient>",
                List.of("<gray>Открывается на уровне 15!</gray>",
                        "<gray>В тексте умения ур. 15 ветка:</gray>",
                        "<#FF7EB6><b>«Биомант»</b></#FF7EB6>",
                        "<gray>В итоговой сводке ступени 15:</gray>",
                        "<light_purple><b>«Avatar (ур. 15): магия и ульты»</b></light_purple>",
                        "",
                        "<gray>Объединяет магию растений и первую ульту:</gray>",
                        "<gray>ур. 11–14 грибы, мука, яды, лозы; ур. 15 —</gray>",
                        "<#FF7EB6>ульта «Цветение»!</#FF7EB6>"));

        // Карточка 4: Аватар Природы (ур. 20) + Druid 20 в сводке
        branchCard(inv, h, 25, 20, lvl, "<gradient:#38F9D7:#FFD700><b>4. Аватар Природы ★</b></gradient>",
                List.of("<gray>Вершина пути — 20 уровень!</gray>",
                        "<gray>Ступень пути:</gray>",
                        "<gold><b>«Аватар Природы»</b></gold>",
                        "<gray>В итоговой сводке ступени 20:</gray>",
                        "<aqua><b>«Druid (ур. 20) → всё вместе</b></aqua>",
                        "<aqua><b>и поддержка команды»</b></aqua>",
                        "",
                        "<gray>ур. 16–19 симбиоз, дары, гидропоника, ХП;</gray>",
                        "<yellow>ур. 20 аура 15×15, «Лес», Сфера Природы!</yellow>"));

        putBack(inv, h, 49, "open:hub");
        MenuIcons.apply(inv,h);
        p.openInventory(inv);
    }

    private ItemStack arrowItem() {
        return Util.item(Material.ARROW, "<gray>➜</gray>",
                List.of("<gray>Ступени идут последовательно →</gray>"));
    }

    private void branchCard(Inventory inv, BotanicGuiHolder h, int slot, int milestoneLevel, int playerLevel, String title, List<String> body) {
        List<String> lore = new ArrayList<>();
        lore.add(playerLevel >= milestoneLevel
                ? "<green>✔ Ступень открыта (твой ур. " + playerLevel + ")!"
                : "<gray>Ступень откроется на уровне " + milestoneLevel + " (у тебя " + playerLevel + ")");
        lore.add("");
        lore.addAll(body);
        lore.add("");
        lore.add("<yellow>» Нажми — звёздное умение ступени</yellow>");
        boolean open = playerLevel >= milestoneLevel;
        inv.setItem(slot, Util.item(AbilityCatalog.branchIcon(milestoneLevel), title, lore, open));
        h.getActions().put(slot, "ability:" + milestoneLevel);
        TwixModels.icon(inv, slot, "botanic/skill_" + milestoneLevel);
    }

    // ==================== ЭКРАН 5: РЕЦЕПТЫ ====================

    public void openRecipes(Player p) {
        if(plugin.getProfiles().get(p).isMage()) { mageMenu.recipes(p); return; }
        if (plugin.getProfiles().get(p).isSwordsman()) { shadowMenu.open(p); return; }
        BotanicGuiHolder h = new BotanicGuiHolder("recipes", null);
        Inventory inv = createBase(h, "<yellow><b>Рецепты Ботаника</b></yellow> <gray>❖ Только для класса</gray>", true);

        inv.setItem(13, Util.item(Material.CRAFTING_TABLE, "<gradient:#FFE066:#B5FF6B><b>Как крафтить предметы Ботаника</b></gradient>",
                List.of("<green>✦ Работает ручной верстак 3×3</green>",
                        "<gray>  (для маленьких настоев — любой верстак/сетка</gray>",
                        "<gray>   куда помещается рецепт).</gray>",
                        "<red>✦ Авто-крафтер (Crafter) отключён</red>",
                        "<gray>  — классовые вещи нельзя массово печатать.</gray>",
                        "<yellow>✦ Крафт проверяется каждый раз!</yellow>",
                        "<gray>  Даже shift-клик по результату отменяется,</gray>",
                        "<gray>  если ты не Ботаник нужного уровня.</gray>",
                        "",
                        "<white>Нажми на карточку ниже — увидишь</white>",
                        "<white>точную сетку из 3×3 клеток!</white>"), true));

        int[] slots = {19, 20, 21, 22, 23, 24, 25};
        List<RecipeManager.CustomRecipe> list = plugin.getRecipes().all();
        for (int i = 0; i < list.size() && i < slots.length; i++) {
            RecipeManager.CustomRecipe cr = list.get(i);
            boolean can = plugin.getRecipes().canCraft(p, cr);
            int s = slots[i];
            List<String> lore = new ArrayList<>();
            lore.add("<gray>Открывается на уровне:</gray> <yellow><b>" + cr.minLevel() + "</b></yellow>");
            lore.add(can ? "<green>✔ Ты можешь скрафтить!</green>" : "<red>✘ Нужен Ботаник ур. " + cr.minLevel() + "</red>");
            lore.add("");
            lore.add("<white>" + (cr.isShaped() ? "Форменный рецепт 3×3" : "Бесформенный рецепт") + "</white>");
            lore.add("");
            lore.add("<yellow>» Показать сетку крафта</yellow>");
            ItemStack icon = plugin.getItems().create(cr.type(), 1);
            ItemMeta m = icon.getItemMeta();
            if (m != null) {
                String niceName = shortItemName(cr.type());
                m.displayName(Util.mm("<gradient:#B9FF8C:#4EE5A2><b>" + niceName + "</b></gradient>"));
                List<Component> cl = new ArrayList<>();
                for (String l : lore) cl.add(l.isEmpty() ? Component.text(" ").decoration(TextDecoration.ITALIC, false) : Util.mm(l));
                m.lore(cl);
                icon.setItemMeta(m);
            }
            inv.setItem(s, icon);
            h.getActions().put(s, "recipe:" + cr.type().getId());
        }

        putBack(inv, h, 49, "open:main");
        MenuIcons.apply(inv,h);
        p.openInventory(inv);
    }

    private String shortItemName(BotanicItemType t) {
        return switch (t) {
            case HOE_2 -> "Мотыга ×2";
            case AXE_2 -> "Топор ×2";
            case NATURE_SPHERE -> "Сфера Природы";
            case COMPOST -> "Компостер-самоучка";
            case LIFE_JUICE -> "Сок жизни";
            case HERBAL_SHIELD -> "Травяной щит";
            case HERBAL_FEED -> "Травяной корм";
        };
    }

    public void openRecipeDetail(Player p, String typeId) {
        BotanicItemType type = BotanicItemType.byId(typeId);
        RecipeManager.CustomRecipe cr = type != null ? plugin.getRecipes().byType(type) : null;
        if (cr == null) { openRecipes(p); return; }

        BotanicGuiHolder h = new BotanicGuiHolder("recipe", cr.type().getId());
        Inventory inv = createBase(h, "<yellow><b>Рецепт:</b></yellow> <green>" + shortItemName(cr.type()) + "</green>", true);

        boolean shaped = cr.isShaped();
        List<String> infoLines = new ArrayList<>();
        infoLines.add("<gray>Тип:</gray> <white>" + (shaped ? "Форменный (строго по клеткам)" : "Бесформенный (порядок не важен)") + "</white>");
        infoLines.add("<gray>Минимальный уровень Ботаника:</gray> <yellow>" + cr.minLevel() + "</yellow>");
        infoLines.add("");
        if (cr.isCompost()) {
            infoLines.add("<yellow>По 1 предмету в каждую из 8 ячеек кольца:</yellow>");
            infoLines.add("<gray>• в 4 угла — по гнилой плоти;</gray>");
            infoLines.add("<gray>• в 4 стороны — любые листья.</gray>");
            infoLines.add("<gray>Центральная клетка остаётся пустой!</gray>");
        } else if (cr.type() == BotanicItemType.HOE_2 || cr.type() == BotanicItemType.AXE_2) {
            infoLines.add("<green>В центре — ваша незеритовая деталь</green>");
            infoLines.add("<gray>(мотыга или топор соответственно),</gray>");
            infoLines.add("<white>вокруг кольцом 8 незеритовых слитков!</white>");
        }
        inv.setItem(13, Util.item(Material.BOOK, "<gold><b>" + cr.title() + "</b></gold>", infoLines, true));

        int[] gridSlots = {19, 20, 21, 28, 29, 30, 37, 38, 39};
        List<ItemStack> previews = cr.previewStacks();
        for (int i = 0; i < 9; i++) {
            ItemStack st = previews.get(i);
            inv.setItem(gridSlots[i], st != null ? st.clone() : Util.filler(Material.GRAY_STAINED_GLASS_PANE));
        }

        inv.setItem(31, Util.item(Material.ARROW, "<green>Результат крафта ➜</green>",
                List.of("<gray>Нажми справа на предмет для описания.</gray>")));

        ItemStack result = plugin.getItems().create(cr.type(), 1);
        inv.setItem(33, result);

        boolean can = plugin.getRecipes().canCraft(p, cr);
        inv.setItem(34, Util.item(can ? Material.LIME_DYE : Material.RED_DYE,
                can ? "<green>✔ Доступно тебе!</green>" : "<red>✘ Пока недоступно</red>",
                List.of(can ? "<gray>Ты Ботаник " + plugin.getProfiles().get(p).getLevel() + " ур.</gray>"
                        : "<gray>Нужен Ботаник уровня не ниже " + cr.minLevel() + ".</gray>",
                        "<gray>Другие классы рецепт не заберут.</gray>")));

        putBack(inv, h, 49, "open:recipes");
        MenuIcons.apply(inv,h);
        p.openInventory(inv);
    }

    // ==================== ЭКРАН 6: ВИТРИНА ПРЕДМЕТОВ ====================

    public void openItems(Player p) {
        if(plugin.getProfiles().get(p).isMage()) { mageMenu.recipes(p); return; }
        BotanicGuiHolder h = new BotanicGuiHolder("items", null);
        Inventory inv = createBase(h, "<gradient:#38F9D7:#7CFC00><b>Классовые предметы</b></gradient>", true);

        List<String> info = new ArrayList<>();
        info.add("<gray>Эти вещи созданы силой Ботаника и</gray>");
        info.add("<gray>служат только своему классу:</gray>");
        info.add("<red>• другой класс не сможет ни кликать,</red>");
        info.add("<red>  ни пить, ни ломать ими блоки!</red>");
        info.add("<red>• слишком маленький уровень Ботаника</red>");
        info.add("<red>  тоже не позволит ими пользоваться.</red>");
        info.add("");
        info.add("<white>Нажми на предмет — откроется его крафт.</white>");
        inv.setItem(13, Util.item(Material.EMERALD, "<gradient:#7CFC00:#38F9D7><b>Гарантия привязки к классу</b></gradient>", info, true));

        BotanicItemType[] order = {
                BotanicItemType.COMPOST, BotanicItemType.HOE_2, BotanicItemType.LIFE_JUICE,
                BotanicItemType.HERBAL_SHIELD, BotanicItemType.AXE_2, BotanicItemType.HERBAL_FEED,
                BotanicItemType.NATURE_SPHERE
        };
        int[] slots = {19, 20, 21, 22, 23, 24, 25};
        for (int i = 0; i < order.length; i++) {
            ItemStack it = plugin.getItems().create(order[i], 1);
            inv.setItem(slots[i], it);
            h.getActions().put(slots[i], "recipe:" + order[i].getId());
        }

        putBack(inv, h, 49, "open:hub");
        MenuIcons.apply(inv,h);
        p.openInventory(inv);
    }

    // ==================== ЭКРАН 7: ОПЫТ И ТАБЛИЦА УРОВНЕЙ ====================

    public void openXp(Player p) {
        if(plugin.getProfiles().get(p).isMage()) { mageMenu.levels(p); return; }
        if (plugin.getProfiles().get(p).isSwordsman()) { shadowMenu.levels(p); return; }
        BotanicGuiHolder h = new BotanicGuiHolder("xp", null);
        Inventory inv = createBase(h, "<gradient:#B784FF:#7CFC00><b>Опыт Ботаника</b></gradient> <gray>и источники</gray>", false);

        PlayerProfile pr = plugin.getProfiles().get(p);
        int lvl = pr.isBotanic() ? pr.getLevel() : 0;
        long myXp = pr.isBotanic() ? pr.getXp() : 0;
        long next = pr.isBotanic() ? Progression.nextThreshold(myXp) : Progression.thresholdOfLevel(2);
        inv.setItem(13, Util.item(Material.EXPERIENCE_BOTTLE, "<light_purple><b>Твой запас опыта</b></light_purple>",
                List.of(pr.isBotanic()
                                ? "<gray>Уровень:</gray> <yellow><b>" + lvl + "</b></yellow> <gray>из 20</gray>"
                                : "<gray>Ты ещё не Ботаник — выбери класс!</gray>",
                        "<gray>Всего накоплено опыта:</gray> <gold>" + Util.fmtNum(myXp) + " XP</gold>",
                        "",
                        Progression.bar(Progression.segmentProgress(myXp), 10),
                        next > 0 && myXp < next
                                ? "<gray>До следующего уровня ещё:</gray> <yellow>" + Util.fmtNum(Math.max(0, next - myXp)) + " XP</yellow>"
                                : "<gold>Вы достигли вершины — 20 уровень!</gold>"), true));

        var xpm = plugin.getXpManager();
        // 7 карточек источников в центральном ряду 19..25
        putButton(inv, h, 19, Material.WHEAT, "<green><b>Сбор урожая</b></green> <yellow>+" + xpm.harvestXp() + " XP</yellow>",
                List.of("<gray>За сбор зрелых культур: пшеница,</gray>",
                        "<gray>морковь, картофель, свёкла, нарост.</gray>",
                        "<yellow>Только полностью созревшие!</yellow>",
                        "<gray>Зелёные (незрелые) — 0 опыта.</gray>"), "none");
        h.getActions().remove(19);

        putButton(inv, h, 20, Material.WHEAT_SEEDS, "<green><b>Посадка</b></green> <yellow>+" + xpm.plantXp() + " XP</yellow>",
                List.of("<gray>За посадку культур на грядки (и на</gray>",
                        "<gray>гидропонику с уровня 18).</gray>",
                        "<gray>Анти-спам: на том же месте — раз</gray>",
                        "<gray>в "+plugin.getConfig().getInt("plant-xp-cooldown-seconds")+" с.</gray>"), "none");
        h.getActions().remove(20);

        putButton(inv, h, 21, Material.MILK_BUCKET, "<green><b>Мирные мобы</b></green> <yellow>+" + xpm.passiveXp() + " XP</yellow>",
                List.of("<gray>Курицы, коровы, свиньи, овцы,</gray>",
                        "<gray>кролики, рыбы, жители и другие</gray>",
                        "<gray>мирные животные.</gray>",
                        "<red>За своих прирученных петов — 0.</red>"), "none");
        h.getActions().remove(21);

        putButton(inv, h, 22, Material.FISHING_ROD, "<aqua><b>Рыбалка</b></aqua> <yellow>+" + xpm.fishXp() + " XP</yellow>",
                List.of("<gray>Каждый настоящий улов на крючок:</gray>",
                        "<gray>рыба, сокровище, мусор или моб,</gray>",
                        "<gray>вытянутый удочкой!</gray>"), "none");
        h.getActions().remove(22);

        putButton(inv, h, 23, Material.HAY_BLOCK, "<gold><b>Разведение</b></gold> <yellow>+" + xpm.breedXp() + " XP</yellow>",
                List.of("<gray>Когда два животных у тебя как у</gray>",
                        "<gray>хозяина произвели малыша.</gray>",
                        "<gray>Событие размножения пары.</gray>"), "none");
        h.getActions().remove(23);

        putButton(inv, h, 24, Material.DIAMOND_SWORD, "<red><b>Игроки PvP</b></red> <gold>+" + xpm.playerKillXp() + " XP</gold>",
                List.of("<gray>За убийство другого игрока,</gray>",
                        "<gray>если ты — Ботаник.</gray>",
                        "<gray>Большой бонус за защиту фермы!</gray>"), "none");
        h.getActions().remove(24);

        long hb = xpm.hostileBaseXp();
        long hd = xpm.hostileDivisor();
        putButton(inv, h, 25, Material.ZOMBIE_HEAD, "<red><b>Враги/нейтралы</b></red> <gray>урезаны в 3 раза!</gray>",
                List.of("<gray>Базовый охотничий опыт:</gray> <yellow>" + hb + " XP</yellow>",
                        "<yellow><b>" + hb + " ÷ " + hd + " = " + xpm.hostileRewardXp() + " XP</b></yellow>",
                        "<gray>Формула: базовый " + hb + " ÷ " + hd + " = " + xpm.hostileRewardXp() + " XP (урезан в 3 раза!)</gray>",
                        "",
                        "<gray>Зомби, скелеты, эндермены, пиглины,</gray>",
                        "<gray>пчёлы, неприрученные волки и др.</gray>"), "none");
        h.getActions().remove(25);

        inv.setItem(29, Util.item(Material.BOOK, "<yellow><b>Пороги всех 20 уровней</b></yellow>",
                List.of("<gray>Посмотри точную таблицу XP от 0</gray>",
                        "<gray>до 85 000 на 20 уровне.</gray>"), true));
        h.getActions().put(29, "open:levels");

        List<String> msLore = new ArrayList<>();
        int[] ms = {5, 10, 15, 20};
        for (int m : ms) {
            long req = Progression.thresholdOfLevel(m);
            msLore.add((pr.getXp() >= req ? "<green>✔</green>" : "<gray>•</gray>") + " Ур. " + m + " ★ — <yellow>" + Util.fmtNum(req) + " XP</yellow> <gray>(" + AbilityCatalog.plainMilestoneName(m) + ")</gray>");
        }
        inv.setItem(33, Util.item(Material.NETHER_STAR, "<gold><b>Звёздные вехи пути</b></gold>", msLore, false));

        putBack(inv, h, 49, "open:main");
        MenuIcons.apply(inv,h);
        p.openInventory(inv);
    }

    public void openLevels(Player p) {
        if(plugin.getProfiles().get(p).isMage()) { mageMenu.levels(p); return; }
        if (plugin.getProfiles().get(p).isSwordsman()) { shadowMenu.levels(p); return; }
        BotanicGuiHolder h = new BotanicGuiHolder("levels", null);
        Inventory inv = createBase(h, "<gradient:#7CFC00:#38F9D7><b>Таблица порогов уровней</b></gradient> <gray>(накопленный XP)</gray>", true);

        for (int s : new int[]{10, 19, 28, 37, 16, 25, 34, 43}) {
            inv.setItem(s, Util.filler(Material.LIME_STAINED_GLASS_PANE));
        }

        PlayerProfile pr = plugin.getProfiles().get(p);
        long myXp = pr.isBotanic() ? pr.getXp() : 0;
        int myLvl = pr.getLevel();
        for (int level = 1; level <= 20; level++) {
            long need = Progression.thresholdOfLevel(level);
            boolean ms = Progression.isMilestone(level);
            Material mat = ms ? AbilityCatalog.branchIcon(level) : Material.EXPERIENCE_BOTTLE;
            AbilityInfo ai = AbilityCatalog.byLevel(level);
            List<String> lore = new ArrayList<>();
            if (pr.isBotanic() && level == myLvl) lore.add("<green><b>✔ Твой текущий уровень!</b></green>");
            else if (pr.isBotanic() && level < myLvl) lore.add("<green>✔ Уже пройден</green>");
            else lore.add("<gray>Ещё не достигнут</gray>");
            lore.add("");
            lore.add("<white>Требуется суммарно:</white>");
            lore.add("<yellow><b>" + Util.fmtNum(need) + " XP</b></yellow>");
            if (level > 1) {
                long diff = need - Progression.thresholdOfLevel(level - 1);
                lore.add("<gray>(+" + Util.fmtNum(diff) + " XP от прошлого ур.)</gray>");
            }
            if (ai != null) {
                lore.add("");
                lore.add("<gray>Умение этого уровня:</gray>");
                lore.add("<white>" + ai.getName() + (ms ? " ★" : "") + "</white>");
            }
            lore.add("");
            lore.add("<yellow>Нажми — описание умения</yellow>");
            String name = ms
                    ? "<gradient:#FFD700:#B5FF70><b>★ Уровень " + level + "</b></gradient>"
                    : "<green><b>Уровень " + level + "</b></green>";
            inv.setItem(ABILITY_SLOTS[level - 1], Util.item(mat, name, lore, ms || (pr.isBotanic() && level <= myLvl)));
            h.getActions().put(ABILITY_SLOTS[level - 1], "ability:" + level);
            TwixModels.icon(inv, ABILITY_SLOTS[level - 1], "botanic/skill_" + level);
        }

        putBack(inv, h, 49, "open:xp");
        MenuIcons.apply(inv,h);
        p.openInventory(inv);
    }

    // ==================== ЭКРАН 8: АКТИВНЫЕ УМЕНИЯ И КД ====================

    public void openActives(Player p) {
        if(plugin.getProfiles().get(p).isMage()) { mageMenu.spells(p); return; }
        if (plugin.getProfiles().get(p).isSwordsman()) { shadowMenu.skills(p); return; }
        BotanicGuiHolder h = new BotanicGuiHolder("actives", null);
        Inventory inv = createBase(h, "<gradient:#FFD700:#7CFC00><b>Активные умения</b></gradient> <gray>и перезарядки</gray>", true);

        int lvl = plugin.getProfiles().get(p).getLevel();

        long spCd = ab().cooldownRemaining(p, ru.botanic.ability.AbilityManager.CD_SPIRIT);
        int spiritLeft = plugin.getAbilities().magic().getSpiritRemainingSeconds(p);
        putButton(inv, h, 19, Material.AMETHYST_SHARD, "<green><b>Дух Природы</b></green> <gray>(Ур. 10)</gray>",
                List.of(lvl >= 10 ? "<green>Умение открыто</green>" : "<red>Нужен уровень 10</red>",
                        spiritLeft > 0 ? "<green>Дух сейчас работает ещё " + spiritLeft + " с!</green>" : "<gray>"+setting("spirit.duration-seconds")+" с работы • Радиус "+setting("spirit.radius")+" • Спокойный темп</gray>",
                        spCd > 0 ? "<yellow>Перезарядка (осталось): " + Util.fmtDuration(spCd) + "</yellow>" : "<green>✔ Перезарядка готова (КД "+setting("spirit.cooldown-seconds")+" с)</green>",
                        "",
                        "<yellow>» Нажми — призвать Духа</yellow>",
                        "<gray>Также: /rpg cast spirit</gray>"), true, "cast:spirit");

        long blCd = ab().cooldownRemaining(p, ru.botanic.ability.AbilityManager.CD_BLOOM);
        putButton(inv, h, 21, Material.PINK_PETALS, "<#FF7EB6><b>Цветение</b></#FF7EB6> <gray>(Ульта ур. 15)</gray>",
                List.of(lvl >= 15 ? "<green>Ульта открыта</green>" : "<red>Нужен уровень 15</red>",
                        "<gray>"+setting("bloom.duration-seconds")+" с рост ×3 в радиусе "+setting("bloom.radius")+" + Регенерация II</gray>",
                        blCd > 0 ? "<yellow>Перезарядка: " + Util.fmtDuration(blCd) + "</yellow>" : "<green>✔ Готово! (КД "+setting("bloom.cooldown-seconds")+" с)</green>",
                        "",
                        "<yellow>» Нажми — Цветение!</yellow>",
                        "<gray>В мире: Shift+ПКМ (без Сферы в руке)</gray>"), true, "cast:bloom");

        long foCd = ab().cooldownRemaining(p, ru.botanic.ability.AbilityManager.CD_FOREST);
        putButton(inv, h, 23, Material.NETHER_STAR, "<gradient:#38F9D7:#FFD700><b>Ульта «Лес»</b></gradient> <gray>(Ур. 20)</gray>",
                List.of(lvl >= 20 ? "<gold>✔ Аватар Природы</gold>" : "<red>Нужен уровень 20</red>",
                        "<gray>"+setting("forest.duration-seconds")+" с лозы-щиты (Поглощение), исцеление</gray>",
                        "<gray>союзников (+"+setting("forest.heal-hp")+" HP / "+setting("forest.interval-seconds")+" с) и замедление врагов</gray>",
                        "<aqua>Скорость: ×2 бег • ×5 плавание</aqua>",
                        foCd > 0 ? "<yellow>Перезарядка: " + Util.fmtDuration(foCd) + "</yellow>" : "<green>✔ Готово! (КД "+setting("forest.cooldown-seconds")+" с)</green>",
                        "",
                        "<yellow>» Нажми — запустить «Лес»</yellow>",
                        "<gray>В мире: ПКМ Сферой Природы без Shift</gray>"), true, "cast:forest");

        long scCd = ab().cooldownRemaining(p, ru.botanic.ability.AbilityManager.CD_SPHERE);
        putButton(inv, h, 25, Material.HEART_OF_THE_SEA, "<aqua><b>Сфера Природы</b></aqua> <gray>(Ур. 20)</gray>",
                List.of(lvl >= 20 ? "<green>Доступна!</green>" : "<red>Нужен уровень 20</red>",
                        "<gray>Shift с Сферой в руке: мгновенный рост</gray>",
                        "<gray>пшеницы и овощей в радиусе 10!</gray>",
                        scCd > 0 ? "<yellow>Откат: " + String.format(Locale.ROOT, "%.1f", scCd / 1000.0) + " с</yellow>" : "<green>✔ Готова! (КД "+setting("sphere.cooldown-seconds")+" с)</green>",
                        "",
                        "<yellow>» Нажми — рост через Сферу</yellow>",
                        "<gray>(нужна Сфера в основной руке)</gray>"), true, "cast:sphere");

        inv.setItem(13, Util.item(Material.CLOCK, "<gold><b>Кулдауны сохраняются!</b></gold>",
                List.of("<gray>Перезарядки умений хранятся в файле</gray>",
                        "<gray>твоего профиля, поэтому перезаход на</gray>",
                        "<gray>сервер не обнуляет время отката.</gray>"), false));

        putBack(inv, h, 49, "open:hub");
        MenuIcons.apply(inv,h);
        p.openInventory(inv);
    }

    // ==================== ПОСТРОЕНИЕ БАЗЫ И КНОПОК ====================

    private ru.botanic.ability.AbilityManager ab() {
        return plugin.getAbilities();
    }

    Inventory createBase(BotanicGuiHolder holder, String titleMini, boolean innerDarkGlass) {
        Inventory inv = Bukkit.createInventory(holder, 54, Util.mm(titleMini));
        holder.bindInventory(inv);

        for (int s = 0; s < 54; s++) {
            boolean border = s < 9 || s >= 45 || s % 9 == 0 || s % 9 == 8;
            if (border) {
                inv.setItem(s, Util.filler(Material.GREEN_STAINED_GLASS_PANE));
            } else {
                inv.setItem(s, Util.filler(innerDarkGlass ? Material.BLACK_STAINED_GLASS_PANE : Material.GRAY_STAINED_GLASS_PANE));
            }
        }
        inv.setItem(0, Util.filler(Material.LIME_STAINED_GLASS_PANE));
        inv.setItem(8, Util.filler(Material.LIME_STAINED_GLASS_PANE));
        inv.setItem(45, Util.filler(Material.LIME_STAINED_GLASS_PANE));
        inv.setItem(53, Util.filler(Material.LIME_STAINED_GLASS_PANE));
        return inv;
    }

    void putButton(Inventory inv, BotanicGuiHolder h, int slot, Material mat, String name, List<String> lore, String action) {
        putButton(inv, h, slot, mat, name, lore, false, action);
    }

    void putButton(Inventory inv, BotanicGuiHolder h, int slot, Material mat, String name, List<String> lore, boolean glint, String action) {
        inv.setItem(slot, Util.item(mat, name, lore, glint));
        if (action != null && action.startsWith("cast:")) {
            String id = switch (action) {
                case "cast:spirit" -> "skill_10";
                case "cast:bloom" -> "skill_15";
                case "cast:forest" -> "forest";
                case "cast:sphere" -> "growth";
                default -> null;
            };
            if (id != null) TwixModels.icon(inv, slot, "botanic/" + id);
        }
        h.getActions().put(slot, action);
    }

    private void putBack(Inventory inv, BotanicGuiHolder h, int slot, String action) {
        putButton(inv, h, slot, Material.ARROW, "<green>« Назад</green>",
                List.of("<gray>Вернуться к предыдущему экрану</gray>"), false, action);
    }

    // ==================== ОБРАБОТКА КЛИКОВ (БЕЗОПАСНО) ====================

    @EventHandler(priority = EventPriority.LOWEST)
    public void onClick(InventoryClickEvent e) {
        Inventory top = e.getView().getTopInventory();
        if (!(top.getHolder() instanceof BotanicGuiHolder h)) return;

        // Отменяем ЛЮБЫЕ клики в нашем меню — ни украсть, ни шифт-кликнуть предмет нельзя!
        e.setCancelled(true);

        int raw = e.getRawSlot();
        if (raw < 0 || raw >= top.getSize()) return;
        if (!e.isLeftClick() && !e.isRightClick()) return;
        if (e.getClick() == org.bukkit.event.inventory.ClickType.NUMBER_KEY
                || e.getClick() == org.bukkit.event.inventory.ClickType.SWAP_OFFHAND) return;

        String action = h.getActions().get(raw);
        if (action == null || action.equals("none")) return;
        if (!(e.getWhoClicked() instanceof Player p)) return;

        p.getWorld().playSound(p.getLocation(), org.bukkit.Sound.BLOCK_NOTE_BLOCK_PLING, 0.5f, 1.4f);
        executeAction(p, action, e.getView());
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onDrag(InventoryDragEvent e) {
        if (e.getInventory().getHolder() instanceof BotanicGuiHolder) {
            e.setCancelled(true);
            return;
        }
        for (int raw : e.getRawSlots()) {
            if (raw < e.getView().getTopInventory().getSize()
                    && e.getView().getTopInventory().getHolder() instanceof BotanicGuiHolder) {
                e.setCancelled(true);
                return;
            }
        }
    }

    private void executeAction(Player p, String action, org.bukkit.inventory.InventoryView view) {
        if(action.startsWith("mage:") && plugin.getProfiles().get(p).isMage()) {
            Bukkit.getScheduler().runTask(plugin,()->{
                if(!p.isOnline() || !plugin.getProfiles().get(p).isMage()) return;
                if(action.startsWith("mage:select:")) plugin.mage().select(p,ru.botanic.mage.Spell.valueOf(action.substring(12)));
                else if(action.startsWith("mage:recipe:")) openMageRecipe(p,action.substring(12));
            });
            return;
        }
        if (action.startsWith("open:")) {
            String s = action.substring(5);
            switch (s) {
                case "main" -> openMain(p);
                case "hub" -> { if (plugin.getProfiles().get(p).isBotanic()) openHub(p); else openChoose(p); }
                case "choose" -> openChoose(p);
                case "abilities" -> openAbilities(p);
                case "branches" -> openBranches(p);
                case "recipes" -> openRecipes(p);
                case "items" -> openItems(p);
                case "xp" -> openXp(p);
                case "levels" -> openLevels(p);
                case "actives" -> openActives(p);
                default -> openMain(p);
            }
            return;
        }
        if (action.startsWith("choose:")) {
            RpgClass cls = RpgClass.byId(action.substring(7));
            boolean ok = plugin.getClasses().chooseClass(p, cls);
            if (ok) {
                openMain(p);
            }
            return;
        }
        if (action.startsWith("ability:")) {
            try {
                openAbilityDetail(p, Integer.parseInt(action.substring(8)));
            } catch (Exception ex) { openAbilities(p); }
            return;
        }
        if (action.startsWith("recipe:")) {
            openRecipeDetail(p, action.substring(7));
            return;
        }
        if (action.startsWith("cast:")) {
            String target = action.substring(5);
            boolean ok;
            if (target.equals("sphere")) {
                ok = plugin.getAbilities().farm().activateNatureSphere(p) >= 0;
            } else {
                ok = plugin.getAbilities().castNamed(p, target);
            }
            // Перерисовываем текущий экран с обновлённым таймером перезарядки!
            if (view != null && view.getTopInventory().getHolder() instanceof BotanicGuiHolder cur) {
                String ref = cur.getRef();
                switch (cur.getScreen()) {
                    case "ability" -> { try { openAbilityDetail(p, Integer.parseInt(ref)); } catch (Exception ex) { openAbilities(p); } }
                    case "actives" -> openActives(p);
                    default -> openActives(p);
                }
            }
            return;
        }
        if (action.equals("help")) {
            printHelp(p);
        }
    }

    public void printHelp(Player p) {
        p.sendMessage(Component.text(" "));
        p.sendMessage(Util.mm("<green>✦</green><dark_green>━━━━━━━━━━━━━━</dark_green> <white><b>ПАМЯТКА БОТАНИКА</b></white> <dark_green>━━━━━━━━━━━━━━</dark_green> <green>✦</green>"));
        p.sendMessage(Util.mm("<yellow>1. Фермерство:</yellow> <white>сей (по +4 XP) и собирай зрелое (+10 XP).</white>"));
        p.sendMessage(Util.mm("<gray>   Ур.4 — ПКМ по грядке подсвечивает зрелое на 5 с.</gray>"));
        p.sendMessage(Util.mm("<gray>   Ур.8 — ПКМ по зрелой культуре собирает и пересаживает.</gray>"));
        p.sendMessage(Util.mm("<yellow>2. Активные клавиши:</yellow>"));
        p.sendMessage(Util.mm("<gray>   • <green>/rpg cast spirit</green> — Дух Природы (ур. 10, "+setting("spirit.duration-seconds")+" с, КД "+setting("spirit.cooldown-seconds")+" с).</gray>"));
        p.sendMessage(Util.mm("<gray>   • <#FF7EB6>Shift+ПКМ</#FF7EB6> (не с Сферой) — Цветение (ур. 15, КД "+setting("bloom.cooldown-seconds")+" с).</gray>"));
        p.sendMessage(Util.mm("<gray>   • <yellow>Shift</yellow> с <aqua>Сферой Природы</aqua> в руке — рост в "+setting("sphere.radius")+" блоках (КД "+setting("sphere.cooldown-seconds")+" с).</gray>"));
        p.sendMessage(Util.mm("<gray>   • <yellow>ПКМ</yellow> без Shift с <aqua>Сферой</aqua> — ульта «Лес» (ур. 20, "+setting("forest.duration-seconds")+" с, КД "+setting("forest.cooldown-seconds")+" с).</gray>"));
        p.sendMessage(Util.mm("<gray>     Бонус «Леса»: <aqua>×2 скорость бега</aqua> и <aqua>×5 скорость плавания</aqua>!</gray>"));
        p.sendMessage(Util.mm("<gray>   • Кнопки в /rpg («Активные умения и КД») делают то же самое мышкой!</gray>"));
        p.sendMessage(Util.mm("<yellow>3. Инструменты ×2:</yellow> <gray>мотыга ПКМ — 3×3 и ×2 урожай;</gray>"));
        p.sendMessage(Util.mm("<gray>   топор ломает дерево на ×2 дропа, ПКМ саженец — дерево мгновенно.</gray>"));
        p.sendMessage(Util.mm("<green>✦</green><dark_green>━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━</dark_green> <green>✦</green>"));
    }
}
