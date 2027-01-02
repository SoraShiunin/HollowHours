package net.safirey.hollowhours;

import org.bukkit.*;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.entity.*;
import org.bukkit.event.player.*;
import org.bukkit.event.vehicle.*;

final class Protections implements Listener {
    private final HollowHours plugin;
    Protections(HollowHours plugin) { this.plugin=plugin; }
    private Encounter actor(Entity entity) { return entity==null?null:plugin.actors.get(entity.getUniqueId()); }
    private boolean tagged(Entity entity) { return actor(entity)!=null; }
    private RoamBody body(Entity entity) {
        Encounter scene=actor(entity);
        return scene==null ? null : scene.bodies.get(entity.getUniqueId());
    }
    private static Player attacker(Entity entity) {
        if(entity instanceof Player p) return p;
        if(entity instanceof Projectile arrow && arrow.getShooter() instanceof Player p) return p;
        return null;
    }
    private boolean miner(Encounter e) { return e!=null && Blood.hour_miner(e.kind.ordinal(),e.hit); }
    private int role(Encounter scene) { return scene==null?-1:miner(scene)?1:0; }

    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true)
    public void filter(EntityDamageEvent ev) {
        Encounter victim=actor(ev.getEntity());
        if (ev instanceof EntityDamageByEntityEvent attack) {
            Entity attacker=attack.getDamager();
            Encounter source=actor(attacker);
            RoamBody body=body(ev.getEntity());
            if(body!=null) {
                Player player=attacker(attacker);
                boolean weapon=ev.getCause()==EntityDamageEvent.DamageCause.ENTITY_ATTACK
                        || ev.getCause()==EntityDamageEvent.DamageCause.ENTITY_SWEEP_ATTACK
                        || ev.getCause()==EntityDamageEvent.DamageCause.PROJECTILE;
                if(!weapon || !body.hittable() || player==null || !Roaming.participant(player)
                        || player.getWorld()!=victim.world) ev.setCancelled(true);
                return;
            }
            if(source!=null && plugin.impacts.authorized(attacker,ev.getEntity()) && victim==null) return;
            if(attacker instanceof Projectile projectile && projectile.getShooter() instanceof Entity shooter)
                source=actor(shooter);
            if(miner(source) && ev.getEntity() instanceof Player) {
                if(!plugin.settings.effects("scripted") || !PlayerImpact.damageEnabled(plugin.settings)) {
                    ev.setCancelled(true);
                    return;
                }
                double scale=plugin.settings.number("player-effects.damage-scale");
                if(scale!=1) ev.setDamage(ev.getDamage()*scale);
            }
            if ((victim!=null || source!=null) && !Blood.hour_damage(role(source), role(victim),
                    ev.getCause()==EntityDamageEvent.DamageCause.ENTITY_ATTACK, ev.getEntity() instanceof Player)) {
                ev.setCancelled(true);
            }
        } else if(victim!=null) ev.setCancelled(true);
    }

    @EventHandler(priority=EventPriority.MONITOR)
    public void observeDamage(EntityDamageEvent ev) {
        if(plugin.impacts.applying(ev.getEntity()))
            plugin.impacts.observed(ev,ev instanceof EntityDamageByEntityEvent by ? by.getDamager() : null);
    }

    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true)
    public void knockback(EntityKnockbackEvent ev) {
        if(body(ev.getEntity())!=null) { ev.setCancelled(true); return; }
        if(!(ev.getEntity() instanceof Player)) return;
        // Blood owns the impulse for each contact. Avoid an additional
        // automatic shove, especially for pulls and movement-disabled worlds.
        if(plugin.impacts.applying(ev.getEntity())) { ev.setCancelled(true); return; }
        if(ev instanceof EntityKnockbackByEntityEvent by) {
            Encounter source=actor(by.getSourceEntity());
            // The first successful miner hit can already have marked its
            // encounter resolved when Spigot dispatches the knockback.
            if(source!=null && source.kind==Scare.FORGOTTEN_MINER
                    && (!PlayerImpact.movementEnabled(plugin.settings) || !plugin.settings.effects("scripted")))
                ev.setCancelled(true);
        }
    }

    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true)
    public void carrierEffect(EntityPotionEffectEvent ev) {
        if(body(ev.getEntity())!=null && ev.getNewEffect()!=null) ev.setCancelled(true);
    }

    // Do not cancel or reverse a successful hit. Remove on the next tick, after damage resolves.
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true)
    public void landed(EntityDamageByEntityEvent ev) {
        if(ev.getFinalDamage()<=0) return;
        RoamBody victim=body(ev.getEntity());
        if(victim!=null) {
            Player player=attacker(ev.getDamager());
            if(player!=null) actor(ev.getEntity()).struck(victim,player,ev.getFinalDamage());
            return;
        }
        Encounter e=actor(ev.getDamager());
        if(!miner(e)) e=actor(ev.getEntity());
        if(miner(e)) {
            e.hit=true;
            smoke(e.entities.iterator().next());
        }
    }
    private void smoke(Entity entity) {
        entity.getWorld().spawnParticle(Particle.LARGE_SMOKE,entity.getLocation().add(0,1,0),24,.35,.55,.35,.04);
    }
    @EventHandler(priority=EventPriority.HIGHEST)
    public void death(EntityDeathEvent ev) {
        if(tagged(ev.getEntity())) { ev.getDrops().clear(); ev.setDroppedExp(0); }
    }
    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true)
    public void target(EntityTargetLivingEntityEvent ev) {
        if (ev.getTarget()==null) return;
        Encounter e=actor(ev.getEntity());
        if(tagged(ev.getTarget()) || (e!=null && !(miner(e) && ev.getTarget() instanceof Player)))
            ev.setCancelled(true);
    }
    @EventHandler(ignoreCancelled=true)
    public void shoot(EntityShootBowEvent ev) { if(tagged(ev.getEntity())) ev.setCancelled(true); }
    @EventHandler(ignoreCancelled=true)
    public void pickup(EntityPickupItemEvent ev) { if(tagged(ev.getEntity())) ev.setCancelled(true); }
    @EventHandler(ignoreCancelled=true)
    public void drop(EntityDropItemEvent ev) { if(tagged(ev.getEntity())) ev.setCancelled(true); }
    @EventHandler(ignoreCancelled=true)
    public void burn(EntityCombustEvent ev) { if(tagged(ev.getEntity())) ev.setCancelled(true); }
    @EventHandler(ignoreCancelled=true)
    public void transform(EntityTransformEvent ev) { if(tagged(ev.getEntity())) ev.setCancelled(true); }
    @EventHandler(ignoreCancelled=true)
    public void use(PlayerInteractEntityEvent ev) { if(tagged(ev.getRightClicked())) ev.setCancelled(true); }
    @EventHandler(ignoreCancelled=true)
    public void useAt(PlayerInteractAtEntityEvent ev) { if(tagged(ev.getRightClicked())) ev.setCancelled(true); }
    @EventHandler(ignoreCancelled=true)
    public void take(PlayerArmorStandManipulateEvent ev) { if(tagged(ev.getRightClicked())) ev.setCancelled(true); }
    @EventHandler(ignoreCancelled=true)
    public void ride(VehicleEnterEvent ev) {
        Encounter vehicle=actor(ev.getVehicle());
        Encounter rider=actor(ev.getEntered());
        if ((vehicle!=null || rider!=null) && !Blood.hour_vehicle(vehicle!=null,
                rider==null?-1:rider.kind.ordinal(),rider==vehicle)) ev.setCancelled(true);
    }
    @EventHandler(ignoreCancelled=true)
    public void collision(VehicleEntityCollisionEvent ev) {
        if(tagged(ev.getVehicle())) ev.setCancelled(true);
    }
    @EventHandler(ignoreCancelled=true)
    public void teleport(EntityTeleportEvent ev) {
        Encounter e=actor(ev.getEntity());
        if(e==null) return;
        if(e.roaming && !(ev.getEntity() instanceof Display)) {
            if(!e.moving(ev.getEntity()) || ev.getTo()==null || ev.getTo().getWorld()!=e.world
                    || !Scene.loaded(ev.getTo())) ev.setCancelled(true);
            return;
        }
        if(!Blood.hour_movable(e.kind.ordinal(),e.chapter!=null,ev.getEntity() instanceof Enderman,
                ev.getEntity() instanceof Display)) ev.setCancelled(true);
    }
    @EventHandler(ignoreCancelled=true)
    public void leash(PlayerLeashEntityEvent ev) { if(tagged(ev.getEntity())) ev.setCancelled(true); }
    @EventHandler(ignoreCancelled=true)
    public void arrows(org.bukkit.event.entity.ProjectileLaunchEvent ev) {
        if(ev.getEntity().getShooter() instanceof Entity e && tagged(e)) ev.setCancelled(true);
    }
}
