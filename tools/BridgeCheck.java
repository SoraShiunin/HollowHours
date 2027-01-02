package net.safirey.hollowhours;

import java.util.Arrays;
import net.safirey.hollowhours.internal.chicory.runtime.TrapException;

/** Exercise the shaded jar with no server, Bukkit classes or native runtime on the class path. */
public final class BridgeCheck {
    private static void require(boolean good, String step) {
        if (!good) throw new AssertionError(step);
    }

    public static void main(String[] args) {
        require(Blood.hour_abi() == 30000, "Blood ABI");
        require(Blood.hour_night(18000) && !Blood.hour_night(6000), "night and day");
        recoverAfterTrap();
        require(Blood.hour_alive(false, true, false, true, true), "boolean");
        require(!Blood.hour_alive(true, true, false, true, true), "boolean false");
        require(Blood.story_goal(-10L, 1, 6, 150, 10.0) == 139, "signed 64-bit player key");

        int chapters = 0;
        for (Story story : Story.values()) {
            for (int i = 1; i <= story.count; i++) {
                require(story.kind(i) != null && !story.hint(i).isBlank(), "catalog " + story + "/" + i);
                chapters++;
            }
        }
        int scares = Blood.hour_scare_count();
        require(scares == 44 && Scare.values().length == scares && Story.values().length == 11 && chapters == 65,
                "scripted catalog");
        long all = (1L << scares) - 1;
        long[] cooldowns = new long[scares];
        int[] queue = new int[scares];
        Arrays.fill(cooldowns, 1234567890123L);
        Arrays.fill(queue, -1);
        require(Blood.hour_queue(-1, all, 0, true, 0, new long[scares - 1], 31, queue) == -1
                && Arrays.stream(queue).allMatch(id -> id == -1), "short cooldown slice leaves queue untouched");
        require(Blood.hour_queue(-1, all, 0, true, 0, cooldowns, 31, queue) == scares
                && Arrays.stream(queue).allMatch(id -> id >= 0 && id < scares)
                && Arrays.stream(queue).distinct().count() == scares, "random force covers every scare once");
        require(Blood.hour_queue(Story.Trigger.PERIODIC.ordinal(), all, 0, false, 1, cooldowns, 31, queue) == 0,
                "natural cooldown");
        require(Blood.hour_queue(-1, Scare.THE_NEGATIVE.bit, 3L, false, 1, cooldowns, 31, queue) == 1
                && queue[0] == Scare.THE_NEGATIVE.ordinal(), "64-bit scare mask");
        int[] plan = new int[22];
        long[] progress = new long[66];
        progress[0] = 2;
        progress[1] = 63;
        progress[2] = 100;
        progress[6] = 1;
        progress[7] = 63;
        require(Blood.story_plan(progress, Story.Trigger.PERIODIC.ordinal(), 50, 0, 1, 0, 0, 11, 40, 0, plan) == 1
                && plan[0] == Story.REPLACEMENT.ordinal() && plan[1] == 1, "waiting stories don't block others");
        long[] state = {0, 1, 21, 1, 0, 0};
        double[] delays = {20, 65, 10080, 2, 1, 14};
        require(Blood.story_commit(Story.GIFT.ordinal(), 1, 29, 1000, 500, delays, 0.0, state) == 7
                && state[0] == 3 && state[4] == 1201000 && state[5] == 48500, "save state slices");

        int[] message = new int[64];
        int length = -Blood.home_chapter(Story.REPLACEMENT.ordinal(), 6, 1, false, false, message);
        require(length > 0 && new String(message, 0, length).equals("Which one of|us is real?||Ask the wolf."), "text");
        double[] parts = new double[480];
        require(Blood.hour_spots(90, 5, 8, true, 134, parts) == 36 && parts[2] < -4, "placement");
        require(Blood.echo_crack_tick(26, 40, true, 0, 0, 1, parts) && parts[4] > 0 && parts[9] > .4, "claw");
        require(Blood.home_print(0, 0, 3, 0, 1, 0, parts) == 0, "fresh footprint");
        require(Blood.hour_pose(1, 3, 5, 2, 4, 6, Math.PI/2, 0, 0, parts)
                && Math.abs(parts[0] + 2.0) < 1e-6 && Math.abs(parts[2] - 6.0) < 1e-6, "display pivot");
        require(Blood.creature_crow_pose(90, 3, false, parts) == 16 && parts[1] > 0 && parts[10] > 0, "scarecrow");
        require(Blood.cave_legs(0, 0, 4, parts) == 0, "crawler");
        require(Blood.omen_shards(8, 10, .5, parts) == 4 && Arrays.stream(parts).allMatch(Double::isFinite), "shards");
        walkers();
        figures();
        roaming();
        scareImpacts();
        projectiles();
        System.out.println("HollowHours bridge OK: packaged Wasm, 44 scares, 11 stories, 65 stages, 8 roamers, 6 roaming events, combat, 6 projectiles, save data and poses");
    }

    private static void roaming() {
        int[] kinds = {22, 34, 35, 36, 38, 39, 42, 43}, pieces = {16, 27, 28, 28, 28, 28, 28, 26};
        int[] leaders = {-1, 22, 36, 34, 42, 35, 43}, group = {1, 3, 1, 4, 4, 1, 1};
        require(RoamEvent.SPECIES.size() == kinds.length && RoamEvent.values().length == leaders.length
                && RoamEvent.NORMAL.ordinal() == 0, "roaming catalog");
        for (RoamEvent event : RoamEvent.values()) {
            if (event == RoamEvent.NORMAL) continue;
            int id = event.ordinal(), kind = event.kind.ordinal();
            require(RoamEvent.named(event.id) == event && RoamEvent.named(event.id.replace('_','-')) == event
                    && RoamEvent.species(event.id) == null, "spawn name " + event);
            double[] layout = new double[20];
            require(kind == leaders[id] && Blood.roam_population(kind, id) == group[id]
                    && Blood.roam_formation(kind, id, 0, 3, layout) == group[id]
                    && layout[0] == kind && Math.abs(layout[17] - 12) < 1e-6
                    && Math.abs(layout[19] - 8) < 1e-6, "formation " + event);
        }
        for (int i = 0; i < kinds.length; i++) {
            Scare species = RoamEvent.SPECIES.get(i);
            int kind = species.ordinal();
            require(RoamEvent.species(species.id) == species
                    && RoamEvent.species(species.id.replaceFirst("^the_", "")) == species
                    && RoamEvent.named(species.id) == null, "spawn name " + species);
            double[] obs = new double[17], memory = new double[32], frame = new double[12], rows = new double[308];
            obs[2] = 4;
            require(kind == kinds[i] && Blood.roam_think(kind, 0, 0, 37, 16, 6, obs, memory, frame) == 1
                    && frame[9] == -1, "hidden patrol " + kind);
            require((Blood.roam_think(kind, 0, 1, 37, 17, 6, obs, memory, frame) & 2) != 0
                    && (Blood.roam_think(kind, 0, 2, 37, 17, 6, obs, memory, frame) & 2) == 0
                    && frame[9] == 1, "single proximity trigger " + kind);
            Arrays.fill(rows, Double.NaN);
            require(Blood.roam_pose(kind, 0, 24, .86, 1, .53, .31, .24, 0, rows) == pieces[i]
                    && Arrays.stream(rows, 0, pieces[i] * 11).allMatch(Double::isFinite), "walking rig " + kind);
            combat(species, pieces[i], rows);
        }
    }

    private static void combat(Scare species, int pieces, double[] rows) {
        double[] obs = {0, 0, 1.5, 0, 0, 0, 1, 3, 1.5, 36, 240, 1};
        double[] memory = new double[16], frame = new double[18];
        int kind = species.ordinal(), action = 0;
        final int hit = 4, echo = 64, cast = 128;
        for (int age = 0; age < 48; age++) {
            action = Blood.combat_think(kind, age, 0, 7, obs, memory, frame);
            require(action > 0, "combat decision " + species);
            if ((action & (hit | echo | cast)) != 0) break;
        }
        require((action & (hit | echo | cast)) != 0 && frame[2] == 1 && frame[3] == 2, "first skill " + species);
        if (species == Scare.THE_MARIONETTE) require((action & cast) != 0 && (action & hit) == 0
                && frame[7] == 2 && frame[8] == 0 && frame[12] == 0, "delayed string");
        if (species == Scare.BIRCH_WALKER) require(frame[14] == 2 && frame[15] == 140, "two birch clones");
        if (species == Scare.SNOW_WIDOW) require(frame[9] == 6 && frame[10] == 136, "freeze after blink");
        if (species == Scare.ANTLERED_GUEST) require(frame[8] == 5 && frame[12] > 1 && frame[13] > 0, "ram knockback");
        Arrays.fill(rows, Double.NaN);
        require(Blood.combat_pose(kind, (int) frame[2], (int) frame[3], frame[5], .46, .81, frame[0], frame[6], rows) == pieces
                && Arrays.stream(rows, 0, pieces * 11).allMatch(Double::isFinite), "attack rig " + species);
        obs[10] = 2;
        require(Blood.combat_think(kind, 0, 0, 6, obs, memory, frame) > 0
                && Blood.combat_think(kind, 1, 0, 6, obs, memory, frame) == 0, "lost sight " + species);
    }

    private static void scareImpacts() {
        double[] impact = new double[7];
        for (Scare scare : Scare.values()) {
            boolean scripted = scare != Scare.FORGOTTEN_MINER && scare != Scare.GIFT;
            require(Scare.named(scare.id) == scare && Blood.combat_scare(scare.ordinal(), 1, 1, impact) == scripted
                    && Arrays.stream(impact).anyMatch(v -> v != 0) == scripted, "scare impact " + scare);
        }
        require(Blood.combat_scare(Scare.MINECART.ordinal(), 62, 104, impact)
                && impact[1] == 6 && impact[2] == 78, "minecart rider freeze");
        int guest = Scare.ANTLERED_GUEST.ordinal();
        require(Blood.combat_fright(guest, 0, 90, false, 3, impact) && impact[0] == 2 && impact[4] > 0
                && !Blood.combat_fright(guest, 0, 90, true, 3, impact) && impact[0] == 0, "returned bow");
    }

    private static void projectiles() {
        double[] path = new double[11], hit = new double[6], rows = new double[154];
        double[] hp = {0, 2.5, 2, 4, 0, 2, 0}, effects = {0, 2, 2, 6, 9, 0, 2};
        for (int type = 1; type <= 6; type++) {
            double miss = Double.POSITIVE_INFINITY;
            require(Blood.combat_throw(type, 0, 0, 7, path), "launch " + type);
            for (int tick = 0; tick < 3; tick++)
                require(Blood.combat_flight(type, miss, miss, path, hit) == 1 && hit[0] == 0, "flight " + type);
            require(Blood.combat_flight(type, .8, .4, path, hit) == 2 && hit[0] == hp[type]
                    && hit[1] == effects[type], "projectile contact " + type);
            int n = Blood.combat_cord(type, 4, path[9], 0, 0, path[6], rows);
            require(n == (type == 3 ? 6 : 14) && Arrays.stream(rows, 0, 11*n).allMatch(Double::isFinite),
                    "cord displays " + type);
            require(Blood.combat_flight(type, miss, 0, path, hit) != 2 && Arrays.stream(hit).allMatch(x -> x == 0),
                    "one contact " + type);
            require(Blood.combat_throw(type, 0, 0, 7, path)
                    && Blood.combat_flight(type, .2, .4, path, hit) == 3 && Arrays.stream(hit).allMatch(x -> x == 0),
                    "projectile behind cover " + type);
        }
    }

    private static void recoverAfterTrap() {
        // Initializing a clock at the smallest possible tick underflows after
        // writing several fields. None of those partial writes may escape.
        long[] times = {1, 2, 3, 4, 5};
        long[] saved = times.clone();
        try {
            Blood.hour_record(0, Long.MIN_VALUE, 100, 0, times);
            throw new AssertionError("expected a checked tick overflow");
        } catch (TrapException expected) {
            require(Arrays.equals(times, saved), "trapped call left player state intact");
        }
        // A leaf call such as hour_abi can still succeed on a retired module.
        double[] sites = new double[48];
        require(Blood.figure_sites(Scare.BELL_KEEPER.ordinal(), true, 0, .7, 15, 0, 1, sites) == 21
                && sites[0] > 0, "encounter after a trap");
        require(Blood.hour_record(0, 1000, 100, 0, times) == 0 && times[0] == 1100, "clock after a trap");
    }

    private static void figures() {
        double[] sites = new double[48], state = new double[32], cue = new double[12], rows = new double[308];
        int[] cells = new int[192];
        for (Scare scare : java.util.EnumSet.range(Scare.BELL_KEEPER, Scare.THE_NEGATIVE)) {
            int kind = scare.ordinal();
            require(Blood.figure_sites(kind, true, 0, .7, 15, 0, 1, sites) == 21, "force " + scare);
            require(Blood.figure_lane(kind, 0, 9, sites[5], state, cells) > 0, "route " + scare);
            int tick = 0, count = 0;
            boolean sound = false, moved = false;
            for (; tick <= (int) sites[0]; tick++) {
                double jump = tick >= 20 && tick < 30 ? Math.sin((tick - 20) * Math.PI / 10) : 0;
                int n = Blood.figure_tick(kind, tick, 0, jump, 9, .35, -.15, 1, tick >= 32 && tick < 43,
                        state, cue, rows);
                if (n == 0) break;
                if (tick == 0) count = n;
                require(n >= 26 && n <= 28 && n == count && Arrays.stream(cue).allMatch(Double::isFinite),
                        "frame " + scare);
                sound |= cue[2] > 0;
                moved |= cue[1] > .8;
                int anchored = scare == Scare.THE_MARIONETTE ? 4 : scare == Scare.THE_MOULT ? 8 : 0;
                require(Integer.bitCount((int) cue[11]) == anchored, "stationary props " + scare);
                if (scare == Scare.THE_NEGATIVE && tick == 3) require(cue[10] == 1, "odd-tick echo");
                if (tick % 12 != 0) continue;
                require(Arrays.stream(rows, 0, n * 11).allMatch(Double::isFinite), "pose " + scare);
                for (int k = 0; k < n * 11; k += 11) {
                    require(rows[k] >= 0 && rows[k] < 64 && rows[k + 1] > 0 && rows[k + 2] > 0 && rows[k + 3] > 0,
                            "part " + scare);
                }
            }
            require(tick > 80 && tick <= (int) sites[0] && sound && moved, "replay " + scare);
            require(Blood.figure_tick(kind, 0, 0, 0, 9, 0, 0, 1, false, state, cue, rows) == count
                    && Blood.figure_tick(kind, 1, 5, 0, 9, 0, 0, 1, false, state, cue, rows) == 0,
                    "teleport cleanup " + scare);
        }
    }

    private static void walkers() {
        double[] sites = new double[56], memory = new double[12], frame = new double[39], pose = new double[176];
        int[] cells = new int[128];
        for (Scare scare : new Scare[]{Scare.THE_PROCESSION, Scare.BORROWED_STRIDE, Scare.THE_BREAKAWAY,
                Scare.THE_FOLD, Scare.THE_SPLIT}) {
            int kind = scare.ordinal();
            require(Blood.walker_sites(kind, true, 0, 0, 7, sites) == 24, "force " + scare);
            require(Blood.walker_lane(kind, 0, -9, sites[6], memory, cells) > 0, "route " + scare);
            int tick = 0, actors = 0;
            boolean moved = false;
            for (; tick <= (int) sites[0]; tick++) {
                double x = scare == Scare.BORROWED_STRIDE ? Math.min(tick, 10) * .14 : 0;
                int mask = Blood.walker_tick(kind, tick, x, 0, -9, .99, memory, frame);
                if (mask == 0) break;
                require(mask > 0 && mask < 8, "visible figures");
                actors |= mask;
                for (int i = 0; i < 3; i++) {
                    if ((mask & (1 << i)) == 0) continue;
                    int k = i * 13;
                    moved |= Math.abs(frame[k+7]) + Math.abs(frame[k+8]) > .1;
                    if (tick % 12 != 0) continue;
                    int pieces = Blood.walker_pose(frame[k], frame[k+1], frame[k+2], frame[k+3], frame[k+4],
                            frame[k+5], frame[k+6], frame[k+7], frame[k+8], pose);
                    require(pieces == 16 && Arrays.stream(pose).allMatch(Double::isFinite), "joint poses");
                    require(pose[6*11] == 3 && pose[10*11] == 3, "lit eyes");
                }
            }
            boolean solo = scare == Scare.BORROWED_STRIDE || scare == Scare.THE_FOLD;
            require(tick > 40 && tick <= (int) sites[0] && actors == (solo ? 1 : 7) && moved, "replay " + scare);
        }
    }
}
