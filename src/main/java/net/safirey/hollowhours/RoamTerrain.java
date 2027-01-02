package net.safirey.hollowhours;

import java.util.EnumMap;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Function;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Tag;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Player;

/** Loaded-world probes for the habitat and placement decisions in roam_sites.blood. */
final class RoamTerrain {
    private RoamTerrain() {}
    private record Body(int height, double eyes, double radius, int survey) {}
    private static final EnumMap<Scare,Body> BODIES=new EnumMap<>(Scare.class);
    private static final int TREE=4, STRUCTURE=8, WATER=64;

    private static Body body(Scare kind) {
        return BODIES.computeIfAbsent(kind,k->{
            double[] data=new double[4];
            if (!Blood.roam_body_bounds(k.ordinal(),data)) throw new IllegalArgumentException(k.id);
            return new Body((int)data[0],data[1],data[2],(int)data[3]);
        });
    }

    static double eyes(Scare kind) { return body(kind).eyes; }

    static RoamScene spawn(Player player, Scare kind, boolean forced, double minimum, double maximum,
                           Function<Location,RoamScene> place) {
        Location here=player.getLocation();
        if (!Scene.loaded(here)) return null;
        World world=player.getWorld();
        double[] offsets=new double[48];
        int n=Blood.roam_sites(kind.ordinal(),forced,world.getEnvironment()==World.Environment.NORMAL,
                here.getYaw(),minimum,maximum,ThreadLocalRandom.current().nextInt(1,Integer.MAX_VALUE),offsets);
        if (n<=0) return null;
        Body shape=body(kind);
        Location eye=player.getEyeLocation();
        int flags=Scene.night(world) ? 1 : 0;
        int attempts=forced?8:3;
        for (int i=0;i<n;i++) {
            Location probe=here.clone().add(offsets[2*i],0,offsets[2*i+1]);
            Location at=ground(probe,kind,forced ? 2 : 5);
            if (at==null) continue;
            // Snapping to a block centre can move a narrow band out of range.
            double distance=at.distanceSquared(here);
            if (distance<minimum*minimum || distance>maximum*maximum) {
                at=adjust(probe,kind,forced ? 2 : 5);
                if (at==null) continue;
                distance=at.distanceSquared(here);
                if (distance+1e-6<minimum*minimum || distance>maximum*maximum+1e-6) continue;
            }
            if (forced) {
                if (!Scene.sight(eye,at.clone().add(0,shape.eyes,0))) continue;
            } else if (!habitat(at,kind,flags,shape.survey) || !hidden(at,kind,minimum)) continue;
            at.setDirection(here.toVector().subtract(at.toVector()).setY(0));
            RoamScene group=place.apply(at);
            if(group!=null) return group;
            if(--attempts==0) break;
        }
        return null;
    }

    // Reject a pop-in for any nearby witness, including someone standing
    // behind the player whose periodic check proposed this site.
    static boolean hidden(Location at, Scare kind, double minDistance) {
        if (!Scene.loaded(at)) return false;
        Location head=at.clone().add(0,eyes(kind),0);
        Location trunk=at.clone().add(0,0.83,0);
        double radius=Math.max(64,minDistance);
        for (Player p:at.getWorld().getPlayers()) {
            if (p.isDead() || p.getGameMode()==GameMode.SPECTATOR) continue;
            double distance=p.getLocation().distanceSquared(at);
            if (distance<minDistance*minDistance) return false;
            if (distance<=radius*radius && (Scene.looking(p,head,.18) || Scene.looking(p,trunk,.18))) return false;
        }
        return true;
    }

    private static boolean habitat(Location at, Scare kind, int flags, int survey) {
        Block block=at.getBlock(), floor=block.getRelative(BlockFace.DOWN);
        Material surface=floor.getType();
        if (block.getType()==Material.SNOW || surface==Material.SNOW || surface==Material.SNOW_BLOCK) flags|=2;
        if (Scene.stone(floor)) flags|=16;
        if (Tag.DIRT.isTagged(surface)) flags|=32;
        int light=block.getLightLevel(), sky=block.getLightFromSky();
        double temp=block.getTemperature();
        // Test the possible outcomes first. Skip the surroundings scan if the
        // site is already suitable, or no combination of observations can help.
        if (Blood.roam_habitat(kind.ordinal(),flags,light,sky,temp)) return true;
        if (survey==0 || !Blood.roam_habitat(kind.ordinal(),flags|survey,light,sky,temp)) return false;
        return Blood.roam_habitat(kind.ordinal(),flags|survey(at,survey),light,sky,temp);
    }

    private static boolean building(Material m) {
        return switch (m) {
            case BELL, DIRT_PATH, STONE_BRICKS, MOSSY_STONE_BRICKS, LANTERN, SOUL_LANTERN,
                 CRAFTING_TABLE, BARREL, GRINDSTONE -> true;
            default -> Tag.PLANKS.isTagged(m) || Tag.DOORS.isTagged(m) || Tag.BEDS.isTagged(m)
                    || Tag.WALLS.isTagged(m) || Tag.FENCES.isTagged(m);
        };
    }

    // Probe only the materials this species can use, at most 49 columns.
    // These are alternative habitat clues, so the first match is sufficient.
    private static int survey(Location at, int requested) {
        World world=at.getWorld();
        for (int dx=-4;dx<=4;dx++) for (int dz=-4;dz<=4;dz++) {
            if (dx*dx+dz*dz>16) continue;
            int x=at.getBlockX()+dx,z=at.getBlockZ()+dz;
            if (!world.isChunkLoaded(x>>4,z>>4)) continue;
            for (int dy=1;dy>=-1;dy--) {
                Material m=world.getBlockAt(x,at.getBlockY()+dy,z).getType();
                if (m.isAir()) continue;
                if ((requested&TREE)!=0 && Tag.LOGS.isTagged(m)) return TREE;
                if ((requested&STRUCTURE)!=0 && building(m)) return STRUCTURE;
                if ((requested&WATER)!=0 && m==Material.WATER) return WATER;
            }
        }
        return 0;
    }

    private static boolean floor(Location cell,int height) {
        return Scene.clearFloor(cell,height)
                && !Tag.LEAVES.isTagged(cell.getBlock().getRelative(BlockFace.DOWN).getType());
    }

    private static Location surface(Location guess, Body shape, int tolerance) {
        Location feet=Scene.ground(guess,shape.height,tolerance,RoamTerrain::floor);
        return feet==null ? null : Scene.surface(feet);
    }

    static Location ground(Location guess, Scare kind, int tolerance) {
        return surface(guess,body(kind),tolerance);
    }

    static Location adjust(Location guess, Scare kind, int tolerance) {
        Body shape=body(kind);
        Location feet=surface(guess,shape,tolerance);
        if (feet==null) return null;
        feet.setX(guess.getX());
        feet.setZ(guess.getZ());
        return swept(feet,feet,shape) ? feet : null;
    }

    static boolean valid(Location feet, Scare kind) {
        // A step may *find* a new surface above or below the old one in
        // adjust(). A planted carrier must still be on its actual support.
        // Never keep a hovering actor when its floor or snow is removed.
        Body shape=body(kind);
        return floor(feet,shape.height)
                && Math.abs(feet.getY()-feet.getBlockY()-Scene.coverLift(feet))<1e-5
                && swept(feet,feet,shape);
    }

    // Check a conservative swept footprint. A one-block rise under the toes
    // is walkable only if the upper floor and the entire head space are safe.
    private static boolean swept(Location from, Location to, Body shape) {
        int left=Location.locToBlock(Math.min(from.getX(),to.getX())-shape.radius);
        int right=Location.locToBlock(Math.max(from.getX(),to.getX())+shape.radius);
        int back=Location.locToBlock(Math.min(from.getZ(),to.getZ())-shape.radius);
        int front=Location.locToBlock(Math.max(from.getZ(),to.getZ())+shape.radius);
        int low=Math.min(from.getBlockY(),to.getBlockY());
        int rise=Math.abs(from.getBlockY()-to.getBlockY());
        if (rise>1 || Math.abs(from.getY()-to.getY())>1.125) return false;
        if (left==right && back==front) return true;
        boolean diagonal=from.getBlockX()!=to.getBlockX() && from.getBlockZ()!=to.getBlockZ();
        Location cell=new Location(from.getWorld(),0,low,0);
        for (int x=left;x<=right;x++) for (int z=back;z<=front;z++) {
            boolean start=x==from.getBlockX() && z==from.getBlockZ();
            boolean finish=x==to.getBlockX() && z==to.getBlockZ();
            if ((start || finish) && rise==0) continue; // already checked by surface()
            cell.setX(x+.5);
            cell.setY(low);
            cell.setZ(z+.5);
            boolean corner=diagonal && !start && !finish;
            if (Scene.clearVolume(cell,shape.height+rise)) {
                if (corner && !floor(cell,shape.height)) return false;
                continue;
            }
            if (corner && rise==0) return false;
            if (!floor(cell.add(0,1,0),shape.height)) return false;
        }
        return true;
    }

    // The carrier already checked its planted feet this tick. Within that
    // cell the support is unchanged. Crossing into a new cell needs just one
    // floor search, then one sweep including the corners for both positions.
    static Location step(Location from, Location guess, Scare kind) {
        if (from.getWorld()!=guess.getWorld() || !Scene.loaded(guess)
                || !guess.getWorld().getWorldBorder().isInside(guess)
                || Math.abs(guess.getX()-from.getX())>.750001
                || Math.abs(guess.getZ()-from.getZ())>.750001) return null;
        Body shape=body(kind);
        Location next=guess.clone();
        next.setY(from.getY());
        if (next.getBlockX()!=from.getBlockX() || next.getBlockZ()!=from.getBlockZ()) {
            Location floor=surface(next,shape,1);
            if (floor==null) return null;
            next.setY(floor.getY());
        }
        return swept(from,next,shape) ? next : null;
    }

    // Larger probes are subdivided so each crossing requires its own floor.
    static boolean route(Location from, Location to, Scare kind) {
        if (from.getWorld()!=to.getWorld() || !Scene.loaded(to) || !valid(from,kind)) return false;
        double dx=to.getX()-from.getX(), dz=to.getZ()-from.getZ();
        if (dx*dx+dz*dz>48*48) return false;
        Location last=from;
        int steps=Math.max(1,(int)Math.ceil(Math.max(Math.abs(dx),Math.abs(dz))/.75));
        Location probe=from.clone();
        for (int i=1;i<=steps;i++) {
            probe.setX(i==steps ? to.getX() : from.getX()+dx*i/steps);
            probe.setZ(i==steps ? to.getZ() : from.getZ()+dz*i/steps);
            probe.setY(last.getY());
            last=step(last,probe,kind);
            if (last==null) return false;
        }
        return Math.abs(last.getY()-to.getY())<1e-5;
    }
}
