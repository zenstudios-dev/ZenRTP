# ZenRTP — Architectural Audit, Rewrite Recommendations, and Ecosystem Roadmap

> **Audit Scope:** Read-only architectural inspection of ZenRTP `v1.2.0-alpha.1+mc1.21-26.3` (`me.maybeizen.ZenRTP`). No business logic, package names, build scripts, or verification harnesses were rewritten during Phase 0 ecosystem initialization.

---

## 1. Current State Summary

| Property | Current State |
|---|---|
| Release version | `v1.2.0-alpha.1+mc1.21-26.3` |
| Package namespace | `me.maybeizen.ZenRTP` (mixed-case; planned migration to `com.zenstudios.zenrtp`) |
| Build system | Gradle 9.0.0 Kotlin DSL (`build.gradle.kts`, Shadow 9.3.0) |
| Descriptor | `paper-plugin.yml` (`api-version: '1.21'`, `folia-supported: true`) |
| Bytecode & API | Java 21 bytecode (`--release 21`), `paper-api:1.21-R0.1-SNAPSHOT` |
| License | MIT (`Copyright (c) 2026 maybeizen`) — preserved |
| Git status | Initialized repository on `main` with **no commits yet** and no configured remote |
| Dependencies | Optional `Vault` and `PlaceholderAPI`; does **not** yet depend on `ZenLib` |
| Automated tests | 13 JUnit 5 test classes (65 unit tests), `scripts/verify_jar.py`, `scripts/runtime_matrix.py`, `scripts/runtime_players.cjs` |
| Verified MC range | 1.21–26.3 startup smoke tests (37 server builds); 1.21 & Folia 1.21.4 two-player suites; **26.4 and 26.4.1 unverified** |

---

## 2. Architectural Strengths Observed

1. **Folia-Native Scheduling (`Platform`):** Direct use of Paper's entity, region, global, and async schedulers without reflective fallback or synchronous Bukkit timers.
2. **Bounded Asynchronous Chunk Loading (`ChunkLoader`):** In-flight deduplication, configurable concurrency budget (`1–32`, default `4`), bounded FIFO queue (`4096`), and independent subscriber cancellation.
3. **Immutable Configuration Snapshots:** `ConfigManager.snapshot()` isolates in-flight searches from concurrent `/zenrtp reload` calls.
4. **Native Adventure Keys (`VersionAdapter`):** Uses Adventure sound keys and `Registry.SOUNDS` to stay insulated from Bukkit `Sound`'s enum-to-interface migration.
5. **Strong Unit Test Coverage:** Uses injected clocks, randomness, and controlled futures across 13 test classes.

---

## 3. Architectural Deficiencies & Modernization Recommendations

When ZenRTP undergoes its planned architectural redesign and rewrite, address the following findings:

### 3.1 Layering & Domain Separation
- **Current issue:** `RTPManager`, `LocationFinder`, `ConfigManager`, and `CostManager` directly reference Bukkit/Paper types (`Player`, `World`, `Location`, `Material`, `Bukkit.getLogger()`), and `ZenRTP` exposes getters for every manager (`getConfigManager()`, `getRTPManager()`, etc.), creating tight coupling across layers.
- **Recommendation:** Adopt a clean layered/hexagonal separation (similar to ZenTPA's `domain` / `application` / `paper` / `integration` split) so search geometry, eligibility checks, cooldown/daily-limit accounting, and cost policy are platform-independent and testable without Bukkit mocks.

### 3.2 Configuration Schema, Validation & Reload Safety
- **Current issue:** `ConfigManager` uses a 43-field manual `Builder` + `Values` record, lacks schema versioning/migrations, silently clamps invalid entries without atomic rollback across `config.yml` + `messages.yml`, and retains deprecated keys (`asynchronous-chunk-loading`) alongside unimplemented keys (`teleport-on-login`).
- **Recommendation:** Migrate to ZenLib's planned schema-versioned configuration and localization services. Validate `config.yml` and `messages.yml` atomically before publishing a new snapshot so malformed reloads never degrade active state.

### 3.3 Economy & Cost Policy
- **Current issue:** `CostManager` logs a warning and **allows free teleportation** when a currency cost is configured without an economy provider, calls `withdrawPlayer` without inspecting `EconomyResponse.transactionSuccess()`, and directly touches `Bukkit.getServicesManager()` / `Bukkit.getLogger()`.
- **Recommendation:** Adopt ZenLib's planned economy abstraction with explicit fail-closed or configurable fallback policies, structured `EconomyResponse` verification, and clear error reporting on failed withdrawals.

### 3.4 Destination Search & Feature Gaps vs. Ecosystem Spec
- **Current issue:** `LocationFinder` only supports circular ring geometry (`min-distance`–`max-distance`), does not filter biomes, has no protection-plugin hooks (WorldGuard, GriefPrevention, etc.), and checks `world.getWorldBorder()` only after loading the chunk rather than clamping/rejecting out-of-border coordinates before chunk I/O.
- **Recommendation:**
  - Reject out-of-world-border coordinates **before** scheduling chunk loads to eliminate wasted I/O.
  - Add configurable search shapes (circle, square, custom bounds), biome whitelists/blacklists, and optional protection-plugin hooks behind clean integration ports.
  - Evaluate optional precomputed safe-destination caching only with empirical TPS/memory profiling and invalidation safeguards.

### 3.5 Package Namespace, Metadata & ZenLib Integration
- **Package migration:** Migrate `me.maybeizen.ZenRTP` to lowercase `com.zenstudios.zenrtp` during the next major/breaking rewrite (coordinate with `paper-plugin.yml` `main` entrypoint; keep plugin `name: ZenRTP` and `plugins/ZenRTP/` data directory unchanged for upgrade continuity).
- **ZenLib dependency:** Replace ZenRTP's internal `Platform`, `MessageUtil`, `VersionAdapter`, `ConfigManager`, and `CostManager` infrastructure with `ZenLib` services once ZenLib Phases 1–3 are available, declaring `ZenLib` as a required server dependency (`load: BEFORE`, `required: true`, `join-classpath: true`) in `paper-plugin.yml`.
- **Tooling alignment:** Upgrade Gradle wrapper from `9.0.0` to `9.9.4` (enabling Java 27 host daemon compatibility alongside Java 21/25), add Spotless + `-Xlint:all -Werror`, remove Shadow if no runtime dependencies are bundled (the current `shadowJar` bundles no third-party dependencies), and extend compatibility verification to Minecraft `26.4.1`.

### 3.6 Repository Hygiene
- Create an initial commit on `main` once the repository baseline is reviewed; currently all files in `ZenRTP` are untracked on an unborn `main` branch.

---

## 4. Compatibility Status & 26.4.1 Plan

- **Verified:** Minecraft 1.21–26.3 startup checks (Paper, Purpur, Folia where available); two-player suites on Paper 1.21 and Folia 1.21.4.
- **Unverified / Target:** Minecraft `26.4` and `26.4.1` (Paper `26.4.1.build.93-beta`, Purpur `26.4.1`; Folia has no `26.4` or `26.4.1` release yet).
- **Next Verification Steps:** Refresh `scripts/runtime_matrix.py` catalogs to include `26.4.1`, run startup/reload/shutdown checks on Paper 26.4.1 and Purpur 26.4.1 with Java 25, and run binary API linkage checks against `paper-api:26.4.1.build.93-beta`.

---

## 5. Prioritized Development Roadmap

- **Phase 0 — Audit & Ecosystem Alignment (Current):** Complete architectural audit, preserve existing working implementation and verification evidence, establish `CHANGELOG.md` and `CONTRIBUTING.md`, and align roadmap with ZenLib.
- **Phase 1 — Verification & Build Hygiene:** Commit baseline to Git, upgrade Gradle wrapper to 9.9.4, add formatting/compiler lint checks, and verify current release against Paper/Purpur `26.4.1`.
- **Phase 2 — Core Redesign & ZenLib Migration:** Migrate package to `com.zenstudios.zenrtp`, adopt ZenLib scheduling/config/localization/economy services, enforce domain/application/paper separation, and add atomic config validation with migration from `v1.2.x` configs.
- **Phase 3 — Search & Gameplay Enhancements:** Pre-chunk world-border clamping, configurable search shapes, biome filters, configurable cancellation triggers (damage/combat/movement), and improved failure/retry policies.
- **Phase 4 — External Integrations:** Optional protection-plugin adapters (WorldGuard and compatible claim plugins) via ZenLib integration ports and transactional economy handling.
- **Phase 5 — Profiling, Caching Evaluation & 2.0 Release:** Benchmark cold/warm searches, evaluate optional safe-destination precomputation cache with profiling data, and run full 1.21–26.4.1 Paper/Purpur/Folia verification.
