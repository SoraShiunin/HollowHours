package net.safirey.hollowhours;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import org.bukkit.*;
import org.bukkit.entity.*;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.Vector;

/** Spigot bindings for the Blood golem, Allay and Enderman plans. */
final class Omens {
    private Omens() {}

    static boolean start(Encounter e, boolean force) {
        return switch (e.kind) {
            case IRON_WITNESS -> witness(e);
            case SOULS_REMEMBER -> gather(e, true, force);
            case LAST_ENDERMAN -> gather(e, false, force);
            default -> false;
        };
    }

    // Test the whole golem footprint, including the middle of each edge.
    static boolean clearForGolem(Location at) {
        if (!Scene.floor(at, 3)) return false;
        World world = at.getWorld();
        int right = Location.locToBlock(at.getX() + .69);
        int back = Location.locToBlock(at.getZ() + .69);
        for (int x = Location.locToBlock(at.getX() - .69); x <= right; ++x) {
            for (int z = Location.locToBlock(at.getZ() - .69); z <= back; ++z) {
                if (!world.isChunkLoaded(x >> 4, z >> 4)) return false;
                for (int y = 0; y < 3; ++y)
                    if (!Scene.open(world.getBlockAt(x, at.getBlockY() + y, z))) return false;
            }
        }
        return true;
    }

    private static boolean witness(Encounter e) {
        Location origin = e.player.getLocation();
        double[] points = new double[64];
        Location start = Scene.spot(origin, e.player.getEyeLocation(), 5, 8, 3, true, at -> {
            Vector delta = origin.toVector().subtract(at.toVector());
            int probes = Blood.omen_path(false, at.getBlockY() == origin.getBlockY(),
                    delta.getX(), delta.getY(), delta.getZ(), points);
            for (int i = 0; i < probes; ++i)
                if (!clearForGolem(at.clone().add(points[2 * i], 0, points[2 * i + 1]))) return false;
            return probes > 0;
        });
        if (start == null) return false;
        IronGolem golem = e.spawn(start, IronGolem.class, g -> g.setPlayerCreated(true));
        double[] motion = new double[3];
        int limit = Blood.omen_witness(0, 0, 0, 0, motion);
        return e.run(limit, t -> {
            Location feet = golem.getLocation();
            Vector delta = e.player.getLocation().toVector().subtract(feet.toVector());
            int cue = Blood.omen_witness(t, delta.getX(), delta.getY(), delta.getZ(), motion);
            switch (cue) {
                case 0 -> { return false; }
                case 1, 2 -> {
                    Location next = feet.clone().add(motion[1], 0, motion[2]).setDirection(delta.setY(0));
                    if (!clearForGolem(next) || !golem.teleport(Scene.surface(next))) return false;
                    if (cue == 2) e.sound(next, "minecraft:entity.iron_golem.step", .8f);
                }
                case 3 -> Scene.face(golem, e.player.getEyeLocation());
                case 4 -> {
                    Scene.face(golem, e.player.getEyeLocation());
                    e.sound(feet, "minecraft:entity.iron_golem.death", .85f);
                    collapse(e, golem);
                }
            }
            return true;
        });
    }

    // Keep ownership through EntityDeathEvent so no golem loot reaches the ground.
    static void collapse(Encounter e, IronGolem golem) {
        e.watch(golem.getLocation());
        golem.setHealth(0);
        e.entities.remove(golem);
        e.cleanup.add(() -> {
            e.plugin.actors.remove(golem.getUniqueId());
            golem.remove();
        });
    }

    private static boolean gather(Encounter e, boolean souls, boolean force) {
        Location feet = e.player.getLocation(), eye = e.player.getEyeLocation();
        World.Environment dimension = e.world.getEnvironment();
        boolean sand = souls && feet.clone().subtract(0, .2, 0).getBlock().getType() == Material.SOUL_SAND;
        int walkAge = souls ? e.plugin.history(e.player).sinceWalk(e.plugin.now()) : 0;
        int[] bounds = new int[6];
        if (!Blood.omen_cast(souls, force, dimension == World.Environment.NETHER,
                dimension == World.Environment.THE_END, walkAge, sand, bounds)) return false;

        Vector forward = Scene.flat(feet);
        double[] points = new double[40];
        int samples = Blood.omen_candidates(souls, forward.getX(), forward.getZ(), points);
        List<Location> spots = new ArrayList<>(bounds[1]);
        for (int i = 0; i < samples && spots.size() < bounds[1]; ++i) {
            Location guess = feet.clone().add(points[2 * i], 0, points[2 * i + 1]);
            if (!Scene.loaded(guess)) continue;
            Location spot = Scene.ground(guess, bounds[2], bounds[3]);
            if (spot == null || spots.stream().anyMatch(other -> other.distanceSquared(spot) < bounds[4])) continue;
            if (souls) {
                boolean soulSand = spot.clone().subtract(0, 1, 0).getBlock().getType() == Material.SOUL_SAND;
                if (!Blood.omen_footing(true, force, soulSand)) continue;
            } else {
                if (!Scene.sight(eye, spot.clone().add(0, 1.5, 0))) continue;
                spot.setDirection(eye.toVector().subtract(spot.toVector()).setY(0));
            }
            spots.add(spot);
        }
        if (spots.size() < bounds[0]) return false;
        return souls ? spirits(e, feet, spots, bounds[5]) : apparitions(e, spots, bounds[5], false, false);
    }

    private static boolean spirits(Encounter e, Location origin, List<Location> spots, int duration) {
        List<Allay> spirits = new ArrayList<>(spots.size());
        double[] inward = new double[spots.size() * 2];
        double[] frame = new double[spots.size() * 3];
        for (int i = 0; i < spots.size(); ++i) {
            inward[2 * i] = origin.getX() - spots.get(i).getX();
            inward[2 * i + 1] = origin.getZ() - spots.get(i).getZ();
        }
        if (Blood.omen_spirits(0, inward, frame) < 0) return false;
        for (int i = 0; i < spots.size(); ++i) {
            Location base = spots.get(i);
            e.watch(base);
            spirits.add(e.spawn(offset(base, frame, i), Allay.class, a -> {}));
        }
        e.sound(origin, "minecraft:block.soul_sand.hit", .6f);
        return e.run(duration, t -> {
            int effects = Blood.omen_spirits(t, inward, frame);
            if (effects < 0) return false;
            if ((effects & 1) != 0) e.sound(origin, "minecraft:entity.allay.ambient_without_item", .5f);
            Location look = e.player.getEyeLocation();
            for (int i = 0; i < spirits.size(); ++i) {
                Location base = spots.get(i);
                Allay spirit = spirits.get(i);
                Location at = offset(base, frame, i);
                if (!Scene.loaded(at) || !spirit.teleport(at)) return false;
                Scene.face(spirit, look);
                if ((effects & 2) != 0) e.world.spawnParticle(Particle.SOUL, base, 2, .18, .16, .18, .025);
            }
            return true;
        });
    }

    private static Location offset(Location base, double[] frame, int i) {
        return base.clone().add(frame[3 * i], frame[3 * i + 1], frame[3 * i + 2]);
    }

    static boolean apparitions(Encounter e, List<Location> spots, int stare, boolean leaveTwin, boolean mirror) {
        return !spots.isEmpty() && new Crowd(e, spots, stare, leaveTwin, mirror).start();
    }

    // One instance per scene. Blood computes the head poses and all fragment
    // tracks in batches. Only the corresponding Spigot entities live here.
    private static final class Crowd {
        private static final int SHARDS_PER_ACTOR = 6;
        private static final int STRIDE = 8;

        private final Encounter e;
        private final List<Location> spots;
        private final int stare;
        private final boolean leaveTwin, mirror;
        private final List<Enderman> crowd = new ArrayList<>();
        private final List<ItemDisplay> heads = new ArrayList<>();
        private final List<BlockDisplay> shards = new ArrayList<>();
        private final double[] anchors, held, burst;
        private final double phase = ThreadLocalRandom.current().nextDouble();
        private Mannequin twin;

        Crowd(Encounter e, List<Location> spots, int stare, boolean leaveTwin, boolean mirror) {
            this.e = e;
            this.spots = spots;
            this.stare = stare;
            this.leaveTwin = leaveTwin;
            this.mirror = mirror;
            anchors = new double[spots.size() * 2];
            held = new double[spots.size() * 4];
            burst = new double[spots.size() * SHARDS_PER_ACTOR * STRIDE];
        }

        boolean start() {
            Location eye = e.player.getEyeLocation();
            for (int i = 0; i < spots.size(); i++) {
                anchors[2 * i] = spots.get(i).getX();
                anchors[2 * i + 1] = spots.get(i).getZ();
            }
            if (!Blood.omen_heads(eye.getX(), eye.getZ(), anchors, held)) return false;
            ItemStack head = e.head();
            for (int i = 0; i < spots.size(); i++) {
                Location spot = spots.get(i);
                Location hand = hand(i);
                if (!Scene.loaded(hand)) return false;
                e.watch(spot);
                // An invisible carried block holds the arms out. ItemDisplay
                // retains the player's skin, unlike Enderman carried block data.
                Enderman actor = e.spawn(spot, Enderman.class,
                        mob -> mob.setCarriedBlock(Material.BARRIER.createBlockData()));
                crowd.add(actor);
                Scene.face(actor, eye);
                heads.add(e.prop(hand, ItemDisplay.class, display -> {
                    display.setItemStack(head);
                    display.setTeleportDuration(2);
                    var transform = display.getTransformation();
                    transform.getScale().set(1.3f);
                    display.setTransformation(transform);
                }));
            }
            e.sound(e.player.getLocation(), "minecraft:entity.enderman.stare", .65f);
            return e.run(Blood.omen_apparition(0, stare, leaveTwin), this::tick);
        }

        private Location hand(int i) {
            int k = i * 4;
            Location position = spots.get(i).clone().add(held[k], held[k + 1], held[k + 2]);
            position.setYaw((float) held[k + 3]);
            position.setPitch(0);
            return position;
        }

        private boolean tick(int t) {
            int cue = Blood.omen_apparition(t, stare, leaveTwin);
            switch (cue) {
                case 1 -> {
                    Location eye = e.player.getEyeLocation();
                    if (!Blood.omen_heads(eye.getX(), eye.getZ(), anchors, held)) return false;
                    for (int i = 0; i < crowd.size(); i++) {
                        Scene.face(crowd.get(i), eye);
                        Location position = hand(i);
                        if (!Scene.loaded(position) || !heads.get(i).teleport(position)) return false;
                    }
                }
                case 2, 3 -> {
                    crowd.forEach(e::retire);
                    heads.forEach(e::retireProp);
                    e.sound(spots.getFirst(), "minecraft:entity.enderman.teleport", .6f);
                    if (!fragments(0)) return false;
                    if (cue == 3) {
                        Location survivor = spots.getFirst();
                        if (!Scene.floor(survivor, 2)) return false;
                        twin = e.spawn(survivor, Mannequin.class, m -> {
                            m.setPlayerProfile(e.player.getPlayerProfile());
                            m.setHideDescription(true);
                            m.setImmovable(true);
                        });
                        Scene.face(twin, e.player.getEyeLocation());
                    }
                    return true;
                }
                case 4 -> { if (!fragments(t - stare)) return false; }
                case 5 -> {
                    shards.forEach(e::retireProp);
                    shards.clear();
                }
            }
            if (twin != null) {
                Location view = e.player.getEyeLocation();
                if (mirror) twin.setRotation(view.getYaw() + 180, view.getPitch());
                else Scene.face(twin, view);
            }
            return true;
        }

        private boolean fragments(int age) {
            int duration = Blood.omen_shards(age, spots.size(), phase, burst);
            if (duration < 0) return false;
            if (age == 0) {
                for (Location spot : spots) {
                    if (!Scene.loaded(spot)) return false;
                    for (int i = 0; i < SHARDS_PER_ACTOR; i++) {
                        BlockDisplay shard = Displays.block(e, spot, Material.CRYING_OBSIDIAN);
                        shard.setBrightness(new Display.Brightness(10, 5));
                        shards.add(shard);
                    }
                }
            }
            for (int i = 0; i < shards.size(); i++) {
                int k = i * STRIDE;
                double size = burst[k + 7];
                Displays.transform(shards.get(i), burst, k, size, size, size, duration);
            }
            return true;
        }
    }
}
