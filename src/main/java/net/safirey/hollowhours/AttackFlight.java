package net.safirey.hollowhours;

import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

/** A single Blood cast, driven by its owner's tick. The visible tip and the
 * swept collision share the same world coordinates. No separate tasks. */
final class AttackFlight {
    interface Emitter {
        Location socket(int style,double[] point);
    }

    private static final int ICE=3, CONTACT=2, COVER=3;
    private static final double MISS=Double.POSITIVE_INFINITY;
    private final Encounter owner;
    private final RoamBody body;
    private final Emitter rig;
    private final int style;
    private final Player target;
    private final double[] path=new double[11], hit=new double[6], point=new double[4];
    private final double[] rows=new double[14*11];
    private final BlockDisplay[] parts=new BlockDisplay[14];
    private Location start,tip;
    private Vector latch;
    private int age;

    private AttackFlight(Encounter owner,RoamBody body,Emitter rig,int style) {
        this.owner=owner;
        this.body=body;
        this.rig=rig;
        this.style=style;
        target=owner.player;
    }

    /** Zero continues a pending cast. A new cast cannot also strike on release. */
    static AttackFlight tick(AttackFlight active,Encounter owner,RoamBody body,Emitter rig,int style) {
        if(style!=0) {
            if(active!=null) active.close();
            active=rig==null ? null : new AttackFlight(owner,body,rig,style);
        }
        if(active==null) return null;
        try {
            if(active.advance()) return active;
        } catch(Encounter.Unavailable denied) {
            // A vetoed display spawn cancels the projectile, including its hit.
        }
        active.close();
        return null;
    }

    private Location along(double distance) {
        return start.clone().add(path[0]*distance,path[1]*distance,path[2]*distance);
    }

    private boolean advance() {
        if(owner.closed || target!=owner.player || !Roaming.participant(target)
                || target.getWorld()!=owner.world || body!=null && body.concealed()) return false;
        Location socket=rig.socket(style,point);
        if(socket==null || !Scene.loaded(socket)) return false;
        if(start==null) {
            start=socket.clone();
            tip=start.clone();
            Vector aim=target.getBoundingBox().getCenter().subtract(start.toVector());
            return Blood.combat_throw(style,aim.getX(),aim.getY(),aim.getZ(),path)
                    && render(socket,true);
        }
        age++;
        if(!Scene.loaded(start) || !Scene.loaded(tip)) return false;
        if(style==ICE) socket=start;
        boolean outbound=path[8]==0;
        double wall=MISS,player=MISS;
        if(outbound) {
            Location next=along(path[7]);
            wall=FlightTrace.block(tip,next);
            player=FlightTrace.player(target,tip,next,path[5]);
        }
        int result=Blood.combat_flight(style,wall,player,path,hit);
        if(result==0) return false;
        if(outbound) {
            tip=along(path[6]);
            if(result==CONTACT && style!=ICE)
                latch=tip.toVector().subtract(target.getLocation().toVector());
        } else if(path[8]>0 && latch!=null) {
            tip=target.getLocation().add(latch);
        }
        if(!Scene.loaded(tip) || socket.distanceSquared(tip)>16*16) return false;
        // Check the whole cord for a closing door, not just its advancing
        // tip. A struck wall is a valid endpoint while the cord retracts.
        if(style!=ICE && !Scene.sight(socket,tip)) return false;
        if(!render(socket,result==CONTACT || result==COVER)) return false;
        if(result==CONTACT || result==COVER) {
            land(result==CONTACT);
            if(result==CONTACT) owner.plugin.impacts.flight(owner,body,socket,hit);
        }
        return !owner.closed;
    }

    private boolean render(Location socket,boolean snap) {
        Vector reach=tip.toVector().subtract(socket.toVector()).multiply(path[10]);
        int n=Blood.combat_cord(style,age,path[9],reach.getX(),reach.getY(),reach.getZ(),rows);
        if(n<=0 || n>parts.length) return false;
        // Root every display at the launch point. The rope follows its moving
        // attachment independently of the locked direction of the projectile.
        for(int i=0;i<n;i++) {
            int k=i*11, material=(int)rows[k];
            BlockDisplay part=parts[i];
            if(part==null) {
                part=parts[i]=Displays.block(owner,start,Apparitions.MATERIAL[material]);
                if(material>=26 && material<=30 || material==46) part.setBrightness(Apparitions.LIT);
            }
            if(!part.isValid() || part.getWorld()!=owner.world) return false;
            rows[k+4]+=socket.getX()-start.getX();
            rows[k+5]+=socket.getY()-start.getY();
            rows[k+6]+=socket.getZ()-start.getZ();
            Displays.part(part,rows,k+1,snap ? 0 : 1);
        }
        return true;
    }

    private void land(boolean connected) {
        Sound sound=switch(style) {
            case ICE -> Sound.BLOCK_GLASS_BREAK;
            case 1 -> Sound.BLOCK_CHAIN_HIT;
            case 5 -> Sound.ITEM_SHEARS_SNIP;
            case 6 -> Sound.ITEM_TRIDENT_HIT;
            default -> Sound.BLOCK_TRIPWIRE_CLICK_ON;
        };
        float volume=(float)owner.plugin.settings.get(body==null ? owner.kind : body.kind,"volume");
        if(volume>0) owner.world.playSound(tip,sound,SoundCategory.HOSTILE,volume*.55f,connected ? .74f : 1.14f);
        if(style==ICE) owner.world.spawnParticle(Particle.SNOWFLAKE,tip,8,.09,.09,.09,.027);
        else if(style==1) owner.world.spawnParticle(Particle.SOUL_FIRE_FLAME,tip,3,.06,.06,.06,.008);
    }

    void close() {
        for(BlockDisplay part:parts) if(part!=null) owner.retireProp(part);
    }
}
