package ru.botanic.mage;

import org.bukkit.configuration.ConfigurationSection;
import java.util.Locale;

public record MageRules(ConfigurationSection config) {
    public double value(String path) {
        double n = config.getDouble(path);
        return Double.isFinite(n) ? Math.max(0,n) : 0;
    }
    public int count(String path) { return (int)Math.min(value(path),64); }
    public double stat(Spell spell,String key) {
        return value("spells."+spell.name().toLowerCase(Locale.ROOT)+"."+key);
    }
    public int cost(Spell spell) { return (int)stat(spell,"mana"); }
    public long cooldown(Spell spell) { return Math.round(stat(spell,"cooldown-seconds")*1000); }
    public long duration(Spell spell,int level) {
        return Math.round(1000*(stat(spell,"duration-seconds")+spell.bonus(level)*stat(spell,"bonus-seconds")));
    }
    public double radius(Spell spell,int level) {
        return stat(spell,"radius")+spell.bonus(level)*stat(spell,"bonus-radius");
    }
    public double damage(Spell spell) { return stat(spell,"damage-hp")*value("damage-multiplier"); }
    public double fireDamage() { return stat(Spell.RESONANCE,"fire-damage-hp")*value("damage-multiplier"); }
    public int passiveLevel() { return Math.max(1,config.getInt("passive.level")); }
    public int passiveTicks() { return Math.max(2,(int)Math.round(value("passive.interval-seconds")*20)); }
    public int passiveMana() { return (int)value("passive.mana"); }
    public static String n(double v) { return java.math.BigDecimal.valueOf(v).stripTrailingZeros().toPlainString().replace('.',','); }
    public String description(Spell spell, int level) {
        String time=n(duration(spell,level)/1000.0)+" с";
        return switch(spell) {
            case FIREFLY -> "Ночное зрение • "+time;
            case FIREBALL -> "Огненный шар • "+n(damage(spell))+" HP до брони";
            case BUILD_FLIGHT -> "Полёт • "+time+" • до удара или получения урона";
            case FEATHER -> "Медленное падение • "+time;
            case MAGNET -> "Притяжение предметов • радиус "+n(radius(spell,level))+" бл.";
            case COMBAT_FLIGHT -> "Левитация • "+time+" и плавный спуск";
            case BARRIER -> "Снижение урона на "+n(Math.min(100,stat(spell,"reduction-percent")))+"% • "+time;
            case RIFT -> "Шаг на "+n(stat(spell,"distance"))+" бл. • через "+n(stat(spell,"delay-seconds"))+" с взрыв на "+n(damage(spell))+" HP";
            case RUNE -> "Метка на "+time+" • Фаербол или Разлом +"+n(damage(spell))+" HP";
            case RESONANCE -> count("spells.resonance.waves")+" волн по "+n(damage(spell))+" HP • до "+count("spells.resonance.max-hits")+" на цель • огонь "+n(fireDamage())+" HP";
        };
    }
}
