![HollowHours — ten figures wait in a moonlit birch forest](media/HollowHours-Banner.png)

# HollowHours 3.0.0

**[Download HollowHours-3.0.0.jar](https://github.com/SoraShiunin/HollowHours/releases/download/v3.0.0/HollowHours-3.0.0.jar)** · [Release notes](https://github.com/SoraShiunin/HollowHours/releases/tag/v3.0.0) · [SpigotMC](https://www.spigotmc.org/resources/hollowhours.141993/)

You stop mining. The pickaxe on the other side of the wall keeps going.

HollowHours adds **8 roaming creatures** and **6 special encounters** alongside **44 scripted scares** and **11 persistent stories** on Minecraft Java servers running **Spigot 26.4.1 and Java 25**. A scarecrow moves when you look away. Something boards your boat at night. A lantern wanders between the trees. Everything uses vanilla mobs, blocks, sounds and particles, so players can join without a client mod or resource pack.

## Gameplay trailer

https://github.com/user-attachments/assets/7a65107f-c41b-4822-9d7b-51027f1de0d9

[Build the JAR](#build-from-source) · [Blood source and bridge](BLOOD.md) · [Install](#installation) · [Roaming creatures and spawn commands](ROAMING.md) · [Browse the scares](#scare-reference) · [Story stages and commands](STORIES.md) · [Default settings](src/main/resources/config.yml) · [MIT license](LICENSE)

**Before you play** — All 44 scripted scares can affect players by default. Even command previews can kill players in Survival or Adventure. Try them in a disposable world, away from valuables and other players. See [how to turn off player effects](#player-effects-and-combat) before upgrading.

The Forgotten Miner can strike any nearby player. The Last Torch temporarily removes real torches, which can affect light, nearby block updates and mob spawns. HollowHours has no claim integration. Check your region protection plugins before enabling The Last Torch in protected builds.

## Roaming creatures in 3.0

Three Birch Walkers cross a clearing. You follow them until they stop. One more pair of footsteps stops right behind you.

You can keep your distance and watch a creature wander off without starting a cooldown. Move closer and it may turn, flee or charge. Try sneaking past with empty hands, then sprint toward the same kind of creature with a torch. Strike first and you can skip straight to a fight.

All eight creatures can stay and fight after the scare. A Birch Walker can make two decoys, drop to all fours and rush straight at you. Sidestep as it charges, then strike while it recovers. When the Lantern Bearer casts a rope or the Snow Widow flings an ice shard, dodge sideways or duck behind a wall. These projectiles use vanilla block displays and must hit you to take effect.

Each creature starts with **20 HP (10 hearts)**. You can kill it, get more than **36 blocks** away or break its line of sight for about **12 seconds**. The [combat guide](ROAMING.md#fighting-and-escaping) covers all 16 abilities and how to recognize them by sound and movement.

To try it yourself, face a clearing and run `/scare spawn birch_walker` as an operator. Walk toward the figure. For the group encounter, try `/scare spawn the_fourth_walker`. Use `/scare despawn` to clear your preview. The [roaming guide](ROAMING.md) lists all 14 previews, their triggers and the population settings.

## Movement and reliability

Creatures keep their stride across chunk boundaries and carry their facing from a scare into combat. The Snow Widow and The Negative can still disappear and reappear during an attack.

HollowHours 3.0.0 uses Blood 0.0.30. If a WebAssembly calculation fails, the plugin discards the failed instance and starts a fresh one for the next call. The failed call cannot overwrite player data with partial results.

## Ten humanoid encounters in 2.2

You crouch. Three ticks later, the figure with an empty frame for a face crouches too. You stand still. It walks toward you and points past your shoulder.

![The Bell Keeper, Lantern Bearer, Marionette, Seamstress, Snow Widow, Moult, Diver, Chimney Man, Antlered Guest and Negative in motion](media/HollowHours-Scares.gif)

*The preview uses the plugin’s animations with illustrated backgrounds and lighting. The banner is an AI-generated illustration.*

The Negative is one of ten standalone scares introduced in 2.2. They appear in the Overworld at night or where the light level at your feet is 5 or less. The Snow Widow can also appear in daylight in the cold or on snow, and the Diver can surface during a storm. Each figure uses temporary block displays and leaves the terrain intact. In 3.0, seven of these ten figures can stay to fight after their scene.

Scares now look past grass, flowers, ferns, carpets and partial snow layers when checking for space. The figures stand on the visible surface of snow and carpet. Solid walls, fluids and hazards such as powder snow still block their paths.

Try `/scare force Alex the_negative` facing a level clearing with four blocks of headroom. See [all ten commands and play tips](STORIES.md#ten-humanoid-encounters).

## The Birch Walkers in 2.1

Three figures stand with their backs to you. The ones on the outside turn toward the one in the middle. It looks over its shoulder, then runs straight at you.

The figures from Silent Forest return in five standalone encounters. They can appear in the Overworld at night on level ground near trees. Each uses 16 temporary block displays. Their eyes follow you independently of their shoulders, and their elbows and knees bend as they walk. In 3.0, the Walkers can fight after these scenes and after their appearances in the six-stage Silent Forest story.

For a preview, face across a clearing with about 12 blocks ahead, five clear blocks to either side and three blocks of headroom. Try `/scare force Alex the_breakaway` with the name of an online player. Forced previews also work in daylight away from trees. See [all five commands](STORIES.md#moving-birch-walkers).

## What changed in 2.0

A carved pumpkin watches from beneath a crooked brim. When you look back, its scarf has shifted and the wooden post is closer. Where there isn't enough room to stretch out, the scarecrow folds its arms. The Birch Walker and ceiling crawler have separate moving limbs, and the ten Endermen scatter into sixty spinning crying obsidian fragments.

The Passenger leaves pairs of brittle-ice prints that crack and fade. In Ice Caves, the ceiling crawler has blue-ice legs and releases a burst of freezing particles. The displays use vanilla block textures and disappear with the encounter. They don't place blocks in the world.

Blood drives scene choices, story progress, motion and timing. The JAR carries the compiled WebAssembly and its Java runtime. Players need only a vanilla client. Server operators need neither Blood nor a native library.

## Installation

1. Stop the server. Use [Spigot 26.4.1](https://www.spigotmc.org/threads/spigot-bungeecord-26-4-26-4-1.727464/) and Java 25. The plugin uses Deep Freeze blocks and particles and will not load on 26.3.
2. [Download HollowHours-3.0.0.jar](https://github.com/SoraShiunin/HollowHours/releases/download/v3.0.0/HollowHours-3.0.0.jar) or [build it from source](#build-from-source). Place the JAR in the server’s `plugins` directory. If upgrading, replace the previous HollowHours JAR and keep the `plugins/HollowHours` data folder.
3. Review [player effects and combat](#player-effects-and-combat) before starting. Roaming, combat, player effects and all 44 scripted scares are enabled by default. To customize them before the first launch, edit a copy of the [default config](src/main/resources/config.yml) and place it in `plugins/HollowHours/`.
4. Start the server once to generate `plugins/HollowHours/config.yml` if missing. For later changes, stop the server, edit that file and start the server again.
5. Check the console for configuration warnings. Invalid numbers fall back to defaults. Invalid switches turn off. A malformed YAML file prevents startup so you can correct it without losing settings.

**Upgrading to 3.0** — Your settings, cooldowns and saved stories carry over. HollowHours reads missing keys from the bundled defaults and leaves your existing file intact. This means older servers gain combat and player effects by default. Copy the missing settings under `player-effects`, `combat` and `roaming` from the [default config](src/main/resources/config.yml) to customize them.

If your file predates 2.2, the ten scripted humanoid encounters default to enabled with volume `1.0`. Copy their entries under `scares` to adjust them.

**Upgrading from 1.2.x** — The story IDs, per-player data keys, configuration paths and cooldown file are unchanged. If your existing configuration includes `story.max-active: 1`, set it to `11` to allow every story to progress independently. Missing settings use the new defaults.

## Player effects and combat

For a first look without combat or direct player effects, merge these keys into `plugins/HollowHours/config.yml` while the server is stopped. Keep any other entries under `scares`.

```yaml
player-effects:
  enabled: false
scares:
  last_torch:
    enabled: false
```

`player-effects.enabled: false` stops fights and all direct player effects, including the Forgotten Miner’s hit and The Gift’s Darkness. The Last Torch changes blocks independently. Its switch excludes it from automatic play and random selection. Avoid forcing that scare or stage 4 of `forgotten_miner` or `descent`, since named commands can still trigger the torch blackout.

For finer control, leave `player-effects.enabled` on and choose individual settings.

| Set to `false` | What changes |
|---|---|
| `combat.enabled` | Stop fights with all eight creatures. Scripted effects, including the miner’s attack, remain active. |
| `player-effects.scripted` | Skip direct player effects during [scripted scenes](#scare-reference), including the miner’s hit and The Gift’s Darkness. Creature fights and torch changes remain possible. |
| `player-effects.damage` | Block direct hits and Poison. Frost stays below the freeze damage threshold. A shove can still send someone over a ledge. |
| `player-effects.movement` | Disable pushes, pulls, launches and Levitation. |
| `player-effects.status` | Disable status effects such as Darkness, Weakness and Slowness. |
| `roaming.enabled` | Stop natural patrols. Scripted scenes, stories and spawn commands can still lead to fights. |

Under `player-effects`, use `damage-scale`, `movement-scale` and `duration-scale` to adjust strength or duration. Each defaults to `1.0` and accepts values from 0 to 4. See [combat and creature settings](ROAMING.md#server-settings) to tune health, melee hits, abilities and escape distances.

## Admin commands

The console and operators have access by default. Grant `scares.force` only to trusted staff. Players can use Tab to complete names. From the server console omit the leading slash.

Use `/scare spawn Alex lantern_bearer` to let Alex approach a roaming creature and `/scare despawn Alex` to clear the preview. Use [the roaming guide](ROAMING.md) for more examples. To play a scripted scene immediately, use `force`.

```text
/scare force Alex extra_footsteps
/scare force Alex skull_fox
/scare force Alex random
```

A named command works **even if that scare is disabled**. Random selection includes enabled scares only. Preview commands bypass probability, cooldowns and ordinary trigger conditions, and leave all timers unchanged. They still respect player effect and combat settings and need a living online player and suitable surroundings. For example, a boat must have a free seat. If the scene cannot start, the sender receives an explanation.

## Story commands

Use `/scare story list` for IDs and `/scare story status Alex` to see the next stage and its requirements. Use `/scare story force Alex end_knows_your_name 6` in an open clearing to preview the finale without changing the saved story. `start` plays and saves from a chosen stage, `next` advances immediately, and `reset` erases the named story for that player.

See the [story guide](STORIES.md) for all 65 stages, the effects of approaching or fleeing and how to configure timing. Forced scenes have their usual gameplay effects. The miner attack can kill, the torch waves temporarily remove real blocks, and the head drop applies Darkness.

## Natural timing

Scripted scares and stories have a 25% chance per opportunity. Ongoing situations are checked every 30 seconds. Story checks also run after a pause in mining, boarding a boat and returning to the End. Breaking diamond ore, closing a wooden door, waking after a night skip and a nearby storm flash are checked as those events happen. If multiple scares fit one check, only one starts. Roaming uses [separate spawn settings](ROAMING.md#server-settings).

All 11 stories can progress independently for each player. A story waiting for its next chapter, a return to a location or an action leaves the others available. Only one natural scene plays at a time. Story checks use their own timers and run even during the standalone scare cooldown. A chapter also delays the standalone version of its scare to avoid an immediate repeat.

A successful standalone scare gives its target a random **9–20 minute** wait and a **60-minute** wait for that same scare. Other players can witness it without starting their own timers. A natural patrol starts these timers when you trigger its scare or provoke a fight by attacking first. Cooldowns continue in real time across disconnects and restarts. The plugin maintains `cooldowns.properties` in its data folder. Forced previews can occur during either cooldown and leave those timers unchanged.

Nearby players can witness the scenes. The Message sign is private, and only the target of The Gift receives Darkness. Several scenes deal direct damage. A shove, a sudden blackout or a pursuing creature can also make cliffs and nearby mobs more dangerous.

## Scare reference

Use the identifier in the last position of the force command. Each entry under `scares` in the configuration has its own `enabled` switch and settings. The last column shows each scene’s default effect before defenses or scaling. Two HP equal one heart. Freezing adds frost below the threshold for vanilla freeze damage. Effects depend on reaching the relevant moment in the scene.

After a natural or forced scene, the [eight roaming species](ROAMING.md#eight-creatures) can stay to fight. This also applies to the five other Birch Walker scenes and Walkers in Silent Forest. The table covers the initial scare. See [the combat guide](ROAMING.md#fighting-and-escaping) for the attacks that follow.

| Identifier | Encounter and setup | Default effect |
|---|---|---|
| `wither_skeleton` | Below Y=0 at light 3 or less, a motionless figure appears 5–8 blocks away for two seconds. Look toward open ground with three blocks of headroom. | Weakness |
| `creepy_sounds` | Stay within three blocks of one spot for at least 120 seconds. A randomly selected sound plays behind you. Looking around is fine. | Darkness |
| `skull_fox` | A skull-carrying fox watches from 18–24 blocks away. Approach within eight blocks to make it bolt. Give it open ground for an escape route. | Hunger |
| `other_miner` | Mine stone. A second pickaxe sounds behind the wall and keeps going briefly after you stop. | Mining Fatigue |
| `something_wants_out` | Look at nearby stone. Cracks spread and a jointed claw reaches out, then retracts without breaking the block. | 1 HP and a shove |
| `last_torch` | Regular and soul torches within 12 blocks hiss and disappear from farthest to nearest. They return together three seconds after the last goes out. Redstone torches stay in place. | Darkness and a torch blackout |
| `forgotten_miner` | A helmeted skeleton with an iron pickaxe pursues nearby players in a tunnel. Its first successful hit dealt or received ends the encounter in smoke. | A potentially lethal pickaxe hit |
| `staring_herd` | Nearby animals pause and look at you for five seconds. | Slowness II |
| `scarecrow` | A pumpkin-headed figure gets closer each time you look away. Give it room to move. | Blindness |
| `passenger` | Travel alone at night in a regular boat. Turn around after the splash to reveal the passenger. Full boats and chest boats are skipped. | Freezing |
| `lightning_watcher` | A nearby thunderstorm flash reveals invisible spiders’ eyes. A forced encounter uses a visual lightning effect. | Blindness |
| `window` | Look at a glass block or pane at night with space directly beyond it. Approach to make the face disappear. | Freezing |
| `uninvited_guest` | Close a wooden door, then wait for three knocks. A forced scare needs a closed wooden door nearby. | An upward shove |
| `impostor` | Stand near your own tamed wolf with room for its double. Both wolves stare at each other. | Weakness |
| `message` | Wake after skipping the night. Only the sleeper sees a temporary bedside sign. A forced scare needs a bed with nearby floor space. Use a vertical bar in the message list for line breaks. | Mining Fatigue |
| `extra_footsteps` | Walk normally and listen for someone sprinting up from behind. Stop walking and the last steps catch up. | Slowness |
| `occupied_bed` | At night, look at a free bed within seven blocks. A sleeping mannequin wears your profile. Keep the space above both halves clear. | Weakness |
| `open_chest` | Look at a regular single chest within seven blocks. Its lid opens, something rummages inside, then it shuts. Requires space above, no viewers and no pending loot table. | Hunger II |
| `bottomless_pit` | Look steeply down a clear 14-block shaft. A screaming phantom shoots past you. Forcing needs six clear blocks. | Slowness II |
| `minecart` | Stand beside at least five straight, level ordinary rails. A cart rolls out of the dark. Leave it alone for two seconds to see the rider. | Freezing |
| `wrong_ore` | Breaking diamond or deepslate diamond ore triggers a scream and red particles. Drops are unchanged. Forcing previews the effect directly in front of you. | 1 HP and Mining Fatigue |
| `ceiling_crawler` | Find a cave without skylight and a flat ceiling at least three blocks across, roughly 2.4–9 blocks above eye level. An inverted skeleton crawls on six jointed legs, folds them and drops. | 2 HP and Slowness |
| `birch_walker` | Face a birch trunk 6–16 blocks away at night. A tall figure slips behind it. Leave clear ground beside and behind the trunk. | Darkness |
| `campsite` | Face a 3×2 clearing near trees at night, 7–14 blocks ahead. Come within five blocks to snuff out the display campfire and hear someone flee. | Freezing |
| `lost_child` | Face a tree 6–16 blocks away at night. A crying baby villager runs behind it and a zombie appears. | Weakness |
| `iron_witness` | A summoned golem walks up, holds your gaze and dies without loot. Give it a clear level approach 5–8 blocks ahead. Existing golems are untouched. | Mining Fatigue |
| `gift` | A black cat approaches across open ground. Forcing previews the head drop without advancing the story. | 10 seconds of Darkness on the head drop |
| `souls_remember` | Walk on Nether soul sand. Allays rise among soul particles and sink back down. Forcing accepts ordinary floors. | Slowness II |
| `last_enderman` | In the End, ten Endermen hold copies of your head and stare for three seconds before bursting into tiny crying obsidian displays. Allow ten clear, visible spaces 5–11 blocks ahead. Forcing works in other dimensions. | Darkness |
| `the_procession` | Three Walkers cross the clearing in step. Their heads turn toward you one at a time as they keep walking. | Slowness |
| `borrowed_stride` | Take a couple of steps sideways or backward and stop. A single Walker matches your distance, waits and takes one more step. | Slowness II |
| `the_breakaway` | Three backs face you. Look at the middle figure to shorten the wait before it breaks ranks. | 1 HP and a shove |
| `the_fold` | A Walker bends onto all fours, scuttles toward you and stands up again. Its face stays turned toward you. | 2 HP and an upward shove |
| `the_split` | Two copies peel away from a single Walker. Watch the space between them as they walk back together. | Nausea |
| `bell_keeper` | A robed figure advances with each toll of the bronze bell on its shoulders. Two slits light up inside the bell. The figure bows. | Weakness and a shove |
| `lantern_bearer` | A headless suit of armor lifts a lantern into the empty space above its collar. The flame goes out. Eyes open inside. | Darkness |
| `the_marionette` | The puppet’s strings snap one by one. It hits the ground in a heap, picks itself up and limps toward you. | Brief Levitation if a string catches you |
| `the_seamstress` | Two hands pull thread from her mouth. The other two snap the shears shut, then snap them again much closer. | 2 HP and a pull if the thread catches you |
| `snow_widow` | She draws back her veil, opens her jaw and rushes toward you before shattering into ice. | 1 HP and freezing |
| `the_moult` | A figure splits its skin and steps out of it. The empty shell collapses behind it. | Poison |
| `the_diver` | Two heavy gloves push through dry ground. A copper diving suit hauls itself out and a single eye opens behind the glass. | Slowness II and a pull if the rope catches you |
| `chimney_man` | A soot-black neck extends in sections, bends over you and snaps back down. Fire glows inside the mouth. | Darkness |
| `antlered_guest` | A hoofed visitor bows. Its skull turns up to watch you while its body is still bent low. Then it charges. | 2 HP and an upward shove |
| `the_negative` | An empty frame mirrors your movements a fraction of a second late, then steps closer and points behind you. | Blindness |

## The Gift remembers

The black cat brings a bone, then a skeleton skull, then your own head. Only the head drop applies Darkness (200 ticks). The gifts are temporary displays and cannot be collected. Later you hear meowing from under an empty bed within five blocks. After a subsequent night skip, the cat can appear beside your bed bearing your name. Leave a free block beside the pillow.

The earliest chapters fall on Minecraft days 1, 3, 5, 6 and 7. The story then rests for 14 Minecraft days. These minimum waits run from each chapter in the original Overworld. Time skips count. The opportunity roll and scene requirements still apply, so a chapter may arrive later. Due chapters have priority when their conditions fit. Each player’s stage and deadline persist in their Minecraft player data.

Set `story.gift.enabled` to false for standalone head drops while keeping other stories active. Set `scares.gift.enabled` to false to exclude the whole encounter from natural and random selection. The `story` section controls the early, late and rest delays. Upgrading from an earlier version uses the bundled defaults for missing keys without rewriting your config. Copy the new sections from the linked defaults to customize them.

## Owner’s first-run checklist

Try these checks in a disposable world before enabling a new build on a live server.

- Start with `/scare force Alex extra_footsteps` using an online player’s name. Try a second player without permission.
- Try `/scare spawn Alex lantern_bearer` on open ground. Have Alex watch from a distance, then approach. Confirm that another player sees the same figure. Use `/scare despawn Alex` to end the preview early.
- To try combat, enable player effects and combat in a disposable world. Keep valuables out of your inventory. Try `/scare spawn birch_walker`, sidestep its rush and strike a decoy. On a second run, get out of sight behind a solid wall for about 12 seconds.
- Use the table above to trigger each encounter in suitable surroundings. Check the fox’s skull, its escape on uneven ground, the spider eyes, the sounds and the torch lighting in the client.
- Stand together for a shared scare. Have one player wake up and check that only they see the sign.
- On a separate test world, try regular, wall, soul and redstone torches. Replace one missing torch with another block. Check that the edit survives restoration and that the untouched torches return in their original orientations.
- In the test world, restart during a long torch blackout. On the next load, check the torch locations. Leave the plugin installed while restoring affected chunks. The plugin saves recovery information alongside the affected chunk data.
- Try the miner far from other players or valuables. A teammate can make it vanish with one successful hit. It can also strike first.
- To isolate one scripted scare, temporarily disable roaming, combat and stories, enable a single scare, set `timing.chance-percent` to 100 and shorten `timing.interval-seconds`. Check that a forced scare leaves natural cooldowns intact. Restore the normal configuration afterward.

## Build from source

Use JDK 25, Maven 3.9.9 and [Blood 0.0.30](https://github.com/anomalyco/blood/releases/tag/v0.0.30) with its WebAssembly linker. With `java`, `mvn`, `blood` and the linker on your path, run this from the repository root.

```sh
mvn -B -ntp package
```

Install **`target/HollowHours-3.0.0.jar`**. Maven also leaves an intermediate `original-...` file without the embedded runtime. Only the complete JAR belongs in `plugins/`.

Maven compiles the Blood package and generates typed Java bindings before compiling the Spigot adapter. The build pins the [Spigot API snapshot](https://hub.spigotmc.org/nexus/content/repositories/snapshots/org/spigotmc/spigot-api/26.4.1-R0.1-SNAPSHOT/maven-metadata.xml) for 26.4.1. The minimum [plugin descriptor](src/main/resources/plugin.yml) API is 26.4. See [BLOOD.md](BLOOD.md) for the architecture and server-free checks.

## License

HollowHours is available under the [MIT License](LICENSE).
