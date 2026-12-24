package ru.botanic.shadow;

import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;
import ru.botanic.Util;

/** Заменяемые эскизы частиц. Объекты мира и собственные задачи не создаются. */
final class ShadowEffects {
    private final Particle.DustOptions ink = new Particle.DustOptions(Color.fromRGB(18, 12, 28), 1.15f);
    private final Particle.DustOptions black = new Particle.DustOptions(Color.BLACK, 1.38f);
    private final Particle.DustOptions violet = new Particle.DustOptions(Color.fromRGB(190, 67, 255), 1.2f);
    private final Particle.DustOptions bright = new Particle.DustOptions(Color.fromRGB(245, 160, 255), 1.5f);

    private void dot(World w, Vector v, Particle.DustOptions color) {
        w.spawnParticle(Particle.DUST, v.getX(), v.getY(), v.getZ(), 1, 0, 0, 0, 0, color);
    }

    private void line(World w, Vector a, Vector b, int n, Particle.DustOptions color) {
        Vector step = b.clone().subtract(a).multiply(1.0 / n);
        Vector v = a.clone();
        for (int i = 0; i <= n; i++, v.add(step)) dot(w, v, color);
    }

    void aura(Player p, long now) {
        double angle = now / 490.0;
        Vector base = p.getLocation().toVector();
        for (int i = 0; i < 3; i++) {
            double a = angle + i * Math.PI * 2 / 3;
            dot(p.getWorld(), base.clone().add(new Vector(.52*Math.cos(a), .22+.15*Math.sin(a*2), .52*Math.sin(a))), i == 0 ? ink : black);
        }
    }

    void dash(Player p) {
        Location at = p.getLocation();
        p.getWorld().spawnParticle(Particle.DUST, at.add(0,.25,0), 18,.35,.18,.35,0,ink);
        p.getWorld().spawnParticle(Particle.REVERSE_PORTAL, at, 9,.25,.25,.25,.04);
    }

    void awaken(Player p, String name, boolean awake) {
        p.sendMessage(Util.mm("<light_purple>✦ Пробуждение • <white>" + name));
        Location loc = p.getLocation();
        for (int i = 0; i < 48; i++) {
            double a = i * Math.PI / 12;
            dot(p.getWorld(), loc.toVector().add(new Vector(Math.cos(a), i / 21., Math.sin(a))),
                    i % 2 == 0 ? violet : awake ? black : ink);
        }
        p.getWorld().playSound(loc, Sound.BLOCK_AMETHYST_BLOCK_CHIME, 1, .65f);
    }

    void slash(World world, Zone z, boolean awake) {
        for (int i = -9; i <= 9; i++) {
            double t = i / 9.;
            Vector v = z.point(z.length * (.4 - .8 * t*t), z.width * t / 2, z.height * t * .35);
            dot(world, v, black);
            dot(world, v.add(z.up.clone().multiply(.13)), !awake && i % 5 == 0 ? violet : black);
        }
    }

    void spears(Player p, int count, boolean awake, long now) {
        Location loc = p.getLocation();
        loc.setPitch(0); Vector facing = loc.getDirection();
        Vector side = new Vector(-facing.getZ(), 0, facing.getX());
        Vector back = loc.toVector().subtract(facing.multiply(.68));
        for (int i = 0; i < count; i++) {
            double x = i - (count - 1) * .5;
            Vector foot = back.clone().add(side.clone().multiply(x * .47)).add(new Vector(0, .9 + .09*Math.sin(now/350. + i), 0));
            Vector tip = foot.clone().add(new Vector(0, 1.5, 0)).add(side.clone().multiply(x * .39));
            line(p.getWorld(), foot, tip, 8, awake ? black : ink);
            for (int sign : new int[]{-1, 1})
                dot(p.getWorld(), tip.clone().add(side.clone().multiply(sign*.105)).subtract(new Vector(0,.18,0)), awake ? black : violet);
        }
    }

    void flight(World w, Vector a, Vector b, boolean awake) {
        line(w, a, b, Math.max(1, (int) (a.distance(b)*4)), awake ? black : ink);
    }

    void impact(Block b, Location loc) {
        loc.getWorld().spawnParticle(Particle.BLOCK, loc, 25, .25, .25, .25, .08, b.getBlockData());
        loc.getWorld().playSound(loc, Sound.BLOCK_DEEPSLATE_BREAK, .8f, .7f);
    }

    void mark(LivingEntity t) {
        Vector v = t.getLocation().toVector().add(new Vector(0, t.getHeight()+.35, 0));
        for (int s : new int[]{1, -1})
            line(t.getWorld(), v.clone().add(new Vector(-.2, .2*s, 0)), v.clone().add(new Vector(.2, -.2*s, 0)), 4, black);
    }

    void ready(Player p, boolean awake, long now) {
        Location loc = p.getLocation();
        loc.setPitch(0); Vector f = loc.getDirection();
        Vector side = new Vector(-f.getZ(), 0, f.getX());
        Vector grip = loc.toVector().add(side).add(new Vector(0, 1.15 + .1*Math.sin(now/250.), 0));
        line(p.getWorld(), grip.clone().add(new Vector(0,-.38,0)), grip.clone().add(new Vector(0,1.25,0)), 12, awake ? black : ink);
        line(p.getWorld(), grip.clone().add(side.clone().multiply(.35)), grip.clone().subtract(side.multiply(.35)), 6, awake ? bright : violet);
        if (awake) p.getWorld().spawnParticle(Particle.REVERSE_PORTAL, grip.toLocation(p.getWorld()), 6, .15, .6, .15);
    }

    void warning(Player p, Zone z) {
        Vector head = p.getLocation().toVector().add(new Vector(0, p.getHeight()+.95, 0));
        for (int s : new int[]{1,-1}) {
            Vector end = head.clone().add(new Vector(0, s*.67, 0));
            for (int t : new int[]{1,-1}) {
                line(p.getWorld(), end, head.clone().add(new Vector(t*.46,0,0)), 6, violet);
                line(p.getWorld(), end, head.clone().add(new Vector(0,0,t*.46)), 6, bright);
            }
        }
        outline(p.getWorld(), z, violet, -.45*z.height);
    }

    void strike(World w, Zone z, boolean awake) {
        for (int i = -2; i <= 2; i++) outline(w, z, awake ? black : ink, z.height*i/5.);
        for (int cut = -1; cut <= 1; cut++) {
            for (int i = -16; i <= 16; i++) {
                double t = i / 16.;
                Vector v = z.point(t * z.length * .48, Math.sin(t * Math.PI) * z.width * .35,
                        cut * .32 + t * .5);
                dot(w, v, black);
                dot(w, v.clone().add(z.up.clone().multiply(.08)), violet);
                if (i % 4 == 0) w.spawnParticle(Particle.SWEEP_ATTACK, v.toLocation(w), 1,0,0,0,0);
            }
        }
        w.playSound(z.center.toLocation(w), Sound.ENTITY_PLAYER_ATTACK_SWEEP, 1, .5f);
    }

    private void outline(World w, Zone z, Particle.DustOptions color, double h) {
        double l = z.length/2, d = z.width/2;
        for (int s : new int[]{1,-1}) {
            line(w, z.point(l*s, d, h), z.point(l*s, -d, h), 6, color);
            line(w, z.point(l, d*s, h), z.point(-l, d*s, h), 12, color);
        }
    }
}
