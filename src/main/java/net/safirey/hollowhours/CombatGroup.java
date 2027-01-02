package net.safirey.hollowhours;

import java.util.ArrayList;
import java.util.List;
import org.bukkit.Location;
import org.bukkit.entity.Player;

/** A single witness, independent health and decision clocks, and a bounded
 * pool of short-lived decoys. Death of one member does not end a group fight. */
final class CombatGroup {
    final Encounter owner;
    private final int lifetime;
    private final List<Fighter> fighters=new ArrayList<>(4);
    private final List<Echo> echoes=new ArrayList<>(2);
    private int age;

    CombatGroup(Encounter owner,RoamBody[] bodies,int count,int lifetime) {
        this.owner=owner;
        this.lifetime=lifetime;
        owner.fighting=true;
        for(int i=0;i<count && !owner.closed;i++) {
            RoamBody b=bodies[i];
            b.cancelProjectile();
            if(b.intact() && b.hittable() && b.skin.enterCombat(b.feet(),b.yaw)) {
                fighters.add(new Fighter(this,b,fighters.size()));
            } else {
                if(b.actor().isDead()) CombatCues.fade(owner,b,true);
                b.close();
            }
        }
    }

    int population() { return fighters.size()+echoes.size(); }

    boolean near(Location at,double radiusSq) {
        for(Fighter f:fighters) if(at.distanceSquared(f.body.feet())<=radiusSq) return true;
        for(Echo echo:echoes) if(at.distanceSquared(echo.body.feet())<=radiusSq) return true;
        return false;
    }

    boolean free(Location at,RoamBody self) {
        for(Player p:owner.world.getPlayers())
            if(Roaming.participant(p) && p.getLocation().distanceSquared(at)<1.55) return false;
        for(RoamBody member:owner.bodies.values())
            if(member!=self && member.actor().isValid() && at.distanceSquared(member.feet())<1.23) return false;
        return true;
    }

    void copies(RoamBody summoner,Location origin,int count,int life) {
        for(int i=0;i<count && echoes.size()<2 && !owner.closed;i++) {
            if(!owner.forced && owner.plugin.roaming.room(owner.world,origin)<1) break;
            Echo echo=new Echo(summoner,i,life);
            try {
                if(echo.place(origin)) echoes.add(echo);
            } catch(Encounter.Unavailable ignored) {
                // Refusing a bonus spawn should not abort the summoner's fight.
            } finally {
                if(echo.body!=null && !echoes.contains(echo)) echo.body.close();
            }
        }
    }

    boolean advance() {
        Player victim=owner.player;
        if(owner.closed || age++>=lifetime || !Roaming.participant(victim)
                || victim.getWorld()!=owner.world) return false;
        for(var it=fighters.iterator();it.hasNext();) {
            Fighter fighter=it.next();
            if(!fighter.advance()) {
                if(owner.closed) return false;
                it.remove();
                CombatCues.fade(owner,fighter.body,fighter.body.actor().isDead());
                fighter.body.close();
            }
        }
        owner.blows.clear();
        for(var it=echoes.iterator();it.hasNext();) {
            Echo echo=it.next();
            if(!echo.advance()) {
                it.remove();
                CombatCues.fade(owner,echo.body,false);
                echo.body.close();
            }
        }
        return !fighters.isEmpty();
    }

    private final class Echo {
        final RoamBody summoner;
        final int index,life;
        final double[] pose=new double[7];
        RoamBody body;
        int tick;
        Echo(RoamBody summoner,int index,int life) {
            this.summoner=summoner;
            this.index=index;
            this.life=life;
        }

        boolean place(Location origin) {
            if(!Blood.combat_echo(summoner.kind.ordinal(),index,0,0,summoner.yaw,true,pose)) return false;
            double sin=Math.sin(summoner.yaw),cos=Math.cos(summoner.yaw);
            for(double scale:new double[]{1,.78,1.3}) {
                Location probe=origin.clone().add(scale*(pose[5]*cos+pose[6]*sin),0,scale*(pose[6]*cos-pose[5]*sin));
                Location spot=RoamTerrain.adjust(probe,summoner.kind,1);
                if(spot==null || !free(spot,null) ||
                        !Scene.sight(origin.clone().add(0,1.2,0),spot.clone().add(0,1.2,0))) continue;
                body=new RoamBody(owner,summoner.kind,spot,summoner.yaw,true);
                return body.skin.pose(spot,(int)pose[2],0,0,0,body.yaw,0,0,0,0);
            }
            return false;
        }

        boolean advance() {
            if(++tick>=life || !summoner.actor().isValid() || summoner.actor().isDead() || !body.intact())
                return false;
            Location spot=body.feet(),target=owner.player.getLocation();
            double heading=body.kind==Scare.THE_MOULT ? body.yaw :
                    Math.atan2(target.getX()-spot.getX(),target.getZ()-spot.getZ());
            boolean visible=Scene.sight(spot.clone().add(0,1.25,0),owner.player.getEyeLocation());
            if(!Blood.combat_echo(body.kind.ordinal(),index,tick,spot.distance(target),heading,visible,pose)
                    || !body.move(pose[0],pose[1],true)) return false;
            return tick%2!=0 || body.skin.pose(body.feet(),(int)pose[2],(int)pose[3],body.stride,body.motion,
                    body.yaw,pose[4],0,0,2);
        }
    }
}
