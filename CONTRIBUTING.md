# Contributing to ZenRTP

Thank you for contributing to **ZenRTP**, part of the **Zen Studios** Minecraft plugin ecosystem.

## Current Baseline

ZenRTP is currently maintained at `v1.2.0-alpha.1+mc1.21-26.3` on a native Paper/Folia architecture (`paper-plugin.yml`, Java 21 bytecode, Paper 1.21 API). See [docs/ARCHITECTURE_AUDIT.md](docs/ARCHITECTURE_AUDIT.md) for the planned redesign, `com.zenstudios.zenrtp` migration, and ZenLib adoption roadmap.

## Local Build & Verification Commands

```bash
./gradlew clean build check shadowJar --no-daemon
python3 scripts/verify_jar.py
./gradlew clean build check shadowJar --no-daemon -PbuildJava=25
```

- Install or test the JAR without the `-plain` suffix from `build/libs/`.
- See [docs/COMPATIBILITY.md](docs/COMPATIBILITY.md) for reproducible server matrix and two-player verification commands.

## Engineering Guidelines

- Preserve Folia region ownership: schedule entity mutations on the player scheduler, block/chunk checks on the candidate region scheduler, and non-world housekeeping asynchronously.
- Never block server or region threads; keep chunk loading bounded and asynchronous.
- Keep optional integrations (Vault, PlaceholderAPI) isolated so ZenRTP runs cleanly without them.
- Preserve existing `config.yml` and `messages.yml` compatibility unless a versioned migration is explicitly planned.
- Update `CHANGELOG.md` under `[Unreleased]` for notable changes and clearly distinguish unit-tested vs. live-server-verified behavior.
