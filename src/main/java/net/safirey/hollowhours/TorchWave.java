package net.safirey.hollowhours;

import java.util.*;
import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.*;
import org.bukkit.event.*;
import org.bukkit.event.block.*;
import org.bukkit.event.entity.*;
import org.bukkit.event.world.ChunkLoadEvent;
import org.bukkit.persistence.*;

/**
 * Store the original data in the very same chunk that saves the missing block.
 * World saves, including a save partway through a wave, carry their own undo data.
 */
final class TorchWave implements Listener {
    private static final String PREFIX="torch_";
    private final HollowHours plugin;
    private final String namespace;
    private final Map<Block,Slot> reserved=new HashMap<>();
    private final Map<Block,Set<Block>> supports=new HashMap<>();

    private static Block support(Block b,BlockData d) {
        return b.getRelative(d instanceof Directional dir ? dir.getFacing().getOppositeFace() : BlockFace.DOWN);
    }
    private static boolean torch(Material m) {
        return m==Material.TORCH || m==Material.WALL_TORCH ||
               m==Material.SOUL_TORCH || m==Material.SOUL_WALL_TORCH;
    }

    private final class Slot {
        final Block block, base;
        final BlockData original;
        final NamespacedKey key;
        boolean removed;
        Slot(Block b) {
            block=b;
            original=b.getBlockData();
            base=support(b,original);
            key=new NamespacedKey(plugin,PREFIX+(b.getX()&15)+"_"+b.getY()+"_"+(b.getZ()&15));
        }
        void remove(Encounter e) {
            if (reserved.get(block)!=this || !Scene.loaded(block.getLocation())) return;
            if (!block.getBlockData().equals(original)) { finish(false);return; }
            block.getChunk().getPersistentDataContainer().set(key,PersistentDataType.STRING,original.getAsString());
            removed=true;
            block.setType(Material.AIR,true);
            e.sound(Scene.center(block),"minecraft:block.fire.extinguish",1.3f);
        }
        void finish(boolean restore) {
            if (!reserved.remove(block,this)) return;
            Set<Block> held=supports.get(base);
            if(held!=null) {
                held.remove(block);
                if(held.isEmpty()) supports.remove(base);
            }
            if (!removed || !Scene.loaded(block.getLocation())) return;
            if (restore && block.getType().isAir() && original.isSupported(block)) block.setBlockData(original,true);
            block.getChunk().getPersistentDataContainer().remove(key);
        }
    }

    TorchWave(HollowHours plugin) { this.plugin=plugin; namespace=plugin.temporary.getNamespace(); }

    boolean start(Encounter e) {
        Location at=e.player.getLocation();
        List<Slot> slots=new ArrayList<>();
        Scene.nearby(at,e.get("radius"),b->{
            if (!torch(b.getType()) || reserved.containsKey(b)) return;
            Slot slot=new Slot(b);
            if(Scene.loaded(slot.base.getLocation()) && slot.original.isSupported(b)) slots.add(slot);
        });
        if(slots.isEmpty()) return false;
        slots.sort(Comparator.comparingDouble((Slot s)->Scene.center(s.block).distanceSquared(at)).reversed());
        for(Slot slot:slots) {
            reserved.put(slot.block,slot);
            supports.computeIfAbsent(slot.base,k->new HashSet<>()).add(slot.block);
            e.watch(slot.block.getLocation()); e.watch(slot.base.getLocation());
            e.cleanup.add(()->slot.finish(true));
        }
        // Group rings of equal distance so a wall of torches goes out together.
        double far=Scene.center(slots.getFirst().block).distance(at);
        double near=Scene.center(slots.getLast().block).distance(at);
        int wave=far-near<0.01 ? 0 : e.ticks("wave-seconds");
        int[] index={0};
        java.util.function.IntConsumer darken=t->{
            double threshold=wave==0 ? 0 : far-(far-near)*t/wave;
            while(index[0]<slots.size()) {
                Slot slot=slots.get(index[0]);
                if(Scene.center(slot.block).distance(at)+1e-6<threshold) break;
                index[0]++;
                slot.remove(e);
            }
        };
        darken.accept(0);
        return e.run(wave+e.ticks("dark-seconds"),t->{ if(t<=wave) darken.accept(t); return true; });
    }

    private void changed(Block b) {
        Slot slot=reserved.get(b);
        if(slot!=null) slot.finish(false);
        Set<Block> held=supports.get(b);
        if(held!=null) for (Block child:List.copyOf(held)) {
            Slot other=reserved.get(child);
            if(other!=null) other.finish(false);
        }
    }
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true)
    public void place(BlockPlaceEvent ev) {
        changed(ev.getBlockPlaced());
        if(ev instanceof BlockMultiPlaceEvent multi) multi.getReplacedBlockStates().forEach(state->changed(state.getBlock()));
    }
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true)
    public void broken(BlockBreakEvent ev) { changed(ev.getBlock()); }
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true)
    public void flow(BlockFromToEvent ev) { changed(ev.getToBlock()); }
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true)
    public void moved(EntityChangeBlockEvent ev) { changed(ev.getBlock()); }
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true)
    public void exploded(EntityExplodeEvent ev) { ev.blockList().forEach(this::changed); }
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true)
    public void blast(BlockExplodeEvent ev) { ev.blockList().forEach(this::changed); }
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true)
    public void push(BlockPistonExtendEvent ev) {
        changed(ev.getBlock().getRelative(ev.getDirection()));
        for(Block b:ev.getBlocks()) { changed(b); changed(b.getRelative(ev.getDirection())); }
    }
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true)
    public void pull(BlockPistonRetractEvent ev) {
        for(Block b:ev.getBlocks()) { changed(b); changed(b.getRelative(ev.getDirection())); }
    }
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true)
    public void pour(org.bukkit.event.player.PlayerBucketEmptyEvent ev) { changed(ev.getBlock()); }

    @EventHandler public void load(ChunkLoadEvent ev) {
        Chunk c=ev.getChunk();
        Bukkit.getScheduler().runTask(plugin,()->{
            if(!c.isLoaded()) return;
            recover(c);
            // Wall-mounted torches can depend on a support in an adjacent chunk.
            for(int[] d:new int[][]{{1,0},{-1,0},{0,1},{0,-1}}) {
                int x=c.getX()+d[0],z=c.getZ()+d[1];
                if(c.getWorld().isChunkLoaded(x,z)) recover(c.getWorld().getChunkAt(x,z));
            }
        });
    }
    void recover(Chunk c) {
        PersistentDataContainer store=c.getPersistentDataContainer();
        for(NamespacedKey key:store.getKeys()) {
            if(!key.getNamespace().equals(namespace) || !key.getKey().startsWith(PREFIX)) continue;
            try {
                String[] parts=key.getKey().substring(PREFIX.length()).split("_");
                Block b=c.getBlock(Integer.parseInt(parts[0]),Integer.parseInt(parts[1]),Integer.parseInt(parts[2]));
                if(reserved.containsKey(b)) continue;
                BlockData data=Bukkit.createBlockData(Objects.requireNonNull(store.get(key,PersistentDataType.STRING)));
                if(!torch(data.getMaterial())) continue;
                if(!Scene.loaded(support(b,data).getLocation())) continue;
                if(b.getType().isAir() && data.isSupported(b)) b.setBlockData(data,true);
                store.remove(key);
            } catch(RuntimeException ex) { plugin.error("Torch recovery "+key,ex); }
        }
    }
}
