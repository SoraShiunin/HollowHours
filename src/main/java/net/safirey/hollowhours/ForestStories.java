package net.safirey.hollowhours;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import org.bukkit.*;
import org.bukkit.block.data.type.Bed;
import org.bukkit.entity.*;
import org.bukkit.util.Vector;

import static net.safirey.hollowhours.Wild.*;

/** World probes and effect bindings for the two woodland storylines. */
final class ForestStories {
    private ForestStories() {}

    static boolean start(Chapter c) {
        Encounter e=c.e;
        int route=Wild.route(e,c,c.forced);
        return switch (route) {
            case CHILD -> woods(e,route,c.forced);
            case SMALL_CAMP,RETURN -> camp(e,route,c.forced,c);
            case ASK -> c.sign("Can I stay","here?");
            case FOUND -> c.sign("You found me.","Can I stay","here?");
            case FOLLOWED -> c.sign("I followed you.","Can I stay","here?");
            case CRY,REVEAL -> bedroom(c,route);
            case FOX -> nearTrees(e) && c.base();
            case HERD -> herd(e);
            case BASE -> c.base();
            case WATCHERS,TURN -> circle(c,route);
            default -> false;
        };
    }

    private static boolean bedroom(Chapter c, int route) {
        Encounter e=c.e;
        List<Location> pillows=new ArrayList<>();
        Location wake=c.context==null ? null : c.context.clone().add(.5,.5,.5);
        Location here=e.player.getLocation();
        Scan scan=new Scan(route,here,c.forced);
        Scene.nearby(here,scan.last,b->{
            if (b.getBlockData() instanceof Bed bed && bed.getPart()==Bed.Part.HEAD && !bed.isOccupied()) {
                Location pillow=Scene.center(b);
                if (Blood.wood_pillow(route,c.forced,b.getLightFromSky(),
                        wake==null ? -1 : pillow.distanceSquared(wake))) pillows.add(pillow);
            }
        });
        pillows.sort(Comparator.comparingDouble(here::distanceSquared));
        for (Location pillow:pillows) {
            if (route==CRY) return bedside(c,route,pillow);
            for (int i=0;i<scan.count;i++) {
                Location feet=pillow.clone().add(scan.ray(i)).subtract(0,.5,0);
                if (Scene.floor(feet,scan.height) && feet.distanceSquared(here)>=scan.spacingSq
                        && Scene.sight(e.player.getEyeLocation(),feet.clone().add(0,scan.aim,0)))
                    return bedside(c,route,Scene.surface(feet));
            }
        }
        throw new Encounter.Unavailable("Stand by an empty bed with space beside its pillow.");
    }

    private static boolean bedside(Chapter c, int route, Location at) {
        Encounter e=c.e;
        int response=c.responseCode();
        double[] frame=new double[2];
        int action=Blood.wood_bedside(route,response,0,frame);
        e.watch(at);
        Villager child=action==2 ? Wild.child(e,at) : null;
        if (child!=null) Scene.face(child,e.player.getEyeLocation());
        e.sound(at,child==null ? "minecraft:entity.villager.hurt" : "minecraft:entity.villager.ambient",
                (float)frame[1]);
        return e.run((int)frame[0],tick->{
            int cue=Blood.wood_bedside(route,response,tick,frame);
            switch (cue) {
                case 1 -> e.sound(at,"minecraft:entity.villager.hurt",(float)frame[1]);
                case 3 -> Scene.face(child,e.player.getEyeLocation());
                case 4,5 -> {
                    if (!Scene.floor(at,2)) return false;
                    e.retire(child);
                    e.world.spawnParticle(Particle.SMOKE,at.clone().add(0,.65,0),14,.2,.3,.2,.03);
                    Zombie zombie=e.spawn(at,Zombie.class,z->{
                        if (cue==5) z.setBaby(); else z.setAdult();
                    });
                    Scene.face(zombie,e.player.getEyeLocation());
                    e.sound(at,"minecraft:entity.zombie.ambient",(float)frame[1]);
                }
            }
            return true;
        });
    }

    private static boolean nearTrees(Encounter e) {
        Location here=e.player.getLocation();
        Scan scan=new Scan(FOX,here,false);
        for (int i=0;i<scan.count;i++) {
            Vector ray=scan.ray(i);
            for (int d=scan.first;d<=scan.last;d++) {
                Location p=here.clone().add(ray.clone().multiply(d)).add(0,1,0);
                if (!Scene.loaded(p)) break;
                if (Tag.LOGS.isTagged(p.getBlock().getType())) return true;
            }
        }
        return false;
    }

    private static boolean herd(Encounter e) {
        Location eye=e.player.getEyeLocation();
        Scan scan=new Scan(HERD,eye,false);
        Location focus=eye.clone().add(scan.ray(0).multiply(scan.last));
        if (!Scene.loaded(focus)) return false;
        if (!Creatures.herd(e,focus)) throw new Encounter.Unavailable("Stand near animals with no active target.");
        return true;
    }

    private static boolean circle(Chapter c, int route) {
        Encounter e=c.e;
        Location here=e.player.getLocation();
        List<Location> spots=new ArrayList<>();
        Scan scan=new Scan(route,here,c.forced);
        for (int i=0;i<scan.count && spots.size()<scan.maxActors;i++) {
            Vector ray=scan.ray(i);
            for (int d=scan.first;d<=scan.last;d++) {
                Location guess=here.clone().add(ray.clone().multiply(d));
                if (!Scene.loaded(guess)) break;
                Location at=Scene.ground(guess,scan.height,scan.tolerance);
                if (at==null || !besideTree(at,scan.logs)
                        || spots.stream().anyMatch(old->old.distanceSquared(at)<scan.spacingSq)
                        || !Scene.looking(e.player,at.clone().add(0,scan.aim,0),scan.view)) continue;
                spots.add(at);
                break;
            }
        }
        if (spots.size()<scan.minActors)
            throw new Encounter.Unavailable("Face three clear spaces at least three blocks tall, 5–16 blocks away.");

        List<Walker> walkers=new ArrayList<>();
        Vector forward=Scene.flat(here);
        for (Location at:spots) {
            Walker walker=new Walker(e,at,walkers.size());
            if (!walker.face(at,forward,0,0)) return false;
            walkers.add(walker);
        }
        double[] frame=new double[5];
        int response=c.responseCode();
        double originSq=c.origin==null ? -1 : c.origin.distanceSquared(here);
        int start=Blood.wood_chorus(route,response,originSq,spots.size(),0,frame);
        if ((start&1)!=0) e.sound(here,"minecraft:entity.fox.screech",.7f);
        e.sound(spots.getFirst(),"minecraft:block.wood.break",.55f);
        return e.run((int)frame[0],tick->{
            int cues=Blood.wood_chorus(route,response,originSq,spots.size(),tick,frame);
            if ((cues&2)!=0) e.sound(spots.get((int)frame[1]),"minecraft:block.grass.step",.7f);
            if ((cues&4)!=0) e.sound(here,"minecraft:block.wood.break",.65f);
            if ((cues&8)!=0) {
                Location player=e.player.getLocation();
                for (int i=0;i<spots.size();i++) {
                    Location at=spots.get(i);
                    if (!walkers.get(i).face(at,player.toVector().subtract(at.toVector()),0,
                            here.getYaw(),frame[3],(int)frame[4]))
                        return false;
                }
            }
            if ((cues&16)!=0) {
                for (Location at:spots)
                    e.world.spawnParticle(Particle.BLOCK,at.clone().add(0,1.9,0),12,
                            .2,.5,.2,.03,Material.BIRCH_LOG.createBlockData());
            }
            if ((cues&32)!=0) {
                Location player=e.player.getLocation();
                Location behind=player.clone().add(Scene.flat(player).multiply(frame[2]));
                if (Scene.loaded(behind)) e.sound(behind,"minecraft:block.wood.step",.55f);
            }
            return true;
        });
    }
}
