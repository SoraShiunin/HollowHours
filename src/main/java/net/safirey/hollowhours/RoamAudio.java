package net.safirey.hollowhours;

import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.entity.Player;

/** Positional sound bindings for Blood's gait and encounter cues. */
final class RoamAudio {
    private static final int HOOF=100, REAR_STEP=101;
    private RoamAudio() {}

    private static Sound sound(int slot) {
        return slot==HOOF ? Sound.ENTITY_HORSE_STEP : Apparitions.SOUND[slot];
    }

    private static boolean loaded(Encounter e, Location at) {
        return at!=null && at.getWorld()==e.world && Scene.loaded(at);
    }

    static void step(Encounter e, RoamBody body, double oldStride) {
        if(e.closed || body.stride<=oldStride) return;
        double[] mix=new double[2];
        int slot=Blood.roam_audio(body.kind.ordinal(),0,oldStride,body.stride,mix);
        if(slot==0) return;
        // A Gathering's members have separate volume settings.
        float volume=(float)(e.plugin.settings.get(body.kind,"volume")*mix[1]);
        if(volume<=0) return;
        Location at=body.feet();
        if(loaded(e,at)) e.world.playSound(at,sound(slot),SoundCategory.AMBIENT,volume,(float)mix[0]);
    }

    static void cue(Encounter e, Player focus, Location feet, Location lantern, int id) {
        if(e.closed || id<=0) return;
        double[] mix=new double[2];
        int slot=Blood.roam_audio(e.kind.ordinal(),id,0,0,mix);
        if(slot==0) return;
        Location at=feet;
        Sound clip=slot==REAR_STEP ? Sound.BLOCK_GRASS_STEP : sound(slot);
        if(slot==REAR_STEP || id==14) {
            if(focus==null || !focus.isOnline() || focus.getWorld()!=e.world) return;
            Location ear=focus.getEyeLocation();
            if(!loaded(e,ear)) return;
            at=ear;
            // Each beat uses the listener's current yaw. A wall or unloaded
            // chunk pulls the sound to their ear instead of crossing it.
            if(slot==REAR_STEP) {
                Location behind=focus.getLocation().add(Scene.flat(ear).multiply(-1.75));
                if(Scene.clearFloor(behind,1)) {
                    Location floor=Scene.surface(behind);
                    Location source=floor.clone().add(0,.1,0);
                    if(Scene.sight(ear,source)) {
                        at=source;
                        clip=floor.subtract(0,.03,0).getBlock().getBlockData().getSoundGroup().getStepSound();
                    }
                }
            } else {
                Location breath=ear.clone().add(Scene.flat(ear).multiply(-.72));
                if(Scene.sight(ear,breath)) at=breath;
            }
        } else if(id==13 && lantern!=null) {
            at=lantern;
        }
        if(!loaded(e,at)) return;
        if(id==13) e.world.spawnParticle(Particle.SMOKE,at,5,.06,.085,.06,.012);
        float volume=(float)(e.get("volume")*mix[1]);
        if(volume>0) e.world.playSound(at,clip,SoundCategory.AMBIENT,volume,(float)mix[0]);
    }
}
