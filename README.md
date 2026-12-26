# HollowHours 1.2.1

You stop mining. The pickaxe on the other side of the wall keeps going.

HollowHours adds **29 configurable scares** and **11 persistent stories** to Minecraft Java servers running **Spigot 26.3**. A scarecrow moves when you look away. Something boards your boat at night. Your torches go out one by one. Everything uses vanilla mobs, blocks, sounds and particles, so players can join without a client mod or resource pack.

[Download the JAR](https://github.com/SoraShiunin/HollowHours/releases/download/v1.2.1/HollowHours-1.2.1.jar) · [Build from source](#build-from-source) · [Install](#installation) · [Browse the scares](#scare-reference) · [Story stages and commands](STORIES.md) · [Default settings](src/main/resources/config.yml) · [MIT license](LICENSE)

**Before you play** — The Forgotten Miner can kill any nearby player. The Last Torch temporarily removes real blocks, which can affect light, nearby block updates and mob spawns. Use a disposable world or a backup for the first run. If you have region protection plugins, check their behavior before enabling The Last Torch in protected builds. HollowHours does not integrate with claim systems.

## Installation

1. Stop the Spigot 26.3 server. Use Java 25.
2. [Download HollowHours-1.2.1.jar](https://github.com/SoraShiunin/HollowHours/releases/download/v1.2.1/HollowHours-1.2.1.jar) or [build it from source](#build-from-source). Place the JAR in the server’s `plugins` directory. If upgrading, replace the previous HollowHours JAR and keep the `plugins/HollowHours` data folder.
3. Start the server once to create `plugins/HollowHours/config.yml`. All 29 scares are enabled by default.
4. To change the defaults, stop the server, edit that file and start the server again. You can also edit a copy of the [default config](src/main/resources/config.yml) and place it in `plugins/HollowHours/` before the first launch.
5. Check the console for any configuration warnings. Invalid numeric settings fall back to defaults. A malformed YAML file prevents startup so you can correct it without losing settings.

**Upgrading from 1.2.0** — If your existing configuration includes `story.max-active: 1`, set it to `11` to allow every story to progress independently. Missing settings use the new defaults.

## Admin commands

The console and operators have access by default. Grant `scares.force` only to trusted staff. Players can use Tab to complete names. From the server console omit the leading slash.

```text
/scare force Alex extra_footsteps
/scare force Alex skull_fox
/scare force Alex random
```

A named command works **even if that scare is disabled**. Random selection includes enabled scares only. Commands bypass probability, cooldowns and ordinary trigger conditions, and leave all timers unchanged. They still need a living online player and suitable surroundings. For example, a boat must have a free seat. If the scene cannot start, the sender receives an explanation.

## Story commands

Use `/scare story list` for IDs and `/scare story status Alex` to see the next stage and its requirements. Use `/scare story force Alex end_knows_your_name 6` in an open clearing to preview the finale without changing the saved story. `start` plays and saves from a chosen stage, `next` advances immediately, and `reset` erases the named story for that player.

See the [story guide](STORIES.md) for all 65 stages, the effects of approaching or fleeing and how to configure timing. Forced scenes have their usual gameplay effects. The miner attack can kill, the torch waves temporarily remove real blocks, and the head drop applies Darkness.

## Natural timing

A player has a 25% chance per opportunity. Ongoing situations are checked every 30 seconds. Story checks also run after a pause in mining, boarding a boat and returning to the End. Breaking diamond ore, closing a wooden door, waking after a night skip and a nearby storm flash are checked as those events happen. If multiple scares fit one check, only one starts.

All 11 stories can progress independently for each player. A story waiting for its next chapter, a return to a location or an action leaves the others available. Only one natural scene plays at a time. Story checks use their own timers and run even during the standalone scare cooldown. A chapter also delays the standalone version of its scare to avoid an immediate repeat.

A successful standalone scare gives its target a random **9–20 minute** wait and a **60-minute** wait for that same scare. Other players can witness it without starting their own timers. Cooldowns continue in real time across disconnects and restarts. The plugin maintains `cooldowns.properties` in its data folder. Forced events can occur during either cooldown.

Nearby players can witness the scenes. The Message sign is private, and only the target of The Gift receives Darkness. Only **The Forgotten Miner** deals direct damage. Ordinary risks such as falling or encountering other mobs remain.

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
| `occupied_bed` | At night, look at a free bed within seven blocks. A sleeping mannequin wears your profile. Keep the space above both halves clear. |
| `open_chest` | Look at a regular single chest within seven blocks. Its lid opens, something rummages inside, then it shuts. Requires air above, no viewers and no pending loot table. |
| `bottomless_pit` | Look steeply down a clear 14-block shaft. A screaming phantom shoots past you. Forcing needs six clear blocks. |
| `minecart` | Stand beside at least five straight, level ordinary rails. A cart rolls out of the dark. Leave it alone for two seconds to see the rider. |
| `wrong_ore` | Breaking diamond or deepslate diamond ore triggers a scream and red particles. Drops are unchanged. Forcing previews the effect directly in front of you. |
| `ceiling_crawler` | Find a cave without skylight and a flat ceiling at least three blocks across, roughly 2.4–9 blocks above eye level. An inverted skeleton crosses it and drops. |
| `birch_walker` | Face a birch trunk 6–16 blocks away at night. A tall figure slips behind it. Leave clear ground beside and behind the trunk. |
| `campsite` | Face a 3×2 clearing near trees at night, 7–14 blocks ahead. Come within five blocks to snuff out the display campfire and hear someone flee. |
| `lost_child` | Face a tree 6–16 blocks away at night. A crying baby villager runs behind it and a zombie appears. |
| `iron_witness` | A summoned golem walks up, holds your gaze and dies without loot. Give it a clear level approach 5–8 blocks ahead. Existing golems are untouched. |
| `gift` | A black cat approaches across open ground. Forcing previews the head drop and ten seconds of Darkness without advancing the story. |
| `souls_remember` | Walk on Nether soul sand. Allays rise among soul particles and sink back down. Forcing accepts ordinary floors. |
| `last_enderman` | In the End, ten Endermen hold copies of your head and stare for three seconds before bursting into tiny crying obsidian displays. Allow ten clear, visible spaces 5–11 blocks ahead. Forcing works in other dimensions. |

## The Gift remembers

The black cat brings a bone, then a skeleton skull, then your own head. Only the head drop applies Darkness (200 ticks). The gifts are temporary displays and cannot be collected. Later you hear meowing from under an empty bed within five blocks. After a subsequent night skip, the cat can appear beside your bed bearing your name. Leave a free block beside the pillow.

The earliest chapters fall on Minecraft days 1, 3, 5, 6 and 7. The story then rests for 14 Minecraft days. These minimum waits run from each chapter in the original Overworld. Time skips count. The opportunity roll and scene requirements still apply, so a chapter may arrive later. Due chapters have priority when their conditions fit. Each player’s stage and deadline persist in their Minecraft player data.

Set `story.gift.enabled` to false for standalone head drops while keeping other stories active. Set `scares.gift.enabled` to false to exclude the whole encounter from natural and random selection. The `story` section controls the early, late and rest delays. Upgrading from an earlier version uses the bundled defaults for missing keys without rewriting your config. Copy the new sections from the linked defaults to customize them.

## Owner’s first-run checklist

HollowHours 1.2.1 has not been tested in-game. Try these checks in a disposable world before enabling it on a live server.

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

The output is `target/HollowHours-1.2.1.jar`. The first build resolves the pinned Spigot API snapshot and Maven dependencies from their repositories. The server supplies the API at runtime.

The build targets Spigot 26.3. The [plugin descriptor](src/main/resources/plugin.yml) declares Bukkit API version `1.21.11`. The fox uses the server navigation interface with a terrain-aware movement fallback. Recheck that behavior before changing server builds.

## License

HollowHours is available under the [MIT License](LICENSE).
