# Native Paper compatibility and architecture

ZenRTP **v1.2.0-alpha.1+mc1.21-26.3** targets released Minecraft versions **1.21–26.3** on
**Paper, Purpur, and Folia** wherever distributions exist. It ships only `paper-plugin.yml` and
registers commands through Paper's lifecycle command registrar. Spigot/CraftBukkit are unsupported.
Java 21 is required for the 1.21.x servers; 26.x servers require Java 25. The plugin emits Java 21 bytecode.

## Services and ownership

The plugin constructs and closes its services. `Platform` wraps typed Paper schedulers and ownership
checks; there is no reflective server detection or synchronous fallback. Entity mutations belong to
the player's scheduler, destination blocks to their region, and administrative work to the global scheduler.
Already-owned entity callbacks execute directly without an extra tick. Expired cooldown/daily caches are pruned every five minutes on Paper's async scheduler. Region searches deliberately yield
between attempts, preventing deep synchronous future recursion. Scheduler shutdown fails outstanding
region futures rather than leaving them unresolved.

`RTPRequest` owns state transitions, the immutable settings view, countdown task, and cancellable search.
`RTPManager` coordinates eligibility, search, teleport submission, and terminal outcomes. Cancellation or
retirement removes the exact request before cancelling its search, so callbacks cannot affect a replacement.
Once teleportation is committed, its movement event cannot cancel it. Terminal success applies effects,
costs, and limits once. External economy failures are logged; this release does not redesign economy transactions.

Native titles are associated with request tokens. A pending title has a long stay and no refresh loop;
success/cancellation replaces it using configured timings, while failure clears it. Disconnect discards
its state. Disable clears retained title packets before closing services; no world state is accessed for
that final connection-only operation. User title flags and blank strings remain effective.

Configuration snapshots are immutable records and collections. Searches resolve per-world settings once.
Message reload merges bundled defaults under custom values and caches parsed Adventure components.
Placeholder replacement uses literal components instead of reparsing untrusted text as formatting.

## Chunk loading and performance

`ChunkLoader` coalesces only **in-flight** loads by world UUID and chunk coordinates. It has a FIFO queue
of at most **4096 distinct pending chunks** and a plugin-wide concurrency budget configured by
`max-concurrent-chunk-loads` (default **4**, clamped to **1–32**). Queue saturation fails the request cleanly.
A lower budget on reload lets existing loads finish before dispatching more work.

Each search owns independent subscriptions. Cancelling one search removes its queued demand while a
native load needed by another search continues. Shutdown fails subscribers and drops queued work;
already dispatched server futures are not forcibly cancelled. Completed destinations/chunks are not cached.

Neighbor preloads start concurrently within that budget and skip the loaded center chunk. Safety is
revalidated after preloading. Without neighboring preloads, an unnecessary second region hop is avoided.
Sky checks use the surface heightmap to skip empty space, retaining exact occlusion checks beneath it.
Player snapshots are grouped by world and rotation-only events do not produce updates. Debug strings
are constructed only when debug logging is enabled.

The legacy `asynchronous-chunk-loading` key remains accepted but does not enable synchronous loading.
Sound names accept the old uppercase aliases and native namespaced keys; playback uses Adventure keys,
avoiding binary dependence on Bukkit Sound's enum/interface representation.

## Build and unit checks

```bash
./gradlew clean build check shadowJar --no-daemon
python3 scripts/verify_jar.py
JAVA_HOME=/path/to/jdk25 ./gradlew clean build check shadowJar --no-daemon -PbuildJava=25
```

CI runs both JDKs. JAR inspection requires Paper metadata, rejects `plugin.yml` and bundled server,
Vault, or Adventure classes, and checks the bytecode level. Unit tests use controlled futures, injected
randomness/clock, and mocked scheduler boundaries to cover lifecycle races, chunk budgets, title behavior,
configuration and message reloads, safety, command permissions, and limits. Vault is absent from the unit
runtime and optional integration class loading remains isolated.

## Reproducible server and player checks

```bash
# Query official release catalogs and pin exact builds/checksums.
python3 scripts/runtime_matrix.py
# Omit selectors after --run to test every available supported combination.
python3 scripts/runtime_matrix.py --run paper@1.21 folia@26.3 --accept-eula \
  --java21 /path/to/jdk21/bin/java --java25 /path/to/jdk25/bin/java
```

The matrix uses Mojang's release manifest, PaperMC's v3 service, and Purpur's v2 API. Unavailable releases
and catalog failures are distinct from passes. `--refresh` resolves new builds; otherwise the manifest
retains pinned downloads. The isolated servers bind to loopback, disable metrics, and test startup,
console commands, reload, and shutdown. `--accept-eula` acknowledges the [Minecraft EULA](https://aka.ms/MinecraftEULA).

```bash
npm install --prefix /tmp/zenrtp-bots minecraft-protocol
NODE_PATH=/tmp/zenrtp-bots/node_modules node scripts/runtime_players.cjs \
  /absolute/path/to/disposable-server /path/to/java 1.21.4 25589
```

Use the player script only on disposable servers: it rewrites the test configuration and operators,
XP, and positions. It decodes title/subtitle contents, checks timing packets and cancellation replacement,
and exercises two clients across regions and worlds. Unsupported client protocols remain unverified.
`ZENRTP_BENCHMARK=1` runs ten warmup and twenty measured warm-chunk RTP requests. `ZENRTP_TITLE_REPRO=1`
checks whether the pending title expires during a four-second countdown. Results are saved beside logs.

Live economy integrations, other plugins that cancel teleport events, customized resource packs, and
all player flows on each server release require separate acceptance. Current measurements and exact
coverage are in [VERIFICATION.md](VERIFICATION.md). Pre-migration Spigot results under `history/` are
historical evidence, not support claims for the native Paper release.
