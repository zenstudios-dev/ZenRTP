<div align="center">

<img src="./assets/zenrtp.png" alt="ZenRTP" width="128"/>

# ZenRTP

[![Build](https://github.com/zenstudios-dev/ZenRTP/actions/workflows/build.yml/badge.svg)](https://github.com/zenstudios-dev/ZenRTP/actions/workflows/build.yml)
[![Minecraft](https://img.shields.io/badge/Minecraft-1.21–26.4.1-brightgreen)](docs/COMPATIBILITY.md)
[![Platforms](https://img.shields.io/badge/Platforms-Paper%20%7C%20Purpur%20%7C%20Folia-004F8C)](docs/COMPATIBILITY.md)
[![Java](https://img.shields.io/badge/Java-21%2B-orange)](https://adoptium.net/)
[![License](https://img.shields.io/badge/License-MIT-blue.svg)](LICENSE)

A lightweight, Folia-safe random teleportation plugin for **Paper, Purpur, and Folia** (`1.21` – `26.4.1`), built on **[ZenLib](https://github.com/zenstudios-dev/ZenLib)**.

</div>

---

## Status

**Active rewrite (`2.0.0-alpha.1`)** — migrated to `com.zenstudios.zenrtp` on top of ZenLib's shared scheduling, versioned YAML configuration, MiniMessage localization, lifecycle, cooldown, economy, and async teleportation services.

## Implemented Features

- Named, independently configurable teleportation profiles (`profiles.<name>`) with per-profile world, shape, radius, biome filters, safety rules, cooldowns, warmups, costs, and timeouts.
- Area-uniform coordinate sampling (`CIRCLE`, `ANNULUS`, `SQUARE`, `RECTANGLE`) with pre-chunk world-border rejection.
- Bounded FIFO, deduplicated asynchronous chunk loading (`max-concurrent-chunk-loads: 1..32`, queue cap `4096`) with configurable `generate-chunks` policy and isolated subscriber cancellation.
- Folia-safe region-thread surface finding (including Nether roof-safe scanning below `Y=125`), sky visibility checks, biome allow/deny lists, and configurable unsafe materials.
- Warmup countdowns with movement tolerance, damage/death/disconnect/world-unload cancellation, action bars, titles, and sounds.
- Fail-closed Vault economy integration with automatic refund on teleport failure, UTC daily usage limits, and optional PlaceholderAPI placeholders (`%zenrtp_cooldown_remaining%`, `%zenrtp_searching%`, `%zenrtp_profile%`).
- Public Developer API (`com.zenstudios.zenrtp.api.ZenRtpApi`) with custom region-thread `DestinationValidator` hooks and lifecycle events.

## Requirements & Installation

- **Platform:** Paper, Purpur, or Folia (`1.21` – `26.4.1`; Spigot/Bukkit unsupported).
- **Java:** Java 21 for Minecraft `1.21.x`; Java 25 for Minecraft `26.x`.
- **Required Dependency:** **[ZenLib](https://github.com/zenstudios-dev/ZenLib)** (installed alongside `ZenRTP-*.jar` in `plugins/` — never shaded).
- **Optional Integrations:** Vault (for currency costs), PlaceholderAPI.

1. Place `ZenLib-*.jar` and `ZenRTP-*.jar` into your server's `plugins/` directory and restart.
2. Edit `plugins/ZenRTP/config.yml` and `plugins/ZenRTP/messages/en_US.yml`.
3. Run `/zenrtp reload` to apply changes transactionally without restarting.

Upgrading from ZenRTP v1? See [Migration Guide](docs/MIGRATION.md) — legacy top-level settings and `per-world-settings` migrate automatically to v2 profiles with a `config.yml.v1.bak` backup.

## Documentation

- [Architecture](docs/ARCHITECTURE.md)
- [Commands & Permissions](docs/COMMANDS_AND_PERMISSIONS.md)
- [Configuration Reference](docs/CONFIGURATION.md)
- [Migration Guide (v1 -> v2)](docs/MIGRATION.md)
- [Developer API](docs/DEVELOPER_API.md)
- [Compatibility Matrix](docs/COMPATIBILITY.md)

## Building from Source

ZenRTP uses a Gradle composite build against a sibling `../ZenLib` checkout:

```bash
git clone https://github.com/zenstudios-dev/ZenLib.git
git clone https://github.com/zenstudios-dev/ZenRTP.git
cd ZenRTP
./gradlew clean check build --no-daemon
```

Distributable JAR: `build/libs/ZenRTP-2.0.0-alpha.1.jar` (~71 KB pure universal JAR; zero shaded dependencies).

## License

[MIT License](LICENSE) · Part of [Zen Studios](https://github.com/zenstudios-dev)
