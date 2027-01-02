package net.safirey.hollowhours;

import java.util.*;
import java.util.concurrent.ThreadLocalRandom;
import org.bukkit.*;
import org.bukkit.entity.Player;
import static net.safirey.hollowhours.Story.*;

/** Main-thread bridge for Blood's story scheduler and Minecraft player storage. */
final class Stories {
    private static final Story[] CATALOG=values();
    private static final int STRIDE=6;
    private static final int NORMAL_WORLD=1, END_RETURN=2, SAME_BIOME=4;
    private static final int PREVIEW=0, ON_SETUP=1, ON_DELIVERY=2;
    private static final int REMEMBER_START=1, REMEMBER_WORLD=2, OBSERVE=4;
    private final HollowHours plugin;
    private final Settings config;
    private final Map<UUID,EnumMap<Story,StoryProgress>> cache=new HashMap<>();
    private final int[] masks=new int[CATALOG.length];

    Stories(HollowHours plugin,long scares) {
        this.plugin=plugin;
        config=plugin.settings;
        for(Story story:CATALOG) {
            int stages=0;
            for(int i=1;i<=story.count;i++) if(config.flag(story.key(i,"enabled"))) stages|=1<<(i-1);
            masks[story.ordinal()]=Blood.story_mask(story.ordinal(),stages,scares);
        }
    }
    private StoryProgress get(Player p,Story story) {
        return cache.computeIfAbsent(p.getUniqueId(),id->new EnumMap<>(Story.class))
                .computeIfAbsent(story,s->StoryProgress.load(p,s));
    }
    void forget(Player p) { cache.remove(p.getUniqueId()); }

    private boolean enabled(Story s) {
        return config.flag("story.enabled") && config.flag(s.key("enabled"));
    }
    private int playable(Story s,int from) {
        return Blood.story_next(masks[s.ordinal()],from);
    }
    double approach(Player p) {
        StoryProgress sc=get(p,SCARECROW);
        return Blood.story_approach(enabled(SCARECROW),sc.completions,sc.next);
    }
    void diamond(Player p) {
        int mode=switch(p.getGameMode()) {
            case SURVIVAL -> 0;
            case CREATIVE -> 1;
            case ADVENTURE -> 2;
            case SPECTATOR -> 3;
        };
        StoryProgress greed=get(p,PRICE_OF_GREED);
        int ore=Blood.story_diamonds(enabled(PRICE_OF_GREED),mode,greed.next,
                greed.ready(p.getWorld(),System.currentTimeMillis()),greed.diamonds);
        if(ore!=greed.diamonds) {
            greed.diamonds=ore;
            greed.save(p);
        }
    }
    void enteredEnd(Player p) {
        StoryProgress end=get(p,END_KNOWS_YOUR_NAME);
        boolean returned=Blood.story_returned(end.next,end.returned);
        if(returned!=end.returned) {
            end.returned=returned;
            end.save(p);
        }
    }
    private int threshold(Player p,StoryProgress state,int stage) {
        return Blood.story_goal(p.getUniqueId().getLeastSignificantBits(),state.completions,stage,
                (int)config.number(PRICE_OF_GREED.key(stage,"diamonds")),
                config.number(PRICE_OF_GREED.key("jitter-percent")));
    }

    boolean tryNatural(Player p,Trigger event,Location at,long now) {
        if(!config.flag("story.enabled")) return false;
        World world=p.getWorld();
        ThreadLocalRandom random=ThreadLocalRandom.current();
        String worldId=world.getUID().toString();
        long[] frame=new long[STRIDE*CATALOG.length];
        for(Story story:CATALOG) {
            if(!enabled(story)) continue;
            StoryProgress state=get(p,story);
            int row=story.ordinal()*STRIDE;
            frame[row]=state.next;
            frame[row+1]=masks[story.ordinal()];
            frame[row+2]=state.due;
            frame[row+3]=state.worldDue;
            frame[row+4]=worldId.equals(state.world)?1:0;
            frame[row+5]=random.nextLong();
        }
        int facts=world.getEnvironment()==World.Environment.NORMAL?NORMAL_WORLD:0;
        if(get(p,END_KNOWS_YOUR_NAME).returned) facts|=END_RETURN;
        String biome=get(p,SCARECROW).biome;
        if(!biome.isEmpty() && biome.equals(p.getLocation().getBlock().getBiome().getKeyOrThrow().toString())) facts|=SAME_BIOME;
        StoryProgress greed=get(p,PRICE_OF_GREED);
        int target=playable(PRICE_OF_GREED,greed.next);
        int[] plan=new int[CATALOG.length*2];
        int count=Blood.story_plan(frame,event.ordinal(),now,world.getFullTime(),facts,
                greed.diamonds,target==0?0:threshold(p,greed,target),(int)config.number("story.max-active"),
                config.number("story.start-chance-percent"),random.nextDouble(100),plan);
        if(count<0) throw new IllegalStateException("Invalid story frame");
        for(int i=0;i<count;i++) {
            Story story=CATALOG[plan[2*i]];
            int stage=plan[2*i+1];
            if(play(p,story,stage,get(p,story),false,true,at).started()) {
                plugin.cooldown.markRepeat(p.getUniqueId(),story.kind(stage));
                return true;
            }
        }
        return false;
    }

    private void commit(Chapter c,StoryProgress state) {
        Player p=c.e.player;
        Story s=c.story;
        double[] timing={config.number(s.key(c.stage,"minimum-minutes")),
                config.number(s.key(c.stage,"maximum-minutes")),config.number(s.key("cooldown-minutes")),
                config.number("story.early-days"),config.number("story.late-days"),config.number("story.rest-days")};
        long[] values={state.next,state.completions,state.diamonds,state.returned?1:0,state.due,state.worldDue};
        int actions=Blood.story_commit(s.ordinal(),c.stage,masks[s.ordinal()],System.currentTimeMillis(),
                c.e.world.getFullTime(),timing,ThreadLocalRandom.current().nextDouble(),values);
        if(actions<0) throw new IllegalStateException("Invalid story transition");
        state.next=(int)values[0];
        state.completions=(int)values[1];
        state.diamonds=(int)values[2];
        state.returned=values[3]!=0;
        state.due=values[4];
        state.worldDue=values[5];
        if((actions&REMEMBER_START)!=0) state.remember(p.getLocation());
        if(c.memory!=null) state.remember(c.memory);
        if((actions&REMEMBER_WORLD)!=0) state.world=c.e.world.getUID().toString();
        if((actions&OBSERVE)!=0) {
            c.e.cleanup.add(()->{
                state.response=c.reaction();
                state.save(p);
            });
        } else state.response="ignore";
        state.save(p);
        cache.get(p.getUniqueId()).put(s,state);
    }

    private record Playback(int mode,String error) {
        Playback(String error) { this(-1,error); }
        boolean started() { return error==null; }
    }

    private Playback play(Player p,Story s,int stage,StoryProgress state,boolean forced,boolean save,Location context) {
        int playing=0;
        long scares=plugin.roaming.mask(p);
        for(Encounter scene:plugin.active) if(scene.player==p) {
            scares|=scene.kind.bit;
            if(scene.chapter!=null) playing|=1<<scene.chapter.story.ordinal();
        }
        int mode=Blood.story_launch(s.ordinal(),stage,playing,scares,save);
        if(mode<0) return new Playback("That story or its scare is already on screen. Choose another scene or let it finish.");
        Encounter e=new Encounter(plugin,s.kind(stage),p);
        Chapter c=new Chapter(e,s,stage,forced,context,state);
        if(e.kind==Scare.SCARECROW) e.approach=approach(p);
        boolean success=false;
        try {
            if(!c.play()) return new Playback(s.id+" stage "+stage+" needs a suitable location. "+s.hint(stage)+".");
            if(mode==ON_DELIVERY) c.delivered=()->commit(c,state);
            else if(mode==ON_SETUP) commit(c,state);
            plugin.active.add(e);
            success=true;
            return new Playback(mode,null);
        } catch(Encounter.Unavailable ex) { return new Playback(ex.getMessage()); }
        catch(RuntimeException ex) {
            plugin.error(s.id+" stage "+stage,ex);
            return new Playback("Unable to play "+s.id+" stage "+stage+". See the server log.");
        } finally { if(!success) e.close(); }
    }

    private String command(Player p,Story s,int stage,StoryProgress state,boolean save) {
        Playback result=play(p,s,stage,state,true,save,null);
        if(!result.started()) return result.error();
        String suffix=switch(result.mode()) {
            case PREVIEW -> " Preview only.";
            case ON_DELIVERY -> " Progress saves at the drop.";
            default -> " Progress saved.";
        };
        return "Playing "+s.id+" "+stage+"/"+s.count+" for "+p.getName()+"."+suffix;
    }
    String preview(Player p,Story s,int stage) {
        return command(p,s,stage,get(p,s),false);
    }
    String start(Player p,Story s,int stage) {
        StoryProgress fresh=new StoryProgress(s);
        fresh.completions=get(p,s).completions;
        return command(p,s,stage,fresh,true);
    }
    String next(Player p,Story s) {
        StoryProgress state=get(p,s);
        if(state.next==0) return "No active "+s.id+" story. Use /scare story start "+p.getName()+" "+s.id;
        return command(p,s,state.next,state,true);
    }
    String reset(Player p,Story s) {
        for(Encounter e:List.copyOf(plugin.active))
            if(e.player==p && e.chapter!=null && e.chapter.story==s) e.close();
        get(p,s).remove(p);
        cache.get(p.getUniqueId()).remove(s);
        return "Reset "+s.id+" for "+p.getName()+", including its cooldown and history.";
    }
    List<String> status(Player p) {
        List<String> lines=new ArrayList<>();
        long now=System.currentTimeMillis();
        for(Encounter e:plugin.active) if(e.player==p && e.chapter!=null)
            lines.add("Playing "+e.chapter.story.id+" stage "+e.chapter.stage+".");
        for(Story s:values()) {
            StoryProgress state=get(p,s);
            if(state.next==0 && state.completions==0 && state.diamonds==0 && state.worldDue==0) continue;
            String line=s.id+" | ";
            if(state.next>0) {
                int next=playable(s,state.next);
                line+=next==0?"no enabled stages":"next "+next+"/"+s.count+" ("+s.kind(next).id+")";
                line+=" | response "+state.response;
                if(next>0) line+=" | "+s.hint(next);
                if(s==END_KNOWS_YOUR_NAME && state.next==2 && !state.returned) line+=" | return to the End";
                if(s==SCARECROW && state.next==2) line+=" | leave "+state.biome;
                if(state.origin(p.getWorld())!=null && s!=GIFT)
                    line+=" | origin "+(int)Math.floor(state.x)+" "+(int)Math.floor(state.y)+" "+(int)Math.floor(state.z);
                else if(state.origin(p.getWorld())==null) line+=" | origin in another world";
            } else line+=state.ready(p.getWorld(),now)?"idle":"resting";
            if(!enabled(s)) line+=" | disabled";
            if(state.due>now) line+=" | "+((state.due-now+999)/1000)+"s remaining";
            if(state.worldDue!=0) {
                if(state.origin(p.getWorld())==null) line+=" | original world required";
                else if(state.worldDue>p.getWorld().getFullTime())
                    line+=" | "+(state.worldDue-p.getWorld().getFullTime())+" world ticks remaining";
            }
            if(s==PRICE_OF_GREED) line+=" | diamond ore "+state.diamonds+"/"+threshold(p,state,Math.max(1,state.next));
            if(state.completions>0) line+=" | finished "+state.completions;
            lines.add(line);
        }
        return lines;
    }
}
