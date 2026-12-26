package net.safirey.hollowhours;

import java.util.concurrent.ThreadLocalRandom;
import java.util.function.*;
import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.entity.*;
import org.bukkit.util.Vector;

final class Scene {
    private Scene() {}
    static boolean loaded(Location l) {
        World w=l.getWorld();
        return w!=null && l.getBlockY()>=w.getMinHeight() && l.getBlockY()<w.getMaxHeight()
               && w.isChunkLoaded(l.getBlockX()>>4,l.getBlockZ()>>4);
    }
    static Location center(Block b) { return b.getLocation().add(.5,.5,.5); }
    static boolean night(World w) { return w.getTime()>=12500 && w.getTime()<=23500; }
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
    static boolean sight(Location eye,Location point) {
        if(eye.getWorld()!=point.getWorld() || !loaded(point)) return false;
        Vector delta=point.toVector().subtract(eye.toVector());
        double length=delta.length();
        if(length<.1) return true;
        Vector step=delta.clone().normalize().multiply(2);
        for(Location i=eye.clone();i.distanceSquared(eye)<length*length;i.add(step))
            if(!loaded(i)) return false;
        return eye.getWorld().rayTraceBlocks(eye,delta,length-.05,FluidCollisionMode.NEVER,true)==null;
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
    static boolean floor(Location feet,int height) {
        if(!loaded(feet) || !loaded(feet.clone().add(0,height-1,0)) || !loaded(feet.clone().subtract(0,1,0))) return false;
        Block b=feet.getBlock();
        Material down=b.getRelative(0,-1,0).getType();
        if(!down.isSolid() || down==Material.CACTUS || down==Material.MAGMA_BLOCK
                || down.name().contains("FENCE") || down.name().endsWith("_WALL")) return false;
        for(int i=0;i<height;i++) if(!b.getRelative(0,i,0).getType().isAir()) return false;
        return feet.getWorld().getWorldBorder().isInside(feet);
    }
    static Location ground(Location near,int height,int range) {
        Location l=near.getBlock().getLocation().add(.5,0,.5);
        for(int i=0;i<=2*range;i++) {
            int y=(i%2==0?1:-1)*((i+1)/2);
            Location feet=l.clone().add(0,y,0);
            if(floor(feet,height)) return feet;
        }
        return null;
    }
    static Location place(Encounter e,int height,boolean inView,Predicate<Location> condition) {
        return spot(e.player.getLocation(),e.player.getEyeLocation(),e.get("minimum-distance"),
            e.get("maximum-distance"),height,inView,condition);
    }
    static Location spot(Location center,Location eye,double min,double max,int height,boolean inView,
                         Predicate<Location> condition) {
        ThreadLocalRandom rng=ThreadLocalRandom.current();
        for(int attempt=0;attempt<36;attempt++) {
            double angle=rng.nextDouble(-1,1)*(inView?.53:Math.PI);
            double distance=min+(max-min)*rng.nextDouble();
            Location guess=center.clone().add(flat(center).rotateAroundY(angle).multiply(distance));
            if(!loaded(guess)) continue;
            Location feet=ground(guess,height,3);
            if(feet==null) continue;
            double actual=feet.distance(center);
            double tolerance=min==max ? .5 : .01;
            if(actual<min-tolerance || actual>max+tolerance) continue;
            Location head=feet.clone().add(0,Math.min(height-.35,1.55),0);
            if(inView && eye.getDirection().dot(head.toVector().subtract(eye.toVector()).normalize())<.78) continue;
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
            if(i>=2 && loaded(top) && top.getBlock().getType().isSolid()) roof=true;
            if(i>4) continue;
            Location a=at.clone().add(alongX?0:i,1,alongX?i:0);
            Location b=at.clone().add(alongX?0:-i,1,alongX?-i:0);
            if(loaded(a) && a.getBlock().getType().isSolid()) left=true;
            if(loaded(b) && b.getBlock().getType().isSolid()) right=true;
        }
        return roof && left && right;
    }
}
