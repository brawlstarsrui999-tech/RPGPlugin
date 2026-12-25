package ru.botanic.command;

import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import ru.botanic.RPGPlugin;
import ru.botanic.Util;
import ru.botanic.model.RpgClass;
import ru.botanic.items.BotanicItemType;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

public class RpgCommand implements CommandExecutor, TabCompleter {
    private final RPGPlugin plugin;

    public RpgCommand(RPGPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String[] args) {
        if (args.length == 0) {
            if (!(sender instanceof Player p)) {
                sender.sendMessage("RPGPlugin — команды администратора: /rpg admin (choose, xp, setxp, give, reset, info)");
                return true;
            }
            plugin.getGui().openMain(p);
            return true;
        }

        String first = args[0].toLowerCase(Locale.ROOT);
        switch (first) {
            case "menu", "м" -> {
                if (sender instanceof Player p) plugin.getGui().openMain(p);
                else sender.sendMessage("Только для игроков.");
            }
            case "class", "classes" -> {
                if (sender instanceof Player p) plugin.getGui().openChoose(p);
                else sender.sendMessage("Только для игроков.");
            }
            case "abilities", "skills", "um" -> {
                if (sender instanceof Player p) plugin.getGui().openAbilities(p);
                else sender.sendMessage("Только для игроков.");
            }
            case "branches", "vetki" -> {
                if (sender instanceof Player p) plugin.getGui().openBranches(p);
                else sender.sendMessage("Только для игроков.");
            }
            case "recipes", "crafts" -> {
                if (sender instanceof Player p) plugin.getGui().openRecipes(p);
                else sender.sendMessage("Только для игроков.");
            }
            case "xp" -> {
                if (sender instanceof Player p) plugin.getGui().openXp(p);
                else sender.sendMessage("Только для игроков.");
            }
            case "ult", "ульта" -> {
                if (!(sender instanceof Player p)) {
                    sender.sendMessage("Только игроки могут использовать ульту.");
                    return true;
                }
                plugin.getAbilities().magic().activateForest(p);
            }
            case "cast" -> {
                if (!(sender instanceof Player p)) {
                    sender.sendMessage("Только игроки могут применять свои умения.");
                    return true;
                }
                if (args.length < 2) {
                    p.sendMessage(Util.mm("<yellow>Использование:</yellow> <green>/rpg cast spirit</green>, <green>bloom</green> или <green>forest</green>"));
                    return true;
                }
                plugin.getAbilities().castNamed(p, args[1]);
            }
            case "admin", "a" -> handleAdmin(sender, args);
            default -> {
                if (sender instanceof Player p) plugin.getGui().openMain(p);
                else sender.sendMessage("Неизвестная команда. Используй /rpg");
            }
        }
        return true;
    }

    private boolean isAdmin(CommandSender s) {
        return s.isOp() || s.hasPermission("rpgplugin.admin");
    }

    private void handleAdmin(CommandSender sender, String[] args) {
        if (!isAdmin(sender)) {
            sender.sendMessage(Util.mm("<red>✘ Нет прав.</red>"));
            return;
        }
        if (args.length < 2) {
            sender.sendMessage(Util.mm("<yellow>Команды:</yellow> <white>choose, xp, setxp, give, reset, info</white>"));
            return;
        }
        String sub = args[1].toLowerCase(Locale.ROOT);
        if (sub.equals("clear") || sub.equals("resetalltest")) {
            return;
        }

        if (args.length < 3) {
            sender.sendMessage(Util.mm("<yellow>Укажи ник игрока после команды «" + sub + "».</yellow>"));
            return;
        }
        Player target = Bukkit.getPlayerExact(args[2]);
        if (target == null) {
            target = Bukkit.getPlayer(args[2]);
        }
        if (target == null) {
            sender.sendMessage(Util.mm("<red>Игрок «" + args[2] + "» сейчас не найден на сервере (должен быть онлайн).</red>"));
            return;
        }

        switch (sub) {
            case "choose" -> {
                RpgClass cls = args.length > 3 ? RpgClass.byId(args[3]) : RpgClass.BOTANIC;
                if (cls == null || !cls.isEnabled()) { sender.sendMessage("Доступны botanic, swordsman и mage."); return; }
                boolean ok = plugin.getClasses().chooseClass(target, cls);
                sender.sendMessage(ok ? "✔ Игроку " + target.getName() + " выбран класс " + cls.getDisplayName() + "."
                        : "✘ Игрок " + target.getName() + " уже имеет класс (" + plugin.getProfiles().get(target).getClassId() + ").");
            }
            case "xp", "addxp" -> {
                if (args.length < 4) { sender.sendMessage("Укажи количество XP."); return; }
                long amount = parseLong(args[3], sender);
                if (amount == Long.MIN_VALUE) return;
                if (plugin.getProfiles().get(target).getClassId() == null) {
                    sender.sendMessage("✘ Игрок " + target.getName() + " ещё не выбрал класс. Сначала: /rpg admin choose " + target.getName());
                    return;
                }
                long before = plugin.getProfiles().get(target).getXp();
                plugin.getXpManager().addXp(target, amount, "Опыт");
                long credited = plugin.getProfiles().get(target).getXp() - before;
                sender.sendMessage("✔ Игроку " + target.getName() + " начислено " + credited + " XP (теперь ур. "
                        + plugin.getProfiles().get(target).getLevel() + ", опыт " + plugin.getProfiles().get(target).getXp() + ").");
            }
            case "setxp", "setlevelxp" -> {
                if (args.length < 4) { sender.sendMessage("Укажи количество XP."); return; }
                long amount = parseLong(args[3], sender);
                if (amount == Long.MIN_VALUE) return;
                if (plugin.getProfiles().get(target).getClassId() == null) {
                    sender.sendMessage("✘ Игрок ещё не выбрал класс. Сначала: /rpg admin choose " + target.getName());
                    return;
                }
                plugin.getXpManager().setXp(target, Math.max(0L, amount), "Установка админом");
                sender.sendMessage("✔ У игрока " + target.getName() + " установлено " + plugin.getProfiles().get(target).getXp()
                        + " XP (уровень " + plugin.getProfiles().get(target).getLevel() + ").");
            }
            case "setlevel", "level" -> {
                if (args.length < 4) { sender.sendMessage("Укажи уровень 1..20."); return; }
                int lvl = (int) parseLong(args[3], sender);
                if (lvl < 1 || lvl > 20) { sender.sendMessage("Уровень должен быть от 1 до 20."); return; }
                if (plugin.getProfiles().get(target).getClassId() == null) {
                    sender.sendMessage("✘ Игрок ещё не выбрал класс. Сначала: /rpg admin choose " + target.getName());
                    return;
                }
                long threshold = plugin.getProfiles().get(target).isSwordsman()
                        ? plugin.rules().rank(lvl).xp() : ru.botanic.model.Progression.thresholdOfLevel(lvl);
                plugin.getXpManager().setXp(target, threshold, "Уровень");
                sender.sendMessage("✔ Установлен " + lvl + " уровень игроку " + target.getName() + " (порог XP: "
                        + threshold + ").");
            }
            case "give" -> {
                if (args.length < 4) { sender.sendMessage("Укажи id предмета (hoe2, axe2, sphere, compost, life_juice, shield, feed)."); return; }
                BotanicItemType t = BotanicItemType.byId(args[3]);
                if (t == null) {
                    sender.sendMessage("✘ Неизвестный id предмета: " + args[3]);
                    return;
                }
                plugin.getXpManager().giveOrDrop(target, plugin.getItems().create(t, 1));
                sender.sendMessage("✔ Предмет " + t.getId() + " выдан игроку " + target.getName() + ".");
            }
            case "reset" -> {
                plugin.getProfiles().resetProfile(target);
                sender.sendMessage("✔ Класс, уровень, опыт и перезарядки игрока " + target.getName() + " сброшены. Он снова может выбрать класс.");
                target.sendMessage(Util.mm("<yellow>Администратор сбросил твой класс и прогресс. Используй /rpg для выбора!</yellow>"));
            }
            case "info" -> {
                var pr = plugin.getProfiles().get(target);
                sender.sendMessage(Util.mm("<green>Игрок " + target.getName() + ":</green> класс = "
                        + (pr.getClassId() != null ? pr.getClassId() : "не выбран")
                        + ", уровень = " + pr.getLevel() + ", XP = " + pr.getXp()
                        + ", ботаник = " + pr.isBotanic()));
            }
            default -> sender.sendMessage("Неизвестная админ-подкоманда.");
        }
    }

    private long parseLong(String raw, CommandSender sender) {
        try {
            return Long.parseLong(raw);
        } catch (Exception e) {
            sender.sendMessage("✘ Некорректное число: " + raw);
            return Long.MIN_VALUE;
        }
    }

    @Nullable
    @Override
    public List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command, @NotNull String alias, @NotNull String[] args) {
        List<String> out = new ArrayList<>();
        if (args.length == 1) {
            String[] base = {"menu", "class", "abilities", "branches", "recipes", "xp", "cast", "ult"};
            for (String s : base) if (s.startsWith(firstLower(args[0]))) out.add(s);
            if (isAdmin(sender) && "admin".startsWith(firstLower(args[0]))) out.add("admin");
            return out;
        }
        String a0 = args[0].toLowerCase(Locale.ROOT);
        if (args.length == 2 && a0.equals("cast")) {
            for (String s : List.of("spirit", "bloom", "forest")) {
                if (s.startsWith(firstLower(args[1]))) out.add(s);
            }
            return out;
        }
        if (a0.equals("admin") && isAdmin(sender)) {
            if (args.length == 2) {
                for (String s : List.of("choose", "xp", "addxp", "setxp", "setlevel", "give", "reset", "info")) {
                    if (s.startsWith(firstLower(args[1]))) out.add(s);
                }
                return out;
            }
            String sub = args[1].toLowerCase(Locale.ROOT);
            if (args.length == 3) {
                String pref = firstLower(args[2]);
                for (Player p : Bukkit.getOnlinePlayers()) {
                    if (p.getName().toLowerCase(Locale.ROOT).startsWith(pref)) out.add(p.getName());
                }
                return out;
            }
            if (args.length == 4) {
                if (sub.equals("choose")) return List.of("botanic", "swordsman", "mage");
                if (sub.equals("give")) {
                    for (BotanicItemType t : BotanicItemType.values()) {
                        if (t.getId().startsWith(firstLower(args[3]))) out.add(t.getId());
                    }
                } else if (sub.equals("setlevel")) {
                    return List.of("1", "2", "5", "10", "15", "16", "20");
                } else if (sub.equals("xp") || sub.equals("setxp") || sub.equals("addxp")) {
                    return List.of("750", "1500", "6000", "30000", "55000", "85000");
                }
            }
        }
        return out;
    }

    private String firstLower(String s) { return s == null ? "" : s.toLowerCase(Locale.ROOT); }
}
