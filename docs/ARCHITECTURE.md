# ZenRTP Architecture

ZenRTP (`com.zenstudios.zenrtp`) uses a pragmatic layered architecture built on **ZenLib**:

```text
com.zenstudios.zenrtp
├── api/                         # Public developer API (ZenRtpApi, RtpProfileView, DestinationValidator, 5 events)
├── domain/                      # Pure-Java core (RtpShape, RtpProfile, CandidateCoordinate, CoordinateGenerator, DailyLimitLedger)
├── config/                      # Versioned YAML schema (v2) + automated v1 -> v2 migration
├── application/                 # ChunkLoadCoordinator (bounded FIFO deduplicated) & RtpService
├── infrastructure/
│   └── integration/             # Optional PlaceholderAPI expansion (isolated from core)
├── paper/                       # Paper Brigadier commands & listeners
└── ZenRtpPlugin.java            # Composition root & ZenLib PluginLifecycle coordinator
```

## Key Design Decisions

- **Pure Domain Layer:** Enforced by ArchUnit (`ArchitectureTest`). `com.zenstudios.zenrtp.domain` has zero dependencies on `org.bukkit`, `io.papermc`, or `java.sql`.
- **Unbiased Coordinate Sampling:** Circular and annular profiles sample radius via `r = sqrt(u * (R² - r₀²) + r₀²)` so destinations are uniformly distributed by area rather than clustered near the center.
- **Pre-Chunk Border Rejection:** World-border and Minecraft world-bound checks execute in memory before any chunk request is queued.
- **Bounded FIFO Deduplicated Chunk Loading:** `ChunkLoadCoordinator` enforces a plugin-wide concurrency budget (`1..32`), queue cap (`4096`), and request coalescing keyed by `(worldUUID, chunkX, chunkZ, generateChunks)` with isolated subscriber cancellation.
- **Folia-Safe Region Inspection:** Surface finding (including Nether roof-safe downward scanning below `Y=125`), biome filtering, `isSafeStandingSpot`, and custom `DestinationValidator` hooks execute strictly on the candidate chunk's owning region thread via `zenLib.scheduler().runRegion(...)`.
- **No Speculative Destination Cache:** Avoids background chunk-generation churn; every destination is freshly validated on its owning region immediately before departure.
- **Zero Shaded Dependencies:** `ZenRTP-*.jar` is a pure ~71 KB universal JAR. ZenLib is a required standalone plugin (`load: BEFORE`, `required: true`).
