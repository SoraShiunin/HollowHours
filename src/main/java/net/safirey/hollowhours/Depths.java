package net.safirey.hollowhours;

import java.util.ArrayList;
import java.util.List;
import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.block.data.Rail;
import org.bukkit.entity.*;
import org.bukkit.entity.minecart.RideableMinecart;
import org.bukkit.util.Vector;

final class Depths {
    private Depths() {}

    static boolean start(Encounter e,boolean force) {
        return switch(e.kind) {
            case BOTTOMLESS_PIT -> pit(e,force);
            case MINECART -> minecart(e,force,Ride.STANDARD);
            case CEILING_CRAWLER -> crawler(e,force);
            default -> false;
        };
    }

    private static boolean air(Location p) {
        return Scene.loaded(p) && p.getBlock().getType().isAir();
    }

    private static boolean pit(Encounter e,boolean force) {
        Location eye=e.player.getEyeLocation();
        if(!force && eye.getPitch()<35) return false;
        Vector forward=Scene.flat(eye);
        // Trace a clear vertical flight path just beyond the lip of the drop.
        int depth=force?6:14;
        for(int distance=1;distance<=4;distance++) {
            Location top=eye.clone().add(forward.clone().multiply(distance));
            Location low=top.clone().subtract(0,depth,0);
            if(!Scene.sight(eye,top) || (!force && !Scene.looking(e.player,low,.75))) continue;
            boolean clear=true;
            for(int y=-depth;y<=2;y++) {
                if(!air(top.clone().add(0,y,0))) { clear=false; break; }
            }
            if(!clear) continue;
            e.watch(top);
            e.sound(low,"minecraft:entity.ghast.scream",.65f);
            Phantom wing=e.spawn(low,Phantom.class,p->p.setSize(0));
            return e.run(32,t->{
                double rise=(depth+2)*Math.pow(t/32.0,3);
                Location at=low.clone().add(0,rise,0);
                if(!air(at) || !wing.teleport(at)) return false;
                Scene.face(wing,e.player.getEyeLocation());
                if(t==19) e.sound(at,"minecraft:entity.ghast.scream",1.3f);
                if(t==30) e.sound(at,"minecraft:entity.phantom.swoop",.85f);
                e.world.spawnParticle(Particle.SMOKE,at,3,.16,.12,.16,.01);
                return true;
            });
        }
        throw new Encounter.Unavailable("Look over an open drop with at least six clear blocks below eye level.");
    }

    private static boolean straight(Location at,Rail.Shape shape) {
        if(!Scene.loaded(at) || !air(at.clone().add(0,1,0))) return false;
        Block block=at.getBlock();
        return block.getType()==Material.RAIL && block.getBlockData() instanceof Rail r && r.getShape()==shape;
    }

    enum Ride { STANDARD, EMPTY, COPY }

    static boolean minecart(Encounter e,boolean force,Ride ride) {
        Location eye=e.player.getEyeLocation();
        List<Location> stops=new ArrayList<>();
        Scene.nearby(e.player.getLocation(),3,b->{
            if(b.getType()==Material.RAIL) stops.add(b.getLocation().add(.5,.1,.5));
        });
        stops.sort(java.util.Comparator.comparingDouble(eye::distanceSquared));
        for(Location stop:stops) {
            Rail.Shape shape=((Rail)stop.getBlock().getBlockData()).getShape();
            if(shape!=Rail.Shape.NORTH_SOUTH && shape!=Rail.Shape.EAST_WEST) continue;
            if(stop.distanceSquared(e.player.getLocation())<.85 || !straight(stop,shape) || !Scene.sight(eye,stop.clone().add(0,.5,0))) continue;
            for(int sign:new int[]{1,-1}) {
                Vector step=shape==Rail.Shape.NORTH_SOUTH?new Vector(0,0,sign):new Vector(sign,0,0);
                Location start=stop.clone();
                int length=0;
                while(length<8 && straight(start.clone().add(step),shape)) {
                    start.add(step);
                    length++;
                }
                if(length<4 || (!force && start.getBlock().getLightLevel()>7)) continue;
                if(!Scene.sight(eye,start.clone().add(0,.45,0))) continue;
                return ride(e,start,stop,shape,length,ride);
            }
        }
        throw new Encounter.Unavailable("The Minecart needs five or more straight, flat regular rails near you.");
    }

    private static boolean ride(Encounter e,Location start,Location stop,Rail.Shape shape,int length,Ride ride) {
        e.watch(start);
        e.watch(stop);
        RideableMinecart cart=e.prop(start,RideableMinecart.class,c->{
            c.setMaxSpeed(0);
            c.setSilent(true);
        });
        // A vehicle with a passenger cannot teleport. Move the rider with the
        // cart during approach and mount it once the cart comes to rest.
        Skeleton copy=ride==Ride.COPY?e.spawn(start.clone().add(0,.35,0),Skeleton.class,s->{
            var kit=e.player.getInventory();
            var gear=s.getEquipment();
            gear.setArmorContents(kit.getArmorContents());
            gear.setItemInMainHand(kit.getItemInMainHand().clone());
            gear.setItemInOffHand(kit.getItemInOffHand().clone());
            gear.setChestplateDropChance(0);
            gear.setLeggingsDropChance(0);
            gear.setBootsDropChance(0);
            gear.setItemInOffHandDropChance(0);
        }):null;
        Vector path=stop.toVector().subtract(start.toVector());
        int arrival=length*5;
        e.sound(start,"minecraft:entity.minecart.riding",.85f);
        return e.run(arrival+84,t->{
            if(!cart.isValid() || (copy==null && !cart.getPassengers().isEmpty() && t<=arrival+42)) return false;
            if(t<=arrival) {
                double d=1-Math.pow(1-t/(double)arrival,1.45);
                Location next=start.clone().add(path.clone().multiply(d));
                if(!straight(next,shape) || !cart.teleport(next)) return false;
                if(copy!=null) {
                    if(!copy.teleport(next.clone().add(0,.35,0))) return false;
                    Scene.face(copy,e.player.getEyeLocation());
                    if(t==arrival && !cart.addPassenger(copy)) return false;
                }
                if(t%6==0) e.sound(next,"minecraft:block.chain.step",.7f);
                if(t==arrival) e.sound(stop,"minecraft:block.iron_trapdoor.close",.6f);
            } else if(copy!=null) {
                Scene.face(copy,e.player.getEyeLocation());
                if(t==arrival+12) e.sound(stop,"minecraft:entity.skeleton.ambient",.6f);
            } else if(t<=arrival+42) {
                if(e.player.getLocation().distanceSquared(stop)<.85 || !straight(stop,shape)) return false;
                if(t==arrival+42 && ride==Ride.STANDARD) {
                    Skeleton passenger=e.spawn(stop,Skeleton.class,s->{});
                    if(!cart.addPassenger(passenger)) return false;
                    Scene.face(passenger,e.player.getEyeLocation());
                    e.sound(stop,"minecraft:entity.skeleton.ambient",.6f);
                }
            }
            return true;
        });
    }

    private static boolean crawler(Encounter e,boolean force) {
        Location eye=e.player.getEyeLocation();
        if(!force && eye.getBlock().getLightFromSky()>0) return false;
        Location roof=eye.getBlock().getLocation().add(.5,1,.5);
        while(roof.getY()-eye.getY()<9 && air(roof)) roof.add(0,1,0);
        if(!Scene.loaded(roof) || !roof.getBlock().getType().isSolid() || roof.getY()-eye.getY()<2.4)
            return false;
        Location end=roof.clone().subtract(0,2.52,0);
        for(double angle:new double[]{0,.65,-.65,1.55,-1.55,Math.PI}) {
            Vector away=Scene.flat(eye).rotateAroundY(angle);
            int steps=0;
            for(int i=1;i<=12;i++) {
                Location p=roof.clone().add(away.clone().multiply(i*.5));
                if(!Scene.loaded(p) || !p.getBlock().getType().isSolid()
                    || !air(p.subtract(0,1,0)) || !air(p.subtract(0,1,0))) break;
                steps=i;
            }
            if(steps<6) continue;
            Location start=end.clone().add(away.multiply(.5*steps));
            if(!Scene.sight(eye,start)) continue;
            return crawl(e,start,end,eye);
        }
        throw new Encounter.Unavailable("The Crawler needs a flat ceiling extending three blocks from overhead.");
    }

    private static boolean crawl(Encounter e,Location start,Location end,Location eye) {
        // Vanilla clients render named Dinnerbone mobs upside down.
        Skeleton bones=e.spawn(start,Skeleton.class,s->{
            s.setCustomName("Dinnerbone");
            s.setCustomNameVisible(false);
        });
        Vector approach=end.toVector().subtract(start.toVector());
        Vector fall=eye.toVector().subtract(end.toVector());
        e.sound(start,"minecraft:entity.spider.ambient",.55f);
        return e.run(58,t->{
            Location at=start.clone().add(approach.clone().multiply(Math.min(1,t/36.0)));
            if(t<=36) {
                at.subtract(0,.075*Math.abs(Math.sin(t*.52)),0);
                if(t%6==0) e.sound(at,"minecraft:entity.spider.step",.7f);
            } else if(t>50) {
                at.add(fall.clone().multiply(Math.pow((t-50)/8.0,2)));
                if(t==51) e.sound(at,"minecraft:entity.phantom.swoop",1.3f);
            }
            if(!air(at) || !bones.teleport(at)) return false;
            Scene.face(bones,e.player.getEyeLocation());
            if(t==58) e.world.spawnParticle(Particle.CLOUD,at,10,.14,.12,.14,.03);
            return true;
        });
    }
}
