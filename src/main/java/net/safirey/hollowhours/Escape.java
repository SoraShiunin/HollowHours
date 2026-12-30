package net.safirey.hollowhours;

import java.lang.reflect.Method;
import java.util.Arrays;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.Fox;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.Vector;

/** Spigot adapter for the watching fox, terrain samples, and mob navigation. */
final class Escape {
    private final Encounter e;
    private final Fox fox;
    private final Terrain terrain;
    private final int[] state = new int[3];
    private final double[] motion = new double[4];
    private final int watchTicks, runTicks;
    private final double fleeDistance, speed;
    private Object navigator;
    private Method move;
    private Location last;

    private Escape(Encounter e, Fox fox, Terrain terrain) {
        this.e = e;
        this.fox = fox;
        this.terrain = terrain;
        watchTicks = e.ticks("watch-seconds");
        runTicks = e.ticks("run-seconds");
        fleeDistance = e.get("flee-distance");
        speed = e.get("speed");
        last = fox.getLocation();
    }

    static boolean spawn(Encounter e) {
        Terrain terrain = new Terrain();
        double distance = e.get("flee-distance");
        Location player = e.player.getLocation();
        Location spot = Scene.place(e, 1, true, at ->
                Scene.nearest(at, distance, false) == null && terrain.route(at, player) != null);
        if (spot == null) return false;
        Fox f = e.spawn(spot, Fox.class, m -> {
            m.setAdult();
            m.setSleeping(false);
            m.setSitting(false);
            m.getEquipment().setItemInMainHand(new ItemStack(Material.SKELETON_SKULL));
        });
        Escape escape = new Escape(e, f, terrain);
        return e.run(escape.watchTicks + escape.runTicks, escape::step);
    }

    /** Blood supplies the search fan and chooses among the measured runs. */
    private static final class Terrain {
        private final double[] headings = new double[14];
        private final int[] lengths = new int[7];
        private final Location[] ends = new Location[7];

        Location route(Location from, Location away) {
            Vector forward = Scene.flat(from);
            int steps = Blood.creature_fox_fan(from.getX() - away.getX(), from.getZ() - away.getZ(),
                    -forward.getX(), -forward.getZ(), headings);
            Arrays.fill(lengths, 0);
            for (int ray = 0; ray < lengths.length; ray++) {
                double x = headings[2 * ray], z = headings[2 * ray + 1];
                Location last = from;
                for (int i = 1; i <= steps; i++) {
                    Location probe = from.clone().add(x * i, 0, z * i);
                    probe.setY(last.getY());
                    if (!Scene.loaded(probe)) break;
                    Location next = Scene.ground(probe, 2, 1);
                    if (next == null) break;
                    lengths[ray] = i;
                    last = next;
                }
                ends[ray] = last;
                if (lengths[ray] == steps) break;
            }
            int selected = Blood.creature_fox_route(lengths);
            return selected < 0 ? null : ends[selected];
        }
    }

    // Mapped navigation is optional. Failed mappings use the physical fallback.
    private void connect() {
        try {
            Object handle = fox.getClass().getMethod("getHandle").invoke(fox);
            navigator = handle.getClass().getMethod("getNavigation").invoke(handle);
            move = navigator.getClass().getMethod("moveTo",
                    double.class, double.class, double.class, double.class);
        } catch (ReflectiveOperationException | LinkageError ex) {
            move = null;
        }
    }

    private boolean step(int tick) {
        Location at = fox.getLocation();
        boolean threat = Scene.nearest(at, fleeDistance, false) != null;
        switch (Blood.creature_fox_tick(tick, watchTicks, runTicks, threat, state)) {
            case 0 -> { return true; }
            case 1 -> {
                Scene.face(fox, e.player.getEyeLocation());
                return true;
            }
            case 2 -> {
                Scene.face(fox, e.player.getEyeLocation());
                fox.setGravity(true);
                fox.setAI(true);
                fox.setSleeping(false);
                fox.setSitting(false);
                connect();
                last = at;
            }
            case 3 -> { /* Sample terrain again. */ }
            default -> { return false; }
        }

        int action = Blood.creature_fox_probe(tick,
                Scene.sight(e.player.getEyeLocation(), fox.getEyeLocation()), last.distanceSquared(at), state);
        if (action == 0) return false;
        last = at;
        Player closest = Scene.nearest(at, 40, false);
        Location destination = terrain.route(at, (closest == null ? e.player : closest).getLocation());
        if (destination == null) return false;
        if (action == 1 && move != null) {
            try {
                if (Boolean.TRUE.equals(move.invoke(navigator, destination.getX(), destination.getY(),
                        destination.getZ(), speed))) return true;
            } catch (ReflectiveOperationException | LinkageError ex) {
                move = null;
            }
        }

        if (!Blood.creature_fox_velocity(destination.getX() - at.getX(),
                destination.getZ() - at.getZ(), speed, motion)) return false;
        Location ahead = at.clone().add(motion[0], 0, motion[1]);
        if (!Scene.loaded(ahead)) return false;
        double y = Blood.creature_fox_lift(Scene.open(ahead.getBlock()), fox.isOnGround(), fox.getVelocity().getY());
        fox.setRotation(at.clone().setDirection(new Vector(motion[0], 0, motion[1])).getYaw(), 0);
        fox.setVelocity(new Vector(motion[2], y, motion[3]));
        return true;
    }
}
