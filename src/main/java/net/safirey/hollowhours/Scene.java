package net.safirey.hollowhours;

import java.util.concurrent.ThreadLocalRandom;
import java.util.function.*;
import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.BlockSupport;
import org.bukkit.block.data.Waterlogged;
import org.bukkit.block.data.type.MossyCarpet;
import org.bukkit.block.data.type.Snow;
import org.bukkit.entity.*;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;

final class Scene {
    private Scene() {}
    static boolean loaded(Location l) {
        World w=l.getWorld();
        return w!=null && l.getBlockY()>=w.getMinHeight() && l.getBlockY()<w.getMaxHeight()
               && w.isChunkLoaded(l.getBlockX()>>4,l.getBlockZ()>>4);
    }
    static Location center(Block b) { return b.getLocation().add(.5,.5,.5); }
    static boolean night(World w) { return Blood.hour_night(w.getTime()); }
    static boolean stone(Block b) {
        Material m=b.getType();
        return Tag.BASE_STONE_OVERWORLD.isTagged(m) || Tag.BASE_STONE_NETHER.isTagged(m)
                || m==Material.COBBLESTONE || m==Material.COBBLED_DEEPSLATE;
    }
    static Vector flat(Location l) {
        double yaw=Math.toRadians(l.getYaw());
        return new Vector(-Math.sin(yaw),0,Math.cos(yaw));
    }
    static void nearby(Location at,double radius,Consumer<Block> visitor) {
        World w=at.getWorld();
        int r=(int)Math.ceil(radius);
        for(int x=at.getBlockX()-r;x<=at.getBlockX()+r;x++) {
            for(int z=at.getBlockZ()-r;z<=at.getBlockZ()+r;z++) {
                if(!w.isChunkLoaded(x>>4,z>>4)) continue;
                double dx=x+.5-at.getX(),dz=z+.5-at.getZ();
                double left=radius*radius-dx*dx-dz*dz;
                if(left<0) continue;
                double height=Math.sqrt(left);
                int max=Math.min(w.getMaxHeight()-1,(int)Math.floor(at.getY()+height-.5));
                for(int y=Math.max(w.getMinHeight(),(int)Math.ceil(at.getY()-height-.5));y<=max;y++)
                    visitor.accept(w.getBlockAt(x,y,z));
            }
        }
    }
    private static boolean loadedPath(Location eye,Location point,Vector delta) {
        if(eye.getWorld()!=point.getWorld() || !loaded(eye) || !loaded(point)) return false;
        // Check each chunk boundary before asking Bukkit to trace the ray.
        // Sampling at regular intervals can skip a narrow corner on a diagonal.
        int x=eye.getBlockX()>>4, z=eye.getBlockZ()>>4;
        int ex=point.getBlockX()>>4, ez=point.getBlockZ()>>4;
        int sx=Integer.compare(ex,x), sz=Integer.compare(ez,z);
        World world=eye.getWorld();
        while (x!=ex || z!=ez) {
            double tx=x==ex ? Double.POSITIVE_INFINITY :
                    ((x+(sx>0?1:0))*16.0-eye.getX())/delta.getX();
            double tz=z==ez ? Double.POSITIVE_INFINITY :
                    ((z+(sz>0?1:0))*16.0-eye.getZ())/delta.getZ();
            if (tx==tz && (!world.isChunkLoaded(x+sx,z) || !world.isChunkLoaded(x,z+sz))) return false;
            if (tx<=tz) x+=sx;
            if (tz<=tx) z+=sz;
            if (!world.isChunkLoaded(x,z)) return false;
        }
        return true;
    }

    // Bukkit ignores passable vegetation but layered snow and carpets have
    // collision shapes. Resume just beyond each such cell, never across a wall.
    private static double exit(double at, double direction, int cell) {
        if (direction==0) return Double.POSITIVE_INFINITY;
        return (cell+(direction>0?1:0)-at)/direction;
    }
    private static RayTraceResult trace(Location start,Vector direction,double length) {
        while (length>0) {
            RayTraceResult hit=start.getWorld().rayTraceBlocks(start,direction,length,FluidCollisionMode.NEVER,true);
            if (hit==null || hit.getHitBlock()==null || !open(hit.getHitBlock())) return hit;
            Block b=hit.getHitBlock();
            double advance=Math.min(exit(start.getX(),direction.getX(),b.getX()),
                    Math.min(exit(start.getY(),direction.getY(),b.getY()),exit(start.getZ(),direction.getZ(),b.getZ())))+1e-6;
            if (advance<=0) return hit;
            if (advance>=length) break;
            start.add(direction.getX()*advance, direction.getY()*advance, direction.getZ()*advance);
            length-=advance;
        }
        return null;
    }
    static RayTraceResult ray(Location eye,Vector to,double length) {
        if (length<=0 || to.lengthSquared()<1e-12) return null;
        Vector direction=to.clone().normalize();
        Vector span=direction.clone().multiply(length);
        if (!loadedPath(eye,eye.clone().add(span),span)) return null;
        return trace(eye.clone(),direction,length);
    }
    static boolean sight(Location eye,Location point) {
        Vector delta=point.toVector().subtract(eye.toVector());
        if (!loadedPath(eye,point,delta)) return false;
        double length=delta.length();
        return length<.1 || trace(eye.clone(),delta.normalize(),length-.05)==null;
    }
    static boolean looking(Player p, Location point,double required) {
        if(p.getWorld()!=point.getWorld()) return false;
        Location eye=p.getEyeLocation();
        Vector to=point.toVector().subtract(eye.toVector());
        return to.lengthSquared()<.1 || (eye.getDirection().dot(to.normalize())>required && sight(eye,point));
    }
    static void face(LivingEntity who,Location towards) {
        Location eye=who.getEyeLocation();
        Vector delta=towards.toVector().subtract(eye.toVector());
        if(delta.lengthSquared()<.001) return;
        eye.setDirection(delta);
        who.setRotation(eye.getYaw(),eye.getPitch());
    }
    // Only visual clearance uses this allowlist. Real block restoration must
    // still require actual air. Passable alone would admit fluids and hazards.
    static boolean open(Block b) {
        Material m=b.getType();
        if (m.isAir()) return true;
        if (m==Material.SNOW) {
            Snow snow=(Snow)b.getBlockData();
            return snow.getLayers()<snow.getMaximumLayers();
        }
        if (m.isOccluding() || m==Material.WITHER_ROSE || m==Material.SWEET_BERRY_BUSH || m==Material.POWDER_SNOW) return false;
        if (m==Material.MOSS_CARPET || m==Material.PALE_MOSS_CARPET || Tag.WOOL_CARPETS.isTagged(m)) return true;
        boolean plant=switch(m) {
            case SHORT_GRASS,TALL_GRASS,SHORT_DRY_GRASS,TALL_DRY_GRASS,FERN,LARGE_FERN,
                    BUSH,DEAD_BUSH,FIREFLY_BUSH,LEAF_LITTER,PINK_PETALS,WILDFLOWERS,
                    SUGAR_CANE,BAMBOO_SAPLING,SPORE_BLOSSOM,SHELF_MUSHROOM,CACTUS_FLOWER,
                    RED_MUSHROOM,BROWN_MUSHROOM,CRIMSON_ROOTS,WARPED_ROOTS,NETHER_SPROUTS,
                    CRIMSON_FUNGUS,WARPED_FUNGUS,HANGING_ROOTS,PALE_HANGING_MOSS,VINE,
                    GLOW_LICHEN,WEEPING_VINES,WEEPING_VINES_PLANT,TWISTING_VINES,TWISTING_VINES_PLANT -> true;
            default -> Tag.FLOWERS.isTagged(m) || Tag.SAPLINGS.isTagged(m) || Tag.CROPS.isTagged(m)
                    || Tag.CAVE_VINES.isTagged(m);
        };
        return plant && b.isPassable() && !(b.getBlockData() instanceof Waterlogged data && data.isWaterlogged());
    }

    static boolean solid(Block b) {
        Material m=b.getType();
        return (m==Material.SNOW || m.isSolid()) && !open(b);
    }

    // Measure visual height so figures stand on the visible surface even
    // when a thin layer has no collision. Full snow belongs below the feet.
    static double coverLift(Location feet) {
        return loaded(feet) ? coverLift(feet.getBlock()) : 0;
    }
    private static double coverLift(Block b) {
        Material m=b.getType();
        if (m.isAir()) return 0;
        if (m==Material.SNOW) {
            Snow snow=(Snow)b.getBlockData();
            return snow.getLayers()<snow.getMaximumLayers() ? (double)snow.getLayers()/snow.getMaximumLayers() : 0;
        }
        if (m==Material.PALE_MOSS_CARPET && b.getBlockData() instanceof MossyCarpet carpet && !carpet.isBottom()) return 0;
        return m==Material.MOSS_CARPET || m==Material.PALE_MOSS_CARPET || Tag.WOOL_CARPETS.isTagged(m) ? 1.0/16 : 0;
    }
    // Use this only for locations already validated by floor(). Keep
    // display lane anchors at the cell base and lift each moving pose.
    static Location surface(Location feet) {
        feet.setY(feet.getBlockY()+coverLift(feet));
        return feet;
    }
    static boolean floor(Location feet,int height) {
        return floor(feet,height,false);
    }
    static boolean clearFloor(Location feet,int height) {
        return floor(feet,height,true);
    }
    static boolean clearVolume(Location feet,int height) {
        return clearVolume(feet,height,true);
    }
    private static boolean clearVolume(Location feet,int height,boolean display) {
        if (height<=0 || !loaded(feet) || !feet.getWorld().getWorldBorder().isInside(feet)) return false;
        // Display lanes reserve whole cells. Their rounded headroom includes
        // one snow layer, even at the Walker's maximum head tilt.
        Block b=feet.getBlock();
        int cells=height+(coverLift(b)>(display ? 1.0/8 : 0) ? 1 : 0);
        if (feet.getBlockY()+cells>feet.getWorld().getMaxHeight()) return false;
        if (!open(b)) return false;
        for(int i=1;i<cells;i++) if(!open(b.getRelative(0,i,0))) return false;
        return true;
    }
    private static boolean floor(Location feet,int height,boolean sturdy) {
        if (!clearVolume(feet,height,sturdy) || feet.getBlockY()<=feet.getWorld().getMinHeight()) return false;
        Block below=feet.getBlock().getRelative(BlockFace.DOWN);
        Material down=below.getType();
        if (!solid(below) || down==Material.CACTUS || down==Material.MAGMA_BLOCK || down==Material.POWDER_SNOW
                || down==Material.CAMPFIRE || down==Material.SOUL_CAMPFIRE || down==Material.SWEET_BERRY_BUSH
                || down.name().contains("FENCE") || down.name().endsWith("_WALL")) return false;
        var support=below.getBlockData();
        if (support instanceof Waterlogged data && data.isWaterlogged()) return false;
        return !sturdy || down==Material.SNOW || support.isFaceSturdy(BlockFace.UP,BlockSupport.FULL);
    }
    static Location ground(Location near,int height,int range) {
        Location feet=ground(near,height,range,Scene::floor);
        return feet==null ? null : surface(feet);
    }
    static Location ground(Location near,int height,int range,BiPredicate<Location,Integer> clear) {
        if (!loaded(near)) return null;
        Location l=near.getBlock().getLocation().add(.5,0,.5);
        for(int i=0;i<=2*range;i++) {
            int y=(i%2==0?1:-1)*((i+1)/2);
            Location feet=l.clone().add(0,y,0);
            if(clear.test(feet,height)) return feet;
        }
        return null;
    }
    static Location place(Encounter e,int height,boolean inView,Predicate<Location> condition) {
        return spot(e.player.getLocation(),e.player.getEyeLocation(),e.get("minimum-distance"),
            e.get("maximum-distance"),height,inView,condition);
    }
    static Location spot(Location center,Location eye,double min,double max,int height,boolean inView,
                         Predicate<Location> condition) {
        double[] fan=new double[74];
        int count=Blood.hour_spots(center.getYaw(),min,max,inView,ThreadLocalRandom.current().nextInt(1,Integer.MAX_VALUE),fan);
        for(int attempt=0;attempt<count;attempt++) {
            Location guess=center.clone().add(fan[2+2*attempt],0,fan[3+2*attempt]);
            if(!loaded(guess)) continue;
            Location feet=ground(guess,height,3);
            if(feet==null) continue;
            double actual=feet.distance(center);
            double tolerance=fan[0];
            if(actual<min-tolerance || actual>max+tolerance) continue;
            Location head=feet.clone().add(0,Math.min(height-.35,1.55),0);
            if(inView && eye.getDirection().dot(head.toVector().subtract(eye.toVector()).normalize())<fan[1]) continue;
            if(!sight(eye,head) || !condition.test(feet)) continue;
            feet.setDirection(eye.toVector().subtract(head.toVector()));
            return feet;
        }
        return null;
    }
    static Player nearest(Location at,double radius,boolean survival) {
        Player best=null;
        double limit=radius*radius;
        for(Player p:at.getWorld().getPlayers()) {
            if(p.isDead() || p.getGameMode()==GameMode.SPECTATOR || (survival && p.getGameMode()==GameMode.CREATIVE)) continue;
            double d=p.getLocation().distanceSquared(at);
            if(d<=limit) {best=p;limit=d;}
        }
        return best;
    }
    static boolean tunnel(Location at,Location player) {
        // Look for a low roof and side walls, so trees and open fields are excluded.
        boolean alongX=Math.abs(at.getX()-player.getX())>Math.abs(at.getZ()-player.getZ());
        boolean roof=false, left=false, right=false;
        for(int i=1;i<=5;i++) {
            Location top=at.clone().add(0,i,0);
            if(i>=2 && loaded(top) && solid(top.getBlock())) roof=true;
            if(i>4) continue;
            Location a=at.clone().add(alongX?0:i,1,alongX?i:0);
            Location b=at.clone().add(alongX?0:-i,1,alongX?-i:0);
            if(loaded(a) && solid(a.getBlock())) left=true;
            if(loaded(b) && solid(b.getBlock())) right=true;
        }
        return roof && left && right;
    }
}
