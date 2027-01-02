package net.safirey.hollowhours;

import java.util.List;
import java.util.Locale;

/** Event ordinals and species order are shared with the roaming Blood routines. */
enum RoamEvent {
    NORMAL(null),
    THE_FOURTH_WALKER(Scare.BIRCH_WALKER),
    PLAYING_DEAD(Scare.THE_MARIONETTE),
    THE_GATHERING(Scare.BELL_KEEPER),
    THE_HUNT(Scare.ANTLERED_GUEST),
    THE_ABANDONED_LANTERN(Scare.LANTERN_BEARER),
    THE_IMITATION(Scare.THE_NEGATIVE);

    static final List<Scare> SPECIES=List.of(Scare.BIRCH_WALKER,Scare.BELL_KEEPER,
            Scare.LANTERN_BEARER,Scare.THE_MARIONETTE,Scare.SNOW_WIDOW,Scare.THE_MOULT,
            Scare.ANTLERED_GUEST,Scare.THE_NEGATIVE);

    final Scare kind;
    final String id=name().toLowerCase(Locale.ROOT);

    RoamEvent(Scare kind) { this.kind=kind; }

    static boolean supports(Scare kind) { return kind!=null && SPECIES.contains(kind); }

    static String title(Scare kind) {
        return switch(kind) {
            case BIRCH_WALKER -> "Birch Walker";
            case BELL_KEEPER -> "Bell Keeper";
            case LANTERN_BEARER -> "Lantern Bearer";
            case THE_MARIONETTE -> "The Marionette";
            case SNOW_WIDOW -> "Snow Widow";
            case THE_MOULT -> "The Moult";
            case ANTLERED_GUEST -> "Antlered Guest";
            case THE_NEGATIVE -> "The Negative";
            default -> throw new IllegalArgumentException(kind.id);
        };
    }

    // Accept the canonical ID, hyphenated spelling, or the name without "the_".
    private static boolean matches(String id,String input) {
        return id.equalsIgnoreCase(input) || (id.startsWith("the_") && id.substring(4).equalsIgnoreCase(input));
    }

    static Scare species(String name) {
        String input=name.replace('-','_');
        for(Scare kind:SPECIES) if(matches(kind.id,input)) return kind;
        return null;
    }

    static RoamEvent named(String name) {
        String input=name.replace('-','_');
        for(RoamEvent event:values()) if(matches(event.id,input)) return event;
        return null;
    }
}
