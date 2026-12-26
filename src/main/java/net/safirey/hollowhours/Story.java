package net.safirey.hollowhours;

import java.util.Locale;

enum Story {
    FORGOTTEN_MINER(Scare.OTHER_MINER, Scare.SOMETHING_WANTS_OUT, Scare.OTHER_MINER, Scare.LAST_TORCH, Scare.FORGOTTEN_MINER, Scare.OTHER_MINER),
    REPLACEMENT(Scare.IMPOSTOR, Scare.OCCUPIED_BED, Scare.MESSAGE, Scare.WINDOW, Scare.OCCUPIED_BED, Scare.MESSAGE),
    ABANDONED_CHILD(Scare.LOST_CHILD, Scare.CAMPSITE, Scare.CAMPSITE, Scare.MESSAGE, Scare.LOST_CHILD, Scare.LOST_CHILD),
    SCARECROW(Scare.SCARECROW, Scare.SCARECROW, Scare.EXTRA_FOOTSTEPS, Scare.WINDOW, Scare.UNINVITED_GUEST, Scare.SCARECROW),
    LAST_GUARDIAN(Scare.STARING_HERD, Scare.IRON_WITNESS, Scare.IRON_WITNESS, Scare.MESSAGE, Scare.IRON_WITNESS, Scare.IRON_WITNESS),
    END_KNOWS_YOUR_NAME(Scare.LAST_ENDERMAN, Scare.LAST_ENDERMAN, Scare.LAST_ENDERMAN, Scare.MESSAGE, Scare.LAST_ENDERMAN, Scare.LAST_ENDERMAN),
    PASSENGER(Scare.PASSENGER, Scare.EXTRA_FOOTSTEPS, Scare.OPEN_CHEST, Scare.OPEN_CHEST, Scare.OCCUPIED_BED, Scare.PASSENGER),
    DESCENT(Scare.BOTTOMLESS_PIT, Scare.MINECART, Scare.CEILING_CRAWLER, Scare.LAST_TORCH, Scare.MINECART, Scare.BOTTOMLESS_PIT),
    PRICE_OF_GREED(Scare.WRONG_ORE, Scare.OTHER_MINER, Scare.WRONG_ORE, Scare.SOULS_REMEMBER, Scare.MESSAGE, Scare.OTHER_MINER),
    SILENT_FOREST(Scare.SKULL_FOX, Scare.STARING_HERD, Scare.BIRCH_WALKER, Scare.CAMPSITE, Scare.BIRCH_WALKER, Scare.BIRCH_WALKER),
    GIFT(Scare.GIFT, Scare.GIFT, Scare.GIFT, Scare.GIFT, Scare.GIFT);

    final String id=name().toLowerCase(Locale.ROOT);
    final int count;
    private final Scare[] scenes;

    Story(Scare... scenes) {
        this.scenes=scenes;
        count=scenes.length;
    }
    static Story named(String id) {
        for(Story s:values()) if(s.id.equalsIgnoreCase(id)) return s;
        return null;
    }
    String key(String option) { return "story."+id+"."+option; }
    String key(int stage,String option) { return key("stages."+stage+"."+option); }
    Scare kind(int stage) { return scenes[stage-1]; }

    String hint(int stage) {
        return (switch(this) {
            case FORGOTTEN_MINER -> java.util.List.of(
                    "Mine stone nearby",
                    "Face stone just after you stop mining",
                    "Go underground",
                    "Stand near regular or soul torches with space ahead",
                    "Find a tunnel with open ground ahead. This miner can kill",
                    "Return within 12 blocks of the first mining site");
            case REPLACEMENT -> java.util.List.of(
                    "Stand near your own tamed wolf",
                    "Look at an empty bed at night",
                    "Wake beside a bed with room for a sign",
                    "Look at glass with air behind it at night",
                    "Leave two visible walking spaces beside the remembered bed",
                    "Wake beside a bed with room for a sign");
            case ABANDONED_CHILD -> java.util.List.of(
                    "Face a tree 6-16 blocks away at night",
                    "Face a flat 3 by 2 clearing near trees at night",
                    "Face the remembered camp within 24 blocks at night",
                    "Wake beside a bed with room for a sign",
                    "Stand near a sheltered bed",
                    "Wake with visible ground beside the pillow");
            case SCARECROW -> java.util.List.of(
                    "Face open ground 14-22 blocks away",
                    "Find open ground in a different biome",
                    "Walk on foot",
                    "Look at glass at night",
                    "Close a wooden door",
                    "Wake with space beside the pillow");
            case LAST_GUARDIAN -> java.util.List.of(
                    "Stand near calm animals",
                    "Find two villagers and a clear level approach",
                    "Find two villagers 96+ blocks from the first village",
                    "Wake beside a bed with room for a sign",
                    "Leave a clear ring around you for four golems",
                    "Leave a clear ring around you for four golems");
            case END_KNOWS_YOUR_NAME -> java.util.List.of(
                    "Face open ground in the End",
                    "Re-enter the End and face open ground",
                    "Face open ground in the Overworld",
                    "Wake beside a bed with room for a sign",
                    "Find open space for a ring of ten in the Overworld",
                    "Find open space for a ring of ten in the Overworld");
            case PASSENGER -> java.util.List.of(
                    "Sit alone in a regular boat at night",
                    "Walk on dry land",
                    "Stand under a solid roof",
                    "Face a single chest with air above",
                    "Stand near an empty bed at night",
                    "Board a regular boat alone");
            case DESCENT -> java.util.List.of(
                    "Look down an open shaft",
                    "Stand beside five flat straight rails",
                    "Find a flat cave ceiling",
                    "Find torches under a low cave ceiling",
                    "Stand beside five flat straight rails",
                    "Look down an open shaft");
            case PRICE_OF_GREED -> java.util.List.of(
                    "Break diamond ore",
                    "Go underground",
                    "Face exposed diamond ore or mine another block",
                    "Leave clear ground on several sides",
                    "Wake beside a bed with room for a sign",
                    "Leave space for at least three miners around you");
            case SILENT_FOREST -> java.util.List.of(
                    "Find open ground near trees",
                    "Stand near calm animals",
                    "Face a birch trunk at night",
                    "Face a flat clearing near trees at night",
                    "Face three wide gaps among trees at night",
                    "Face three wide gaps among trees at night");
            case GIFT -> java.util.List.of(
                    "Face level ground in the Overworld",
                    "Face level ground in the Overworld",
                    "Face level ground in the Overworld",
                    "Approach an empty bed",
                    "Wake with space beside the pillow");
        }).get(stage-1);
    }

    enum Trigger { PERIODIC, WAKE, DOOR, ORE, BOARD, RETURN, STONE }
    boolean accepts(int stage,Trigger event) {
        if(kind(stage)==Scare.MESSAGE || (this==SCARECROW && stage==6)
                || (this==ABANDONED_CHILD && stage==6) || (this==GIFT && stage==5))
            return event==Trigger.WAKE;
        if(kind(stage)==Scare.UNINVITED_GUEST) return event==Trigger.DOOR;
        if(this==PASSENGER && (stage==1 || stage==6) && event==Trigger.BOARD) return true;
        if(this==END_KNOWS_YOUR_NAME && stage==2 && event==Trigger.RETURN) return true;
        if(this==FORGOTTEN_MINER && stage<=2 && event==Trigger.STONE) return true;
        if(this==PRICE_OF_GREED) {
            if(event==Trigger.ORE) return true;
            if(stage==1) return false;
        }
        return event==Trigger.PERIODIC;
    }
}
