# Verification results — v1.2.0-alpha.1+mc1.21-26.3

Executed on **2026-10-24**, Linux x86-64.

- Java 21: `clean build check shadowJar` passed; **16 tests**, zero failures.
- Java 25: `clean build check shadowJar -PbuildJava=25` passed; **16 tests**, zero failures.
- Release JAR inspection passed: exact version, all commands, Folia flag, shaded/relocated messaging,
  no bundled server/Vault classes, and 39 plugin classes with Java 21 bytecode (class version 65).
- Final JAR SHA-256: `2da0d195f624576284409b8b95ebc664b835a0349927cc9cc64b5df06db9eee4`.
- **39 startup smoke checks passed**: every downloadable Paper/Purpur/Folia combination in the
  discovered range (37), plus locally built Spigot 1.21.1 and 26.3.
- Final source was rechecked on Paper 1.21 and all four 26.3 server implementations. Earlier matrix
  entries retain the exact plugin hash used at their checkpoint; see the machine-readable record.

## Exact server builds

`PASS` means startup, enable, console commands, reload, and clean shutdown. It does not imply that
player scenarios or a Vault provider were tested on that particular server version.

| Minecraft | Paper | Purpur | Spigot | Folia |
| --- | --- | --- | --- | --- |
| 1.21 | PASS #130 | PASS #2284 | Unverified (metadata #4344) | Unavailable |
| 1.21.1 | PASS #133 | PASS #2329 | PASS #4344 | Unavailable |
| 1.21.2 | Unavailable | Unavailable | Unverified (metadata #4398) | Unavailable |
| 1.21.3 | PASS #83 | PASS #2358 | Unverified (metadata #4398) | Unavailable |
| 1.21.4 | PASS #232 | PASS #2416 | Unverified (metadata #4458) | PASS #6 |
| 1.21.5 | PASS #114 | PASS #2450 | Unverified (metadata #4504) | PASS #12 |
| 1.21.6 | PASS #48 | PASS #2465 | Unverified (metadata #4518) | PASS #6 |
| 1.21.7 | PASS #32 | PASS #2477 | Unverified (metadata #4534) | Unavailable |
| 1.21.8 | PASS #60 | PASS #2497 | Unverified (metadata #4534) | PASS #6 |
| 1.21.9 | PASS #59 | PASS #2505 | Unverified (metadata #4570) | Unavailable |
| 1.21.10 | PASS #130 | PASS #2535 | Unverified (metadata #4570) | Unavailable |
| 1.21.11 | PASS #132 | PASS #2568 | Unverified (metadata #4598) | PASS #14 |
| 26.1 | Unavailable | Unavailable | Unverified (metadata #4632) | Unavailable |
| 26.1.1 | PASS #29 | Unavailable | Unverified (metadata #4632) | Unavailable |
| 26.1.2 | PASS #74 | PASS #2592 | Unverified (metadata #4632) | PASS #8 |
| 26.2 | PASS #134 | PASS #2633 | Unverified (metadata #4648) | PASS #7 |
| 26.3 | PASS #222 | PASS #2654 | PASS #4663 | PASS #5 |

## Player acceptance

Two actual protocol clients passed the scripted acceptance flow on **Folia 1.21.4 build 6** and
**Spigot 1.21.1 metadata build 4344** using the final source and the JAR hash recorded above:
self RTP to an explicit world, titles/sounds/effects, exactly one XP charge per teleport, nearby-player
avoidance, a distant player using `/rtpo`, Nether/End transfers, reload, movement cancellation, and
disconnect cleanup. The clients confirmed teleports and received the success messages.

The protocol library emitted partial-read warnings for unrelated slot data on Spigot 1.21.1;
the asserted gameplay/XP scenarios completed successfully. Its supported-version list ended at 26.1,
so **26.3 player flows are unverified**. Startup/console checks on 26.3 did pass on all four servers.

## Remaining coverage

- Fifteen other Spigot release entries were discovered but not built/tested. BuildTools aliases may
  resolve to later patches; `--rev 1.21` produced 1.21.1 and was recorded only as a 1.21.1 pass.
- Fourteen combinations had no published distribution in the official catalogs.
- Vault/economy-provider behavior was not exercised with a live provider. Core operation without
  Vault or PlaceholderAPI was exercised. Folia installations need Folia-compatible integrations.
- Additional acceptance cases are listed in [COMPATIBILITY.md](COMPATIBILITY.md).

See [runtime-matrix.json](runtime-matrix.json) for every pinned build, source URL, server/plugin SHA-256,
per-case state, player results, and session log paths. [runtime-evidence.log](runtime-evidence.log)
preserves concise console evidence. Full temporary logs are session-local; rerun the supplied harness
to reproduce them. The test suite covers the remaining concurrency and failure cases with mocks;
these do not substitute for testing every player flow on every server version.
