package net.safirey.hollowhours;

import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;

/** Creature sounds and local effects. Windups are conveyed by movement and sound. */
final class CombatCues {
    private CombatCues() {}

    private enum Cue {
        MELEE(Sound.BLOCK_BONE_BLOCK_HIT, Sound.ENTITY_PLAYER_ATTACK_SWEEP, Particle.CRIT),
        CLONES(Sound.ENTITY_CREAKING_TWITCH, Sound.BLOCK_MANGROVE_ROOTS_BREAK, Particle.WHITE_ASH),
        RUSH(Sound.ENTITY_CREAKING_FREEZE, Sound.ENTITY_CREAKING_ATTACK, Particle.POOF),
        TOLL(Sound.BLOCK_CHAIN_HIT, Sound.BLOCK_BELL_USE, Particle.ELECTRIC_SPARK),
        CHIME(Sound.BLOCK_BELL_RESONATE, Sound.BLOCK_NOTE_BLOCK_BELL, Particle.SOUL),
        FLARE(Sound.BLOCK_LANTERN_HIT, Sound.BLOCK_FIRE_EXTINGUISH, Particle.LARGE_SMOKE),
        PULL(Sound.BLOCK_CHAIN_PLACE, Sound.ITEM_TRIDENT_RETURN, Particle.SOUL_FIRE_FLAME),
        YANK(Sound.BLOCK_TRIPWIRE_CLICK_ON, Sound.BLOCK_TRIPWIRE_DETACH, Particle.END_ROD),
        FLURRY(Sound.BLOCK_CHAIN_HIT, Sound.ITEM_SHEARS_SNIP, Particle.SWEEP_ATTACK),
        FREEZE(Sound.BLOCK_ICE_CRYSTAL_HIT, Sound.BLOCK_FROSTED_ICE_BREAK, Particle.SNOWFLAKE),
        SHARD(Sound.BLOCK_GLASS_HIT, Sound.BLOCK_ICE_CRYSTAL_BREAK, Particle.SNOWFLAKE),
        HUSK(Sound.ENTITY_TURTLE_EGG_CRACK, Sound.ENTITY_TURTLE_EGG_BREAK, Particle.ASH),
        VENOM(Sound.ENTITY_SPIDER_AMBIENT, Sound.ENTITY_SLIME_ATTACK, Particle.WITCH),
        RAM(Sound.ENTITY_GOAT_PREPARE_RAM, Sound.ENTITY_GOAT_LONG_JUMP, Particle.CLOUD),
        STOMP(Sound.ENTITY_HORSE_STEP, Sound.ENTITY_GOAT_RAM_IMPACT, Particle.POOF),
        FLANK(Sound.ENTITY_BREEZE_INHALE, Sound.ENTITY_ENDERMAN_TELEPORT, Particle.REVERSE_PORTAL),
        MIRROR(Sound.BLOCK_AMETHYST_BLOCK_RESONATE, Sound.ITEM_SHIELD_BLOCK, Particle.ENCHANTED_HIT);

        final Sound warning, release;
        final Particle burst;

        Cue(Sound warning, Sound release, Particle burst) {
            this.warning=warning;
            this.release=release;
            this.burst=burst;
        }
    }

    private static Cue cue(Scare kind, int ability) {
        if (ability==0) return Cue.MELEE;
        return switch (kind) {
            case BIRCH_WALKER -> ability==1 ? Cue.CLONES : Cue.RUSH;
            case BELL_KEEPER -> ability==1 ? Cue.TOLL : Cue.CHIME;
            case LANTERN_BEARER -> ability==1 ? Cue.FLARE : Cue.PULL;
            case THE_MARIONETTE -> ability==1 ? Cue.YANK : Cue.FLURRY;
            case SNOW_WIDOW -> ability==1 ? Cue.FREEZE : Cue.SHARD;
            case THE_MOULT -> ability==1 ? Cue.HUSK : Cue.VENOM;
            case ANTLERED_GUEST -> ability==1 ? Cue.RAM : Cue.STOMP;
            case THE_NEGATIVE -> ability==1 ? Cue.FLANK : Cue.MIRROR;
            default -> Cue.MELEE;
        };
    }

    private static boolean loaded(Encounter owner, Location at) {
        return at!=null && at.getWorld()==owner.world && Scene.loaded(at);
    }

    private static void sound(Encounter owner, RoamBody body, Location at, Sound clip, float gain, float pitch) {
        float volume=(float)owner.plugin.settings.get(body.kind,"volume")*gain;
        if (volume>0 && loaded(owner,at)) owner.world.playSound(at,clip,SoundCategory.HOSTILE,volume,pitch);
    }

    static void play(Encounter owner, RoamBody body, int ability, int phase, int tick) {
        if (owner.closed || tick<0 || (phase!=1 && phase!=2)) return;
        Cue cue=cue(body.kind,ability);
        boolean blink=cue==Cue.FREEZE || cue==Cue.FLANK;
        boolean charge=cue==Cue.RAM || cue==Cue.RUSH;
        boolean pulse=cue==Cue.CHIME && (tick==14 || tick==28)
                || cue==Cue.FLURRY && (tick==10 || tick==20);
        if (phase==1 && tick!=0) return;
        if (phase==2 && !pulse && tick!=0 && !(blink && tick==8) && !(charge && tick%4==0)) return;
        Location feet=body.feet();
        if (!loaded(owner,feet)) return;
        Location chest=feet.clone().add(0,1.28,0);
        if (phase==1) {
            sound(owner,body,chest,cue.warning,ability==0 ? .27f : .63f,.78f);
            return;
        }
        if (charge && tick>0) {
            if (body.motion>0) owner.world.spawnParticle(cue.burst,feet,3,.18,.08,.18,.016);
            return;
        }
        if (!loaded(owner,chest)) return;
        if (blink && tick==0) {
            owner.world.spawnParticle(cue.burst,chest,6,.24,.41,.24,.02);
            return;
        }
        sound(owner,body,chest,cue.release,ability==0 ? .45f : .82f,
                cue==Cue.CHIME ? 1.03f-.012f*tick : cue==Cue.FLURRY ? .91f+.02f*tick : .86f);
        if (cue==Cue.FLURRY || cue==Cue.MELEE || cue==Cue.VENOM) {
            Location hit=chest.add(Math.sin(body.yaw)*.92,-.31,Math.cos(body.yaw)*.92);
            if (loaded(owner,hit)) owner.world.spawnParticle(cue.burst,hit,cue==Cue.FLURRY ? 1 : 4,.12,.1,.12,.02);
        } else if (cue==Cue.PULL || cue==Cue.YANK || cue==Cue.SHARD) {
            owner.world.spawnParticle(cue.burst,chest,3,.12,.15,.12,.015);
        } else owner.world.spawnParticle(cue.burst,charge || cue==Cue.STOMP ? feet : chest,8,.35,.22,.35,.035);
    }

    static void hurt(Encounter owner, RoamBody body) {
        Location chest=body.feet().add(0,1.22,0);
        if(!loaded(owner,chest) || body.concealed()) return;
        // The invisible carrier is silent and has no visible red hurt flash.
        // A brief material-specific sound confirms a real, uncancelled hit.
        Sound hit=switch(body.kind) {
            case BIRCH_WALKER -> Sound.BLOCK_WOOD_BREAK;
            case BELL_KEEPER -> Sound.BLOCK_BELL_RESONATE;
            case LANTERN_BEARER -> Sound.BLOCK_LANTERN_HIT;
            case THE_MARIONETTE -> Sound.BLOCK_TRIPWIRE_CLICK_ON;
            case SNOW_WIDOW -> Sound.BLOCK_GLASS_BREAK;
            case THE_MOULT -> Sound.ENTITY_TURTLE_EGG_CRACK;
            case ANTLERED_GUEST -> Sound.ENTITY_GOAT_HURT;
            default -> Sound.BLOCK_AMETHYST_BLOCK_HIT;
        };
        sound(owner,body,chest,hit,.57f,.69f);
    }

    static void fade(Encounter owner, RoamBody body, boolean death) {
        Location at=body.feet().add(0,1.08,0);
        if (!loaded(owner,at)) return;
        sound(owner,body,at,death ? Sound.PARTICLE_SOUL_ESCAPE : Sound.ENTITY_CREAKING_SWAY,
                death ? .74f : .3f,death ? .72f : 1.28f);
        owner.world.spawnParticle(death ? Particle.SOUL : Particle.WHITE_ASH,at,death ? 11 : 5,.24,.54,.24,.022);
    }
}
