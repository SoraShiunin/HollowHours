package net.safirey.hollowhours;

import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

/** Applies a Blood impact exactly once to the witness, on the server thread.
 * Native damage preserves armour, shields, invulnerability frames and event vetoes. */
final class PlayerImpact {
    private static final class Contact {
        final Player target;
        final Entity source;
        boolean accepted;
        Contact(Player target,Entity source) { this.target=target; this.source=source; }
    }
    private Contact current;

    boolean authorized(Entity attacker,Entity victim) {
        return current!=null && current.target==victim && current.source==attacker;
    }

    boolean applying(Entity victim) { return current!=null && current.target==victim; }

    void observed(EntityDamageEvent event,Entity attacker) {
        if(authorized(attacker,event.getEntity()))
            current.accepted=!event.isCancelled() && event.getFinalDamage()>0;
    }

    static boolean damageEnabled(Settings settings) {
        return settings.effects("damage") && settings.number("player-effects.damage-scale")>0;
    }
    static boolean movementEnabled(Settings settings) {
        return settings.effects("movement") && settings.number("player-effects.movement-scale")>0;
    }
    private static boolean present(Encounter e) {
        Player p=e.player;
        return !e.closed && p.isOnline() && !p.isDead() && !p.isSleeping()
                && p.getWorld()==e.world && p.getGameMode()!=GameMode.SPECTATOR;
    }

    void scripted(Encounter e,double[] row) {
        if(!present(e) || !e.plugin.settings.effects("scripted")) return;
        Location source=null;
        if(!e.staged.isEmpty()) source=e.staged.values().iterator().next().feet();
        else if(!e.entities.isEmpty()) source=e.entities.iterator().next().getLocation();
        else if(!e.props.isEmpty()) source=e.props.iterator().next().getLocation();
        apply(e,null,source,row,0);
    }

    void gift(Encounter e,int ticks) {
        if(present(e) && e.plugin.settings.effects("scripted")) status(e,1,ticks,0);
    }

    void fright(Encounter e,RoamBody body,double[] row) {
        if(present(e) && e.plugin.settings.flag("player-effects.enabled") && !body.concealed())
            apply(e,body.actor(),body.feet(),row,0);
    }

    void strike(Encounter e,RoamBody attacker,double[] row,int offset) {
        if(!present(e) || !e.plugin.settings.combat(attacker.kind) || !attacker.hittable()) return;
        apply(e,attacker.actor(),attacker.feet(),row,offset);
    }

    void flight(Encounter e,RoamBody body,Location socket,double[] row) {
        if(!present(e) || !e.plugin.settings.flag("player-effects.enabled")) return;
        if(body==null) {
            if(e.plugin.settings.effects("scripted")) apply(e,null,socket,row,0);
        } else if(!body.concealed() && (!e.fighting || body.hittable() && e.plugin.settings.combat(body.kind))) {
            apply(e,body.actor(),socket,row,0);
        }
    }

    private void apply(Encounter e,Entity source,Location origin,double[] row,int offset) {
        Player target=e.player;
        Settings s=e.plugin.settings;
        boolean creative=target.getGameMode()==GameMode.CREATIVE;
        if(target.isInvulnerable() && !creative) return;
        double damage=row[offset]*s.number("player-effects.damage-scale");
        if(damage>0 && s.effects("damage") && !creative) {
            Contact previous=current, hit=new Contact(target,source);
            current=hit;
            try {
                if(source==null) target.damage(damage);
                else target.damage(damage,source);
            } finally { current=previous; }
            // A cancelled or blocked weapon strike cannot carry its effects through.
            if(!hit.accepted || !present(e)) return;
        }
        status(e,(int)row[offset+1],(int)row[offset+2],(int)row[offset+3]);
        if(!present(e) || !movementEnabled(s) || target.isInsideVehicle() || target.isFlying()) return;
        double scale=s.number("player-effects.movement-scale");
        double push=Math.clamp(row[offset+4]*scale,-1.45,1.65);
        double lift=Math.clamp(row[offset+5]*scale,0,.68);
        if(push==0 && lift==0) return;
        Location at=target.getLocation();
        Vector away=origin==null ? new Vector() : at.toVector().subtract(origin.toVector()).setY(0);
        if(away.lengthSquared()<1e-5) away=Scene.flat(at).multiply(-1);
        Vector motion=target.getVelocity();
        if(push!=0) {
            Vector impulse=away.normalize().multiply(push);
            motion.setX(impulse.getX());
            motion.setZ(impulse.getZ());
        }
        if(lift>0) motion.setY(Math.max(motion.getY(),lift));
        target.setVelocity(motion);
    }

    private void status(Encounter e,int effect,int duration,int amplifier) {
        Settings s=e.plugin.settings;
        if(effect==0 || !s.effects("status") || duration<=0) return;
        int ticks=(int)Math.round(duration*s.number("player-effects.duration-scale"));
        if(ticks<=0) return;
        Player player=e.player;
        if(effect==6) {
            // Damage comes from the explicit strike. Frost stays below the
            // vanilla damage threshold and never decreases existing cold.
            int frost=Math.min(ticks,player.getMaxFreezeTicks()-1);
            if(frost>player.getFreezeTicks()) player.setFreezeTicks(frost);
            return;
        }
        if(effect==7 && !damageEnabled(s) || effect==9 && !movementEnabled(s)) return;
        PotionEffectType type=switch(effect) {
            case 1 -> PotionEffectType.DARKNESS;
            case 2 -> PotionEffectType.SLOWNESS;
            case 3 -> PotionEffectType.WEAKNESS;
            case 4 -> PotionEffectType.BLINDNESS;
            case 5 -> PotionEffectType.MINING_FATIGUE;
            case 7 -> PotionEffectType.POISON;
            case 8 -> PotionEffectType.NAUSEA;
            case 9 -> PotionEffectType.LEVITATION;
            case 10 -> PotionEffectType.HUNGER;
            default -> null;
        };
        if(type==null) return;
        PotionEffect active=player.getPotionEffect(type);
        if(active!=null && (active.getAmplifier()>amplifier ||
                active.getAmplifier()==amplifier && (active.isInfinite() || active.getDuration()>=ticks))) return;
        player.addPotionEffect(new PotionEffect(type,ticks,amplifier,false,false,true));
    }
}
