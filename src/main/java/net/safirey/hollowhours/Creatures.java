package net.safirey.hollowhours;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.Directional;
import org.bukkit.entity.*;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

/** Creature observations and Spigot effects for blood/creatures.blood. */
final class Creatures {
    private Creatures() {}

    static boolean start(Encounter e, boolean forced) {
        return switch (e.kind) {
            case WITHER_SKELETON -> wither(e, forced);
            case SKULL_FOX -> Escape.spawn(e);
            case FORGOTTEN_MINER -> miner(e, forced);
            case STARING_HERD -> herd(e, null);
            case SCARECROW -> scarecrow(e);
            case PASSENGER -> passenger(e, forced);
            case LIGHTNING_WATCHER -> lightning(e, forced);
            case IMPOSTOR -> impostor(e);
            default -> false;
        };
    }

    private static boolean wither(Encounter e, boolean forced) {
        Location at = e.player.getLocation();
        if (!Blood.creature_wither(forced, at.getY(), at.getBlock().getLightLevel(),
                e.get("below-y"), e.get("maximum-light"))) return false;
        Location point = Scene.place(e, 3, true, l -> true);
        if (point == null) return false;
        WitherSkeleton mob = e.spawn(point, WitherSkeleton.class, s ->
                s.getEquipment().setItemInMainHand(new ItemStack(Material.STONE_SWORD)));
        Scene.face(mob, e.player.getEyeLocation());
        return e.run(e.ticks("duration"), t -> true);
    }

    private static boolean miner(Encounter e, boolean forced) {
        Location at = e.player.getLocation();
        Location point = Scene.place(e, 2, true,
                l -> Blood.creature_miner_site(forced, Scene.tunnel(l, at)));
        if (point == null) return false;
        Skeleton mob = e.spawn(point, Skeleton.class, s -> {
            s.setGravity(true);
            s.setAI(true);
            s.setSilent(false);
            s.setCollidable(e.plugin.settings.effects("scripted") && PlayerImpact.movementEnabled(e.plugin.settings));
            s.getEquipment().setHelmet(new ItemStack(Material.LEATHER_HELMET));
            s.getEquipment().setItemInMainHand(new ItemStack(Material.IRON_PICKAXE));
        });
        double radius = e.get("chase-radius");
        selectTarget(mob, radius);
        return e.run(e.ticks("duration"), t -> {
            if (Blood.creature_miner_scan(t)) selectTarget(mob, radius);
            return true;
        });
    }

    private static void selectTarget(Skeleton mob, double radius) {
        Player target = Scene.nearest(mob.getLocation(), radius, true);
        if (!Objects.equals(target, mob.getTarget())) mob.setTarget(target);
    }

    private static boolean available(Encounter e, Animals animal, boolean doubleScene, double radius) {
        boolean owned = animal instanceof Wolf wolf && wolf.isTamed() && e.player.equals(wolf.getOwner());
        return Blood.creature_animal(animal.isValid(), animal.hasAI(), animal.isInsideVehicle(),
                animal.getPersistentDataContainer().has(e.plugin.frozen, PersistentDataType.BYTE),
                e.plugin.actors.containsKey(animal.getUniqueId()),
                e.player.getLocation().distanceSquared(animal.getLocation()), radius,
                doubleScene, animal.getTarget() == null, owned);
    }

    private static void freeze(Encounter e, Animals animal) {
        Location was = animal.getLocation();
        e.watch(was);
        animal.getPersistentDataContainer().set(e.plugin.frozen, PersistentDataType.BYTE, (byte) 1);
        e.cleanup.add(() -> {
            if (animal.isValid() && animal.getPersistentDataContainer().has(e.plugin.frozen, PersistentDataType.BYTE)) {
                animal.setAI(true);
                animal.setRotation(was.getYaw(), was.getPitch());
                animal.getPersistentDataContainer().remove(e.plugin.frozen);
            }
        });
        animal.setAI(false);
    }

    static boolean herd(Encounter e, Location focus) {
        List<Animals> herd = new ArrayList<>();
        double radius = e.get("radius");
        for (Entity entity : e.player.getNearbyEntities(radius, radius, radius)) {
            if (entity instanceof Animals animal && available(e, animal, false, radius)) {
                freeze(e, animal);
                herd.add(animal);
            }
        }
        if (herd.isEmpty()) return false;
        return e.run(e.ticks("duration"), t -> {
            if (Blood.creature_turn(t, false, true) > 0) {
                Location target = focus == null ? e.player.getEyeLocation() : focus;
                for (Animals animal : herd) {
                    if (animal.isValid() && animal.getWorld() == e.world) Scene.face(animal, target);
                }
            }
            return true;
        });
    }

    private static boolean scarecrow(Encounter e) {
        double[] bounds = new double[4];
        if (!Blood.creature_crow_bounds(e.get("minimum-distance"), e.get("maximum-distance"),
                e.approach, bounds)) return false;
        Location point = Scene.spot(e.player.getLocation(), e.player.getEyeLocation(),
                bounds[0], bounds[1], 2, true, l -> true);
        if (point == null) return false;
        Scarecrow crow = figure(e, point);
        double[] state = {1, 0, 0, 0, 0};
        double stride = e.get("step-blocks");
        return e.run(e.ticks("duration"), t -> {
            Location old = crow.origin;
            Location player = e.player.getLocation();
            boolean seen = Scene.looking(e.player, old.clone().add(0, bounds[2], 0), bounds[3]);
            int action = Blood.creature_crow_step(state, seen, player.getX() - old.getX(),
                    player.getY() - old.getY(), player.getZ() - old.getZ(), stride);
            if (action <= 0) return action == 0;
            Location nearer = old.clone().add(state[1], state[2], state[3]);
            if (!Scene.loaded(nearer)) return false;
            Location ground = Scene.ground(nearer, 2, 2);
            if (ground == null || !Blood.creature_crow_landing(old.distanceSquared(player),
                    ground.distanceSquared(player))) return false;
            ground.setDirection(player.toVector().subtract(ground.toVector()));
            return crow.jump(ground, (int) state[4]);
        });
    }

    /** The stalking field figure and the bedside finale share the same rig. */
    static Scarecrow figure(Encounter e, Location feet) {
        return new Scarecrow(e, feet);
    }

    static final class Scarecrow {
        private static final Material[] PALETTE = {
                Material.STRIPPED_DARK_OAK_LOG, Material.BROWN_WOOL, Material.HAY_BLOCK,
                Material.RED_WOOL, Material.CARVED_PUMPKIN, Material.BLACK_WOOL
        };
        private static final int ROW = 11;
        private final double[] pose = new double[16 * ROW];
        private final BlockDisplay[] parts;
        private Location origin;
        private int jumps;
        private float yaw;
        private boolean cramped;

        private Scarecrow(Encounter e, Location feet) {
            origin = feet.clone();
            yaw = feet.getYaw();
            cramped = obstructed(feet);
            int size = Blood.creature_crow_pose(yaw, jumps, cramped, pose);
            if (size <= 0 || size > pose.length / ROW) throw new IllegalStateException("Invalid scarecrow pose");
            parts = new BlockDisplay[size];
            for (int i = 0; i < size; i++) {
                BlockData data = PALETTE[(int) pose[i * ROW]].createBlockData();
                if (data instanceof Directional facing) facing.setFacing(BlockFace.SOUTH);
                parts[i] = Displays.block(e, origin, data);
            }
            apply();
        }

        // Sample the clearance only when placing or moving the post.
        private static boolean obstructed(Location feet) {
            for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) {
                if (x == 0 && z == 0) continue;
                Location arm = feet.clone().add(x, 1, z);
                if (!Scene.loaded(arm) || !Scene.open(arm.getBlock())) return true;
            }
            return false;
        }

        private void apply() {
            for (int i = 0; i < parts.length; i++) {
                Displays.part(parts[i], pose, i * ROW + 1, 0);
            }
        }

        private boolean jump(Location next, int poseIndex) {
            for (BlockDisplay part : parts) if (!Displays.move(part, next, 0)) return false;
            origin = next.clone();
            jumps = poseIndex;
            cramped = obstructed(next);
            yaw = Float.NaN;
            return turn(next.getYaw());
        }

        boolean turn(float targetYaw) {
            if (yaw == targetYaw) return true;
            if (Blood.creature_crow_pose(targetYaw, jumps, cramped, pose) != parts.length) return false;
            yaw = targetYaw;
            apply();
            return true;
        }
    }

    private static boolean passenger(Encounter e, boolean forced) {
        Entity vehicle = e.player.getVehicle();
        List<Entity> riders = vehicle == null ? List.of() : vehicle.getPassengers();
        int action = Blood.creature_board(forced, Scene.night(e.world),
                vehicle instanceof Boat && !(vehicle instanceof ChestBoat), riders.size(), riders.contains(e.player));
        if (action < 0) {
            throw new Encounter.Unavailable("The Passenger needs a player alone in a boat with a free seat.");
        }
        if (action == 0 || vehicle == null) return false;
        Location loc = vehicle.getLocation();
        Drowned drowned = e.spawn(loc, Drowned.class, Drowned::setAdult);
        if (!vehicle.addPassenger(drowned)) return false;
        e.sound(loc, "minecraft:entity.player.splash", .7f);
        return e.run(e.ticks("duration"), t -> Blood.creature_passenger(t,
                e.player.getVehicle() == vehicle, drowned.getVehicle() == vehicle,
                Scene.looking(e.player, drowned.getEyeLocation(), .50)));
    }

    private static boolean lightning(Encounter e, boolean forced) {
        int duration = e.ticks("duration");
        List<Location> spots = new ArrayList<>();
        for (int i = 0; i < e.get("count"); i++) {
            Location point = Scene.place(e, 1, i == 0, l -> {
                double nearest = Double.MAX_VALUE;
                for (Location taken : spots) nearest = Math.min(nearest, taken.distanceSquared(l));
                int pad = Blood.creature_watcher(nearest);
                if (pad == 0) return false;
                for (int x = -pad; x <= pad; x++) for (int z = -pad; z <= pad; z++) {
                    Location test = l.clone().add(x, 0, z);
                    if (!Scene.loaded(test) || !Scene.open(test.getBlock())) return false;
                }
                return true;
            });
            if (point == null) break;
            spots.add(point);
        }
        int flash = Blood.creature_flash(spots.size(), forced);
        if (flash < 0) return false;
        for (Location point : spots) {
            Spider spider = e.spawn(point, Spider.class, s ->
                    s.addPotionEffect(new PotionEffect(PotionEffectType.INVISIBILITY, duration + 40, 0, false, false, false)));
            Scene.face(spider, e.player.getEyeLocation());
        }
        if (flash > 0) e.world.strikeLightningEffect(spots.getFirst());
        return e.run(duration, t -> true);
    }

    private static boolean impostor(Encounter e) {
        double radius = e.get("radius");
        for (Entity entity : e.player.getNearbyEntities(radius, radius, radius)) {
            if (!(entity instanceof Wolf wolf) || !available(e, wolf, true, radius)) continue;
            Location spot = Scene.spot(wolf.getLocation(), e.player.getEyeLocation(), 2, 4, 1, false,
                    l -> Blood.creature_double_site(Scene.sight(wolf.getEyeLocation(), l.clone().add(0, .7, 0)),
                            l.distanceSquared(e.player.getLocation())));
            if (spot == null) continue;
            Wolf copy = e.spawn(spot, Wolf.class, w -> {
                w.setVariant(wolf.getVariant());
                w.setTamed(true);
                w.setCollarColor(wolf.getCollarColor());
                if (!wolf.isAdult()) w.setBaby();
                w.setSitting(wolf.isSitting());
            });
            freeze(e, wolf);
            return e.run(e.ticks("duration"), t -> {
                int turn = Blood.creature_turn(t, true, wolf.isValid() && wolf.getWorld() == e.world);
                if (turn < 0) return false;
                Scene.face(wolf, copy.getEyeLocation());
                Scene.face(copy, wolf.getEyeLocation());
                return true;
            });
        }
        throw new Encounter.Unavailable("The Impostor needs the player's own wolf and space beside it.");
    }
}
