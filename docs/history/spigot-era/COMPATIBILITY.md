# Compatibility and verification

Release: **v1.2.0-alpha.1+mc1.21-26.3**. Target range: released Minecraft Java editions
from 1.21 through 26.3 on Paper, Purpur, Spigot, and Folia, wherever a server build exists.
Later releases and development snapshots are outside this release's verified range.

The plugin compiles against Spigot 1.21 and emits Java 21 bytecode. The Minecraft server determines
the runtime requirement: Java 21 for 1.21.x, Java 25 for 26.x. Optional Paper/Folia methods are
resolved through public interfaces at runtime. The release JAR shades and relocates Adventure.

## Build checks

```bash
./gradlew clean build check shadowJar --no-daemon
python3 scripts/verify_jar.py
JAVA_HOME=/path/to/jdk25 ./gradlew clean build check shadowJar --no-daemon -PbuildJava=25
python3 scripts/verify_jar.py
```

The regression suite covers command permission denial; Bukkit scheduler routing and offline retirement;
reflection through public scheduler interfaces; cancelled/replaced requests; disconnect/disable cleanup;
failed futures; full countdown duration; committed teleport movement; exactly-once costs and limits;
border rejection and region-owned destination reads; reload snapshots and bounds; cross-world player
avoidance snapshots; and MiniMessage/legacy text. Vault is deliberately absent from the test runtime,
verifying that core classes load without the optional API.

## Reproducible runtime matrix

```bash
# Discover every official release in range; pin each available server build and download checksum.
python3 scripts/runtime_matrix.py
# Run a selected case, or omit selectors after --run to run every available case.
python3 scripts/runtime_matrix.py --run paper@1.21 folia@26.3 \
  --accept-eula --java21 /path/to/jdk21/bin/java --java25 /path/to/jdk25/bin/java
```

Discovery uses Mojang's release manifest, PaperMC's v3 download service, Purpur's v2 API, and Spigot's
version metadata. Missing releases are recorded as unavailable, not passed. Discovery/network errors
are distinct from unavailable releases. Reuse the generated `matrix.json` to retain pinned build IDs;
`--refresh` resolves the catalogs again. Raw logs and server/plugin SHA-256 checksums accompany results.

Each case runs on loopback only, uses an isolated directory, disables metrics, and checks startup,
plugin enable, command registration/console handling, `/zenrtp reload`, and shutdown. This is a startup
smoke test; it does not establish player teleport behavior or third-party integration compatibility.
`--accept-eula` acknowledges the [Minecraft EULA](https://aka.ms/MinecraftEULA) before starting servers.

Spigot does not offer a public prebuilt download through these APIs. Build it locally with official
BuildTools, then supply the resulting directory:

```bash
# Run in an isolated directory with the server's required JDK.
java -jar BuildTools.jar --rev 1.21.1 --compile SPIGOT --output-dir /tmp/zenrtp-spigot
python3 scripts/runtime_matrix.py --run spigot@1.21.1 --spigot-dir /tmp/zenrtp-spigot --accept-eula
```

BuildTools version aliases can point to a later patch release: `--rev 1.21` currently builds 1.21.1.
A later patch JAR must not be relabeled as proof of an earlier version's runtime compatibility.

## Player acceptance

For a server prepared by the matrix harness, a second script connects two offline test clients:

```bash
npm install --prefix /tmp/zenrtp-bots minecraft-protocol
NODE_PATH=/tmp/zenrtp-bots/node_modules node scripts/runtime_players.cjs \
  /absolute/path/to/isolated-server /path/to/java 1.21.4
```

Use this **only on disposable test servers**: it changes the test config, operators, flight setting,
XP, and player positions. It checks self RTP, a distant sender using `/rtpo`, cross-world Nether/End
transfers, titles/sounds/effects, XP charges, nearby-player avoidance, reload, movement cancellation,
and disconnect cleanup. The optional fourth argument overrides the loopback port (default 25589).
Protocol support depends on the client library; unsupported protocols remain unverified.

Additional acceptance on real server installations should cover non-op permissions and tab completion,
cooldown/daily limits and bypasses, insufficient hunger/XP/currency, teleport event cancellation by
another plugin, small moving world borders, worlds with no valid destination, disabled chunk preloading,
and MiniMessage gradients/hover/click formatting. Vault/economy integration requires a real provider;
on Folia, both Vault and that provider must support calls from player regions. No generic scheduler
adapter can make an incompatible third-party plugin safe.

Exact execution results are recorded in [verification results](VERIFICATION.md) and the accompanying
machine-readable runtime matrix. A successful startup is reported separately from player acceptance.
