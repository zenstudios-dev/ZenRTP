# ZenRTP Compatibility Matrix

ZenRTP (`2.0.0-alpha.1`) compiles against Paper API `1.21-R0.1-SNAPSHOT` with Java 21 bytecode (`options.release = 21`) and uses `paper-plugin.yml` (`api-version: "1.21"`, `folia-supported: true`).

## Live-Server Integration Matrix

Verified with the same universal JAR (`ZenRTP-2.0.0-alpha.1.jar`) running alongside `ZenLib-0.1.0-SNAPSHOT.jar` and `ZenTPA-2.0.0-alpha.1.jar`:

| Platform | Minecraft | Build | Channel | Java Runtime | Startup, Commands, Reload & Shutdown |
|---|---|---|---|---|---|
| Paper | `1.21` | `#130` | STABLE | OpenJDK 21 | **PASS** (0 fatals) |
| Paper | `26.3` | `#278` | STABLE | OpenJDK 25 | **PASS** (0 fatals) |
| Paper | `26.4.1` | `#93` | BETA | OpenJDK 25 | **PASS** (0 fatals) |
| Purpur | `26.4.1` | `#2669` | experimental | OpenJDK 25 | **PASS** (0 fatals) |
| Folia | `26.3` | `#31` | STABLE | OpenJDK 25 | **PASS** (0 fatals) |

### Live v1 -> v2 Migration Verification
- **Paper `26.3` (`#278`, Java 25):** Seeded legacy v1 `config.yml` prior to boot. Confirmed automatic creation of `config.yml.v1.bak`, migration into `profiles.default`, clean plugin enable, `/zenrtp profiles`, `/zenrtp status`, `/zenrtp reload`, and clean shutdown.

## Verification Scope & Limitations

- **Verified live:** Plugin load order (`ZenLib` before `ZenRTP`), `ServicesManager` registration, v2 profile loading & v1 migration, MiniMessage template validation, Brigadier command registration (`/zenrtp version`, `/zenrtp profiles`, `/zenrtp status`, `/zenrtp reload`), transactional reload, and clean shutdown on Paper, Purpur, and Folia.
- **Verified via unit tests:** Area-uniform circle/annulus/square/rectangle coordinate sampling, pre-chunk world-border rejection, bounded FIFO deduplicated chunk loading with isolated subscriber cancellation, UTC daily limit rollover, v1 -> v2 config + `per-world-settings` migration, transactional invalid-reload preservation, bundled MiniMessage validation, and ArchUnit pure-domain enforcement.
- **Not yet live-tested with player clients:** Live player-initiated multi-region Folia random teleportation and live Vault/PlaceholderAPI interactions (chunk/region scheduling is verified by ZenLib's live Folia verifier and unit tests; full in-game client testing remains a follow-up).
- **Folia `26.4.1`:** Not yet published upstream by PaperMC; latest verified Folia release is `26.3` (`#31`).
- **Spigot / CraftBukkit:** Unsupported.
