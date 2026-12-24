package ru.botanic.shadow;

import org.bukkit.plugin.PluginDescriptionFile;
import org.bukkit.plugin.java.JavaPlugin;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;
import ru.botanic.RPGPlugin;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

public class ClanTest {
    // Контракт ClanPlugin.getClanManager().getPlayerClan(UUID).
    public static class ClanStub extends JavaPlugin {
        public final Map<UUID, Object> clans = new HashMap<>();
        public ClanStub getClanManager() { return this; }
        public Object getPlayerClan(UUID uuid) { return clans.get(uuid); }
    }

    @Test void clanMembershipIsCheckedLive() {
        var server = MockBukkit.mock();
        try {
            var clan = MockBukkit.loadWith(ClanStub.class,
                    new PluginDescriptionFile("ClanPlugin", "1.1.0", ClanStub.class.getName()));
            var rpg = MockBukkit.load(RPGPlugin.class);
            var guard = new Protection(rpg);
            var a = server.addPlayer();
            var b = server.addPlayer();
            a.getWorld().setPVP(true);
            assertTrue(guard.opponents(a, b));
            Object shared = new Object();
            clan.clans.put(a.getUniqueId(), shared);
            clan.clans.put(b.getUniqueId(), shared);
            assertFalse(guard.opponents(a, b));
            clan.clans.remove(b.getUniqueId());
            assertTrue(guard.opponents(a, b));
        } finally {
            MockBukkit.unmock();
        }
    }
}
