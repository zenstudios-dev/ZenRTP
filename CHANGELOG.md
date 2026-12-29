# Changelog

All notable changes to **ZenRTP** will be documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/), and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [Unreleased]

### Added

- Ecosystem architectural audit, rewrite recommendations, ZenLib migration strategy, and phased roadmap in `docs/ARCHITECTURE_AUDIT.md`.
- Contributor guide (`CONTRIBUTING.md`) and standardized changelog (`CHANGELOG.md`).

## [1.2.0-alpha.1+mc1.21-26.3]

### Changed

- Migrated to native Paper plugin architecture (`paper-plugin.yml`, Paper Lifecycle commands, native Adventure messages/titles, and typed Paper/Folia schedulers).
- Removed Spigot and CraftBukkit support; targeted Paper, Purpur, and Folia across Minecraft 1.21–26.3 with Java 21 bytecode.
- Added bounded, deduplicated asynchronous chunk loading (`ChunkLoader`) with configurable concurrency limits (`max-concurrent-chunk-loads`).
- Added 65 JUnit 5 unit tests, JAR boundary verification (`scripts/verify_jar.py`), and reproducible server/client verification harnesses.
