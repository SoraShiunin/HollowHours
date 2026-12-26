package net.safirey.hollowhours;

import java.util.*;
import java.util.function.Predicate;
import org.bukkit.*;
import org.bukkit.block.*;
import org.bukkit.block.data.type.Door;
import org.bukkit.block.data.type.Sign;
import org.bukkit.entity.*;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;

final class Hauntings {
    private static int animationId=-10000;
    private Hauntings() {}
    static boolean start(Encounter e,boolean forced,Location context) {
        HollowHours.History h=e.plugin.history(e.player);
        return switch(e.kind) {
            case CREEPY_SOUNDS -> eerie(e,h,forced);
            case OTHER_MINER -> miner(e,h,forced);
            case SOMETHING_WANTS_OUT -> cracks(e);
            case WINDOW -> window(e,forced);
            case UNINVITED_GUEST -> knocks(e,context);
            case MESSAGE -> sign(e,context);
            case EXTRA_FOOTSTEPS -> pursuit(e,h,forced);
            default -> false;
        };
    }

    private static boolean eerie(Encounter e,HollowHours.History h,boolean forced) {
        if(!forced && System.currentTimeMillis()-h.since<1000*e.get("stationary-seconds")) return false;
        Vector behind=Scene.flat(e.player.getLocation()).rotateAroundY(Math.random()*1.8-.9);
        Location at=e.player.getEyeLocation().subtract(behind.multiply(e.get("distance")));
        e.sound(at,e.plugin.settings.sample(e.kind,"sounds"),.83f);
        return e.run(1,t->false);
    }

    private static Block closest(Location at,double radius,Predicate<Block> match) {
        Block[] best={null};
        double[] limit={Double.MAX_VALUE};
        Scene.nearby(at,radius,b->{
            if(!match.test(b)) return;
            double d=at.distanceSquared(Scene.center(b));
            if(d<limit[0]) {limit[0]=d;best[0]=b;}
        });
        return best[0];
    }
    private static boolean miner(Encounter e,HollowHours.History h,boolean forced) {
        Location eye=e.player.getEyeLocation();
        boolean mining=h.mined!=null && h.mined.getWorld()==e.world && e.plugin.now()-h.digging<=60
                && h.mined.distanceSquared(eye)<64;
        if(!forced && !mining) return false;
        Block wall=mining?closest(h.mined,2.1,Scene::stone):closest(eye,6,Scene::stone);
        if(wall==null) return false;
        Location point=Scene.center(wall);
        Vector direction=point.toVector().subtract(eye.toVector());
        if(direction.lengthSquared()>.01) point.add(direction.normalize().multiply(2.4));
        int[] last={0};
        int echo=e.ticks("echo-seconds");
        return e.run(e.ticks("duration"),t->{
            if(h.digging==e.plugin.now() || h.digging==e.plugin.now()-1) last[0]=t;
            if(t%7==1) e.sound(point,t%28==22?"minecraft:block.stone.break":"minecraft:block.stone.hit",.78f);
            return t-last[0]<echo;
        });
    }

    private static boolean cracks(Encounter e) {
        Location eye=e.player.getEyeLocation();
        double radius=e.get("radius");
        Block[] chosen={null};
        double[] best={-2};
        Scene.nearby(eye,radius,b->{
            if(!Scene.stone(b)) return;
            Vector to=Scene.center(b).toVector().subtract(eye.toVector());
            double len=to.length();
            if(len<.1) return;
            to.normalize();
            double score=to.dot(eye.getDirection())-.025*len;
            if(score<.24 || score<=best[0]) return;
            RayTraceResult hit=e.world.rayTraceBlocks(eye,to,len+.01,FluidCollisionMode.NEVER,true);
            if(hit!=null && b.equals(hit.getHitBlock())) { chosen[0]=b;best[0]=score; }
        });
        if(chosen[0]==null) return false;
        Block b=chosen[0];
        Material start=b.getType();
        Location pos=b.getLocation();
        e.watch(pos);
        int id=animationId--;
        Set<UUID> viewers=new HashSet<>();
        e.cleanup.add(()->{
            for(UUID uid:viewers) {
                Player p=Bukkit.getPlayer(uid);
                if(p!=null && p.getWorld()==e.world) p.sendBlockDamage(pos,0f,id);
            }
        });
        int length=e.ticks("duration");
        return e.run(length,t->{
            if(b.getType()!=start) return false;
            if(t==1 || t%Math.max(1,length/10)==0) {
                for(Player p:e.world.getPlayers()) if(p.getLocation().distanceSquared(pos)<=32*32) {
                    p.sendBlockDamage(pos,Math.min(.97f,(float)t/length+.04f),id);
                    viewers.add(p.getUniqueId());
                }
                e.sound(Scene.center(b),"minecraft:block.stone.hit",.7f+.4f*t/length);
            }
            return true;
        });
    }

    private static boolean glass(Material m) {
        return m==Material.GLASS || m==Material.GLASS_PANE || m.name().endsWith("_STAINED_GLASS")
                || m.name().endsWith("_STAINED_GLASS_PANE");
    }
    private static boolean window(Encounter e,boolean forced) {
        if(!forced && !Scene.night(e.world)) return false;
        RayTraceResult ray=e.player.rayTraceBlocks(e.get("radius"),FluidCollisionMode.NEVER);
        if(ray==null || ray.getHitBlock()==null || ray.getHitBlockFace()==null || !glass(ray.getHitBlock().getType()))
            throw new Encounter.Unavailable("The Window needs the player to look at clear or stained glass.");
        Block pane=ray.getHitBlock();
        Block other=pane.getRelative(ray.getHitBlockFace().getOppositeFace());
        Location face=Scene.center(other);
        if(!Scene.loaded(face) || !other.getType().isAir()) return false;
        Location base=face.clone().subtract(0,1.77,0);
        if(!Scene.loaded(base)) return false;
        base.setDirection(e.player.getEyeLocation().toVector().subtract(face.toVector()));
        e.spawn(base,ArmorStand.class,a->{
            a.setVisible(false); a.setMarker(true); a.setBasePlate(false);
            a.getEquipment().setHelmet(new ItemStack(Material.SKELETON_SKULL));
        });
        e.watch(pane.getLocation());
        double min=e.get("vanish-distance");
        return e.run(e.ticks("duration"),t->glass(pane.getType()) && other.getType().isAir()
                && e.player.getEyeLocation().distanceSquared(face)>min*min);
    }
    private static boolean closedDoor(Block b) {
        return Tag.WOODEN_DOORS.isTagged(b.getType()) && b.getBlockData() instanceof Door d && !d.isOpen();
    }
    private static boolean knocks(Encounter e,Location context) {
        Block door=context==null?closest(e.player.getLocation(),6,Hauntings::closedDoor):context.getBlock();
        if(door==null || !closedDoor(door)) throw new Encounter.Unavailable("No closed wooden door nearby.");
        Location point=Scene.center(door);
        e.watch(point);
        int delay=e.ticks("delay-seconds");
        return e.run(delay+16,t->{
            if(!closedDoor(door)) return false;
            if(t==delay || t==delay+6 || t==delay+13) {
                e.sound(point,"minecraft:entity.zombie.attack_wooden_door",.88f);
                e.sound(point,"minecraft:block.wood.hit",.55f);
            }
            return true;
        });
    }

    private static boolean sign(Encounter e,Location context) {
        Player p=e.player;
        Block bed=context==null?closest(p.getLocation(),5,b->Tag.BEDS.isTagged(b.getType())):context.getBlock();
        if(bed==null || !Tag.BEDS.isTagged(bed.getType())) throw new Encounter.Unavailable("The Message needs a bed nearby.");
        Location eye=p.getEyeLocation();
        Block spot=closest(Scene.center(bed),2.7,b->b.getY()==bed.getY() && b.getType().isAir()
                && b.getRelative(BlockFace.DOWN).getType().isSolid()
                && p.getLocation().distanceSquared(Scene.center(b))>1.3
                && Scene.sight(eye,Scene.center(b)));
        if(spot==null) return false;
        Sign sign=(Sign)Material.OAK_SIGN.createBlockData();
        Vector delta=eye.toVector().subtract(Scene.center(spot).toVector());
        sign.setRotation(Math.abs(delta.getX())>Math.abs(delta.getZ())
                ?(delta.getX()>0?BlockFace.EAST:BlockFace.WEST):(delta.getZ()>0?BlockFace.SOUTH:BlockFace.NORTH));
        if(!sign.isSupported(spot)) return false;
        Location at=spot.getLocation();
        e.watch(at);
        String[] parts=e.plugin.settings.sample(e.kind,"messages").split("[|]",4);
        String[] lines={"","","",""};
        System.arraycopy(parts,0,lines,(4-parts.length)/2,parts.length);
        e.cleanup.add(()->{
            if(p.isOnline() && p.getWorld()==e.world && Scene.loaded(at)) {
                p.sendBlockChange(at,spot.getBlockData());
                if(spot.getState() instanceof TileState tile) p.sendBlockUpdate(at,tile);
            }
        });
        p.sendBlockChange(at,sign);
        p.sendSignChange(at,lines,DyeColor.BLACK);
        return e.run(e.ticks("duration"),t->spot.getType().isAir() && Tag.BEDS.isTagged(bed.getType()));
    }
    private static boolean pursuit(Encounter e,HollowHours.History h,boolean forced) {
        if(!forced && e.plugin.now()-h.walking>6) return false;
        int length=e.ticks("duration");
        Vector back=Scene.flat(e.player.getLocation()).multiply(-1);
        int[] stop={-1};
        return e.run(length,t->{
            if(t%4!=1) return true;
            if(!forced && stop[0]<0 && e.plugin.now()-h.walking>6) stop[0]=t;
            double left=Math.max(0,1-(double)(t+3)/length);
            if(stop[0]>=0) left=Math.min(left,Math.max(0,1-(t-stop[0])/12.0));
            Location pos=e.player.getLocation().add(back.clone().multiply(.7+e.get("distance")*left));
            Location floor=pos.clone().subtract(0,.1,0);
            Sound sound=Scene.loaded(floor) && !floor.getBlock().getType().isAir()
                    ? floor.getBlock().getBlockData().getSoundGroup().getStepSound():Sound.BLOCK_STONE_STEP;
            e.world.playSound(pos,sound,SoundCategory.AMBIENT,(float)e.get("volume"),t%8==1?1.18f:1.04f);
            return left>0;
        });
    }
}
