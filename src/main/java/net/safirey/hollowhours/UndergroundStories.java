package net.safirey.hollowhours;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntPredicate;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.SoundCategory;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Skeleton;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.Vector;

/** Applies the mine, ravine and diamond story actions chosen by Blood. */
final class UndergroundStories {
    private UndergroundStories() {}

    // Action IDs from cave_chapter. This table binds effects, not stage numbers.
    private static final int BASE = 1, SCREAM = 2, MINER_WAVE = 3, ATTACK = 4, RELICS = 5,
            EMPTY_CART = 6, AMBUSH = 7, COPY_CART = 8, PICKAXE = 10, BLEED = 11,
            SOULS = 12, QUESTION = 13, CIRCLE = 14;
    static final int FALL = 9;

    static boolean start(Chapter c) {
        Encounter e = c.e;
        var history = e.plugin.history(e.player);
        int quiet = history.mined == null ? -1 : history.sinceDig(e.plugin.now());
        int source = c.forced ? 2 : c.context != null ? 1 : 0;
        int action = Blood.cave_chapter(c.story.ordinal(), c.stage, source, quiet);
        return switch (action) {
            case BASE -> c.base();
            case SCREAM, PICKAXE -> picks(c, action);
            case MINER_WAVE, AMBUSH -> blackout(c, action);
            case ATTACK -> attack(c);
            case RELICS -> remains(c);
            case EMPTY_CART -> Depths.minecart(e, c.forced, Depths.Ride.EMPTY);
            case COPY_CART -> Depths.minecart(e, c.forced, Depths.Ride.COPY);
            case FALL -> Depths.shaft(e, c.forced, action, c.responseCode());
            case BLEED -> bleed(c, source);
            case SOULS -> Omens.start(e, true);
            case QUESTION -> c.sign("How many more?");
            case CIRCLE -> circle(c);
            default -> false;
        };
    }

    private static boolean attack(Chapter c) {
        // The regular melee encounter handles damage, hit detection and drops.
        if (!c.base()) return false;
        Encounter e = c.e;
        Location point = e.entities.iterator().next().getLocation().add(0, 1, 0);
        e.world.spawnParticle(Particle.BLOCK, point, 40, .35, .7, .35, .12, Material.STONE.createBlockData());
        e.world.playSound(point, "minecraft:block.stone.break", SoundCategory.AMBIENT, 1, .6f);
        return true;
    }

    private static boolean picks(Chapter c, int action) {
        Encounter e = c.e;
        Location eye = e.player.getEyeLocation();
        double[] plan = new double[2], frame = new double[1];
        int duration = Blood.cave_echo(action, c.forced, eye.getBlock().getLightFromSky(), eye.getY(), plan);
        if (duration == 0) return false;
        Vector direction = Scene.flat(eye).rotateAroundY(plan[0]);
        Location start = eye.clone().add(direction.clone().multiply(plan[1]));
        if (!Scene.loaded(start)) return false;
        int response = c.responseCode();
        return e.run(duration, t -> {
            int cue = Blood.cave_echo_tick(t, action, response, frame);
            if (cue < 0) return false;
            if ((cue & 3) != 0) {
                Location at = start.clone().subtract(direction.clone().multiply(frame[0]));
                e.sound(at, (cue & 2) != 0 ? "minecraft:block.stone.break" : "minecraft:block.stone.hit", .77f);
                if ((cue & 4) != 0) e.sound(eye.clone().subtract(direction), "minecraft:block.deepslate.hit", .62f);
            }
            if ((cue & 24) != 0) {
                Location at = (cue & 16) != 0 ? eye.clone().subtract(Scene.flat(eye)) : start;
                e.sound(at, "minecraft:entity.ghast.scream", .52f);
                e.sound(at, "minecraft:entity.player.hurt", .67f);
            }
            return true;
        });
    }

    private static boolean air(Location at) {
        return Scene.loaded(at) && Scene.open(at.getBlock());
    }

    /** Resolve the ordered polar probes against loaded blocks and sight rays.
     * Each group contributes at most one result, so the ring stays distributed.
     */
    private static List<Location> sites(Chapter c, int action) {
        Encounter e = c.e;
        Location player = e.player.getLocation(), eye = e.player.getEyeLocation();
        Location origin = action == RELICS && !c.forced ? c.origin : action == AMBUSH ? eye : player;
        if (origin == null || origin.getWorld() != e.world) return List.of();
        double[] limits = new double[7], probes = new double[48];
        int count = Blood.cave_sites(action, origin.distanceSquared(player), limits, probes);
        if (count == 0) return List.of();
        int required = (int)limits[0], capacity = (int)limits[1], range = (int)limits[3],
                height = (int)limits[5], group = (int)limits[6];
        if (action == MINER_WAVE) {
            Location point = Scene.spot(player, eye, probes[0], probes[1], height, true, l -> true);
            return point == null ? List.of() : List.of(point);
        }
        List<Location> spots = new ArrayList<>(capacity);
        for (int i = 0; i < count && spots.size() < capacity; i += group) {
            for (int j = i; j < i + group; j++) {
                Vector offset = Scene.flat(player).rotateAroundY(probes[2*j]).multiply(probes[2*j+1]);
                Location guess = origin.clone().add(offset);
                if (!Scene.loaded(guess)) continue;
                Location point = action == AMBUSH ? ceiling(guess, range, height) : Scene.ground(guess, height, range);
                if (point == null || !Blood.cave_site_fits(action, player.distanceSquared(point), point.getY() - eye.getY())
                        || !Scene.sight(eye, point.clone().add(0, limits[4], 0))
                        || spots.stream().anyMatch(a -> a.distanceSquared(point) < limits[2])) continue;
                spots.add(point);
                break;
            }
        }
        return spots.size() >= required ? spots : List.of();
    }

    private static Location ceiling(Location probe, int range, int height) {
        double top = probe.getY() + range;
        while (probe.getY() < top && air(probe)) probe.add(0, 1, 0);
        if (!Scene.loaded(probe) || !Scene.solid(probe.getBlock())) return null;
        Location feet = probe.getBlock().getLocation().add(.5, -height, .5);
        for (int i = 0; i < height; i++) if (!air(feet.clone().add(0, i, 0))) return null;
        return feet;
    }

    private static boolean remains(Chapter c) {
        Encounter e = c.e;
        List<Location> spots = sites(c, RELICS);
        if (spots.isEmpty()) return false;
        Location point = spots.getFirst();
        relic(e, point.clone().add(-.23, .17, 0), Material.LEATHER_HELMET);
        relic(e, point.clone().add(.23, .17, 0), Material.IRON_PICKAXE);
        e.sound(point, "minecraft:item.armor.equip_leather", .55f);
        int response = c.responseCode();
        boolean[] answered = {false};
        return e.run(Blood.cave_duration(RELICS), t -> {
            int cue = Blood.cave_relic_tick(t, e.player.getLocation().distanceSquared(point), answered[0], response);
            if (cue == 0) return true;
            answered[0] = true;
            switch (cue) {
                case 1 -> {
                    relic(e, point.clone().add(0, .42, 0), Material.SKELETON_SKULL);
                    e.sound(point, "minecraft:entity.skeleton.death", .55f);
                }
                case 2 -> {
                    Location behind = e.player.getLocation().subtract(Scene.flat(e.player.getLocation()));
                    e.sound(behind, "minecraft:entity.skeleton.step", .7f);
                    e.sound(behind, "minecraft:block.stone.break", .5f);
                }
                case 3 -> e.sound(point, "minecraft:block.stone.hit", .8f);
            }
            return true;
        });
    }

    private static void relic(Encounter e, Location at, Material material) {
        e.prop(at, ItemDisplay.class, item -> {
            item.setItemStack(new ItemStack(material));
            item.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.GROUND);
        });
    }

    private static boolean blackout(Chapter c, int action) {
        Encounter e = c.e;
        Location eye = e.player.getEyeLocation();
        boolean crawlers = action == AMBUSH;
        List<Location> spots = sites(c, action);
        if (spots.isEmpty() && crawlers) throw new Encounter.Unavailable("Look under a solid ceiling with clear space below it.");
        if (spots.isEmpty() || !c.base()) return false;
        // The torch encounter retains sole ownership of real block restoration.
        IntPredicate wave = e.advance;
        int reveal = Blood.cave_reveal(e.limit, e.ticks("dark-seconds"));
        List<Skeleton> actors = new ArrayList<>();
        spots.forEach(e::watch);
        return e.run(e.limit, t -> {
            if (!wave.test(t)) return false;
            if (t == reveal) {
                for (Location at : spots) {
                    if (!air(at) || !air(at.clone().add(0, 1, 0))) continue;
                    actors.add(e.spawn(at, Skeleton.class, s -> {
                        s.setGlowing(true);
                        if (crawlers) s.setCustomName("Dinnerbone");
                        else {
                            s.getEquipment().setHelmet(new ItemStack(Material.LEATHER_HELMET));
                            s.getEquipment().setItemInMainHand(new ItemStack(Material.IRON_PICKAXE));
                        }
                    }));
                    e.sound(at, crawlers ? "minecraft:entity.spider.ambient" : "minecraft:block.stone.break", .65f);
                }
            }
            for (Skeleton actor : actors) {
                if (crawlers) {
                    Location from = actor.getLocation();
                    Vector step = eye.toVector().subtract(from.toVector()).setY(0);
                    double scale = Blood.cave_creep(step.getX(), step.getZ());
                    if (scale > 0) {
                        Location to = from.clone().add(step.multiply(scale));
                        Location roof = to.clone().add(0, 2, 0);
                        if (air(to) && air(to.clone().add(0, 1, 0)) && Scene.loaded(roof)
                                && Scene.solid(roof.getBlock())) actor.teleport(to);
                    }
                }
                Scene.face(actor, e.player.getEyeLocation());
            }
            return true;
        });
    }

    private static boolean bleed(Chapter c, int source) {
        Encounter e = c.e;
        Location eye = e.player.getEyeLocation();
        int[] limits = new int[2];
        int duration = Blood.cave_veins(limits);
        List<Location> leaks = new ArrayList<>();
        Scene.nearby(eye, limits[0], b -> {
            if (leaks.size() >= limits[1] || (b.getType() != Material.DIAMOND_ORE
                    && b.getType() != Material.DEEPSLATE_DIAMOND_ORE)) return;
            Location center = Scene.center(b);
            Vector toward = eye.toVector().subtract(center.toVector());
            double scale = Blood.cave_ore_face(toward.getX(), toward.getY(), toward.getZ());
            if (scale <= 0) return;
            Location face = center.add(toward.multiply(scale));
            if (Scene.sight(eye, face)) leaks.add(face);
        });
        switch (Blood.cave_ore_source(leaks.size(), source)) {
            case 0 -> { return false; }
            case 2 -> leaks.add(c.context.clone());
            case 3 -> leaks.add(eye.clone().add(eye.getDirection()));
        }
        var red = Material.REDSTONE_BLOCK.createBlockData();
        List<BlockDisplay> beads = new ArrayList<>();
        double[] pose = new double[5];
        Blood.cave_drip_tick(0, pose);
        for (Location at : leaks) {
            e.watch(at);
            BlockDisplay bead = Displays.block(e, at, red);
            beads.add(bead);
            beadPose(bead, pose);
        }
        e.sound(leaks.getFirst(), "minecraft:block.honey_block.slide", .6f);
        return e.run(duration, t -> {
            int cue = Blood.cave_drip_tick(t, pose);
            if (cue < 0) return false;
            if ((cue & 1) != 0) for (BlockDisplay bead : beads) beadPose(bead, pose);
            if ((cue & 2) != 0) for (Location at : leaks) {
                e.world.spawnParticle(Particle.BLOCK, at, 6, .05, .05, .05, .02, red);
                if ((cue & 4) != 0) e.sound(at, "minecraft:block.pointed_dripstone.drip_water", .68f);
            }
            return true;
        });
    }

    private static void beadPose(BlockDisplay bead, double[] p) {
        Displays.pose(bead, 0, p[0], 0, p[1], p[2], p[1], 0, 0, p[3], (int)p[4]);
    }

    private static boolean circle(Chapter c) {
        Encounter e = c.e;
        List<Location> spots = sites(c, CIRCLE);
        if (spots.isEmpty()) throw new Encounter.Unavailable("Find open floor around you for at least three spectral miners.");
        List<Skeleton> miners = new ArrayList<>();
        for (Location at : spots) {
            Skeleton actor = e.spawn(at, Skeleton.class, s -> {
                s.setGlowing(true);
                s.getEquipment().setHelmet(new ItemStack(Material.LEATHER_HELMET));
                s.getEquipment().setItemInMainHand(new ItemStack(Material.DIAMOND));
                s.getEquipment().setItemInOffHand(new ItemStack(Material.IRON_PICKAXE));
                s.getEquipment().setItemInOffHandDropChance(0);
            });
            Scene.face(actor, e.player.getEyeLocation());
            miners.add(actor);
            e.world.spawnParticle(Particle.SOUL, at, 8, .28, .2, .28, .025);
        }
        e.sound(e.player.getLocation(), "minecraft:block.amethyst_block.chime", .55f);
        int response = c.responseCode();
        return e.run(Blood.cave_duration(CIRCLE), t -> {
            int cue = Blood.cave_circle_tick(t, response);
            for (Skeleton miner : miners) {
                Scene.face(miner, e.player.getEyeLocation());
                switch (cue) {
                    case 1 -> e.world.spawnParticle(Particle.SOUL, miner.getLocation(), 2, .15, .25, .15, .022);
                    case 2 -> {
                        miner.swingMainHand();
                        relic(e, miner.getLocation().add(0, .15, 0), Material.DIAMOND);
                    }
                    case 3 -> {
                        miner.swingOffHand();
                        e.sound(miner.getLocation(), "minecraft:block.deepslate.break", .55f);
                    }
                    case 4 -> miner.setGlowing(false);
                }
            }
            return true;
        });
    }
}
