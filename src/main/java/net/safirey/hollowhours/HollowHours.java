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
    Roaming roaming;
    final PlayerImpact impacts=new PlayerImpact();
    TorchWave torches;
    NamespacedKey temporary, frozen;
    final Set<Encounter> active=new LinkedHashSet<>();
    final Map<UUID,Encounter> actors=new HashMap<>();
    final Map<UUID,History> histories=new HashMap<>();
    private long clock, enabled;
    private int interval;
    private final Map<UUID,Long> mornings = new HashMap<>();
    private static final Scare[] CATALOG = Scare.values();
    private static final int RANDOM = -1;

    static final class History {
        Location anchor, last, mined;
        long since;
        private final long[] times = new long[5];
        History(Player p,long now,int interval) {
            last=anchor=p.getLocation();
            since=System.currentTimeMillis();
            Blood.hour_record(0,now,interval,0,times);
        }
        int sinceWalk(long now) { return Math.clamp(now-times[3], 0, Integer.MAX_VALUE); }
        int sinceDig(long now) { return Math.clamp(now-times[4], 0, Integer.MAX_VALUE); }
    }
    History history(Player p) {
        return histories.computeIfAbsent(p.getUniqueId(),k->new History(p,clock,interval));
    }
    long now() { return clock; }
    void error(String where,Throwable e) { getLogger().log(Level.WARNING,where,e); }

    @Override public void onEnable() {
        try {
            if (Blood.hour_abi()!=30000 || !Blood.hour_night(18000) || CATALOG.length!=Blood.hour_scare_count()) {
                throw new IllegalStateException("Incompatible HollowHours Blood module");
            }
            temporary=new NamespacedKey(this,"actor");
            frozen=new NamespacedKey(this,"restore_ai");
            settings=new Settings(this);
            enabled=0;
            for (Scare scare : CATALOG) if (settings.enabled(scare)) enabled |= scare.bit;
            stories=new Stories(this,enabled);
            interval=Blood.hour_ticks(settings.number("timing.interval-seconds"));
            cooldown=new Cooldowns(this,settings);
            roaming=new Roaming(this);
            torches=new TorchWave(this);
            var events=getServer().getPluginManager();
            events.registerEvents(this,this);
            events.registerEvents(torches,this);
            events.registerEvents(new Protections(this),this);
            for (World w:Bukkit.getWorlds()) {
                for (Chunk c:w.getLoadedChunks()) torches.recover(c);
                for (Entity e:w.getEntities()) recover(e);
            }
            for (Player p:Bukkit.getOnlinePlayers()) history(p);
            Bukkit.getScheduler().runTaskTimer(this,this::tick,1L,1L);
        } catch (Exception | LinkageError ex) {
            getLogger().log(Level.SEVERE,"Cannot start HollowHours. Check the Blood module, config.yml and server version.",ex);
            Bukkit.getPluginManager().disablePlugin(this);
        }
    }
    @Override public void onDisable() {
        if (roaming!=null) roaming.close();
        for (Encounter e:List.copyOf(active)) e.close();
        if (cooldown!=null) cooldown.close();
        histories.clear();
    }
    private void recover(Entity e) {
        if (actors.containsKey(e.getUniqueId())) return;
        if (e.getPersistentDataContainer().has(temporary,PersistentDataType.BYTE)) e.remove();
        else if (e instanceof LivingEntity living && e.getPersistentDataContainer().has(frozen,PersistentDataType.BYTE)) {
            living.setAI(true);
            e.getPersistentDataContainer().remove(frozen);
        }
    }
    @EventHandler public void loaded(EntitiesLoadEvent ev) {
        for (Entity entity:ev.getEntities()) recover(entity);
    }
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true)
    public void unload(ChunkUnloadEvent ev) {
        roaming.unload(ev.getChunk());
        for (Encounter e:List.copyOf(active)) if (e.touches(ev.getChunk())) e.close();
    }
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true)
    public void unload(WorldUnloadEvent ev) { roaming.unload(ev.getWorld()); }
    void cancel(Player p) {
        roaming.cancel(p);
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
                    natural(p,null,Trigger.RETURN);
            },20L);
        }
    }
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true)
    public void board(VehicleEnterEvent ev) {
        if(!(ev.getEntered() instanceof Player p) || !(ev.getVehicle() instanceof Boat boat)) return;
        Bukkit.getScheduler().runTask(this,()->{
            if(p.isOnline() && p.getVehicle()==boat) natural(p,null,Trigger.BOARD);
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
        if(Blood.hour_anchor(h.anchor.getWorld()==to.getWorld()?h.anchor.distanceSquared(to):-1,radius)) {
            h.anchor=to.clone();
            h.since=System.currentTimeMillis();
        }
    }
    private void tick() {
        clock++;
        for(Encounter e:List.copyOf(active)) {
            try { e.tick(); } catch(RuntimeException ex) { error(e.kind.id,ex);e.close(); }
        }
        // A passive sighting owns no story slot. Already queued story beats get
        // first refusal on a tick that also has a roaming approach.
        if(clock%5!=0) { roaming.tick(clock); return; }
        for(Player p:Bukkit.getOnlinePlayers()) {
            History h=history(p);
            Location at=p.getLocation();
            trackAnchor(h,at);
            double dx=at.getX()-h.last.getX(), dz=at.getZ()-h.last.getZ();
            boolean onFoot=h.last.getWorld()==at.getWorld() && !p.isInsideVehicle() && !p.isFlying() && !p.isSwimming();
            int actions=Blood.hour_record(2,clock,interval,onFoot?dx*dx+dz*dz:0,h.times);
            h.last=at;
            if((actions & 1)!=0) h.mined=null;
            if((actions & 2)!=0) natural(p,null,Trigger.STONE);
            if((actions & 4)!=0) natural(p,null,Trigger.PERIODIC);
        }
        roaming.tick(clock);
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
            natural(ev.getPlayer(),Scene.center(block),Trigger.ORE);
        }
    }
    private void recordMine(Player player,Block b) {
        if(!Scene.stone(b)) return;
        History h=history(player);
        h.mined=b.getLocation();
        Blood.hour_record(1,clock,interval,0,h.times);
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
                    && b.getBlockData() instanceof Door d && !d.isOpen()) natural(p,b.getLocation(),Trigger.DOOR);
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
            if(p.isOnline() && p.getWorld()==bed.getWorld() && Blood.hour_wake(
                    clock-mornings.getOrDefault(bed.getWorld().getUID(),-100L),p.getLocation().distanceSquared(bed),p.isSleeping()))
                natural(p,bed,Trigger.WAKE);
        },2L);
    }
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true)
    public void flash(LightningStrikeEvent ev) {
        if(ev.getCause()!=LightningStrikeEvent.Cause.WEATHER || ev.getLightning().isEffect()
                || !ev.getWorld().isThundering()) return;
        double r=settings.get(LIGHTNING_WATCHER,"lightning-radius");
        for (Player p:ev.getWorld().getPlayers()) {
            if(Blood.hour_flash(p.getLocation().distanceSquared(ev.getLightning().getLocation()),r))
                natural(p,ev.getLightning().getLocation(),Trigger.LIGHTNING);
        }
    }
    private boolean wrongOre(Encounter e,Location context) {
        Location at=context!=null?context:e.player.getEyeLocation().add(e.player.getEyeLocation().getDirection());
        if (!Scene.loaded(at)) return false;
        double[] effect=new double[7];
        int duration=Blood.hour_ore(at.getBlock().getBiome()==org.bukkit.block.Biome.ICE_CAVES,effect);
        if (duration==0) return false;
        e.sound(at,"minecraft:entity.ghast.scream",(float)effect[0]);
        e.sound(at,"minecraft:entity.player.hurt",(float)effect[1]);
        e.world.spawnParticle(Particle.BLOCK,at,(int)effect[2],effect[3],effect[3],effect[3],effect[4],
                Material.REDSTONE_BLOCK.createBlockData());
        if (effect[5]>0) {
            e.world.playSound(at,Sound.BLOCK_BRITTLE_ICE_CRACK,SoundCategory.AMBIENT,(float)e.get("volume"),(float)effect[6]);
            e.world.spawnParticle(Particle.FREEZING,at,(int)effect[5],effect[3],effect[3],effect[3],effect[4]);
        }
        return e.run(duration,t->true);
    }

    long playing(Player player) {
        long mask=roaming.mask(player);
        for(Encounter scene:active) if(scene.player==player) mask |= scene.kind.bit;
        return mask;
    }

    private List<Scare> queue(Player player, int event, long now) {
        long[] due = new long[CATALOG.length];
        if (event != RANDOM) {
            for (Scare s : CATALOG) due[s.ordinal()] = cooldown.due(player.getUniqueId(),s);
        }
        int[] order=new int[CATALOG.length];
        int count=Blood.hour_queue(event,enabled,playing(player),settings.flag("story.enabled")
                && settings.flag("story.gift.enabled"),now,due,ThreadLocalRandom.current().nextInt(1,Integer.MAX_VALUE),order);
        if (count < 0 || count > order.length) throw new IllegalStateException("Invalid scare queue");
        List<Scare> plan=new ArrayList<>(count);
        for (int i=0;i<count;i++) plan.add(CATALOG[order[i]]);
        return plan;
    }

    private void natural(Player p, Location context, Trigger trigger) {
        if(roaming.previewing(p)) return;
        long now=System.currentTimeMillis();
        int blocked=(p.isDead()?1:0) | (p.isOnline()?0:2) | (p.getGameMode()==GameMode.SPECTATOR?4:0)
                | (p.isSleeping()?8:0) | (playing(p)!=0?16:0);
        int plan=Blood.hour_opportunity(trigger.ordinal(),blocked,settings.number("timing.chance-percent"),
                ThreadLocalRandom.current().nextDouble(100),now,cooldown.due(p.getUniqueId(),null));
        if ((plan & 1)!=0 && stories.tryNatural(p,trigger,context,now)) return;
        if ((plan & 2)!=0) for(Scare s:queue(p,trigger.ordinal(),now)) {
            if(start(p,s,false,context)==null) { cooldown.start(p.getUniqueId(),s);return; }
        }
    }

    // null means the encounter actually started, otherwise the string explains a skipped attempt.
    private String start(Player p,Scare kind,boolean forced,Location context) {
        int action=Blood.hour_start(kind.ordinal(),playing(p),forced,p.getWorld().getEnvironment()==World.Environment.NORMAL);
        if(action<0) return "That scare is already active for this player.";
        if(action==0) return "This scare needs a different world.";
        Encounter e=new Encounter(this,kind,p);
        e.forced=forced;
        boolean success=false;
        try {
            if(action==2) e.approach=stories.approach(p);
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
            case THE_PROCESSION, BORROWED_STRIDE, THE_BREAKAWAY, THE_FOLD, THE_SPLIT -> Walkers.start(e,forced);
            case BELL_KEEPER, LANTERN_BEARER, THE_MARIONETTE, THE_SEAMSTRESS, SNOW_WIDOW,
                 THE_MOULT, THE_DIVER, CHIMNEY_MAN, ANTLERED_GUEST, THE_NEGATIVE -> Apparitions.start(e,forced);
            case IRON_WITNESS, SOULS_REMEMBER, LAST_ENDERMAN -> Omens.start(e,forced);
            case GIFT -> Gift.scene(e,2,null,()->{});
            case LAST_TORCH -> torches.start(e);
            case WITHER_SKELETON,SKULL_FOX,FORGOTTEN_MINER,STARING_HERD,SCARECROW,
                 PASSENGER,LIGHTNING_WATCHER,IMPOSTOR -> Creatures.start(e,forced);
            default -> Hauntings.start(e,forced,context);
        };
    }

    @Override public boolean onCommand(CommandSender sender,Command command,String label,String[] args) {
        if(!sender.hasPermission("scares.force")) { sender.sendMessage("Missing scares.force."); return true; }
        if(args.length>0 && args[0].equalsIgnoreCase("story")) return StoryCommands.run(sender,args,stories);
        if(args.length>0 && (args[0].equalsIgnoreCase("spawn") || args[0].equalsIgnoreCase("despawn")))
            return RoamCommands.run(sender,args,roaming,settings);
        if(args.length!=3 || !args[0].equalsIgnoreCase("force")) return false;
        Player p=Bukkit.getPlayerExact(args[1]);
        if(p==null || p.isDead() || (sender instanceof Player who && !who.canSee(p))) {
            sender.sendMessage("Choose an online, living player.");return true;
        }
        boolean random=args[2].equalsIgnoreCase("random");
        Scare selected=Scare.named(args[2]);
        if(!random && selected==null) { sender.sendMessage("Unknown scare. Use tab completion for names.");return true; }
        List<Scare> pool=random?queue(p,RANDOM,0):List.of(selected);
        for(Scare s:pool) {
            String message=start(p,s,true,null);
            if(message==null) {
                sender.sendMessage("Started "+s.id+" for "+p.getName()+".");
                if(active.stream().anyMatch(e->e.player==p && e.kind==s && e.forced && !e.staged.isEmpty()))
                    sender.sendMessage("This creature can fight after the scare. Stop it with /scare despawn "+p.getName()+".");
                return true;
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
        if(args.length>=2 && (args[0].equalsIgnoreCase("spawn") || args[0].equalsIgnoreCase("despawn")))
            return RoamCommands.complete(sender,args);
        if(args.length==1) items.addAll(List.of("force","story","spawn","despawn"));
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
