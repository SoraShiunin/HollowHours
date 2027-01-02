package net.safirey.hollowhours;

import java.util.Arrays;
import java.util.concurrent.ThreadLocalRandom;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.util.Vector;

/** Live terrain observations and display handles for the five moving Walker scenes. */
final class Walkers {
    private static final int ROW = 13;
    private static final Sound[] CUES = {
            null, Sound.BLOCK_WOOD_STEP, Sound.BLOCK_WOOD_BREAK, Sound.ENTITY_CREAKING_TWITCH,
            Sound.ENTITY_CREAKING_SWAY, Sound.BLOCK_GRASS_STEP, Sound.BLOCK_MANGROVE_ROOTS_STEP,
            Sound.ENTITY_CREAKING_FREEZE
    };
    private final Encounter e;
    private final Location anchor, target;
    private final Location[] lane;
    private final int height;
    private final double[] memory;
    private final Figure[] figures = new Figure[3];
    private final double[] frame = new double[ROW * figures.length];
    private final float volume;

    private Walkers(Encounter e, Location anchor, Location target, Location[] lane, int height, double[] memory) {
        this.e=e;
        this.anchor=anchor;
        this.target=target;
        this.lane=lane;
        this.height=height;
        this.memory=memory;
        volume=(float)e.get("volume");
        for (Location point:lane) e.watch(point);
    }

    static boolean start(Encounter e, boolean forced) {
        Location here=e.player.getLocation();
        Location eye=e.player.getEyeLocation();
        double[] sites=new double[56];
        int n=Blood.walker_sites(e.kind.ordinal(),forced,Wild.environment(e),here.getYaw(),
                ThreadLocalRandom.current().nextInt(1,Integer.MAX_VALUE),sites);
        if(n==0) return false;
        int lifetime=(int)sites[0], radius=(int)sites[1], height=(int)sites[2], tolerance=(int)sites[3];
        int[] cells=new int[128];
        double[] memory=new double[12];
        for (int i=0;i<n;i++) {
            Location guess=here.clone().add(sites[8+2*i],0,sites[9+2*i]);
            Location at=Scene.ground(guess,height,tolerance,Scene::clearFloor);
            if (at==null) continue;
            Location focus=at.clone().add(0,sites[4]+Scene.coverLift(at),0);
            if (!Scene.looking(e.player,focus,sites[5]) || !Wild.besideTree(at,radius)) continue;
            int count=Blood.walker_lane(e.kind.ordinal(),here.getX()-at.getX(),here.getZ()-at.getZ(),
                    sites[6],memory,cells);
            if (count<=0) continue;
            if (sites[7]>0) {
                Vector side=new Vector(memory[1]*sites[7],0,-memory[0]*sites[7]);
                if (!Scene.sight(eye,focus.clone().add(side)) || !Scene.sight(eye,focus.clone().subtract(side))) continue;
            }
            Location[] lane=new Location[count];
            int j=0;
            for (;j<count;j++) {
                Location cell=at.clone().add(cells[2*j],0,cells[2*j+1]);
                if (!Scene.clearFloor(cell,height)) break;
                lane[j]=cell;
            }
            if (j<count) continue;
            Walkers scene=new Walkers(e,at,focus,lane,height,memory);
            return scene.advance(0) && e.run(lifetime,scene::advance);
        }
        if (!forced) return false;
        throw new Encounter.Unavailable("Look straight across level ground with three blocks of headroom. "
                +"Leave about 12 blocks ahead and five clear blocks on each side.");
    }

    private boolean advance(int tick) {
        if (tick>0) for (Location point:lane) if (!Scene.clearFloor(point,height)) return false;
        Location feet=e.player.getLocation();
        Location eye=e.player.getEyeLocation();
        Vector aim=target.toVector().subtract(eye.toVector());
        double alignment=aim.lengthSquared()>0 ? eye.getDirection().dot(aim.normalize()) : 1;
        double x=feet.getX()-anchor.getX(), y=feet.getY()-anchor.getY(), z=feet.getZ()-anchor.getZ();
        int mask=Blood.walker_tick(e.kind.ordinal(),tick,x,y,z,alignment,memory,frame);
        if (mask==0 && tick>0 && Apparitions.observerStayed(x,y,z,memory)) e.finishedReveal=true;
        if (mask<=0) return false;
        for (int i=0;i<figures.length;i++) {
            if ((mask & (1<<i))==0) {
                if (figures[i]!=null) {
                    e.unstageFighter(i);
                    for (BlockDisplay part:figures[i].parts) e.retireProp(part);
                    figures[i]=null;
                }
                continue;
            }
            int k=i*ROW;
            if (figures[i]==null) figures[i]=new Figure();
            Location root=anchor.clone().add(frame[k],0,frame[k+1]);
            if (!Scene.loaded(root)) return false;
            double lift=Scene.coverLift(root);
            if (!figures[i].apply(k,lift)) return false;
            if (!figures[i].stage(i,root.add(0,lift,0),frame[k+2])) return false;
            int cue=(int)frame[k+9];
            if (cue!=0) {
                Location source=anchor.clone().add(frame[k],0,frame[k+1]);
                e.world.playSound(source,CUES[cue],SoundCategory.AMBIENT,
                        volume*(float)frame[k+11],(float)frame[k+10]);
            }
        }
        return true;
    }

    private final class Figure {
        private final BlockDisplay[] parts=new BlockDisplay[16];
        private final double[] lastInput=new double[9];
        private double[] previous=new double[parts.length*11], pose=new double[previous.length];
        private double lastLift, stagedYaw;
        private Location staged;

        // Blood can advance the feet between two interpolated display frames.
        // Only a new position or turn needs to move the actual target.
        boolean stage(int index, Location feet, double yaw) {
            if (feet.equals(staged) && stagedYaw==yaw) return true;
            if (!e.stageFighter(Scare.BIRCH_WALKER,index,feet,yaw)) return false;
            staged=feet;
            stagedYaw=yaw;
            return true;
        }

        boolean apply(int k, double lift) {
            boolean fresh=parts[0]==null;
            int ticks=fresh ? 0 : (int)frame[k+12];
            if (ticks<0) return true;
            if (!fresh && lift==lastLift && Arrays.equals(lastInput,0,9,frame,k,k+9)) return true;
            int count=Blood.walker_pose(frame[k],frame[k+1],frame[k+2],frame[k+3],frame[k+4],
                    frame[k+5],frame[k+6],frame[k+7],frame[k+8],pose);
            if (count!=parts.length) return false;
            if (lift!=0) for (int row=0; row<count; row++) pose[11*row+5]+=lift;
            if (!Wild.render(e,anchor,parts,count,pose,ticks,previous)) return false;
            lastLift=lift;
            System.arraycopy(frame,k,lastInput,0,9);
            double[] swap=previous;
            previous=pose;
            pose=swap;
            return true;
        }
    }
}
