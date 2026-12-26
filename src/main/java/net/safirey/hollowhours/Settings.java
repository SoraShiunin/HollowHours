package net.safirey.hollowhours;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

final class Settings {
    private final Map<String,Object> fields = new HashMap<>();
    private final JavaPlugin plugin;

    Settings(JavaPlugin plugin) throws Exception {
        this.plugin = plugin;
        plugin.saveDefaultConfig();
        YamlConfiguration defaults = new YamlConfiguration();
        try (Reader r = new InputStreamReader(Objects.requireNonNull(plugin.getResource("config.yml")), StandardCharsets.UTF_8)) {
            defaults.load(r);
        }
        YamlConfiguration user = new YamlConfiguration();
        user.load(new File(plugin.getDataFolder(),"config.yml"));
        if (user.contains("scares") && !user.isConfigurationSection("scares"))
            throw new IllegalArgumentException("The scares key must contain the individual scare settings.");
        for (String path : defaults.getKeys(true)) {
            if (defaults.isConfigurationSection(path)) continue;
            Object d = defaults.get(path);
            Object v = user.get(path, d);
            if (!valid(path,d,v)) {
                warn(path);
                v = d;
            }
            fields.put(path,v);
        }
        for (String path : user.getKeys(true)) {
            if (!defaults.contains(path)) plugin.getLogger().warning("Unknown setting " + path);
        }
        if (number("timing.minimum-minutes") > number("timing.maximum-minutes")) {
            resetPair(defaults,"timing.minimum-minutes","timing.maximum-minutes");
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
            String root = "scares." + s.id;
            if (user.contains(root) && !user.isConfigurationSection(root)) {
                plugin.getLogger().warning(root + " needs a settings section. Disabled.");
                fields.put(s.path("enabled"),false);
            } else if (user.contains(s.path("enabled")) && !user.isBoolean(s.path("enabled"))) {
                fields.put(s.path("enabled"),false);
            }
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
        plugin.getLogger().warning("Invalid setting " + path + ". Using safe defaults.");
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
            case "chance-percent","start-chance-percent" -> x>=0 && x<=100;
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
    int ticks(Scare s,String key) { return (int)Math.round(20*get(s,key)); }
    boolean flag(String key) { return Boolean.TRUE.equals(fields.get(key)); }
    boolean enabled(Scare s) { return Boolean.TRUE.equals(fields.get(s.path("enabled"))); }
    String sample(Scare s,String key) {
        List<?> choices = (List<?>) fields.get(s.path(key));
        return choices.get(java.util.concurrent.ThreadLocalRandom.current().nextInt(choices.size())).toString();
    }
}
