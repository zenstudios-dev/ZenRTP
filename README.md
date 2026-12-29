<div align="center">
<img src="./assets/zenrtp.png" alt="ZenRTP" width="128" />

# ZenRTP

[![Build](https://github.com/zenstudios-dev/ZenRTP/actions/workflows/build.yml/badge.svg)](https://github.com/zenstudios-dev/ZenRTP/actions/workflows/build.yml)
[![Minecraft](https://img.shields.io/badge/Minecraft-1.21%E2%80%9326.3-brightgreen)](docs/VERIFICATION.md)
[![Platforms](https://img.shields.io/badge/Platforms-Paper%20%7C%20Purpur%20%7C%20Folia-004F8C)](docs/COMPATIBILITY.md)
[![Java](https://img.shields.io/badge/Java-21%2B-orange)](https://adoptium.net/)
[![License](https://img.shields.io/badge/License-MIT-blue.svg)](LICENSE)

Random teleportation for **Paper, Purpur, and Folia**, targeting **Minecraft 1.21–26.3**.

**v1.2.0-alpha.1+mc1.21-26.3** · [MIT](LICENSE)
</div>

ZenRTP finds safe destinations in a configurable ring, with per-world rules, cooldowns,
daily limits, hunger/XP/economy costs, and native Adventure messages and titles.
**Spigot and CraftBukkit are no longer supported.**

## Installation

1. Use the runtime required by your server: Java 21 for Minecraft 1.21.x, Java 25 for 26.x.
2. Install `ZenRTP-v1.2.0-alpha.1+mc1.21-26.3.jar` in `plugins/` and restart.
3. Edit `plugins/ZenRTP/config.yml` and `messages.yml`, then run `/zenrtp reload`.

Existing configuration and messages remain usable. Missing message keys fall back to bundled defaults;
custom values, including blank titles, are preserved. New installations allow all worlds by default.

## Commands and permissions

| Command | Permission | Behavior |
| --- | --- | --- |
| `/rtp [world]` | `zenrtp.use` | Teleport yourself into your current world or a named world. |
| `/rtpo <player> [world]` | `zenrtp.others` | Teleport another player. |
| `/zenrtp reload` | `zenrtp.admin` | Reload configuration, messages, and integrations. |

Targets also need `zenrtp.rtp.<world>`. Bypass permissions are `zenrtp.bypass.cooldown`,
`zenrtp.bypass.daily`, and `zenrtp.bypass.cost`. The use permission defaults to everyone;
admin, other-player, and bypass permissions default to operators.

## Configuration and titles

Configuration includes distance and height limits, unsafe blocks, sky visibility, world lists,
spawn/player avoidance, countdown cancellation, preload radius, limits, costs, sounds, and effects.

- `max-concurrent-chunk-loads` defaults to **4**, capped at **1–32** plugin-wide loads. Preloading
  uses this shared budget and deduplicates concurrent requests for the same chunk. There is no
  persistent destination cache or background generation pool.
- `asynchronous-chunk-loading` remains a deprecated compatibility key. Loading is always asynchronous.
- `enable-titles` controls pending and success titles; `enable-cancel-title` retains its independent
  cancellation setting. The pending title stays visible until completion, cancellation, or failure.
  `title-fade-in`, `title-stay`, and `title-fade-out` use ticks; terminal titles use all three values.
- Each request keeps its configuration snapshot across reloads. New requests use the new settings;
  the shared chunk-loading concurrency budget updates immediately.

Messages support MiniMessage and `&` colors. Static components are cached; placeholder values are
inserted as literal text. Titles use Paper's native Adventure API on the owning player region.

## Optional integrations

Vault and an economy provider are needed for currency costs. Both must support Folia when used there.
The existing policy for a configured currency cost with no provider remains unchanged: ZenRTP warns
and permits the request. PlaceholderAPI is optional; core RTP needs neither plugin.

## Building and verification

```bash
./gradlew clean build check shadowJar --no-daemon
python3 scripts/verify_jar.py
JAVA_HOME=/path/to/jdk25 ./gradlew clean build check shadowJar --no-daemon -PbuildJava=25
```

Install the JAR without the `-plain` suffix. The release contains only ZenRTP code and resources;
Paper supplies Adventure. Java 21 bytecode is retained when building with either JDK.

See [compatibility and architecture](docs/COMPATIBILITY.md), [verification results](docs/VERIFICATION.md),
and the [historical pre-migration results](docs/history/spigot-era/VERIFICATION.md).

**Author:** [maybeizen](https://maybeizen.space)
