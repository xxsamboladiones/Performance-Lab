# Performance Lab

A single Fabric mod for **Minecraft 26.4.1** that bundles performance
optimizations inspired by 20 well-known performance mods — implemented as
safe, targeted mixins with per-feature configuration.

> **Honest scope note:** this is *not* a reimplementation of Sodium's renderer,
> C2ME's chunk parallelization, ScalableLux's light engine, or Spark's sampler.
> Each module below delivers the viable, behavior-preserving subset of its
> inspiration, controllable via `config/performancelab.properties`.
>
> **Reverted modules:** the Lithium fluid-scan throttle was removed — skipping
> ticks delayed fluid/eye-in-fluid detection for stationary entities. The
> ScalableLux light-propagation budget mixin was also removed; its config key
> is kept as a reserved no-op until a validated reimplementation exists.

## Modules

| Module | What it does |
|--------|--------------|
| Sodium | Caches weather column layout instead of rebuilding it every frame |
| FerriteCore | Avoids unnecessary `PatchedDataComponentMap` copies |
| ModernFix | Skips no-op data-fixer passes when versions already match |
| ImmediatelyFast | Caches `StringSplitter` width lookups per font (bounded LRU) |
| BadOptimizations | Caches team display-name resolution (`PlayerTeam`) |
| Entity Culling | Configurable entity cull distance (`entityCullDistance`, vanilla = 64) |
| More Culling | Distance-culls block entity render-state extraction (`blockEntityCullDistance`, capped by each renderer's own view distance) |
| Enhanced Block Entities | Frustum-culls block entities (`blockEntityFrustumCulling`) |
| Particle Core | Removes particles beyond `particleCullDistance` (96) during tick |
| Dynamic FPS | Caps FPS while the window is unfocused (`dynamicFpsLimit` = 15) |
| Sodium Extra | Throttles animated-texture frame cycling (`animatedTextureTickInterval`) |
| C2ME | Skips the scheduled-tick container scan when empty |
| Noisium | 256-entry LUT for noise permutation lookups |
| Chunky | `/performancelab pregen` command (see below) |
| Krypton | Experimental packet batching (disabled by default) |
| Alternate Current | Experimental pending-update deduplication (disabled by default) |
| Spark | `/performancelab ticks` tick-time profiler (see below) |
| Debugify | Skips debug gizmo extraction when no debug renderers are enabled |

## Commands

All `/performancelab pregen` commands require **moderator permissions or
higher** and are processed as bounded tasks (max 4 active, 32 chunks/tick,
radius capped at 64):

- `/performancelab pregen <radius> [center]` — starts a task that
  progressively force-loads (and generates) chunks in a square around the
  command source or a given position, then releases each ticket.
- `/performancelab pregen list` — shows active tasks with progress.
- `/performancelab pregen cancel <id>` — cancels a task (owner, or admin for
  any task).
- `/performancelab pregen clear` — cancels all of **your** tasks in the
  current dimension.
- `/performancelab ticks` — shows average and worst tick time per dimension
  over the last 128 ticks (mini profiler).
- `/performancelab bench [ticks] [mod-first]` — A/B benchmark (requires
  moderator permissions): measures average server tick time, client tick
  rate and render frame time (ms/frame ≈ FPS) with the mod fully disabled
  vs enabled (default 400 ticks per phase, min 40, max 20000). Default order
  is vanilla first; pass `mod-first` to reverse the phase order — alternate
  it across runs to cancel warm-up bias. Run it under load for meaningful
  deltas.

## Configuration

`config/performancelab.properties` is generated on first run. All values are
validated on load: non-numeric, non-finite (NaN/Infinity) and out-of-range
entries fall back to defaults or are clamped, with a warning in the log.
Integer keys are parsed strictly — fractional values are rejected.

| Key | Default | Range | Description |
|-----|---------|-------|-------------|
| `enabled` | `true` | bool | Master switch — `false` disables every optimization (vanilla behavior) |
| `particleCullDistance` | `96.0` | 0–4096 | Particles beyond this distance are dropped/removed (0 = vanilla) |
| `particleTickDistance` | `32.0` | 0–4096 | Particles beyond this stop simulating physics (0 = off) |
| `particleDensity` | `1.0` | 0–64 | Global particle spawn density multiplier |
| `cacheWeatherColumns` | `true` | bool | Cache weather column layout |
| `entityCullDistance` | `64.0` | 0–4096 | Base entity render-cull distance (vanilla = 64) |
| `blockEntityCullDistance` | `64.0` | 0–4096 | Block entity cull distance; effective distance never exceeds each renderer's own view distance (0 = vanilla) |
| `blockEntityFrustumCulling` | `false` | bool | Frustum-cull block entities using real block-outline bounds (disabled pending visual parity testing) |
| `dynamicFpsLimit` | `15` | 0–1000 | FPS cap while unfocused (0 = off) |
| `animatedTextureTickInterval` | `1` | 1–1000 | Calls between animated texture cycles (1 = vanilla) |
| `lightPropagationBudget` | `0` | 0–1000000 | Reserved — no effect until the ScalableLux subset is reimplemented |
| `packetBatching` | `false` | bool | Batch Netty flushes to once per tick (experimental) |
| `redstoneUpdateDedup` | `false` | bool | Drop duplicate pending redstone updates (experimental) |

## Requirements

- Minecraft **26.4.1**
- Fabric Loader **0.20.1+**
- Fabric API **0.170.0+26.4.1**
- Java **25+**

## Building

Requires Gradle 9.9+ and Java 25:

```bash
gradle build      # jar + javadoc + sources
gradle test       # unit tests (config validation, bounded cache)
# output: build/libs/performancelab-<version>.jar
```

## Installation

Drop the built jar into `mods/` together with Fabric Loader and Fabric API.

## Testing notes

- `gradle test` runs 14 unit tests covering config parsing/validation and the
  bounded cache used by the text-width cache.
- The dev client (`gradle runClient` or `./gradlew runClient`) was verified to
  boot, create a world and render without crashes.
- `packetBatching` and `redstoneUpdateDedup` remain **disabled by default**;
  enable them only after dedicated parity testing.

## License

MIT
