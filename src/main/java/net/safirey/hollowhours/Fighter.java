package net.safirey.hollowhours;

import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

/** Binds one living, hittable body to the per-creature Blood combat state. */
final class Fighter {
    private static final int LIVE=1, FOLLOW=2, HIT=4, HIDE=8, BLINK=16, SHOW=32, ECHO=64, CAST=128;
    final RoamBody body;
    private final CombatGroup group;
    private final Encounter owner;
    private final RoamPursuit path=new RoamPursuit();
    private final double[] obs=new double[12], mind=new double[16], frame=new double[18];
    private final int rank,abilities;
    private int age;
    private Location known;

    Fighter(CombatGroup group,RoamBody body,int rank) {
        this.group=group;
        this.owner=group.owner;
        this.body=body;
        this.rank=rank;
        Settings s=owner.plugin.settings;
        abilities=s.abilities(body.kind);
        obs[6]=s.number("combat.ability-cooldown-scale");
        obs[7]=s.number("combat.melee-damage");
        obs[9]=s.number("combat.disengage-distance");
        obs[10]=Blood.hour_ticks(s.number("combat.lose-sight-seconds"));
        known=owner.player.getLocation();
    }

    private boolean see(Player player,Location from,Location target) {
        Location eye=player.getEyeLocation();
        Location chest=from.clone().add(0,1.30,0);
        boolean sight=Scene.sight(chest,eye);
        if(sight) known=target.clone();
        Vector to=chest.toVector().subtract(eye.toVector());
        obs[0]=known.getX()-from.getX();
        obs[1]=known.getY()-from.getY();
        obs[2]=known.getZ()-from.getZ();
        obs[3]=body.yaw;
        obs[4]=-Math.toRadians(eye.getYaw());
        obs[5]=owner.blows.getOrDefault(body,0.0);
        obs[8]=from.distance(target);
        obs[11]=to.lengthSquared()<1e-8 ? 1 : eye.getDirection().dot(to.normalize());
        return sight;
    }

    // Only the two blinkers and a shedding Moult request a relocation.
    // The test is repeated at release so a new wall can still stop it.
    private boolean blink(Location before,Location target) {
        boolean flank=frame[16]>0;
        Location center=flank ? target : before;
        Location sight=flank ? owner.player.getEyeLocation() : before.clone().add(0,1.3,0);
        double radius=Math.abs(frame[16]);
        for(double turn:new double[]{0,.39,-.39,.81,-.81}) {
            double yaw=frame[17]+turn;
            Location guess=center.clone().add(radius*Math.sin(yaw),0,radius*Math.cos(yaw));
            Location next=RoamTerrain.adjust(guess,body.kind,1);
            if(next==null || !group.free(next,body)
                    || !Scene.sight(sight,next.clone().add(0,1.30,0))) continue;
            if(!body.sync(next)) return false;
            body.face(Math.atan2(target.getX()-next.getX(),target.getZ()-next.getZ()));
            body.motion=0;
            path.reset();
            return true;
        }
        // Keep the original position when no legal landing remains.
        return true;
    }

    boolean advance() {
        if(!body.intact() || owner.closed) return false;
        Player player=owner.player;
        Location start=body.feet(),target=player.getLocation();
        if(target.getWorld()!=owner.world || !Scene.loaded(start) || !Scene.loaded(target)) return false;
        boolean visible=see(player,start,target);
        int flags=(visible?1:0) | (abilities<<1) | (body.blocked?8:0);
        int action=Blood.combat_think(body.kind.ordinal(),age,rank,flags,obs,mind,frame);
        if(action<=0 || (action&LIVE)==0) return false;
        int slot=(int)frame[2],phase=(int)frame[3],tick=(int)frame[4];
        boolean hop=(action&BLINK)!=0;
        boolean hide=(action&HIDE)!=0;
        if((hide || hop) && !body.concealed() && !body.conceal(true)) return false;
        if(hop && !blink(start,target)) return false;
        boolean chase=(action&FOLLOW)!=0;
        double yaw=hop ? body.yaw : frame[0];
        if(chase && frame[1]>0) yaw=path.heading(body,known,yaw,visible,age);
        else if(phase==1 && tick==0) path.reset();
        double oldStride=body.stride;
        if(!body.move(yaw,frame[1],chase)) return false;
        Location at=body.feet();
        if(phase!=0 || hop || age%2==0) {
            if(!body.skin.fight(at,slot,phase,frame[5],body.stride,body.motion,body.yaw,
                    hop ? 0 : frame[6],phase==0?2:1)) return false;
        }
        if((hop || (action&SHOW)!=0) && !body.conceal(false)) return false;
        if((action&ECHO)!=0) group.copies(body,start,(int)frame[14],(int)frame[15]);
        if(body.stride>oldStride && !body.concealed()) RoamAudio.step(owner,body,oldStride);
        CombatCues.play(owner,body,slot,phase,tick);
        body.projectile((action&CAST)!=0 ? (int)frame[7] : 0);
        if(owner.closed) return false;
        if((action&HIT)!=0 && visible && !body.concealed() && player.getWorld()==owner.world
                && Scene.sight(at.clone().add(0,1.30,0),player.getEyeLocation()))
            owner.plugin.impacts.strike(owner,body,frame,8);
        age++;
        return !owner.closed;
    }
}
