# HollowHours 3.0.0 • Story commands

For free-roaming encounters, see the [eight creature and six special spawn commands](ROAMING.md). Story stages still use the commands below.

Use an online player's exact name in place of Alex. Operators have `scares.force` by default. Tab completes actions, players, story IDs and stage numbers. Omit the slash at the console.

**Previews can kill players in Survival or Adventure.** Use a disposable world away from valuables and other players. All [44 scripted scares](README.md#scare-reference) now have player effects by default. The Birch Walkers in Silent Forest can stay to fight after the scene. The Forgotten Miner can strike nearby players in stage 5, and the head drop in stage 3 of `gift` gives the target ten seconds of Darkness.

For a first look without combat or direct player effects, set `player-effects.enabled` to `false` while the server is stopped. **Stage 4 of both `forgotten_miner` and `descent` still temporarily removes real torches.** Set `scares.last_torch.enabled` to `false` to skip the blackout in automatic play. Avoid forcing those stages. See [player effects and combat](README.md#player-effects-and-combat).

## Preview a finale

On a wide, flat clearing with three blocks of headroom, run

```text
/scare story force Alex end_knows_your_name 6
```

Ten Endermen hold Alex's head. When they burst into crying obsidian fragments, a double stays behind. The preview works outside the End. It leaves the player's saved stage, response, counters and cooldowns alone. Other players can witness most scenes. Bedside signs are private.

## Play a saved sequence

Stand by an empty bed with room above both halves, a solid floor nearby and space for a sign. Run these commands one at a time, letting each scene finish.

```text
/scare story status Alex
/scare story start Alex replacement 2
/scare story status Alex
/scare story next Alex replacement
```

The first scene places a double in the bed. The next one displays “You came home early.” Check progress again to see what the fourth scene needs. To start a second story, stand on open ground and run `/scare story start Alex gift`. Stay near the cat until it drops the bone. Use `/scare story status Alex` to see both stories, then choose which to advance with `next`. Starting one story keeps the others intact.

| Command | Effect |
|---|---|
| `/scare story list` | Show every ID and stage range. |
| `/scare story status Alex` | Show active scenes, saved stages, setup hints, reactions, origin coordinates in the current world, timers and ore count when applicable. |
| `/scare story force Alex <story> [stage]` | Preview a single stage. The default is 1. |
| `/scare story start Alex <story> [stage]` | Play and save from a chosen stage, default 1. Replaces that story’s previous run on success. Starting at the finale completes it. |
| `/scare story next Alex <story>` | Play the saved next stage immediately and advance. |
| `/scare story reset Alex <story>` | Stop that storyline and erase its history, progress and story cooldown for Alex. Ordinary scare timers remain. |

The playback commands bypass chance, waiting periods and action milestones. Named stages can play even when disabled. Physical requirements such as beds, rails, nearby animals and space to spawn still apply. Commands can play different stories together. A scene using the same scare or the same story must finish before you replay it. A failed setup leaves progress unchanged. The cat's first three chapters save when it drops the item.

## Stage reference

These 11 stories contain 65 stages. Each row runs from left to right. The number in the column heading is the stage to pass to `force` or `start`.

| Story ID | 1 | 2 | 3 | 4 | 5 | 6 |
|---|---|---|---|---|---|---|
| `forgotten_miner` | Echoing pickaxe | Stone cracks | Muffled scream | Torch blackout and miner | Live attack | Return to the discarded tools |
| `replacement` | Wolf double | Sleeping double | “You came home early” | Your face at the window | Double doing chores | “Which one of us is real?” |
| `abandoned_child` | Child runs behind a tree | Small campsite | Child at the same camp | “Can I stay here?” | Crying by the bed | Bedside transformation |
| `scarecrow` | Moving scarecrow | Another biome | Pursuit | Pumpkin at the glass | Door knocks | Bedroom visitor |
| `last_guardian` | Staring herd | Golem collapses | Another settlement | “We tried to protect you” | Four sentries | They turn and die |
| `end_knows_your_name` | One in the End | Two on return | One in the Overworld | “We remember” | Ten in a ring | The surviving double |
| `passenger` | Boat intruder | Wet steps | Dripping ceiling | Rummaging chest | Drowned by the bed | Waiting passenger |
| `descent` | Rising phantom | Empty cart | Ceiling crawler | Blackout with crawlers | Rider wearing your gear | Falling double |
| `price_of_greed` | Ore screams (10) | Second pickaxe (25) | Bleeding ore (50) | Rising souls (75) | “How many more?” (100) | Spectral miners (150) |
| `silent_forest` | Skull fox | Herd turns | Birch Walker | Abandoned camp | Several watchers | Synchronized turn |
| `gift` | Bone | Skeleton skull | Your head and Darkness | Meowing | Named cat | — |

## Seeing the new displays

- Try `/scare story force Alex passenger 2` on a flat, dry floor. The wet steps leave a trail of cracking ice.
- Try `/scare story force Alex silent_forest 6` near three visible tree trunks with space beside them. Watch the figures turn together. Leave yourself an escape route for the Walkers that follow.
- Try `/scare story force Alex descent 3` beneath a flat cave roof. The crawling figure folds its legs before dropping. In an Ice Caves biome its legs and landing effect change.
- Use `/scare force Alex scarecrow` in an open field. Look away and back to see it move.

The previews leave the saved story alone. The ice and moving figures use temporary block displays. The Last Torch still affects real torches.

## Moving Birch Walkers

These are standalone encounters. You can play them in any order, including before or after Silent Forest stage 6. Replace `Alex` with an online player. Look level across a clearing with three blocks of headroom and room for the Walkers to cross or approach. The commands bypass the usual nighttime and nearby tree checks.

| Command | What to do |
| --- | --- |
| `/scare force Alex the_breakaway` | Look at the middle figure. For a slower start, keep your crosshair to one side. |
| `/scare force Alex the_procession` | Stand still and watch the heads as the line crosses your view. |
| `/scare force Alex borrowed_stride` | Walk two or three blocks sideways or backward, stop and wait. |
| `/scare force Alex the_fold` | Keep the figure in sight, even when it disappears below eye level. |
| `/scare force Alex the_split` | Keep your eyes on the centre of the group as the figures separate. |

Walking into a figure or blocking its path can cut the animation short. When the scene finishes, the Walkers can pursue you, create one-hit decoys and rush on all fours. You can [fight or escape](ROAMING.md#fighting-and-escaping). By default each Walker has 20 HP. Get more than 36 blocks away or stay out of sight for about 12 seconds to lose it.

The figures never place real blocks. Their individual scene settings live under `scares` in [config.yml](src/main/resources/config.yml). Set `roaming.creatures.birch_walker.combat` to `false` to disable fights with Walkers in these scenes, Silent Forest and roaming encounters. Older installations use the bundled defaults for missing entries.

## Ten humanoid encounters

These ten standalone encounters can play in any order. The commands leave story progress and cooldowns alone. Face straight across level ground with about ten blocks ahead and two clear blocks on either side. Give the Marionette, Chimney Man, Antlered Guest and Negative **four blocks of headroom**. The other six need **three**.

Grass, flowers and ferns can stay in place. The figures walk on carpet and snow layers above firm ground. For two to seven layers of snow, allow an extra block overhead. Eight layers count as a full floor block. Avoid powder snow, water, hazards and solid obstacles along the route. Walking within 1.2 blocks of a figure or blocking its path can cut the animation short.

Seven figures can [stay and fight](ROAMING.md#fighting-and-escaping) after a natural or forced scene. The Seamstress, Diver and Chimney Man end with their scripted effects. All ten can affect players during the scene.

| Command | What to try |
|---|---|
| `/scare force Alex bell_keeper` | Listen for three tolls, each lower than the last. Watch the slits in the bell at the third strike. |
| `/scare force Alex lantern_bearer` | When the lantern settles above the collar, hold sneak to make the flame go out a little earlier. Keep watching the glass. |
| `/scare force Alex the_marionette` | Jump while the puppet is still hanging. Watch it bob in response, then follow the strings as they snap. |
| `/scare force Alex the_seamstress` | Crouch and watch her shoulders lower. Follow the upper pair of hands and listen for the second cut. |
| `/scare force Alex snow_widow` | Keep your crosshair on the veil to make her draw it back sooner. |
| `/scare force Alex the_moult` | Keep the empty skin in view. Hold sneak as the creature walks away from it to bring on the head twitch sooner. |
| `/scare force Alex the_diver` | Try dry ground. Watch for the gloves first, then look through the helmet’s glass after the heavy footsteps. |
| `/scare force Alex chimney_man` | Follow the sections of the neck as they extend. Watch where the fire reappears when the chest goes dark. |
| `/scare force Alex antlered_guest` | Crouch while the skull dips. The scripted Guest holds the pose a little longer before charging. For a peaceful bow, use `/scare spawn Alex antlered_guest` and avoid attacking it. |
| `/scare force Alex the_negative` | Jump, crouch or turn your head during the first two seconds. Watch the figure copy you three ticks later, then stand still. |

All ten can appear naturally in the Overworld at night or when the light level at your feet is 5 or less. Two can also appear in bright daylight there. The Snow Widow needs a local temperature below 0.15 or snow at your feet. The Diver needs a storm. Forced previews skip the dimension, light and weather checks. They still need a clear route.

Each figure has its own `enabled` and `volume` settings under `scares` in [config.yml](src/main/resources/config.yml). Older configurations keep their saved values. Missing entries default to enabled at volume `1.0`.

## Natural progression

All 11 stories can progress in parallel for each player by default. Waiting for the cat, a return trip to the End or a night skip leaves every other story available. Only one natural scene plays at a time. Ordinary scares continue in between. The plugin saves progress in each player's persistent data, including the world and location, response, waiting periods, ore count and completed runs. The previous five-stage Gift save format is read automatically.

- After the opportunity roll, eligible ongoing stories get first choice in random order. If none can play, there is a 40% chance by default to consider a new story. The 9–20 minute standalone cooldown and the 60-minute repeat timer never block story checks. A natural story scene delays only its standalone counterpart. It leaves other stories and unrelated standalone scares available.
- Most chapters wait a random 20–65 real minutes. A completed new story rests for seven real days. Offline time counts. The Gift uses Minecraft days in its original world. Its earliest chapters are on days 1, 3, 5, 6 and 7, with 14 days of rest afterward.
- The Price of Greed counts successful diamond and deepslate diamond ore breaks in Survival or Adventure, regardless of fortune drops. Numbers in the table are cumulative minimums. An eligible scene may happen later. The first requires a diamond ore break and the fifth a night skip. The ore count resets on completion.
- Move at least 1.4 blocks closer or sneak while looking toward the scene to investigate. Travel six blocks while moving away to flee. Otherwise the response is ignore. Later scenes may change their timing, dialogue, appearance or ending.
- For the miner's finale, return within 12 blocks of the opening location. The child remembers the campsite. The guardian looks for two villagers nearby and a second settlement at least 96 blocks away. The scarecrow remembers its first biome and can appear up to six blocks closer over successive runs. The End pair waits for a return trip. Bedside messages and wake-up finales follow an actual night skip.

## Configuration

Edit `plugins/HollowHours/config.yml` while the server is off. Existing files are preserved. Missing keys use the JAR defaults. The default `story` section contains one entry for each story ID.

- `combat.enabled` disables the eight creatures’ fights when set to `false`. Scripted effects still apply. To turn off both, use `player-effects.enabled: false`. These settings apply to previews, saved stories and natural scenes. Switching off `roaming.enabled` alone stops natural patrols while leaving scripted fights active.
- `story.enabled` controls automatic stories. `story.max-active` limits automatic starts per player, from 1 to 11. The default is 11. If your existing configuration says `max-active: 1`, set it to 11 to use the new default. Explicit commands bypass this limit. `story.start-chance-percent` controls the opening roll.
- `story.<id>.enabled` and `cooldown-minutes` control each arc. Each numbered stage has `enabled`, `minimum-minutes` and `maximum-minutes`. Delays apply after that stage. The final stage uses the story cooldown instead. Disabled stages and stages tied to disabled scares are skipped in automatic play.
- `story.price_of_greed.stages.<number>.diamonds` sets the cumulative ore thresholds. `story.price_of_greed.jitter-percent` varies the thresholds per player and run by up to 10%. The default is zero.
- `story.early-days`, `story.late-days` and `story.rest-days` set The Gift's world-time waits. Disabling the story system or the Gift arc leaves standalone head drops available if `scares.gift.enabled` is true.
- `/scare force Alex gift` still previews the head drop. `/scare force Alex random` still selects from enabled standalone scares.
