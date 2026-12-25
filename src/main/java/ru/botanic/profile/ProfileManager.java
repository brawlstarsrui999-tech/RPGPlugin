package ru.botanic.profile;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.persistence.PersistentDataType;
import ru.botanic.RPGPlugin;
import ru.botanic.Util;
import ru.botanic.model.RpgClass;

import java.io.File;
import java.io.IOException;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.logging.Level;

public class ProfileManager implements Listener {
    private final RPGPlugin plugin;
    private final File folder;
    private final Map<UUID, PlayerProfile> cache = new HashMap<>();

    public ProfileManager(RPGPlugin plugin) {
        this.plugin = plugin;
        this.folder = new File(plugin.getDataFolder(), "players");
        if (!folder.exists() && !folder.mkdirs()) {
            plugin.getLogger().warning("Не удалось создать папку профилей: " + folder);
        }
    }

    public PlayerProfile get(UUID uuid) {
        PlayerProfile p = cache.get(uuid);
        if (p != null) return p;
        return loadFromDisk(uuid);
    }

    public PlayerProfile get(Player p) {
        PlayerProfile pr = cache.get(p.getUniqueId());
        if (pr == null) {
            pr = loadFromDisk(p.getUniqueId());
            cache.put(p.getUniqueId(), pr);
        }
        pr.setName(p.getName());
        return pr;
    }

    public Collection<PlayerProfile> cachedValues() {
        return cache.values();
    }

    private File fileOf(UUID uuid) {
        return new File(folder, uuid.toString() + ".yml");
    }

    private PlayerProfile loadFromDisk(UUID uuid) {
        File f = fileOf(uuid);
        if (f.exists()) {
            YamlConfiguration y = YamlConfiguration.loadConfiguration(f);
            PlayerProfile p = new PlayerProfile(uuid, y.getString("name", uuid.toString()), plugin.rules());
            p.shadow().load(y);
            try { p.setSelectedSpell(ru.botanic.mage.Spell.valueOf(y.getString("mage-spell","FIREFLY"))); }
            catch(IllegalArgumentException ignored) { }
            p.setClassId(y.getString("class", null));
            p.setXp(y.getLong("xp", 0L));
            p.setWelcomeKitGiven(y.getBoolean("welcome-kit-given", false));
            p.setCreatedAt(y.getLong("stats.created-at", p.getCreatedAt()));
            if (y.isConfigurationSection("cooldowns")) {
                for (String key : y.getConfigurationSection("cooldowns").getKeys(false)) {
                    p.getCooldowns().put(key, y.getLong("cooldowns." + key, 0L));
                }
            }
            p.getClaimedGifts().addAll(y.getStringList("claimed-gifts"));
            p.incHarvested(y.getLong("stats.harvested", 0L));
            p.incPlanted(y.getLong("stats.planted", 0L));
            p.incMobKills(y.getLong("stats.mob-kills", 0L));
            cache.put(uuid, p);
            return p;
        }
        PlayerProfile p = new PlayerProfile(uuid, uuid.toString(), plugin.rules());
        cache.put(uuid, p);
        return p;
    }

    public void save(PlayerProfile pr) {
        if (pr == null) return;
        YamlConfiguration y = new YamlConfiguration();
        pr.shadow().save(y);
        if(pr.isMage()) y.set("mage-spell",pr.getSelectedSpell().name());
        y.set("name", pr.getName());
        y.set("class", pr.getClassId());
        y.set("xp", pr.getXp());
        y.set("level", pr.getLevel());
        y.set("welcome-kit-given", pr.isWelcomeKitGiven());
        y.set("claimed-gifts", new java.util.ArrayList<>(pr.getClaimedGifts()));
        for (Map.Entry<String, Long> e : pr.getCooldowns().entrySet()) {
            if (e.getValue() != null && e.getValue() > System.currentTimeMillis()) {
                y.set("cooldowns." + e.getKey(), e.getValue());
            }
        }
        y.set("stats.harvested", pr.getTotalHarvested());
        y.set("stats.planted", pr.getTotalPlanted());
        y.set("stats.mob-kills", pr.getTotalMobKills());
        y.set("stats.created-at", pr.getCreatedAt());
        try {
            y.save(fileOf(pr.getUuid()));
        } catch (IOException ex) {
            plugin.getLogger().log(Level.SEVERE, "Не удалось сохранить профиль " + pr.getName(), ex);
        }
    }

    public void saveAll() {
        for (Player p : Bukkit.getOnlinePlayers()) get(p);
        cache.values().forEach(this::save);
    }

    public void syncClassPdc(Player p) {
        PlayerProfile pr = get(p);
        if (pr.getClassId() != null) {
            p.getPersistentDataContainer().set(plugin.key("class"), PersistentDataType.STRING, pr.getClassId());
        } else {
            p.getPersistentDataContainer().remove(plugin.key("class"));
        }
        p.getPersistentDataContainer().set(plugin.key("level"), PersistentDataType.INTEGER, pr.getLevel());
        p.getPersistentDataContainer().set(plugin.key("xp"), PersistentDataType.LONG, pr.getXp());
    }

    /**
     * Сброс класса и опыта (админ-команда). Сохраняем только историческую статистику
     * и флаги полученных подарков, чтобы нельзя было фармить вещи повторным сбросом.
     */
    public void resetProfile(Player p) {
        PlayerProfile pr = get(p);
        plugin.shadows().clear(p);
        plugin.mage().clear(p);
        pr.setSelectedSpell(ru.botanic.mage.Spell.FIREFLY);
        pr.shadow().clearRemainder();
        pr.setClassId(null);
        pr.setXp(0L);
        pr.getCooldowns().keySet().removeIf(k -> !k.startsWith("victim_"));
        cache.put(p.getUniqueId(), pr);
        syncClassPdc(p);
        plugin.getRecipes().syncForPlayer(p);
        plugin.getAbilities().clearPlayerAbilities(p, false);
        refreshTabTitle(p);
        save(pr);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onJoin(PlayerJoinEvent e) {
        Player p = e.getPlayer();
        UUID id = p.getUniqueId();
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (Bukkit.getPlayer(id) == p && p.isOnline() && get(p).getClassId() == null)
                plugin.getGui().openChoose(p);
        }, 300L);
        cache.remove(id); // загружаем свежие данные с диска при каждом входе
        PlayerProfile pr = get(p);
        syncClassPdc(p);
        plugin.getRecipes().syncForPlayer(p);
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (p.isOnline()) {
                pr.setLastCombatAt(System.currentTimeMillis());
                pr.setLastRegenAt(System.currentTimeMillis());
                plugin.getRecipes().syncForPlayer(p);
                plugin.getAbilities().refreshModifiers(p);
                refreshTabTitle(p);
                if (pr.isBotanic()) {
                    p.sendActionBar(Util.mm("<green>✦ Ты Ботаник, уровень " + pr.getLevel()
                            + "</green> <gray>•</gray> <yellow>/rpg</yellow> <gray>— меню пути</gray>"));
                }
            }
        }, 20L);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent e) {
        Player p = e.getPlayer();
        PlayerProfile pr = get(p);
        save(pr);
        plugin.getAbilities().clearPlayerAbilities(p, true);
        cache.remove(p.getUniqueId());
    }

    @EventHandler
    public void onRespawn(PlayerRespawnEvent e) {
        Player p = e.getPlayer();
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (p.isOnline()) {
                refreshTabTitle(p);
                plugin.getAbilities().refreshModifiers(p);
            }
        }, 5L);
    }

    public void refreshTabTitle(Player p) {
        PlayerProfile pr = get(p);
        if (pr.isBotanic() && pr.getLevel() >= 20
                && plugin.getConfig().getBoolean("avatar-tab-badge", true)) {
            net.kyori.adventure.text.Component name = Util.mm("<gradient:#38F9D7:#FFD700>Аватар Природы</gradient> ")
                    .append(p.displayName().color(null));
            try {
                p.playerListName(name);
            } catch (Throwable ignored) {
                // playerListName не критичен, если сторонний плагин перехватывает таб
            }
        } else {
            try {
                p.playerListName(null);
            } catch (Throwable ignored) {}
        }
    }
}
