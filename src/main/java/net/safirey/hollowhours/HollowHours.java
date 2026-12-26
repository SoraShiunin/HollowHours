package net.safirey.hollowhours;

import java.util.*;
import java.util.concurrent.ThreadLocalRandom;
import java.util.logging.Level;
import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.block.data.type.Door;
import org.bukkit.command.*;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.block.*;
import org.bukkit.event.entity.*;
import org.bukkit.event.player.*;
import org.bukkit.event.weather.LightningStrikeEvent;
import org.bukkit.event.vehicle.VehicleEnterEvent;
import net.safirey.hollowhours.Story.Trigger;
import org.bukkit.event.world.*;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import static net.safirey.hollowhours.Scare.*;

public final class HollowHours extends JavaPlugin implements Listener {
    Settings settings;
    Stories stories;
    Cooldowns cooldown;
    TorchWave torches;
    NamespacedKey temporary, frozen;
    final Set<Encounter> active=new LinkedHashSet<>();
    final Map<UUID,Encounter> actors=new HashMap<>();
    final Map<UUID,History> histories=new HashMap<>();
    private int clock, interval;
    private final Map<UUID,Integer> mornings = new HashMap<>();
    private static final List<Scare> PERIODIC=Arrays.stream(Scare.values())
            .filter(s->s!=WRONG_ORE && s!=MESSAGE && s!=LIGHTNING_WATCHER && s!=UNINVITED_GUEST).toList();

    static final class History {
        Location anchor, last, mined;
        long since;
        int miningCheck=-1, nextMiningRoll;
        int next, walking=-1000, digging=-1000;
        History(Player p,int now,int interval) {
            last=anchor=p.getLocation();
            since=System.currentTimeMillis();
            next=now+interval;
        }
    }
    History history(Player p) {
        return histories.computeIfAbsent(p.getUniqueId(),k->new History(p,clock,interval));
    }
    int now() { return clock; }
    void error(String where,Throwable e) { getLogger().log(Level.WARNING,where,e); }

    @Override public void onEnable() {
        try {
            temporary=new NamespacedKey(this,"actor");
            frozen=new NamespacedKey(this,"restore_ai");
            settings=new Settings(this);
            stories=new Stories(this);
            interval=(int)Math.round(20*settings.number("timing.interval-seconds"));
            cooldown=new Cooldowns(this,settings);
            torches=new TorchWave(this);
            var events=getServer().getPluginManager();
            events.registerEvents(this,this);
            events.registerEvents(torches,this);
            events.registerEvents(new Protections(this),this);
            for (World w:Bukkit.getWorlds()) {
                for (Chunk c:w.getLoadedChunks()) torches.recover(c);
                for (LivingEntity e:w.getLivingEntities()) recover(e);
            }
            for (Player p:Bukkit.getOnlinePlayers()) history(p);
            Bukkit.getScheduler().runTaskTimer(this,this::tick,1L,1L);
        } catch (Exception ex) {
            getLogger().log(Level.SEVERE,"Cannot start HollowHours. Check config.yml and server version.",ex);
            Bukkit.getPluginManager().disablePlugin(this);
        }
    }
    @Override public void onDisable() {
        for (Encounter e:List.copyOf(active)) e.close();
        if (cooldown!=null) cooldown.close();
        histories.clear();
    }
    private void recover(LivingEntity e) {
        if (e.getPersistentDataContainer().has(temporary,PersistentDataType.BYTE) && !actors.containsKey(e.getUniqueId())) e.remove();
        else if (e.getPersistentDataContainer().has(frozen,PersistentDataType.BYTE)) {
            e.setAI(true);
            e.getPersistentDataContainer().remove(frozen);
        }
    }
    @EventHandler public void loaded(EntitiesLoadEvent ev) {
        for (Entity entity:ev.getEntities()) if (entity instanceof LivingEntity l) recover(l);
    }
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true)
    public void unload(ChunkUnloadEvent ev) {
        for (Encounter e:List.copyOf(active)) if (e.touches(ev.getChunk())) e.close();
    }
    void cancel(Player p) {
        histories.remove(p.getUniqueId());
        for (Encounter e:List.copyOf(active)) if(e.player==p) e.close();
    }
    @EventHandler public void quit(PlayerQuitEvent ev) { cancel(ev.getPlayer()); stories.forget(ev.getPlayer()); }
    @EventHandler public void changed(PlayerChangedWorldEvent ev) {
        Player p=ev.getPlayer();
        cancel(p);
        history(p);
        if(p.getWorld().getEnvironment()==World.Environment.THE_END) {
            stories.enteredEnd(p);
            Bukkit.getScheduler().runTaskLater(this,()->{
                if(p.isOnline() && p.getWorld().getEnvironment()==World.Environment.THE_END)
                    natural(p,List.of(),null,Trigger.RETURN);
            },20L);
        }
    }
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true)
    public void board(VehicleEnterEvent ev) {
        if(!(ev.getEntered() instanceof Player p) || !(ev.getVehicle() instanceof Boat boat)) return;
        Bukkit.getScheduler().runTask(this,()->{
            if(p.isOnline() && p.getVehicle()==boat) natural(p,List.of(),null,Trigger.BOARD);
        });
    }
    @EventHandler public void died(PlayerDeathEvent ev) { cancel(ev.getEntity()); }
    @EventHandler public void join(PlayerJoinEvent ev) { history(ev.getPlayer()); }
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true)
    public void move(PlayerMoveEvent ev) {
        Location to=ev.getTo(), from=ev.getFrom();
        if(to==null || from.getWorld()!=to.getWorld() || from.distanceSquared(to)==0) return;
        trackAnchor(history(ev.getPlayer()),to);
    }
    private void trackAnchor(History h,Location to) {
        double radius=settings.get(CREEPY_SOUNDS,"radius");
        if(h.anchor.getWorld()!=to.getWorld() || h.anchor.distanceSquared(to)>radius*radius) {
            h.anchor=to.clone();
            h.since=System.currentTimeMillis();
        }
    }
    private void tick() {
        clock++;
        for(Encounter e:List.copyOf(active)) {
            try { e.tick(); } catch(RuntimeException ex) { error(e.kind.id,ex);e.close(); }
        }
        if(clock%5!=0) return;
        for(Player p:Bukkit.getOnlinePlayers()) {
            History h=history(p);
            Location at=p.getLocation();
            trackAnchor(h,at);
            if(h.last.getWorld()==at.getWorld() && !p.isInsideVehicle() && !p.isFlying() && !p.isSwimming()
                    && Math.hypot(at.getX()-h.last.getX(),at.getZ()-h.last.getZ())>0.15) h.walking=clock;
            h.last=at;
            if(clock-h.digging>100) h.mined=null;
            if(h.miningCheck>=0 && clock>=h.miningCheck) {
                h.miningCheck=-1;
                if(clock>=h.nextMiningRoll) {
                    h.nextMiningRoll=clock+interval;
                    natural(p,List.of(),null,Trigger.STONE);
                }
            }
            if(clock>=h.next) {
                h.next=clock+interval;
                natural(p,PERIODIC,null,Trigger.PERIODIC);
            }
        }
    }

    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true)
    public void mine(BlockDamageEvent ev) { recordMine(ev.getPlayer(),ev.getBlock()); }
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true)
    public void mined(BlockBreakEvent ev) {
        Block block=ev.getBlock();
        recordMine(ev.getPlayer(),block);
        if(block.getType()==Material.DIAMOND_ORE || block.getType()==Material.DEEPSLATE_DIAMOND_ORE)
        {
            stories.diamond(ev.getPlayer());
            natural(ev.getPlayer(),List.of(WRONG_ORE),Scene.center(block),Trigger.ORE);
        }
    }
    private void recordMine(Player player,Block b) {
        if(!Scene.stone(b)) return;
        History h=history(player); h.mined=b.getLocation(); h.digging=clock;
        h.miningCheck=clock+8;
    }
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true)
    public void door(PlayerInteractEvent ev) {
        Block b=ev.getClickedBlock();
        if(ev.getAction()!=Action.RIGHT_CLICK_BLOCK || ev.getHand()!=org.bukkit.inventory.EquipmentSlot.HAND
                || b==null || !Tag.WOODEN_DOORS.isTagged(b.getType())
                || !(b.getBlockData() instanceof Door door) || !door.isOpen()) return;
        Player p=ev.getPlayer();
        Bukkit.getScheduler().runTask(this,()->{
            if(p.isOnline() && p.getWorld()==b.getWorld() && Scene.loaded(b.getLocation())
                    && b.getBlockData() instanceof Door d && !d.isOpen()) natural(p,List.of(UNINVITED_GUEST),b.getLocation(),Trigger.DOOR);
        });
    }
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true)
    public void skip(TimeSkipEvent ev) {
        if(ev.getSkipReason()==TimeSkipEvent.SkipReason.NIGHT_SKIP) mornings.put(ev.getWorld().getUID(),clock);
    }
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true)
    public void wake(PlayerBedLeaveEvent ev) {
        Player p=ev.getPlayer();
        Location bed=ev.getBed().getLocation();
        Bukkit.getScheduler().runTaskLater(this,()->{
            if(p.isOnline() && p.getWorld()==bed.getWorld() && !p.isSleeping()
                    && p.getLocation().distanceSquared(bed)<36 && (clock-mornings.getOrDefault(bed.getWorld().getUID(),-100)>0)
                    && clock-mornings.getOrDefault(bed.getWorld().getUID(),-100)<=5)
                natural(p,List.of(MESSAGE),bed,Trigger.WAKE);
        },2L);
    }
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true)
    public void flash(LightningStrikeEvent ev) {
        if(ev.getCause()!=LightningStrikeEvent.Cause.WEATHER || ev.getLightning().isEffect()
                || !ev.getWorld().isThundering()) return;
        double r=settings.get(LIGHTNING_WATCHER,"lightning-radius");
        for (Player p:ev.getWorld().getPlayers()) {
            if(p.getLocation().distanceSquared(ev.getLightning().getLocation())<=r*r)
                natural(p,List.of(LIGHTNING_WATCHER),ev.getLightning().getLocation(),null);
        }
    }
    private boolean wrongOre(Encounter e,Location context) {
        Location at=context==null?e.player.getEyeLocation().add(e.player.getEyeLocation().getDirection()):context;
        e.sound(at,"minecraft:entity.ghast.scream",1.3f);
        e.sound(at,"minecraft:entity.player.hurt",.65f);
        e.world.spawnParticle(Particle.BLOCK,at,45,.32,.32,.32,.08,Material.REDSTONE_BLOCK.createBlockData());
        return e.run(1,t->false);
    }
    private void natural(Player p,List<Scare> pool,Location context,Trigger trigger) {
        if(p.isDead() || !p.isOnline() || p.getGameMode()==GameMode.SPECTATOR || p.isSleeping()) return;
        long now=System.currentTimeMillis();
        if(active.stream().anyMatch(e->e.player==p)) return;
        if(ThreadLocalRandom.current().nextDouble(100)>=settings.number("timing.chance-percent")) return;
        // A cooldown on an ordinary scare must never hide an event from a story.
        if(trigger!=null && stories.tryNatural(p,trigger,context,now)) return;
        if(pool.isEmpty() || !cooldown.ready(p.getUniqueId(),null,now)) return;
        // A random permutation and the first runnable entry give every fitting scare equal odds.
        List<Scare> choices=new ArrayList<>(pool);
        Collections.shuffle(choices);
        if(settings.flag("story.enabled") && settings.flag("story.gift.enabled")) choices.remove(GIFT);
        for(Scare s:choices) {
            if(!settings.enabled(s) || !cooldown.ready(p.getUniqueId(),s,now)) continue;
            if(start(p,s,false,context)==null) { cooldown.start(p.getUniqueId(),s);return; }
        }
    }
    // null means the encounter actually started, otherwise the string explains a skipped attempt.
    private String start(Player p,Scare kind,boolean forced,Location context) {
        if(active.stream().anyMatch(e->e.player==p && e.kind==kind)) return "That scare is already active for this player.";
        Encounter e=new Encounter(this,kind,p);
        boolean success=false;
        try {
            if(kind==SCARECROW && !forced) e.approach=stories.approach(p);
            success=scene(e,forced,context);
            if(!success) return "No suitable location for "+kind.id+" near "+p.getName()+".";
            active.add(e);
            return null;
        } catch(Encounter.Unavailable ex) { return ex.getMessage(); }
        catch(RuntimeException ex) { error(kind.id,ex);return "Could not start "+kind.id+". Check the server log."; }
        finally { if(!success) e.close(); }
    }

    boolean scene(Encounter e,boolean forced,Location context) {
        return switch(e.kind) {
            case OCCUPIED_BED, OPEN_CHEST -> Home.start(e,forced);
            case BOTTOMLESS_PIT, MINECART, CEILING_CRAWLER -> Depths.start(e,forced);
            case WRONG_ORE -> wrongOre(e,context);
            case BIRCH_WALKER, CAMPSITE, LOST_CHILD -> Wild.start(e,forced);
            case IRON_WITNESS, SOULS_REMEMBER, LAST_ENDERMAN -> Omens.start(e,forced);
            case GIFT -> (forced || e.world.getEnvironment()==World.Environment.NORMAL) && Gift.scene(e,2,null,()->{});
            case LAST_TORCH -> torches.start(e);
            case WITHER_SKELETON,SKULL_FOX,FORGOTTEN_MINER,STARING_HERD,SCARECROW,
                 PASSENGER,LIGHTNING_WATCHER,IMPOSTOR -> Creatures.start(e,forced);
            default -> Hauntings.start(e,forced,context);
        };
    }

    @Override public boolean onCommand(CommandSender sender,Command command,String label,String[] args) {
        if(!sender.hasPermission("scares.force")) { sender.sendMessage("Missing scares.force."); return true; }
        if(args.length>0 && args[0].equalsIgnoreCase("story")) return StoryCommands.run(sender,args,stories);
        if(args.length!=3 || !args[0].equalsIgnoreCase("force")) return false;
        Player p=Bukkit.getPlayerExact(args[1]);
        if(p==null || p.isDead() || (sender instanceof Player who && !who.canSee(p))) {
            sender.sendMessage("Choose an online, living player.");return true;
        }
        boolean random=args[2].equalsIgnoreCase("random");
        Scare selected=Scare.named(args[2]);
        if(!random && selected==null) { sender.sendMessage("Unknown scare. Use tab completion for names.");return true; }
        List<Scare> pool=new ArrayList<>();
        if(random) {
            for(Scare s:Scare.values()) if(settings.enabled(s)) pool.add(s);
            Collections.shuffle(pool);
        } else pool.add(selected);
        for(Scare s:pool) {
            String message=start(p,s,true,null);
            if(message==null) {
                sender.sendMessage("Started "+s.id+" for "+p.getName()+".");return true;
            }
            if(!random) { sender.sendMessage(message);return true; }
        }
        sender.sendMessage("No enabled scare fits the current surroundings.");
        return true;
    }
    @Override public List<String> onTabComplete(CommandSender sender,Command command,String label,String[] args) {
        List<String> items=new ArrayList<>();
        if(!sender.hasPermission("scares.force") || args.length==0) return items;
        if(args.length>=2 && args[0].equalsIgnoreCase("story")) return StoryCommands.complete(sender,args,stories);
        if(args.length==1) items.addAll(List.of("force","story"));
        else if(args[0].equalsIgnoreCase("force")) {
            if(args.length==2) for(Player p:Bukkit.getOnlinePlayers()) {
                if(!(sender instanceof Player who) || who.canSee(p)) items.add(p.getName());
            }
            if(args.length==3) { items.add("random");for(Scare s:Scare.values()) items.add(s.id); }
        }
        String prefix=args[args.length-1].toLowerCase(Locale.ROOT);
        items.removeIf(i->!i.toLowerCase(Locale.ROOT).startsWith(prefix));
        return items;
    }
}
