package net.safirey.hollowhours;

import java.util.*;
import java.util.concurrent.ThreadLocalRandom;
import org.bukkit.*;
import org.bukkit.entity.Player;
import static net.safirey.hollowhours.Story.*;

/** One main-thread scheduler for commands, action triggers and periodic opportunities. */
final class Stories {
    private final HollowHours plugin;
    private final Settings config;
    private final Map<UUID,EnumMap<Story,StoryProgress>> cache=new HashMap<>();

    Stories(HollowHours plugin) {
        this.plugin=plugin;
        config=plugin.settings;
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
        for(int i=Math.max(1,from);i<=s.count;i++)
            if(config.flag(s.key(i,"enabled")) && config.enabled(s.kind(i))) return i;
        return 0;
    }
    private boolean full(Player p) {
        int limit=(int)config.number("story.max-active");
        if(limit>=Story.values().length) return false;
        int count=0;
        for(Story s:values()) {
            if(!enabled(s)) continue;
            int stage=get(p,s).next;
            if(stage>0 && playable(s,stage)>0) count++;
        }
        return count>=limit;
    }
    double approach(Player p) {
        if(!enabled(SCARECROW)) return 0;
        StoryProgress sc=get(p,SCARECROW);
        return Math.min(6,sc.completions*2d+(sc.next>1?2:0));
    }
    void diamond(Player p) {
        if(!enabled(PRICE_OF_GREED) || (p.getGameMode()!=GameMode.SURVIVAL && p.getGameMode()!=GameMode.ADVENTURE)) return;
        StoryProgress greed=get(p,PRICE_OF_GREED);
        if(greed.next==0 && !greed.ready(p.getWorld(),System.currentTimeMillis())) return;
        if(greed.diamonds<1_000_000) {
            greed.diamonds++;
            greed.save(p);
        }
    }
    void enteredEnd(Player p) {
        StoryProgress end=get(p,END_KNOWS_YOUR_NAME);
        if(end.next==2 && !end.returned) {
            end.returned=true;
            end.save(p);
        }
    }
    // Stable per player, run and chapter, even after a restart. Default jitter is zero.
    private int threshold(Player p,StoryProgress state,int stage) {
        int base=(int)config.number(PRICE_OF_GREED.key(stage,"diamonds"));
        int spread=(int)(base*config.number(PRICE_OF_GREED.key("jitter-percent"))/100);
        if(spread==0) return base;
        long seed=p.getUniqueId().getLeastSignificantBits() ^ ((long)state.completions<<32) ^ stage;
        return Math.min(1_000_000,base+new SplittableRandom(seed).nextInt(-spread,spread+1));
    }
    private boolean fits(Player p,StoryProgress state,int stage,Trigger event) {
        Story s=state.story;
        if(!s.accepts(stage,event)) return false;
        if(s==GIFT && p.getWorld().getEnvironment()!=World.Environment.NORMAL) return false;
        if(s==PRICE_OF_GREED && state.diamonds<threshold(p,state,stage)) return false;
        if(s==END_KNOWS_YOUR_NAME && stage==2 && state.next!=0 && !state.returned) return false;
        if(s==SCARECROW && stage==2 && state.biome.equals(p.getLocation().getBlock().getBiome().getKey().toString()))
            return false;
        return true;
    }

    boolean tryNatural(Player p,Trigger event,Location at,long now) {
        if(!config.flag("story.enabled")) return false;
        boolean opening=ThreadLocalRandom.current().nextDouble(100)<config.number("story.start-chance-percent")
                && !full(p);
        List<Story> order=new ArrayList<>(List.of(values()));
        Collections.shuffle(order);
        // Existing stories have priority. Failed setups don't consume a stage or a timer.
        for(boolean fresh:new boolean[]{false,true}) {
            if(fresh && !opening) break;
            for(Story s:order) {
                if(!enabled(s)) continue;
                StoryProgress state=get(p,s);
                if((state.next==0)!=fresh || !state.ready(p.getWorld(),now)) continue;
                int stage=playable(s,state.next);
                if(stage==0 || !fits(p,state,stage,event)) continue;
                if(play(p,s,stage,state,false,true,at)==null) {
                    // Suppress a standalone echo without delaying unrelated scares or stories.
                    plugin.cooldown.markRepeat(p.getUniqueId(),s.kind(stage));
                    return true;
                }
            }
        }
        return false;
    }

    private void commit(Chapter c,StoryProgress state) {
        Player p=c.e.player;
        Story s=c.story;
        if(state.next==0) {
            state.remember(p.getLocation());
            state.returned=false;
        }
        if(c.memory!=null) state.remember(c.memory);
        state.next=playable(s,c.stage+1);
        state.due=0;
        state.worldDue=0;
        boolean finished=state.next==0;
        if(finished) {
            state.completions++;
            state.diamonds=0;
            state.response="ignore";
            state.returned=false;
        }
        if(s==GIFT) {
            String key=finished?"rest-days":c.stage<=2?"early-days":"late-days";
            state.world=c.e.world.getUID().toString();
            state.worldDue=c.e.world.getFullTime()+Math.round(24000*config.number("story."+key));
        }
        if(finished) {
            state.due=System.currentTimeMillis()+Math.round(60000*config.number(s.key("cooldown-minutes")));
        } else {
            long lo=Math.round(60000*config.number(s.key(c.stage,"minimum-minutes")));
            long hi=Math.round(60000*config.number(s.key(c.stage,"maximum-minutes")));
            state.due=System.currentTimeMillis()+ThreadLocalRandom.current().nextLong(lo,hi+1);
            c.e.cleanup.add(()->{
                state.response=c.reaction;
                state.save(p);
            });
        }
        state.save(p);
        cache.get(p.getUniqueId()).put(s,state);
    }

    // Only an accepted scene may replace a saved story. The cat commits at its actual drop.
    private String play(Player p,Story s,int stage,StoryProgress state,boolean forced,boolean save,Location context) {
        // Natural selection serializes scenes. Direct commands can play unrelated
        // stories together, but a delayed delivery or cleanup must never race a restart.
        if(plugin.active.stream().anyMatch(a->a.player==p && (a.kind==s.kind(stage)
                || (a.chapter!=null && a.chapter.story==s))))
            return "That story or its scare is already on screen. Choose another scene or let it finish.";
        Encounter e=new Encounter(plugin,s.kind(stage),p);
        Chapter c=new Chapter(e,s,stage,forced,context,state);
        if(e.kind==Scare.SCARECROW) e.approach=approach(p);
        boolean success=false;
        try {
            if(!c.play()) return s.id+" stage "+stage+" needs a suitable location. "+s.hint(stage)+".";
            if(save) {
                if(s==GIFT && stage<=3) c.delivered=()->commit(c,state);
                else commit(c,state);
            }
            plugin.active.add(e);
            success=true;
            return null;
        } catch(Encounter.Unavailable ex) { return ex.getMessage(); }
        catch(RuntimeException ex) {
            plugin.error(s.id+" stage "+stage,ex);
            return "Unable to play "+s.id+" stage "+stage+". See the server log.";
        } finally { if(!success) e.close(); }
    }

    private String command(Player p,Story s,int stage,StoryProgress state,boolean save) {
        String error=play(p,s,stage,state,true,save,null);
        if(error!=null) return error;
        String suffix=save?(s==GIFT && stage<=3?" Progress saves at the drop.":" Progress saved."):" Preview only.";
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
