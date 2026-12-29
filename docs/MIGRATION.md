# ZenRTP Migration Guide (v1 -> v2)

## Requirements

1. Install **ZenLib** alongside `ZenRTP-2.0.0-*.jar` in `plugins/`.
2. Keep the existing `plugins/ZenRTP/` data directory intact.

## Automated Configuration Migration (`config.yml`)

On first startup with a v1 `config.yml` (missing `schema-version`), ZenLib creates a backup at `plugins/ZenRTP/config.yml.v1.bak` and migrates settings to **schema v2**:

- Legacy top-level keys (`min-distance`, `max-distance`, `min-y`, `max-y`, `cooldown`, `teleport-delay`, `currency-cost`, `hunger-cost`, `xp-cost`, `max-attempts`, `safe-location-check`, `require-sky-visibility`) are migrated into `profiles.default`.
- Legacy `per-world-settings.<world>` entries are migrated into named profiles under `profiles.<world>`.
- Deprecated `asynchronous-chunk-loading` is removed (chunk loading is always asynchronous).
- New v2 safety defaults (`fail-closed-economy: true`, `refund-on-failure: true`, `movement-tolerance: 0.35`, `cancel-on-damage: true`, `cancel-on-death: true`, `action-bar-countdown: true`) are added without clobbering existing values.

## Intentional Behavior Changes

- **Fail-closed economy by default:** In v1, a configured `currency-cost` with a missing Vault provider logged a warning and allowed free teleportation. In v2, `fail-closed-economy: true` blocks paid teleports when no economy provider is available. Set `fail-closed-economy: false` if you explicitly want the old fail-open behavior.
- **Localized messages:** Messages now live under `plugins/ZenRTP/messages/en_US.yml` using ZenLib's `MessageService`. Legacy `plugins/ZenRTP/messages.yml` is preserved untouched for reference.
- **Package namespace:** Migrated from `me.maybeizen.zenrtp` to `com.zenstudios.zenrtp`.
