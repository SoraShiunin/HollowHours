package net.safirey.hollowhours;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntPredicate;
import org.bukkit.*;
import org.bukkit.entity.*;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.Vector;

/** Shared mine, ravine and diamond story effects. All actors belong to the chapter encounter. */
final class UndergroundStories {
    private UndergroundStories() {}

    static boolean start(Chapter c) {
        return switch(c.story) {
            case FORGOTTEN_MINER -> miner(c);
            case DESCENT -> descent(c);
            case PRICE_OF_GREED -> greed(c);
            default -> false;
        };
    }

    private static boolean miner(Chapter c) {
        Encounter e=c.e;
        return switch(c.stage) {
            case 1 -> c.base();
            case 2 -> {
                var history=e.plugin.history(e.player);
                int quiet=e.plugin.now()-history.digging;
                yield (c.forced || history.mined!=null && quiet>=3 && quiet<=100) && c.base();
            }
            case 3 -> picks(c,true);
            case 4 -> blackout(c,false);
            case 5 -> {
                // Use the ordinary melee encounter and its existing hit and drop protections.
                if(!c.base()) yield false;
                Location point=e.entities.iterator().next().getLocation().add(0,1,0);
                e.world.spawnParticle(Particle.BLOCK,point,40,.35,.7,.35,.12,Material.STONE.createBlockData());
                e.world.playSound(point,"minecraft:block.stone.break",SoundCategory.AMBIENT,1,.6f);
                yield true;
            }
            case 6 -> remains(c);
            default -> false;
        };
    }

    private static boolean picks(Chapter c,boolean scream) {
        Encounter e=c.e;
        Location eye=e.player.getEyeLocation();
        if(!c.forced && eye.getBlock().getLightFromSky()>0 && eye.getY()>32) return false;
        Vector direction=Scene.flat(eye).rotateAroundY(scream?.5:Math.PI/2);
        Location start=eye.clone().add(direction.clone().multiply(4));
        if(!Scene.loaded(start)) return false;
        boolean close="investigate".equals(c.response);
        return e.run(scream?56:78,t->{
            if(t%7==1 && (!scream || t<30)) {
                Location at=start.clone().subtract(direction.clone().multiply(Math.min(3,t*.045)));
                e.sound(at,t%28==22?"minecraft:block.stone.break":"minecraft:block.stone.hit",.77f);
                if(close) e.sound(eye.clone().subtract(direction),"minecraft:block.deepslate.hit",.62f);
            }
            if(scream && t==37) {
                Location at="flee".equals(c.response)?eye.clone().subtract(Scene.flat(eye)):start;
                e.sound(at,"minecraft:entity.ghast.scream",.52f);
                e.sound(at,"minecraft:entity.player.hurt",.67f);
            }
            return true;
        });
    }

    private static boolean remains(Chapter c) {
        Encounter e=c.e;
        Location player=e.player.getLocation();
        Location origin=c.forced?player:c.origin;
        if(origin==null || origin.getWorld()!=e.world || origin.distanceSquared(player)>144) return false;
        Location at=null;
        for(int i=0;i<17 && at==null;i++) {
            Vector offset=Scene.flat(player).rotateAroundY(i*Math.PI/4).multiply(i==0?0:i<9?1.5:2.5);
            Location guess=origin.clone().add(offset);
            if(!Scene.loaded(guess)) continue;
            Location spot=Scene.ground(guess,1,2);
            if(spot!=null && player.distanceSquared(spot)>1
                    && Scene.sight(e.player.getEyeLocation(),spot.clone().add(0,.25,0))) at=spot;
        }
        if(at==null) return false;
        relic(e,at.clone().add(-.23,.17,0),Material.LEATHER_HELMET);
        relic(e,at.clone().add(.23,.17,0),Material.IRON_PICKAXE);
        e.sound(at,"minecraft:item.armor.equip_leather",.55f);
        Location point=at.clone();
        boolean[] answered={false};
        return e.run(160,t->{
            if(!answered[0] && t>10 && e.player.getLocation().distanceSquared(point)<5) {
                answered[0]=true;
                if("investigate".equals(c.response)) {
                    relic(e,point.clone().add(0,.42,0),Material.SKELETON_SKULL);
                    e.sound(point,"minecraft:entity.skeleton.death",.55f);
                } else if("flee".equals(c.response)) {
                    Location behind=e.player.getLocation().subtract(Scene.flat(e.player.getLocation()));
                    e.sound(behind,"minecraft:entity.skeleton.step",.7f);
                    e.sound(behind,"minecraft:block.stone.break",.5f);
                } else e.sound(point,"minecraft:block.stone.hit",.8f);
            }
            return true;
        });
    }

    private static void relic(Encounter e,Location at,Material material) {
        e.prop(at,ItemDisplay.class,item->{
            item.setItemStack(new ItemStack(material));
            item.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.GROUND);
        });
    }

    private static boolean air(Location at) {
        return Scene.loaded(at) && at.getBlock().getType().isAir();
    }

    private static boolean blackout(Chapter c,boolean crawlers) {
        Encounter e=c.e;
        Location eye=e.player.getEyeLocation();
        List<Location> spots=new ArrayList<>();
        if(crawlers) {
            for(int i=0;i<13 && spots.size()<4;i++) {
                double angle=((i+1)/2)*(i%2==0?1:-1)*.27;
                Location roof=eye.clone().add(Scene.flat(eye).rotateAroundY(angle).multiply(3.2));
                while(roof.getY()-eye.getY()<8 && air(roof)) roof.add(0,1,0);
                if(!Scene.loaded(roof) || !roof.getBlock().getType().isSolid()) continue;
                Location feet=roof.getBlock().getLocation().add(.5,-2,.5);
                if(feet.getY()<eye.getY()-.6 || !air(feet) || !air(feet.clone().add(0,1,0))
                        || !Scene.sight(eye,feet.clone().add(0,.25,0))
                        || spots.stream().anyMatch(a->a.distanceSquared(feet)<1.5)) continue;
                spots.add(feet);
            }
            if(spots.size()<2) throw new Encounter.Unavailable("Look under a solid ceiling with clear space below it.");
        } else {
            Location point=Scene.spot(e.player.getLocation(),eye,3,9,2,true,l->true);
            if(point==null) return false;
            spots.add(point);
        }
        if(!c.base()) return false;
        // Keep TorchWave responsible for all real changes and restoration.
        IntPredicate wave=e.advance;
        int reveal=Math.max(1,e.limit-e.ticks("dark-seconds"));
        List<Skeleton> actors=new ArrayList<>();
        spots.forEach(e::watch);
        return e.run(e.limit,t->{
            if(!wave.test(t)) return false;
            if(t==reveal) {
                for(Location at:spots) {
                    if(!air(at) || !air(at.clone().add(0,1,0))) continue;
                    actors.add(e.spawn(at,Skeleton.class,s->{
                        s.setGlowing(true);
                        if(crawlers) s.setCustomName("Dinnerbone");
                        else {
                            s.getEquipment().setHelmet(new ItemStack(Material.LEATHER_HELMET));
                            s.getEquipment().setItemInMainHand(new ItemStack(Material.IRON_PICKAXE));
                        }
                    }));
                    e.sound(at,crawlers?"minecraft:entity.spider.ambient":"minecraft:block.stone.break",.65f);
                }
            }
            for(Skeleton actor:actors) {
                if(crawlers) {
                    Location from=actor.getLocation();
                    Vector step=eye.toVector().subtract(from.toVector()).setY(0);
                    if(step.lengthSquared()>1) {
                        Location to=from.clone().add(step.normalize().multiply(.043));
                        Location roof=to.clone().add(0,2,0);
                        if(air(to) && air(to.clone().add(0,1,0)) && Scene.loaded(roof)
                                && roof.getBlock().getType().isSolid()) actor.teleport(to);
                    }
                }
                Scene.face(actor,e.player.getEyeLocation());
            }
            return true;
        });
    }

    private static boolean descent(Chapter c) {
        return switch(c.stage) {
            case 1,3 -> c.base();
            case 2 -> Depths.minecart(c.e,c.forced,Depths.Ride.EMPTY);
            case 4 -> blackout(c,true);
            case 5 -> Depths.minecart(c.e,c.forced,Depths.Ride.COPY);
            case 6 -> fall(c);
            default -> false;
        };
    }

    private static boolean fall(Chapter c) {
        Encounter e=c.e;
        Location eye=e.player.getEyeLocation();
        if(!c.forced && eye.getPitch()<35) return false;
        int depth=c.forced?6:10;
        for(int d=1;d<=4;d++) {
            Location top=eye.clone().add(Scene.flat(eye).multiply(d)).subtract(0,1.5,0);
            Location bottom=top.clone().subtract(0,depth,0);
            if(!Scene.sight(eye,top) || (!c.forced && !Scene.looking(e.player,bottom,.74))) continue;
            boolean clear=true;
            for(int y=-depth;y<=2;y++) if(!air(top.clone().add(0,y,0))) { clear=false;break; }
            if(!clear) continue;
            e.watch(top);
            Mannequin doubleBody=e.spawn(top,Mannequin.class,m->{
                m.setPlayerProfile(e.player.getPlayerProfile());
                m.setHideDescription(true);
                m.getEquipment().setArmorContents(e.player.getInventory().getArmorContents());
            });
            boolean reach="investigate".equals(c.response);
            int pause=reach?26:"flee".equals(c.response)?3:12;
            e.sound(top,"minecraft:entity.player.small_fall",.7f);
            return e.run(pause+24,t->{
                if(t==pause && reach) doubleBody.swingMainHand();
                double drop=depth*Math.pow(Math.max(0,t-pause)/24.0,2);
                Location at=top.clone().subtract(0,drop,0);
                if(!air(at) || !doubleBody.teleport(at)) return false;
                Scene.face(doubleBody,e.player.getEyeLocation());
                if(t==pause+20) e.sound(at,"minecraft:entity.player.big_fall",.65f);
                return true;
            });
        }
        throw new Encounter.Unavailable("Look over an unobstructed shaft at least six blocks deep.");
    }

    private static boolean greed(Chapter c) {
        return switch(c.stage) {
            case 1 -> (c.forced || c.context!=null) && c.base();
            case 2 -> picks(c,false);
            case 3 -> bleed(c);
            case 4 -> Omens.start(c.e,true); // Souls can rise outside the Nether in this chapter.
            case 5 -> c.sign("How many more?");
            case 6 -> circle(c);
            default -> false;
        };
    }

    private static boolean bleed(Chapter c) {
        Encounter e=c.e;
        Location eye=e.player.getEyeLocation();
        List<Location> leaks=new ArrayList<>();
        Scene.nearby(eye,6,b->{
            if(leaks.size()>=5 || (b.getType()!=Material.DIAMOND_ORE
                    && b.getType()!=Material.DEEPSLATE_DIAMOND_ORE)) return;
            Location center=Scene.center(b);
            Vector toward=eye.toVector().subtract(center.toVector());
            double largest=Math.max(Math.abs(toward.getX()),Math.max(Math.abs(toward.getY()),Math.abs(toward.getZ())));
            if(largest<.55) return;
            Location face=center.add(toward.multiply(.53/largest));
            if(Scene.sight(eye,face)) leaks.add(face);
        });
        if(leaks.isEmpty() && c.context!=null) leaks.add(c.context.clone());
        if(leaks.isEmpty() && c.forced) leaks.add(eye.clone().add(eye.getDirection()));
        if(leaks.isEmpty()) return false;
        leaks.forEach(e::watch);
        e.sound(leaks.getFirst(),"minecraft:block.honey_block.slide",.6f);
        var red=Material.REDSTONE_BLOCK.createBlockData();
        return e.run(64,t->{
            if(t%4==1) for(Location at:leaks) {
                e.world.spawnParticle(Particle.BLOCK,at,6,.05,.05,.05,.02,red);
                if(t%16==1) e.sound(at,"minecraft:block.pointed_dripstone.drip_water",.68f);
            }
            return true;
        });
    }

    private static boolean circle(Chapter c) {
        Encounter e=c.e;
        Location feet=e.player.getLocation();
        List<Location> spots=new ArrayList<>();
        for(int i=0;i<8;i++) {
            Vector ray=Scene.flat(feet).rotateAroundY(i*Math.PI/4);
            for(double d:new double[]{2.8,1.8,3.8}) {
                Location guess=feet.clone().add(ray.clone().multiply(d));
                if(!Scene.loaded(guess)) continue;
                Location point=Scene.ground(guess,2,1);
                if(point==null || !Scene.sight(e.player.getEyeLocation(),point.clone().add(0,1.5,0))
                        || spots.stream().anyMatch(a->a.distanceSquared(point)<1.5)) continue;
                spots.add(point);
                break;
            }
        }
        if(spots.size()<3) throw new Encounter.Unavailable("Find open floor around you for at least three spectral miners.");
        List<Skeleton> miners=new ArrayList<>();
        for(Location at:spots) {
            Skeleton actor=e.spawn(at,Skeleton.class,s->{
                s.setGlowing(true);
                s.getEquipment().setHelmet(new ItemStack(Material.LEATHER_HELMET));
                s.getEquipment().setItemInMainHand(new ItemStack(Material.DIAMOND));
                s.getEquipment().setItemInOffHand(new ItemStack(Material.IRON_PICKAXE));
                s.getEquipment().setItemInOffHandDropChance(0);
            });
            Scene.face(actor,e.player.getEyeLocation());
            miners.add(actor);
            e.world.spawnParticle(Particle.SOUL,at,8,.28,.2,.28,.025);
        }
        e.sound(feet,"minecraft:block.amethyst_block.chime",.55f);
        return e.run(100,t->{
            for(Skeleton miner:miners) {
                Scene.face(miner,e.player.getEyeLocation());
                if(t%8==0) e.world.spawnParticle(Particle.SOUL,miner.getLocation(),2,.15,.25,.15,.022);
                if(t==65) {
                    if("investigate".equals(c.response)) {
                        miner.swingMainHand();
                        relic(e,miner.getLocation().add(0,.15,0),Material.DIAMOND);
                    } else if("flee".equals(c.response)) {
                        miner.swingOffHand();
                        e.sound(miner.getLocation(),"minecraft:block.deepslate.break",.55f);
                    } else miner.setGlowing(false);
                }
            }
            return true;
        });
    }
}
