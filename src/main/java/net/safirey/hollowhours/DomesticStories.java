package net.safirey.hollowhours;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.function.IntPredicate;
import org.bukkit.*;
import org.bukkit.block.data.type.Bed;
import org.bukkit.entity.*;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.EulerAngle;
import org.bukkit.util.Vector;

/** Stories which follow the player back to the house. */
final class DomesticStories {
    private DomesticStories() {}

    static boolean start(Chapter c) {
        return switch(c.story) {
            case REPLACEMENT -> replacement(c);
            case SCARECROW -> scarecrow(c);
            case PASSENGER -> passenger(c);
            default -> false;
        };
    }

    private static boolean replacement(Chapter c) {
        return switch(c.stage) {
            case 1 -> c.base();
            case 2 -> {
                if(!c.base()) yield false;
                for(LivingEntity actor:c.e.entities)
                    if(actor instanceof Mannequin) c.remember(actor.getLocation().getBlock().getLocation());
                yield true;
            }
            case 3 -> c.sign("You came", "home early.");
            case 4 -> window(c,true);
            case 5 -> routine(c);
            case 6 -> {
                if("flee".equals(c.response)) yield c.sign("Which one of","us is real?","","Stay away.");
                if("investigate".equals(c.response)) yield c.sign("Which one of","us is real?","","Ask the wolf.");
                yield c.sign("Which one of","us is real?");
            }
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

    private static Location bed(Chapter c,boolean preferHome) {
        Encounter e=c.e;
        Location player=e.player.getLocation();
        if(preferHome && !c.forced && c.origin!=null) {
            if(!Scene.loaded(c.origin) || player.distanceSquared(c.origin)>100)
                throw new Encounter.Unavailable("Return to the bed where the double slept.");
            if(Tag.BEDS.isTagged(c.origin.getBlock().getType()))
                return c.origin.getBlock().getLocation().add(.5,0,.5);
        }
        Location center=c.context!=null && Tag.BEDS.isTagged(c.context.getBlock().getType())
                ? c.context : player;
        ArrayList<Location> nearby=new ArrayList<>();
        Scene.nearby(center,center==player?7:2,b->{
            if(Tag.BEDS.isTagged(b.getType()) && b.getBlockData() instanceof Bed part
                    && part.getPart()==Bed.Part.HEAD && !part.isOccupied())
                nearby.add(b.getLocation().add(.5,0,.5));
        });
        return nearby.stream().min(Comparator.comparingDouble(player::distanceSquared))
                .orElseThrow(()->new Encounter.Unavailable("Stand near a free bed with clear ground beside it."));
    }

    private static final int[][] SIDES={{1,0},{-1,0},{0,1},{0,-1}};

    // Pick a short, straight walk within sight. The double never opens or changes real containers.
    private static boolean routine(Chapter c) {
        Encounter e=c.e;
        Location pillow=bed(c,true);
        Location eye=e.player.getEyeLocation();
        for(int[] side:SIDES) {
            Location start=pillow.clone().add(side[0],0,side[1]);
            if(!Scene.floor(start,2) || !Scene.sight(eye,start.clone().add(0,1.5,0))) continue;
            for(int[] direction:SIDES) {
                Vector step=new Vector(direction[0],0,direction[1]);
                Location end=start.clone();
                for(int i=1;i<=4;i++) {
                    Location next=end.clone().add(step);
                    if(!Scene.floor(next,2) || !Scene.sight(eye,next.clone().add(0,1.5,0))) break;
                    end=next;
                }
                if(end.distanceSquared(start)<1) continue;
                e.watch(pillow);
                return chores(c,start.setDirection(step),end);
            }
        }
        throw new Encounter.Unavailable("Leave two adjacent, visible walking spaces beside the bed.");
    }

    private static boolean chores(Chapter c,Location from,Location to) {
        Encounter e=c.e;
        Mannequin actor=copy(e,from,true);
        Vector route=to.toVector().subtract(from.toVector());
        int duration=(int)Math.round(10*route.length());
        Location work=to.clone().add(route.clone().normalize()).add(0,.5,0);
        Location home=from.clone().add(0,1,0);
        return e.run(2*duration+72,t->{
            int returning=t-duration-45;
            if(t<=duration || returning>0 && returning<=duration) {
                double d=t<=duration?(double)t/duration:1-(double)returning/duration;
                Location next=from.clone().add(route.clone().multiply(d));
                if(returning>0) next.setYaw(next.getYaw()+180);
                if(!Scene.floor(next,2) || !actor.teleport(next)) return false;
                if(t%6==1) e.sound(next,"minecraft:block.wood.step",.9f);
            } else if(returning<=0) {
                Scene.face(actor,work);
                if(returning==-35 || returning==-25) {
                    actor.swingMainHand();
                    e.sound(to,"minecraft:item.bundle.insert",.8f);
                }
            } else {
                if("flee".equals(c.response)) return false;
                Scene.face(actor,"investigate".equals(c.response)?e.player.getEyeLocation():home);
            }
            return true;
        });
    }

    private static boolean scarecrow(Chapter c) {
        return switch(c.stage) {
            case 1,2,3,5 -> c.base();
            case 4 -> window(c,false);
            case 6 -> bedside(c,true);
            default -> false;
        };
    }

    private static boolean bedside(Chapter c,boolean pumpkin) {
        Encounter e=c.e;
        if(!pumpkin && !c.forced && !Scene.night(e.world)) return false;
        Location pillow=bed(c,false);
        for(int[] side:SIDES) {
            Location feet=pillow.clone().add(side[0],0,side[1]);
            if(!Scene.floor(feet,2) || feet.distanceSquared(e.player.getLocation())<.65
                    || !Scene.sight(e.player.getEyeLocation(),feet.clone().add(0,1.55,0))) continue;
            feet.setDirection(e.player.getLocation().toVector().subtract(feet.toVector()).setY(0));
            e.watch(pillow);
            if(!pumpkin) {
                Drowned visitor=e.spawn(feet,Drowned.class,d->d.setAdult());
                e.sound(feet,"minecraft:entity.drowned.ambient_water",.63f);
                return e.run(88,t->{
                    Scene.face(visitor,e.player.getEyeLocation());
                    if(t%6==0) e.world.spawnParticle(Particle.FALLING_WATER,visitor.getEyeLocation(),4,.25,.13,.25,0);
                    return true;
                });
            }
            boolean turned="investigate".equals(c.response);
            if(turned) feet.setYaw(feet.getYaw()+180);
            ArmorStand figure=e.spawn(feet,ArmorStand.class,a->{
                a.setArms(true);
                a.setBasePlate(false);
                a.setMarker(true);
                a.getEquipment().setHelmet(new ItemStack(Material.CARVED_PUMPKIN));
                a.getEquipment().setChestplate(new ItemStack(Material.LEATHER_CHESTPLATE));
                a.setLeftArmPose(new EulerAngle(0,0,-1.45));
                a.setRightArmPose(new EulerAngle(0,0,1.45));
            });
            return e.run("flee".equals(c.response)?120:80,t->{
                if(turned && t<25) {
                    if(t>=12) figure.setRotation(feet.getYaw()+180f*(t-12)/12,0);
                } else Scene.face(figure,e.player.getEyeLocation());
                if(t==1 || t==24) e.world.playSound(feet,"minecraft:block.wood.hit",SoundCategory.AMBIENT,.65f,.5f);
                return true;
            });
        }
        throw new Encounter.Unavailable("Leave a visible two-block-high space beside the pillow.");
    }

    private static boolean passenger(Chapter c) {
        Encounter e=c.e;
        return switch(c.stage) {
            case 1 -> c.base();
            case 2 -> {
                if(!c.forced && (e.player.isInsideVehicle() || e.player.isInWater()
                        || !e.player.getLocation().subtract(0,.2,0).getBlock().getType().isSolid())) yield false;
                if(!c.base()) yield false;
                IntPredicate footsteps=e.advance;
                yield e.run(e.limit,t->{
                    if(t%4==1) {
                        Location at=e.player.getLocation();
                        at.subtract(Scene.flat(at).multiply(.7+e.get("distance")*Math.max(0,1.0-(double)t/e.limit)));
                        if(Scene.loaded(at)) {
                            e.sound(at,"minecraft:block.mud.step",.78f);
                            e.world.spawnParticle(Particle.SPLASH,at,6,.16,.03,.16,.025);
                        }
                    }
                    return footsteps.test(t);
                });
            }
            case 3 -> rain(e);
            case 4 -> {
                if(!c.base()) yield false;
                IntPredicate rummage=e.advance;
                yield e.run(e.limit,t->{
                    if(t==2 || t==32) e.sound(e.player.getLocation(),"minecraft:entity.drowned.ambient_water",.65f);
                    return rummage.test(t);
                });
            }
            case 5 -> bedside(c,false);
            case 6 -> waiting(c);
            default -> false;
        };
    }

    private static boolean rain(Encounter e) {
        Location drop=e.player.getEyeLocation();
        while(Scene.loaded(drop) && drop.getBlock().getType().isAir()
                && drop.getY()-e.player.getEyeLocation().getY()<7) drop.add(0,1,0);
        if(!Scene.loaded(drop) || !drop.getBlock().getType().isSolid())
            throw new Encounter.Unavailable("Stand beneath a solid ceiling within seven blocks.");
        drop.setY(drop.getBlockY()-.06);
        e.watch(drop);
        return e.run(110,t->{
            if(t%13==1) {
                e.world.spawnParticle(Particle.FALLING_WATER,drop,5,.32,0,.32,0);
                e.sound(drop,"minecraft:block.pointed_dripstone.drip_water",.8f);
            }
            return true;
        });
    }

    // Start as soon as the player is seated. There is no splash this time.
    private static boolean waiting(Chapter c) {
        Encounter e=c.e;
        if(!(e.player.getVehicle() instanceof Boat boat) || boat instanceof ChestBoat
                || boat.getPassengers().size()!=1 || !boat.getPassengers().contains(e.player))
            throw new Encounter.Unavailable("Sit alone in a regular boat with a free seat.");
        Drowned rider=e.spawn(boat.getLocation(),Drowned.class,d->{
            d.setAdult();
            if("investigate".equals(c.response)) d.getEquipment().setHelmet(e.head());
            if("flee".equals(c.response)) d.getEquipment().setItemInMainHand(new ItemStack(Material.OAK_BOAT));
        });
        if(!boat.addPassenger(rider)) return false;
        return e.run(e.ticks("duration"),t->{
            if(e.player.getVehicle()!=boat || rider.getVehicle()!=boat) return false;
            Scene.face(rider,e.player.getEyeLocation());
            if(t==28) e.sound(rider.getLocation(),"minecraft:entity.drowned.ambient_water",.5f);
            return true;
        });
    }
}
