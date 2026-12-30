package net.safirey.hollowhours;

import java.util.ArrayList;
import org.bukkit.*;
import org.bukkit.block.data.type.Bed;
import org.bukkit.entity.*;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.*;
import org.bukkit.util.Vector;

/** Binds the Blood cat timeline to the standalone drop and the five-stage story. */
final class Gift {
    private Gift() {}

    static boolean scene(Encounter e, int stage, Location wakeBed, Runnable delivered) {
        return switch (Blood.omen_gift(stage)) {
            case 1 -> present(e, stage, delivered);
            case 2 -> bedside(e, stage, wakeBed, false);
            case 3 -> bedside(e, stage, wakeBed, true);
            default -> false;
        };
    }

    private static boolean present(Encounter e, int stage, Runnable delivered) {
        Player p = e.player;
        Location target = p.getLocation();
        Location start = Scene.spot(target, p.getEyeLocation(), 3, 6, 1, true,
                loc -> Scene.sight(loc.clone().add(0, .35, 0), target.clone().add(0, .35, 0)));
        if (start == null) return false;
        Vector delta = target.toVector().subtract(start.toVector());
        double[] points = new double[128];
        int probes = Blood.omen_path(true, true, delta.getX(), delta.getY(), delta.getZ(), points);
        var path = new ArrayList<Location>(probes);
        for (int i = 0; i < probes; ++i) {
            Location step = start.clone().add(points[2 * i], 0, points[2 * i + 1]);
            if (!Scene.floor(step, 1)) break;
            path.add(Scene.surface(step));
        }
        int[] frame = new int[4];
        int duration = Blood.omen_cat(stage, path.size(), 0, 0, frame);
        if (duration == 0) return false;
        Cat cat = e.spawn(start, Cat.class, c -> {
            c.setAdult();
            c.setCatType(Cat.Type.ALL_BLACK);
        });
        e.sound(start, "minecraft:entity.cat.stray_ambient", .8f);
        ItemDisplay[] present = new ItemDisplay[1];
        return e.run(duration, t -> {
            boolean walking = e.entities.contains(cat);
            double distance = walking ? cat.getLocation().distanceSquared(p.getLocation()) : 0;
            switch (Blood.omen_cat(stage, path.size(), t, distance, frame)) {
                case 0 -> { return false; }
                case 2 -> {
                    Location next = path.get(frame[0]);
                    if (!Scene.loaded(next) || !cat.teleport(next)) return false;
                    Scene.face(cat, p.getEyeLocation());
                }
                case 3 -> Scene.face(cat, p.getEyeLocation());
                case 4 -> {
                    Scene.face(cat, p.getEyeLocation());
                    Location at = cat.getLocation();
                    Location mouth = at.clone().add(0, .42, 0).add(Scene.flat(start).multiply(.38));
                    if (!Scene.loaded(mouth)) return false;
                    ItemStack item = switch (frame[1]) {
                        case 0 -> new ItemStack(Material.BONE);
                        case 1 -> new ItemStack(Material.SKELETON_SKULL);
                        case 2 -> e.head();
                        default -> throw new IllegalStateException("Unknown cat gift");
                    };
                    present[0] = e.prop(mouth, ItemDisplay.class, d -> {
                        d.setItemStack(item);
                        d.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.GROUND);
                        d.setTeleportDuration(5);
                    });
                    e.sound(at, "minecraft:entity.item.pickup", .5f);
                    if (frame[2] > 0) p.addPotionEffect(new PotionEffect(PotionEffectType.DARKNESS,
                            frame[2], 0, false, false, true));
                    // A blocked approach or a rejected display must leave the saved chapter intact.
                    delivered.run();
                }
                case 5 -> {
                    ItemDisplay item = present[0];
                    if (item != null && item.isValid()) item.teleport(item.getLocation().subtract(0, .24, 0));
                }
                case 6 -> {
                    if (!walking) break;
                    Location back = path.get(frame[0]).clone();
                    back.setYaw(back.getYaw() + frame[3]);
                    if (!Scene.loaded(back) || !cat.teleport(back)) e.retire(cat);
                }
                case 7 -> { if (walking) e.retire(cat); }
            }
            return true;
        });
    }

    private static boolean bedside(Encounter e, int stage, Location wakeBed, boolean visitor) {
        var beds = new ArrayList<Location>();
        Location anchor = wakeBed == null ? null : wakeBed.clone().add(.5, .5, .5);
        Scene.nearby(e.player.getLocation(), 5, b -> {
            if (!(b.getBlockData() instanceof Bed bed)) return;
            Location center = Scene.center(b);
            if (Blood.omen_bed(bed.getPart() == Bed.Part.HEAD, bed.isOccupied(),
                    anchor == null ? 0 : center.distanceSquared(anchor))) beds.add(center);
        });
        int[] frame = new int[4];
        int duration = Blood.omen_cat(stage, 0, 0, 0, frame);
        for (Location bed : beds) {
            if (!Scene.sight(e.player.getEyeLocation(), bed.clone().add(0, .2, 0))) continue;
            if (!visitor) {
                e.watch(bed);
                Location under = bed.clone().subtract(0, 1, 0);
                e.sound(under, "minecraft:entity.cat.ambient", .65f);
                return e.run(duration, t -> {
                    if (Blood.omen_cat(stage, 0, t, 0, frame) == 8)
                        e.sound(under, "minecraft:entity.cat.beg_for_food", .6f);
                    return true;
                });
            }
            for (Vector side : new Vector[]{new Vector(1, 0, 0), new Vector(-1, 0, 0),
                    new Vector(0, 0, 1), new Vector(0, 0, -1)}) {
                Location at = bed.clone().add(side).subtract(0, .5, 0);
                if (!Scene.floor(at, 1)) continue;
                Scene.surface(at);
                if (!Scene.sight(e.player.getEyeLocation(), at.clone().add(0, .4, 0))) continue;
                e.watch(bed);
                Cat cat = e.spawn(at, Cat.class, c -> {
                    c.setCatType(Cat.Type.ALL_BLACK);
                    c.setSitting(true);
                    c.setCustomName(e.player.getName());
                    c.setCustomNameVisible(true);
                });
                e.sound(at, "minecraft:entity.cat.purr", .65f);
                return e.run(duration, t -> {
                    Scene.face(cat, e.player.getEyeLocation());
                    return true;
                });
            }
        }
        return false;
    }
}
