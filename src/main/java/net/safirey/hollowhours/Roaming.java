package net.safirey.hollowhours;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Player;

/**
 * Main-thread owners for wandering bodies. Unlike a scripted scene, a creature
 * can be around for minutes without claiming a player or advancing a story.
 */
final class Roaming implements AutoCloseable {
    private static final Scare[] KINDS=Scare.values();
    private static final RoamEvent[] EVENTS=RoamEvent.values();
    private final HollowHours plugin;
    private final List<RoamScene> groups=new ArrayList<>();
    private final Map<UUID,Long> arrivals=new HashMap<>();
    private final long species;
    private final int variants, interval, lifetime, worldCap, localCap;
    private final double minimum, maximum, radiusSq, chance, special;

    Roaming(HollowHours plugin) {
        this.plugin=plugin;
        Settings s=plugin.settings;
        int available=0;
        long set=0;
        if(s.flag("roaming.enabled")) {
            for(Scare kind:RoamEvent.SPECIES)
                if(s.enabled(kind) && s.flag("roaming.creatures."+kind.id+".enabled")) set|=kind.bit;
            for(RoamEvent event:EVENTS)
                if(event.kind!=null && s.flag("roaming.events."+event.id+".enabled")) available|=1<<event.ordinal();
        }
        species=set;
        interval=Blood.hour_ticks(s.number("roaming.interval-seconds"));
        lifetime=Blood.hour_ticks(s.number("roaming.lifetime-seconds"));
        variants=lifetime<2700 ? available & ~(1<<RoamEvent.THE_IMITATION.ordinal()) : available;
        worldCap=(int)s.number("roaming.max-per-world");
        localCap=(int)s.number("roaming.max-nearby");
        minimum=s.number("roaming.minimum-distance");
        maximum=s.number("roaming.maximum-distance");
        double r=s.number("roaming.nearby-radius");
        radiusSq=r*r;
        chance=s.number("roaming.chance-percent");
        special=s.number("roaming.special-chance-percent");
    }

    private void retire(RoamScene group) {
        if(groups.remove(group)) group.owner.close();
    }

    @Override public void close() {
        for(RoamScene group:List.copyOf(groups)) retire(group);
        arrivals.clear();
    }

    void unload(Chunk chunk) {
        for(RoamScene group:List.copyOf(groups))
            if(group.owner.touches(chunk)) retire(group);
    }

    void unload(World world) {
        for(RoamScene group:List.copyOf(groups)) if(group.owner.world==world) retire(group);
    }

    void cancel(Player player) {
        arrivals.remove(player.getUniqueId());
        for(RoamScene group:List.copyOf(groups))
            if(group.owner.player==player) retire(group);
    }

    long mask(Player p) {
        long result=0;
        for(RoamScene group:groups) if(group.engaged && group.owner.player==p) result|=group.owner.kind.bit;
        return result;
    }

    boolean previewing(Player p) {
        for(RoamScene g:groups) if(g.forced && g.owner.player==p) return true;
        return false;
    }

    int despawn(Player p) {
        int count=0;
        for(Encounter scene:List.copyOf(plugin.active))
            if(scene.forced && scene.player==p && !scene.staged.isEmpty()) {
                scene.close();
                count++;
            }
        for(RoamScene group:List.copyOf(groups)) if(group.forced && group.owner.player==p) {
            retire(group);
            count++;
        }
        return count;
    }

    // The scripted displays are finished. Preserve the existing living
    // actors, including any health already lost to the player's weapons.
    boolean inherit(Encounter scene) {
        if(scene.closed || !participant(scene.player) || scene.player.getWorld()!=scene.world) return false;
        plugin.active.remove(scene);
        for(var prop:List.copyOf(scene.props)) scene.retireProp(prop);
        scene.watched.clear();
        RoamScene fight=RoamScene.inherit(scene,lifetime);
        if(fight==null) return false;
        if(scene.forced) despawn(scene.player);
        groups.add(fight);
        return true;
    }

    String spawn(Player p,Scare kind,RoamEvent event) {
        if(!RoamEvent.supports(kind) || event==null || event.kind!=null && event.kind!=kind)
            return "Choose a roaming creature and a matching encounter.";
        if(!p.isOnline() || p.isDead() || p.isSleeping()) return "Choose an online, awake player.";
        try {
            // Validate and render the replacement before retiring a working preview.
            RoamScene next=create(p,kind,event,true,System.currentTimeMillis());
            if(next==null) return event==RoamEvent.THE_HUNT
                    ? "The Hunt needs a clear path about 26 blocks ahead and a clearing 9 blocks wide."
                    : "Face open ground 12–16 blocks ahead, with four blocks of headroom and room on both sides.";
            despawn(p);
            groups.add(next);
            return null;
        } catch(Encounter.Unavailable ex) { return ex.getMessage(); }
        catch(RuntimeException ex) {
            plugin.error("roaming preview "+kind.id,ex);
            return "Could not start "+kind.id+". Check the server log.";
        }
    }

    int room(World world,Location at) {
        int total=0,local=0;
        for(RoamScene group:groups) if(!group.forced && group.owner.world==world) {
            total+=group.population();
            if(group.near(at,radiusSq)) local+=group.population();
        }
        return Math.min(worldCap-total,localCap-local);
    }

    private RoamScene create(Player p,Scare kind,RoamEvent event,boolean forced,long now) {
        int reserved=Blood.roam_population(kind.ordinal(),event.ordinal());
        if(reserved<1) return null;
        // A formation can need a wider site than an ordinary sighting. Try
        // alternative terrain before allocating any members of the group.
        return RoamTerrain.spawn(p,kind,forced,forced?12:minimum,forced?16:maximum,at->{
            if(!forced && room(p.getWorld(),at)<reserved) return null;
            return RoamScene.create(plugin,p,kind,event,at,forced,minimum,
                    forced?Math.max(lifetime,1800):lifetime,now);
        });
    }

    static boolean participant(Player p) {
        return p.isOnline() && !p.isDead() && !p.isSleeping() && p.getGameMode()!=GameMode.SPECTATOR;
    }

    boolean available(Player p,Scare kind,long now) {
        UUID id=p.getUniqueId();
        return participant(p) && !previewing(p) && plugin.playing(p)==0
                && plugin.cooldown.due(id,null)<=now && plugin.cooldown.due(id,kind)<=now;
    }

    private void opportunity(Player p,long now) {
        if(!participant(p) || p.getWorld().getEnvironment()!=World.Environment.NORMAL || previewing(p)
                || plugin.playing(p)!=0 || plugin.cooldown.due(p.getUniqueId(),null)>now) return;
        int capacity=room(p.getWorld(),p.getLocation());
        if(capacity<1) return;
        long eligible=species;
        for(Scare k:RoamEvent.SPECIES)
            if(plugin.cooldown.due(p.getUniqueId(),k)>now) eligible&=~k.bit;
        ThreadLocalRandom random=ThreadLocalRandom.current();
        int[] plan=new int[16];
        int n=Blood.roam_plan(eligible,variants,capacity,random.nextInt(1,Integer.MAX_VALUE),
                chance,random.nextDouble(100),special,random.nextDouble(100),plan);
        if(n<0 || n>8) throw new IllegalStateException("Invalid roaming plan");
        // Bound terrain probes on busy servers. All candidates share one roll.
        for(int i=0;i<Math.min(n,3);i++) {
            Scare k=KINDS[plan[i*2]];
            RoamEvent event=EVENTS[plan[i*2+1]];
            RoamScene scene=create(p,k,event,false,now);
            if(scene!=null) {
                groups.add(scene);
                return;
            }
        }
    }

    void tick(long clock) {
        long now=System.currentTimeMillis();
        if(!groups.isEmpty()) for(RoamScene group:List.copyOf(groups)) {
            try {
                if(!group.advance(now)) retire(group);
            } catch(Encounter.Unavailable cancelled) {
                retire(group);
            } catch(RuntimeException ex) {
                plugin.error("roaming "+group.owner.kind.id,ex);
                retire(group);
            }
        }
        if(species==0 || chance<=0 || clock%5!=0) return;
        for(Player p:Bukkit.getOnlinePlayers()) {
            UUID id=p.getUniqueId();
            Long due=arrivals.get(id);
            if(due==null) {
                // Spread joins and server reloads over the first interval.
                arrivals.put(id,clock+ThreadLocalRandom.current().nextInt(interval/2,interval+1));
            } else if(clock>=due) {
                arrivals.put(id,clock+interval);
                try { opportunity(p,now); }
                catch(Encounter.Unavailable cancelled) { /* Another plugin blocked the spawn. */ }
                catch(RuntimeException ex) { plugin.error("roaming arrival",ex); }
            }
        }
    }
}
