package net.safirey.hollowhours;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.StringJoiner;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

/** The /scare dispatcher checks scares.force before calling either entry point. */
final class StoryCommands {
    private static final List<String> ACTIONS=List.of("list","status","force","start","next","reset");
    private StoryCommands() {}

    private static boolean visible(CommandSender sender,Player player) {
        return player!=null && player.isOnline() && (!(sender instanceof Player p) || p.canSee(player));
    }

    private static boolean takesStage(String action) {
        return action.equals("force") || action.equals("start");
    }

    private static boolean help(CommandSender sender) {
        sender.sendMessage("/scare story list  |  /scare story status <player>");
        sender.sendMessage("/scare story force <player> <story> [stage]  (preview without saving progress)");
        sender.sendMessage("/scare story start <player> <story> [stage]  (play and save progress)");
        sender.sendMessage("/scare story next <player> <story>  |  /scare story reset <player> <story>");
        return true;
    }

    static boolean run(CommandSender sender,String[] args,Stories stories) {
        if(args.length<2) return help(sender);
        String action=args[1].toLowerCase(Locale.ROOT);
        if(!ACTIONS.contains(action)) return help(sender);
        if(action.equals("list")) {
            if(args.length!=2) return help(sender);
            StringJoiner names=new StringJoiner(", ");
            for(Story story:Story.values()) names.add(story.id+" (1-"+story.count+")");
            sender.sendMessage("Stories and stage numbers");
            sender.sendMessage(names.toString());
            return true;
        }

        int required=action.equals("status")?3:4;
        if(args.length!=required && !(takesStage(action) && args.length==5)) return help(sender);
        Player p=Bukkit.getPlayerExact(args[2]);
        if(!visible(sender,p)) {
            sender.sendMessage("Choose an online player by exact name.");
            return true;
        }
        if(action.equals("status")) {
            List<String> lines=stories.status(p);
            if(lines.isEmpty()) sender.sendMessage("No saved stories for "+p.getName()+".");
            else lines.forEach(sender::sendMessage);
            return true;
        }
        Story story=Story.named(args[3]);
        if(story==null) {
            sender.sendMessage("Unknown story. Use /scare story list for story IDs and stage numbers.");
            return true;
        }
        if(action.equals("reset")) {
            sender.sendMessage(stories.reset(p,story));
            return true;
        }
        if(p.isDead()) {
            sender.sendMessage("Wait for "+p.getName()+" to respawn before playing a scene.");
            return true;
        }
        if(action.equals("next")) {
            sender.sendMessage(stories.next(p,story));
            return true;
        }

        int stage=1;
        if(args.length==5) {
            // Compare against the actual choices to reject signs, leading zeros and overflow.
            stage=0;
            for(int i=1;i<=story.count;i++) if(args[4].equals(Integer.toString(i))) stage=i;
            if(stage==0) {
                sender.sendMessage("Choose a stage from 1 to "+story.count+" for "+story.id+".");
                return true;
            }
        }
        sender.sendMessage(action.equals("force")?stories.preview(p,story,stage):stories.start(p,story,stage));
        return true;
    }

    static List<String> complete(CommandSender sender,String[] args,Stories stories) {
        if(args.length<2 || args.length>5) return List.of();
        String action=args[1].toLowerCase(Locale.ROOT);
        List<String> choices=new ArrayList<>();
        if(args.length==2) choices.addAll(ACTIONS);
        else if(ACTIONS.contains(action) && !action.equals("list")) {
            if(args.length==3) {
                for(Player p:Bukkit.getOnlinePlayers()) {
                    if(visible(sender,p) && (!p.isDead() || action.equals("reset") || action.equals("status")))
                        choices.add(p.getName());
                }
            } else if(!action.equals("status") && visible(sender,Bukkit.getPlayerExact(args[2]))) {
                if(args.length==4) {
                    for(Story story:Story.values()) choices.add(story.id);
                } else if(takesStage(action)) {
                    Story story=Story.named(args[3]);
                    if(story!=null) for(int i=1;i<=story.count;i++) choices.add(Integer.toString(i));
                }
            }
        }
        String prefix=args[args.length-1].toLowerCase(Locale.ROOT);
        choices.removeIf(item->!item.toLowerCase(Locale.ROOT).startsWith(prefix));
        return choices;
    }
}
