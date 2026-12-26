package net.safirey.hollowhours;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import org.bukkit.*;
import org.bukkit.entity.*;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.Vector;

final class Omens {
    private Omens() {}

    static boolean start(Encounter e, boolean force) {
        return switch (e.kind) {
            case IRON_WITNESS -> witness(e);
            case SOULS_REMEMBER -> souls(e, force);
            case LAST_ENDERMAN -> swarm(e, force);
            default -> false;
        };
    }

    static boolean clearForGolem(Location at) {
        for (double x : new double[]{-.69, .69}) {
            for (double z : new double[]{-.69, .69}) {
                Location corner = at.clone().add(x, 0, z);
                if (!Scene.loaded(corner) || !Scene.loaded(corner.clone().add(0, 2, 0))) return false;
                for (int y = 0; y < 3; y++)
                    if (!corner.getBlock().getRelative(0, y, 0).isPassable()) return false;
            }
        }
        return Scene.floor(at, 3);
    }

    private static boolean witness(Encounter e) {
        Location origin = e.player.getLocation();
        Location start = Scene.spot(origin, e.player.getEyeLocation(), 5, 8, 3, true, at -> {
            if (at.getBlockY() != origin.getBlockY()) return false;
            Vector path = origin.toVector().subtract(at.toVector()).setY(0);
            double distance = path.length();
            path.normalize();
            for (double d = 0; d < distance - 1.8; d += .25)
                if (!clearForGolem(at.clone().add(path.clone().multiply(d)))) return false;
            return true;
        });
        if (start == null) return false;
        IronGolem golem = e.spawn(start, IronGolem.class, g -> g.setPlayerCreated(true));
        int[] pause = {0};
        return e.run(140, t -> {
            if (pause[0] > 30) return ++pause[0] <= 53;
            Location feet = golem.getLocation();
            Location target = e.player.getLocation();
            if (Math.abs(target.getY() - feet.getY()) > 2 || target.distanceSquared(feet) > 144)
                return false;
            Vector delta = target.toVector().subtract(feet.toVector()).setY(0);
            if (pause[0] == 0 && delta.lengthSquared() > 4) {
                if (t > 85) return false;
                Location next = feet.clone().add(delta.clone().normalize().multiply(.13)).setDirection(delta);
                if (!clearForGolem(next) || !golem.teleport(next)) return false;
                if (t % 8 == 1) e.sound(next, "minecraft:entity.iron_golem.step", .8f);
            } else {
                Scene.face(golem, e.player.getEyeLocation());
                if (++pause[0] == 31) {
                    e.sound(feet, "minecraft:entity.iron_golem.death", .85f);
                    collapse(e, golem);
                }
            }
            return true;
        });
    }

    // Keep the tag through the death event and give the client time to show the fall.
    static void collapse(Encounter e, IronGolem golem) {
        e.watch(golem.getLocation());
        golem.setHealth(0);
        e.entities.remove(golem);
        e.cleanup.add(() -> {
            e.plugin.actors.remove(golem.getUniqueId());
            golem.remove();
        });
    }

    private static boolean souls(Encounter e, boolean force) {
        Location feet = e.player.getLocation();
        if (!force && (e.plugin.now()-e.plugin.history(e.player).walking>20
                || e.world.getEnvironment() != World.Environment.NETHER
                || feet.clone().subtract(0, .2, 0).getBlock().getType() != Material.SOUL_SAND)) return false;
        List<Location> spots = new ArrayList<>();
        for (int i = 0; i < 12 && spots.size() < 5; i++) {
            Location guess = feet.clone().add(Scene.flat(feet).rotateAroundY(i * Math.PI * 5 / 6).multiply(2.6));
            if (!Scene.loaded(guess)) continue;
            Location spot = Scene.ground(guess, 2, 1);
            if (spot == null || (!force && spot.clone().subtract(0, 1, 0).getBlock().getType() != Material.SOUL_SAND))
                continue;
            if (spots.stream().noneMatch(other -> other.distanceSquared(spot) < 2)) spots.add(spot);
        }
        if (spots.size() < 3) return false;
        List<Allay> spirits = new ArrayList<>();
        for (Location spot : spots) {
            e.watch(spot);
            spirits.add(e.spawn(spot.clone().subtract(0, .6, 0), Allay.class, a -> {}));
        }
        e.sound(feet, "minecraft:block.soul_sand.hit", .6f);
        return e.run(84, t -> {
            if (t == 24) e.sound(feet, "minecraft:entity.allay.ambient_without_item", .5f);
            for (int i = 0; i < spirits.size(); i++) {
                Location base = spots.get(i);
                Allay spirit = spirits.get(i);
                double rise = Math.min(1, Math.min(t, 84 - t) / 26.0);
                double reach = Math.max(0, Math.sin(Math.PI * (t - 24) / 36));
                Vector inward = feet.toVector().subtract(base.toVector()).setY(0).normalize();
                Location at = base.clone().add(inward.multiply(reach * .65))
                        .add(0, -.6 + rise * (1.55 + .13 * Math.sin(.2 * t + i)), 0);
                if (!Scene.loaded(at) || !spirit.teleport(at)) return false;
                Scene.face(spirit, e.player.getEyeLocation());
                if (t % 4 == 0) e.world.spawnParticle(Particle.SOUL, base, 2, .18, .16, .18, .025);
            }
            return true;
        });
    }

    private static boolean swarm(Encounter e, boolean force) {
        if (!force && e.world.getEnvironment() != World.Environment.THE_END) return false;
        Location origin = e.player.getLocation();
        Location eye = e.player.getEyeLocation();
        List<Location> spots = new ArrayList<>();
        // Stagger the ranks so the rear heads remain visible between the front ones.
        for (int row = 0; row < 4 && spots.size() < 10; row++) {
            for (int col = 0; col < 5; col++) {
                double angle = (col - 2) * .22 + (row % 2 == 0 ? -.055 : .055);
                Location guess = origin.clone().add(Scene.flat(origin).rotateAroundY(angle).multiply(5 + row * 2));
                if (!Scene.loaded(guess)) continue;
                Location at = Scene.ground(guess, 3, 2);
                if (at == null || !Scene.sight(eye, at.clone().add(0, 1.5, 0))
                        || spots.stream().anyMatch(other -> other.distanceSquared(at) < 1)) continue;
                spots.add(at.setDirection(eye.toVector().subtract(at.toVector()).setY(0)));
                if (spots.size() == 10) break;
            }
        }
        return spots.size() == 10 && apparitions(e, spots, 60, false, false);
    }

    static boolean apparitions(Encounter e, List<Location> spots, int stare, boolean leaveTwin, boolean mirror) {
        if (spots.isEmpty()) return false;
        Location origin = e.player.getLocation();
        Location eye = e.player.getEyeLocation();
        List<Enderman> crowd = new ArrayList<>();
        List<ItemDisplay> heads = new ArrayList<>();
        ItemStack head = e.head();
        for (Location spot : spots) {
            e.watch(spot);
            // Invisible carried block poses the arms. An item display retains
            // the owner's skin, which Enderman carried block data cannot store.
            Enderman actor = e.spawn(spot, Enderman.class,
                    mob -> mob.setCarriedBlock(Material.BARRIER.createBlockData()));
            crowd.add(actor);
            Scene.face(actor, eye);
            heads.add(e.prop(held(spot, eye), ItemDisplay.class, display -> {
                display.setItemStack(head);
                display.setTeleportDuration(2);
                var transform = display.getTransformation();
                transform.getScale().set(1.3f);
                display.setTransformation(transform);
            }));
        }
        e.sound(origin, "minecraft:entity.enderman.stare", .65f);
        List<BlockDisplay> shards = new ArrayList<>();
        Mannequin[] twin = new Mannequin[1];
        return e.run(stare + (leaveTwin ? 90 : 12), t -> {
            if (t < stare && t % 2 == 0) {
                Location look = e.player.getEyeLocation();
                for (int i = 0; i < crowd.size(); i++) {
                    Scene.face(crowd.get(i), look);
                    Location position = held(spots.get(i), look);
                    if (!Scene.loaded(position) || !heads.get(i).teleport(position)) return false;
                }
            }
            if (t == stare) {
                crowd.forEach(e::retire);
                heads.forEach(Entity::remove);
                e.sound(spots.getFirst(), "minecraft:entity.enderman.teleport", .6f);
                for (Location spot : spots) burst(e, spot, shards);
                if (leaveTwin) {
                    Location survivor = spots.getFirst();
                    if (!Scene.floor(survivor, 2)) return false;
                    twin[0] = e.spawn(survivor, Mannequin.class, m -> {
                        m.setPlayerProfile(e.player.getPlayerProfile());
                        m.setHideDescription(true);
                        m.setImmovable(true);
                    });
                    Scene.face(twin[0], e.player.getEyeLocation());
                }
            } else if (t == stare + 2) {
                ThreadLocalRandom rng = ThreadLocalRandom.current();
                for (BlockDisplay shard : shards) {
                    var transform = shard.getTransformation();
                    transform.getTranslation().set(rng.nextFloat(-.95f, .95f), rng.nextFloat(-.4f, .9f),
                            rng.nextFloat(-.95f, .95f));
                    transform.getScale().set(.01f);
                    transform.getLeftRotation().rotateXYZ(1, 2, 1);
                    shard.setInterpolationDelay(0);
                    shard.setTransformation(transform);
                }
            }
            if (t == stare + 12 && leaveTwin) shards.forEach(Entity::remove);
            if (t > stare && twin[0] != null) {
                if (mirror) {
                    Location view = e.player.getEyeLocation();
                    twin[0].setRotation(view.getYaw() + 180, view.getPitch());
                } else Scene.face(twin[0], e.player.getEyeLocation());
            }
            return true;
        });
    }

    private static Location held(Location feet, Location eye) {
        Location facing = feet.clone().setDirection(eye.toVector().subtract(feet.toVector()).setY(0));
        facing.setPitch(0);
        return facing.add(Scene.flat(facing).multiply(.53)).add(0, 1.57, 0);
    }

    private static void burst(Encounter e, Location spot, List<BlockDisplay> shards) {
        ThreadLocalRandom rng = ThreadLocalRandom.current();
        for (int i = 0; i < 6; i++) {
            Location at = spot.clone().add(0, rng.nextDouble(.5, 2.45), 0);
            shards.add(e.prop(at, BlockDisplay.class, shard -> {
                shard.setBlock(Material.CRYING_OBSIDIAN.createBlockData());
                var transform = shard.getTransformation();
                transform.getScale().set(rng.nextFloat(.12f, .29f));
                transform.getLeftRotation().rotateXYZ(rng.nextFloat() * 3, rng.nextFloat() * 3, 0);
                shard.setTransformation(transform);
                shard.setInterpolationDuration(10);
            }));
        }
    }
}
