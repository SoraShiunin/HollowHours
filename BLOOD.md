# HollowHours in Blood

HollowHours 2.2.0 runs the game logic for all 44 scares and 11 stories from the [Blood package](blood/package.blood). Blood compiles to a freestanding WebAssembly module. [Chicory](https://github.com/dylibso/chicory) runs it in the server JVM. The same plugin artifact contains both. The module has no imports and does not receive paths, credentials, Bukkit objects or player names.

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

### Humanoid displays in 2.2

[Apparitions.java](src/main/java/net/safirey/hollowhours/Apparitions.java) passes the player’s surroundings to `figure_sites` and asks `figure_lane` which cells need solid support underfoot and which need only room for limbs and props. [Scene.java](src/main/java/net/safirey/hollowhours/Scene.java) checks the loaded terrain. It allows grass, flowers, carpet and partial snow, measures the height of the surface and reserves extra clearance over deeper layers. Real torch restoration still requires air.

On each tick, `figure_tick` reads the player’s position, aim, head angles and sneak state. It updates 32 values of encounter state and returns a 12-value cue and up to 28 display rows. Each row holds a material index, three dimensions, three translation values and a quaternion. The final cue value is a bit mask that keeps the Marionette’s fallen control bar and strings or the Moult’s discarded skin at their original ground height. The adapter reuses the displays and skips unchanged rows.

### Compatibility

Keep the existing `plugins/HollowHours` directory and Minecraft player data. Standalone cooldowns still use `cooldowns.properties`. Story progress uses the original `hollowhours:story_<id>` keys. The earlier `gift_story` record still migrates on save. Existing configuration and all `/scare` command paths remain available. Stage numbers start at one. Keep the ordinal order of `Story`, `Scare` and `Story.Trigger` aligned with Blood when editing the internal interface. The persistent keys use names.

Version 2.2.0 uses ABI `20201`. The ten new scares occupy positions 34–43 in the zero-based `Scare` order. Java and Blood use 64-bit masks for selection, so each new entry has its own bit. Earlier ordinals and story stages are unchanged.

## Building

Use JDK 25, Maven 3.9.9 and Blood 0.0.26 with a working Wasm linker. From a configured shell in the repository root run

```sh
mvn -B -ntp package
```

[Bind.java](tools/Bind.java) is the build-time binding generator. It runs `blood build hollow --target wasm32-unknown-unknown --emit cdylib` with SIMD disabled only for the WebAssembly target. A successful link produces `target/hollow.h` and `target/classes/hollow.wasm`. The generator derives the Java signatures and mutable slice transfers from that header. The generated Java source stays under `target/generated-sources/blood/`. Maven shades and relocates the runtime and parser into `target/HollowHours-2.2.0.jar`.

[BloodVm](src/main/java/net/safirey/hollowhours/BloodVm.java) has one main-thread instance and a 256 KiB reusable scratch buffer. Scalars use i32, i64, bool and f64. Arrays occupy separate 16-byte-aligned regions. Mutable slices copy back only after a successful call. The longest-lived values remain with their encounter or player on the Java side. No native extraction, JNI, startup download or client installation is needed.

## Brief checks without a server

The Blood tests exercise the simulation. The Java check runs against the actual shaded artifact and does not require the Spigot API on its classpath.

```sh
cd blood
blood check
blood test --engine vm --json
blood lint
cd ..
javac -cp target/HollowHours-2.2.0.jar -d target/smoke tools/BridgeCheck.java
java -cp "target/HollowHours-2.2.0.jar:target/smoke" net.safirey.hollowhours.BridgeCheck
```

On Windows use a semicolon between the two Java classpath entries. See the [display preview commands](STORIES.md#seeing-the-new-displays) and [ten humanoid encounters](STORIES.md#ten-humanoid-encounters) for in-game checks. Server-free checks cannot verify client rendering, mob navigation, plugin compatibility or block restoration in a live world.
