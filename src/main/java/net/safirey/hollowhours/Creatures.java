package net.safirey.hollowhours;

import java.util.*;
import org.bukkit.*;
import org.bukkit.entity.*;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.*;

final class Creatures {
    private Creatures() {}
    static boolean start(Encounter e,boolean forced) {
        return switch(e.kind) {
            case WITHER_SKELETON -> wither(e,forced);
            case SKULL_FOX -> Escape.spawn(e);
            case FORGOTTEN_MINER -> miner(e,forced);
            case STARING_HERD -> herd(e,null);
            case SCARECROW -> scarecrow(e);
            case PASSENGER -> passenger(e,forced);
            case LIGHTNING_WATCHER -> lightning(e,forced);
            case IMPOSTOR -> impostor(e);
            default -> false;
        };
    }

    private static boolean wither(Encounter e,boolean forced) {
        Location at=e.player.getLocation();
        if(!forced && (at.getY()>=e.get("below-y") || at.getBlock().getLightLevel()>e.get("maximum-light"))) return false;
        Location point=Scene.place(e,3,true,l->true);
        if(point==null) return false;
        WitherSkeleton mob=e.spawn(point,WitherSkeleton.class,s->{
            s.getEquipment().setItemInMainHand(new ItemStack(Material.STONE_SWORD));
        });
        Scene.face(mob,e.player.getEyeLocation());
        return e.run(e.ticks("duration"),t->true);
    }

    private static boolean miner(Encounter e,boolean forced) {
        Location point=Scene.place(e,2,true,l->forced || Scene.tunnel(l,e.player.getLocation()));
        if(point==null) return false;
        Skeleton mob=e.spawn(point,Skeleton.class,s->{
            s.setGravity(true); s.setAI(true); s.setSilent(false); s.setCollidable(true);
            s.getEquipment().setHelmet(new ItemStack(Material.LEATHER_HELMET));
            s.getEquipment().setItemInMainHand(new ItemStack(Material.IRON_PICKAXE));
        });
        Player first=Scene.nearest(point,e.get("chase-radius"),true);
        if(first!=null) mob.setTarget(first);
        return e.run(e.ticks("duration"),t->{
            if(t%10==0) {
                Player target=Scene.nearest(mob.getLocation(),e.get("chase-radius"),true);
                if(!Objects.equals(target,mob.getTarget())) mob.setTarget(target);
            }
            return true;
        });
    }

    private static boolean available(Encounter e,Animals a) {
        return a.isValid() && a.hasAI() && !a.isInsideVehicle()
            && !a.getPersistentDataContainer().has(e.plugin.frozen,PersistentDataType.BYTE)
            && !e.plugin.actors.containsKey(a.getUniqueId());
    }
    private static void freeze(Encounter e,Animals animal) {
        Location was=animal.getLocation();
        e.watch(was);
        animal.getPersistentDataContainer().set(e.plugin.frozen,PersistentDataType.BYTE,(byte)1);
        e.cleanup.add(()->{
            if(animal.isValid() && animal.getPersistentDataContainer().has(e.plugin.frozen,PersistentDataType.BYTE)) {
                animal.setAI(true);
                animal.setRotation(was.getYaw(),was.getPitch());
                animal.getPersistentDataContainer().remove(e.plugin.frozen);
            }
        });
        animal.setAI(false);
    }

    static boolean herd(Encounter e,Location focus) {
        List<Animals> herd=new ArrayList<>();
        double radius=e.get("radius");
        Location at=e.player.getLocation();
        for(Entity x:e.player.getNearbyEntities(radius,radius,radius)) {
            if(x instanceof Animals a && available(e,a) && a.getTarget()==null && at.distanceSquared(a.getLocation())<=radius*radius) {
                freeze(e,a); herd.add(a);
            }
        }
        if(herd.isEmpty()) return false;
        return e.run(e.ticks("duration"),t->{
            if(t%2==1) for(Animals a:herd)
                if(a.isValid() && a.getWorld()==e.world) Scene.face(a,focus==null?e.player.getEyeLocation():focus);
            return true;
        });
    }

    private static boolean scarecrow(Encounter e) {
        double min=e.get("minimum-distance"), max=e.get("maximum-distance");
        if(e.approach>0) {
            min=Math.max(3,min-e.approach);
            max=Math.max(min,max-e.approach);
        }
        Location point=Scene.spot(e.player.getLocation(),e.player.getEyeLocation(),min,max,2,true,l->true);
        if(point==null) return false;
        ArmorStand stand=e.spawn(point,ArmorStand.class,a->{
            a.setArms(true); a.setBasePlate(false); a.setMarker(true);
            a.getEquipment().setHelmet(new ItemStack(Material.CARVED_PUMPKIN));
            a.getEquipment().setChestplate(new ItemStack(Material.LEATHER_CHESTPLATE));
            a.setLeftArmPose(new org.bukkit.util.EulerAngle(0,0,-1.45));
            a.setRightArmPose(new org.bukkit.util.EulerAngle(0,0,1.45));
        });
        boolean[] seen={true};
        return e.run(e.ticks("duration"),t->{
            Location old=stand.getLocation();
            boolean looking=Scene.looking(e.player,old.clone().add(0,1.6,0),.55);
            if(seen[0] && !looking) {
                double d=old.distance(e.player.getLocation());
                double step=e.get("step-blocks");
                if(d<=step+2) return false;
                Location nearer=old.clone().add(e.player.getLocation().toVector().subtract(old.toVector()).normalize().multiply(step));
                if(!Scene.loaded(nearer)) return false;
                Location ground=Scene.ground(nearer,2,2);
                if(ground==null || ground.distanceSquared(e.player.getLocation())>=d*d) return false;
                ground.setDirection(e.player.getLocation().toVector().subtract(ground.toVector()));
                if(!stand.teleport(ground)) return false;
            }
            seen[0]=looking;
            return true;
        });
    }

    private static boolean passenger(Encounter e,boolean forced) {
        if(!forced && !Scene.night(e.world)) return false;
        if(!(e.player.getVehicle() instanceof Boat boat) || boat instanceof ChestBoat
                || boat.getPassengers().size()!=1 || !boat.getPassengers().contains(e.player)) {
            throw new Encounter.Unavailable("The Passenger needs a player alone in a boat with a free seat.");
        }
        Location loc=boat.getLocation();
        Drowned drowned=e.spawn(loc,Drowned.class,d->{d.setAdult();});
        if(!boat.addPassenger(drowned)) return false;
        e.sound(loc,"minecraft:entity.player.splash",.7f);
        return e.run(e.ticks("duration"),t->e.player.getVehicle()==boat && drowned.getVehicle()==boat
                && (t<6 || !Scene.looking(e.player,drowned.getEyeLocation(),.50)));
    }

    private static boolean lightning(Encounter e,boolean forced) {
        int duration=e.ticks("duration");
        List<Location> spots=new ArrayList<>();
        for(int i=0;i<e.get("count");i++) {
            Location point=Scene.place(e,1,i==0,l->{
                for(Location taken:spots) if(taken.distanceSquared(l)<4) return false;
                for(int x=-1;x<=1;x++) for(int z=-1;z<=1;z++) {
                    Location test=l.clone().add(x,0,z);
                    if(!Scene.loaded(test) || !test.getBlock().isPassable()) return false;
                }
                return true;
            });
            if(point==null) break;
            spots.add(point);
        }
        if(spots.isEmpty()) return false;
        for(Location point:spots) {
            Spider spider=e.spawn(point,Spider.class,s->
                s.addPotionEffect(new PotionEffect(PotionEffectType.INVISIBILITY,duration+40,0,false,false,false)));
            Scene.face(spider,e.player.getEyeLocation());
        }
        // A natural trigger already has a flash. A command only creates a visual strike.
        if(forced) e.world.strikeLightningEffect(spots.getFirst());
        return e.run(duration,t->true);
    }

    private static boolean impostor(Encounter e) {
        double radius=e.get("radius");
        for(Entity x:e.player.getNearbyEntities(radius,radius,radius)) {
            if(!(x instanceof Wolf wolf) || !available(e,wolf) || !wolf.isTamed() || !e.player.equals(wolf.getOwner())
                    || wolf.getLocation().distanceSquared(e.player.getLocation())>radius*radius) continue;
            Location spot=Scene.spot(wolf.getLocation(),e.player.getEyeLocation(),2,4,1,false,
                    l->Scene.sight(wolf.getEyeLocation(),l.clone().add(0,.7,0)) && l.distanceSquared(e.player.getLocation())>1);
            if(spot==null) continue;
            Wolf copy=e.spawn(spot,Wolf.class,w->{
                w.setVariant(wolf.getVariant());
                w.setTamed(true); w.setCollarColor(wolf.getCollarColor());
                if(!wolf.isAdult()) w.setBaby();
                w.setSitting(wolf.isSitting());
            });
            freeze(e,wolf);
            return e.run(e.ticks("duration"),t->{
                if(!wolf.isValid() || wolf.getWorld()!=e.world) return false;
                Scene.face(wolf,copy.getEyeLocation()); Scene.face(copy,wolf.getEyeLocation());
                return true;
            });
        }
        throw new Encounter.Unavailable("The Impostor needs the player's own wolf and space beside it.");
    }
}
