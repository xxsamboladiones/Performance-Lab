# Performance Lab

A single Fabric mod for **Minecraft 26.4.1** that bundles performance
optimizations behind a modular, individually configurable, measurable
architecture — implemented as targeted mixins with per-module state,
validated configuration and a built-in benchmark lab.

> **Honest scope note:** this is *not* a reimplementation of Sodium's
> renderer, C2ME's chunk parallelization, ScalableLux's light engine, or
> Spark's sampler. Each module delivers a viable, behavior-conscious subset
> of its inspiration. No performance claim is made without a reproducible
> benchmark (`/performancelab bench`).

## Architecture

```
com.performancelab
├── PerformanceLab.java          # entrypoint, /performancelab status
├── config/PerformanceLabConfig  # typed params + validation + persistence
├── module/
│   ├── ModuleRegistry           # 18 modules, module.<id> config keys
│   ├── PerformanceModule        # id/name/description/category/state
│   └── ModuleCategory
├── benchmark/
│   ├── BenchmarkStatistics      # mean/median/p95/p99/stddev/worst-1%-mean
│   ├── BenchmarkResult          # per-condition aggregate
│   └── BenchmarkExporter        # JSON + CSV export
├── BenchManager                 # A/B + per-module bench, reps, ordering
├── TickProfiler                 # per-level tick window + bench sink
├── PregenManager                # bounded chunk pre-generation tasks
├── WorldVersion                 # invalidation counter for world caches
├── mixin/                       # common (server-safe) mixins
└── client/ (src/client)         # client-only entrypoint, profiler, mixins
```

Every behavioral mixin consults `ModuleRegistry.isActive(id)`, which
requires **both** the global `enabled` switch and the module flag. Client
mixins live in `src/client` and the `client` section of the mixin config —
nothing client-only loads on a dedicated server.

## Modules

| Module id | Category | Default | Notes |
|-----------|----------|---------|-------|
| `particles.cull-distance` | particles | on* | Drops particles beyond `particleCullDistance` (default **0 = off** — visual trade-off) |
| `particles.tick-distance` | particles | on* | Particles beyond `particleTickDistance` only age (default **0 = off**) |
| `particles.density` | particles | on* | Spawn density multiplier (default **1.0 = no-op**) |
| `entities.cull-distance` | entities | on | Replaces vanilla 64-block entity cull (`entityCullDistance`) |
| `blockentities.cull-distance` | block entities | **off, experimental** | Skips BE render-state extraction; capped by each renderer's view distance — can hide BEs on renderers with larger ranges, validate visually first |
| `blockentities.frustum-culling` | block entities | **off, experimental** | Frustum-culls BEs via outline shape + margin |
| `world.datafix-skip` | world | **off, experimental** | Skips DFU when versions match — same-version fixes, if any, would be skipped |
| `world.tick-empty-skip` | world | on | Skips `sortContainersToTick` on empty map (verified no-op) |
| `worldgen.noise-lut` | worldgen | on | 256-entry LUT for `GradientNoise.permute` (verified bit-identical) |
| `rendering.weather-cache` | rendering | on | Caches rain/snow columns; invalidated on block change, chunk load/unload, world change |
| `rendering.string-width-cache` | rendering | on | Per-font bounded LRU for `StringSplitter.stringWidth` |
| `rendering.animated-textures` | rendering | on | `animatedTextureTickInterval` throttle (1 = vanilla) |
| `rendering.dynamic-fps` | rendering | on | FPS cap while unfocused (`dynamicFpsLimit` = 15, 0 = off) |
| `rendering.debug-gizmos` | rendering | on | Skips `emitGizmos` when no debug renderers are enabled |
| `memory.component-map-equals` | memory | on | Fast `PatchedDataComponentMap.equals` on shared prototypes |
| `memory.player-team-cache` | memory | on | Caches `PlayerTeam.getFormattedDisplayName` |
| `networking.packet-batching` | networking | **off, experimental** | Defers Netty flushes to once per tick; handshake/login/disconnect untested |
| `redstone.update-dedup` | redstone | **off, experimental** | Drops duplicate pending neighbor updates; ordering parity unproven |

\* "on" only means the module flag is enabled — modules whose parameter
defaults are neutral (0 distance, 1.0 density, 1 interval) are no-ops until
you tune the parameter.

## Commands

| Command | Description |
|---------|-------------|
| `/performancelab status` | Master switch, active module count, bench state |
| `/performancelab modules` | List all modules with state/category/experimental flag |
| `/performancelab module <id> on\|off` | Toggle one module (**moderator+**; listing via `modules` is public) |
| `/performancelab ticks` | Avg/worst tick time per dimension (last 128 ticks) |
| `/performancelab bench [ticks] [mod-first] [reps <n>]` | A/B benchmark, all modules |
| `/performancelab bench module <id\|all> [ticks] [mod-first] [reps <n>]` | Benchmark a single module vs vanilla |
| `/performancelab bench cancel` | Abort a running benchmark |
| `/performancelab export json\|csv` | Export the last benchmark report |
| `/performancelab pregen <radius> [center]` | Start bounded chunk pre-generation (moderator+) |
| `/performancelab pregen list` | Tasks with real progress (`done/inflight/failed`) |
| `/performancelab pregen cancel <id>` | Cancel a task (owner or admin) |
| `/performancelab pregen clear` | Cancel your tasks in this dimension |

Bench defaults: 400 ticks/phase, 1 rep, vanilla-first order. Phase order
**alternates automatically every rep** to cancel warm-up bias. Per-module
benchmarks disable every other module during the treatment phase and
restore all module states afterwards, including on abort. All bench/export
commands require **moderator** permissions or higher.

## Benchmark methodology

- **Server tick time**: raw per-tick `ServerLevel.tick()` durations (ns),
  aggregated per condition across reps → mean, median, p95, p99, min, max,
  stddev, worst-1%-mean (mean of the slowest 1% of samples — a time in ms,
  higher is worse; it is *not* a "1% low FPS" figure).
- **Client loop time**: wall time of `Minecraft.runTick` per iteration.
  This is **not GPU frame time** — it excludes GPU execution and pure
  VSync wait. Do not interpret it as GPU-bound performance.
- **Observed tick rates** use real elapsed wall time, not nominal 20 t/s.
- Warmup of `max(20, ticks/10)` runs before each measure phase.
- Exports include MC/mod/Java versions, the initial phase order, the user's
  pre-bench module config, the module states actually applied during
  treatment phases, ticks, reps and dimension for reproduction.
- The vanilla baseline still pays for tick/frame instrumentation (two
  `nanoTime` reads and a lock-free stats update per tick/iteration) — deltas
  under ~1 ms are within noise; benchmark under load for meaningful results.

Suggested protocol: join a world, wait ~1 minute for chunks to settle,
stay in a representative scene, then e.g.
`/performancelab bench 1500 reps 3` — or per-module:
`/performancelab bench module rendering.weather-cache 800 reps 3`.

## Configuration

`config/performancelab.properties` — validated on load (strict integers,
finite doubles, clamped ranges, `module.<id>` per-module flags). Old keys
(`packetBatching`, `redstoneUpdateDedup`, `cacheWeatherColumns`,
`blockEntityFrustumCulling`) are still honored as fallbacks for modules
that replaced them.

| Key | Default | Range | Description |
|-----|---------|-------|-------------|
| `enabled` | `true` | bool | Master switch — `false` = vanilla behavior |
| `particleCullDistance` | `0.0` | 0–4096 | Particle cull distance (0 = off) |
| `particleTickDistance` | `0.0` | 0–4096 | Particle physics-freeze distance (0 = off) |
| `particleDensity` | `1.0` | 0–64 | Particle spawn density (1.0 = vanilla) |
| `dynamicFpsLimit` | `15` | 0–1000 | FPS cap while unfocused (0 = off) |
| `animatedTextureTickInterval` | `1` | 1–1000 | Calls between animated texture cycles (1 = vanilla) |
| `entityCullDistance` | `64.0` | 0–4096 | Entity cull distance (64 = vanilla, 0 = off) |
| `blockEntityCullDistance` | `64.0` | 0–4096 | BE cull distance; never exceeds renderer view distance (0 = off) |
| `module.<id>` | per module | bool | Per-module enable flag |

## Known limitations

- Benchmarks measure a single dimension's server tick plus the local
  client's loop; they do not cover dedicated-server networking, GPU time,
  or multi-player load.
- `blockentities.frustum-culling`, `blockentities.cull-distance`,
  `networking.packet-batching`, `redstone.update-dedup` and
  `world.datafix-skip` are experimental and default off pending parity
  testing.
- Particle distance/density options change visuals by design — they are
  opt-in, not transparent optimizations.
- The Lithium fluid-scan throttle and ScalableLux light budget were
  removed for correctness; they may return as validated modules later.

## Requirements

- Minecraft **26.4.1**, Fabric Loader **0.20.1+**, Fabric API
  **0.170.0+26.4.1**, Java **25+**

## Building & testing

```bash
gradle build   # jar + javadoc + sources
gradle test    # 30 unit tests: config, cache, statistics, exporter, modules
```

Output: `build/libs/performancelab-<version>.jar` → drop into `mods/`.

## Adding a module (developer notes)

1. Add a `register(...)` entry in `ModuleRegistry`'s static block (unique
   id, category, experimental flag, default state, optional legacy key).
2. Guard the mixin with `ModuleRegistry.isActive("your.module-id")`.
3. Parameters go in `PerformanceLabConfig` with validated `apply()` parsing.
4. The module automatically appears in `/performancelab modules`,
   `module <id> on|off`, config persistence, bench isolation and exports.

## License

MIT
