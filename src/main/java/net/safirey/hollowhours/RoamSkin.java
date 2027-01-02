package net.safirey.hollowhours;

import java.util.Arrays;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

/** One reusable set of displays per living actor, including its detached props. */
final class RoamSkin implements AttackFlight.Emitter {
    private static final int CAGE = 0x3ff << 18;
    private static final int STRINGS = (1 << 10) | (1 << 11) | (1 << 15) | (1 << 23);
    private final Encounter encounter;
    private final Scare kind;
    private final Material[] palette;
    private final float volume;
    private final BlockDisplay[] parts = new BlockDisplay[28];
    private final double[] state = new double[32], cue = new double[12];
    private double[] rows = new double[28*11], previous = new double[28*11];
    private Location root, mark, light;
    private int count, pinned, detached;
    private boolean closed, stopped, lanternJump, concealed;
    private double heading;
    private float initialYaw;

    RoamSkin(Encounter e, Scare kind, Location start) {
        this.encounter = e;
        this.kind = kind;
        palette = kind == Scare.BIRCH_WALKER ? Wild.PALETTE : Apparitions.MATERIAL;
        volume = (float)e.plugin.settings.get(kind, "volume");
        root = start.clone();
        heading = -Math.toRadians(start.getYaw());
    }

    Location root() { return root.clone(); }
    double heading() { return heading; }
    Location lantern() { return light == null ? null : light.clone(); }

    @Override public Location socket(int style,double[] point) {
        if (closed || count==0 || point.length<4 || !Blood.combat_socket(style,false,previous,point)) return null;
        int row=(int)point[3];
        if (row<0 || row>=count || !parts[row].isValid()) return null;
        return parts[row].getLocation().add(point[0],point[1],point[2]);
    }

    private boolean loaded(Location at) {
        return at != null && at.getWorld() == encounter.world && Scene.loaded(at);
    }

    boolean intact() {
        if (closed || encounter.closed || !loaded(root) || (light != null && !loaded(light))) return false;
        for (int i=0; i<count; i++) {
            if (parts[i] == null || !parts[i].isValid() || parts[i].getWorld() != encounter.world) return false;
        }
        return true;
    }

    void clear() {
        closed = true;
        light = null;
        for (int i=0; i<parts.length; i++) retire(i);
    }

    private void retire(int i) {
        if (parts[i] == null) return;
        encounter.retireProp(parts[i]);
        parts[i] = null;
    }

    void reclaimLantern() {
        // The Bearer intentionally appears behind its witness. Reclaim the
        // stationary cage without drawing a flight path back to the body.
        light = null;
        pinned &= ~CAGE;
        lanternJump = true;
    }

    /** Change tracking for current and future viewers without keeping a player list. */
    boolean conceal(boolean hidden) {
        if (!intact()) return false;
        if (concealed == hidden) return true;
        // Include pinned pieces but leave their positions and materials untouched.
        for (int i=0; i<count; i++) parts[i].setVisibleByDefault(!hidden);
        concealed = hidden;
        return true;
    }

    private void rejoin() {
        pinned = 0;
        light = null;
        mark = null;
        stopped = false;
        lanternJump = false;
    }

    /** Replace even the final collapsed or split reveal frame in the same tick. */
    boolean enterCombat(Location feet,double facing) {
        if (!loaded(feet) || !intact()) return false;
        rejoin();
        return fight(feet, 0, 0, 0, 0, 0, facing, 0, 0);
    }

    boolean fight(Location feet, int ability, int phase, double progress, double stride,
                  double motion, double yaw, double head, int interpolation) {
        if (closed || encounter.closed || !loaded(feet)) return false;
        if (pinned != 0 || mark != null) rejoin();
        int n = Blood.combat_pose(kind.ordinal(), ability, phase, progress, stride, motion, yaw, head, rows);
        if (!render(n, feet, feet, 0, concealed ? 0 : interpolation)) return false;
        heading = yaw;
        root = feet.clone();
        return true;
    }

    boolean pose(Location feet, int pose, int tick, double stride, double motion, double yaw,
                 double head, double pitch, double lift, int interpolation) {
        if (closed || encounter.closed || !loaded(feet)) return false;
        heading = yaw;
        int n = Blood.roam_pose(kind.ordinal(), pose, tick, stride, motion, yaw, head, pitch, lift, rows);
        boolean placing = kind == Scare.LANTERN_BEARER && pose == 5 && tick >= 35 && (pinned & CAGE) == 0;
        Location anchor = feet;
        if (placing) {
            // The authored handle ends .665 above the floor, the glass centre .263.
            double s = Math.sin(yaw), c = Math.cos(yaw);
            double dx = .625*c + .515*s, dz = .515*c - .625*s;
            Location floor = feet.clone().add(dx, 0, dz);
            if (Scene.clearFloor(floor, 1)) Scene.surface(floor);
            else floor = feet.clone();
            anchor = floor.clone().subtract(dx, 0, dz);
            light = floor.add(0, .263, 0);
        }
        if (!render(n, feet, anchor, placing ? CAGE : 0, interpolation)) return false;
        if (placing) {
            pinned |= CAGE;
            encounter.world.playSound(light, Sound.BLOCK_CHAIN_HIT, SoundCategory.AMBIENT, .72f*volume, .75f);
        }
        // Playing Dead opens with the control bar already on the ground.
        // Neither the head turn nor a first uneven step should drag it along.
        if (kind == Scare.THE_MARIONETTE && pose == 3) pinned |= STRINGS;
        mark = null;
        root = feet.clone();
        return true;
    }

    /** Reuse the roaming body for the full scare. 1 running, 0 finished, -1 invalid. */
    int reveal(Location feet, Player target, int tick) {
        if (closed || encounter.closed || !loaded(feet) || target.getWorld() != encounter.world) return -1;
        Location player = target.getLocation(), eye = target.getEyeLocation();
        if (tick == 0) {
            mark = feet.clone();
            root = feet.clone();
            initialYaw = eye.getYaw();
            stopped = false;
        }
        if (!loaded(mark) || !loaded(root)) return -1;
        Vector direction = root.toVector().setY(root.getY()+RoamTerrain.eyes(kind)).subtract(eye.toVector());
        double aim = direction.lengthSquared() < 1e-8 ? 1 : eye.getDirection().dot(direction.normalize());
        state[5] = root.getX()-mark.getX();
        state[6] = root.getZ()-mark.getZ();
        int n = Blood.roam_reveal(kind.ordinal(), tick,
                player.getX()-mark.getX(), player.getY()-mark.getY(), player.getZ()-mark.getZ(),
                heading, Math.toRadians(initialYaw-eye.getYaw()), Math.toRadians(eye.getPitch()),
                aim, target.isSneaking(), state, cue, rows);
        if (n <= 0) return n;

        // A newly placed wall or a ledge can halt the feet without interrupting
        // a toll, a lifted veil or the rest of the animation.
        double dx = cue[0]-state[5], dz = cue[1]-state[6];
        if (!stopped && dx*dx+dz*dz > 1e-12) {
            Location goal = mark.clone().add(cue[0], 0, cue[1]);
            goal.setY(root.getY());
            Location next = RoamTerrain.adjust(goal, kind, 1);
            if (next != null && RoamTerrain.route(root, next, kind)) root = next;
            else stopped = true;
        }
        if (cue[10] >= 0) {
            if (!render(n, root, mark, (int)cue[11], (int)cue[10])) return -1;
            heading = state[9];
        }
        if (cue[2] != 0) encounter.world.playSound(root, Apparitions.SOUND[(int)cue[2]],
                SoundCategory.AMBIENT, volume*(float)cue[4], (float)cue[3]);
        if (cue[5] != 0) {
            Location at = (state[7] != 0 ? mark : root).clone().add(cue[6], cue[7], cue[8]);
            if (loaded(at)) encounter.world.spawnParticle(Apparitions.PARTICLE[(int)cue[5]],
                    at, (int)cue[9], .12, .13, .12, .02);
        }
        return 1;
    }

    // World movement and pose arrive in separate client updates. Keep Blood's
    // transforms local throughout the walk. No pose ever needs to cancel a
    // large world-space jump, even when crossing a chunk boundary.
    private boolean render(int n, Location feet, Location fixed, int anchored, int ticks) {
        if (n <= 0 || n > parts.length || (count != 0 && n != count)
                || !loaded(feet) || (anchored!=0 && !loaded(fixed))) return false;
        int returning = detached & ~(pinned | anchored);
        boolean complete = false;
        try {
            for (int i=0; i<n; i++) {
                int bit = 1 << i, k = i*11;
                if ((pinned & bit) != 0) {
                    // Remember the pose actually on screen for socket sampling
                    // and material comparisons after the prop rejoins.
                    System.arraycopy(previous,k,rows,k,11);
                    continue;
                }
                Location origin = (anchored & bit) == 0 ? feet : fixed;
                int slot = (int)rows[k];
                if (slot < 0 || slot >= palette.length) return false;
                BlockDisplay part = parts[i];
                boolean fresh = part == null;
                boolean snap = concealed || lanternJump || (returning & bit)!=0;
                boolean reshow = false;
                if (fresh) {
                    part = parts[i] = Displays.block(encounter, origin, palette[slot]);
                    if (concealed) part.setVisibleByDefault(false);
                    part.setTeleportDuration(snap ? 0 : ticks);
                } else {
                    if (!part.isValid() || part.getWorld()!=encounter.world) return false;
                    if (part.getLocation().distanceSquared(origin)>1e-12) {
                        // A visible display could still use the previous move's
                        // duration when the client receives an intentional jump.
                        reshow = snap && !concealed;
                        if (reshow) part.setVisibleByDefault(false);
                        if (!Displays.move(part,origin,snap ? 0 : ticks) || part.getWorld()!=encounter.world
                                || part.getLocation().distanceSquared(origin)>1e-8) return false;
                    }
                    // Even a perfectly rigid limb follows the world movement.
                    if (!snap && Arrays.equals(rows,k,k+11,previous,k,k+11)) continue;
                }
                if (fresh || rows[k] != previous[k]) {
                    if (!fresh) part.setBlock(palette[slot].createBlockData());
                    boolean lit = kind == Scare.BIRCH_WALKER ? palette[slot] == Material.OCHRE_FROGLIGHT
                            : (slot >= 26 && slot <= 30) || slot == 46;
                    part.setBrightness(lit ? Apparitions.LIT : null);
                }
                Displays.part(part, rows, k+1, fresh || snap ? 0 : ticks);
                if (reshow) part.setVisibleByDefault(true);
            }
            detached = pinned | anchored;
            lanternJump = false;
            double[] swap = previous;
            previous = rows;
            rows = swap;
            count = n;
            complete = true;
            return true;
        } finally {
            if (!complete) clear();
        }
    }
}
