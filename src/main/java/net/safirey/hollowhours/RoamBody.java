package net.safirey.hollowhours;

import java.util.List;
import org.bukkit.Location;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.WanderingTrader;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

/**
 * One real, passive server mob underneath a Blood display rig. Its position
 * is authoritative. Blood chooses the steps and Spigot validates the path.
 */
final class RoamBody {
    final Scare kind;
    final RoamSkin skin;
    double yaw, stride, motion;
    boolean blocked;

    private final Encounter encounter;
    private final WanderingTrader actor;
    private final boolean combat;
    private final double[] steering = new double[8];
    private final double[] probes = new double[7*3];
    private final Location planted;
    private int nextExemptions;
    private boolean hidden, lost, closed;
    private AttackFlight flight;

    void projectile(int style) {
        if(style!=0 || flight!=null)
            flight=AttackFlight.tick(flight,encounter,this,skin,style);
    }

    void cancelProjectile() {
        if(flight!=null) flight.close();
        flight=null;
    }

    RoamBody(Encounter e, Scare kind, Location start, double yaw) {
        this(e,kind,start,yaw,false);
    }

    RoamBody(Encounter e, Scare kind, Location start, double yaw, boolean decoy) {
        this.encounter=e;
        this.kind=kind;
        this.yaw=yaw;
        if (!Double.isFinite(yaw) || !finite(start) || !RoamTerrain.valid(start,kind))
            throw new Encounter.Unavailable("The roaming creature needs clear ground.");
        combat=e.plugin.settings.combat(kind);
        double hp=combat ? e.plugin.settings.number("roaming.creatures."+kind.id+".health") : 20;
        double max=decoy ? 1 : (Double.isFinite(hp) && hp>=1 && hp<=200 ? hp : 20);
        planted=start.clone();
        planted.setYaw(rotation(yaw));
        planted.setPitch(0);
        // Encounter.spawn disables AI, gravity, pickups, equipment, sound and persistence.
        // A combat carrier must be tracked by the client for a normal sword swing,
        // and Spigot requires collidable=true for arrows to find the native hitbox.
        actor=e.spawn(planted.clone(),WanderingTrader.class,trader->{
            trader.setAdult();
            trader.setBreed(false);
            trader.setAgeLock(true);
            trader.setDespawnDelay(0);
            trader.setRecipes(List.of());
            // Vanilla kill messages can name the attacking creature.
            trader.setCustomName(RoamEvent.title(kind));
            trader.setCustomNameVisible(false);
            trader.setInvisible(true);
            trader.setGlowing(false);
            trader.setVisualFire(false);
            trader.setFireTicks(0);
            trader.setInvulnerable(!combat);
            trader.setCollidable(combat);
            trader.setVisibleByDefault(combat);
            attribute(trader,Attribute.KNOCKBACK_RESISTANCE,1);
            attribute(trader,Attribute.EXPLOSION_KNOCKBACK_RESISTANCE,1);
            attribute(trader,Attribute.BURNING_TIME,0);
            double height=trader.getHeight();
            if (height>0) attribute(trader,Attribute.SCALE,
                    Math.clamp((RoamTerrain.eyes(kind)+.2)/height,1,1.3));
            var health=trader.getAttribute(Attribute.MAX_HEALTH);
            if (health==null) throw new Encounter.Unavailable("Missing creature health attribute.");
            health.setBaseValue(max);
            // Even a partially charged punch can break an illusion.
            trader.setHealth(decoy ? .01 : Math.min(max,health.getValue()));
        });
        if (!at(planted)) {
            e.retire(actor);
            throw new Encounter.Unavailable("The server moved the roaming creature during spawn.");
        }
        skin=new RoamSkin(e,kind,actor.getLocation());
        e.bodies.put(actor.getUniqueId(),this);
        settle();
    }

    private static void attribute(LivingEntity mob, Attribute attribute, double value) {
        var instance=mob.getAttribute(attribute);
        if (instance!=null && Double.isFinite(value)) instance.setBaseValue(value);
    }

    private boolean finite(Location at) {
        return at!=null && at.getWorld()==encounter.world && Double.isFinite(at.getX())
                && Double.isFinite(at.getY()) && Double.isFinite(at.getZ());
    }

    private static float rotation(double yaw) {
        return (float)-Math.toDegrees(yaw%(2*Math.PI));
    }

    LivingEntity actor() { return actor; }
    boolean concealed() { return hidden; }
    boolean hittable() { return combat && !hidden && alive() && !actor.isInvulnerable(); }

    boolean conceal(boolean hidden) {
        if (!alive()) return false;
        if (hidden==this.hidden) return skin.intact();
        // Remove the hitbox before the rig disappears. Restore it only after
        // every visible piece has been placed at the new location.
        if (hidden) {
            this.hidden=true;
            actor.setInvulnerable(true);
            actor.setCollidable(false);
            actor.setVisibleByDefault(false);
            actor.getCollidableExemptions().clear();
            return skin.conceal(true);
        }
        if (!skin.conceal(false) || !alive()) return false;
        this.hidden=false;
        if (combat) {
            nextExemptions=0;
            settle();
            if (!alive()) return false;
            actor.setCollidable(true);
            actor.setVisibleByDefault(true);
            actor.setInvulnerable(false);
        }
        return true;
    }

    void face(double yaw) {
        if (!Double.isFinite(yaw) || !alive()) return;
        this.yaw=yaw;
        actor.setRotation(rotation(yaw),0);
    }

    Location feet() {
        return actor.getLocation();
    }

    private boolean alive() {
        return !closed && !lost && !encounter.closed && actor.isValid() && !actor.isDead()
                && actor.getWorld()==encounter.world && !actor.isInsideVehicle()
                && !actor.hasAI() && !actor.hasGravity();
    }

    private boolean at(Location target) {
        return alive() && actor.getLocation().distanceSquared(target)<1e-8;
    }

    boolean intact() {
        settle();
        return alive() && skin.intact();
    }

    /** Keep vanilla impulses from separating the native hitbox from its rig. */
    void settle() {
        if (!alive()) return;
        double speedSq=actor.getVelocity().lengthSquared();
        if (!Double.isFinite(speedSq) || speedSq>1e-12) actor.setVelocity(new Vector());
        if (actor.getFireTicks()>0) actor.setFireTicks(0);
        if (actor.hasPotionEffect(PotionEffectType.GLOWING)) actor.removePotionEffect(PotionEffectType.GLOWING);
        if (actor.isGlowing()) actor.setGlowing(false);
        if (!actor.isInvisible()) actor.setInvisible(true);
        Location here=actor.getLocation();
        if (!finite(here) || (here.distanceSquared(planted)>1e-8 &&
                (!RoamTerrain.valid(planted,kind) || !place(here,planted)))) {
            lost=true;
            return;
        }
        // Living neighbours can pass through without turning off projectile
        // selection. Exemptions are local to this temporary mob.
        if (combat && !hidden && actor.getTicksLived()>=nextExemptions) {
            nextExemptions=actor.getTicksLived()+4;
            var exempt=actor.getCollidableExemptions();
            exempt.clear();
            for (var nearby:actor.getNearbyEntities(4,3,4))
                if (nearby instanceof LivingEntity) exempt.add(nearby.getUniqueId());
        }
    }

    // Both roaming steps and in-place reveals use the encounter's guarded
    // teleport. A cancellation or a redirect must not separate rig and body.
    private boolean place(Location from, Location to) {
        double distanceSq=from.distanceSquared(to);
        if (!Double.isFinite(distanceSq)) return false;
        if (distanceSq>=1e-12) {
            Location destination=to.clone();
            destination.setYaw(rotation(yaw));
            destination.setPitch(0);
            if (!encounter.moveRoamer(actor,destination) || !at(to)) return false;
            if (distanceSq>2) nextExemptions=0;
        }
        planted.setX(to.getX());
        planted.setY(to.getY());
        planted.setZ(to.getZ());
        return true;
    }

    /** The reveal has already constrained its animated root to the clear lane. */
    boolean sync(Location feet) {
        return alive() && finite(feet)
                && RoamTerrain.valid(feet,kind) && place(actor.getLocation(),feet);
    }

    /** Heading is absolute in Blood coordinates (+Z forward), speed is blocks per tick. */
    boolean move(double heading, double speed, boolean detour) {
        settle();
        if (!alive() || !Double.isFinite(heading) || !Double.isFinite(speed)) return false;
        Location from=actor.getLocation();
        if (!RoamTerrain.valid(from,kind)) return false;
        steering[0]=yaw;
        steering[1]=stride;
        steering[2]=motion;
        int count=Blood.roam_motion(heading,speed,detour,steering,probes);
        if (count<0 || count>probes.length/3) return false;
        int selected=-1;
        for (int i=0;i<count;i++) {
            Location guess=from.clone().add(probes[3*i],0,probes[3*i+1]);
            Location next=RoamTerrain.step(from,guess,kind);
            if (next==null) continue;
            if (!place(from,next)) return false;
            selected=i;
            break;
        }
        blocked=count>0 && selected<0;
        if (!Blood.roam_step(selected,steering,probes)) return false;
        face(steering[0]);
        stride=steering[1];
        motion=steering[2];
        return true;
    }

    void close() {
        if (closed) return;
        closed=true;
        try {
            cancelProjectile();
            skin.clear();
        } finally {
            encounter.retire(actor);
        }
    }
}
