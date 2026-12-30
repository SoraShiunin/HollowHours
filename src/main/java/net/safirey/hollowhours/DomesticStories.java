package net.safirey.hollowhours;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.function.IntPredicate;
import org.bukkit.*;
import org.bukkit.block.data.Ageable;
import org.bukkit.block.data.type.Bed;
import org.bukkit.entity.*;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.Vector;

/** Spigot bindings for the chapter plans in blood/domestic.blood. */
final class DomesticStories {
    private DomesticStories() {}
    private enum BesideBed { DOUBLE, SCARECROW, DROWNED }

    static boolean start(Chapter c) {
        int[] message=new int[64];
        int action=Blood.home_chapter(c.story.ordinal(),c.stage,c.responseCode(),c.forced,
                Scene.night(c.e.world),message);
        if(action<0) return c.sign(new String(message,0,-action).split("\\|",-1));
        return switch(action) {
            case 1 -> c.base();
            case 2 -> {
                if(!c.base()) yield false;
                for(LivingEntity actor:c.e.entities)
                    if(actor instanceof Mannequin) c.remember(actor.getLocation().getBlock().getLocation());
                yield true;
            }
            case 3 -> window(c,true);
            case 4 -> besideBed(c,BesideBed.DOUBLE);
            case 5 -> window(c,false);
            case 6 -> besideBed(c,BesideBed.SCARECROW);
            case 7 -> wetSteps(c);
            case 8 -> rain(c.e);
            case 9 -> wetChest(c);
            case 10 -> besideBed(c,BesideBed.DROWNED);
            case 11 -> waiting(c);
            default -> false;
        };
    }

    private static Mannequin copy(Encounter e,Location at,boolean dressed) {
        return e.spawn(at,Mannequin.class,m->{
            m.setPlayerProfile(e.player.getPlayerProfile());
            m.setHideDescription(true);
            m.setImmovable(true);
            var from=e.player.getInventory();
            var gear=m.getEquipment();
            if(dressed) gear.setArmorContents(from.getArmorContents());
            gear.setItemInMainHand(from.getItemInMainHand().clone());
            gear.setItemInOffHand(from.getItemInOffHand().clone());
        });
    }

    // Reuse the window's line of sight, pane and disappearance checks.
    private static boolean window(Chapter c,boolean self) {
        if(!c.base()) return false;
        Encounter e=c.e;
        ArmorStand face=e.entities.stream().filter(ArmorStand.class::isInstance)
                .map(ArmorStand.class::cast).findFirst().orElseThrow();
        if(self) {
            Location at=face.getLocation().add(0,.15,0);
            e.retire(face);
            Mannequin actor=copy(e,at,false);
            Scene.face(actor,e.player.getEyeLocation());
        } else {
            face.getEquipment().setHelmet(new ItemStack(Material.CARVED_PUMPKIN));
        }
        return true;
    }

    private static Location bed(Chapter c,boolean walk) {
        Location player=c.e.player.getLocation();
        boolean loaded=c.origin!=null && Scene.loaded(c.origin);
        boolean woke=c.context!=null && Scene.loaded(c.context) && Tag.BEDS.isTagged(c.context.getBlock().getType());
        int radius=Blood.home_bed(walk,c.forced,c.origin!=null,loaded,loaded?player.distanceSquared(c.origin):0,
                loaded && Tag.BEDS.isTagged(c.origin.getBlock().getType()),woke);
        if(radius<0) throw new Encounter.Unavailable("Return to the bed where the double slept.");
        if(radius==0) return c.origin.getBlock().getLocation().add(.5,0,.5);
        ArrayList<Location> nearby=new ArrayList<>();
        Scene.nearby(woke?c.context:player,radius,b->{
            if(Tag.BEDS.isTagged(b.getType()) && b.getBlockData() instanceof Bed part
                    && part.getPart()==Bed.Part.HEAD && !part.isOccupied())
                nearby.add(b.getLocation().add(.5,0,.5));
        });
        return nearby.stream().min(Comparator.comparingDouble(player::distanceSquared))
                .orElseThrow(()->new Encounter.Unavailable("Stand near a free bed with clear ground beside it."));
    }

    // Blood requests floor and visibility samples, one tile at a time.
    private static boolean besideBed(Chapter c,BesideBed scene) {
        Encounter e=c.e;
        boolean walk=scene==BesideBed.DOUBLE;
        Location pillow=bed(c,walk);
        Location player=e.player.getLocation(),eye=e.player.getEyeLocation();
        int[] path=new int[7];
        int result=Blood.home_probe(walk,false,0,path);
        while(result<0) {
            Location tile=pillow.clone().add(path[0],0,path[1]);
            boolean clear=Scene.floor(tile,2) && Scene.sight(eye,tile.clone().add(0,walk?1.5:1.55,0));
            result=Blood.home_probe(walk,clear,tile.distanceSquared(player),path);
        }
        if(result==0) throw new Encounter.Unavailable(walk
            ?"Leave two adjacent, visible walking spaces beside the bed."
            :"Leave a visible two-block-high space beside the pillow.");
        e.watch(pillow);
        Location start=Scene.surface(pillow.clone().add(path[0],0,path[1]));
        if(result==1) return bedside(c,scene==BesideBed.SCARECROW,start);
        Location end=Scene.surface(pillow.clone().add(path[2],0,path[3]));
        return chores(c,start,end,result);
    }

    // The double never opens or changes real containers.
    private static boolean chores(Chapter c,Location from,Location to,int limit) {
        Encounter e=c.e;
        Vector route=to.toVector().subtract(from.toVector());
        from.setDirection(route);
        Mannequin actor=copy(e,from,true);
        Location work=to.clone().add(route.clone().normalize()).add(0,.5,0);
        Location home=from.clone().add(0,1,0);
        double[] pose=new double[3];
        int response=c.responseCode();
        return e.run(limit,t->{
            int action=Blood.home_chores(t,limit,response,pose);
            switch(action) {
                case 1 -> {
                    Location next=from.clone().add(route.clone().multiply(pose[0]));
                    next.setYaw(from.getYaw()+(float)pose[1]);
                    if(!Scene.floor(next,2) || !actor.teleport(next)) return false;
                    if(pose[2]>0) e.sound(next,"minecraft:block.wood.step",(float)pose[2]);
                }
                case 2,3 -> {
                    Scene.face(actor,work);
                    if(action==3) {
                        actor.swingMainHand();
                        e.sound(to,"minecraft:item.bundle.insert",.8f);
                    }
                }
                case 4 -> Scene.face(actor,home);
                case 5 -> Scene.face(actor,e.player.getEyeLocation());
                default -> { return false; }
            }
            return true;
        });
    }

    private static boolean bedside(Chapter c,boolean pumpkin,Location feet) {
        Encounter e=c.e;
        int response=c.responseCode();
        float startYaw=bearing(feet,e.player);
        double[] pose=new double[1];
        int limit=Blood.home_visitor(pumpkin,response,0,startYaw,startYaw,pose);
        feet.setYaw((float)pose[0]);
        if(!pumpkin) {
            Drowned visitor=e.spawn(feet,Drowned.class,Drowned::setAdult);
            e.sound(feet,"minecraft:entity.drowned.ambient_water",.63f);
            return e.run(limit,t->{
                Scene.face(visitor,e.player.getEyeLocation());
                if(Blood.home_visitor(false,response,t,startYaw,0,pose)==2)
                    e.world.spawnParticle(Particle.FALLING_WATER,visitor.getEyeLocation(),4,.25,.13,.25,0);
                return true;
            });
        }
        Creatures.Scarecrow figure=Creatures.figure(e,feet);
        return e.run(limit,t->{
            int cue=Blood.home_visitor(true,response,t,startYaw,bearing(feet,e.player),pose);
            if(!figure.turn((float)pose[0])) return false;
            if(cue==1) e.world.playSound(feet,"minecraft:block.wood.hit",SoundCategory.AMBIENT,.65f,.5f);
            return true;
        });
    }

    private static float bearing(Location from,Player player) {
        Vector to=player.getLocation().toVector().subtract(from.toVector()).setY(0);
        return to.lengthSquared()==0?from.getYaw():from.clone().setDirection(to).getYaw();
    }

    private static boolean wetSteps(Chapter c) {
        Encounter e=c.e;
        Location floor=e.player.getLocation().subtract(0,.2,0);
        if (Scene.coverLift(floor)>0) floor.subtract(0,1,0);
        if(!Blood.home_dry(c.forced,e.player.isInsideVehicle(),e.player.isInWater(),
                Scene.loaded(floor) && Scene.solid(floor.getBlock()))) return false;
        ArrayList<Print> prints=new ArrayList<>();
        int[] sequence={0};
        return Hauntings.pursuit(e,e.plugin.history(e.player),c.forced,at->{
            prints.removeIf(print->!print.advance(e));
            int index=sequence[0]++;
            if(!Scene.loaded(at)) return;
            e.sound(at,"minecraft:block.mud.step",.78f);
            e.world.spawnParticle(Particle.SPLASH,at,6,.16,.03,.16,.025);
            Print step=new Print(at,index);
            if(step.advance(e)) prints.add(step);
        });
    }

    /** Temporary heel and toe tiles. Only the displays' block data changes. */
    private static final class Print {
        final Location at;
        final int sequence;
        final Vector forward;
        final double[] pose=new double[12];
        int age;
        BlockDisplay heel,toe;

        Print(Location step,int sequence) {
            at=step.clone();
            at.setY(at.getBlockY());
            forward=Scene.flat(at);
            this.sequence=sequence;
        }

        boolean advance(Encounter e) {
            Ageable ice=(Ageable)Material.BRITTLE_ICE.createBlockData();
            int cracks=Blood.home_print(sequence,age++,ice.getMaximumAge(),forward.getX(),
                    forward.getZ(),at.getYaw(),pose);
            if(cracks<0 || (heel!=null && (!heel.isValid() || !toe.isValid()))
                    || !supported(pose[0],pose[1]) || !supported(pose[2],pose[3])) {
                if(heel!=null) {
                    e.retireProp(heel);
                    e.retireProp(toe);
                }
                return false;
            }
            ice.setAge(cracks);
            if(heel==null) {
                heel=Displays.block(e,at,ice);
                toe=Displays.block(e,at,ice);
            } else {
                heel.setBlock(ice);
                toe.setBlock(ice);
            }
            double heelY=pose[9]+Scene.coverLift(at.clone().add(pose[0],0,pose[1]));
            double toeY=pose[9]+Scene.coverLift(at.clone().add(pose[2],0,pose[3]));
            Displays.pose(heel,pose[0],heelY,pose[1],pose[4],pose[8],pose[5],pose[10],0,0,(int)pose[11]);
            Displays.pose(toe,pose[2],toeY,pose[3],pose[6],pose[8],pose[7],pose[10],0,0,(int)pose[11]);
            return true;
        }

        private boolean supported(double dx,double dz) {
            Location surface=at.clone().add(dx,0,dz),below=surface.clone().subtract(0,1,0);
            return Scene.loaded(surface) && Scene.loaded(below) && Scene.open(surface.getBlock())
                    && Scene.solid(below.getBlock()) && (below.getBlock().getType().isOccluding()
                    || below.getBlock().getType()==Material.SNOW);
        }
    }

    private static boolean wetChest(Chapter c) {
        if(!c.base()) return false;
        Encounter e=c.e;
        IntPredicate rummage=e.advance;
        return e.run(e.limit,t->{
            if(Blood.home_chest_voice(t)) e.sound(e.player.getLocation(),"minecraft:entity.drowned.ambient_water",.65f);
            return rummage.test(t);
        });
    }

    private static boolean rain(Encounter e) {
        Location drop=e.player.getEyeLocation();
        int limit, height=0;
        while(true) {
            var block=Scene.loaded(drop)?drop.getBlock():null;
            limit=Blood.home_roof(height,block!=null && Scene.open(block),block!=null && Scene.solid(block));
            if(limit>=0) break;
            drop.add(0,1,0);
            height++;
        }
        if(limit==0) throw new Encounter.Unavailable("Stand beneath a solid ceiling within seven blocks.");
        drop.setY(drop.getBlockY()-.06);
        e.watch(drop);
        return e.run(limit,t->{
            if(Blood.home_drip(t)) {
                e.world.spawnParticle(Particle.FALLING_WATER,drop,5,.32,0,.32,0);
                e.sound(drop,"minecraft:block.pointed_dripstone.drip_water",.8f);
            }
            return true;
        });
    }

    private static boolean waiting(Chapter c) {
        Encounter e=c.e;
        if(!(e.player.getVehicle() instanceof Boat boat))
            throw new Encounter.Unavailable("Sit alone in a regular boat with a free seat.");
        var occupants=boat.getPassengers();
        int gear=Blood.home_passenger(boat instanceof ChestBoat,occupants.size(),occupants.contains(e.player),
                c.responseCode());
        if(gear==0) throw new Encounter.Unavailable("Sit alone in a regular boat with a free seat.");
        Drowned rider=e.spawn(boat.getLocation(),Drowned.class,d->{
            d.setAdult();
            if(gear==2) d.getEquipment().setHelmet(e.head());
            if(gear==3) d.getEquipment().setItemInMainHand(new ItemStack(Material.OAK_BOAT));
        });
        if(!boat.addPassenger(rider)) return false;
        return e.run(e.ticks("duration"),t->{
            int action=Blood.home_rider(t,e.player.getVehicle()==boat,rider.getVehicle()==boat);
            if(action==0) return false;
            Scene.face(rider,e.player.getEyeLocation());
            if(action==2) e.sound(rider.getLocation(),"minecraft:entity.drowned.ambient_water",.5f);
            return true;
        });
    }
}
