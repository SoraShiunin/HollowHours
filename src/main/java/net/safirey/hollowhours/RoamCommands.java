package net.safirey.hollowhours;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

/** Test creatures enter the world first. Their target must still approach them. */
final class RoamCommands {
    private RoamCommands() {}

    private static boolean visible(CommandSender sender,Player player) {
        return player!=null && player.isOnline() && (!(sender instanceof Player p) || p.canSee(player));
    }

    private static boolean help(CommandSender sender) {
        String who=sender instanceof Player?"[player]":"<player>";
        sender.sendMessage("/scare spawn "+who+" <creature> [variant]");
        sender.sendMessage("/scare spawn "+who+" <special>  |  /scare despawn "+who);
        sender.sendMessage("Use Tab for creature names and special encounters. Despawn only removes test spawns.");
        return true;
    }

    private static String hint(Scare kind,RoamEvent event) {
        return switch(event) {
            case THE_FOURTH_WALKER -> "Follow the three Walkers, then stop and listen.";
            case PLAYING_DEAD -> "Approach the fallen puppet.";
            case THE_GATHERING -> "Approach the circle.";
            case THE_HUNT -> "Follow the Guest into the clearing. Stop four blocks short of it.";
            case THE_ABANDONED_LANTERN -> "Look at the Bearer and move closer until it sets the lantern down. Then approach the light.";
            case THE_IMITATION -> "Walk and crouch in sight for at least 8 seconds, then move closer.";
            case NORMAL -> switch(kind) {
                case ANTLERED_GUEST -> "Approach and crouch as it bows, or keep moving.";
                case THE_NEGATIVE -> "Walk or crouch in sight, then get closer.";
                case BELL_KEEPER -> "Approach and listen for the third toll.";
                case LANTERN_BEARER -> "Approach and watch the lantern as the flame dies.";
                case SNOW_WIDOW -> "Walk closer and keep your eyes on her veil.";
                default -> "Walk closer while it can see you.";
            };
        };
    }

    static boolean run(CommandSender sender,String[] args,Roaming roaming,Settings settings) {
        if(!sender.hasPermission("scares.force")) {
            sender.sendMessage("Missing scares.force.");
            return true;
        }
        if(args.length==0) return help(sender);
        boolean remove=args[0].equalsIgnoreCase("despawn");
        if(!remove && !args[0].equalsIgnoreCase("spawn")) return help(sender);
        if(remove?args.length>2:args.length<2 || args.length>4) return help(sender);

        // A player can omit their own name. With three arguments, resolve
        // spawn <creature> <variant> separately from spawn <player> <id>.
        boolean self=args.length==(remove?1:2);
        if(self && !(sender instanceof Player)) return help(sender);
        Player player=self?(Player)sender:Bukkit.getPlayerExact(args[1]);
        if(!remove && args.length==3 && sender instanceof Player p && RoamEvent.species(args[1])!=null) {
            RoamEvent variant=RoamEvent.named(args[2]);
            if(visible(sender,player) && variant!=null && variant!=RoamEvent.NORMAL) {
                sender.sendMessage("That name also matches a player. Use /scare spawn <player> <creature> <variant>.");
                return true;
            }
            if(!visible(sender,player) || variant==RoamEvent.NORMAL) {
                self=true;
                player=p;
            }
        }
        if(!visible(sender,player)) {
            sender.sendMessage("Choose an online player by exact name.");
            return true;
        }
        if(remove) {
            int count=roaming.despawn(player);
            sender.sendMessage(count==0?"No roaming tests for "+player.getName()+"."
                    :"Removed "+count+" roaming test"+(count==1?"":"s")+" for "+player.getName()+".");
            return true;
        }
        if(player.isDead()) {
            sender.sendMessage("Wait for "+player.getName()+" to respawn before starting a roaming test.");
            return true;
        }

        int index=self?1:2;
        Scare kind=RoamEvent.species(args[index]);
        RoamEvent event=RoamEvent.NORMAL;
        if(kind==null) {
            event=RoamEvent.named(args[index]);
            if(event==null || event==RoamEvent.NORMAL) {
                sender.sendMessage("Unknown roaming creature or special encounter. Use Tab for names.");
                return true;
            }
            if(index+1!=args.length) return help(sender);
            kind=event.kind;
        } else if(index+1<args.length) {
            event=RoamEvent.named(args[index+1]);
            if(event==null || (event!=RoamEvent.NORMAL && event.kind!=kind)) {
                sender.sendMessage("Choose a variant for "+kind.id+" with Tab, or omit it for the regular creature.");
                return true;
            }
        }
        String error=roaming.spawn(player,kind,event);
        if(error!=null) {
            sender.sendMessage(error);
            return true;
        }
        String stop=" Stop it with /scare despawn "+player.getName()+".";
        if(settings.effects("damage") && settings.number("player-effects.damage-scale")>0) {
            sender.sendMessage("Warning! This test can hurt players."+stop);
        } else if((settings.effects("movement") && settings.number("player-effects.movement-scale")>0)
                || (settings.effects("status") && settings.number("player-effects.duration-scale")>0)) {
            sender.sendMessage("Warning! This test can move players or apply status effects."+stop);
        }
        sender.sendMessage("Spawned "+(event==RoamEvent.NORMAL?kind.id:event.id)
                +" for "+player.getName()+". "+hint(kind,event));
        return true;
    }

    private static void ids(List<String> choices) {
        for(Scare kind:RoamEvent.SPECIES) choices.add(kind.id);
        for(RoamEvent event:RoamEvent.values()) if(event!=RoamEvent.NORMAL) choices.add(event.id);
    }

    private static void variants(List<String> choices,Scare kind) {
        if(kind==null) return;
        for(RoamEvent event:RoamEvent.values()) if(event==RoamEvent.NORMAL || event.kind==kind) choices.add(event.id);
    }

    static List<String> complete(CommandSender sender,String[] args) {
        if(!sender.hasPermission("scares.force") || args.length<2 || args.length>4) return List.of();
        boolean remove=args[0].equalsIgnoreCase("despawn");
        List<String> choices=new ArrayList<>();
        if(args.length==2) {
            for(Player p:Bukkit.getOnlinePlayers()) {
                if(visible(sender,p) && (remove || !p.isDead())) choices.add(p.getName());
            }
            if(!remove && sender instanceof Player) ids(choices);
        } else if(!remove) {
            Player player=Bukkit.getPlayerExact(args[1]);
            if(visible(sender,player) && !player.isDead()) {
                if(args.length==3) ids(choices);
                else variants(choices,RoamEvent.species(args[2]));
            } else if(args.length==3 && sender instanceof Player) {
                variants(choices,RoamEvent.species(args[1]));
            }
        }
        String prefix=args[args.length-1].toLowerCase(Locale.ROOT);
        choices.removeIf(s->!s.toLowerCase(Locale.ROOT).startsWith(prefix));
        return choices;
    }
}
