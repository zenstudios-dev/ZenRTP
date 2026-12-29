# ZenRTP Commands & Permissions

## Commands

| Command | Permission | Description |
|---|---|---|
| `/rtp` | `zenrtp.use` | Randomly teleport using a profile matching your current world (or `default-profile`). |
| `/rtp <profile\|world>` | `zenrtp.use` | Randomly teleport using a named profile (or target world name). |
| `/rtp cancel` | `zenrtp.cancel` | Cancel your active random teleportation warmup or search. |
| `/rtpo <player> [profile\|world]` | `zenrtp.others` | Administratively randomly teleport another player (preserved legacy alias). |
| `/zenrtp help` | `zenrtp.use` | Display ZenRTP command help. |
| `/zenrtp version` | `zenrtp.admin.version` | Display ZenRTP and ZenLib version info. |
| `/zenrtp reload` | `zenrtp.admin.reload` | Transactional reload of `config.yml`, messages, and economy hooks. |
| `/zenrtp profiles` | `zenrtp.admin.debug` | List configured profiles with world, shape, and radius bounds. |
| `/zenrtp status` | `zenrtp.admin.debug` | Inspect active searches, chunk queue size, active loads, and attempt/failure counters. |
| `/zenrtp teleport <player> [profile]` | `zenrtp.admin.teleport` | Administratively teleport a player (console-safe). |

## Permissions

| Permission | Default | Purpose |
|---|---|---|
| `zenrtp.use` | `true` | Execute `/rtp`. |
| `zenrtp.cancel` | `true` | Execute `/rtp cancel`. |
| `zenrtp.others` | `op` | Execute `/rtpo <player>`. |
| `zenrtp.profile.<name>` | configurable per profile | Optional per-profile access gate via `profiles.<name>.permission`. |
| `zenrtp.bypass.cooldown` | `op` | Bypass profile cooldowns. |
| `zenrtp.bypass.warmup` | `op` | Bypass profile warmup delays. |
| `zenrtp.bypass.cost` | `op` | Bypass currency, hunger, and XP costs. |
| `zenrtp.bypass.world` | `op` | Bypass `world-blacklist` and `world-whitelist`. |
| `zenrtp.bypass.daily` | `op` | Bypass global `daily-limit`. |
| `zenrtp.admin` | `op` | Umbrella admin permission. |
| `zenrtp.admin.reload` | `op` | Reload ZenRTP configuration. |
| `zenrtp.admin.teleport` | `op` | Administratively teleport players. |
| `zenrtp.admin.debug` | `op` | Inspect profiles and runtime diagnostics. |
| `zenrtp.admin.version` | `op` | View plugin version details. |
