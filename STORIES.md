# HollowHours 1.2.1 • Story commands

Use an online player's exact name in place of Alex. Operators have `scares.force` by default. Tab completes actions, players, story IDs and stage numbers. Omit the slash at the console.

## Preview a finale

On a wide, flat clearing with three blocks of headroom, run

```text
/scare story force Alex end_knows_your_name 6
```

Ten Endermen hold Alex's head. When they burst into crying obsidian fragments, a double stays behind. The preview works outside the End. It leaves the player's saved stage, response, counters and cooldowns alone.

**Previews have real gameplay effects.** Stage 5 of `forgotten_miner` can kill nearby players. Stage 4 of both `forgotten_miner` and `descent` temporarily removes real torches. Stage 3 of `gift` gives the target ten seconds of Darkness on delivery. Other players can witness most scenes. Bedside signs are private.

## Play a saved sequence

Stand by an empty bed with air above both halves, a solid floor nearby and space for a sign. Run these commands one at a time, letting each scene finish.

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

Each row runs from left to right. The number in the column heading is the stage to pass to `force` or `start`.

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

## Natural progression

All 11 stories can progress in parallel for each player by default. Waiting for the cat, a return trip to the End or a night skip leaves every other story available. Only one natural scene plays at a time. Ordinary scares continue in between. The plugin saves progress in each player's persistent data, including the world and location, response, waiting periods, ore count and completed runs. The previous five-stage Gift save format is read automatically.

- After the opportunity roll, eligible ongoing stories get first choice in random order. If none can play, there is a 40% chance by default to consider a new story. The 9–20 minute standalone cooldown and the 60-minute repeat timer never block story checks. A natural story scene delays only its standalone counterpart. It leaves other stories and unrelated standalone scares available.
- Most chapters wait a random 20–65 real minutes. A completed new story rests for seven real days. Offline time counts. The Gift uses Minecraft days in its original world. Its earliest chapters are on days 1, 3, 5, 6 and 7, with 14 days of rest afterward.
- The Price of Greed counts successful diamond and deepslate diamond ore breaks in Survival or Adventure, regardless of fortune drops. Numbers in the table are cumulative minimums. An eligible scene may happen later. The first requires a diamond ore break and the fifth a night skip. The ore count resets on completion.
- Move at least 1.4 blocks closer or sneak while looking toward the scene to investigate. Travel six blocks while moving away to flee. Otherwise the response is ignore. Later scenes may change their timing, dialogue, appearance or ending.
- For the miner's finale, return within 12 blocks of the opening location. The child remembers the campsite. The guardian looks for two villagers nearby and a second settlement at least 96 blocks away. The scarecrow remembers its first biome and can appear up to six blocks closer over successive runs. The End pair waits for a return trip. Bedside messages and wake-up finales follow an actual night skip.

## Configuration

Edit `plugins/HollowHours/config.yml` while the server is off. Existing files are preserved. Missing keys use the JAR defaults. The default `story` section contains one entry for each story ID.

- `story.enabled` controls automatic stories. `story.max-active` limits automatic starts per player, from 1 to 11. The default is 11. If your existing configuration says `max-active: 1`, set it to 11 to use the new default. Explicit commands bypass this limit. `story.start-chance-percent` controls the opening roll.
- `story.<id>.enabled` and `cooldown-minutes` control each arc. Each numbered stage has `enabled`, `minimum-minutes` and `maximum-minutes`. Delays apply after that stage. The final stage uses the story cooldown instead. Disabled stages and stages tied to disabled scares are skipped in automatic play.
- `story.price_of_greed.stages.<number>.diamonds` sets the cumulative ore thresholds. `story.price_of_greed.jitter-percent` varies the thresholds per player and run by up to 10%. The default is zero.
- `story.early-days`, `story.late-days` and `story.rest-days` set The Gift's world-time waits. Disabling the story system or the Gift arc leaves standalone head drops available if `scares.gift.enabled` is true.
- `/scare force Alex gift` still previews the head drop. `/scare force Alex random` still selects from enabled standalone scares.
