package net.safirey.hollowhours;

import org.bukkit.Location;

/**
 * One fighter's short-lived navigation cache. Blood routes through observed
 * cells. The resulting headings are suggestions only: RoamBody still checks
 * the swept footprint of every actual step against the current world.
 */
final class RoamPursuit {
    private static final int SIDE=7, HALF=3, CENTER=24, BUDGET=12, CLOSED=127;
    private static int sequence;
    // Stagger completed searches when a whole formation loses sight together.
    private final int phase=sequence++ & 3;
    private final int[] levels=new int[SIDE*SIDE], path=new int[12];
    private Location origin, goal;
    private int scan=-1, cursor, count, retry, expires, hand, holdUntil;
    private int lastTick=-1, stalled;
    private double lastX, lastZ, lastStride, lastHeading;

    void reset() {
        origin=goal=null;
        scan=lastTick=-1;
        cursor=count=retry=expires=hand=holdUntil=stalled=0;
    }

    /** Target is the remembered position while sight is broken. */
    double heading(RoamBody body, Location target, double directYaw, boolean clearSight, int age) {
        Location feet=body.feet();
        if (target==null || feet.getWorld()!=target.getWorld() || !Scene.loaded(feet)
                || !Scene.loaded(target)) {
            reset();
            return directYaw;
        }
        if (lastTick>=0 && (age<lastTick || age-lastTick>6)) reset();
        if (clearSight && feet.distanceSquared(target)<4) {
            reset();
            return directYaw;
        }
        if (lastTick==age) return lastHeading;
        // A fighter may spend a tick posing or attacking between movements.
        // Accept a missed search slot on the first pursuit tick thereafter.
        int elapsed=lastTick<0 ? 1 : age-lastTick;
        // Measure progress along the *requested* heading. Walking sideways can
        // increase stride indefinitely while making no progress around a trunk.
        if (lastTick>=0) {
            double walked=body.stride-lastStride;
            if (body.blocked) stalled=6;
            else if (walked>0.001) {
                double advance=(feet.getX()-lastX)*Math.sin(lastHeading)+(feet.getZ()-lastZ)*Math.cos(lastHeading);
                stalled=advance<walked*.45 ? Math.min(6,stalled+1) : Math.max(0,stalled-2);
            }
        }
        lastTick=age;
        lastX=feet.getX();
        lastZ=feet.getZ();
        lastStride=body.stride;
        boolean stuck=stalled>=4;
        if (age>holdUntil) hand=0;
        if (goal!=null && (goal.getWorld()!=target.getWorld() || goal.distanceSquared(target)>12.25)) {
            // A new destination invalidates both the route and side preference.
            goal=null;
            hand=cursor=count=0;
            scan=-1;
        }
        if (cursor<count && (age>=expires || stuck)) {
            if (stuck) hand=0;
            count=cursor=0;
        }
        if (scan<0 && cursor>=count && age>=retry && ((age-phase)&3)<elapsed && (stuck || !clearSight)) {
            origin=feet.clone();
            origin.setX(feet.getBlockX()+.5);
            origin.setZ(feet.getBlockZ()+.5);
            goal=target.clone();
            scan=0;
            levels[CENTER]=0;
            retry=age+12;
        }
        if (scan>=0) sample(body.kind,feet,target,age);
        lastHeading=follow(feet,directYaw);
        return lastHeading;
    }

    // Keep a hard cap on terrain reads per fighter per tick. The carrier may
    // continue walking while the patch fills, so route from its latest cell.
    private void sample(Scare kind, Location feet, Location target, int age) {
        Location probe=origin.clone();
        int limit=Math.min(scan+BUDGET,levels.length-1);
        while (scan<limit) {
            int cell=scan<CENTER ? scan : scan+1;
            scan++;
            int x=cell%SIDE-HALF, z=cell/SIDE-HALF;
            probe.setX(origin.getX()+x);
            probe.setZ(origin.getZ()+z);
            Location floor=RoamTerrain.ground(probe,kind,Math.max(Math.abs(x),Math.abs(z)));
            levels[cell]=floor==null ? CLOSED : (int)Math.round((floor.getY()-origin.getY())*16);
        }
        if (scan<levels.length-1) return;
        scan=-1;
        int x=feet.getBlockX()-origin.getBlockX()+HALF, z=feet.getBlockZ()-origin.getBlockZ()+HALF;
        if (x<0 || x>=SIDE || z<0 || z>=SIDE) return;
        int start=z*SIDE+x;
        levels[start]=(int)Math.round((feet.getY()-origin.getY())*16);
        double dx=target.getX()-feet.getBlockX()-.5, dz=target.getZ()-feet.getBlockZ()-.5;
        int n=Blood.combat_path(start,dx,target.getY()-feet.getY(),dz,hand,levels,path);
        if (n<=0 || n>path.length) {
            hand=0;
            return;
        }
        cursor=stalled=0;
        count=n;
        expires=age+36;
        goal=target.clone();
        // Remember the first substantial turn, even when the path returns
        // to the original bearing beyond the obstacle.
        double threshold=.64*Math.hypot(dx,dz);
        for (int i=0;i<n;i++) {
            double side=(path[i]%SIDE-x)*dz-(path[i]/SIDE-z)*dx;
            if (Math.abs(side)<=threshold) continue;
            hand=side>0 ? 1 : -1;
            holdUntil=age+44;
            break;
        }
    }

    private double follow(Location feet, double directYaw) {
        while (cursor<count) {
            int cell=path[cursor];
            double dx=origin.getX()+cell%SIDE-HALF-feet.getX();
            double dz=origin.getZ()+cell/SIDE-HALF-feet.getZ();
            double d2=dx*dx+dz*dz;
            if (d2<.16) {
                cursor++;
                continue;
            }
            if (d2<=6.25 && feet.getWorld().isChunkLoaded(
                    (origin.getBlockX()+cell%SIDE-HALF)>>4,(origin.getBlockZ()+cell/SIDE-HALF)>>4)) {
                return Math.atan2(dx,dz);
            }
            cursor=count;
        }
        return directYaw;
    }
}
