package net.safirey.hollowhours;

import java.lang.reflect.Method;
import org.bukkit.Location;
import org.bukkit.entity.*;
import org.bukkit.util.Vector;

/** Use a clear strip of terrain as the destination for vanilla pathfinding.
 * Isolate the mapped navigation calls so a different server build can still run. */
final class Escape {
    private final Encounter e;
    private final Fox fox;
    private int start=-1,hidden,stuck;
    private Object navigator;
    private Method move;
    private Location last;

    private Escape(Encounter e,Fox fox) { this.e=e;this.fox=fox; }
    static boolean spawn(Encounter e) {
        Location spot=Scene.place(e,1,true,at->Scene.nearest(at,e.get("flee-distance"),false)==null
                && route(at,e.player.getLocation())!=null);
        if(spot==null) return false;
        Fox f=e.spawn(spot,Fox.class,m->{
            m.setAdult();
            m.setSleeping(false);
            m.setSitting(false);
            m.getEquipment().setItemInMainHand(new org.bukkit.inventory.ItemStack(org.bukkit.Material.SKELETON_SKULL));
        });
        Escape escape=new Escape(e,f);
        return e.run(e.ticks("watch-seconds")+e.ticks("run-seconds"),escape::step);
    }

    private static Location route(Location from,Location away) {
        Vector dir=from.toVector().subtract(away.toVector()).setY(0);
        if(dir.lengthSquared()<.01) dir=Scene.flat(from).multiply(-1);
        dir.normalize();
        Location best=null;
        int longest=0;
        for(double turn:new double[]{0,.45,-.45,.95,-.95,1.35,-1.35}) {
            Vector heading=dir.clone().rotateAroundY(turn);
            Location last=from;
            for(int i=1;i<=12;i++) {
                Location step=from.clone().add(heading.clone().multiply(i));
                step.setY(last.getY());
                if(!Scene.loaded(step)) break;
                Location next=Scene.ground(step,2,1);
                if(next==null) break;
                if(i>longest) { best=next;longest=i; }
                last=next;
            }
            if(longest==12) break;
        }
        return longest>=4 ? best : null;
    }

    private void connect() {
        try {
            // Same navigation interface as ProjectSevenHavens' CompanionPath, with a direct coordinate goal.
            Object handle=fox.getClass().getMethod("getHandle").invoke(fox);
            navigator=handle.getClass().getMethod("getNavigation").invoke(handle);
            move=navigator.getClass().getMethod("moveTo",double.class,double.class,double.class,double.class);
        } catch(ReflectiveOperationException | LinkageError ex) { move=null; }
    }
    private boolean step(int t) {
        Location at=fox.getLocation();
        Player threat=Scene.nearest(at,e.get("flee-distance"),false);
        if(start<0) {
            Scene.face(fox,e.player.getEyeLocation());
            if(threat==null) return t<e.ticks("watch-seconds");
            fox.setGravity(true);
            fox.setAI(true);
            fox.setSleeping(false);
            fox.setSitting(false);
            connect();
            last=at;
            start=t;
        }
        int elapsed=t-start;
        if(elapsed>=e.ticks("run-seconds")) return false;
        if(elapsed%4!=0) return true;
        if(!Scene.sight(e.player.getEyeLocation(),fox.getEyeLocation())) {
            if(++hidden>=2) return false;
        } else hidden=0;
        if(elapsed>0 && last.distanceSquared(at)<.03) stuck++; else stuck=0;
        last=at;
        Player closest=Scene.nearest(at,40,false);
        Location destination=route(at,closest==null?e.player.getLocation():closest.getLocation());
        if(destination==null || stuck>9) return false;
        double speed=e.get("speed");
        if(move!=null && stuck<2) try {
            if(Boolean.TRUE.equals(move.invoke(navigator,destination.getX(),destination.getY(),destination.getZ(),speed)))
                return true;
        } catch(ReflectiveOperationException | LinkageError ex) { move=null; }
        // Physical fallback for remapped builds. Never teleport through a wall.
        Vector delta=destination.toVector().subtract(at.toVector()).setY(0).normalize();
        Location ahead=at.clone().add(delta);
        double y=fox.getVelocity().getY();
        if(!ahead.getBlock().isPassable() && fox.isOnGround()) y=.43;
        fox.setRotation(at.setDirection(delta).getYaw(),0);
        fox.setVelocity(delta.multiply(Math.min(.85,speed*.3)).setY(y));
        return true;
    }
}
