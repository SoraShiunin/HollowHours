package net.safirey.hollowhours;

import java.io.File;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Objects;
import java.util.logging.Logger;
import org.bukkit.configuration.file.YamlConfiguration;

/** Server-free settings check against the Spigot API and the packaged YAML. */
public final class ConfigCheck {
    private static final Logger log=Logger.getAnonymousLogger();
    private static final YamlConfiguration defaults=new YamlConfiguration();
    private static Settings settings(String text) throws Exception {
        YamlConfiguration yaml=new YamlConfiguration();
        yaml.loadFromString(text);
        return new Settings(defaults,yaml,log);
    }
    private static void require(boolean value,String message) {
        if(!value) throw new AssertionError(message);
    }

    public static void main(String[] args) throws Exception {
        log.setUseParentHandlers(false);
        try(var stream=Objects.requireNonNull(ConfigCheck.class.getResourceAsStream("/config.yml"));
            var reader=new InputStreamReader(stream,StandardCharsets.UTF_8)) { defaults.load(reader); }
        Settings old=settings("timing:\n  chance-percent: 13\n");
        require(old.number("timing.chance-percent")==13 && old.number("roaming.lifetime-seconds")==1200,"old config");
        for(Scare kind:RoamEvent.SPECIES) {
            require(old.combat(kind) && old.abilities(kind)==3,"combat "+kind);
            require(old.number("roaming.creatures."+kind.id+".health")==20,"HP "+kind);
        }
        for(String disabled:new String[]{"player-effects:\n  enabled: false","player-effects: false",
                "player-effects:\n  enabled: 'true'"}) {
            Settings safe=settings(disabled);
            for(Scare kind:RoamEvent.SPECIES) require(!safe.combat(kind) && safe.abilities(kind)==0,"disabled "+kind);
            for(String key:new String[]{"damage","status","movement","scripted"}) require(!safe.effects(key),key);
        }
        Settings passive=settings("combat:\n  enabled: false");
        require(!passive.combat(Scare.BIRCH_WALKER) && passive.effects("scripted"),"fights only");
        Settings changed=settings("""
            player-effects:
              damage: false
              movement-scale: 0
            roaming:
              creatures:
                snow_widow:
                  health: 12
                  ability-one: false
                birch_walker:
                  combat: false
            """);
        require(!PlayerImpact.damageEnabled(changed) && !PlayerImpact.movementEnabled(changed)
                && changed.effects("status") && changed.abilities(Scare.SNOW_WIDOW)==2
                && changed.number("roaming.creatures.snow_widow.health")==12
                && !changed.combat(Scare.BIRCH_WALKER) && changed.combat(Scare.ANTLERED_GUEST),"individual controls");
        for(String path:args) {
            YamlConfiguration yaml=new YamlConfiguration();
            yaml.load(new File(path));
            Settings s=new Settings(defaults,yaml,log);
            System.out.printf("Loaded existing config, effects=%s combat=%s roaming lifetime=%.0f seconds%n",
                    s.flag("player-effects.enabled"),s.flag("combat.enabled"),s.number("roaming.lifetime-seconds"));
        }
        System.out.println("HollowHours settings OK, defaults, old config, malformed switches and opt-outs");
    }
}
