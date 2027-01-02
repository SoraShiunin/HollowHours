package net.safirey.hollowhours;

import java.util.concurrent.ThreadLocalRandom;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

/** Main-thread world adapter for a single roaming Blood mind and its formation. */
final class RoamScene {
    private static final int LIVE=1, CLAIM=2, REVEAL=4, SNUFF=8, RING=16, STRAIGHT=32, PIN=64, RETURN=128;
    private static final Scare[] SPECIES=Scare.values();
    final Encounter owner;
    final boolean forced;
    final int reserved;
    boolean engaged;

    private final RoamEvent event;
    private final int lifetime, seed;
    private final double radius;
    private final double[] layout=new double[20], obs=new double[17], mind=new double[32];
    private final double[] frame=new double[12], follower=new double[12];
    private final double[] fright=new double[7];
    private CombatGroup combat;
    private boolean complete, paid;
    private final RoamBody[] bodies;
    private final Location[] starts;
    private Location goal, clearing;
    private boolean pinned, visible;
    private int age, count, previousPose=-1;
    private double groundY;

    private RoamScene(Encounter owner,int lifetime) {
        this.owner=owner;
        this.lifetime=lifetime;
        forced=owner.forced;
        event=RoamEvent.NORMAL;
        seed=1;
        radius=0;
        bodies=owner.staged.values().toArray(RoamBody[]::new);
        reserved=count=bodies.length;
        starts=new Location[0];
        paid=true;
    }

    static RoamScene inherit(Encounter owner,int lifetime) {
        RoamScene scene=new RoamScene(owner,lifetime);
        owner.staged.clear();
        return scene.beginCombat() ? scene : null;
    }

    private void claim() {
        engaged=true;
        if(!paid && !forced) owner.plugin.cooldown.start(owner.player.getUniqueId(),owner.kind);
        paid=true;
    }

    private boolean beginCombat() {
        if(owner.closed || count==0) return false;
        if(!engaged && !forced && owner.chapter==null && owner.provokedBy!=null
                && owner.provokedBy.getWorld()==owner.world && Roaming.participant(owner.provokedBy))
            owner.player=owner.provokedBy;
        owner.provokedBy=null;
        combat=new CombatGroup(owner,bodies,count,lifetime);
        if(combat.population()==0) return false;
        claim();
        return true;
    }

    private RoamScene(Encounter owner, RoamEvent event, Location at, boolean forced, int lifetime) {
        this.owner=owner;
        this.event=event;
        this.forced=forced;
        this.lifetime=lifetime;
        Location player=owner.player.getLocation();
        groundY=player.getY();
        obs[10]=Math.atan2(at.getX()-player.getX(),at.getZ()-player.getZ());
        radius=owner.plugin.settings.number("roaming.creatures."+owner.kind.id+".trigger-distance");
        seed=ThreadLocalRandom.current().nextInt(1,Integer.MAX_VALUE);
        reserved=Blood.roam_formation(owner.kind.ordinal(),event.ordinal(),obs[10],seed,layout);
        if(reserved<1 || reserved>4) throw new IllegalStateException("Invalid roaming formation");
        bodies=new RoamBody[reserved];
        starts=new Location[reserved];
    }

    static RoamScene create(HollowHours plugin,Player player,Scare kind,RoamEvent event,
                            Location at,boolean forced,double minimum,int lifetime,long now) {
        Encounter e=new Encounter(plugin,kind,player);
        e.roaming=true;
        e.forced=forced;
        boolean ready=false;
        try {
            RoamScene scene=new RoamScene(e,event,at,forced,lifetime);
            if(!scene.probe(at,minimum)) return null;
            scene.materialize(event==RoamEvent.THE_HUNT ? 1 : scene.reserved);
            if(!scene.advance(now)) return null;
            ready=true;
            return scene;
        } finally {
            // Includes cancelled spawns and partial display rigs.
            if(!ready) e.close();
        }
    }

    private Scare species(int i) { return SPECIES[(int)layout[4*i]]; }

    private boolean occupied(Location at) {
        for(Player player:owner.world.getPlayers())
            if(Roaming.participant(player) && at.distanceSquared(player.getLocation())<1.3*1.3) return true;
        return false;
    }

    private boolean probe(Location at,double minimum) {
        for(int i=0;i<reserved;i++) {
            Scare kind=species(i);
            Location spot=at.clone().add(layout[4*i+1],0,layout[4*i+2]);
            Location feet=RoamTerrain.adjust(spot,kind,2);
            if(feet==null || occupied(feet)) return false;
            if(!forced && !RoamTerrain.hidden(feet,kind,minimum)) return false;
            if(forced && event!=RoamEvent.THE_HUNT &&
                    !Scene.sight(owner.player.getEyeLocation(),feet.clone().add(0,headHeight(kind),0))) return false;
            starts[i]=feet;
        }
        if(event==RoamEvent.THE_HUNT) {
            goal=RoamTerrain.adjust(at.clone().add(layout[16],0,layout[17]),owner.kind,3);
            clearing=RoamTerrain.adjust(at.clone().add(layout[18],0,layout[19]),owner.kind,2);
            if(goal==null || clearing==null || !RoamTerrain.route(starts[0],goal,owner.kind)) return false;
            for(int i=1;i<reserved;i++)
                if(!RoamTerrain.route(starts[i],clearing,species(i))) return false;
        }
        return true;
    }

    private void materialize(int n) {
        for(;count<n;count++) bodies[count]=new RoamBody(owner,species(count),starts[count],layout[4*count+3]);
    }

    private boolean ring() {
        // Terrain can change while the player follows the lead Guest.
        if(clearing==null || count!=1) return false;
        for(int i=count;i<reserved;i++) {
            if(occupied(starts[i]) || !RoamTerrain.route(starts[i],clearing,species(i))) return false;
        }
        materialize(reserved);
        return true;
    }

    int population() { return combat==null ? reserved : combat.population(); }

    boolean near(Location at,double radiusSq) {
        if(combat!=null) return combat.near(at,radiusSq);
        for(int i=0;i<count;i++) if(at.distanceSquared(bodies[i].feet())<=radiusSq) return true;
        return clearing!=null && at.distanceSquared(clearing)<=radiusSq;
    }

    private double headHeight(Scare kind) {
        return event==RoamEvent.PLAYING_DEAD && !engaged ? .40 : RoamTerrain.eyes(kind);
    }

    // Only the player who has actually approached can claim the cooldown.
    // Prefer a nearer unobstructed witness to the original spawn candidate.
    private Player observer(long now,Location feet) {
        Player focus=owner.player;
        if(forced || pinned || engaged) return focus;
        if(age%5!=0 && Roaming.participant(focus)) return focus;
        Player best=null;
        double score=Double.POSITIVE_INFINITY;
        for(Player p:owner.world.getPlayers()) {
            if(!Roaming.participant(p)) continue;
            Location at=p.getLocation();
            double range=feet.distanceSquared(at);
            if(range>64*64) continue;
            for(int i=1;i<count;i++) range=Math.min(range,bodies[i].feet().distanceSquared(at));
            if(range>=score) continue;
            double rank=range+(owner.plugin.roaming.available(p,owner.kind,now)?0:8192);
            if(rank>=score) continue;
            // A nearby wall must not let a bystander steal someone else's reveal.
            if(range<=36*36 && !lineOfSight(p.getEyeLocation())) rank+=4096;
            if(rank<score) { score=rank; best=p; }
        }
        return best;
    }

    private boolean lineOfSight(Location eye) {
        for(int i=0;i<count;i++) {
            RoamBody body=bodies[i];
            if(Scene.sight(eye,body.feet().add(0,headHeight(body.kind),0))) return true;
        }
        return false;
    }

    private static boolean light(Material item) {
        return switch(item) {
            case TORCH, SOUL_TORCH, REDSTONE_TORCH, LANTERN, SOUL_LANTERN, GLOWSTONE, SHROOMLIGHT,
                 SEA_LANTERN, GLOW_BERRIES, OCHRE_FROGLIGHT, VERDANT_FROGLIGHT, PEARLESCENT_FROGLIGHT,
                 JACK_O_LANTERN, LAVA_BUCKET, END_ROD -> true;
            default -> false;
        };
    }

    private int observe(long now,Location feet,Location at,Location lamp,boolean changed) {
        Player focus=owner.player;
        Location eye=focus.getEyeLocation();
        Location head=feet.clone().add(0,headHeight(owner.kind),0);
        Vector toward=head.toVector().subtract(eye.toVector());
        if(changed || ((Entity)focus).isOnGround() || focus.isFlying() || focus.isSwimming()
                || focus.isInsideVehicle() || Math.abs(at.getY()-groundY)>1.5) groundY=at.getY();
        obs[0]=at.getX()-feet.getX();
        obs[1]=at.getY()-feet.getY();
        obs[2]=at.getZ()-feet.getZ();
        obs[3]=-Math.toRadians(eye.getYaw());
        obs[4]=Math.toRadians(eye.getPitch());
        obs[5]=at.getY()-groundY;
        obs[6]=toward.lengthSquared()<1e-8 ? 1 : eye.getDirection().dot(toward.normalize());
        obs[7]=bodies[0].yaw;
        obs[8]=starts[0].getX()-feet.getX();
        obs[9]=starts[0].getZ()-feet.getZ();
        obs[11]=lamp==null ? -1 : at.distance(lamp);
        // Far-away patrols amortize rays. Always sample fresh before a trigger.
        if(changed || age%5==0 || at.distanceSquared(feet)<19*19 || engaged || obs[12]<12
                || event==RoamEvent.THE_IMITATION || event==RoamEvent.THE_HUNT) {
            visible=Scene.sight(eye,head);
            obs[12]=visible ? at.distance(feet) : 1000;
            if(event==RoamEvent.THE_FOURTH_WALKER || event==RoamEvent.THE_GATHERING)
                for(int i=1;i<count;i++) {
                    Location other=bodies[i].feet();
                    if(Scene.sight(eye,other.clone().add(0,headHeight(bodies[i].kind),0))) {
                        obs[12]=Math.min(obs[12],at.distance(other));
                        visible=true;
                    }
                }
        }
        if(goal!=null) {
            double x=goal.getX()-feet.getX(),z=goal.getZ()-feet.getZ();
            obs[13]=Math.hypot(x,z);
            obs[14]=Math.atan2(x,z);
            obs[16]=at.distance(clearing);
        }
        int flags=visible?1:0;
        if(focus.isSprinting()) flags|=2;
        if(focus.isSneaking()) flags|=4;
        var inventory=focus.getInventory();
        if(light(inventory.getItemInMainHand().getType()) || light(inventory.getItemInOffHand().getType())) flags|=8;
        if(forced || !engaged && owner.plugin.roaming.available(focus,owner.kind,now)) flags|=16;
        if(forced) flags|=32;
        if(bodies[0].blocked) flags|=64;
        if(lamp!=null && obs[11]<=6 && Scene.sight(eye,lamp)) flags|=128;
        if(changed) flags|=256;
        if(owner.plugin.history(focus).sinceWalk(owner.plugin.now())<6) flags|=512;
        return flags;
    }

    private boolean reclaim(RoamBody bearer,Location at) {
        bearer.skin.reclaimLantern();
        Location eye=owner.player.getEyeLocation();
        Vector behind=Scene.flat(eye).multiply(-frame[8]);
        Location destination=RoamTerrain.adjust(at.clone().add(behind),bearer.kind,1);
        // No clear space behind the player? The flame still goes out and
        // the eyes appear on the existing body where it came to rest.
        if(destination==null || occupied(destination) ||
                !Scene.sight(eye,destination.clone().add(0,1.3,0))) return true;
        if(!bearer.sync(destination)) return false;
        bearer.yaw=frame[0];
        bearer.motion=0;
        return true;
    }

    private boolean perform(int action,Location at,Location feet) {
        Player focus=owner.player;
        RoamBody lead=bodies[0];
        if((action&REVEAL)!=0) {
            int result=lead.skin.reveal(feet,focus,(int)frame[9]);
            complete=result==0;
            if(result!=1 || !lead.sync(lead.skin.root())) return false;
            lead.face(lead.skin.heading());
            return true;
        }
        if((action&SNUFF)!=0 && !reclaim(lead,at)) return false;
        int pose=(int)frame[2],tick=(int)frame[3];
        int interval=engaged || (action&CLAIM)!=0 || at.distanceSquared(feet)<18*18 ? 2 : 4;
        if(owner.kind==Scare.THE_NEGATIVE && visible && pose==2) interval=1;
        boolean render=age%interval==0 || pose!=previousPose || (action&(CLAIM|RING|SNUFF))!=0
                || (pose==5 && tick==35) || frame[7]!=0;
        for(int i=0;i<count;i++) {
            RoamBody body=bodies[i];
            double[] f=frame;
            if(i!=0) {
                Location from=body.feet(),front=lead.feet();
                if(!Blood.roam_companion(event.ordinal(),body.yaw,at.getX()-from.getX(),at.getZ()-from.getZ(),
                        front.getX()+layout[i*4+1]-layout[1]-from.getX(),
                        front.getZ()+layout[i*4+2]-layout[2]-from.getZ(),frame,follower)) return false;
                f=follower;
                if(f[10]==3 && f[1]>0 && !Scene.sight(focus.getEyeLocation(),from.add(0,headHeight(body.kind),0)))
                    f[1]=0;
            }
            double before=body.stride;
            if(!body.move(f[0],f[1],(action&STRAIGHT)==0)) return false;
            if(render && !body.skin.pose(body.feet(),(int)f[2],(int)f[3],body.stride,body.motion,body.yaw,
                    f[4],f[5],f[6],interval)) return false;
            if(body.stride>before) RoamAudio.step(owner,body,before);
        }
        previousPose=pose;
        return true;
    }

    boolean advance(long now) {
        if(owner.closed) return false;
        if(combat!=null) return combat.advance();
        if(owner.provokedBy!=null) return beginCombat();
        if(age>=lifetime && (!engaged || age>=lifetime+240)) return false;
        for(int i=0;i<count;i++) if(!bodies[i].intact()) return false;
        RoamBody lead=bodies[0];
        Location feet=lead.feet();
        Player next=observer(now,feet);
        if(next==null || !next.isOnline() || next.isDead() || next.isSleeping() || next.getWorld()!=owner.world
                || !forced && !Roaming.participant(next)) return false;
        boolean changed=next!=owner.player;
        Player focus=owner.player=next;
        Location at=focus.getLocation(),lamp=lead.skin.lantern();
        if(at.distanceSquared(feet)>64*64) return false;
        int flags=observe(now,feet,at,lamp,changed);
        int action=Blood.roam_think(owner.kind.ordinal(),event.ordinal(),age,seed,flags,radius,obs,mind,frame);
        if(action<=0 || (action&LIVE)==0) return action==0 && engaged && beginCombat();
        if((action&RING)!=0 && !ring()) return false;
        if(!perform(action,at,feet)) return complete && engaged && beginCombat();
        if(frame[7]!=0) RoamAudio.cue(owner,focus,lead.feet(),lamp,(int)frame[7]);
        pinned=(action&PIN)!=0;
        if((action&CLAIM)!=0) claim();
        if((action&RETURN)!=0) engaged=false;
        int cast=0;
        if(engaged && (visible || (action&SNUFF)!=0) && owner.plugin.settings.flag("player-effects.enabled")
                && Blood.combat_fright(owner.kind.ordinal(),event.ordinal(),(int)frame[9],
                      mind[6]!=0,at.distance(lead.feet()),fright)) {
            cast=(int)fright[6];
            if(cast==0) owner.plugin.impacts.fright(owner,lead,fright);
        }
        if(!owner.closed) lead.projectile(cast);
        age++;
        return !owner.closed;
    }
}
