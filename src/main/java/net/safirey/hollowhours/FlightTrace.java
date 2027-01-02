package net.safirey.hollowhours;

import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;

/** Entry fraction along one projectile step. Cover wins equal fractions. */
final class FlightTrace {
    private static final double MISS=Double.POSITIVE_INFINITY;
    private FlightTrace() {}

    private static boolean valid(Location at) {
        return at!=null && Double.isFinite(at.getX()) && Double.isFinite(at.getY())
                && Double.isFinite(at.getZ()) && at.isWorldLoaded()
                && at.getWorld().getWorldBorder().isInside(at) && Scene.loaded(at);
    }

    private static boolean loaded(Location a,Location b) {
        if(!valid(a) || !valid(b) || a.getWorld()!=b.getWorld()) return false;
        // A diagonal can clip another chunk even with both ends loaded.
        int left=Math.min(a.getBlockX(),b.getBlockX())>>4, right=Math.max(a.getBlockX(),b.getBlockX())>>4;
        int back=Math.min(a.getBlockZ(),b.getBlockZ())>>4, front=Math.max(a.getBlockZ(),b.getBlockZ())>>4;
        if(right-left+front-back<=1) return true;
        for(int x=left;x<=right;x++) for(int z=back;z<=front;z++)
            if(!a.getWorld().isChunkLoaded(x,z)) return false;
        return true;
    }

    static double entry(BoundingBox box,Vector start,Vector step,double length) {
        // Bukkit's rayTrace reports the exit when the tip already lies inside.
        if(box.contains(start)) return 0;
        if(length==0) return MISS;
        RayTraceResult hit=box.rayTrace(start,step,length);
        if(hit==null) return MISS;
        double t=hit.getHitPosition().distance(start)/length;
        return Double.isFinite(t) ? Math.min(t,1) : MISS;
    }

    static double block(Location a,Location b) {
        if(!loaded(a,b)) return 0;
        World world=a.getWorld();
        Vector start=a.toVector(),step=b.toVector().subtract(start);
        double length=step.length(),first=MISS;
        // Fences and walls can extend above their cell. Spigot supplies each
        // collision box in block-local coordinates, including slab cutouts.
        int low=Math.max(world.getMinHeight(),Math.min(a.getBlockY(),b.getBlockY())-1);
        int high=Math.max(a.getBlockY(),b.getBlockY());
        int right=Math.max(a.getBlockX(),b.getBlockX()),front=Math.max(a.getBlockZ(),b.getBlockZ());
        for(int x=Math.min(a.getBlockX(),b.getBlockX());x<=right;x++)
            for(int z=Math.min(a.getBlockZ(),b.getBlockZ());z<=front;z++)
                for(int y=low;y<=high;y++) {
                    Block cell=world.getBlockAt(x,y,z);
                    if(cell.isPassable() || Scene.open(cell)) continue;
                    for(BoundingBox box:cell.getCollisionShape().getBoundingBoxes()) {
                        first=Math.min(first,entry(box.shift(x,y,z),start,step,length));
                        if(first==0) return 0;
                    }
                }
        return first;
    }

    static double player(Player player,Location a,Location b,double radius) {
        if(player==null || !player.isOnline() || player.isDead() || !Double.isFinite(radius)
                || radius<0 || !loaded(a,b) || player.getWorld()!=a.getWorld()) return MISS;
        Vector start=a.toVector(),step=b.toVector().subtract(start);
        return entry(player.getBoundingBox().expand(radius),start,step,step.length());
    }
}
