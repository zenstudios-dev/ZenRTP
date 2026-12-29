# ZenRTP Developer API

ZenRTP exposes `com.zenstudios.zenrtp.api.ZenRtpApi` via Bukkit's `ServicesManager` and ZenLib's `ServiceRegistry`.

## Lookup & Custom Destination Validators

```java
ZenRtpApi rtp = Bukkit.getServicesManager().load(ZenRtpApi.class);
if (rtp != null) {
  // Register a region-thread destination validator (e.g., claim/protection integration)
  DestinationValidator claimCheck = (player, profile, location) -> !isProtectedClaim(location);
  rtp.registerDestinationValidator(claimCheck);
}
```

> **Thread safety:** `DestinationValidator#isAllowed` is always invoked on the destination chunk's owning region thread, making it safe to inspect nearby blocks or Folia-compatible region services without blocking.

## Public Operations

- `requestRandomTeleport(Player player, String profileName)`
- `cancelTeleport(UUID playerId)`
- `isSearching(UUID playerId)`
- `getProfiles()` / `findProfile(String name)` (immutable `RtpProfileView` records)
- `registerDestinationValidator(DestinationValidator)` / `unregisterDestinationValidator(DestinationValidator)`

## Lifecycle Events (`com.zenstudios.zenrtp.api.event`)

- `RandomTeleportRequestEvent` (cancellable)
- `RandomTeleportDestinationEvent` (cancellable — cancelling retries another candidate)
- `RandomTeleportCompleteEvent`
- `RandomTeleportCancelEvent`
- `RandomTeleportFailEvent`
