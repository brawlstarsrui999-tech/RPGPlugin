package ru.botanic.shadow;

import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Vector;
import org.junit.jupiter.api.Test;
import ru.botanic.model.Progression;

import java.io.File;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class RulesTest {
    private final ShadowRules rules = new ShadowRules(YamlConfiguration
            .loadConfiguration(new File("src/main/resources/config.yml")).getConfigurationSection("swordsman"));

    @Test void existingBotanicConfigInheritsNewDefaults() {
        var old = new YamlConfiguration();
        old.set("xp.harvest", 12);
        old.setDefaults(YamlConfiguration.loadConfiguration(new File("src/main/resources/config.yml")));
        var merged = new ShadowRules(old.getConfigurationSection("swordsman"));
        assertEquals(12, old.getInt("xp.harvest"));
        assertEquals(7000, merged.reward("ENDER_DRAGON", true));
        assertEquals(36.25, merged.rank(20).slash());
        assertEquals(84000, merged.millis("slash.cooldown"));
    }

    @Test void migrateOnlyOldDefaults() {
        var config = new YamlConfiguration();
        config.setDefaults(YamlConfiguration.loadConfiguration(new File("src/main/resources/config.yml")));
        config.set("swordsman.slash.distance", 7);
        config.set("swordsman.slash.width", 9);
        config.set("swordsman.range", java.util.List.of(0,0,0,0,0,0,0,0,0,20,20,24,24,24,24,24,24,28,28,28));
        assertTrue(ShadowRules.upgrade(config));
        assertEquals(8, config.getInt("swordsman.slash.distance"));
        assertEquals(9, config.getInt("swordsman.slash.width"));
        assertEquals(30, config.getIntegerList("swordsman.range").getLast());
        assertFalse(ShadowRules.upgrade(config));
    }

    @Test void allThresholdsAndDamageBeforeArmor() {
        for (int i=1; i<=20; i++) {
            var r = rules.rank(i);
            assertEquals(Progression.thresholdOfLevel(i), r.xp());
            assertEquals(i, rules.level(r.xp()));
            if (i > 1) assertEquals(i-1, rules.level(r.xp()-1));
            assertEquals(2.5*(i < 5 ? 0 : 7 + (i-5)*.5), r.slash());
            assertEquals(2.5*(i < 10 ? 0 : 7 + (i-10)*.5), r.spear());
            assertEquals(2.5*(i < 15 ? 0 : i == 20 ? 18 : 9 + (i-15)*.5), r.blade());
            assertEquals(i < 10 ? 0 : i < 15 ? 2 : i < 20 ? 3 : 4, r.capacity());
            assertEquals(i < 10 ? 0 : i < 12 ? 22 : i < 18 ? 26 : 30, r.range());
            assertEquals(i < 2 ? 0 : i < 4 ? 2 : i < 8 ? 4 : i < 13 ? 6 : i < 16 ? 8 : 10, r.sword());
            assertEquals(i < 3 ? 0 : i < 9 ? 2 : i < 14 ? 4 : 6, r.speed());
        }
    }

    @Test void awakenedBladeHasItsOwnAreaAndTiming() {
        var normal=rules.rank(19);
        var awakened=rules.rank(20);
        assertEquals(2.5,rules.value(rules.bladeKey(normal,"width")));
        assertEquals(4.5,rules.value(rules.bladeKey(normal,"length")));
        assertEquals(3000,rules.millis(rules.bladeKey(normal,"delay")));
        assertEquals(84000,rules.millis(rules.bladeKey(normal,"charge")));
        assertEquals(5,rules.value(rules.bladeKey(awakened,"width")));
        assertEquals(3,rules.value(rules.bladeKey(awakened,"length")));
        assertEquals(1500,rules.millis(rules.bladeKey(awakened,"delay")));
        assertEquals(40000,rules.millis(rules.bladeKey(awakened,"charge")));
    }

    @Test void awakeningChangesAllNames() {
        assertFalse(rules.rank(19).awake());
        var r = rules.rank(20);
        assertTrue(r.awake());
        assertEquals("Пустотный разрез", r.slashName());
        assertEquals("Град пустоты", r.spearName());
        assertEquals("Пустотный рассекатель", r.bladeName());
        assertEquals(20, rules.level(Long.MAX_VALUE));
    }

    private ShadowData reload(ShadowData data) throws Exception {
        var yaml = new YamlConfiguration();
        data.save(yaml);
        String serialized = yaml.saveToString();
        yaml.loadFromString(serialized);
        var result = new ShadowData();
        result.load(yaml);
        return result;
    }

    @Test void oneTokenOnly() throws Exception {
        ShadowData data = new ShadowData();
        UUID id = UUID.randomUUID();
        var token = data.issue(id);
        data = reload(data);
        assertNull(data.issue(id));
        assertFalse(data.owns(UUID.randomUUID(), token));
        assertFalse(data.owns(id, "fake"));
        assertTrue(data.owns(id, token));
    }

    @Test void sequentialRefillAcrossLogouts() throws Exception {
        var data = new ShadowData();
        assertTrue(data.spend(2, 1000, 60000));
        assertTrue(data.spend(2, 31000, 60000));
        assertFalse(data.spend(2, 33000, 60000));
        data = reload(data);
        assertEquals(0, data.available(2, 60999, 60000));
        assertEquals(1, data.available(2, 61000, 60000));
        assertEquals(2, data.available(3, 61000, 60000));
        assertEquals(121000, data.next());
        assertTrue(data.spend(3, 65000, 60000));
        assertEquals(2, data.available(3, 121000, 60000));
        assertEquals(3, reload(data).available(3, 999999, 60000));
    }

    @Test void fractionAndSoulSurviveSave() throws Exception {
        var d = new ShadowData();
        d.wound(60000);
        assertEquals(2, d.crop(10, 4));
        d = reload(d);
        assertEquals(3, d.crop(10, 4));
        assertEquals(1, d.crop(4, 4));
        assertTrue(d.wounded(59999));
        assertFalse(d.wounded(60000));
    }

    @Test void antiFarmAndRewards() {
        assertFalse(ShadowXP.eligible(71999, 3600, 0));
        assertFalse(ShadowXP.eligible(72000, 3600, 1));
        assertTrue(ShadowXP.eligible(72000, 3600, 0));
        assertEquals(259200000, rules.millis("xp.repeat"));
        assertEquals(7000, rules.reward("ENDER_DRAGON", false));
        assertEquals(100, rules.reward("WITHER_SKELETON", true));
        assertEquals(3, rules.reward("ZOMBIE", true));
        assertEquals(0, rules.reward("COW", false));
        assertFalse(rules.mayBreak("DIRT"));
    }

    @Test void idleAndMissResetChargeAndSpeedNeverStacks() {
        Combat c = new Combat();
        for (long t=1000; t<=121000; t+=10000) c.touch(t, 15000);
        assertEquals(120000, c.elapsed(121000, 15000));
        c.consume(124000, 15000);
        assertEquals(0, c.elapsed(124000, 15000));
        assertEquals(0, c.elapsed(136000, 15000));
        c.touch(180000, 15000);
        assertEquals(0, c.elapsed(180000, 15000));
        c.boostedUntil = 182000;
        assertEquals(10, c.speed(181999, 6, 10));
        assertEquals(6, c.speed(182000, 6, 10));
    }

    @Test void zoneRemainsFixedWhenCasterTurnsAndTargetEscapes() {
        Vector look = new Vector(0,0,1), center = new Vector(0,1,0);
        Zone z = new Zone(center, look, 1,4,2,2);
        look.setX(1).setZ(0);
        center.setX(5);
        BoundingBox body = new BoundingBox(-.3,0,3,.3,1.8,3.6);
        assertTrue(z.hits(body));
        assertFalse(z.hits(body.clone().shift(1.5,0,0)));
        assertFalse(z.hits(body.clone().shift(0,0,-3)));
        assertFalse(z.hits(body.clone().shift(0,0,2.1)));
        assertFalse(z.hits(body.clone().shift(0,2.1,0)));
    }

    @Test void slashHitsAcrossWidthAndRespectsClippedRange() {
        Zone z = new Zone(new Vector(0,1,0), new Vector(0,0,1), 0,3,3,1);
        assertTrue(z.hits(new BoundingBox(1.4,0,2,2,2,2.6)));
        assertFalse(z.hits(new BoundingBox(1.6,0,2,2,2,2.6)));
        assertFalse(z.hits(new BoundingBox(0,0,3.1,1,2,4)));
        Zone diagonal = new Zone(new Vector(), new Vector(1,0,1), 0,7,3,1);
        assertFalse(diagonal.hits(new BoundingBox(4,0,0,4.3,.3,.3)));
    }
}
