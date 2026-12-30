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
    private boolean miner(Encounter e) { return e!=null && Blood.hour_miner(e.kind.ordinal(),e.hit); }
    private int role(Encounter scene) { return scene==null?-1:miner(scene)?1:0; }

    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true)
    public void filter(EntityDamageEvent ev) {
        Encounter victim=actor(ev.getEntity());
        if (ev instanceof EntityDamageByEntityEvent attack) {
            Entity attacker=attack.getDamager();
            Encounter source=actor(attacker);
            if(attacker instanceof Projectile projectile && projectile.getShooter() instanceof Entity shooter)
                source=actor(shooter);
            if ((victim!=null || source!=null) && !Blood.hour_damage(role(source), role(victim),
                    ev.getCause()==EntityDamageEvent.DamageCause.ENTITY_ATTACK, ev.getEntity() instanceof Player)) {
                ev.setCancelled(true);
            }
        } else if(victim!=null) ev.setCancelled(true);
    }

    // Do not cancel or reverse a successful hit. Remove on the next tick, after damage resolves.
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true)
    public void landed(EntityDamageByEntityEvent ev) {
        if(ev.getFinalDamage()<=0) return;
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
