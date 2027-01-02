package net.safirey.hollowhours;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.logging.Logger;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

final class Settings {
    private final Map<String,Object> fields = new HashMap<>();
    private final Logger log;

    Settings(JavaPlugin plugin) throws Exception {
        this(defaults(plugin),readUser(plugin),plugin.getLogger());
        if(flag("player-effects.enabled"))
            log.info("Scares can affect players, including forced previews. Set player-effects.enabled to false to disable combat and direct effects.");
    }

    private static YamlConfiguration defaults(JavaPlugin plugin) throws Exception {
        plugin.saveDefaultConfig();
        YamlConfiguration defaults = new YamlConfiguration();
        try (Reader r = new InputStreamReader(Objects.requireNonNull(plugin.getResource("config.yml")), StandardCharsets.UTF_8)) {
            defaults.load(r);
        }
        return defaults;
    }

    private static YamlConfiguration readUser(JavaPlugin plugin) throws Exception {
        YamlConfiguration user = new YamlConfiguration();
        user.load(new File(plugin.getDataFolder(),"config.yml"));
        return user;
    }

    Settings(YamlConfiguration defaults,YamlConfiguration user,Logger log) {
        this.log=log;
        if (user.contains("scares") && !user.isConfigurationSection("scares"))
            throw new IllegalArgumentException("The scares key must contain the individual scare settings.");
        // Missing keys in an older config inherit the packaged defaults.
        // A malformed switch or parent section must never enable an attack.
        Set<String> invalidSections = new HashSet<>();
        for (String path : defaults.getKeys(true)) {
            if (defaults.isConfigurationSection(path)) {
                if (user.contains(path) && !user.isConfigurationSection(path)) {
                    log.warning(path+" needs a settings section. Its switches are disabled.");
                    invalidSections.add(path+".");
                }
                continue;
            }
            Object d = defaults.get(path);
            Object v = user.get(path, d);
            if (!valid(path,d,v)) {
                if (d instanceof Boolean) {
                    log.warning("Invalid switch "+path+". Disabled.");
                    v = false;
                } else {
                    warn(path);
                    v = d;
                }
            }
            fields.put(path,v);
        }
        for (String prefix : invalidSections)
            fields.replaceAll((key,value)->value instanceof Boolean && key.startsWith(prefix) ? false : value);
        for (String path : user.getKeys(true)) {
            if (!defaults.contains(path)) log.warning("Unknown setting " + path);
        }
        if (number("timing.minimum-minutes") > number("timing.maximum-minutes")) {
            resetPair(defaults,"timing.minimum-minutes","timing.maximum-minutes");
        }
        if (number("roaming.minimum-distance") > number("roaming.maximum-distance")) {
            resetPair(defaults,"roaming.minimum-distance","roaming.maximum-distance");
        }
        for (Story story : Story.values()) {
            String root="story."+story.id;
            for(String section:List.of("story",root,root+".stages")) {
                if(user.contains(section) && !user.isConfigurationSection(section))
                    throw new IllegalArgumentException(section+" must be a section.");
            }
            for(int stage=1;stage<=story.count;stage++) {
                String section=root+".stages."+stage;
                if(user.contains(section) && !user.isConfigurationSection(section))
                    throw new IllegalArgumentException(section+" must be a section.");
                String min=story.key(stage,"minimum-minutes"),max=story.key(stage,"maximum-minutes");
                if(number(min)>number(max)) resetPair(defaults,min,max);
            }
        }
        for (Scare s : Scare.values()) {
            String min = s.path("minimum-distance"), max = s.path("maximum-distance");
            if (fields.containsKey(min) && number(min)>number(max)) resetPair(defaults,min,max);
        }
    }

    private void resetPair(YamlConfiguration defaults,String a,String b) {
        warn(a+" / "+b);
        fields.put(a,defaults.get(a));
        fields.put(b,defaults.get(b));
    }
    private void warn(String path) {
        log.warning("Invalid setting " + path + ". Using safe defaults.");
    }
    private boolean valid(String path,Object d,Object v) {
        if (d instanceof Boolean) return v instanceof Boolean;
        if (d instanceof List<?>) return v instanceof List<?> list && !list.isEmpty()
                && list.stream().allMatch(item -> item instanceof String str && !str.isBlank()
                && (!path.endsWith(".sounds") || str.matches("([a-z0-9._-]+:)?[a-z0-9._/-]+")));
        if (!(v instanceof Number n) || !Double.isFinite(n.doubleValue())) return false;
        double x = n.doubleValue();
        String key = path.substring(path.lastIndexOf('.')+1);
        return switch (key) {
            case "below-y" -> x>=-2048 && x<=2048 && x==Math.rint(x);
            case "maximum-light" -> x>=0 && x<=15 && x==Math.rint(x);
            case "max-active" -> x>=1 && x<=Story.values().length && x==Math.rint(x);
            case "jitter-percent" -> x>=0 && x<=10;
            case "diamonds" -> x>=0 && x<=1000000 && x==Math.rint(x);
            case "cooldown-minutes" -> x>=0 && x<=525600;
            case "chance-percent","start-chance-percent","special-chance-percent" -> x>=0 && x<=100;
            case "minimum-distance","maximum-distance" -> x>=(path.startsWith("roaming.")?12:1) && x<=48;
            case "max-per-world" -> x>=1 && x<=64 && x==Math.rint(x);
            case "max-nearby" -> x>=1 && x<=32 && x==Math.rint(x);
            case "nearby-radius" -> x>=12 && x<=128;
            case "lifetime-seconds" -> x>=15 && x<=3600;
            case "trigger-distance" -> x>=3 && x<=10;
            case "health" -> x>=1 && x<=200;
            case "damage-scale","movement-scale","duration-scale" -> x>=0 && x<=4;
            case "melee-damage" -> x>=0 && x<=40;
            case "disengage-distance" -> x>=12 && x<=64;
            case "lose-sight-seconds" -> x>=2 && x<=60;
            case "ability-cooldown-scale" -> x>=0.25 && x<=5;
            case "minimum-minutes","maximum-minutes","repeat-minutes" -> x>=0 && x<=525600;
            case "volume" -> x>0 && x<=4;
            case "speed" -> x>=0.2 && x<=4;
            case "count" -> x>=1 && x<=16 && x==Math.rint(x);
            case "lightning-radius" -> x>=1 && x<=256;
            case "radius" -> x>=1 && x<=(path.contains("last_torch")?20:32);
            case "interval-seconds","stationary-seconds" -> x>=1 && x<=86400;
            case "duration","echo-seconds","dark-seconds","wave-seconds","watch-seconds",
                 "run-seconds","delay-seconds" -> x>=0.1 && x<=300;
            default -> x>=1 && x<=48;
        };
    }
    double number(String path) { return ((Number)fields.get(path)).doubleValue(); }
    double get(Scare s,String key) {
        if(key.equals("volume") && !fields.containsKey(s.path(key))) return 1;
        return number(s.path(key));
    }
    int ticks(Scare s,String key) { return Blood.hour_ticks(get(s,key)); }
    boolean flag(String key) { return Boolean.TRUE.equals(fields.get(key)); }
    boolean effects(String key) {
        return flag("player-effects.enabled") && flag("player-effects."+key);
    }
    boolean combat(Scare kind) {
        return flag("player-effects.enabled") && flag("combat.enabled") && RoamEvent.supports(kind)
                && flag("roaming.creatures."+kind.id+".combat");
    }
    int abilities(Scare kind) {
        if (!combat(kind)) return 0;
        String path="roaming.creatures."+kind.id+".";
        return (flag(path+"ability-one") ? 1 : 0) | (flag(path+"ability-two") ? 2 : 0);
    }
    boolean enabled(Scare s) { return Boolean.TRUE.equals(fields.get(s.path("enabled"))); }
    String sample(Scare s,String key) {
        List<?> choices = (List<?>) fields.get(s.path(key));
        return choices.get(java.util.concurrent.ThreadLocalRandom.current().nextInt(choices.size())).toString();
    }
}
