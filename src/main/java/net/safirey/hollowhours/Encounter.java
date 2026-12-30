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
    final Player player;
    final World world;
    final Set<LivingEntity> entities = new HashSet<>();
    final List<Runnable> cleanup = new ArrayList<>();
    final Set<Long> watched = new HashSet<>();
    Chapter chapter;
    double approach;
    int age, limit;
    boolean closed, hit;
    IntPredicate advance = t -> true;

    Encounter(HollowHours plugin, Scare kind, Player player) {
        this.plugin=plugin; this.kind=kind; this.player=player; world=player.getWorld();
    }
    double get(String key) { return plugin.settings.get(kind,key); }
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
        if (!Blood.hour_advance(advance.test(age),age,limit)) close();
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
        for (Runnable action:cleanup) {
            try { action.run(); }
            catch (RuntimeException error) { plugin.error(kind.id+" cleanup",error); }
        }
    }
}
