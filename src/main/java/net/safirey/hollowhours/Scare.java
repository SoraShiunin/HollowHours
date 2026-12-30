package net.safirey.hollowhours;

import java.util.Locale;

enum Scare {
    WITHER_SKELETON, CREEPY_SOUNDS, SKULL_FOX, OTHER_MINER, SOMETHING_WANTS_OUT,
    LAST_TORCH, FORGOTTEN_MINER, STARING_HERD, SCARECROW, PASSENGER,
    LIGHTNING_WATCHER, WINDOW, UNINVITED_GUEST, IMPOSTOR, MESSAGE, EXTRA_FOOTSTEPS,
    OCCUPIED_BED, OPEN_CHEST, BOTTOMLESS_PIT, MINECART, WRONG_ORE, CEILING_CRAWLER,
    BIRCH_WALKER, CAMPSITE, LOST_CHILD, IRON_WITNESS, GIFT, SOULS_REMEMBER, LAST_ENDERMAN,
    THE_PROCESSION, BORROWED_STRIDE, THE_BREAKAWAY, THE_FOLD, THE_SPLIT,
    BELL_KEEPER, LANTERN_BEARER, THE_MARIONETTE, THE_SEAMSTRESS, SNOW_WIDOW,
    THE_MOULT, THE_DIVER, CHIMNEY_MAN, ANTLERED_GUEST, THE_NEGATIVE;

    final String id = name().toLowerCase(Locale.ROOT);
    final long bit = 1L << ordinal();
    String path(String field) { return "scares." + id + "." + field; }

    static Scare named(String id) {
        for (Scare s : values()) if (s.id.equalsIgnoreCase(id)) return s;
        return null;
    }
}
