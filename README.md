# PeriShow 🧚❄️🔥

A Spigot plugin for **Minecraft 1.21.11**. Two tiny fairies built entirely out of
`BlockDisplay` entities (no mobs are used) endlessly orbit a 28x28 area and fight
each other along the way:

- **Ice Girl** – layered ice-blue dress, long hair, ice crown, diamond brooch, ice wand, glass wings.
- **Fire Boy** – flame-spiked hair, angry brows, red tunic with gold belt, fire sword, glass wings.

## Features
- Circular path (radius 12) inside a 28x28 area, centered on where you stand.
- Wing flapping, arm/leg swing, hair & tail sway, forward lean while flying.
- The fire boy chases the ice girl; when he catches her they clash (sparks, steam, sounds),
  then roles swap and the chase starts again, forever.
- Particle trails, and a faint particle ring showing the path.
- Tiny models (~0.85 block tall), smooth movement via display interpolation.

## Usage
Stand in the middle of your 28x28 area and run:

| Command | Description |
|---|---|
| `/cagir` | Summons the fairies (center = your position) |
| `/cagir dur` or `/peridur` | Removes them |

Aliases: `/cagır`, `/periler`. Permission: `peri.use` (default: everyone).

## Install
1. Download the jar from the **Actions** tab (artifact) or build it yourself.
2. Put `PeriShow-1.0.0.jar` into your server's `plugins/` folder.
3. Restart the server.

## Build
Requires Java 21 and Maven.

```bash
mvn package
```

The jar will be at `target/PeriShow-1.0.0.jar`.

## Configuration (constants in `PeriShow.java`)
| Constant | Meaning |
|---|---|
| `W` | Base orbit speed (lower = slower) |
| `RADIUS` | Orbit radius |
| `K` | Model size multiplier |
| `CLASH_TICKS` | Duration of a clash |
| `UPD` | Update interval in ticks (raise to 3 if the server lags) |
| `SHOW_PATH` | Toggle the path particles |

## License
MIT
