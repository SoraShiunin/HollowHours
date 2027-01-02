package net.safirey.hollowhours;

import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;

/** Context for a single scene. Locations in other worlds are never dereferenced. */
final class Chapter {
    final Encounter e;
    final Story story;
    final int stage;
    final boolean forced;
    final String response;
    final Location context, origin;
    Location memory;
    private final Location start;
    private Location focus;
    private static final String[] REACTIONS={"ignore","investigate","flee"};
    private int reaction;
    Runnable delivered=()->{};

    Chapter(Encounter e, Story story, int stage, boolean forced, Location context, StoryProgress state) {
        this.e=e;
        this.story=story;
        this.stage=stage;
        this.forced=forced;
        e.forced=forced;
        this.context=context;
        this.origin=state.origin(e.world);
        this.response=state.response;
        this.start=e.player.getLocation();
        e.chapter=this;
    }
    void remember(Location at) { memory=at.clone(); }
    int responseCode() {
        return switch(response) { case "investigate" -> 1; case "flee" -> 2; default -> 0; };
    }
    String reaction() { return REACTIONS[reaction]; }
    boolean base() { return e.plugin.scene(e,forced,context); }
    boolean sign(String... lines) { return Hauntings.sign(e,context,lines); }

    boolean play() {
        return switch(story) {
            case GIFT -> Gift.scene(e,stage-1,context,()->delivered.run());
            case REPLACEMENT, SCARECROW, PASSENGER -> DomesticStories.start(this);
            case LAST_GUARDIAN, END_KNOWS_YOUR_NAME -> GuardianStories.start(this);
            case ABANDONED_CHILD, SILENT_FOREST -> ForestStories.start(this);
            case FORGOTTEN_MINER, DESCENT, PRICE_OF_GREED -> UndergroundStories.start(this);
        };
    }

    // Record a response to the original sighting, not a pursuing actor's new position.
    void observe() {
        Player p=e.player;
        Location here=p.getLocation();
        if(focus==null) {
            for(Entity actor:e.entities) consider(actor.getLocation());
            for(Entity prop:e.props) consider(prop.getLocation());
            if(focus==null && context!=null) focus=context.clone();
            if(focus==null) focus=start.clone().add(Scene.flat(start).multiply(5));
        }
        boolean inspecting=p.isSneaking() && Scene.looking(p,focus.clone().add(0,.6,0),.7);
        reaction=Blood.story_reaction(reaction,here.distanceSquared(start),here.distance(focus),
                start.distance(focus),inspecting);
    }
    private void consider(Location at) {
        if(focus==null || at.distanceSquared(start)<focus.distanceSquared(start)) focus=at;
    }
}
