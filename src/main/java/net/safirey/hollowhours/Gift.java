package net.safirey.hollowhours;

import java.util.ArrayList;
import org.bukkit.*;
import org.bukkit.block.data.type.Bed;
import org.bukkit.entity.*;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.*;
import org.bukkit.util.Vector;

/** Shared by the standalone head drop and the five-stage cat story. */
final class Gift {
    static boolean scene(Encounter e,int stage,Location wakeBed,Runnable delivered) {
        Player p=e.player;
        if(stage>=3) return bedside(e,stage,wakeBed);
        Location start=Scene.spot(p.getLocation(),p.getEyeLocation(),3,6,1,true,
                loc->Scene.sight(loc.clone().add(0,.35,0),p.getLocation().add(0,.35,0)));
        if(start==null) return false;
        Vector toward=Scene.flat(start);
        var path=new ArrayList<Location>();
        for(double dist=0;dist<start.distance(p.getLocation())-1.1;dist+=.12) {
            Location step=start.clone().add(toward.clone().multiply(dist));
            if(!Scene.floor(step,1)) break;
            path.add(step);
        }
        if(path.size()<8) return false;
        Cat cat=e.spawn(start,Cat.class,c->{ c.setAdult(); c.setCatType(Cat.Type.ALL_BLACK); });
        e.sound(start,"minecraft:entity.cat.stray_ambient",.8f);
        int drop=path.size()+12;
        return e.run(drop+100,t->{
            if(t<path.size() && !cat.teleport(path.get(t))) return false;
            if(t<=drop) Scene.face(cat,p.getEyeLocation());
            if(t==drop) {
                Location at=cat.getLocation();
                if(at.distanceSquared(p.getLocation())>25) return false;
                ItemStack gift=switch(stage) {
                    case 0 -> new ItemStack(Material.BONE);
                    case 1 -> new ItemStack(Material.SKELETON_SKULL);
                    default -> e.head();
                };
                Location mouth=at.clone().add(0,.42,0).add(toward.clone().multiply(.38));
                e.prop(mouth,ItemDisplay.class,d->{
                    d.setItemStack(gift);
                    d.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.GROUND);
                    d.setTeleportDuration(5);
                });
                e.sound(at,"minecraft:entity.item.pickup",.5f);
                if(stage==2) p.addPotionEffect(new PotionEffect(PotionEffectType.DARKNESS,200,0,false,false,true));
                delivered.run();
            }
            if(t==drop+1) {
                for(Entity item:e.props) item.teleport(item.getLocation().subtract(0,.24,0));
            }
            if(t>=drop+6 && e.entities.contains(cat)) {
                int i=path.size()-1-2*(t-drop-6);
                if(i<0) e.retire(cat);
                else {
                    Location back=path.get(i).clone();
                    back.setYaw(back.getYaw()+180);
                    if(!cat.teleport(back)) e.retire(cat);
                }
            }
            return true;
        });
    }
    private static boolean bedside(Encounter e,int stage,Location wakeBed) {
        var beds=new ArrayList<Location>();
        Scene.nearby(e.player.getLocation(),5,b->{
            if(wakeBed!=null && Scene.center(b).distanceSquared(wakeBed.clone().add(.5,.5,.5))>1.1) return;
            if(b.getBlockData() instanceof Bed bed && bed.getPart()==Bed.Part.HEAD && !bed.isOccupied())
                beds.add(Scene.center(b));
        });
        for(Location bed:beds) {
            if(!Scene.sight(e.player.getEyeLocation(),bed.clone().add(0,.2,0))) continue;
            e.watch(bed);
            if(stage==3) {
                Location under=bed.clone().subtract(0,1,0);
                e.sound(under,"minecraft:entity.cat.ambient",.65f);
                return e.run(45,t->{
                    if(t==32) e.sound(under,"minecraft:entity.cat.beg_for_food",.6f);
                    return true;
                });
            }
            for(Vector side:new Vector[]{new Vector(1,0,0),new Vector(-1,0,0),new Vector(0,0,1),new Vector(0,0,-1)}) {
                Location at=bed.clone().add(side).subtract(0,.5,0);
                if(!Scene.floor(at,1) || !Scene.sight(e.player.getEyeLocation(),at.clone().add(0,.4,0))) continue;
                Cat cat=e.spawn(at,Cat.class,c->{
                    c.setCatType(Cat.Type.ALL_BLACK);
                    c.setSitting(true);
                    c.setCustomName(e.player.getName());
                    c.setCustomNameVisible(true);
                });
                e.sound(at,"minecraft:entity.cat.purr",.65f);
                return e.run(120,t->{Scene.face(cat,e.player.getEyeLocation());return true;});
            }
        }
        return false;
    }
}
