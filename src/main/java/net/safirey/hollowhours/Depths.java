package net.safirey.hollowhours;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.block.Biome;
import org.bukkit.block.Block;
import org.bukkit.block.data.Rail;
import org.bukkit.entity.*;
import org.bukkit.entity.minecart.RideableMinecart;
import org.bukkit.util.Vector;

/** Spigot bindings for the shaft, railway and ceiling programs in underground.blood. */
final class Depths {
    private Depths() {}

    static boolean start(Encounter e, boolean force) {
        return switch (e.kind) {
            case BOTTOMLESS_PIT -> shaft(e, force, 0, 0);
            case MINECART -> minecart(e, force, Ride.STANDARD);
            case CEILING_CRAWLER -> crawler(e, force);
            default -> false;
        };
    }

    private static boolean air(Location p) {
        return Scene.loaded(p) && Scene.open(p.getBlock());
    }

    /** The Descent finale and the phantom share the clearance trace. */
    static boolean shaft(Encounter e, boolean force, int action, int response) {
        boolean falling = action == UndergroundStories.FALL;
        Location eye = e.player.getEyeLocation();
        double[] plan = new double[5];
        int duration = Blood.cave_shaft(action, force, eye.getPitch(), response, plan);
        if (duration == 0) return false;
        int depth = (int)plan[0], pause = (int)plan[4];
        Vector forward = Scene.flat(eye);
        probes: for (int d = 1; d <= plan[3]; d++) {
            Location top = eye.clone().add(forward.clone().multiply(d)).add(0, plan[1], 0);
            Location bottom = top.clone().subtract(0, depth, 0);
            if (!Scene.sight(eye, top) || (plan[2] >= 0 && !Scene.looking(e.player, bottom, plan[2]))) continue;
            for (int y = -depth; y <= 2; y++) if (!air(top.clone().add(0, y, 0))) continue probes;
            e.watch(top);
            Location start = falling ? top : bottom;
            LivingEntity actor = falling ? e.spawn(start, Mannequin.class, body -> {
                body.setPlayerProfile(e.player.getPlayerProfile());
                body.setHideDescription(true);
                body.getEquipment().setArmorContents(e.player.getInventory().getArmorContents());
            }) : e.spawn(start, Phantom.class, phantom -> phantom.setSize(0));
            if (falling) e.sound(start, "minecraft:entity.player.small_fall", .7f);
            else e.sound(start, "minecraft:entity.ghast.scream", .65f);
            double[] frame = new double[1];
            return e.run(duration, t -> {
                int cue = Blood.cave_shaft_tick(t, depth, pause, response, frame);
                Location at = start.clone().add(0, frame[0], 0);
                if (cue < 0 || !air(at) || !actor.teleport(at)) return false;
                Scene.face(actor, e.player.getEyeLocation());
                switch (cue) {
                    case 1 -> e.sound(at, "minecraft:entity.ghast.scream", 1.3f);
                    case 2 -> e.sound(at, "minecraft:entity.phantom.swoop", .85f);
                    case 3 -> actor.swingMainHand();
                    case 4 -> e.sound(at, "minecraft:entity.player.big_fall", .65f);
                }
                if (!falling) e.world.spawnParticle(Particle.SMOKE, at, 3, .16, .12, .16, .01);
                return true;
            });
        }
        throw new Encounter.Unavailable("Look over an unobstructed shaft at least six blocks deep.");
    }

    private static boolean straight(Location at, Rail.Shape shape) {
        if (!Scene.loaded(at) || !air(at.clone().add(0, 1, 0))) return false;
        Block block = at.getBlock();
        return block.getType() == Material.RAIL && block.getBlockData() instanceof Rail r && r.getShape() == shape;
    }

    // Ordinals match CAVE_RIDER, the empty train and CAVE_COPY.
    enum Ride { STANDARD, EMPTY, COPY }

    static boolean minecart(Encounter e, boolean force, Ride ride) {
        Location eye = e.player.getEyeLocation();
        List<Location> stops = new ArrayList<>();
        double[] limits = new double[2];
        int maxSteps = Blood.cave_track(limits);
        Scene.nearby(e.player.getLocation(), limits[0], b -> {
            if (b.getType() == Material.RAIL) stops.add(b.getLocation().add(.5, .1, .5));
        });
        stops.sort(Comparator.comparingDouble(eye::distanceSquared));
        int[] plan = new int[2];
        for (Location stop : stops) {
            Rail.Shape shape = ((Rail)stop.getBlock().getBlockData()).getShape();
            if (shape != Rail.Shape.NORTH_SOUTH && shape != Rail.Shape.EAST_WEST) continue;
            if (stop.distanceSquared(e.player.getLocation()) < limits[1] || !straight(stop, shape)
                    || !Scene.sight(eye, stop.clone().add(0, .5, 0))) continue;
            for (int sign : new int[]{1, -1}) {
                Vector step = shape == Rail.Shape.NORTH_SOUTH ? new Vector(0, 0, sign) : new Vector(sign, 0, 0);
                Location start = stop.clone();
                int length = 0;
                while (length < maxSteps && straight(start.clone().add(step), shape)) {
                    start.add(step);
                    length++;
                }
                int duration = Blood.cave_cart(length, force, start.getBlock().getLightLevel(), ride.ordinal(), plan);
                if (duration == 0 || !Scene.sight(eye, start.clone().add(0, .45, 0))) continue;
                return ride(e, start, stop, shape, ride, duration, plan[0], plan[1] != 0);
            }
        }
        throw new Encounter.Unavailable("The Minecart needs five or more straight, flat regular rails near you.");
    }

    private static final int MOVE = 1, CHAIN = 2, BRAKE = 4, MOUNT_COPY = 8, WATCH = 16,
            BOARD = 32, RATTLE = 64, CHECK_TRACK = 128;

    private static boolean ride(Encounter e, Location start, Location stop, Rail.Shape shape,
                                Ride ride, int duration, int arrival, boolean copyGear) {
        e.watch(start);
        e.watch(stop);
        RideableMinecart cart = e.prop(start, RideableMinecart.class, c -> c.setMaxSpeed(0));
        Skeleton copy = copyGear ? e.spawn(start.clone().add(0, .35, 0), Skeleton.class, s -> {
            var kit = e.player.getInventory();
            var gear = s.getEquipment();
            gear.setArmorContents(kit.getArmorContents());
            gear.setItemInMainHand(kit.getItemInMainHand().clone());
            gear.setItemInOffHand(kit.getItemInOffHand().clone());
            gear.setChestplateDropChance(0);
            gear.setLeggingsDropChance(0);
            gear.setBootsDropChance(0);
            gear.setItemInOffHandDropChance(0);
        }) : null;
        Vector path = stop.toVector().subtract(start.toVector());
        double[] position = new double[1];
        e.sound(start, "minecraft:entity.minecart.riding", .85f);
        return e.run(duration, t -> {
            if (!cart.isValid()) return false;
            int action = Blood.cave_cart_tick(t, arrival, ride.ordinal(), !cart.getPassengers().isEmpty(),
                    e.player.getLocation().distanceSquared(stop), position);
            if (action < 0 || ((action & CHECK_TRACK) != 0 && !straight(stop, shape))) return false;
            if ((action & MOVE) != 0) {
                Location next = start.clone().add(path.clone().multiply(position[0]));
                if (!straight(next, shape) || !cart.teleport(next)) return false;
                if (copy != null) {
                    if (!copy.teleport(next.clone().add(0, .35, 0))) return false;
                    Scene.face(copy, e.player.getEyeLocation());
                    if ((action & MOUNT_COPY) != 0 && !cart.addPassenger(copy)) return false;
                }
                if ((action & CHAIN) != 0) e.sound(next, "minecraft:block.chain.step", .7f);
                if ((action & BRAKE) != 0) e.sound(stop, "minecraft:block.iron_trapdoor.close", .6f);
            }
            if ((action & WATCH) != 0) Scene.face(copy, e.player.getEyeLocation());
            if ((action & BOARD) != 0) {
                Skeleton passenger = e.spawn(stop, Skeleton.class, s -> {});
                if (!cart.addPassenger(passenger)) return false;
                Scene.face(passenger, e.player.getEyeLocation());
            }
            if ((action & RATTLE) != 0) e.sound(stop, "minecraft:entity.skeleton.ambient", .6f);
            return true;
        });
    }

    private static boolean crawler(Encounter e, boolean force) {
        Location eye = e.player.getEyeLocation();
        double[] limits = new double[6], angles = new double[6];
        int duration = Blood.cave_ceiling(force, eye.getBlock().getLightFromSky(), limits, angles);
        if (duration == 0) return false;
        Location roof = eye.getBlock().getLocation().add(.5, 1, .5);
        while (roof.getY() - eye.getY() < limits[0] && air(roof)) roof.add(0, 1, 0);
        if (!Scene.loaded(roof) || !Scene.solid(roof.getBlock())
                || roof.getY() - eye.getY() < limits[1]) return false;
        Location end = roof.clone().subtract(0, limits[2], 0);
        for (double angle : angles) {
            Vector away = Scene.flat(eye).rotateAroundY(angle);
            int steps = 0;
            for (int i = 1; i <= limits[4]; i++) {
                Location p = roof.clone().add(away.clone().multiply(i * limits[3]));
                if (!Scene.loaded(p) || !Scene.solid(p.getBlock())
                        || !air(p.subtract(0, 1, 0)) || !air(p.subtract(0, 1, 0))) break;
                steps = i;
            }
            if (steps < limits[5]) continue;
            Location start = end.clone().add(away.multiply(limits[3] * steps));
            if (Scene.sight(eye, start)) return crawl(e, start, end, eye, duration);
        }
        throw new Encounter.Unavailable("The Crawler needs a flat ceiling extending three blocks from overhead.");
    }

    private static boolean crawl(Encounter e, Location start, Location end, Location eye, int duration) {
        Skeleton bones = e.spawn(start, Skeleton.class, s -> {
            s.setCustomName("Dinnerbone");
            s.setCustomNameVisible(false);
        });
        Vector path = end.toVector().subtract(start.toVector());
        Vector fall = eye.toVector().subtract(end.toVector());
        boolean ice = Biome.ICE_CAVES.equals(start.getBlock().getBiome());
        e.watch(end);
        double[] frame = new double[4];
        Blood.cave_crawl_tick(0, ice, frame);
        Limbs limbs = new Limbs(e, start, path, frame[3] != 0);
        e.sound(start, "minecraft:entity.spider.ambient", .55f);
        return e.run(duration, t -> {
            int cue = Blood.cave_crawl_tick(t, ice, frame);
            Location at = start.clone().add(path.clone().multiply(frame[0])).add(0, frame[1], 0)
                    .add(fall.clone().multiply(frame[2]));
            if (cue < 0 || !air(at) || !bones.teleport(at)) return false;
            Scene.face(bones, e.player.getEyeLocation());
            limbs.pose(t);
            switch (cue) {
                case 1 -> e.sound(at, "minecraft:entity.spider.step", .7f);
                case 2 -> e.sound(at, "minecraft:entity.phantom.swoop", 1.3f);
                case 4 -> e.world.spawnParticle(Particle.CLOUD, at, 10, .14, .12, .14, .03);
                case 8 -> e.world.spawnParticle(Particle.FREEZING, at, 10, .14, .12, .14, .03);
            }
            return true;
        });
    }

    /** A single stationary world pivot keeps all twelve interpolators in phase. */
    private static final class Limbs {
        private final Encounter owner;
        private final Vector path;
        private final List<BlockDisplay> parts = new ArrayList<>(12);
        private final double[] pose = new double[12 * 10];

        Limbs(Encounter owner, Location at, Vector path, boolean cold) {
            this.owner = owner;
            this.path = path;
            for (int i = 0; i < 6; i++) {
                parts.add(Displays.block(owner, at, Material.BONE_BLOCK));
                parts.add(Displays.block(owner, at, cold ? Material.BLUE_ICE : Material.POLISHED_BASALT));
            }
            pose(0);
        }

        void pose(int tick) {
            if (parts.isEmpty()) return;
            int ticks = Blood.cave_legs(tick, path.getX(), path.getZ(), pose);
            if (ticks < 0) {
                parts.forEach(owner::retireProp);
                parts.clear();
                return;
            }
            if (tick != 0 && ticks == 0) return;
            int i = 0;
            for (BlockDisplay part : parts) {
                Displays.part(part, pose, i, ticks);
                i += 10;
            }
        }
    }
}
