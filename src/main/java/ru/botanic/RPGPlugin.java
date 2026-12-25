package ru.botanic;

import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.command.PluginCommand;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import ru.botanic.ability.AbilityManager;
import ru.botanic.ability.NatureAxe;
import ru.botanic.command.RpgCommand;
import ru.botanic.gui.GUIManager;
import ru.botanic.items.ClassItemGuard;
import ru.botanic.items.ItemManager;
import ru.botanic.profile.ClassManager;
import ru.botanic.profile.ProfileManager;
import ru.botanic.recipe.RecipeManager;
import ru.botanic.xp.XPManager;
import ru.botanic.shadow.ShadowManager;
import ru.botanic.shadow.ShadowRules;

import java.util.List;
import java.util.Locale;

public class RPGPlugin extends JavaPlugin {
    private static RPGPlugin instance;

    private ProfileManager profiles;
    private ClassManager classes;
    private XPManager xpManager;
    private ItemManager items;
    private ClassItemGuard guard;
    private RecipeManager recipes;
    private AbilityManager abilities;
    private GUIManager gui;
    private ShadowManager shadows;
    private ShadowRules rules;
    private ru.botanic.mage.MageManager mage;
    public ru.botanic.mage.MageManager mage() { return mage; }
    public ShadowManager shadows() { return shadows; }
    public ShadowRules rules() { return rules; }

    public static RPGPlugin inst() { return instance; }

    @Override
    public void onEnable() {
        instance = this;
        saveDefaultConfig();

        var bladeDamage = getConfig().getDoubleList("swordsman.blade-hp");
        if (getConfig().getInt("swordsman.balance-version") < 3 && bladeDamage.size() == 20 && bladeDamage.getLast() == 11.5) {
            bladeDamage.set(19, 18.0);
            getConfig().set("swordsman.blade-hp", bladeDamage);
            saveConfig();
        }
        if (ShadowRules.upgrade(getConfig())) saveConfig();
        if (getConfig().getInt("swordsman.balance-version") < 3) {
            for (String key : List.of("slash.cooldown-seconds", "spear.interval-seconds",
                    "spear.restore-seconds", "blade.charge-seconds", "dash-cooldown-seconds")) {
                String path = "swordsman." + key;
                if (getConfig().contains(path, true))
                    getConfig().set(path, Math.max(.1, getConfig().getDouble(path) * .8));
            }
            getConfig().set("swordsman.balance-version", 3);
            saveConfig();
        }
        // Add new keys once without replacing the owner's existing balance tables.
        var config = getConfig();
        // Migrate only the previous default. Later edits, including 60 s, remain valid.
        String flightCooldown = "mage.spells.build_flight.cooldown-seconds";
        if (!config.contains("mage.flight-config-version",true) && config.getDouble(flightCooldown)==60)
            config.set(flightCooldown,config.getDefaults().getDouble(flightCooldown));
        boolean oldBadge = config.contains("avatar-tab-badge",true);
        if (oldBadge) config.set("avatar-tab-badge",null);
        if (oldBadge || config.getDefaults().getKeys(true).stream().anyMatch(k -> !config.contains(k,true))) {
            config.options().copyDefaults(true);
            saveConfig();
        }
        ru.botanic.model.AbilityCatalog.configure();
        rules = new ShadowRules(getConfig().getConfigurationSection("swordsman"));
        profiles = new ProfileManager(this);
        items = new ItemManager(this);
        guard = new ClassItemGuard(this);
        recipes = new RecipeManager(this);
        abilities = new AbilityManager(this);
        classes = new ClassManager(this);
        xpManager = new XPManager(this);
        gui = new GUIManager(this);
        shadows = new ShadowManager(this);
        mage = new ru.botanic.mage.MageManager(this);

        abilities.farm().loadCropsData();

        Bukkit.getPluginManager().registerEvents(profiles, this);
        Bukkit.getPluginManager().registerEvents(items, this);
        Bukkit.getPluginManager().registerEvents(guard, this);
        Bukkit.getPluginManager().registerEvents(recipes, this);
        Bukkit.getPluginManager().registerEvents(abilities, this);
        Bukkit.getPluginManager().registerEvents(abilities.farm(), this);
        Bukkit.getPluginManager().registerEvents(abilities.magic(), this);
        Bukkit.getPluginManager().registerEvents(new NatureAxe(this), this);
        Bukkit.getPluginManager().registerEvents(xpManager, this);
        Bukkit.getPluginManager().registerEvents(gui, this);

        shadows.enable();
        mage.enable();
        var models = new ru.botanic.items.TwixModels(this);
        Bukkit.getPluginManager().registerEvents(models, this);
        Bukkit.getOnlinePlayers().forEach(player -> models.migrate(player.getInventory()));
        recipes.registerRecipes();

        PluginCommand cmd = getCommand("rpg");
        if (cmd != null) {
            RpgCommand handler = new RpgCommand(this);
            cmd.setExecutor(handler);
            cmd.setTabCompleter(handler);
        }

        long periodTicks = Math.max(20L, getConfig().getLong("autosave-seconds", 60) * 20L);
        Bukkit.getScheduler().runTaskTimer(this, () -> {
            profiles.saveAll();
            abilities.farm().saveCropsData();
        }, periodTicks, periodTicks);

        Bukkit.getScheduler().runTaskTimer(this, () -> abilities.tick(), 20L, 10L);
        Bukkit.getScheduler().runTaskTimer(this, abilities::updateForestSpeed, 20L, 4L);

        getLogger().info("=========================================");
        getLogger().info(" RPGPlugin v" + getPluginMeta().getVersion() + " включён (Minecraft 1.21.11)!");
        getLogger().info(" Доступны Ботаник, Мечник и Маг (20 уровней).");
        getLogger().info("=========================================");
    }

    @Override
    public void onDisable() {
        try {
            Bukkit.getScheduler().cancelTasks(this);
            shadows.disable();
            mage.disable();
            abilities.farm().saveCropsData();
            abilities.magic().cleanupAllOnDisable();
            for (Player p : Bukkit.getOnlinePlayers()) {
                abilities.removeAllModifiers(p);
            }
            profiles.saveAll();
            recipes.unregisterRecipes();
        } catch (Throwable t) {
            getLogger().warning("Ошибка при выключении плагина (безопасно): " + t.getMessage());
        }
        getLogger().info("RPGPlugin выключен. Данные игроков сохранены.");
    }

    public NamespacedKey key(String name) {
        return new NamespacedKey(this, name.toLowerCase(Locale.ROOT));
    }

    public ProfileManager getProfiles() { return profiles; }
    public ClassManager getClasses() { return classes; }
    public XPManager getXpManager() { return xpManager; }
    public XPManager getXp() { return xpManager; }
    public ru.botanic.ability.FarmingAbilities getFarm() { return abilities.farm(); }
    public ItemManager getItems() { return items; }
    public ClassItemGuard getGuard() { return guard; }
    public RecipeManager getRecipes() { return recipes; }
    public AbilityManager getAbilities() { return abilities; }
    public GUIManager getGui() { return gui; }

    /** Сокращённый доступ для тестового харнесса и интеграций. */
    public List<NamespacedKey> customRecipeKeys() {
        return getRecipes().all().stream().map(r -> r.key()).toList();
    }
}
