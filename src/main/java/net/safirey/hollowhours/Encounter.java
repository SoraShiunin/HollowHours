package net.safirey.hollowhours;

import java.util.*;
import java.util.function.*;
import org.bukkit.*;
import org.bukkit.entity.*;
import org.bukkit.persistence.PersistentDataType;

/** Owns every transient resource from setup through cancellation. One tick clock per plugin. */
final class Encounter {
    final HollowHours plugin;
    final Scare kind;
    // Scripted scenes keep their original player. An unclaimed roaming
    // creature may transfer its attention to a new witness in this world.
    Player player;
    final World world;
    final Set<LivingEntity> entities = new HashSet<>();
    final List<Runnable> cleanup = new ArrayList<>();
    final Set<Long> watched = new HashSet<>();
    Chapter chapter;
    double approach;
    int age, limit;
    boolean closed, hit;
    boolean roaming, forced, finishedReveal, fighting;
    final Map<UUID,RoamBody> bodies=new HashMap<>();
    final Map<Integer,RoamBody> staged=new TreeMap<>();
    final Map<RoamBody,Double> blows=new IdentityHashMap<>();
    Player provokedBy;
    private final double[] impact=new double[7];
    AttackFlight.Emitter emitter;
    private AttackFlight flight;
    private boolean affected;
    private Entity moving;
    IntPredicate advance = t -> true;

    Encounter(HollowHours plugin, Scare kind, Player player) {
        this.plugin=plugin; this.kind=kind; this.player=player; world=player.getWorld();
    }
    double get(String key) { return plugin.settings.get(kind,key); }
    // Scripted figures keep their original choreography. A real hitbox
    // follows the animated root and keeps its HP through the handoff.
    boolean stageFighter(Scare species,int index,Location feet,double yaw) {
        if(!plugin.settings.combat(species)) return true;
        Location at=RoamTerrain.adjust(feet,species,1);
        if(at==null) return false;
        RoamBody body=staged.get(index);
        if(body==null) {
            roaming=true;
            staged.put(index,new RoamBody(this,species,at,yaw));
            return true;
        }
        body.face(yaw);
        return body.sync(at);
    }
    void unstageFighter(int index) {
        RoamBody body=staged.remove(index);
        if(body!=null) body.close();
    }
    void struck(RoamBody body,Player attacker,double amount) {
        if(!fighting && provokedBy==null) provokedBy=attacker;
        if(fighting && attacker==player) blows.merge(body,amount,Math::max);
        CombatCues.hurt(this,body);
    }
    private void fight() {
        if(flight!=null) flight.close();
        flight=null;
        emitter=null;
        if(!plugin.roaming.inherit(this)) close();
    }
    boolean moveRoamer(Entity actor,Location destination) {
        if (!roaming || closed || moving!=null || !entities.contains(actor)
                || destination.getWorld()!=world || !Scene.loaded(destination)) return false;
        moving=actor;
        try { return actor.teleport(destination); }
        finally { moving=null; }
    }
    boolean moving(Entity actor) { return moving==actor; }
    int ticks(String key) { return plugin.settings.ticks(kind,key); }
    void sound(Location at, String id,float pitch) {
        world.playSound(at,id,SoundCategory.AMBIENT,(float)get("volume"),pitch);
    }
    boolean run(int ticks,IntPredicate advance) {
        this.limit=ticks; this.advance=advance;
        return true;
    }
    void watch(Location loc) {
        watched.add(chunkKey(loc.getBlockX()>>4,loc.getBlockZ()>>4));
    }
    private static long chunkKey(int x,int z) { return ((long)x<<32) ^ (z&0xffffffffL); }
    boolean touches(Chunk c) {
        if (world!=c.getWorld()) return false;
        if (watched.contains(chunkKey(c.getX(),c.getZ()))) return true;
        for(Entity prop:props) {
            Location pos=prop.getLocation();
            if((pos.getBlockX()>>4)==c.getX() && (pos.getBlockZ()>>4)==c.getZ()) return true;
        }
        for (LivingEntity entity:entities) {
            Location pos=entity.getLocation();
            if ((pos.getBlockX()>>4)==c.getX() && (pos.getBlockZ()>>4)==c.getZ()) return true;
        }
        return false;
    }

    <T extends LivingEntity> T spawn(Location at,Class<T> type,Consumer<T> prepare) {
        T result=world.spawn(at,type,creature->{
            creature.setPersistent(false);
            creature.setSilent(true);
            creature.setCollidable(false);
            creature.setInvulnerable(!Blood.hour_miner(kind.ordinal(),hit));
            creature.setGravity(false);
            if (creature instanceof Mob mob) {
                mob.setCanPickupItems(false);
                mob.setAI(false);
                if (mob.getEquipment()!=null) mob.getEquipment().clear();
            }
            prepare.accept(creature);
            if (creature instanceof Mob && creature.getEquipment()!=null) {
                var gear=creature.getEquipment();
                gear.setHelmetDropChance(0);
                gear.setItemInMainHandDropChance(0);
            }
            creature.getPersistentDataContainer().set(plugin.temporary,PersistentDataType.BYTE,(byte)1);
        });
        if (!result.isValid() || result.isDead()) {
            result.remove();
            throw new Unavailable("The server prevented that creature from spawning.");
        }
        entities.add(result);
        plugin.actors.put(result.getUniqueId(),this);
        return result;
    }
    org.bukkit.inventory.ItemStack head() {
        var item=new org.bukkit.inventory.ItemStack(Material.PLAYER_HEAD);
        var meta=(org.bukkit.inventory.meta.SkullMeta)item.getItemMeta();
        meta.setOwningPlayer(player);
        item.setItemMeta(meta);
        return item;
    }
    void retire(LivingEntity actor) {
        if(entities.remove(actor)) {
            RoamBody body=bodies.remove(actor.getUniqueId());
            if(body!=null) blows.remove(body);
            plugin.actors.remove(actor.getUniqueId());
            actor.remove();
        }
    }
    final Set<Entity> props=new HashSet<>();
    void retireProp(Entity prop) {
        if (props.remove(prop)) {
            plugin.actors.remove(prop.getUniqueId(),this);
            prop.remove();
        }
    }

    <T extends Entity> T prop(Location at,Class<T> type,Consumer<T> prepare) {
        T result=world.spawn(at,type,entity->{
            entity.setPersistent(false);
            entity.setInvulnerable(true);
            entity.setSilent(true);
            entity.setGravity(false);
            entity.getPersistentDataContainer().set(plugin.temporary,PersistentDataType.BYTE,(byte)1);
            prepare.accept(entity);
        });
        if(!result.isValid()) {
            result.remove();
            throw new Unavailable("The server prevented that prop from spawning.");
        }
        props.add(result);
        plugin.actors.put(result.getUniqueId(),this);
        return result;
    }
    static final class Unavailable extends RuntimeException {
        Unavailable(String text) { super(text); }
    }

    void tick() {
        if (closed) return;
        if(!staged.isEmpty() && provokedBy!=null) { fight(); return; }
        boolean intact=true;
        for (Entity actor:entities) {
            if (!actor.isValid() || actor.getWorld()!=world) { intact=false; break; }
        }
        if (intact) for (Entity prop:props) {
            if (!prop.isValid() || prop.getWorld()!=world) { intact=false; break; }
        }
        if (!Blood.hour_alive(hit,player.isOnline(),player.isDead(),player.getWorld()==world,intact)) {
            close(); return;
        }
        if(chapter!=null) chapter.observe();
        age++;
        boolean keep=advance.test(age);
        if(closed) return;
        int cast=0;
        if(keep && !affected && plugin.settings.effects("scripted")
                && Blood.combat_scare(kind.ordinal(),age,limit,impact)) {
            affected=true;
            cast=(int)impact[6];
            if(cast==0) plugin.impacts.scripted(this,impact);
            if(closed) return; // A lethal hit can synchronously close this scene.
        }
        if(keep && (cast!=0 || flight!=null)) {
            flight=AttackFlight.tick(flight,this,null,emitter,cast);
            if(closed) return;
        }
        if(!staged.isEmpty() && (finishedReveal || keep && age>=limit)) { fight(); return; }
        if (!Blood.hour_advance(keep,age,limit)) close();
    }
    void close() {
        if (closed) return;
        closed=true;
        plugin.active.remove(this);
        for (LivingEntity e:entities) {
            plugin.actors.remove(e.getUniqueId());
            try { e.remove(); }
            catch (RuntimeException error) { plugin.error(kind.id+" entity removal",error); }
        }
        for (Entity prop : List.copyOf(props)) {
            try { retireProp(prop); }
            catch (RuntimeException error) { plugin.error(kind.id+" display removal",error); }
        }
        bodies.clear();
        staged.clear();
        blows.clear();
        for (Runnable action:cleanup) {
            try { action.run(); }
            catch (RuntimeException error) { plugin.error(kind.id+" cleanup",error); }
        }
    }
}
