# ZenRTP Configuration Reference

All settings live in `plugins/ZenRTP/config.yml` (schema v2) and `plugins/ZenRTP/messages/en_US.yml`. Reloads via `/zenrtp reload` are **transactional**: invalid YAML or out-of-range values are rejected while keeping the previous valid configuration snapshot active.

## Profiles (`profiles.<name>`)

Each named profile supports:

- `world`: Target Minecraft world name.
- `display-name`, `description`, `permission`: Optional display metadata and access permission.
- `shape`: `CIRCLE`, `ANNULUS`, `SQUARE`, or `RECTANGLE`.
- `center-x`, `center-z`, `min-radius`, `max-radius`, `max-radius-z`: Sampling region bounds.
- `min-y`, `max-y`: Allowed surface Y range (Nether searches automatically cap below `Y=125` to avoid the bedrock roof).
- `safe-location-check`, `require-sky-visibility`, `generate-chunks`: Safety and chunk generation controls.
- `allowed-biomes`, `denied-biomes`: Lowercase Minecraft biome keys (e.g. `ocean`, `plains`).
- `cooldown`, `warmup`, `currency-cost`, `hunger-cost`, `xp-cost`: Per-profile limits and costs.
- `max-attempts`, `timeout-seconds`: Bounded search limits.

## Global Controls

- `default-profile`: Fallback profile name.
- `world-blacklist` / `world-whitelist`: Global world access lists.
- `max-concurrent-chunk-loads` (`1..32`): Plugin-wide async chunk load concurrency budget.
- `cancel-on-move`, `movement-tolerance`, `cancel-on-damage`, `cancel-on-death`, `action-bar-countdown`: Warmup controls.
- `daily-limit`: Maximum random teleports per UTC day (`0` = unlimited).
- `fail-closed-economy`, `refund-on-failure`: Economy transaction safety.
- `unsafe-blocks`: Materials rejected during destination safety validation.
