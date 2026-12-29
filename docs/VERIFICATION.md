# Native Paper verification — v1.2.0-alpha.1+mc1.21-26.3

Executed on **2026-10-24**, Linux x86-64.

- **Java 21:** clean `build check shadowJar` passed; **65 unit tests**, zero failures/errors.
- **Java 25:** clean `build check shadowJar -PbuildJava=25` passed; **65 unit tests**, zero failures/errors.
- **JAR inspection passed:** only `paper-plugin.yml`, exact version, Folia flag, no bundled server/Vault/
  Adventure libraries, and 47 plugin classes with Java 21 bytecode (class version 65).
- Release JAR: **104,675 bytes**, SHA-256 `a47280c375676ed86974106d844e8559f333e339874d66e3f95edbbed5f7bcb7`.
- **All 37 available Paper/Purpur/Folia combinations passed** startup, enable, console commands, reload,
  and clean shutdown. Fourteen version/server combinations had no published build in the pinned catalogs.
- The final JAR was additionally smoke-tested on Paper 1.21, Folia 1.21.4, and all three 26.3 server
  implementations. Other matrix entries retain the exact tested checkpoint hash; they are not relabeled.

Spigot/CraftBukkit are unsupported. Earlier results are retained only under [history/spigot-era](history/spigot-era/README.md).

## Title reproduction and real-player checks

The earlier JAR sent pending-title timings of **10 fade-in + 40 stay + 10 fade-out ticks**: three seconds
in total. During a four-second countdown, the reproduction observed an expired title after 3.122 seconds
while the request was still pending. The native Paper JAR sends a held stay of **1,728,000 ticks**, then
explicitly replaces or clears the title on terminal transitions. The same reproduction remained active
after 3.118 seconds. Raw timing evidence is in [title-reproduction.json](title-reproduction.json).

This confirms the early-expiry defect; it does not establish every possible cause of a user's missing
titles. Native Adventure delivery replaces the former bridge, and cached/default message handling covers
older message files without overwriting custom or blank titles.

**Final-JAR player suites passed on Paper 1.21 build 130 and Folia 1.21.4 build 6**, with two actual
protocol clients: self RTP, a distant sender using `/rtpo`, Nether/End transfers, sounds/effects, exactly
one XP charge, nearby-player avoidance, reload, movement cancellation, and disconnect cleanup. Tests
assert decoded pending/success/cancellation title text, subtitles, timing packets, explicit clears, and
held visibility through the countdown. Their final artifact hashes match the release above; decoded
title packet evidence is embedded in [runtime-matrix.json](runtime-matrix.json).

The player harness also exposed and verified a migration fix for Bukkit Sound's enum/interface change:
native Paper plugins now use stable Adventure keys and Keyed registry access instead of `Sound.valueOf`.

## Performance measurement

On Paper 1.21 build 130, using the same prepared flat world and configuration, ten warmup requests and
twenty measured requests per phase produced:

| Warm-chunk command-to-success latency | Earlier implementation | Native Paper checkpoint |
| --- | ---: | ---: |
| Median | 302.17 ms | 100.52 ms |
| p95 | 307.38 ms | 101.62 ms |

This is roughly a **67% lower median** in this local sample, consistent with eliminating unnecessary
scheduler hops. It is not a cold-generation, TPS, or high-population result. Destinations were randomized
within the same ring, response polling used 25 ms intervals, and other validation workloads shared the
machine. Exact checkpoint hashes, samples, and settings are in [performance.json](performance.json).

Controlled-future tests independently verify bounded concurrent preloads, FIFO admission, deduplication
across concurrent callers, cancellation without disrupting shared loads, permit recovery, queue capacity,
and shutdown. No background location pool or persistent destination cache was introduced.

## Exact server builds

`PASS` below means the startup/console smoke test, not every player flow or third-party integration.

| Minecraft | Paper | Purpur | Folia |
| --- | --- | --- | --- |
| 1.21 | PASS #130 | PASS #2284 | unavailable |
| 1.21.1 | PASS #133 | PASS #2329 | unavailable |
| 1.21.2 | unavailable | unavailable | unavailable |
| 1.21.3 | PASS #83 | PASS #2358 | unavailable |
| 1.21.4 | PASS #232 | PASS #2416 | PASS #6 |
| 1.21.5 | PASS #114 | PASS #2450 | PASS #12 |
| 1.21.6 | PASS #48 | PASS #2465 | PASS #6 |
| 1.21.7 | PASS #32 | PASS #2477 | unavailable |
| 1.21.8 | PASS #60 | PASS #2497 | PASS #6 |
| 1.21.9 | PASS #59 | PASS #2505 | unavailable |
| 1.21.10 | PASS #130 | PASS #2535 | unavailable |
| 1.21.11 | PASS #132 | PASS #2568 | PASS #14 |
| 26.1 | unavailable | unavailable | unavailable |
| 26.1.1 | PASS #29 | unavailable | unavailable |
| 26.1.2 | PASS #74 | PASS #2592 | PASS #8 |
| 26.2 | PASS #134 | PASS #2633 | PASS #7 |
| 26.3 | PASS #222 | PASS #2654 | PASS #5 |

## Limits and reproduction

- The protocol client supports versions through 26.1, so **26.3 player flows remain unverified**;
  native plugin startup/commands/reload/shutdown passed there on all three server implementations.
- Paper 1.21's protocol client logs partial-read warnings for unrelated slot data. The asserted player,
  XP, and title scenarios completed. These warnings are not reported as plugin exceptions.
- Live Vault/economy providers, other plugins cancelling teleports, custom resource packs, and all
  player paths on every supported release need separate integration acceptance. Core operation without
  optional dependencies was tested. Existing missing-provider currency policy remains unchanged.
- [runtime-evidence.log](runtime-evidence.log) preserves concise console evidence; full logs and build
  reports are session-local. Use the supplied [harness instructions](COMPATIBILITY.md) to reproduce them.
- Old Spigot-compatible evidence is historical only. Future releases after 26.3 are outside this range.
