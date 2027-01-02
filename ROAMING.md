# Roaming creatures in HollowHours 3.0.0

A lantern sways between the trees. The figure carrying it sets it down and walks away. The flame keeps burning until you get close enough to hear someone behind you.

The eight creatures can wander through loaded terrain before anyone approaches. You can follow one from a distance or let it pass without starting a cooldown. A hidden living mob carries each creature’s animated body of vanilla block displays. Nearby players can see the same encounter. No client mod or resource pack is required.

**Previews can kill players in Survival or Adventure.** All eight creatures can stay and fight after a scare. Try them in a disposable world on flat ground away from other players, cliffs and lava. Leave valuables behind. For a first look without combat or direct player effects, set `player-effects.enabled` to `false` while the server is stopped. See the [safety settings](README.md#player-effects-and-combat) for more options.

## Try a creature

Use the [3.0.0 JAR](https://github.com/SoraShiunin/HollowHours/releases/download/v3.0.0/HollowHours-3.0.0.jar) on Spigot 26.4.1 with Java 25. Operators and the console can use the commands by default. Give other testers `scares.force` only if you trust them with the [other force and story commands](README.md#admin-commands) too.

1. Face across a level clearing with four blocks of headroom. Previews look for a spot 12–16 blocks ahead. Leave space on both sides for creatures that travel together.
2. Run `/scare spawn lantern_bearer`. Watch it walk, then approach slowly. Look for the eyes after the flame dies. With combat on, look away and back up when the lantern clinks. Watch for the rope when you hear the chain.
3. Use `/scare despawn` to clear your preview. Try `/scare spawn the_abandoned_lantern` in the same clearing and approach the light after the figure leaves it behind.

For another player, put their exact online name after the verb, as in `/scare spawn Alex snow_widow` or `/scare despawn Alex`. The console requires a player name and omits the slash. For example, `scare spawn Alex playing_dead` places a fallen puppet ahead of Alex.

Tab completion lists available names and matching variants. Commands also accept `marionette` for `the_marionette` or `snow-widow` for `snow_widow`. Use the full IDs from the tables in your configuration.

Previews skip the natural spawn roll, habitat, time, population limits and cooldown checks. You can test disabled creatures in daylight and in other dimensions. They still need a clear view and safe, loaded ground. Move closer to trigger the reaction. Player effect and combat settings still apply.

Each player can have one preview at a time. A successful spawn replaces that player’s previous preview. Despawning removes only that preview. Previews use the configured lifetime with a minimum of 90 seconds. Testing leaves story progress and natural cooldowns untouched.

## Eight creatures

The distances below are the default trigger settings in blocks. A creature can notice you well before it reacts. Sneaking lets you get closer. Sprinting, carrying a light or looking straight at the creature can trigger its scare farther away. You need a clear line of sight.

| Spawn command | Distance | What to try |
|---|---:|---|
| `/scare spawn birch_walker` | 6 | Look away between the trees. It closes the gap when your eyes leave it. Approach to see it fold onto all fours. |
| `/scare spawn lantern_bearer` | 6 | The Bearer inspects the light and circles closer. Approach and watch the lantern rise to the empty collar. |
| `/scare spawn bell_keeper` | 8 | Watch it alternate between shuffling and listening to the bell. Stand your ground through three tolls. |
| `/scare spawn the_marionette` | 5 | Alternate walking and standing still. The puppet drags itself along to your footfalls. Dodge as its strings snap or one can catch and lift you. |
| `/scare spawn snow_widow` | 6 | Approach the kneeling figure and watch her veil open. Leave room for her rush. |
| `/scare spawn the_moult` | 6 | Watch the skin as the figure scratches at it. Follow the body that steps out. |
| `/scare spawn antlered_guest` | 7 | Crouch as the Guest bows and hold until it rises. It stays peaceful unless attacked. Try again without bowing to see the charge. |
| `/scare spawn the_negative` | 6 | Turn, jump or crouch as it follows you. Move closer until it stops copying. |

The [44 scripted scares](README.md#scare-reference) still use `/scare force`. For example, `/scare force Alex birch_walker` plays the original scene at a birch trunk. `/scare spawn Alex birch_walker` gives Alex a creature to approach. Both can lead to a fight. Neither command advances [Silent Forest](STORIES.md).

## Fighting and escaping

When the scare ends, the creature can turn toward you and give chase. This happens after natural encounters and previews, including the eight creatures’ scripted appearances, the five other [Birch Walker scenes](STORIES.md#moving-birch-walkers) and Walkers in Silent Forest. If you land a hit first, the creature can skip the rest of the scare and fight immediately. It carries its remaining health into the fight.

Returning a roaming Antlered Guest’s bow lets you pass peacefully unless you attack. The scripted Guest still charges after its bow.

Between abilities, a creature closes the distance and attacks in melee. A short bone knock warns of a swing worth **3 HP** before defenses and scaling. Fight with a melee weapon or a bow. Aim for the body. Each creature starts with **20 HP (10 hearts)**. Killing it ends its pursuit. It leaves no loot or experience and changes no terrain.

Minecraft difficulty affects incoming mob damage. Easy reduces it and Hard increases it. Peaceful suppresses mob hits, including their attached knockback or effects. Standalone effects such as Darkness and frost can still occur. Use Survival or Adventure on a non-Peaceful difficulty to test the full attack sequence.

To escape, get more than **36 blocks** away or keep solid cover between you and the creature for about **12 seconds**. Keep moving if it walks around the corner. For an operator spawn, `/scare despawn` also ends the preview early.

**Watch the creature and listen.** When a rope or ice shard flies toward you, sidestep or get behind a solid block. The projectile keeps its original aim. A miss deals no damage and applies no movement or status effect. This also works against the Marionette’s strings, the Seamstress’s thread and the Diver’s rope during [scripted scares](README.md#scare-reference).

The columns below match the `ability-one` and `ability-two` switches for each creature. Damage is in HP before defenses and scaling.

| Creature | First ability | Second ability |
|---|---|---|
| Birch Walker | The wood twitches and two decoys appear. Hit each once or wait seven seconds for them to vanish. | It creaks and drops to all fours. Sidestep its rush to avoid a 4.5 HP hit and Slowness. |
| Bell Keeper | When the chain clinks, move more than six blocks away to avoid a 3 HP toll that shoves you back. | A low resonance builds into three funeral chimes that inflict Weakness. Stay beyond nine blocks for all three to avoid up to 5 HP of damage. |
| Lantern Bearer | When the lantern clinks, look away and keep at least 2.5 blocks back to avoid a 1.5 HP flare and Darkness. | A chain rattles and a rope shoots from the lantern. A hit pulls you in, deals 2.5 HP and inflicts Slowness. |
| The Marionette | A tripwire clicks and the puppet casts a string. If it catches you, it yanks you closer, deals 2 HP and inflicts Slowness II. | When the chains rattle, step beyond 2.8 blocks to dodge three scissor strikes worth 2 HP each. |
| Snow Widow | Ice cracks. She vanishes briefly and reappears near you. Move more than 4.5 blocks away to avoid three pulses of frost. The last deals 2 HP. | A glass tap sounds as she raises her hand. Sidestep the flying ice shard to avoid 4 HP and frost. |
| The Moult | Its skin cracks as it steps aside. The shell it leaves behind breaks in one hit or fades after eight seconds. | A hiss warns of a venomous swipe. Stay more than three blocks away to avoid 3 HP and Poison. |
| Antlered Guest | A goat’s call precedes a 5 HP ram. Dodge sideways as the Guest charges. | A hoofbeat warns of a 3.5 HP stomp. Step beyond 4.5 blocks to avoid being launched. |
| The Negative | A sharp breath signals a blink behind you. Move away quickly to avoid a 4 HP hit and Blindness. | Amethyst chimes as it takes a counter stance. Stop attacking or retreat beyond six blocks. Only a hit you land can trigger its counter, which deals 1.5–4.5 HP and Weakness. |

## Six special encounters

Each special has a direct command. You can also specify the creature and variant together, as in `/scare spawn Alex the_marionette playing_dead`. Use `normal` or omit the variant for its ordinary behavior.

| Spawn command | Starting creature | How to trigger the encounter |
|---|---|---|
| `/scare spawn the_fourth_walker` | Birch Walker | Follow three Walkers until you’re close, then stop. Listen behind you for another pair of feet. |
| `/scare spawn playing_dead` | The Marionette | Walk up to the motionless puppet and wait two seconds for its head to turn. Stay for the recovery. |
| `/scare spawn the_gathering` | Bell Keeper | Approach the circle in a wide clearing. Watch the faces turn together. |
| `/scare spawn the_hunt` | Antlered Guest | Leave 12 clear blocks beyond the Guest. Look at it, then follow it into the clearing. Stop about four blocks short of the waiting Guest and watch for three others. |
| `/scare spawn the_abandoned_lantern` | Lantern Bearer | Look at the Bearer and approach until it puts the lantern down. Let it walk away, then approach the light. Turn around when it goes out. The Bearer needs three clear blocks behind you. |
| `/scare spawn the_imitation` | The Negative | Stay in view for at least 8 seconds, then approach. In the wild, it watches for at least 2 minutes. |

**Try a rhythm during The Imitation.** Stay about 12 blocks away and tap sneak once per second. After six repetitions, hold still for the next beat. Watch the figure’s knees. It can start to crouch before you do.

## Finding them naturally

Natural sightings start in the Overworld, outside nearby players’ view. The spawn search uses only loaded chunks. Leave four blocks of headroom for the Marionette, Antlered Guest and Negative, and three for the other creatures. Grass, flowers, carpet and partial snow can lie along a route. Solid walls, fluids and hazards still block it.

Low light means a light level of 5 or less at the creature’s starting position. A nearby building can be as small as a few planks, a door or a single lantern. The search looks for these clues, logs or water within four blocks.

| Creature | Where to look |
|---|---|
| Birch Walker and Lantern Bearer | Among trees at night or in low light. |
| Bell Keeper | Around buildings and village landmarks at night or in low light. |
| The Marionette | Near trees or buildings at night or in low light. |
| Antlered Guest | On grass or soil near trees at night or in low light. |
| Snow Widow | On snow or where the local temperature is below 0.15, even in daylight. |
| The Moult | On stone in caves with no skylight and a light level of 5 or less. |
| The Negative | Anywhere in low light, or near water or buildings at night. |

Watching a patrol leaves your [natural cooldowns](README.md#natural-timing) untouched. Triggering its scare starts the timers. If you attack first, the timers start when combat begins. By default the target waits 9–20 minutes for the next standalone scare and 60 minutes for another encounter with that creature. Watching a friend trigger it leaves your own timers alone. Forced previews never start these cooldowns.

Roaming creatures disappear when the server stops. The [11 stories](STORIES.md) keep their own saved progress and timers.

## Server settings

Stop the server before editing `plugins/HollowHours/config.yml`. Existing servers read missing keys from the [bundled defaults](src/main/resources/config.yml), including the new `player-effects`, `combat` and `roaming` sections. Copy the settings you want to change into your file.

To keep the scares and their [scripted effects](README.md#scare-reference) while turning off all eight creatures’ fights, merge these lines into your config.

```yaml
combat:
  enabled: false
```

For a single peaceful species, set its `combat` switch under `roaming.creatures` to `false`. This also applies when that creature appears in a scripted scene. For example, `roaming.creatures.birch_walker.combat` controls Walker fights in Silent Forest as well as patrols. Turning off both abilities leaves ordinary melee attacks enabled.

| Key under `combat` | Default | Effect |
|---|---:|---|
| `enabled` | `true` | Allow fights after scares when player effects are enabled. |
| `melee-damage` | `3` | Base damage of a normal hit in HP, from 0 to 40. |
| `disengage-distance` | `36` | Distance in blocks to escape, from 12 to 64. |
| `lose-sight-seconds` | `12` | Time out of sight to escape, from 2 to 60 seconds. |
| `ability-cooldown-scale` | `1.0` | Multiplier for time between abilities, from 0.25 to 5. Higher values mean longer waits. |

| Key under `roaming` | Default | Effect |
|---|---:|---|
| `enabled` | `true` | Allow natural patrols. Turning this off leaves scripted fights and preview commands available. |
| `interval-seconds` | `45` | Time between natural spawn opportunities. |
| `chance-percent` | `28` | Chance to attempt a spawn. Suitable terrain and available population space are still required. |
| `minimum-distance`, `maximum-distance` | `25`, `40` | Natural spawn search range in blocks. |
| `max-per-world` | `12` | Maximum roaming population in a world. |
| `max-nearby`, `nearby-radius` | `4`, `56` | Nearby population limit and the radius to check in blocks. |
| `lifetime-seconds` | `1200` | Roam for up to 20 minutes by default. Accepts 15–3600 seconds. Values below 135 exclude The Imitation from natural selection. |
| `special-chance-percent` | `25` | Chance to try a special encounter. |
| `creatures.<id>.enabled` | `true` | Include that creature in natural roaming. Use the ID from the eight-creature table. |
| `creatures.<id>.trigger-distance` | 5–8 | Set a creature’s approach distance from 3 to 10 blocks. See its default above. |
| `creatures.<id>.health` | `20` | Starting health in HP, from 1 to 200. |
| `creatures.<id>.combat` | `true` | Allow this creature to fight after its scare. |
| `creatures.<id>.ability-one`, `creatures.<id>.ability-two` | `true` | Enable each of its [two abilities](#fighting-and-escaping) independently. |
| `events.<id>.enabled` | `true` | Include that special encounter in natural selection. Use the ID from the six-encounter table. |

**Group encounters need room under both population limits.** The Fourth Walker takes three slots. The Hunt reserves four, even when only the first Guest is visible. The Gathering needs four slots and all four species enabled together — Bell Keeper, Birch Walker, Lantern Bearer and Negative.

For example, set `roaming.events.playing_dead.enabled` to `false` to keep ordinary roaming Marionettes while removing the prone variant from natural encounters.
