package ru.botanic.mage;

import io.papermc.paper.event.player.PrePlayerAttackEntityEvent;
import org.bukkit.*;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.*;
import org.bukkit.event.player.*;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;
import ru.botanic.RPGPlugin;
import ru.botanic.Util;
import ru.botanic.shadow.Protection;

import java.util.*;

public final class MageManager implements Listener {
    private final RPGPlugin plugin;
    private final MageItems items;
    private final Protection protection;
    private final Map<UUID, State> states = new HashMap<>();
    private record Rune(UUID caster, UUID target) {}
    private final Map<Rune,Long> runes = new HashMap<>();
    private record Bolt(Player caster,Location position,Vector direction,double remaining,double damage,Spell spell) {}
    private final List<Bolt> bolts=new ArrayList<>();
    private static final class State {
        long flight, barrier, rise, magnet;
        int heldTicks;
        boolean previousAllowFlight;
    }
    private EntityDamageByEntityEvent spellDamage;
    private LivingEntity expectedTarget;
    private Player expectedCaster;
    private int ticks;
    private final MageRules rules;
    public MageRules rules() { return rules; }

    public MageManager(RPGPlugin plugin) {
        this.plugin=plugin;
        rules=new MageRules(plugin.getConfig().getConfigurationSection("mage"));
        items=new MageItems(plugin);
        protection=new Protection(plugin);
    }

    public MageItems items() { return items; }
    public void enable() {
        Bukkit.getPluginManager().registerEvents(this,plugin);
        Bukkit.getPluginManager().registerEvents(items,plugin);
        items.enable();
        Bukkit.getScheduler().runTaskTimer(plugin,this::tick,2,2);
    }
    public void disable() {
        for(Player p:Bukkit.getOnlinePlayers()) clear(p);
        items.disable();
    }
    public void clear(Player p) {
        State state=states.remove(p.getUniqueId());
        if(state!=null) {
            endFlight(p,state);
            if(state.rise>0) p.removePotionEffect(PotionEffectType.LEVITATION);
        }
        bolts.removeIf(b -> b.caster().equals(p));
        runes.keySet().removeIf(r -> r.caster().equals(p.getUniqueId()) || r.target().equals(p.getUniqueId()));
    }

    private Spell selected(Player p) { return plugin.getProfiles().get(p).getSelectedSpell(); }

    public void select(Player p,Spell spell) {
        if(spell==Spell.RUNE || !items.allowed(p,spell.level)) return;
        var profile=plugin.getProfiles().get(p);
        profile.setSelectedSpell(spell);
        plugin.getProfiles().save(profile);
        p.closeInventory();
        p.playSound(p.getLocation(),Sound.BLOCK_AMETHYST_BLOCK_CHIME,.7f,1.6f);
        p.sendActionBar(Util.mm("<aqua>✦ <white>"+spell.title));
    }

    public String readiness(Player p,Spell spell) {
        State state=states.get(p.getUniqueId());
        if(state!=null && state.flight>0)
            return spell==Spell.BUILD_FLIGHT ? "Полёт • "+Util.fmtDuration(state.flight-System.currentTimeMillis()) : "Строительный полёт";
        long cooldown=plugin.getProfiles().get(p).getCooldownRemaining(spell.key());
        return cooldown>0 ? Util.fmtDuration(cooldown) : "Готово";
    }

    @EventHandler(priority=EventPriority.HIGHEST)
    public void interact(PlayerInteractEvent e) {
        var tier=items.staff(e.getItem());
        if(tier==null) return;
        Player p=e.getPlayer();
        if(e.getHand()!=EquipmentSlot.HAND || !items.allowed(p,tier.level)) {
            e.setCancelled(true); return;
        }
        if(e.useItemInHand()==Event.Result.DENY || e.getAction()==Action.PHYSICAL) return;
        if(e.getAction().isRightClick()) {
            // Sneak to open spell selection when aiming at a container.
            if(e.getClickedBlock()!=null && e.getClickedBlock().getType().isInteractable() && !p.isSneaking()) return;
            e.setCancelled(true);
            plugin.getGui().openMageSpells(p);
        } else if(e.getAction().isLeftClick()) {
            e.setCancelled(true);
            cast(p);
        }
    }

    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true)
    public void melee(PrePlayerAttackEntityEvent e) {
        if(items.staff(e.getPlayer().getInventory().getItemInMainHand())==null) return;
        e.setCancelled(true);
        cast(e.getPlayer());
    }

    boolean cast(Player p) {
        ItemStack tool=p.getInventory().getItemInMainHand();
        var tier=items.staff(tool);
        if(tier==null || !items.allowed(p,tier.level) || p.isDead() || p.getGameMode()==GameMode.SPECTATOR) return false;
        var profile=plugin.getProfiles().get(p);
        Spell spell=selected(p);
        if(profile.getLevel()<spell.level || spell==Spell.RUNE) return false;
        long now=System.currentTimeMillis();
        State state=states.computeIfAbsent(p.getUniqueId(),id->new State());
        if(state.flight>0) {
            if(spell==Spell.BUILD_FLIGHT) endFlight(p,state);
            return false;
        }
        if(profile.getCooldownRemaining(spell.key())>0 || items.mana(tool,tier)<rules.cost(spell)) return false;
        if(!apply(p,spell,profile.getLevel(),state,now)) {
            p.sendMessage(Util.mm("<gold>✧ <gray>Сейчас это заклинание применить нельзя"));
            return false;
        }
        // Teleport callbacks may move the wand. A successful cast still consumes its mana.
        items.setMana(tool,tier,items.mana(tool,tier)-rules.cost(spell));
        profile.startCooldown(spell.key(),rules.cooldown(spell)+(spell==Spell.BUILD_FLIGHT?state.flight-now:0));
        var aura = switch (spell) {
            case FIREFLY -> Particle.GLOW;
            case BUILD_FLIGHT, FEATHER, COMBAT_FLIGHT -> Particle.CLOUD;
            case MAGNET -> Particle.ENCHANT;
            case BARRIER -> Particle.END_ROD;
            default -> null; // These spells render their effects at the point of impact.
        };
        if (aura != null) castRing(p.getLocation(), aura);
        p.getWorld().playSound(p.getLocation(),Sound.BLOCK_ENCHANTMENT_TABLE_USE,.6f,1.45f);
        return true;
    }

    private boolean apply(Player p,Spell spell,int level,State state,long now) {
        long duration=rules.duration(spell,level);
        int effectTicks=Math.max(1,(int)(duration/50));
        switch(spell) {
            case FIREFLY -> {
                if(!p.addPotionEffect(new PotionEffect(PotionEffectType.NIGHT_VISION,effectTicks,0))) return false;
            }
            case FIREBALL -> {
                var eye=p.getEyeLocation();
                bolts.add(new Bolt(p,eye,eye.getDirection(),rules.stat(spell,"range")+spell.bonus(level)*rules.stat(spell,"bonus-range"),rules.damage(spell),spell));
            }
            case BUILD_FLIGHT -> {
                if(p.getAllowFlight() || state.rise>0 || !protection.outsideRegions(p.getLocation())) return false;
                state.previousAllowFlight=p.getAllowFlight();
                p.setAllowFlight(true);
                p.setFlying(true);
                state.flight=now+duration;
            }
            case FEATHER -> {
                if(!p.addPotionEffect(new PotionEffect(PotionEffectType.SLOW_FALLING,effectTicks,0))) return false;
            }
            case MAGNET -> {
                if(magnetTargets(p,rules.radius(spell,level)).isEmpty()) return false;
                state.magnet=now+duration;
            }
            case COMBAT_FLIGHT -> {
                if(state.rise>now || p.isFlying() || !protection.outsideRegions(p.getLocation())) return false;
                if(!p.addPotionEffect(new PotionEffect(PotionEffectType.LEVITATION,effectTicks,0))) return false;
                state.rise=now+duration;
            }
            case BARRIER -> state.barrier=now+duration;
            case RIFT -> {
                Location origin=p.getLocation();
                Location destination=destination(p,rules.stat(spell,"distance"));
                if(destination==null || !p.teleport(destination,PlayerTeleportEvent.TeleportCause.PLUGIN)) return false;
                glyph(origin,Particle.PORTAL,70);
                later(p,state,origin,Math.round(rules.stat(spell,"delay-seconds")*20),()->rift(p,origin,level));
            }
            case RESONANCE -> {
                Location origin=p.getLocation();
                wave(origin);
                later(p,state,origin,Math.round(rules.stat(spell,"delay-seconds")*20),()->resonance(p,origin));
            }
            default -> { return false; }
        }
        return true;
    }

    private void later(Player p,State state,Location origin,long delay,Runnable effect) {
        Bukkit.getScheduler().runTaskLater(plugin,()->{
            if(p.isOnline() && !p.isDead() && p.getWorld()==origin.getWorld()
                    && states.get(p.getUniqueId())==state && items.allowed(p,1)) effect.run();
        },delay);
    }

    Location destination(Player p,double distance) {
        Location start=p.getLocation();
        Vector direction=p.getEyeLocation().getDirection();
        // Sample the swept player box so corners and low ceilings stop the teleport too.
        Location last=null;
        for(double length=.25;length<=distance;length+=.25) {
            Vector shift=direction.clone().multiply(length);
            Location next=start.clone().add(shift);
            if(!next.isChunkLoaded() || !next.getWorld().getWorldBorder().isInside(next)) break;
            var box=p.getBoundingBox().shift(shift);
            if(box.getMinY()<next.getWorld().getMinHeight() || box.getMaxY()>=next.getWorld().getMaxHeight()) break;
            boolean free=true;
            for(int x=Location.locToBlock(box.getMinX());x<=Location.locToBlock(box.getMaxX()) && free;x++)
                for(int y=Location.locToBlock(box.getMinY());y<=Location.locToBlock(box.getMaxY()) && free;y++)
                    for(int z=Location.locToBlock(box.getMinZ());z<=Location.locToBlock(box.getMaxZ());z++) {
                        var block=next.getWorld().getBlockAt(x,y,z);
                        if(!block.isPassable() && block.getBoundingBox().overlaps(box)) { free=false; break; }
                    }
            if(!free || !protection.outsideRegions(next)) break;
            if(length>=1) last=next;
        }
        return last;
    }

    private List<Item> magnetTargets(Player p,double radius) {
        Location center=p.getLocation();
        if(!protection.outsideRegions(center)) return List.of();
        return center.getWorld().getNearbyEntities(center,radius,radius,radius).stream()
                .filter(Item.class::isInstance).map(Item.class::cast)
                .filter(i->i.getLocation().distanceSquared(center)<=radius*radius)
                .filter(i->(i.getOwner()==null || i.getOwner().equals(p.getUniqueId())) && p.hasLineOfSight(i)
                        && protection.outsideRegions(i.getLocation())).toList();
    }

    private void bolt(Bolt bolt,List<Bolt> next) {
        Player p=bolt.caster();
        Location at=bolt.position();
        if(!p.isOnline() || p.isDead() || p.getWorld()!=at.getWorld() || !items.allowed(p,3)) return;
        double step=Math.min(1.5,bolt.remaining());
        var ray=at.getWorld().rayTrace(at,bolt.direction(),step,FluidCollisionMode.NEVER,true,.22,
                entity->protection.enemy(p,entity));
        Location end=ray==null ? at.clone().add(bolt.direction().clone().multiply(step)) : ray.getHitPosition().toLocation(at.getWorld());
        for(int i=1;i<=4;i++) glyph(at.clone().add(end.toVector().subtract(at.toVector()).multiply(i/4.0)),Particle.FLAME,3);
        if(ray!=null) {
            glyph(end,Particle.FLAME,32);
            if(ray.getHitEntity() instanceof LivingEntity target) strike(p,target,bolt.damage(),bolt.spell());
        } else if(bolt.remaining()>step) next.add(new Bolt(p,end,bolt.direction(),bolt.remaining()-step,bolt.damage(),bolt.spell()));
    }

    private List<LivingEntity> enemies(Player p,Location origin,double radius) {
        return origin.getWorld().getNearbyEntities(origin,radius,radius,radius).stream()
                .filter(e->protection.enemy(p,e)).map(LivingEntity.class::cast)
                .filter(e->e.getLocation().distanceSquared(origin)<=radius*radius)
                .filter(e->{
                    Vector direction=e.getBoundingBox().getCenter().subtract(origin.toVector());
                    return direction.lengthSquared()<1e-6 || origin.getWorld().rayTraceBlocks(origin,direction,
                            direction.length(),FluidCollisionMode.NEVER,true)==null;
                }).sorted(Comparator.comparingDouble(e->e.getLocation().distanceSquared(origin))).toList();
    }

    private void rift(Player p,Location origin,int level) {
        Location center=origin.clone().add(0,1,0);
        glyph(center,Particle.EXPLOSION_EMITTER,1);
        for (int i = 0; i < 4; i++) {
            double angle = i * Math.PI / 2;
            glyph(center.clone().add(Math.cos(angle)*1.35,.35,Math.sin(angle)*1.35),Particle.EXPLOSION_EMITTER,1);
        }
        glyph(center,Particle.REVERSE_PORTAL,80);
        origin.getWorld().playSound(origin,Sound.ENTITY_GENERIC_EXPLODE,3,.7f);
        for(LivingEntity target:enemies(p,center,rules.radius(Spell.RIFT,level))) strike(p,target,rules.damage(Spell.RIFT),Spell.RIFT);
    }

    private void wave(Location origin) {
        for(int ring=1;ring<=4;ring++) for(int i=0;i<32;i++) {
            double angle=i*Math.PI/16;
            Location point=origin.clone().add(Math.cos(angle)*ring,2.3+ring*.55,Math.sin(angle)*ring);
            point.getWorld().spawnParticle(Particle.DUST,point,1,0,0,0,0,
                    new Particle.DustOptions(ring%2==0?Color.AQUA:Color.fromRGB(145,95,255),1.4f));
        }
        origin.getWorld().playSound(origin,Sound.BLOCK_BEACON_POWER_SELECT,1,.65f);
    }

    private void resonance(Player p,Location origin) {
        Location center=origin.clone().add(0,1.3,0);
        var targets=enemies(p,center,rules.stat(Spell.RESONANCE,"radius"));
        int waves=rules.count("spells.resonance.waves");
        int hitsPerTarget=rules.count("spells.resonance.max-hits");
        double reach=Math.min(8,rules.stat(Spell.RESONANCE,"radius"));
        List<Location> streams=new ArrayList<>(waves);
        for(int i=0;i<waves;i++) {
            double angle=i*Math.PI*2/waves;
            Vector direction=i<targets.size()*hitsPerTarget
                    ? targets.get(i%targets.size()).getBoundingBox().getCenter().subtract(center.toVector())
                    : new Vector(Math.cos(angle)*reach,0,Math.sin(angle)*reach);
            streams.add(center.clone().add(direction).add(0,rules.stat(Spell.RESONANCE,"fire-height"),0));
            int segments=Math.max(1,(int)Math.ceil(direction.length()));
            for(int step=1;step<=segments;step++) glyph(center.clone().add(direction.clone().multiply(step/(double)segments)),Particle.SONIC_BOOM,1);
        }
        State state=states.get(p.getUniqueId());
        for(int pulse=0;pulse<rules.count("spells.resonance.fire-count");pulse++) {
            later(p,state,origin,Math.round(20*(rules.stat(Spell.RESONANCE,"fire-delay-seconds")+rules.stat(Spell.RESONANCE,"fire-interval-seconds")*pulse)),()-> {
                for(Location top:streams) bolts.add(new Bolt(p,top.clone(),new Vector(0,-1,0),rules.stat(Spell.RESONANCE,"fire-range"),rules.fireDamage(),Spell.RESONANCE));
            });
        }
        center.getWorld().playSound(center,Sound.ENTITY_WARDEN_SONIC_BOOM,1,.9f);
        Map<LivingEntity,Integer> hits=new LinkedHashMap<>();
        for(int i=0;i<Math.min(waves,targets.size()*hitsPerTarget);i++) hits.merge(targets.get(i%targets.size()),1,Integer::sum);
        // Apply the combined damage once so vanilla hit invulnerability doesn't swallow the second pulse.
        hits.forEach((target,count)->strike(p,target,rules.damage(Spell.RESONANCE)*count,Spell.RESONANCE));
    }

    private void strike(Player p,LivingEntity target,double amount,Spell spell) {
        if(expectedTarget!=null || !protection.enemy(p,target)) return;
        Rune key=new Rune(p.getUniqueId(),target.getUniqueId());
        long now=System.currentTimeMillis();
        boolean marked=runes.getOrDefault(key,0L)>now && (spell==Spell.FIREBALL || spell==Spell.RIFT);
        expectedTarget=target;
        expectedCaster=p;
        try {
            target.damage(amount+(marked?rules.damage(Spell.RUNE):0),p);
            if(spellDamage==null || spellDamage.isCancelled() || spellDamage.getFinalDamage()<=0) return;
            if(marked) runes.remove(key);
            else if(spell==Spell.FIREBALL && items.allowed(p,Spell.RUNE.level) && !target.isDead()) {
                runes.put(key,now+rules.duration(Spell.RUNE,0));
                glyph(target.getLocation().add(0,target.getHeight(),0),Particle.ENCHANT,32);
            }
        } finally { expectedTarget=null; expectedCaster=null; spellDamage=null; }
    }

    private void castRing(Location center, Particle particle) {
        for (int i = 0; i < 18; i++) {
            double angle = i * Math.PI / 9;
            Location point = center.clone().add(Math.cos(angle) * .8, .25 + i * .065, Math.sin(angle) * .8);
            point.getWorld().spawnParticle(particle, point, 1, 0, 0, 0, 0);
        }
    }

    private void glyph(Location loc,Particle particle,int count) {
        loc.getWorld().spawnParticle(particle,loc,count,.2,.25,.2,.025);
    }

    @EventHandler(priority=EventPriority.HIGH,ignoreCancelled=true)
    public void barrier(EntityDamageEvent e) {
        if(!(e.getEntity() instanceof Player p)) return;
        State state=states.get(p.getUniqueId());
        if(state==null || state.barrier<=System.currentTimeMillis()) return;
        e.setDamage(e.getDamage()*(1-Math.min(100,rules.stat(Spell.BARRIER,"reduction-percent"))/100));
        glyph(p.getLocation().add(0,1,0),Particle.END_ROD,12);
    }

    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true)
    public void combat(EntityDamageEvent damage) {
        if(damage.getFinalDamage()<=0) return;
        if(damage.getEntity() instanceof Player victim) stopFlight(victim);
        if(!(damage instanceof EntityDamageByEntityEvent e)) return;
        if(e.getEntity().equals(expectedTarget) && e.getDamager().equals(expectedCaster)) spellDamage=e;
        Entity attacker=e.getDamageSource().getCausingEntity();
        if(attacker==null) attacker=e.getDamager();
        if(attacker instanceof Player p && e.getEntity() instanceof LivingEntity) stopFlight(p);
    }
    private void stopFlight(Player p) {
        State state=states.get(p.getUniqueId());
        if(state!=null) endFlight(p,state);
    }
    private void endFlight(Player p,State state) {
        if(state.flight==0) return;
        state.flight=0;
        if(p.getGameMode()==GameMode.SURVIVAL || p.getGameMode()==GameMode.ADVENTURE) {
            p.setFlying(false);
            p.setAllowFlight(state.previousAllowFlight);
            p.setFallDistance(0);
        }
        var profile=plugin.getProfiles().get(p);
        profile.startCooldown(Spell.BUILD_FLIGHT.key(),rules.cooldown(Spell.BUILD_FLIGHT));
        plugin.getProfiles().save(profile);
    }

    @EventHandler(priority=EventPriority.LOWEST) public void quit(PlayerQuitEvent e) { clear(e.getPlayer()); }
    @EventHandler public void world(PlayerChangedWorldEvent e) { clear(e.getPlayer()); }
    @EventHandler public void death(PlayerDeathEvent e) { clear(e.getPlayer()); }

    @EventHandler(priority=EventPriority.MONITOR)
    public void experience(PlayerExpChangeEvent e) {
        if(e.getAmount()>0 && items.allowed(e.getPlayer(),1))
            plugin.getXp().addXp(e.getPlayer(),(long)e.getAmount()*plugin.getConfig().getInt("mage.vanilla-xp-multiplier",5),"Магический опыт");
    }

    private void aura(Player p,long now) {
        for(int i=0;i<3;i++) {
            double angle=now/650.0+i*Math.PI*2/3;
            Location point=p.getLocation().add(Math.cos(angle)*.55,.25+.2*Math.sin(angle*2),Math.sin(angle)*.55);
            var color=i==0?Color.fromRGB(235,35,75):Color.fromRGB(155,40,220);
            point.getWorld().spawnParticle(Particle.DUST,point,1,0,0,0,0,new Particle.DustOptions(color,1.05f));
        }
    }

    private void tick() {
        ticks++;
        long now=System.currentTimeMillis();
        var current=new ArrayList<>(bolts);
        bolts.clear();
        for(Bolt bolt:current) bolt(bolt,bolts);
        runes.values().removeIf(end->end<=now);
        if(ticks%5==0) items.tick(now);
        for(Player p:Bukkit.getOnlinePlayers()) {
            if(p.isDead() || !items.allowed(p,1)) continue;
            if(ticks%3==0 && !p.isInvisible() && p.getGameMode()!=GameMode.SPECTATOR) aura(p,now);
            State state=states.get(p.getUniqueId());
            if(state!=null) {
                if(state.flight>0 && (now>=state.flight || !protection.outsideRegions(p.getLocation()))) endFlight(p,state);
                if(state.rise>0 && state.rise<=now) {
                    state.rise=0;
                    p.addPotionEffect(new PotionEffect(PotionEffectType.SLOW_FALLING,(int)(20*rules.stat(Spell.COMBAT_FLIGHT,"descent-seconds")),0));
                }
                if(state.magnet>now) {
                    for(Item item:magnetTargets(p,rules.radius(Spell.MAGNET,plugin.getProfiles().get(p).getLevel()))) {
                        Vector pull=p.getLocation().add(0,.6,0).toVector().subtract(item.getLocation().toVector());
                        if(pull.lengthSquared()>.05) item.setVelocity(pull.normalize().multiply(rules.stat(Spell.MAGNET,"strength")));
                    }
                }
            }
            ItemStack tool=p.getInventory().getItemInMainHand();
            var tier=items.staff(tool);
            if(tier==null || !items.allowed(p,tier.level) || p.getGameMode()==GameMode.SPECTATOR) {
                if(state!=null) state.heldTicks=0;
                continue;
            }
            int restore=ticks%10==0 && p.isInWater() ? (int)rules.value("water-mana-per-second") : 0;
            if(items.allowed(p,rules.passiveLevel())) {
                if(state==null) state=states.computeIfAbsent(p.getUniqueId(),id->new State());
                state.heldTicks+=2;
                if(state.heldTicks>=rules.passiveTicks()) {
                    state.heldTicks=0;
                    restore+=rules.passiveMana();
                }
            } else if(state!=null) state.heldTicks=0;
            if(restore>0 && items.mana(tool,tier)<items.capacity(tier))
                items.setMana(tool,tier,items.mana(tool,tier)+restore);
            if(ticks%5==0 && !items.isMana(p.getOpenInventory().getTopInventory())) {
                Spell spell=selected(p);
                String ready=items.allowed(p,spell.level) ? readiness(p,spell) : "Ур. "+spell.level;
                if(items.mana(tool,tier)<rules.cost(spell) && ready.equals("Готово")) ready="Мало маны";
                p.sendActionBar(Util.mm("<aqua>✦ "+items.mana(tool,tier)+"/"+items.capacity(tier)
                        +" <gray>◆ <white>"+spell.title+" <gray>• <gold>"+ready));
            }
        }
    }
}
