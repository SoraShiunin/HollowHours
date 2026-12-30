package net.safirey.hollowhours;

import java.util.*;
import java.util.function.Consumer;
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
    private static final BlockFace[] SIGN_FACES={BlockFace.EAST,BlockFace.WEST,BlockFace.SOUTH,BlockFace.NORTH};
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
            case MESSAGE -> sign(e,context,e.plugin.settings.sample(e.kind,"messages").split("[|]",4));
            case EXTRA_FOOTSTEPS -> pursuit(e,h,forced,pos->{});
            default -> false;
        };
    }

    private static boolean eerie(Encounter e,HollowHours.History h,boolean forced) {
        double[] sound=new double[2];
        if(!Blood.echo_eerie(forced,System.currentTimeMillis()-h.since,e.get("stationary-seconds"),Math.random(),sound)) return false;
        Vector behind=Scene.flat(e.player.getLocation()).rotateAroundY(sound[0]);
        Location at=e.player.getEyeLocation().subtract(behind.multiply(e.get("distance")));
        e.sound(at,e.plugin.settings.sample(e.kind,"sounds"),(float)sound[1]);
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
        double distance=h.mined!=null && h.mined.getWorld()==e.world ? h.mined.distanceSquared(eye) : -1;
        double[] plan=new double[3];
        int source=Blood.echo_miner_plan(forced,h.sinceDig(e.plugin.now()),distance,plan);
        if(source==0) return false;
        Block wall=closest(source==1?h.mined:eye,plan[0],Scene::stone);
        if(wall==null) return false;
        Location point=Scene.center(wall);
        Vector direction=point.toVector().subtract(eye.toVector());
        if(direction.lengthSquared()>.01) point.add(direction.normalize().multiply(plan[1]));
        int[] state=new int[2];
        int echo=e.ticks("echo-seconds");
        return e.run(e.ticks("duration"),t->{
            boolean running=Blood.echo_miner_tick(t,h.sinceDig(e.plugin.now()),echo,state);
            if(state[1]!=0) e.sound(point,state[1]==2?"minecraft:block.stone.break":"minecraft:block.stone.hit",(float)plan[2]);
            return running;
        });
    }

    /** Reuse one small page even at the maximum configurable search radius. */
    private static final class StoneFaces {
        private final Location eye;
        private final Vector direction;
        private final Block[] blocks=new Block[64];
        private final double[] page=new double[2*blocks.length];
        private int count;
        private double best=-2;
        private Block chosen;
        private BlockFace normal;

        StoneFaces(Location eye) {
            this.eye=eye;
            direction=eye.getDirection();
        }
        void add(Block b) {
            if(!Scene.stone(b)) return;
            Vector to=Scene.center(b).toVector().subtract(eye.toVector());
            page[2*count]=to.length();
            page[2*count+1]=to.dot(direction);
            blocks[count++]=b;
            if(count==blocks.length) resolve();
        }
        void resolve() {
            if(count==0) return;
            int candidates=Blood.echo_rank(count,best,page);
            count=0;
            for(int i=0;i<candidates;i++) {
                Block b=blocks[(int)page[2*i+1]];
                Vector to=Scene.center(b).toVector().subtract(eye.toVector());
                RayTraceResult hit=Scene.ray(eye,to,to.length()+.01);
                if(hit==null || !b.equals(hit.getHitBlock()) || hit.getHitBlockFace()==null) continue;
                best=page[2*i];
                chosen=b;
                normal=hit.getHitBlockFace();
                break;
            }
        }
    }

    private static boolean cracks(Encounter e) {
        Location eye=e.player.getEyeLocation();
        StoneFaces faces=new StoneFaces(eye);
        Scene.nearby(eye,e.get("radius"),faces::add);
        faces.resolve();
        Block b=faces.chosen;
        if(b==null) return false;
        BlockFace side=faces.normal;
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
        BlockDisplay[] claw=new BlockDisplay[6];
        double[] frame=new double[4+10*claw.length];
        Location center=Scene.center(b);
        return e.run(length,t->{
            if(!Blood.echo_crack_tick(t,length,b.getType()==start,side.getModX(),side.getModY(),side.getModZ(),frame)) return false;
            if(frame[0]>0) {
                for(Player p:e.world.getPlayers()) if(p.getLocation().distanceSquared(pos)<=frame[2]) {
                    p.sendBlockDamage(pos,(float)frame[0],id);
                    viewers.add(p.getUniqueId());
                }
                e.sound(center,"minecraft:block.stone.hit",(float)frame[1]);
            }
            if(frame[3]>=0) for(int i=0;i<claw.length;i++) {
                int k=4+10*i;
                boolean create=claw[i]==null;
                if(create) claw[i]=Displays.block(e,center,i%2==0?Material.POLISHED_BLACKSTONE:Material.BONE_BLOCK);
                Displays.part(claw[i],frame,k,create?0:(int)frame[3]);
            }
            return true;
        });
    }

    private static boolean glass(Material m) {
        return m==Material.GLASS || m==Material.GLASS_PANE || m.name().endsWith("_STAINED_GLASS")
                || m.name().endsWith("_STAINED_GLASS_PANE");
    }
    private static boolean window(Encounter e,boolean forced) {
        double offset=Blood.echo_window(forced,Scene.night(e.world));
        if(offset==0) return false;
        Location eye=e.player.getEyeLocation();
        RayTraceResult ray=Scene.ray(eye,eye.getDirection(),e.get("radius"));
        if(ray==null || ray.getHitBlock()==null || ray.getHitBlockFace()==null || !glass(ray.getHitBlock().getType()))
            throw new Encounter.Unavailable("The Window needs the player to look at clear or stained glass.");
        Block pane=ray.getHitBlock();
        Location face=Scene.center(pane).add(ray.getHitBlockFace().getOppositeFace().getDirection());
        if(!Scene.loaded(face)) return false;
        Block other=face.getBlock();
        if(!Scene.open(other)) return false;
        Location base=face.clone().subtract(0,offset,0);
        if(!Scene.loaded(base)) return false;
        base.setDirection(e.player.getEyeLocation().toVector().subtract(face.toVector()));
        e.spawn(base,ArmorStand.class,a->{
            a.setVisible(false); a.setMarker(true); a.setBasePlate(false);
            a.getEquipment().setHelmet(new ItemStack(Material.SKELETON_SKULL));
        });
        e.watch(pane.getLocation());
        double min=e.get("vanish-distance");
        return e.run(e.ticks("duration"),t->Blood.echo_window_visible(glass(pane.getType()),Scene.open(other),
                e.player.getEyeLocation().distanceSquared(face),min));
    }
    private static boolean closedDoor(Block b) {
        return Tag.WOODEN_DOORS.isTagged(b.getType()) && b.getBlockData() instanceof Door d && !d.isOpen();
    }
    private static boolean knocks(Encounter e,Location context) {
        int delay=e.ticks("delay-seconds");
        double[] sound=new double[3];
        int length=Blood.echo_knock(0,delay,true,sound);
        Block door=context==null?closest(e.player.getLocation(),sound[2],Hauntings::closedDoor):context.getBlock();
        if(door==null || !closedDoor(door)) throw new Encounter.Unavailable("No closed wooden door nearby.");
        Location point=Scene.center(door);
        e.watch(point);
        return e.run(length,t->{
            if(Blood.echo_knock(t,delay,closedDoor(door),sound)==0) return false;
            if(sound[0]>0) {
                e.sound(point,"minecraft:entity.zombie.attack_wooden_door",(float)sound[0]);
                e.sound(point,"minecraft:block.wood.hit",(float)sound[1]);
            }
            return true;
        });
    }

    static boolean sign(Encounter e,Location context,String... parts) {
        Player p=e.player;
        double[] plan=new double[4];
        if(!Blood.echo_sign_search(parts.length,plan)) return false;
        Block bed=context==null?closest(p.getLocation(),plan[0],b->Tag.BEDS.isTagged(b.getType())):context.getBlock();
        if(bed==null || !Tag.BEDS.isTagged(bed.getType())) throw new Encounter.Unavailable("The Message needs a bed nearby.");
        Location eye=p.getEyeLocation();
        Location player=p.getLocation();
        Block spot=closest(Scene.center(bed),plan[1],b->b.getY()==bed.getY() && Scene.open(b)
                && Scene.solid(b.getRelative(BlockFace.DOWN))
                && player.distanceSquared(Scene.center(b))>plan[2] && Scene.sight(eye,Scene.center(b)));
        if(spot==null) return false;
        Sign sign=(Sign)Material.OAK_SIGN.createBlockData();
        Vector delta=eye.toVector().subtract(Scene.center(spot).toVector());
        sign.setRotation(SIGN_FACES[Blood.echo_sign_face(delta.getX(),delta.getZ())]);
        if(!sign.isSupported(spot)) return false;
        Location at=spot.getLocation();
        e.watch(at);
        e.watch(bed.getLocation());

        String[] lines={"","","",""};
        System.arraycopy(parts,0,lines,(int)plan[3],parts.length);
        e.cleanup.add(()->{
            if(p.isOnline() && p.getWorld()==e.world && Scene.loaded(at)) {
                p.sendBlockChange(at,spot.getBlockData());
                if(spot.getState() instanceof TileState tile) p.sendBlockUpdate(at,tile);
            }
        });
        p.sendBlockChange(at,sign);
        p.sendSignChange(at,lines,DyeColor.BLACK);
        return e.run(e.ticks("duration"),t->Scene.open(spot) && Tag.BEDS.isTagged(bed.getType()));
    }
    static boolean pursuit(Encounter e,HollowHours.History h,boolean forced,Consumer<Location> onStep) {
        int length=e.ticks("duration");
        double distance=e.get("distance");
        double[] state=new double[3];
        if(!Blood.echo_footstep(0,length,forced,h.sinceWalk(e.plugin.now()),distance,state)) return false;
        Location start=e.player.getLocation();
        Vector back=Scene.flat(start).multiply(-1);
        return e.run(length,t->{
            boolean running=Blood.echo_footstep(t,length,forced,h.sinceWalk(e.plugin.now()),distance,state);
            if(state[1]==0) return running;
            Location pos=e.player.getLocation().add(back.clone().multiply(state[1]));
            pos.setYaw(start.getYaw());
            Location floor=pos.clone().subtract(0,.1,0);
            Sound sound=Scene.loaded(floor) && !floor.getBlock().getType().isAir()
                    ? floor.getBlock().getBlockData().getSoundGroup().getStepSound():Sound.BLOCK_STONE_STEP;
            e.world.playSound(pos,sound,SoundCategory.AMBIENT,(float)e.get("volume"),(float)state[2]);
            onStep.accept(pos);
            return running;
        });
    }
}
