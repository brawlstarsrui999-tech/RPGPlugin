package ru.botanic.gui;

import ru.botanic.items.TwixModels;
import ru.botanic.mage.MageRules;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.SkullMeta;
import ru.botanic.RPGPlugin;
import ru.botanic.Util;
import ru.botanic.mage.MageItems;
import ru.botanic.mage.Spell;
import ru.botanic.model.Progression;

import java.util.List;

final class MageMenu {
    private static final String TITLE="<gradient:#47E6FF:#ABA0FF:#FFD585><b>";
    private final RPGPlugin plugin;
    private final GUIManager gui;

    MageMenu(RPGPlugin plugin,GUIManager gui) { this.plugin=plugin; this.gui=gui; }

    private Inventory base(BotanicGuiHolder holder,String title) {
        Inventory inv=gui.createBase(holder,TITLE+title+"</b></gradient>",true);
        var frame=Util.filler(Material.BLUE_STAINED_GLASS_PANE);
        for(int i=0;i<54;i++) if(i<9 || i>=45 || i%9==0 || i%9==8) inv.setItem(i,frame);
        for(int corner:new int[]{0,8,45,53}) inv.setItem(corner,Util.filler(Material.CYAN_STAINED_GLASS_PANE));
        return inv;
    }
    private void back(Inventory inv,BotanicGuiHolder h) {
        gui.putButton(inv,h,49,Material.ARROW,"<aqua>« Меню Мага",List.of(),"open:main");
    }

    void hub(Player p) {
        var profile=plugin.getProfiles().get(p);
        var h=new BotanicGuiHolder("mage-hub",null);
        var inv=base(h,"Маг ❖ Академия стихий");
        var head=Util.item(Material.PLAYER_HEAD,TITLE+p.getName()+"</b></gradient>",
                "<gray>Класс • <aqua>Маг","<gray>Уровень • <gold>"+profile.getLevel(),
                "<gray>Опыт • <gold>"+Util.fmtNum(profile.getXp())+" XP", plugin.getXp().dailyProgress(profile));
        head.editMeta(SkullMeta.class,m->m.setOwningPlayer(p));
        inv.setItem(13,head);
        gui.putButton(inv,h,20,Material.ENCHANTED_BOOK,"<aqua><b>Заклинания Мага",
                List.of("<gray>Выбери заклинание для посоха","<white>» Открыть"),"open:abilities");
        gui.putButton(inv,h,24,Material.CRAFTING_TABLE,"<gold><b>Рецепты Мага",
                List.of("<gray>Посохи и Печь маны"),"open:recipes");
        gui.putButton(inv,h,29,Material.DIAMOND_SHOVEL,"<aqua><b>Посохи и мана",
                List.of("<gray>Ёмкость, уровни и материалы"),"open:items");
        TwixModels.icon(inv,29,"mage/staff_diamond");
        gui.putButton(inv,h,22,Material.EXPERIENCE_BOTTLE,"<gold><b>Опыт и 20 уровней",
                List.of("<gray>Таблица накопительного опыта"),"open:xp");
        gui.putButton(inv,h,33,Material.CLOCK,"<gold><b>Активные умения и КД",
                List.of("<gray>Расход маны и готовность"),"open:actives");
        inv.setItem(40,Util.item(Material.WRITABLE_BOOK,"<white><b>Памятка Мага",
                "<gray>ПКМ посохом • выбор заклинания","<gray>ЛКМ посохом • применение",
                "<aqua>В воде посох восстанавливает "+(int)plugin.mage().rules().value("water-mana-per-second")+" маны/с"));
        gui.putButton(inv,h,49,Material.GRASS_BLOCK,"<gray>Классы",List.of("<gray>Все классы сервера"),"open:choose");
        MenuIcons.apply(inv,h);
        p.openInventory(inv);
    }

    void spells(Player p) {
        var profile=plugin.getProfiles().get(p);
        var h=new BotanicGuiHolder("mage-spells",null);
        var inv=base(h,"Маг ❖ Заклинания");
        inv.setItem(13,Util.item(Material.BOOK,TITLE+"Гримуар</b></gradient>",
                "<gray>Выбранное заклинание • <aqua>"+profile.getSelectedSpell().title,
                "<gray>После выбора примени его ЛКМ с посохом"));
        MageRules rules=plugin.mage().rules();
        int index=0;
        for(Spell spell:Spell.values()) {
            boolean unlocked=profile.getLevel()>=spell.level;
            int slot=20+(index/5)*9+index%5;
            List<String> lore=List.of("<gray>"+rules.description(spell,profile.getLevel()),
                    unlocked?"<green>Открыто • Ур. "+spell.level:"<red>Закрыто • Требуется уровень "+spell.level,
                    spell==Spell.RUNE?"<light_purple>Пассивное умение":"<aqua>"+rules.cost(spell)+" маны <gray>• <gold>КД "+MageRules.n(rules.cooldown(spell)/1000.0)+" с",
                    unlocked && spell!=Spell.RUNE ? "<yellow>"+plugin.mage().readiness(p,spell) : "");
            gui.putButton(inv,h,slot,unlocked?spell.icon:Material.GRAY_DYE,
                    "<aqua><b>"+spell.title,lore,spell==profile.getSelectedSpell(),unlocked?"mage:select:"+spell.name():"none");
            TwixModels.icon(inv,slot,"mage/"+spell.name());
            index++;
        }
        inv.setItem(40,Util.item(Material.GLOWSTONE_DUST,"<light_purple><b>Поток маны",
                profile.getLevel()>=rules.passiveLevel()?"<green>Пассивное умение":"<red>Откроется на уровне "+rules.passiveLevel(),
                "<aqua>+"+rules.passiveMana()+" маны каждые "+MageRules.n(rules.passiveTicks()/20.0)+" с",
                "<gray>Держи посох в основной руке • любое измерение"));
        TwixModels.icon(inv,40,"menu/passive");
        back(inv,h);
        MenuIcons.apply(inv,h);
        p.openInventory(inv);
    }

    void recipes(Player p) {
        var h=new BotanicGuiHolder("mage-recipes",null);
        var inv=base(h,"Маг ❖ Мастерская");
        int slot=20;
        for(var staff:MageItems.Staff.values()) {
            gui.putButton(inv,h,slot,staff.icon,"<"+staff.color+"><b>"+staff.label+" посох",
                    List.of("<gray>Уровень "+staff.level,"<aqua>"+plugin.mage().items().capacity(staff)+" маны","<white>» Рецепт"),"mage:recipe:"+staff.name());
            TwixModels.icon(inv,slot++,"mage/staff_"+staff.name());
        }
        gui.putButton(inv,h,31,Material.FURNACE,TITLE+"Печь маны</b></gradient>",
                List.of("<gray>Уровень 15","<aqua>Зарядка за "+MageRules.n(plugin.mage().items().chargeSeconds())+" с • одно применение "+plugin.mage().items().chargeMana()+" маны","<white>» Рецепт"),"mage:recipe:furnace");
        TwixModels.icon(inv,31,"mage/furnace");
        back(inv,h);
        MenuIcons.apply(inv,h);
        p.openInventory(inv);
    }

    void recipe(Player p,String id) {
        boolean furnace=id.equals("furnace");
        var staff=furnace?null:MageItems.Staff.valueOf(id);
        var h=new BotanicGuiHolder("mage-recipe",null);
        var inv=base(h,furnace?"Рецепт ❖ Печь маны":"Рецепт ❖ "+staff.label+" посох");
        Material ring=furnace?Material.NETHERITE_INGOT:staff.ingredient==null?Material.OAK_PLANKS:staff.ingredient;
        for(int slot:new int[]{11,12,13,20,22,29,30,31}) inv.setItem(slot,new ItemStack(ring));
        inv.setItem(21,new ItemStack(furnace?Material.FURNACE:staff.icon));
        inv.setItem(24,new ItemStack(Material.ARROW));
        inv.setItem(25,furnace?plugin.mage().items().furnaceItem():plugin.mage().items().create(staff));
        if(furnace) inv.setItem(40,Util.item(Material.WATER_BUCKET,"<aqua>Как заряжать посох",
                "<gray>Первый слот • посох", "<gold>Полная зарядка • одно восстановление "+plugin.mage().items().chargeMana()+" маны","<gray>Второй слот • ведро воды","<gray>Пустое ведро забери справа",
                "<aqua>У воды ведро не требуется"));
        else if(staff.ingredient==null) inv.setItem(40,Util.item(Material.OAK_PLANKS,"<gold>Подойдут доски любой породы"));
        gui.putButton(inv,h,49,Material.ARROW,"<aqua>« Рецепты",List.of(),"open:recipes");
        MenuIcons.apply(inv,h);
        p.openInventory(inv);
    }

    void levels(Player p) {
        var h=new BotanicGuiHolder("mage-levels",null);
        var inv=base(h,"Маг ❖ Опыт и ступени");
        int current=plugin.getProfiles().get(p).getLevel();
        for(int level=1;level<=20;level++) {
            int rank=level;
            var spell=java.util.Arrays.stream(Spell.values()).filter(s->s.level==rank).findFirst().orElse(null);
            int slot=11+(level-1)/5*9+(level-1)%5;
            inv.setItem(slot,Util.item(level>current?Material.GRAY_DYE:spell==null?Material.AMETHYST_SHARD:spell.icon,
                    "<aqua><b>Уровень "+level,"<gold>"+Util.fmtNum(Progression.thresholdOfLevel(level))+" XP всего",
                    (spell==null?"<gray>Усиление открытых заклинаний":"<white>"+spell.title)
                    +(level==plugin.mage().rules().passiveLevel()?" <aqua>• Поток маны":"")));
            if(spell!=null) TwixModels.icon(inv,slot,"mage/"+spell.name());
            else TwixModels.icon(inv,slot,"menu/upgrade");
        }
        inv.setItem(47,Util.item(Material.EXPERIENCE_BOTTLE,"<gold>Источники опыта",
                "<gray>Собирай обычные сферы опыта",
                "<aqua>×"+plugin.getConfig().getInt("mage.vanilla-xp-multiplier",5)+" классового XP за единицу опыта"));
        back(inv,h);
        MenuIcons.apply(inv,h);
        p.openInventory(inv);
    }
}
