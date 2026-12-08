# Gustline

Local weather systems for **Minecraft 1.21.1 / Fabric**: rain and thunder cells, twisters, meteorites, industrial radars, a 3×3 radar monitor, a tornado warning siren, and a portable tornado detector.

This is an original mod — not a Weather2 / Weather Storms port, and it does not use their code or assets.

**Current version:** `0.1.40`

## Requirements

- Minecraft **1.21.1**
- Fabric Loader **≥ 0.16.9**
- [Fabric API](https://modrinth.com/mod/fabric-api)
- Java **21+** (build currently expects a modern JDK; use JDK 21 or newer)

Optional: Sodium / Iris are supported. With an Iris shader pack active, volumetric tornado rendering falls back to particles automatically.

## Features

### Weather

- Dimension wind that slowly changes direction
- Rain and thunder cells that drift with the wind
- Rain cells extinguish fire on players; thunder cells strike lightning
- While any cell is alive, vanilla rain / darker sky is driven for the world (thunder adds thunder)
- Structural wind damage to tagged blocks when storms are active
- Shelter / exposure fog and precipitation visuals

### Twisters

- Funnel entities with debris physics (pull / orbit blocks and entities)
- Volumetric client renderer when safe; particle fallback under active Iris shader packs
- Predicted tracks feed radar, siren, and portable detector systems

### Meteorites

- Spawnable rocky meteorites with trail visuals
- Operator command: `/gustline meteor [size]`

### Storm Whistle

- Tool that summons a short rain cell ahead of the player (15s cooldown)
- Available in the Gustline creative tab / Tools & Utilities

### Portable Tornado Detector (`gustline:portable_tornado_detector`)

- Compact handheld industrial radar with a live on-item display
- Default detection radius: **128** blocks (configurable)
- Player-centered scope; tornado markers rotate with player yaw
- Intensity-colored markers, animated sweep, compass, range readout
- Status line shows nearest tornado distance + F-scale, or **NO TORNADO**
- Hold **RMB** for a two-handed map-style inspection pose (larger, face-on, both hands); release to return to one-handed hold
- Periodic proximity warning beeps (configurable; stops when not held / no tornadoes)
- Nearby tornado data syncs about twice per second while held
- Crafted with iron, copper, redstone, and a compass

### Storm Radar & Twister Radar

- Placeable radar blocks with rotating antenna models
- Right-click opens a GUI scope: cells / twisters, wind, trajectories
- Detection range: **256** blocks (shared with the monitor)

### Radar Monitor (`gustline:radar_monitor`)

- Craftable industrial screen block
- Functional display needs a vertical **3×3** of matching facing
- Center block is the multiblock controller; one continuous world-space display
- Auto-links to the nearest adjacent storm or twister radar
- Shows animated sweep, markers, wind, range, and warnings
- Incomplete structure or missing radar → black screen / **NO SIGNAL**

### Tornado Warning Siren (`gustline:tornado_siren`)

- Tall industrial model with rotating head and lamp when alarming
- Maximum detection radius: **256** blocks (configurable)
- Always alarms for tornadoes within the **100**-block danger zone (configurable)
- Between danger and max range: alarms only if the tornado is approaching and its predicted trajectory intersects the danger zone
- Server-side detection; alarm state synced to clients
- **3**-second deactivation delay to avoid rapid sound switching (configurable)
- Manual / redstone disable remains immediate and authoritative
- Custom GUI: volume knob / slider, master ON/OFF, status
- Per-block volume and enabled state (NBT + sync)
- Positional looping siren sound
- **Redstone:** each rising edge (OFF → ON) toggles enabled; held signal does not re-toggle; falling edge does nothing
- Outputs a redstone signal while alarming (feedback from own output is ignored while updating)

## Commands (operator)

| Command | Description |
|---|---|
| `/gustline status` | Cell count and wind |
| `/gustline rain` | Spawn a rain cell |
| `/gustline thunder` | Spawn a thunder cell |
| `/gustline twister [size]` | Spawn a twister (`1`–`10`) |
| `/gustline meteor [size]` | Spawn a meteorite (`1`–`20`) |
| `/gustline clear` | Clear active weather content |
| `/gustline inspect` | Storm / wind damage diagnostics |

## Localization

- English (`en_us`)
- Ukrainian (`uk_ua`)
- Russian (`ru_ru`)

## Build

```bat
gradlew.bat clean build
```

Output JAR: `build/libs/gustline-0.1.40.jar`

## Download

Prebuilt mod JAR (GitHub Releases):

- https://github.com/e3ddd/weather-storms-fabric/releases/latest
- Direct: [gustline-0.1.40.jar](https://github.com/e3ddd/weather-storms-fabric/releases/download/v0.1.40/gustline-0.1.40.jar)

## Install

1. Install Fabric Loader for 1.21.1 and Fabric API
2. Drop `gustline-0.1.40.jar` into the instance `mods` folder
3. Remove any older `gustline-*.jar` files

## License

MIT — see [LICENSE](LICENSE).

## Links

- Source: https://github.com/e3ddd/weather-storms-fabric
- Releases: https://github.com/e3ddd/weather-storms-fabric/releases
