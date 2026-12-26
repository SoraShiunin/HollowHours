package net.safirey.hollowhours;

import java.util.ArrayList;
import java.util.List;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.IronGolem;
import org.bukkit.entity.Villager;
import org.bukkit.util.Vector;

final class GuardianStories {
    private GuardianStories() {}

    static boolean start(Chapter c) {
        return switch (c.story) {
            case LAST_GUARDIAN -> guardian(c);
            case END_KNOWS_YOUR_NAME -> remembered(c);
            default -> false;
        };
    }

    private static boolean guardian(Chapter c) {
        Encounter e = c.e;
        if (!c.forced && e.world.getEnvironment() != World.Environment.NORMAL) return false;
        return switch (c.stage) {
            case 1 -> c.base();
            case 2, 3 -> village(c);
            case 4 -> c.sign("We tried to", "protect you.", "",
                    "flee".equals(c.response) ? "Keep running." : "Stay inside.");
            case 5, 6 -> sentries(c);
            default -> false;
        };
    }

    // Treat two nearby villagers as a settlement. Don't load chunks to locate structures.
    private static boolean village(Chapter c) {
        Encounter e = c.e;
        Location here = e.player.getLocation();
        if (!c.forced) {
            if (c.stage == 3 && c.origin != null) {
                double dx = c.origin.getX() - here.getX(), dz = c.origin.getZ() - here.getZ();
                if (dx * dx + dz * dz < 96 * 96) return false;
            }
            int residents = 0;
            for (Entity actor : e.player.getNearbyEntities(32, 16, 32)) {
                if (actor instanceof Villager && actor.isValid() && !e.plugin.actors.containsKey(actor.getUniqueId())
                        && actor.getLocation().distanceSquared(here) <= 32 * 32 && ++residents == 2) break;
            }
            if (residents < 2) return false;
        }
        if (!c.base()) return false;
        if (c.stage == 2) c.remember(here);
        else e.sound(here, "minecraft:block.bell.resonate", .62f);
        return true;
    }

    private static boolean sentries(Chapter c) {
        Encounter e = c.e;
        boolean finale = c.stage == 6;
        List<Location> spots = formation(e, 4, true, true, 4);
        List<IronGolem> guards = new ArrayList<>();
        for (Location spot : spots) {
            spot.setYaw(spot.getYaw() + 180);
            IronGolem golem = e.spawn(spot, IronGolem.class, g -> g.setPlayerCreated(true));
            guards.add(golem);
            golem.setRotation(spot.getYaw(), 0);
        }
        e.sound(spots.getFirst(), "minecraft:entity.iron_golem.step", .6f);
        // Fleeing the watch cuts the warning short. Investigating buys a longer salute.
        int turn = "flee".equals(c.response) ? 12 : "investigate".equals(c.response) ? 46 : 30;
        int fall = turn + 45;
        return e.run(finale ? fall + 23 : 110, t -> {
            if (!finale) {
                if (t % 24 == 0) {
                    int i = t / 24 - 1;
                    e.sound(spots.get(i), "minecraft:entity.iron_golem.repair", .55f);
                    guards.get(i).setRotation(spots.get(i).getYaw(), -22);
                }
                return true;
            }
            if (t < turn || t > fall) return true;
            if (t == turn) e.sound(spots.getFirst(), "minecraft:block.bell.resonate", .6f);
            if (t == fall) {
                e.sound(e.player.getLocation(), "minecraft:entity.iron_golem.death", .68f);
                for (IronGolem golem : guards) Omens.collapse(e, golem);
            } else {
                for (int i = 0; i < guards.size(); i++) {
                    if (t < turn + 20) guards.get(i).setRotation(spots.get(i).getYaw() + 9 * (t - turn), 0);
                    else Scene.face(guards.get(i), e.player.getEyeLocation());
                }
            }
            return true;
        });
    }

    private static boolean remembered(Chapter c) {
        Encounter e = c.e;
        World.Environment dimension = c.stage <= 2 ? World.Environment.THE_END : World.Environment.NORMAL;
        if (!c.forced && e.world.getEnvironment() != dimension) return false;
        if (c.stage == 4) return c.sign("We remember.", "", e.player.getName());
        boolean surround = c.stage >= 5;
        int count = surround ? 10 : c.stage == 2 ? 2 : 1;
        double distance = "flee".equals(c.response) ? 4 : 6;
        List<Location> spots = formation(e, count, surround, false, distance);
        return Omens.apparitions(e, spots, c.stage == 6 ? 34 : 60, c.stage == 6, "investigate".equals(c.response));
    }

    // Reserve all positions before spawning anything. Keep the first slot in front
    // of the player so the surviving double appears at the front of the formation.
    private static List<Location> formation(Encounter e, int count, boolean ring, boolean wide, double radius) {
        Location center = e.player.getLocation(), eye = e.player.getEyeLocation();
        List<Location> spots = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            double angle = ring ? i * 2 * Math.PI / count : count == 1 ? 0 : (i == 0 ? -.24 : .24);
            Location chosen = null;
            for (double offset : new double[]{0, .11, -.11}) {
                Vector ray = Scene.flat(center).rotateAroundY(angle + offset);
                for (double step : new double[]{0, 1, -1, 2}) {
                    Location guess = center.clone().add(ray.clone().multiply(radius + step));
                    if (!Scene.loaded(guess)) continue;
                    Location at = Scene.ground(guess, 3, 1);
                    if (at == null || (wide && !Omens.clearForGolem(at))
                            || spots.stream().anyMatch(s -> s.distanceSquared(at) < (wide ? 5 : 2))
                            || !Scene.sight(eye, at.clone().add(0, 1.65, 0))) continue;
                    chosen = at.setDirection(center.toVector().subtract(at.toVector()).setY(0));
                    break;
                }
                if (chosen != null) break;
            }
            if (chosen == null) throw new Encounter.Unavailable("Need " + count +
                    " visible, clear three-block-high spaces " + (ring ? "around" : "in front of") + " the player.");
            spots.add(chosen);
        }
        return spots;
    }
}
