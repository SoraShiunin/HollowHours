package net.safirey.hollowhours;

import java.util.Arrays;
import org.bukkit.*;
import org.bukkit.block.data.type.Campfire;
import org.bukkit.entity.*;
import org.bukkit.util.Vector;

/** Spigot bindings for woodland.blood. Each encounter owns its display instances. */
final class Wild {
    private Wild() {}

    // Scene commands from wood_scene. The same route IDs select terrain probes.
    static final int BIRCH=1, LOST=2, CAMP=3, CHILD=4, SMALL_CAMP=5, RETURN=6,
            ASK=7, FOUND=8, FOLLOWED=9, CRY=10, REVEAL=11, BASE=12,
            FOX=13, HERD=14, WATCHERS=15, TURN=16;
    static final Material[] PALETTE = {
            Material.BIRCH_LOG, Material.STRIPPED_DARK_OAK_LOG, Material.BLACK_CONCRETE,
            Material.OCHRE_FROGLIGHT, Material.SPRUCE_PLANKS, Material.RED_WOOL,
            Material.WHITE_WOOL, Material.BROWN_WOOL
    };

    static int environment(Encounter e) {
        return (e.world.getEnvironment()==World.Environment.NORMAL ? 1 : 0) | (Scene.night(e.world) ? 2 : 0);
    }

    static int route(Encounter e, Chapter chapter, boolean force) {
        return Blood.wood_scene(chapter==null ? -1 : chapter.story.ordinal(),
                chapter==null ? 0 : chapter.stage,e.kind.ordinal(),force,environment(e),
                chapter==null ? 0 : chapter.responseCode());
    }

    static boolean start(Encounter e, boolean force) {
        int route=route(e,null,force);
        return switch (route) {
            case BIRCH, LOST -> woods(e,route,force);
            case CAMP -> camp(e,route,force,null);
            default -> false;
        };
    }

    // One contiguous ray fan and its placement constraints per attempt. A ray
    // terminates at the first unloaded chunk, even when farther chunks are loaded.
    static final class Scan {
        private final double[] plan = new double[10+33*2];
        final int count, first, last, height, logs, minActors, maxActors, tolerance;
        final double aim, view, spacingSq;

        Scan(int route, Location here, boolean forced) {
            count=Blood.wood_scan(route,here.getYaw(),forced,plan);
            first=(int)plan[0];
            last=(int)plan[1];
            height=(int)plan[2];
            aim=plan[3];
            view=plan[4];
            logs=(int)plan[5];
            spacingSq=plan[6];
            minActors=(int)plan[7];
            maxActors=(int)plan[8];
            tolerance=(int)plan[9];
        }

        Vector ray(int i) { return new Vector(plan[10+2*i],0,plan[11+2*i]); }
    }

    private record Path(Location start, Location corner, Location end) {}

    private static Path path(Encounter e, Scan scan, Location here, boolean birch) {
        Location eye=e.player.getEyeLocation();
        int[] offsets=new int[12];
        for (int i=0;i<scan.count;i++) {
            Vector ray=scan.ray(i);
            int options=Blood.wood_paths(ray.getX(),ray.getZ(),offsets);
            for (int n=scan.first;n<=scan.last;n++) {
                Location guess=here.clone().add(ray.clone().multiply(n)).add(0,1,0);
                if (!Scene.loaded(guess)) break;
                Material log=guess.getBlock().getType();
                if (birch ? log!=Material.BIRCH_LOG : !Tag.LOGS.isTagged(log)) continue;
                Location tree=guess.getBlock().getLocation().add(.5,-1,.5);
                for (int option=0;option<options;option++) {
                    int k=option*6;
                    Location start=tree.clone().add(offsets[k],0,offsets[k+1]);
                    Location corner=tree.clone().add(offsets[k+2],0,offsets[k+3]);
                    Location end=tree.clone().add(offsets[k+4],0,offsets[k+5]);
                    if (Scene.floor(start,scan.height) && Scene.floor(corner,scan.height)
                            && Scene.floor(end,scan.height)
                            && Scene.looking(e.player,start.clone().add(0,scan.aim,0),scan.view)
                            && !Scene.sight(eye,end.clone().add(0,scan.aim,0)))
                        return new Path(Scene.surface(start),Scene.surface(corner),Scene.surface(end));
                }
            }
        }
        throw new Encounter.Unavailable("Look toward a "+(birch?"birch ":"")+"trunk 6–16 blocks away with clear ground beside and behind it.");
    }

    // Each row is a material slot, size XYZ, translation XYZ and quaternion XYZW.
    // Reuse the same displays, updating transforms instead of spawning frames.
    private static boolean render(Encounter e, Location origin, BlockDisplay[] parts, int count,
                                  double[] frame, int interpolation) {
        return render(e,origin,parts,count,frame,interpolation,null);
    }

    // A turning head should not restart the interpolation of a planted limb.
    static boolean render(Encounter e, Location origin, BlockDisplay[] parts, int count,
                          double[] frame, int interpolation, double[] previous) {
        if (count<=0 || count>parts.length) return false;
        for (int i=0;i<count;i++) {
            int k=i*11;
            if (parts[i]==null) {
                Material material=PALETTE[(int)frame[k]];
                parts[i]=Displays.block(e,origin,material);
                if (material==Material.OCHRE_FROGLIGHT)
                    parts[i].setBrightness(new Display.Brightness(15,15));
            } else if (previous!=null && Arrays.equals(previous,k,k+11,frame,k,k+11)) continue;
            if (!parts[i].isValid()) return false;
            Displays.part(parts[i],frame,k+1,interpolation);
        }
        return true;
    }

    static final class Walker {
        private final Encounter e;
        private final Location origin;
        private final int index;
        private final BlockDisplay[] parts=new BlockDisplay[12];
        private final double[] pose=new double[parts.length*11];
        private final double[] previous=new double[pose.length];

        Walker(Encounter e, Location at, int index) {
            this.e=e;
            this.origin=at;
            this.index=index;
        }

        boolean face(Location feet, Vector toward, double gait, int ticks) {
            return face(feet,toward,gait,0,1,ticks);
        }

        boolean face(Location feet, Vector toward, double gait, double fromYaw, double turn, int ticks) {
            int count=Blood.wood_walker(feet.getX()-origin.getX(),feet.getZ()-origin.getZ(),
                    toward.getX(),toward.getZ(),gait,fromYaw,turn,pose);
            if (count<=0) return false;
            double lift=feet.getY()-origin.getY();
            if (lift!=0) for (int row=0; row<count; row++) pose[11*row+5]+=lift;
            // Restarting interpolation on an identical pose wastes packets.
            if (Arrays.equals(previous,pose)) return true;
            if (!render(e,origin,parts,count,pose,ticks)) return false;
            System.arraycopy(pose,0,previous,0,pose.length);
            if (e.kind!=Scare.BIRCH_WALKER) return true;
            // The torso is yaw-only. Read its rotated +Z axis so the four
            // frames of the circle's turn use Blood's actual intermediate yaw.
            double yaw=Math.atan2(2*pose[8]*pose[10],1-2*pose[8]*pose[8]);
            return e.stageFighter(Scare.BIRCH_WALKER,index,Scene.surface(feet.clone()),yaw);
        }
    }

    static Villager child(Encounter e, Location at) {
        return e.spawn(at,Villager.class,v->{ v.setBaby(); v.setAgeLock(true); });
    }

    static boolean woods(Encounter e, int route, boolean force) {
        Location here=e.player.getLocation();
        boolean birch=route==BIRCH;
        Scan scan=new Scan(route,here,force);
        Path p=path(e,scan,here,birch);
        e.watch(p.corner);
        e.watch(p.end);
        Walker walker=birch ? new Walker(e,p.start,0) : null;
        Villager child=birch ? null : child(e,p.start);
        String call=birch ? "minecraft:block.wood.break" : "minecraft:entity.villager.hurt";
        double[] frame=new double[5];
        Blood.wood_walk(route,0,frame);
        if (birch) {
            if (!walker.face(p.start,here.toVector().subtract(p.start.toVector()),0,0)) return false;
        } else Scene.face(child,e.player.getEyeLocation());
        e.sound(p.start,call,(float)frame[1]);
        return e.run((int)frame[0],tick->{
            int action=Blood.wood_walk(route,tick,frame);
            switch (action) {
                case 1,2 -> {
                    if (action==2) e.sound(p.start,call,(float)frame[1]);
                    if (birch) return walker.face(p.start,e.player.getLocation().toVector()
                            .subtract(p.start.toVector()),0,(int)frame[4]);
                    Scene.face(child,e.player.getEyeLocation());
                }
                case 3,4,5,6 -> {
                    Location from=action<=4 ? p.start : p.corner;
                    Location to=action<=4 ? p.corner : p.end;
                    Vector delta=to.toVector().subtract(from.toVector());
                    Location next=from.clone().add(delta.clone().multiply(frame[2]));
                    if (!Scene.floor(next,scan.height)) return false;
                    if (birch) {
                        if (!walker.face(next,e.player.getLocation().toVector().subtract(next.toVector()),
                                frame[3],(int)frame[4])) return false;
                    } else if (!child.teleport(next.setDirection(delta))) return false;
                    if (action==4 || action==6) e.sound(next,"minecraft:block.grass.step",(float)frame[1]);
                }
                case 7 -> {
                    if (!Scene.floor(p.start,scan.height)) return false;
                    e.retire(child);
                    Zombie zombie=e.spawn(p.start,Zombie.class,Zombie::setAdult);
                    Scene.face(zombie,e.player.getEyeLocation());
                    e.sound(p.start,"minecraft:entity.zombie.ambient",(float)frame[1]);
                }
            }
            return true;
        });
    }

    static boolean besideTree(Location at, int radius) {
        if (radius==0) return true;
        for (int x=-radius;x<=radius;x++) for (int z=-radius;z<=radius;z++) {
            Location pos=at.clone().add(x,1,z);
            if (Scene.loaded(pos) && Tag.LOGS.isTagged(pos.getBlock().getType())) return true;
        }
        return false;
    }

    private static boolean clearing(Location at, int height, int treeRadius) {
        for (int x=-1;x<=1;x++) for (int z=0;z<=1;z++)
            if (!Scene.floor(at.clone().add(x,0,z),height)) return false;
        return besideTree(at,treeRadius);
    }

    static boolean camp(Encounter e, int route, boolean force, Chapter chapter) {
        Location player=e.player.getLocation();
        Location origin=chapter==null ? null : chapter.origin;
        double[] site=new double[7];
        int plan=Blood.wood_site(route,force,origin==null ? -1 : origin.distanceSquared(player),site);
        if (plan==0) return false;
        Location spot;
        if (plan==2 && clearing(origin,(int)site[2],0)) {
            if (!Scene.looking(e.player,origin.clone().add(0,site[4],0),site[5])) return false;
            spot=Scene.surface(origin.clone());
        } else {
            spot=Scene.spot(player,e.player.getEyeLocation(),site[0],site[1],(int)site[2],true,
                    at->clearing(at,(int)site[2],(int)site[3]));
        }
        if (spot==null) {
            if (chapter==null) return false;
            throw new Encounter.Unavailable("Look at a clear, level 3 by 2 area 6–13 blocks ahead.");
        }
        Location base=spot.getBlock().getLocation().add(-1,0,0);
        Location fire=Scene.surface(base.clone().add(2,0,0));
        e.watch(base.clone().add(0,0,1));
        e.watch(fire.clone().add(0,0,1));
        double[] bed=new double[6*11];
        int pieces=Blood.wood_bedroll(route!=CAMP,bed);
        double rollLift=Math.max(Scene.coverLift(base),Scene.coverLift(base.clone().add(0,0,1)));
        double stickLift=Scene.coverLift(base.clone().add(2,0,1));
        for (int row=0; row<pieces; row++) bed[row*11+5]+=row<4 ? rollLift : stickLift;
        if (!render(e,base,new BlockDisplay[6],pieces,bed,0)) return false;

        Campfire data=(Campfire)Material.CAMPFIRE.createBlockData();
        data.setLit(true);
        BlockDisplay flame=Displays.block(e,fire,data);
        flame.setBrightness(new Display.Brightness(15,10));
        Location smoke=fire.clone().add(.5,.55,.5);
        if (route==SMALL_CAMP) chapter.remember(spot);
        Villager visitor=route==RETURN ? child(e,spot) : null;
        if (visitor!=null) Scene.face(visitor,e.player.getEyeLocation());
        double[] state=new double[3];
        return e.run((int)site[6],tick->{
            int cues=Blood.wood_fire(tick,spot.distanceSquared(e.player.getLocation()),
                    player.getYaw(),visitor!=null,state);
            if (cues<0 || !flame.isValid()) return false;
            if ((cues&1)!=0) e.world.spawnParticle(Particle.CAMPFIRE_COSY_SMOKE,smoke,2,.08,.04,.08,.01);
            if ((cues&2)!=0) e.sound(smoke,"minecraft:block.campfire.crackle",.95f);
            if ((cues&4)!=0) {
                data.setLit(false);
                flame.setBlock(data);
                flame.setBrightness(null);
                e.sound(smoke,"minecraft:block.fire.extinguish",.7f);
                e.world.spawnParticle(Particle.LARGE_SMOKE,smoke,18,.2,.3,.2,.03);
            }
            if ((cues&8)!=0) {
                Location foot=spot.clone().add(state[1],0,state[2]);
                if (Scene.loaded(foot)) e.sound(foot,"minecraft:block.grass.step",1.3f);
            }
            if ((cues&16)!=0) Scene.face(visitor,e.player.getEyeLocation());
            if ((cues&32)!=0) e.sound(visitor.getLocation(),"minecraft:entity.villager.ambient",1.8f);
            return true;
        });
    }
}
