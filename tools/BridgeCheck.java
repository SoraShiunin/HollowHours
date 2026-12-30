package net.safirey.hollowhours;

import java.util.Arrays;

/** Exercise the shaded jar with no server, Bukkit classes or native runtime on the class path. */
public final class BridgeCheck {
    private static void require(boolean good, String step) {
        if (!good) throw new AssertionError(step);
    }

    public static void main(String[] args) {
        require(Blood.hour_abi() == 20201, "Blood ABI");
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
                "2.2 catalog");
        long all = (1L << scares) - 1;
        long[] cooldowns = new long[scares];
        int[] queue = new int[scares];
        Arrays.fill(cooldowns, 1234567890123L);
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
        System.out.println("HollowHours bridge OK: packaged Wasm, 44 scares, 11 stories, 65 stages, save data and poses");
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
