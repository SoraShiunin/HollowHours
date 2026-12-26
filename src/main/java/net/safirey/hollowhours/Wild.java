package net.safirey.hollowhours;

import org.bukkit.*;
import org.bukkit.attribute.Attribute;
import org.bukkit.block.data.type.Campfire;
import org.bukkit.entity.*;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.Vector;

final class Wild {
    private Wild() {}

    static boolean start(Encounter e, boolean force) {
        if (!force && (e.world.getEnvironment()!=World.Environment.NORMAL || !Scene.night(e.world))) return false;
        return switch (e.kind) {
            case BIRCH_WALKER, LOST_CHILD -> woods(e,true);
            case CAMPSITE -> camp(e,force);
            default -> false;
        };
    }

    private record Path(Location start, Location corner, Location end) {}

    // Look along a fan of rays for a trunk. The actor moves along two clear
    // edges of a three-by-three square, never passing through the trunk.
    private static Path path(Encounter e, boolean birch) {
        Location eye=e.player.getEyeLocation(), here=e.player.getLocation();
        int height=birch ? 3 : 2;
        for (int i=0;i<31;i++) {
            Vector ray=Scene.flat(here).rotateAroundY((i%2==0?1:-1)*((i+1)/2)*.034);
            for (int n=6;n<=16;n++) {
                Location guess=here.clone().add(ray.clone().multiply(n)).add(0,1,0);
                if (!Scene.loaded(guess)) break;
                Material log=guess.getBlock().getType();
                if (birch ? log!=Material.BIRCH_LOG : !Tag.LOGS.isTagged(log)) continue;
                Location tree=guess.getBlock().getLocation().add(.5,-1,.5);
                Vector back=Math.abs(ray.getX())>Math.abs(ray.getZ())
                    ? new Vector(Math.signum(ray.getX()),0,0) : new Vector(0,0,Math.signum(ray.getZ()));
                for (int sign : new int[]{1,-1}) {
                    Vector side=new Vector(-back.getZ()*sign,0,back.getX()*sign);
                    Location start=tree.clone().add(side);
                    Location corner=start.clone().add(back), end=tree.clone().add(back);
                    if (Scene.floor(start,height) && Scene.floor(corner,height) && Scene.floor(end,height)
                            && Scene.looking(e.player,start.clone().add(0,1,0),.74)
                            && !Scene.sight(eye,end.clone().add(0,1,0))) return new Path(start,corner,end);
                }
            }
        }
        throw new Encounter.Unavailable("Look toward a "+(birch?"birch ":"")+"trunk 6–16 blocks away with clear ground beside and behind it.");
    }

    static Skeleton walker(Encounter e,Location at) {
        return e.spawn(at,Skeleton.class,s->{
            s.getAttribute(Attribute.SCALE).setBaseValue(1.33);
            s.getEquipment().setHelmet(new ItemStack(Material.BIRCH_LOG));
        });
    }

    static Villager child(Encounter e,Location at) {
        return e.spawn(at,Villager.class,v->{ v.setBaby(); v.setAgeLock(true); });
    }

    static boolean woods(Encounter e,boolean revealZombie) {
        boolean birch=e.kind==Scare.BIRCH_WALKER;
        Path p=path(e,birch);
        e.watch(p.corner); e.watch(p.end);
        LivingEntity actor=birch ? walker(e,p.start) : child(e,p.start);
        Scene.face(actor,e.player.getEyeLocation());
        String call=birch?"minecraft:block.wood.break":"minecraft:entity.villager.hurt";
        e.sound(p.start,call,birch?.6f:1.55f);
        int wait=birch?42:52, stride=birch?13:5;
        int hide=wait+2*stride;
        return e.run(hide+(birch || !revealZombie?2:34),tick->{
            if (tick<=wait) {
                Scene.face(actor,e.player.getEyeLocation());
                if (tick==29 && !birch) e.sound(p.start,call,1.3f);
            } else if (tick<=hide) {
                int step=tick-wait;
                Location from=step<=stride?p.start:p.corner, to=step<=stride?p.corner:p.end;
                Vector delta=to.toVector().subtract(from.toVector());
                Location next=from.clone().add(delta.clone().multiply(((step-1)%stride+1)/(double)stride));
                next.setDirection(birch?e.player.getEyeLocation().toVector().subtract(next.toVector()):delta);
                if (!Scene.floor(next,birch?3:2) || !actor.teleport(next)) return false;
                if (step==1 || step==stride+1) e.sound(next,"minecraft:block.grass.step",birch?.6f:1.5f);
            } else if (!birch && revealZombie && tick==hide+4) {
                if (!Scene.floor(p.start,2)) return false;
                actor.setInvisible(true);
                Zombie zombie=e.spawn(p.start,Zombie.class,z->z.setAdult());
                Scene.face(zombie,e.player.getEyeLocation());
                e.sound(p.start,"minecraft:entity.zombie.ambient",.7f);
            }
            return true;
        });
    }

    static boolean clearing(Location at, boolean force) {
        for (int x=-1;x<=1;x++) for (int z=0;z<=1;z++)
            if (!Scene.floor(at.clone().add(x,0,z),2)) return false;
        if (force) return true;
        for (int x=-5;x<=5;x++) for (int z=-5;z<=5;z++) {
            Location check=at.clone().add(x,1,z);
            if (Scene.loaded(check) && Tag.LOGS.isTagged(check.getBlock().getType())) return true;
        }
        return false;
    }

    // Beds require a block entity to render. Use display pieces so the
    // sleeping spot never changes collision, spawn points or world blocks.
    private static void piece(Encounter e, Location origin, Material m, double x, double y, double z,
                              float width, float height, float length) {
        e.prop(origin.clone().add(x,y,z),BlockDisplay.class,d->{
            d.setBlock(m.createBlockData());
            var transform=d.getTransformation();
            transform.getScale().set(width,height,length);
            d.setTransformation(transform);
        });
    }

    private static boolean camp(Encounter e, boolean force) {
        Location at=Scene.spot(e.player.getLocation(),e.player.getEyeLocation(),7,14,2,true,l->clearing(l,force));
        return at!=null && campAt(e,at,false);
    }

    static boolean campAt(Encounter e,Location at,boolean small) {
        Location base=at.getBlock().getLocation().add(-1,0,0);
        piece(e,base,Material.SPRUCE_PLANKS,.04,0,.03,.92f,.27f,small?1.19f:1.94f);
        piece(e,base,Material.RED_WOOL,0,.27,0,1,.28f,small?1.25f:2);
        piece(e,base,Material.WHITE_WOOL,.06,.55,.04,.88f,.1f,.42f);
        Location fire=base.clone().add(2,0,0);
        Campfire data=(Campfire)Material.CAMPFIRE.createBlockData();
        data.setLit(true);
        BlockDisplay flame=e.prop(fire,BlockDisplay.class,d->{
            d.setBlock(data);
            d.setBrightness(new Display.Brightness(15,10));
        });
        Location smoke=fire.clone().add(.5,.55,.5);
        Vector away=Scene.flat(e.player.getLocation()).rotateAroundY(.6);
        int[] extinguished={-1};
        return e.run(300,t->{
            if (extinguished[0]<0) {
                if (t%5==1) e.world.spawnParticle(Particle.CAMPFIRE_COSY_SMOKE,smoke,2,.08,.04,.08,.01);
                if (t%30==1) e.sound(smoke,"minecraft:block.campfire.crackle",.95f);
                if (at.distanceSquared(e.player.getLocation())<=25) {
                    extinguished[0]=t;
                    data.setLit(false);
                    flame.setBlock(data);
                    flame.setBrightness(null);
                    e.sound(smoke,"minecraft:block.fire.extinguish",.7f);
                    e.world.spawnParticle(Particle.LARGE_SMOKE,smoke,18,.2,.3,.2,.03);
                }
            } else {
                int elapsed=t-extinguished[0];
                if (elapsed%4==0 && elapsed<=32) {
                    Location foot=at.clone().add(away.clone().multiply(elapsed*.34));
                    if (Scene.loaded(foot)) e.sound(foot,"minecraft:block.grass.step",1.3f);
                }
                if (elapsed>=42) return false;
            }
            return true;
        });
    }
}
