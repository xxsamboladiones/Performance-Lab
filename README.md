# Performance Lab

A single Fabric mod for **Minecraft 26.4.1** that bundles performance
optimizations inspired by 20 well-known performance mods — implemented as
safe, targeted mixins with per-feature configuration.

> **Honest scope note:** this is *not* a reimplementation of Sodium's renderer,
> C2ME's chunk parallelization, ScalableLux's light engine, or Spark's sampler.
> Each module below delivers the viable, behavior-preserving subset of its
> inspiration, controllable via `config/performancelab.properties`.

## Modules

| Module | What it does |
|--------|--------------|
| Sodium | Caches weather column layout instead of rebuilding it every frame |
| Lithium | Reduces fluid scans for stationary dry entities (`fluidScanInterval`) |
| FerriteCore | Avoids unnecessary `PatchedDataComponentMap` copies |
| ModernFix | Caches `DataFixTypes` lookups |
| ImmediatelyFast | Caches `StringSplitter` work |
| BadOptimizations | Caches team display-name resolution (`PlayerTeam`) |
| Entity Culling | Configurable entity cull distance (`entityCullDistance`, vanilla = 64) |
| More Culling | Distance-culls block entity render-state extraction (`blockEntityCullDistance`) |
| Enhanced Block Entities | Frustum-culls block entities (`blockEntityFrustumCulling`) |
| Particle Core | Removes particles beyond `particleCullDistance` (96) during tick |
| Dynamic FPS | Caps FPS while the window is unfocused (`dynamicFpsLimit` = 15) |
| Sodium Extra | Throttles animated-texture frame cycling (`animatedTextureTickInterval`) |
| C2ME | Skips the scheduled-tick container scan when empty |
| Noisium | 256-entry LUT for noise permutation lookups |
| ScalableLux | Caps light propagation per tick (`lightPropagationBudget` = 4096) |
| Chunky | `/performancelab pregen` command (see below) |
| Krypton | Experimental packet batching (disabled by default) |
| Alternate Current | Experimental pending-update deduplication (disabled by default) |
| Spark | `/performancelab ticks` tick-time profiler (see below) |
| Debugify | Skips debug gizmo extraction when no debug renderers are enabled |

## Commands

- `/performancelab pregen <radius> [center]` — force-loads (and generates)
  chunks in a square around you or a given position.
- `/performancelab pregen clear` — releases all pregen tickets added by the mod.
- `/performancelab ticks` — shows average and worst tick time per dimension
  over the last 128 ticks (mini profiler).

## Configuration

`config/performancelab.properties` is generated on first run. All options:

| Key | Default | Description |
|-----|---------|-------------|
| `particleCullDistance` | `96.0` | Particles beyond this distance are dropped/removed (0 = vanilla) |
| `particleTickDistance` | `32.0` | Particles beyond this stop simulating physics (0 = off) |
| `particleDensity` | `1.0` | Global particle spawn density multiplier |
| `cacheWeatherColumns` | `true` | Cache weather column layout |
| `fluidScanInterval` | `2` | Ticks between full fluid scans (1 = vanilla) |
| `entityCullDistance` | `64.0` | Base entity render-cull distance (vanilla = 64) |
| `blockEntityCullDistance` | `64.0` | Block entity cull distance (0 = vanilla) |
| `blockEntityFrustumCulling` | `true` | Frustum-cull block entities |
| `dynamicFpsLimit` | `15` | FPS cap while unfocused (0 = off) |
| `animatedTextureTickInterval` | `1` | Calls between animated texture cycles (1 = vanilla) |
| `lightPropagationBudget` | `4096` | Max light updates per engine per tick (0 = unlimited) |
| `packetBatching` | `true` | Batch Netty flushes to once per tick |
| `redstoneUpdateDedup` | `true` | Drop duplicate pending redstone updates |

## Requirements

- Minecraft **26.4.1**
- Fabric Loader **0.20.1+**
- Fabric API **0.170.0+26.4.1**
- Java **25+**

## Building

Requires Gradle 9.9+ and Java 25:

```bash
gradle build
# output: build/libs/performancelab-<version>.jar
```

## Installation

Drop the built jar into `mods/` together with Fabric Loader and Fabric API.

## Testing notes

Not yet runtime-tested. Options worth validating in-game first:
`packetBatching`, `redstoneUpdateDedup`, and light propagation changes require dedicated parity tests. They are disabled or returned to vanilla defaults until those tests exist.

## License

MIT
