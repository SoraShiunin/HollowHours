package net.safirey.hollowhours;

import java.util.HashSet;
import java.util.Set;
import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.Chest;
import org.bukkit.block.data.type.Bed;
import org.bukkit.entity.Mannequin;
import org.bukkit.entity.Pose;

final class Home {
    private static final Set<Location> reserved=new HashSet<>();
    private Home() {}

    static boolean start(Encounter e,boolean force) {
        // Scan radius, minimum gaze alignment, cue pitch and pillow lift.
        double[] plan=new double[4];
        int limit=Blood.home_room(e.kind.ordinal(),force,Scene.night(e.world),plan);
        if(limit==0) return false;
        boolean sleeper=e.kind==Scare.OCCUPIED_BED;
        Location eye=e.player.getEyeLocation();
        Block[] nearest={null};
        double[] best={Double.POSITIVE_INFINITY};
        Scene.nearby(eye,plan[0],b->{
            if(sleeper ? !Tag.BEDS.isTagged(b.getType()) : b.getType()!=Material.CHEST) return;
            Location top=Scene.center(b).add(0,.5,0);
            double distance=top.distanceSquared(eye);
            boolean clear=Scene.loaded(top) && Scene.open(top.getBlock());
            if(!Blood.home_candidate(distance,best[0],reserved.contains(b.getLocation()),clear)
                    || !Scene.looking(e.player,top,plan[1])) return;
            if(sleeper ? !freeBed(b) : !freeChest(b)) return;
            nearest[0]=b;
            best[0]=distance;
        });
        Block chosen=nearest[0];
        if(chosen==null) return false;
        Location key=chosen.getLocation();
        reserved.add(key);
        e.cleanup.add(()->reserved.remove(key));
        e.watch(key);
        return sleeper ? sleep(e,chosen,limit,plan) : rummage(e,chosen,limit,plan);
    }

    private static boolean freeBed(Block head) {
        if(!(head.getBlockData() instanceof Bed bed) || bed.getPart()!=Bed.Part.HEAD || bed.isOccupied()) return false;
        Location foot=head.getLocation().add(bed.getFacing().getOppositeFace().getDirection());
        return Scene.loaded(foot) && foot.getBlock().getType()==head.getType()
                && Scene.open(foot.getBlock().getRelative(BlockFace.UP));
    }

    private static boolean sleep(Encounter e,Block head,int limit,double[] plan) {
        Bed bed=(Bed)head.getBlockData();
        BlockFace direction=bed.getFacing();
        e.watch(head.getLocation().add(direction.getOppositeFace().getDirection()));
        Location pillow=Scene.center(head).add(0,plan[3],0);
        pillow.setYaw((float)Blood.home_pillow_yaw(direction.getModX(),direction.getModZ()));
        e.spawn(pillow,Mannequin.class,m->{
            m.setPlayerProfile(e.player.getPlayerProfile());
            m.setHideDescription(true);
            m.setImmovable(true);
            m.setPose(Pose.SLEEPING);
        });
        e.sound(pillow,"minecraft:entity.fox.sleep",(float)plan[2]);
        return e.run(limit,t->{
            boolean intact=head.getBlockData().equals(bed) && freeBed(head);
            int action=Blood.home_room_tick(e.kind.ordinal(),t,limit,intact,
                    e.player.getLocation().distanceSquared(pillow),plan);
            if(action==2) e.sound(pillow,"minecraft:block.wool.break",(float)plan[2]);
            return action==1;
        });
    }

    // Skip trapped chests, double chests and unopened loot tables.
    private static boolean freeChest(Block b) {
        return b.getType()==Material.CHEST
                && b.getBlockData() instanceof org.bukkit.block.data.type.Chest data
                && data.getType()==org.bukkit.block.data.type.Chest.Type.SINGLE
                && b.getState() instanceof Chest chest && chest.getLootTable()==null
                && chest.getBlockInventory().getViewers().isEmpty();
    }

    private static boolean rummage(Encounter e,Block block,int limit,double[] plan) {
        Chest chest=(Chest)block.getState();
        Location at=Scene.center(block);
        e.cleanup.add(()->{
            if(Scene.loaded(at) && block.getType()==Material.CHEST) chest.close();
        });
        chest.open();
        e.sound(at,"minecraft:block.chest.open",(float)plan[2]);
        return e.run(limit,t->{
            switch(Blood.home_room_tick(e.kind.ordinal(),t,limit,freeChest(block),0,plan)) {
                case 0 -> { return false; }
                case 3 -> e.sound(at,"minecraft:item.bundle.insert",(float)plan[2]);
                case 4 -> e.sound(at,"minecraft:block.chest.close",(float)plan[2]);
            }
            return true;
        });
    }
}
