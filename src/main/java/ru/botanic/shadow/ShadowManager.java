package ru.botanic.shadow;

import org.bukkit.*;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.entity.*;
import org.bukkit.event.player.*;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;
import ru.botanic.RPGPlugin;
import ru.botanic.Util;
import ru.botanic.profile.PlayerProfile;
import ru.botanic.shadow.ShadowRules.Rank;

import java.util.*;

public final class ShadowManager implements Listener {
    private final RPGPlugin plugin;
    private final ShadowRules rules;
    private final ShadowEffects fx = new ShadowEffects();
    private final Protection protection;
    private final ShadowTrident trident;
    private final NamespacedKey speed, soul;
    private final Map<UUID, Combat> fights = new HashMap<>();
    private final Map<UUID, Slash> waves = new HashMap<>();
    private final Set<UUID> wounded = new HashSet<>();
    private final Map<UUID, Mark> marks = new HashMap<>();
    private record Mark(UUID owner, long end) {}
    private int pulse;
    private Player caster;
    private LivingEntity intended;
    private EntityDamageByEntityEvent hit;

    public ShadowManager(RPGPlugin plugin) {
        this.plugin = plugin;
        rules = plugin.rules();
        protection = new Protection(plugin);
        trident = new ShadowTrident(plugin);
        speed = plugin.key("shadow_speed");
        soul = plugin.key("soul_cut");
    }

    public void enable() {
        var pm = Bukkit.getPluginManager();
        pm.registerEvents(this, plugin);
        pm.registerEvents(trident, plugin);
        trident.registerRecipe();
        pm.registerEvents(new ShadowXP(plugin, protection), plugin);
        for (Player p : Bukkit.getOnlinePlayers()) restore(p);
        Bukkit.getScheduler().runTaskTimer(plugin, () -> tick(System.currentTimeMillis()), 2L, 2L);
    }

    public void disable() {
        for (Player p : Bukkit.getOnlinePlayers()) clear(p);
        wounded.clear();
        marks.clear();
        waves.clear();
        trident.disable();
        fights.clear();
    }

    private PlayerProfile profile(Player p) { return plugin.getProfiles().get(p); }

    public void levelChanged(Player p, int old) {
        PlayerProfile pr = profile(p);
        int level = pr.getLevel();
        if (level < old) clear(p);
        if (level > old) {
            Rank r = rules.rank(level);
            p.sendMessage(Util.mm("<light_purple>◆ Мечник <white>• Уровень " + level + " • /rpg"));
            if (old < rules.slashLevel && level >= rules.slashLevel) fx.awaken(p, "Теневой разрез", false);
            if (old < rules.spearLevel && level >= rules.spearLevel) fx.awaken(p, "Град теней", false);
            if (old < rules.bladeLevel && level >= rules.bladeLevel) fx.awaken(p, "Тьморез", false);
            if (old < rules.awakening && r.awake())
                fx.awaken(p, r.slashName() + " • " + r.spearName() + " • " + r.bladeName(), true);
        }
    }

    private void restore(Player p) {
        health(p, profile(p), System.currentTimeMillis());
    }

    public void clear(Player p) {
        UUID id = p.getUniqueId();
        fights.remove(id);
        waves.remove(id);
        trident.clear(p);
        marks.remove(id);
        wounded.remove(id);
        marks.values().removeIf(m -> m.owner().equals(id));
        modifier(p, Attribute.MOVEMENT_SPEED, speed, 0);
        modifier(p, Attribute.MAX_HEALTH, soul, 0);
    }

    @EventHandler public void join(PlayerJoinEvent e) { restore(e.getPlayer()); }
    @EventHandler public void quit(PlayerQuitEvent e) { clear(e.getPlayer()); }
    @EventHandler public void world(PlayerChangedWorldEvent e) {
        clear(e.getPlayer());
        health(e.getPlayer(), profile(e.getPlayer()), System.currentTimeMillis());
    }
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void death(EntityDeathEvent e) {
        marks.remove(e.getEntity().getUniqueId());
        if (e.getEntity() instanceof Player p) {
            clear(p);
            profile(p).shadow().wound(0);
        }
    }

    private void modifier(Player p, Attribute type, NamespacedKey key, double amount) {
        var attr = p.getAttribute(type);
        if (attr == null) return;
        var current = attr.getModifier(key);
        if (current != null && current.getAmount() == amount) return;
        if (current != null) attr.removeModifier(key);
        if (amount != 0) attr.addTransientModifier(new AttributeModifier(key, amount,
                type == Attribute.MAX_HEALTH ? AttributeModifier.Operation.ADD_NUMBER : AttributeModifier.Operation.MULTIPLY_SCALAR_1));
    }

    private void health(Player p, PlayerProfile pr, long now) {
        var hp = p.getAttribute(Attribute.MAX_HEALTH);
        if (hp == null) return;
        double amount = pr.shadow().wounded(now) ? Math.min(rules.value("blade.soul-hp"), Math.max(0, hp.getBaseValue()-1)) : 0;
        if (amount > 0) wounded.add(p.getUniqueId());
        else wounded.remove(p.getUniqueId());
        modifier(p, Attribute.MAX_HEALTH, soul, -amount);
        if (amount > 0 && p.getHealth() > hp.getValue()) p.setHealth(hp.getValue());
    }

    @EventHandler(ignoreCancelled = true)
    public void dash(PlayerSwapHandItemsEvent event) {
        Player p = event.getPlayer();
        PlayerProfile pr = profile(p);
        if (!p.isSneaking() || !sword(p) || !pr.isSwordsman() || pr.getLevel() < rules.integer("dash-level")) return;
        event.setCancelled(true);
        long left = pr.getCooldownRemaining("shadow_dash");
        if (left > 0) {
            p.sendActionBar(Util.mm("<light_purple>Теневой рывок • " + Util.fmtDuration(left)));
            return;
        }
        if (!p.isOnGround() || p.isInsideVehicle() || p.isFlying()) return;
        Location loc = p.getLocation();
        loc.setPitch(0);
        p.setVelocity(loc.getDirection().multiply(rules.value("dash-strength")).setY(.2));
        pr.startCooldown("shadow_dash", rules.millis("dash-cooldown"));
        fx.dash(p);
    }

    @EventHandler(ignoreCancelled = true)
    public void landing(EntityDamageEvent event) {
        if (event.getCause() != EntityDamageEvent.DamageCause.FALL || !(event.getEntity() instanceof Player p)) return;
        PlayerProfile pr = profile(p);
        if (pr.isSwordsman() && pr.getLevel() >= rules.integer("landing-level") && sword(p)) {
            event.setDamage(event.getDamage() * (1 - Math.min(100, rules.value("landing-reduction-percent")) / 100));
            fx.dash(p);
        }
    }

    private boolean sword(Player p) {
        return Tag.ITEMS_SWORDS.isTagged(p.getInventory().getItemInMainHand().getType());
    }

    @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
    public void melee(EntityDamageByEntityEvent e) {
        if (caster != null || !(e.getDamager() instanceof Player p)
                || e.getCause() != EntityDamageEvent.DamageCause.ENTITY_ATTACK) return;
        if (trident.bound(p.getInventory().getItemInMainHand()) && !trident.equipped(p, profile(p))) {
            e.setCancelled(true);
            return;
        }
        PlayerProfile pr = profile(p);
        if (pr.isSwordsman() && sword(p)) e.setDamage(e.getDamage() * (1 + rules.rank(pr.getLevel()).sword()/100));
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void damage(EntityDamageByEntityEvent e) {
        if (e.getFinalDamage() <= 0) return;
        if (caster != null) {
            if (e.getDamager().equals(caster) && e.getEntity().equals(intended)) hit = e;
            return;
        }
        Entity source = e.getDamageSource().getCausingEntity();
        if (source == null) source = e.getDamager();
        if (source instanceof Player attacker) touch(attacker, e.getEntity());
        if (e.getEntity() instanceof Player victim) touch(victim, source);
    }

    private void touch(Player p, Entity other) {
        if (profile(p).isSwordsman() && protection.enemy(p, other))
            fights.computeIfAbsent(p.getUniqueId(), k -> new Combat()).touch(System.currentTimeMillis(), rules.millis("blade.idle"));
    }

    // Обычный путь Paper: броня, PvP, WorldGuard и отмена сторонним плагином.
    private boolean deal(Player p, LivingEntity t, double hp) {
        if (caster != null || hp <= 0 || !protection.enemy(p, t)) return false;
        caster = p;
        intended = t;
        try {
            t.damage(hp, p);
            if (hit == null || hit.isCancelled() || hit.getFinalDamage() <= 0
                    || !hit.getEntity().equals(t) || !hit.getDamager().equals(p)) return false;
            if (t instanceof Player victim && !victim.isDead()) touch(victim, p);
            return true;
        } finally {
            hit = null;
            caster = null;
            intended = null;
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void interact(PlayerInteractEvent e) {
        Player p = e.getPlayer();
        if (!e.getAction().isRightClick() || e.getHand() != EquipmentSlot.HAND || !sword(p)
                || e.useItemInHand() == Event.Result.DENY || !profile(p).isSwordsman()) return;
        if (e.getClickedBlock() != null && !p.isSneaking() && e.getClickedBlock().getType().isInteractable()) return;
        PlayerProfile pr = profile(p);
        Rank rank = rules.rank(pr.getLevel());
        if (rank.slash() <= 0) return;
        long cd = pr.getCooldownRemaining("shadow_slash");
        if (cd > 0) {
            p.sendActionBar(Util.mm("<light_purple>" + rank.slashName() + " • " + Util.fmtDuration(cd)));
            return;
        }
        e.setCancelled(true);
        pr.startCooldown("shadow_slash", rules.millis("slash.cooldown"));
        waves.put(p.getUniqueId(), new Slash(p.getEyeLocation(), pr.getLevel()));
    }

    private boolean visible(Location start, Vector to) {
        Vector d = to.clone().subtract(start.toVector());
        return d.lengthSquared() < 1e-8 || start.getWorld().rayTraceBlocks(start, d, d.length(), FluidCollisionMode.NEVER, true) == null;
    }

    private List<LivingEntity> targets(Player p, Location origin, Zone z) {
        List<LivingEntity> result = new ArrayList<>();
        for (Entity e : origin.getWorld().getNearbyEntities(z.bounds())) {
            if (e instanceof LivingEntity t && z.hits(t.getBoundingBox()) && protection.enemy(p, t)
                    && visible(origin, t.getBoundingBox().getCenter())) result.add(t);
        }
        return result;
    }

    private final class Slash {
        final Location start;
        final Vector direction;
        final int level;
        final Set<UUID> seen = new HashSet<>();
        double travel;
        boolean touchedLiving;

        Slash(Location start, int level) {
            this.start = start;
            this.level = level;
            direction = start.getDirection();
        }

        boolean advance(Player p, Combat c, long now) {
            double distance = rules.value("slash.distance");
            double step = Math.min(Math.max(.1, rules.value("slash.blocks-per-pulse")), distance - travel);
            if (step <= 0 || p.getWorld() != start.getWorld()) return true;
            Location from = start.clone().add(direction.clone().multiply(travel));
            var wall = from.getWorld().rayTraceBlocks(from, direction, step, FluidCollisionMode.NEVER, true);
            if (wall != null) step = wall.getHitPosition().distance(from.toVector());
            if (step <= 0) { cutWall(p, wall); return true; }
            Zone z = new Zone(from.toVector(), direction, 0, step, rules.value("slash.width"), rules.value("slash.height"));
            Rank rank = rules.rank(level);
            fx.slash(p.getWorld(), z, rank.awake());
            for (LivingEntity t : targets(p, start, z)) {
                touchedLiving = true;
                if (!seen.add(t.getUniqueId()) || !deal(p, t, rank.slash())) continue;
                if (level >= rules.integer("slash.step-level")) boost(c, now, "slash.step");
                if (t.isDead()) continue;
                Location flat = start.clone(); flat.setPitch(0);
                Vector push = flat.getDirection().multiply(rules.value("slash.knockback"));
                t.setVelocity(push.setY(rules.value("slash.lift")));
                if (level >= rules.integer("slash.slow-level"))
                    t.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS,
                            (int) (rules.millis("slash.slow")/50), rules.integer("slash.slow-amplifier")));
            }
            if (wall != null) cutWall(p, wall);
            travel += step;
            return wall != null || travel >= distance;
        }
        private void cutWall(Player p, RayTraceResult wall) {
            if (wall == null || wall.getHitBlock() == null || touchedLiving || !rules.rank(level).awake()) return;
            cutBlocks(p, wall.getHitBlock());
        }

        private void cutBlocks(Player p, org.bukkit.block.Block center) {
            int radius = (int) Math.floor(rules.value("slash.width") / 2);
            for (int x = -radius; x <= radius; x++)
                for (int z = -radius; z <= radius; z++) {
                    var block = center.getRelative(x, 0, z);
                    if (visible(start, block.getLocation().add(.5,.5,.5).toVector().subtract(direction.clone().multiply(.6))))
                        protection.cut(p, block);
                }
        }
    }

    private void boost(Combat c, long now, String key) {
        c.boostedUntil = Math.max(c.boostedUntil, now + rules.millis(key));
    }

    private RayTraceResult trace(Player p, double range) {
        Location eye = p.getEyeLocation();
        return p.getWorld().rayTrace(eye, eye.getDirection(), range, FluidCollisionMode.NEVER, true,
                0, e -> protection.enemy(p, e));
    }

    void shoot(Player p) {
        PlayerProfile pr = profile(p);
        if (!trident.equipped(p, pr)) return;
        long remaining = pr.getCooldownRemaining("shadow_spear");
        if (remaining > 0) {
            p.sendActionBar(Util.mm("<light_purple>Копьё • " + Util.fmtDuration(remaining)));
            return;
        }
        long now = System.currentTimeMillis();
        Rank rank = rules.rank(pr.getLevel());
        if (!pr.shadow().spend(rank.capacity(), now, rules.millis("spear.restore"))) {
            p.sendActionBar(Util.mm("<light_purple>Нет копий • " + Util.fmtDuration(pr.shadow().next() - now)));
            return;
        }
        pr.startCooldown("shadow_spear", rules.millis("spear.interval"));
        Location eye = p.getEyeLocation();
        var result = p.getWorld().rayTrace(eye, eye.getDirection(), rank.range(),
                FluidCollisionMode.NEVER, true, rules.value("spear.hit-radius"),
                target -> protection.enemy(p, target));
        Vector end = result == null ? eye.toVector().add(eye.getDirection().multiply(rank.range())) : result.getHitPosition();
        fx.flight(p.getWorld(), eye.toVector(), end, rank.awake());
        if (result != null && result.getHitEntity() instanceof LivingEntity target) {
            boolean damaged = deal(p, target, rank.spear());
            if (damaged && !target.isDead() && pr.getLevel() >= rules.integer("spear.mark-level"))
                marks.put(target.getUniqueId(), new Mark(p.getUniqueId(), now + rules.millis("spear.mark")));
            if (!damaged) p.sendActionBar(Util.mm("<gray>Урон заблокирован защитой или неуязвимостью цели"));
        }
        if (result != null && result.getHitBlock() != null) {
            fx.impact(result.getHitBlock(), end.toLocation(p.getWorld()));
            protection.impact(p, result.getHitBlock());
        }
    }

    private void blade(Player p, Rank rank, Combat c, long now) {
        long idle = rules.millis("blade.idle");
        if (c.zone == null) {
            if (c.elapsed(now, idle) < rules.millis(rules.bladeKey(rank, "charge"))) return;
            var ray = trace(p, rules.value("blade.detect"));
            if (ray == null || ray.getHitEntity() == null) {
                fx.ready(p, rank.awake(), now);
                return;
            }
            Location feet = p.getLocation(); feet.setPitch(0);
            double h = rules.value("blade.height");
            c.zone = new Zone(feet.toVector().add(new Vector(0, h/2, 0)), feet.getDirection(),
                    rules.value("blade.offset"), rules.value(rules.bladeKey(rank, "length")), rules.value(rules.bladeKey(rank, "width")), h);
            c.strikeAt = now + rules.millis(rules.bladeKey(rank, "delay"));
        }
        if (now < c.strikeAt) {
            fx.warning(p, c.zone);
            return;
        }
        Zone z = c.zone;
        c.consume(now, idle);
        fx.strike(p.getWorld(), z, rank.awake());
        Location origin = z.point(-z.length/2 - rules.value("blade.offset"), 0, 0).toLocation(p.getWorld());
        for (LivingEntity t : targets(p, origin, z)) {
            if (!deal(p, t, rank.blade())) continue;
            if (profile(p).getLevel() >= rules.integer("blade.step-level")) boost(c, now, "blade.step");
            if (t instanceof Player victim && !victim.isDead()) {
                PlayerProfile pr = profile(victim);
                pr.shadow().wound(now + rules.millis("blade.soul"));
                health(victim, pr, now);
                plugin.getProfiles().save(pr);
            }
        }
    }

    void tick(long now) {
        pulse++;
        marks.entrySet().removeIf(entry -> {
            if (entry.getValue().end() <= now) return true;
            if (pulse % 2 != 0) return false;
            if (!(Bukkit.getEntity(entry.getKey()) instanceof LivingEntity t) || !t.isValid()) return true;
            fx.mark(t);
            return false;
        });
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (p.isDead()) continue;
            PlayerProfile pr = profile(p);
            if (wounded.contains(p.getUniqueId()) || pr.shadow().wounded(now)) health(p, pr, now);
            if (!pr.isSwordsman()) continue;
            UUID id = p.getUniqueId();
            Rank rank = rules.rank(pr.getLevel());
            if (pulse % 4 == 0 && !p.isInvisible() && p.getGameMode() != GameMode.SPECTATOR) fx.aura(p, now);
            if (pulse % 10 == 0) {
                plugin.getGui().refreshShadow(p);
                long left = pr.getCooldownRemaining("shadow_slash");
                if (left > 0 && rank.slash() > 0 && plugin.getConfig().getBoolean("swordsman.slash-hud",true))
                    p.sendActionBar(Util.mm("<light_purple>✦ " + rank.slashName() + " <gray>• <white>" + ((left+999)/1000) + " с"));
            }
            if (pulse % 2 == 0 && trident.equipped(p, pr))
                fx.spears(p, charges(pr, now), rank.awake(), now);
            Slash wave = waves.get(id);
            if (wave == null && !fights.containsKey(id)) continue;
            Combat c = fights.computeIfAbsent(id, k -> new Combat());
            if (wave != null && wave.advance(p, c, now)) waves.remove(id);
            if (rank.blade() > 0) blade(p, rank, c, now);
            boolean active = c.active(now, rules.millis("blade.idle"));
            double base = active && sword(p) ? rank.speed() : 0;
            if (!active && c.zone == null && now >= c.boostedUntil) fights.remove(id);
            modifier(p, Attribute.MOVEMENT_SPEED, speed, c.speed(now, base, rules.value("boost-percent"))/100);
        }
    }

    public int charges(PlayerProfile pr, long now) {
        return pr.shadow().available(rules.rank(pr.getLevel()).capacity(), now, rules.millis("spear.restore"));
    }

    public String bladeStatus(Player p, long now) {
        Combat c = fights.get(p.getUniqueId());
        if (c != null && c.zone != null) return "Удар через " + Util.fmtDuration(c.strikeAt - now);
        long elapsed = c == null ? 0 : c.elapsed(now, rules.millis("blade.idle"));
        Rank rank = rules.rank(profile(p).getLevel());
        long charge = rules.millis(rules.bladeKey(rank, "charge"));
        return elapsed >= charge ? "Готов к удару" : "Бой • " + elapsed/1000 + " / " + charge/1000 + " с";
    }
}
