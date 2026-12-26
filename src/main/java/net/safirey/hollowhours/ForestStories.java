package net.safirey.hollowhours;

import java.util.ArrayList;
import java.util.List;
import org.bukkit.*;
import org.bukkit.block.data.type.Bed;
import org.bukkit.entity.*;
import org.bukkit.util.Vector;

final class ForestStories {
    private ForestStories() {}

    static boolean start(Chapter c) {
        Encounter e=c.e;
        if(!c.forced && e.world.getEnvironment()!=World.Environment.NORMAL) return false;
        if(c.story==Story.ABANDONED_CHILD) {
            if(c.stage<=3 && !c.forced && !Scene.night(e.world)) return false;
            return switch(c.stage) {
                case 1 -> Wild.woods(e,false);
                case 2,3 -> camp(c);
                case 4 -> switch(String.valueOf(c.response)) {
                    case "investigate" -> c.sign("You found me.","Can I stay","here?");
                    case "flee" -> c.sign("I followed you.","Can I stay","here?");
                    default -> c.sign("Can I stay","here?");
                };
                case 5,6 -> bedroom(c);
                default -> false;
            };
        }
        if(!c.forced && c.stage>=3 && !Scene.night(e.world)) return false;
        return switch(c.stage) {
            case 1 -> (c.forced || nearTrees(e)) && c.base();
            case 2 -> herd(e);
            case 3,4 -> c.base();
            case 5,6 -> circle(c);
            default -> false;
        };
    }

    private static boolean camp(Chapter c) {
        Encounter e=c.e;
        Location player=e.player.getLocation();
        Location spot=null;
        if(c.stage==3 && !c.forced && c.origin!=null) {
            if(c.origin.distanceSquared(player)>24*24) return false;
            if(Wild.clearing(c.origin,true)) {
                if(!Scene.looking(e.player,c.origin.clone().add(0,.8,0),.4)) return false;
                spot=c.origin.clone();
            }
        }
        // An edited campsite may no longer fit. Rebuild the illusion nearby.
        if(spot==null) spot=Scene.spot(player,e.player.getEyeLocation(),6,13,2,true,l->Wild.clearing(l,c.forced));
        if(spot==null) throw new Encounter.Unavailable("Look at a clear, level 3 by 2 area 6–13 blocks ahead.");
        if(!Wild.campAt(e,spot,true)) return false;
        if(c.stage==2) {
            c.remember(spot);
            return true;
        }
        Villager child=Wild.child(e,spot);
        Scene.face(child,e.player.getEyeLocation());
        var fire=e.advance;
        return e.run(e.limit,t->{
            if(!fire.test(t)) return false;
            if(t%3==0) Scene.face(child,e.player.getEyeLocation());
            if(t==12) e.sound(child.getLocation(),"minecraft:entity.villager.ambient",1.8f);
            return true;
        });
    }

    private static boolean bedroom(Chapter c) {
        Encounter e=c.e;
        List<Location> pillows=new ArrayList<>();
        Scene.nearby(e.player.getLocation(),7,b->{
            if(b.getBlockData() instanceof Bed bed && bed.getPart()==Bed.Part.HEAD && !bed.isOccupied()) {
                Location pillow=Scene.center(b);
                if(c.stage==6 && c.context!=null && pillow.distanceSquared(c.context.clone().add(.5,.5,.5))>1.1) return;
                pillows.add(pillow);
            }
        });
        pillows.sort(java.util.Comparator.comparingDouble(e.player.getLocation()::distanceSquared));
        for(Location pillow:pillows) {
            if(c.stage==5) {
                if(!c.forced && pillow.getBlock().getLightFromSky()==15) continue;
                e.watch(pillow);
                e.sound(pillow,"minecraft:entity.villager.hurt",1.85f);
                return e.run(72,t->{
                    if(t==19 || t==45 || t==60) e.sound(pillow,"minecraft:entity.villager.hurt",1.85f-t*.008f);
                    return true;
                });
            }
            for(Vector side:new Vector[]{new Vector(1,0,0),new Vector(-1,0,0),new Vector(0,0,1),new Vector(0,0,-1)}) {
                Location feet=pillow.clone().add(side).subtract(0,.5,0);
                if(!Scene.floor(feet,2) || feet.distanceSquared(e.player.getLocation())<.64
                        || !Scene.sight(e.player.getEyeLocation(),feet.clone().add(0,.9,0))) continue;
                return reveal(c,feet);
            }
        }
        throw new Encounter.Unavailable("Stand by an empty bed with space beside its pillow.");
    }

    private static boolean reveal(Chapter c,Location feet) {
        Encounter e=c.e;
        Villager child=Wild.child(e,feet);
        Scene.face(child,e.player.getEyeLocation());
        e.sound(feet,"minecraft:entity.villager.ambient",1.9f);
        boolean followed="investigate".equals(c.response);
        int change="flee".equals(c.response)?16:42;
        return e.run(change+42,t->{
            if(t<change) Scene.face(child,e.player.getEyeLocation());
            if(t==change) {
                if(!Scene.floor(feet,2)) return false;
                e.retire(child);
                e.world.spawnParticle(Particle.SMOKE,feet.clone().add(0,.65,0),14,.2,.3,.2,.03);
                Zombie zombie=e.spawn(feet,Zombie.class,z->{
                    if(followed) z.setBaby(); else z.setAdult();
                });
                Scene.face(zombie,e.player.getEyeLocation());
                e.sound(feet,"minecraft:entity.zombie.ambient",followed?1.7f:.72f);
            }
            return true;
        });
    }

    private static boolean nearTrees(Encounter e) {
        Location here=e.player.getLocation();
        for(int i=0;i<16;i++) {
            Vector ray=Scene.flat(here).rotateAroundY(i*Math.PI/8);
            for(int d=1;d<=12;d++) {
                Location p=here.clone().add(ray.clone().multiply(d)).add(0,1,0);
                if(!Scene.loaded(p)) break;
                if(Tag.LOGS.isTagged(p.getBlock().getType())) return true;
            }
        }
        return false;
    }

    private static boolean herd(Encounter e) {
        Location eye=e.player.getEyeLocation();
        Location focus=eye.clone().add(Scene.flat(eye).multiply(12));
        if(!Scene.loaded(focus)) return false;
        if(!Creatures.herd(e,focus)) throw new Encounter.Unavailable("Stand near animals with no active target.");
        return true;
    }

    private static boolean circle(Chapter c) {
        Encounter e=c.e;
        Location here=e.player.getLocation();
        Location eye=e.player.getEyeLocation();
        List<Location> spots=new ArrayList<>();
        // Prefer visible gaps flanking a trunk. Never query terrain outside loaded chunks.
        for(int i=0;i<33 && spots.size()<5;i++) {
            double angle=(i%2==0?1:-1)*((i+1)/2)*.048;
            Vector ray=Scene.flat(here).rotateAroundY(angle);
            for(int distance=5;distance<=16;distance++) {
                Location guess=here.clone().add(ray.clone().multiply(distance));
                if(!Scene.loaded(guess)) break;
                Location at=Scene.ground(guess,3,2);
                if(at==null || (!c.forced && !besideTree(at))
                        || spots.stream().anyMatch(old->old.distanceSquared(at)<6.25)
                        || !Scene.looking(e.player,at.clone().add(0,2.1,0),.56)) continue;
                spots.add(at);
                break;
            }
        }
        if(spots.size()<3) throw new Encounter.Unavailable("Face three clear spaces at least three blocks tall, 5–16 blocks away.");
        List<Skeleton> walkers=new ArrayList<>();
        for(Location at:spots) {
            Skeleton walker=Wild.walker(e,at);
            walker.setRotation(here.getYaw(),0);
            walkers.add(walker);
        }
        boolean finale=c.stage==6;
        boolean returned=c.origin!=null && c.origin.distanceSquared(here)<48*48;
        int turn="flee".equals(c.response)?15:returned?24:38;
        if(returned) e.sound(here,"minecraft:entity.fox.screech",.7f);
        e.sound(spots.getFirst(),"minecraft:block.wood.break",.55f);
        return e.run(finale?turn+32:96,t->{
            if(!finale) {
                if(t%20==0) e.sound(spots.get(t/20%spots.size()),"minecraft:block.grass.step",.7f);
                return true;
            }
            if(t==turn) e.sound(here,"minecraft:block.wood.break",.65f);
            if(t>=turn) for(Skeleton walker:walkers) Scene.face(walker,e.player.getEyeLocation());
            if(t==turn+32) {
                for(Location at:spots)
                    e.world.spawnParticle(Particle.BLOCK,at.clone().add(0,1.9,0),12,.2,.5,.2,.03,Material.BIRCH_LOG.createBlockData());
                if("investigate".equals(c.response)) {
                    Location behind=e.player.getLocation().subtract(Scene.flat(e.player.getLocation()).multiply(1.7));
                    e.sound(behind,"minecraft:block.wood.step",.55f);
                }
            }
            return true;
        });
    }

    private static boolean besideTree(Location at) {
        for(int x=-2;x<=2;x++) for(int z=-2;z<=2;z++) {
            Location pos=at.clone().add(x,1,z);
            if(Scene.loaded(pos) && Tag.LOGS.isTagged(pos.getBlock().getType())) return true;
        }
        return false;
    }
}
