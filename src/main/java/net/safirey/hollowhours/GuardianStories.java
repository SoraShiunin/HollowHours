package net.safirey.hollowhours;

import java.util.ArrayList;
import java.util.List;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.IronGolem;
import org.bukkit.entity.Villager;
import org.bukkit.util.Vector;

/** Resolves the chapter selected by Blood against the loaded Spigot world. */
final class GuardianStories {
    private GuardianStories() {}

    static boolean start(Chapter c) {
        Encounter e = c.e;
        World.Environment dimension = e.world.getEnvironment();
        int[] plan = new int[8];
        int cue = Blood.omen_chapter(c.story == Story.LAST_GUARDIAN, c.stage, c.forced,
                dimension == World.Environment.NORMAL, dimension == World.Environment.THE_END,
                c.responseCode(), plan);
        return switch (cue) {
            case 1 -> c.base();
            case 2, 3 -> village(c, cue == 3);
            case 4, 5 -> c.sign("We tried to", "protect you.", "", cue == 5 ? "Keep running." : "Stay inside.");
            case 6 -> sentries(e, formation(e, plan[0], plan[1], true), plan[2], plan[3], plan[4]);
            case 7 -> c.sign("We remember.", "", e.player.getName());
            case 8 -> Omens.apparitions(e, formation(e, plan[0], plan[1], false),
                    plan[5], plan[6] != 0, plan[7] != 0);
            default -> false;
        };
    }

    private static boolean village(Chapter c, boolean second) {
        Encounter e = c.e;
        Location here = e.player.getLocation();
        int residents = 0;
        if (!c.forced) {
            for (Entity actor : e.player.getNearbyEntities(32, 16, 32)) {
                if (actor instanceof Villager && actor.isValid() && !e.plugin.actors.containsKey(actor.getUniqueId())
                        && actor.getLocation().distanceSquared(here) <= 32 * 32) residents++;
            }
        }
        double dx = c.origin == null ? 0 : c.origin.getX() - here.getX();
        double dz = c.origin == null ? 0 : c.origin.getZ() - here.getZ();
        if (!Blood.omen_settlement(second, c.forced, c.origin != null, dx, dz, residents) || !c.base())
            return false;
        if (second) e.sound(here, "minecraft:block.bell.resonate", .62f);
        else c.remember(here);
        return true;
    }

    private static boolean sentries(Encounter e, List<Location> spots, int turn, int fall, int duration) {
        List<IronGolem> guards = new ArrayList<>();
        for (Location spot : spots) {
            spot.setYaw(spot.getYaw() + 180);
            IronGolem golem = e.spawn(spot, IronGolem.class, g -> g.setPlayerCreated(true));
            guards.add(golem);
            golem.setRotation(spot.getYaw(), 0);
        }
        e.sound(spots.getFirst(), "minecraft:entity.iron_golem.step", .6f);
        int[] pose = new int[2];
        return e.run(duration, t -> {
            int cue = Blood.omen_sentries(t, turn, fall, pose);
            switch (cue) {
                case 1 -> {
                    int actor = pose[0];
                    e.sound(spots.get(actor), "minecraft:entity.iron_golem.repair", .55f);
                    guards.get(actor).setRotation(spots.get(actor).getYaw(), pose[1]);
                }
                case 2, 3 -> {
                    if (cue == 2) e.sound(spots.getFirst(), "minecraft:block.bell.resonate", .6f);
                    for (int i = 0; i < guards.size(); i++)
                        guards.get(i).setRotation(spots.get(i).getYaw() + pose[1], 0);
                }
                case 4 -> {
                    Location look = e.player.getEyeLocation();
                    for (IronGolem golem : guards) Scene.face(golem, look);
                }
                case 5 -> {
                    e.sound(e.player.getLocation(), "minecraft:entity.iron_golem.death", .68f);
                    for (IronGolem golem : guards) Omens.collapse(e, golem);
                }
            }
            return true;
        });
    }

    // Reserve the entire formation before spawning an actor. Blood supplies
    // preferred positions in order and the host checks clearance and sight.
    private static List<Location> formation(Encounter e, int count, double radius, boolean wide) {
        Location center = e.player.getLocation(), eye = e.player.getEyeLocation();
        Vector forward = Scene.flat(center);
        double[] points = new double[24];
        List<Location> spots = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            int candidates = Blood.omen_formation(i, count, radius, forward.getX(), forward.getZ(), points);
            Location chosen = null;
            for (int j = 0; j < candidates; j++) {
                Location guess = center.clone().add(points[j * 2], 0, points[j * 2 + 1]);
                if (!Scene.loaded(guess)) continue;
                Location at = Scene.ground(guess, 3, 1);
                if (at == null || (wide && !Omens.clearForGolem(at))
                        || spots.stream().anyMatch(s -> s.distanceSquared(at) < (wide ? 5 : 2))
                        || !Scene.sight(eye, at.clone().add(0, 1.65, 0))) continue;
                chosen = at.setDirection(center.toVector().subtract(at.toVector()).setY(0));
                break;
            }
            if (chosen == null) throw new Encounter.Unavailable("Need " + count +
                    " visible, clear three-block-high spaces " + (count > 2 ? "around" : "in front of") + " the player.");
            spots.add(chosen);
        }
        return spots;
    }
}
