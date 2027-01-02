# HollowHours in Blood

HollowHours 3.0.0 runs the game logic for eight roaming creatures, six special encounters, 44 scripted scares and 11 stories from the [Blood package](blood/package.blood). Blood compiles to a freestanding WebAssembly module. [Chicory](https://github.com/dylibso/chicory) runs it in the server JVM. The same plugin artifact contains both. The module has no imports and does not receive paths, credentials, Bukkit objects or player names.

## Finding a behavior

| Blood source | Responsibility |
| --- | --- |
| [clock](blood/clock.blood) and [opportunity](blood/opportunity.blood) | Walk and mining history, event opportunities, cooldown deadlines, order of eligible scares and forced selection |
| [stories](blood/stories.blood) | Mapping 11 stories to 65 stages, stage skips, priorities, reactions, deadlines, delayed delivery and player history |
| [actors](blood/actors.blood) and [space](blood/space.blood) | Combat and movement rules, candidate locations, time of day and ore effects |
| [display](blood/display.blood) | Conversion from a block part's center, dimensions and Y-X-Z rotation into Minecraft translation and quaternion |
| [creatures](blood/creatures.blood) | Scarecrow, hostile miner, wither skeleton, fox, staring animals, wolf, boat and lightning encounters |
| [echoes](blood/echoes.blood) | Sounds, knocks, pursuit, claw, face at the window, private message and torch wave |
| [domestic](blood/domestic.blood) | Bed and chest scenes, the Replacement, Scarecrow and Passenger story variants |
| [woodland](blood/woodland.blood) | Birch Walker, campsite, lost child, forest paths and synchronized turns |
| [walker_sites](blood/walker_sites.blood) and [walkers](blood/walkers.blood) | Moving Walker routes and sight lines, reactions to walking or aiming, timing and sound cues |
| [walker_rig](blood/walker_rig.blood) | Jointed 16-piece Walker, independent mask rotation, foot and hand contact and four-limbed gait |
| [roam_population](blood/roam_population.blood) and [roam_sites](blood/roam_sites.blood) | Eligible species and formations, population slots, habitat checks, body size and candidate sites |
| [roam_behaviour](blood/roam_behaviour.blood) and [roam_events](blood/roam_events.blood) | Patrols, approach and gaze, delayed imitation, special encounters, group reactions and the exact moment a scare begins |
| [roam_motion](blood/roam_motion.blood) and [roam_audio](blood/roam_audio.blood) | Turns, alternate routes around obstacles, accepted steps, footfalls and positional sound cues |
| [roam_rigs](blood/roam_rigs.blood) and [roam_reveal](blood/roam_reveal.blood) | Idle poses, walking cycles, detached props and transitions into the original scares at the creature’s feet |
| [scare_impact](blood/scare_impact.blood) | A timed hit, movement or effect during each scripted scare and roaming reveal. The Forgotten Miner and The Gift retain their own delivery events |
| [combat](blood/combat.blood) and [combat_path](blood/combat_path.blood) | Ability selection, independent cooldowns, melee, sight, hit shapes, dodges, counters and short detours around obstacles |
| [combat_rigs](blood/combat_rigs.blood) and [combat_echoes](blood/combat_echoes.blood) | Attack poses, feinting copies of the Birch Walker and a motionless Moult shell |
| [combat_flight](blood/combat_flight.blood) and [combat_cord](blood/combat_cord.blood) | Projectile origins, travel, first contact, rope tension, retraction and block display geometry |
| [figure_sites](blood/figure_sites.blood) | Light, weather and temperature checks, candidate positions, headroom and the floor and clearance needed along each route |
| [figures](blood/figures.blood) | Player observations, shared joint and stride calculations, part transforms and the timing of sound and particle cues |
| [figures_lights](blood/figures_lights.blood) | Bell Keeper’s swinging striker and three tolls, Lantern Bearer’s hoist and extinguished wick |
| [figures_threads](blood/figures_threads.blood) | The Marionette’s strings, fall and recovery, the Seamstress’s four arms, thread and shears |
| [figures_shells](blood/figures_shells.blood) | Snow Widow’s veil and ice shards, the Moult’s separation from its stationary shell |
| [figures_depths](blood/figures_depths.blood) | The Diver’s emergence and heavy steps, Chimney Man’s extending neck and returning fire |
| [figures_reflections](blood/figures_reflections.blood) | Antlered Guest’s response to a bow and the Negative’s three-tick delay when copying the player |
| [underground](blood/underground.blood) | Shaft, cart, ceiling crawler, mining stories and diamond milestones |
| [omens](blood/omens.blood) | Golems, the cat and its gifts, rising souls, Endermen, the double and crying obsidian fragments |

The [Java adapter](src/main/java/net/safirey/hollowhours) connects commands, events, world probes and the server tick to these functions. It keeps live block and entity handles, translates action codes into Bukkit calls, owns temporary resources and reads or writes existing save data. Block support, loaded chunks, collisions, actual line of sight and spawn cancellation are checked in the live world. Cleanup and torch restoration can run independently of the WebAssembly module.

## How a scene runs

1. A listener submits an event and the player's current observations. Blood decides which queues to consult. Active stories are considered before new ones. The ordinary scare cooldown cannot hide a due story.
2. The adapter tries candidate scenes in the returned order. A failure to find room leaves the player's saved stage and cooldown untouched. Direct previews bypass the natural roll. The first three chapters of The Gift commit on delivery.
3. On each tick, the adapter passes elapsed time, observations and scene state to Blood. The scene returns actions and frame data. For example, the Enderman burst returns position, orientation and size for all 60 fragments in one call per keyframe. The client interpolates between poses.
4. The encounter owns the visible entities. Expiry, cancellation, invalidated props, chunk unload, disconnect, death, world change and plugin disable retire them. The Last Torch still alters real torches and uses its original per-chunk recovery keys.

### Roaming creatures in 3.0

[Roaming.java](src/main/java/net/safirey/hollowhours/Roaming.java) tracks natural groups separately from scripted scenes and operator previews. A sighting uses one shared decision loop. Each member has an invisible, silent wandering trader with vanilla AI and trading disabled. Its hitbox follows the animated body. Blood proposes short steps and Spigot checks floor support, clearance and loaded chunks. The distance each mob actually travels drives its stride. Its display parts are reused through patrols and scares.

[RoamScene.java](src/main/java/net/safirey/hollowhours/RoamScene.java) passes 17 observations and a 32-value memory to `roam_think`. The result includes a 12-value animation frame and flags for actions such as forming the ambush or extinguishing the abandoned lantern. Only a successful natural reveal starts the target’s cooldown. [Spawn commands](ROAMING.md) exercise the same movement and reactions without writing cooldowns or story stages.

[RoamSkin.java](src/main/java/net/safirey/hollowhours/RoamSkin.java) moves each attached display with the creature and keeps the pose relative to that display. Crossing a chunk boundary uses the same movement as any other step. The lantern, loose strings and shed skin can keep separate positions. Each projectile starts at the display that holds it. Combat inherits the facing from the last rendered frame, including when a player interrupts a turn.

### Combat and player effects

The eight species keep their remaining health when a reveal becomes a fight. Scripted appearances use the same living hitboxes and can hand over directly to [CombatGroup](src/main/java/net/safirey/hollowhours/CombatGroup.java). Hitting one early interrupts its performance. Each member of a group can die separately. Temporary decoys disappear after one hit, on expiry or when their owner dies.

Each [Fighter](src/main/java/net/safirey/hollowhours/Fighter.java) passes 12 observations and 16 memory values to `combat_think`. The 18-value frame gives the motion, attack stage, progress, impact, copy and blink instructions. The chase follows the last position seen. [RoamPursuit](src/main/java/net/safirey/hollowhours/RoamPursuit.java) samples up to 12 terrain cells per tick when a detour is needed. A charged attack keeps its original heading.

[AttackFlight](src/main/java/net/safirey/hollowhours/AttackFlight.java) samples the current display pose for the launch point. The tip travels in a fixed direction while the other end of the rope follows the animated creature. [FlightTrace](src/main/java/net/safirey/hollowhours/FlightTrace.java) sweeps each step against the target's current bounding box and solid block shapes. Blood resolves the first contact, gives cover priority on ties and only supplies an impact on a player hit. A returning rope cannot hit again.

[PlayerImpact](src/main/java/net/safirey/hollowhours/PlayerImpact.java) checks the global and per-effect switches and applies the result to the target. Weapon damage passes through Spigot's normal damage events. A cancelled or blocked hit cannot carry a second shove or status effect. See the [combat controls](ROAMING.md#server-settings) before testing on a live server.

### Humanoid displays in 2.2

[Apparitions.java](src/main/java/net/safirey/hollowhours/Apparitions.java) passes the player’s surroundings to `figure_sites` and asks `figure_lane` which cells need solid support underfoot and which need only room for limbs and props. [Scene.java](src/main/java/net/safirey/hollowhours/Scene.java) checks the loaded terrain. It allows grass, flowers, carpet and partial snow, measures the height of the surface and reserves extra clearance over deeper layers. Real torch restoration still requires air.

On each tick, `figure_tick` reads the player’s position, aim, head angles and sneak state. It updates 32 values of encounter state and returns a 12-value cue and up to 28 display rows. Each row holds a material index, three dimensions, three translation values and a quaternion. The final cue value is a bit mask that keeps the Marionette’s fallen control bar and strings or the Moult’s discarded skin at their original ground height. The adapter reuses the displays and skips unchanged rows.

### Compatibility

Keep the existing `plugins/HollowHours` directory and Minecraft player data. Standalone cooldowns still use `cooldowns.properties`. Story progress uses the original `hollowhours:story_<id>` keys. The earlier `gift_story` record still migrates on save. Existing configuration and all `/scare` command paths remain available. Stage numbers start at one. Keep the ordinal order of `Story`, `Scare` and `Story.Trigger` aligned with Blood when editing the internal interface. The persistent keys use names.

Version 3.0.0 uses ABI `30000` and 162 exported gameplay functions. The 13 `roam_*` and ten `combat_*` functions share the existing `Scare` ordinals and a separate [RoamEvent](src/main/java/net/safirey/hollowhours/RoamEvent.java) ordinal for each variant. Keep those IDs aligned with [roam_population](blood/roam_population.blood). All 44 scare bits and 65 story stages retain their old meanings.

## Building

Use JDK 25, Maven 3.9.9 and Blood 0.0.30 with a working Wasm linker. The compiler pin lives in `blood/package.blood`. If your environment selects the compiler from the current directory, initialize it inside `blood/` before returning to the Maven root. From a configured shell in the repository root run

```sh
mvn -B -ntp package
```

[Bind.java](tools/Bind.java) is the build-time binding generator. It runs `blood build hollow --target wasm32-unknown-unknown --emit cdylib` with SIMD disabled only for the WebAssembly target. A successful link produces `target/hollow.h` and `target/classes/hollow.wasm`. The generator derives the Java signatures and mutable slice transfers from that header. The generated Java source stays under `target/generated-sources/blood/`. Maven shades and relocates the runtime and parser into `target/HollowHours-3.0.0.jar`.

[BloodVm](src/main/java/net/safirey/hollowhours/BloodVm.java) has one main-thread instance and a 256 KiB reusable scratch buffer. Scalars use i32, i64, bool and f64. Arrays occupy separate 16-byte-aligned regions. Mutable slices copy back only after a successful call. The longest-lived values remain with their encounter or player on the Java side. No native extraction, JNI, startup download or client installation is needed.

### Recovery after a trap

Blood 0.0.30 retires a Wasm instance after a trap. The bridge propagates the original failure so the encounter can stop and its cleanup can run. It drops the old memory and cached function targets. Before the next call it creates a fresh instance from the parsed module, allocates a new scratch buffer and rebinds every export. It never retries a failed call. Ordinary return codes such as a blocked route leave the current instance in place.

## Brief checks without a server

The Blood tests exercise the simulation. [BridgeCheck](tools/BridgeCheck.java) runs against the shaded artifact without the Spigot API. It exercises all eight combatants and 44 scare mappings. It also deliberately overflows a synthetic clock, checks that the caller's data stays intact and requests a Bell Keeper encounter on the recovered instance.

[ConfigCheck](tools/ConfigCheck.java) is an optional settings check. Compile and run it with the shaded JAR, the Spigot API and its dependencies on the classpath. Supply an existing `config.yml` path to check the inherited settings without modifying the file.

[FlightCheck](tools/FlightCheck.java) runs on the same classpath. It samples each of the six launch points from the packaged animations, then traces the shot against Spigot bounding boxes for a stationary target, a sidestep and a thin barrier.

```sh
cd blood
blood check
blood test --engine vm --json
blood lint
cd ..
javac -cp target/HollowHours-3.0.0.jar -d target/smoke tools/BridgeCheck.java
java -cp "target/HollowHours-3.0.0.jar:target/smoke" net.safirey.hollowhours.BridgeCheck
```

On Windows use a semicolon between the two Java classpath entries. See the [display preview commands](STORIES.md#seeing-the-new-displays) and [ten humanoid encounters](STORIES.md#ten-humanoid-encounters) for in-game checks. Server-free checks cannot verify client rendering, mob navigation, plugin compatibility or block restoration in a live world.
