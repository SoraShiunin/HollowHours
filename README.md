# HollowHours 1.0.0

You stop mining. The pickaxe on the other side of the wall keeps going.

HollowHours adds **16 configurable scares** to Minecraft Java servers running **Spigot 26.3**. A scarecrow moves when you look away. Something boards your boat at night. Your torches go out one by one. Everything uses vanilla mobs, blocks, sounds and particles, so players can join without a client mod or resource pack.

[Build the plugin](#build-from-source) · [Install](#installation) · [Browse the scares](#scare-reference) · [Default settings](src/main/resources/config.yml) · [MIT license](LICENSE)

**Before you play** — The Forgotten Miner can kill any nearby player. The Last Torch temporarily removes real blocks, which can affect light, nearby block updates and mob spawns. Use a disposable world or a backup for the first run. If you have region protection plugins, check their behavior before enabling The Last Torch in protected builds. HollowHours does not integrate with claim systems.

## Installation

1. Stop the Spigot 26.3 server. Use Java 25.
2. [Build the plugin](#build-from-source) and copy `target/HollowHours-1.0.0.jar` into the server’s `plugins` directory. Only the JAR is needed.
3. Start the server once to create `plugins/HollowHours/config.yml`. All 16 scares are enabled by default.
4. To change the defaults, stop the server, edit that file and start the server again. You can also edit a copy of the [default config](src/main/resources/config.yml) and place it in `plugins/HollowHours/` before the first launch.
5. Check the console for any configuration warnings. Invalid numeric settings fall back to defaults. A malformed YAML file prevents startup so you can correct it without losing settings.

## Admin commands

The console and operators have access by default. Grant `scares.force` only to trusted staff. Players can use Tab to complete names. From the server console omit the leading slash.

```text
/scare force Alex extra_footsteps
/scare force Alex skull_fox
/scare force Alex random
```

A named command works **even if that scare is disabled**. Random selection includes enabled scares only. Commands bypass probability, cooldowns and ordinary trigger conditions, and leave all timers unchanged. They still need a living online player and suitable surroundings. For example, a boat must have a free seat. If the scene cannot start, the sender receives an explanation.

## Natural timing

A player has a 25% chance per opportunity. Ongoing situations are checked every 30 seconds. Closing a wooden door, waking after a night skip and a nearby storm flash are checked as those events happen. If multiple scares fit one check, only one starts.

A successful natural scare gives its target a random **9–20 minute** wait and a **60-minute** wait for that same scare. Other players can witness it without starting their own timers. Cooldowns continue in real time across disconnects and restarts. The plugin maintains `cooldowns.properties` in its data folder. Forced events can occur during either cooldown.

Only **The Message** is private. All other effects can be seen or heard nearby, depending on distance and client settings. Only **The Forgotten Miner** deals direct damage. Ordinary risks such as falling or encountering other mobs remain.

## Scare reference

Use the identifier in the last position of the force command. Each entry under `scares` in the configuration has its own `enabled` switch and settings.

| Identifier | Encounter and setup |
|---|---|
| `wither_skeleton` | Below Y=0 at light 3 or less, a motionless figure appears 5–8 blocks away for two seconds. Look toward open ground with three blocks of headroom. |
| `creepy_sounds` | Stay within three blocks of one spot for at least 120 seconds. A randomly selected sound plays behind you. Looking around is fine. |
| `skull_fox` | A skull-carrying fox watches from 18–24 blocks away. Approach within eight blocks to make it bolt. Give it open ground for an escape route. |
| `other_miner` | Mine stone. A second pickaxe sounds behind the wall and keeps going briefly after you stop. |
| `something_wants_out` | Look at nearby stone. Cracks spread and vanish without breaking the block. |
| `last_torch` | Regular and soul torches within 12 blocks hiss and disappear from farthest to nearest. They return together three seconds after the last goes out. Redstone torches stay in place. |
| `forgotten_miner` | A helmeted skeleton with an iron pickaxe pursues nearby players in a tunnel. Its first successful hit dealt or received ends the encounter in smoke. Its damage can be lethal. |
| `staring_herd` | Nearby animals pause and look at you for five seconds. |
| `scarecrow` | A pumpkin-headed figure gets closer each time you look away. Give it room to move. |
| `passenger` | Travel alone at night in a regular boat. Turn around after the splash to reveal the passenger. Full boats and chest boats are skipped. |
| `lightning_watcher` | A nearby thunderstorm flash reveals invisible spiders’ eyes. A forced encounter uses a visual lightning effect. |
| `window` | Look at a glass block or pane at night with air directly beyond it. Approach to make the face disappear. |
| `uninvited_guest` | Close a wooden door, then wait for three knocks. A forced scare needs a closed wooden door nearby. |
| `impostor` | Stand near your own tamed wolf with room for its double. Both wolves stare at each other. |
| `message` | Wake after skipping the night. Only the sleeper sees a temporary bedside sign. A forced scare needs a bed with nearby floor space. Use a vertical bar in the message list for line breaks. |
| `extra_footsteps` | Walk normally and listen for someone sprinting up from behind. Stop walking and the last steps catch up. |

## Owner’s first-run checklist

HollowHours 1.0.0 has not been tested in-game. Try these checks in a disposable world before enabling it on a live server.

- Start with `/scare force Alex extra_footsteps` using an online player’s name. Try a second player without permission.
- Use the table above to trigger each encounter in suitable surroundings. Check the fox’s skull, its escape on uneven ground, the spider eyes, the sounds and the torch lighting in the client.
- Stand together for a shared scare. Have one player wake up and check that only they see the sign.
- On a separate test world, try regular, wall, soul and redstone torches. Replace one missing torch with another block. Check that the edit survives restoration and that the untouched torches return in their original orientations.
- In the test world, restart during a long torch blackout. On the next load, check the torch locations. Leave the plugin installed while restoring affected chunks. The plugin saves recovery information alongside the affected chunk data.
- Try the miner far from other players or valuables. A teammate can make it vanish with one successful hit. It can also strike first.
- To isolate natural selection, temporarily enable a single scare, set `chance-percent` to 100 and shorten `interval-seconds`. Check that a forced scare leaves natural cooldowns intact. Restore the normal configuration afterward.

## Build from source

Use JDK 25 and Maven 3.9.9. Run the following in the directory containing `pom.xml`.

```sh
mvn -B -ntp package
```

The output is `target/HollowHours-1.0.0.jar`. The first build resolves the pinned Spigot API snapshot and Maven dependencies from their repositories. The server supplies the API at runtime.

The build targets Spigot 26.3. The [plugin descriptor](src/main/resources/plugin.yml) declares Bukkit API version `1.21.11`. The fox uses the server navigation interface with a terrain-aware movement fallback. Recheck that behavior before changing server builds.

## License

HollowHours is available under the [MIT License](LICENSE).
