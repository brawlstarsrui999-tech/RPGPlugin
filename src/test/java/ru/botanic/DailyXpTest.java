package ru.botanic;

import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.junit.jupiter.api.*;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;
import ru.botanic.model.RpgClass;
import ru.botanic.profile.PlayerProfile;

import java.time.LocalDate;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class DailyXpTest {
    private ServerMock server;
    private RPGPlugin plugin;

    @BeforeEach void start() {
        server = MockBukkit.mock();
        plugin = MockBukkit.load(RPGPlugin.class);
    }

    @AfterEach void stop() { MockBukkit.unmock(); }

    @Test void eachPlayerGetsOneAllowanceIncludingPartialRewards() {
        for (var cls : RpgClass.values()) {
            var p = server.addPlayer();
            assertTrue(plugin.getClasses().chooseClass(p, cls));
            plugin.getXp().addXp(p, 4400, "test");
            plugin.getXp().addXp(p, 750, "test");
            assertEquals(4500, plugin.getProfiles().get(p).getXp());
            p.disconnect();
            p.reconnect();
            plugin.getXp().addXp(p, 7000, "test");
            assertEquals(4500, plugin.getProfiles().get(p).getXp());
            plugin.getXp().addXp(p, -500, "test");
            plugin.getXp().addXp(p, 500, "test");
            assertEquals(4000, plugin.getProfiles().get(p).getXp());
        }
    }

    @Test void classResetKeepsLimitAndNextDateRestoresIt() {
        var p = server.addPlayer();
        plugin.getClasses().chooseClass(p, RpgClass.SWORDSMAN);
        plugin.getXp().addXp(p, 7000, "dragon");
        assertEquals(4500, plugin.getProfiles().get(p).getXp());
        plugin.getProfiles().resetProfile(p);
        plugin.getClasses().chooseClass(p, RpgClass.MAGE);
        plugin.getXp().addXp(p, 10, "test");
        var profile = plugin.getProfiles().get(p);
        assertEquals(0, profile.getXp());
        profile.restoreDailyXp(LocalDate.now().minusDays(1).toEpochDay(), 4500);
        plugin.getXp().addXp(p, 50, "test");
        assertEquals(50, profile.getXp());
        assertEquals(50, profile.earnedToday());
    }

    @Test void midnightDoesNotCarryOverUnusedAllowance() {
        var profile = new PlayerProfile(UUID.randomUUID(), "test");
        profile.setXp(15000);
        assertEquals(10, profile.creditDailyXp(1234, 10, 4500));
        assertEquals(0, profile.earnedOn(1235));
        assertEquals(4500, profile.creditDailyXp(1235, Long.MAX_VALUE, 4500));
        assertEquals(19510, profile.getXp());
    }

    @Test void chooseBookDescribesAllThreeClasses() {
        var p = server.addPlayer();
        plugin.getGui().openChoose(p);
        var book = p.getOpenInventory().getTopInventory().getItem(13);
        var lines = book.getItemMeta().lore().stream()
                .map(PlainTextComponentSerializer.plainText()::serialize).toList();
        assertTrue(lines.contains("✔ Ботаник — урожай, эликсиры и магия природы"), lines.toString());
        assertTrue(lines.contains("✔ Мечник — ближний бой, копья и магия теней"));
        assertTrue(lines.contains("✔ Маг — посохи, мана и заклинания"));
    }
}
