package net.safirey.hollowhours;

import java.util.UUID;
import org.bukkit.*;
import org.bukkit.entity.Player;
import org.bukkit.persistence.PersistentDataContainer;
import static org.bukkit.persistence.PersistentDataType.*;

/** Stored with the player. A zero next stage represents a new or resting story. */
final class StoryProgress {
    private static NamespacedKey key(String name) { return new NamespacedKey("hollowhours",name); }
    private static final NamespacedKey LEGACY=key("gift_story");
    final Story story;
    int next, diamonds, completions;
    long due, worldDue;
    boolean returned;
    String response="ignore", biome="", world="";
    double x,y,z;

    StoryProgress(Story story) { this.story=story; }
    private NamespacedKey root() { return key("story_"+story.id); }
    void remember(Location loc) {
        world=loc.getWorld().getUID().toString();
        x=loc.getX(); y=loc.getY(); z=loc.getZ();
        if(Scene.loaded(loc)) biome=loc.getBlock().getBiome().getKeyOrThrow().toString();
    }
    Location origin(World current) {
        return current.getUID().toString().equals(world) ? new Location(current,x,y,z) : null;
    }
    boolean ready(World current,long now) {
        return Blood.story_ready(due,worldDue,world.equals(current.getUID().toString()),now,current.getFullTime());
    }
    static StoryProgress load(Player p,Story story) {
        StoryProgress state=new StoryProgress(story);
        var data=p.getPersistentDataContainer();
        var values=data.get(state.root(),TAG_CONTAINER);
        if(values!=null) {
            state.next=values.getOrDefault(key("next"),INTEGER,0);
            if(state.next<0 || state.next>story.count) state.next=0;
            state.due=values.getOrDefault(key("due"),LONG,0L);
            state.worldDue=values.getOrDefault(key("world_due"),LONG,0L);
            state.diamonds=values.getOrDefault(key("diamonds"),INTEGER,0);
            state.completions=values.getOrDefault(key("completions"),INTEGER,0);
            state.returned=values.getOrDefault(key("returned"),BYTE,(byte)0)!=0;
            state.response=values.getOrDefault(key("response"),STRING,"ignore");
            state.biome=values.getOrDefault(key("biome"),STRING,"");
            state.world=values.getOrDefault(key("world"),STRING,"");
            state.x=values.getOrDefault(key("x"),DOUBLE,0d);
            state.y=values.getOrDefault(key("y"),DOUBLE,0d);
            state.z=values.getOrDefault(key("z"),DOUBLE,0d);
        } else if(story==Story.GIFT) {
            long[] old=data.get(LEGACY,LONG_ARRAY);
            if(old!=null && old.length==4 && old[0]>=0 && old[0]<=4) {
                state.next=old[0]==0?0:1+(int)old[0];
                state.world=new UUID(old[1],old[2]).toString();
                state.worldDue=old[3];
            }
        }
        return state;
    }
    void save(Player p) {
        var data=p.getPersistentDataContainer();
        PersistentDataContainer values=data.getAdapterContext().newPersistentDataContainer();
        values.set(key("next"),INTEGER,next);
        values.set(key("due"),LONG,due);
        values.set(key("world_due"),LONG,worldDue);
        values.set(key("diamonds"),INTEGER,diamonds);
        values.set(key("completions"),INTEGER,completions);
        values.set(key("returned"),BYTE,(byte)(returned?1:0));
        values.set(key("response"),STRING,response);
        values.set(key("biome"),STRING,biome);
        values.set(key("world"),STRING,world);
        values.set(key("x"),DOUBLE,x);
        values.set(key("y"),DOUBLE,y);
        values.set(key("z"),DOUBLE,z);
        data.set(root(),TAG_CONTAINER,values);
        if(story==Story.GIFT) data.remove(LEGACY);
    }
    void remove(Player p) {
        var data=p.getPersistentDataContainer();
        data.remove(root());
        if(story==Story.GIFT) data.remove(LEGACY);
    }
}
