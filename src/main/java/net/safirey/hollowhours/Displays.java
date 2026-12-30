package net.safirey.hollowhours;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Applies a Blood pose to a vanilla display. The origin is world-aligned. */
final class Displays {
    private Displays() {}

    static BlockDisplay block(Encounter e, Location origin, Material block) {
        return block(e, origin, block.createBlockData());
    }

    static BlockDisplay block(Encounter e, Location origin, BlockData block) {
        if (origin.getWorld() != e.world || !Scene.loaded(origin)) {
            throw new Encounter.Unavailable("Display location is no longer loaded.");
        }
        return e.prop(aligned(origin), BlockDisplay.class, display -> {
            display.setBlock(block);
            display.setShadowRadius(0);
            display.setShadowStrength(0);
            // Parts can move away from their origins. Zero disables client
            // AABB culling so a parent pivot behind a wall won't hide a limb.
            display.setDisplayWidth(0);
            display.setDisplayHeight(0);
        });
    }

    private static Location aligned(Location at) {
        return new Location(at.getWorld(), at.getX(), at.getY(), at.getZ());
    }

    static boolean move(BlockDisplay display, Location origin, int ticks) {
        if (!display.isValid() || display.getWorld()!=origin.getWorld() || !Scene.loaded(origin)) return false;
        display.setTeleportDuration(Math.clamp(ticks, 0, 59));
        return display.teleport(aligned(origin));
    }

    static void pose(BlockDisplay display, double x, double y, double z, double width, double height, double depth,
                     double yaw, double pitch, double roll, int ticks) {
        double[] pose = new double[7];
        if (!Blood.hour_pose(x, y, z, width, height, depth, yaw, pitch, roll, pose)) {
            throw new IllegalArgumentException("Invalid display dimensions");
        }
        transform(display, pose, 0, width, height, depth, ticks);
    }

    static void part(BlockDisplay display, double[] frame, int offset, int ticks) {
        transform(display, frame, offset + 3, frame[offset], frame[offset + 1], frame[offset + 2], ticks);
    }

    static void transform(BlockDisplay display, double[] pose, int offset,
                          double width, double height, double depth, int ticks) {
        Transformation transform = new Transformation(
                new Vector3f(f(pose[offset]), f(pose[offset+1]), f(pose[offset+2])),
                new Quaternionf(f(pose[offset+3]), f(pose[offset+4]), f(pose[offset+5]), f(pose[offset+6])),
                new Vector3f(f(width), f(height), f(depth)), new Quaternionf());
        display.setInterpolationDelay(0);
        display.setInterpolationDuration(Math.max(0, ticks));
        display.setTransformation(transform);
    }

    private static float f(double value) {
        if (!Float.isFinite((float)value)) throw new IllegalArgumentException("Invalid display transform");
        return (float)value;
    }
}
