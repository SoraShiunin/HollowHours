package net.safirey.hollowhours;

import java.util.Arrays;
import java.util.concurrent.ThreadLocalRandom;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.block.Block;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.util.Vector;

/** Spigot bindings for the ten Blood figures and their scripted poses. */
final class Apparitions implements AttackFlight.Emitter {
    static final Material[] MATERIAL = {
            Material.BLACK_CONCRETE, Material.BLACKSTONE, Material.DEEPSLATE_TILES, Material.GRAY_WOOL,
            Material.SMOOTH_BASALT, Material.PALE_OAK_PLANKS, Material.BONE_BLOCK, Material.QUARTZ_BLOCK,
            Material.CALCITE, Material.WHITE_WOOL, Material.IRON_BLOCK, Material.HEAVY_CORE,
            Material.WAXED_COPPER_BLOCK, Material.WAXED_EXPOSED_COPPER, Material.WAXED_WEATHERED_COPPER, Material.WAXED_OXIDIZED_COPPER,
            Material.GOLD_BLOCK, Material.YELLOW_TERRACOTTA, Material.MUD_BRICKS, Material.BROWN_CONCRETE,
            Material.STRIPPED_DARK_OAK_LOG, Material.DARK_OAK_PLANKS, Material.STRIPPED_PALE_OAK_LOG, Material.RED_WOOL,
            Material.NETHER_WART_BLOCK, Material.CRIMSON_PLANKS, Material.REDSTONE_BLOCK, Material.OCHRE_FROGLIGHT,
            Material.SEA_LANTERN, Material.PEARLESCENT_FROGLIGHT, Material.VERDANT_FROGLIGHT, Material.BLUE_ICE,
            Material.PACKED_ICE, Material.SNOW_BLOCK, Material.LIGHT_BLUE_CONCRETE, Material.CYAN_TERRACOTTA,
            Material.PRISMARINE_BRICKS, Material.DARK_PRISMARINE, Material.MOSS_BLOCK, Material.PALE_MOSS_BLOCK,
            Material.GREEN_TERRACOTTA, Material.PURPLE_CONCRETE, Material.CRYING_OBSIDIAN, Material.AMETHYST_BLOCK,
            Material.WARPED_PLANKS, Material.SOUL_SOIL, Material.SHROOMLIGHT, Material.POLISHED_BLACKSTONE,
            Material.POLISHED_DIORITE, Material.LIGHT_GRAY_WOOL, Material.BLACK_WOOL, Material.RED_SANDSTONE,
            Material.DRIED_KELP_BLOCK, Material.HONEYCOMB_BLOCK, Material.ORANGE_CONCRETE, Material.GRAY_CONCRETE,
            Material.OBSIDIAN, Material.PINK_TERRACOTTA, Material.PURPLE_WOOL, Material.PALE_OAK_LOG,
            Material.LAPIS_BLOCK, Material.CHISELED_TUFF, Material.OCHRE_FROGLIGHT, Material.CHISELED_QUARTZ_BLOCK
    };
    static final Sound[] SOUND = {
            null, Sound.BLOCK_BELL_USE, Sound.BLOCK_BELL_RESONATE,
            Sound.BLOCK_CHAIN_HIT, Sound.BLOCK_LANTERN_BREAK, Sound.ITEM_FLINTANDSTEEL_USE,
            Sound.BLOCK_FIRE_EXTINGUISH, Sound.BLOCK_WOOD_STEP, Sound.BLOCK_WOOD_BREAK,
            Sound.ENTITY_CREAKING_TWITCH, Sound.ENTITY_CREAKING_SWAY, Sound.BLOCK_TRIPWIRE_CLICK_ON,
            Sound.BLOCK_NOTE_BLOCK_HARP, Sound.ENTITY_SHEEP_SHEAR, Sound.BLOCK_WOOL_HIT,
            Sound.ENTITY_SPIDER_STEP, Sound.BLOCK_SNOW_STEP, Sound.BLOCK_GLASS_BREAK,
            Sound.BLOCK_AMETHYST_BLOCK_CHIME, Sound.BLOCK_BONE_BLOCK_STEP, Sound.ENTITY_SKELETON_HURT,
            Sound.ENTITY_TURTLE_EGG_CRACK, Sound.ENTITY_PLAYER_SPLASH, Sound.BLOCK_BUBBLE_COLUMN_BUBBLE_POP,
            Sound.ENTITY_DROWNED_AMBIENT, Sound.ENTITY_IRON_GOLEM_STEP, Sound.BLOCK_FURNACE_FIRE_CRACKLE,
            Sound.BLOCK_FIRE_AMBIENT, Sound.BLOCK_BASALT_STEP, Sound.ENTITY_GOAT_SCREAMING_AMBIENT,
            Sound.BLOCK_GRASS_STEP, Sound.BLOCK_MANGROVE_ROOTS_BREAK, Sound.BLOCK_SCULK_SHRIEKER_SHRIEK,
            Sound.ENTITY_ENDERMAN_TELEPORT, Sound.BLOCK_PORTAL_AMBIENT, Sound.ENTITY_WARDEN_HEARTBEAT,
            Sound.ENTITY_WARDEN_SNIFF, Sound.BLOCK_IRON_TRAPDOOR_CLOSE, Sound.BLOCK_CANDLE_EXTINGUISH,
            Sound.BLOCK_ANVIL_LAND, Sound.ENTITY_FOX_SCREECH, Sound.BLOCK_SOUL_SAND_STEP,
            Sound.ENTITY_SPIDER_AMBIENT, Sound.ENTITY_BREEZE_INHALE, Sound.BLOCK_IRON_DOOR_OPEN,
            Sound.BLOCK_SAND_STEP, Sound.ENTITY_ZOMBIE_VILLAGER_CURE, Sound.ENTITY_GHAST_WARN,
            Sound.ENTITY_CREAKING_FREEZE
    };
    static final Particle[] PARTICLE = {
            null, Particle.SMALL_FLAME, Particle.SMOKE, Particle.ASH,
            Particle.REVERSE_PORTAL, Particle.SNOWFLAKE, Particle.SOUL_FIRE_FLAME, Particle.SPLASH,
            Particle.ELECTRIC_SPARK, Particle.END_ROD, Particle.CRIT, Particle.SCULK_SOUL,
            Particle.FALLING_WATER, Particle.POOF, Particle.CRIMSON_SPORE, Particle.WAX_OFF
    };
    static final Display.Brightness LIT = new Display.Brightness(15,15);

    private final Encounter e;
    private final Location origin, focus;
    private final Location[] lane;
    private final int[] cells;
    private final int height;
    private final float initialYaw, volume;
    private final boolean fighter;
    private final double bodyYaw;
    private Location staged;
    private final double[] state;
    private final double[] cue = new double[12];
    private final BlockDisplay[] parts = new BlockDisplay[28];
    private double[] rows = new double[parts.length*11];
    private double[] previous = new double[rows.length];
    private int count;

    private Apparitions(Encounter e, Location origin, Location focus, Location[] lane,
                        int[] cells, int height, float yaw, double[] state) {
        this.e=e;
        this.origin=origin;
        this.focus=focus;
        this.lane=lane;
        this.cells=cells;
        this.height=height;
        this.initialYaw=yaw;
        this.state=state;
        fighter=Blood.roam_population(e.kind.ordinal(),0)>0;
        e.emitter=this;
        bodyYaw=Math.atan2(state[0],state[1]);
        volume=(float)e.get("volume");
        for (Location point:lane) e.watch(point);
    }

    @Override public Location socket(int style,double[] point) {
        return count>0 && Blood.combat_socket(style,state[2]<0,previous,point)
                ? origin.clone().add(point[0],point[1],point[2]) : null;
    }

    private static boolean clear(Location at, int height, int needsFloor) {
        return needsFloor!=0 ? Scene.clearFloor(at,height) : Scene.clearVolume(at,height);
    }

    private static boolean snow(Material material) {
        return material==Material.SNOW || material==Material.SNOW_BLOCK || material==Material.POWDER_SNOW;
    }

    static boolean start(Encounter e, boolean forced) {
        Location here=e.player.getLocation();
        if (!Scene.loaded(here)) return false;
        Block block=here.getBlock();
        int flags=Wild.environment(e) | (e.world.hasStorm()?4:0);
        if (snow(block.getType()) || (here.getBlockY()>e.world.getMinHeight()
                && snow(block.getRelative(0,-1,0).getType()))) flags|=8;
        double[] sites=new double[48];
        int n=Blood.figure_sites(e.kind.ordinal(),forced,flags,block.getTemperature(),block.getLightLevel(),
                here.getYaw(),ThreadLocalRandom.current().nextInt(1,Integer.MAX_VALUE),sites);
        if (n==0) return false;
        int height=(int)sites[1];
        double[] memory=new double[32];
        int[] cells=new int[192];
        for (int i=0;i<n;i++) {
            Location guess=here.clone().add(sites[6+2*i],0,sites[7+2*i]);
            Location at=Scene.ground(guess,height,(int)sites[2],Scene::clearFloor);
            if (at==null) continue;
            Location focus=at.clone().add(0,sites[3]+Scene.coverLift(at),0);
            if (!Scene.looking(e.player,focus,sites[4])) continue;
            int size=Blood.figure_lane(e.kind.ordinal(),here.getX()-at.getX(),here.getZ()-at.getZ(),
                    sites[5],memory,cells);
            if (size<=0) continue;
            Location[] lane=new Location[size];
            int p=0;
            for (;p<size;p++) {
                Location cell=at.clone().add(cells[p*3],0,cells[p*3+1]);
                if (!clear(cell,height,cells[p*3+2])) break;
                lane[p]=cell;
            }
            if (p!=size) continue;
            Apparitions scene=new Apparitions(e,at,focus,lane,cells,height,here.getYaw(),memory);
            return scene.advance(0) && e.run((int)sites[0],scene::advance);
        }
        if (!forced) return false;
        throw new Encounter.Unavailable("Look straight across level ground with about 10 blocks ahead, "
                +"two blocks clear on either side and "+height+" blocks of headroom.");
    }

    // Both Blood scripts return zero on departure as well as on a completed
    // reveal. Their slots 4 and 5 retain the last accepted player position.
    static boolean observerStayed(double x, double dy, double z, double[] memory) {
        double dx=x-memory[4], dz=z-memory[5];
        return dx*dx+dz*dz<=16 && x*x+z*z<=625 && Math.abs(dy)<=5;
    }

    private boolean advance(int tick) {
        if (tick>0) for (int i=0;i<lane.length;i++) if (!clear(lane[i],height,cells[3*i+2])) return false;
        Location feet=e.player.getLocation();
        Location eye=e.player.getEyeLocation();
        Vector to=focus.toVector().subtract(eye.toVector());
        double aim=to.lengthSquared()>0 ? eye.getDirection().dot(to.normalize()) : 1;
        double x=feet.getX()-origin.getX(), y=feet.getY()-origin.getY(), z=feet.getZ()-origin.getZ();
        int pieces=Blood.figure_tick(e.kind.ordinal(),tick,x,y,z,
                Math.toRadians(initialYaw-eye.getYaw()),Math.toRadians(eye.getPitch()),
                aim,e.player.isSneaking(),state,cue,rows);
        if (pieces==0 && count>0 && fighter && observerStayed(x,y-state[3],z,state)) e.finishedReveal=true;
        if (pieces<=0 || pieces>parts.length || (count!=0 && pieces!=count)) return false;
        count=pieces;
        Location root=origin.clone().add(cue[0],0,cue[1]);
        if (!Scene.loaded(root)) return false;
        double lift=Scene.coverLift(root);
        if (cue[10]>=0 && !render(lift,(int)cue[11],(int)cue[10])) return false;
        root.add(0,lift,0);
        if (fighter && !root.equals(staged)) {
            if (!e.stageFighter(e.kind,0,root,bodyYaw)) return false;
            staged=root;
        }
        if (cue[2]!=0) {
            e.world.playSound(root,SOUND[(int)cue[2]],SoundCategory.AMBIENT,
                    volume*(float)cue[4],(float)cue[3]);
        }
        if (cue[5]!=0) {
            Location at=origin.clone().add(cue[6],cue[7]+lift,cue[8]);
            if (Scene.loaded(at)) e.world.spawnParticle(PARTICLE[(int)cue[5]],at,(int)cue[9],.12,.13,.12,.02);
        }
        return true;
    }

    private boolean render(double lift, int anchored, int interpolation) {
        double fixed=anchored!=0 ? Scene.coverLift(origin) : 0;
        for (int i=0;i<count;i++) {
            int k=i*11;
            rows[k+5]+=(anchored & (1<<i))!=0 ? fixed : lift;
            BlockDisplay part=parts[i];
            if (part!=null && Arrays.equals(rows,k,k+11,previous,k,k+11)) continue;
            int slot=(int)rows[k];
            boolean fresh=part==null;
            if (fresh) part=parts[i]=Displays.block(e,origin,MATERIAL[slot]);
            if (!part.isValid()) return false;
            if (fresh || rows[k]!=previous[k]) {
                if (!fresh) part.setBlock(MATERIAL[slot].createBlockData());
                part.setBrightness((slot>=26 && slot<=30) || slot==46 ? LIT : null);
            }
            Displays.part(part,rows,k+1,fresh?0:interpolation);
        }
        double[] swap=previous;
        previous=rows;
        rows=swap;
        return true;
    }
}
