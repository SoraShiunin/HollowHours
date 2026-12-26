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
        boolean sleeper=e.kind==Scare.OCCUPIED_BED;
        if(sleeper && !force && !Scene.night(e.world)) return false;
        Location eye=e.player.getEyeLocation();
        Block[] nearest={null};
        double[] best={Double.POSITIVE_INFINITY};
        Scene.nearby(eye,7,b->{
            if(sleeper ? !Tag.BEDS.isTagged(b.getType()) : b.getType()!=Material.CHEST) return;
            Location top=Scene.center(b).add(0,.5,0);
            double distance=top.distanceSquared(eye);
            if(distance>=best[0] || reserved.contains(b.getLocation()) || !Scene.loaded(top)
                    || !top.getBlock().getType().isAir() || !Scene.looking(e.player,top,force ? -2 : .52)) return;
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
        return sleeper ? sleep(e,chosen) : rummage(e,chosen);
    }

    private static boolean freeBed(Block head) {
        if(!(head.getBlockData() instanceof Bed bed) || bed.getPart()!=Bed.Part.HEAD || bed.isOccupied()) return false;
        Location foot=head.getLocation().add(bed.getFacing().getOppositeFace().getDirection());
        return Scene.loaded(foot) && foot.getBlock().getType()==head.getType()
                && foot.getBlock().getRelative(BlockFace.UP).getType().isAir();
    }

    private static boolean sleep(Encounter e,Block head) {
        Bed bed=(Bed)head.getBlockData();
        BlockFace direction=bed.getFacing();
        e.watch(head.getLocation().add(direction.getOppositeFace().getDirection()));
        Location pillow=Scene.center(head).add(0,.19,0);
        // A sleeping mannequin has no bed binding. Supply the bed's renderer yaw directly.
        pillow.setYaw(switch(direction) {
            case SOUTH -> 90f;
            case EAST -> 180f;
            case NORTH -> 270f;
            default -> 0f;
        });
        e.spawn(pillow,Mannequin.class,m->{
            m.setPlayerProfile(e.player.getPlayerProfile());
            m.setHideDescription(true);
            m.setImmovable(true);
            m.setPose(Pose.SLEEPING);
        });
        e.sound(pillow,"minecraft:entity.fox.sleep",.65f);
        return e.run(65,t->{
            if(!head.getBlockData().equals(bed) || !freeBed(head)) return false;
            if(t>=65 || (t>15 && e.player.getLocation().distanceSquared(pillow)<2.25)) {
                e.sound(pillow,"minecraft:block.wool.break",.6f);
                return false;
            }
            return true;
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

    private static boolean rummage(Encounter e,Block block) {
        Chest chest=(Chest)block.getState();
        Location at=Scene.center(block);
        e.cleanup.add(()->{
            if(Scene.loaded(at) && block.getType()==Material.CHEST) chest.close();
        });
        chest.open();
        e.sound(at,"minecraft:block.chest.open",.55f);
        return e.run(52,t->{
            if(!freeChest(block)) return false;
            if(t==15 || t==24 || t==28 || t==37)
                e.sound(at,"minecraft:item.bundle.insert",.7f+t*.012f);
            if(t==52) e.sound(at,"minecraft:block.chest.close",1.3f);
            return true;
        });
    }
}
