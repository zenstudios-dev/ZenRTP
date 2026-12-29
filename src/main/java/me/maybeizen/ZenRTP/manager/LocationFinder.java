package me.maybeizen.ZenRTP.manager;

import java.util.ArrayList;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.BooleanSupplier;
import java.util.logging.Logger;
import java.util.random.RandomGenerator;
import me.maybeizen.ZenRTP.config.ConfigManager;
import me.maybeizen.ZenRTP.util.Platform;
import org.bukkit.*;
import org.bukkit.block.Block;

/**
 * On-demand searches hold no location cache; block inspection always runs on the candidate's
 * region.
 */
public final class LocationFinder {
  private record Rules(
      String world,
      int minDistance,
      int maxDistance,
      int centerX,
      int centerZ,
      int minY,
      int maxY,
      boolean sky,
      int attempts,
      int preloadRadius,
      boolean safety,
      int spawnRadius,
      boolean avoidPlayers,
      int avoidRadius,
      Set<Material> unsafe,
      boolean debug) {
    Rules(World world, ConfigManager settings) {
      this(
          world.getName(),
          settings.getMinDistance(world.getName()),
          settings.getMaxDistance(world.getName()),
          settings.getCenterX(),
          settings.getCenterZ(),
          Math.max(world.getMinHeight(), settings.getMinY(world.getName())),
          Math.min(world.getMaxHeight() - 3, settings.getMaxY(world.getName())),
          world.getEnvironment() == World.Environment.NORMAL
              && settings.getRequireSkyVisibility(world.getName()),
          settings.getMaxAttempts(),
          settings.isPreloadChunks() ? settings.getPreloadRadius() : 0,
          settings.isSafeLocationCheck(),
          settings.getSpawnRadius(),
          settings.isAvoidNearPlayers(),
          settings.getAvoidPlayerRadius(),
          settings.getUnsafeBlocks(),
          settings.isDebug());
    }
  }

  private enum Rejection {
    HEIGHT,
    BORDER,
    GROUND,
    FEET,
    HEAD,
    HAZARD,
    SKY,
    SPAWN,
    PLAYER
  }

  private final Platform platform;
  private final ChunkLoader chunks;
  private final PlayerLocations players;
  private final Logger logger;
  private final RandomGenerator random;

  public LocationFinder(
      Platform platform, ChunkLoader chunks, PlayerLocations players, Logger logger) {
    this(platform, chunks, players, logger, ThreadLocalRandom.current());
  }

  LocationFinder(
      Platform platform,
      ChunkLoader chunks,
      PlayerLocations players,
      Logger logger,
      RandomGenerator random) {
    this.platform = platform;
    this.chunks = chunks;
    this.players = players;
    this.logger = logger;
    this.random = random;
  }

  public CompletableFuture<Location> findSafeLocation(
      World world, String name, BooleanSupplier active, ConfigManager settings) {
    Rules rules = new Rules(world, settings);
    CompletableFuture<Location> result = new CompletableFuture<>();
    Set<CompletableFuture<Chunk>> subscriptions = ConcurrentHashMap.newKeySet();
    BooleanSupplier live = () -> !result.isDone() && active.getAsBoolean();
    result.whenComplete((location, error) -> subscriptions.forEach(future -> future.cancel(false)));
    try {
      attempt(world, name, rules, 0, live, subscriptions)
          .whenComplete(
              (location, error) -> {
                if (error == null) result.complete(location);
                else result.completeExceptionally(error);
              });
    } catch (RuntimeException error) {
      result.completeExceptionally(error);
    }
    return result;
  }

  private CompletableFuture<Chunk> load(
      World world,
      int x,
      int z,
      BooleanSupplier live,
      Set<CompletableFuture<Chunk>> subscriptions) {
    if (!live.getAsBoolean())
      return CompletableFuture.failedFuture(new java.util.concurrent.CancellationException());
    CompletableFuture<Chunk> future = chunks.load(world, x, z);
    subscriptions.add(future);
    future.whenComplete((chunk, error) -> subscriptions.remove(future));
    // Cover cancellation between the active check and subscription registration.
    if (!live.getAsBoolean()) future.cancel(false);
    return future;
  }

  private CompletableFuture<Location> attempt(
      World world,
      String name,
      Rules rules,
      int attempt,
      BooleanSupplier live,
      Set<CompletableFuture<Chunk>> subscriptions) {
    if (!live.getAsBoolean() || attempt >= rules.attempts || rules.minY > rules.maxY)
      return CompletableFuture.completedFuture(null);
    double angle = random.nextDouble() * Math.PI * 2;
    double distance =
        rules.minDistance + random.nextDouble() * (rules.maxDistance - rules.minDistance);
    long xLong = (long) rules.centerX + (long) (Math.cos(angle) * distance);
    long zLong = (long) rules.centerZ + (long) (Math.sin(angle) * distance);
    if (Math.abs(xLong) > 29999983 || Math.abs(zLong) > 29999983)
      return CompletableFuture.failedFuture(
          new IllegalArgumentException("RTP coordinates exceed Minecraft world bounds"));
    int x = (int) xLong, z = (int) zLong;
    return load(world, x >> 4, z >> 4, live, subscriptions)
        .thenCompose(
            ignored ->
                platform.region(
                    world,
                    x >> 4,
                    z >> 4,
                    () -> {
                      if (!live.getAsBoolean()) return null;
                      Integer ground = surface(world, rules, x, z);
                      if (ground == null) return null;
                      Location location = new Location(world, x + .5, ground + 1, z + .5);
                      Rejection rejection = evaluate(world, rules, location);
                      if (rules.debug)
                        logger.info(
                            "[ZenRTP Debug] Player="
                                + name
                                + " world="
                                + rules.world
                                + " attempt="
                                + (attempt + 1)
                                + " result="
                                + (rejection == null ? "accepted" : rejection));
                      return rejection == null ? location : null;
                    }))
        .thenCompose(
            location -> {
              if (!live.getAsBoolean()) return CompletableFuture.completedFuture(null);
              if (location == null)
                return attempt(world, name, rules, attempt + 1, live, subscriptions);
              if (rules.preloadRadius == 0) return CompletableFuture.completedFuture(location);
              return preload(world, x >> 4, z >> 4, rules.preloadRadius, live, subscriptions)
                  .thenCompose(
                      ignored ->
                          platform.region(
                              world,
                              x >> 4,
                              z >> 4,
                              () ->
                                  live.getAsBoolean() && evaluate(world, rules, location) == null
                                      ? location
                                      : null))
                  .thenCompose(
                      checked ->
                          checked != null || !live.getAsBoolean()
                              ? CompletableFuture.completedFuture(checked)
                              : attempt(world, name, rules, attempt + 1, live, subscriptions));
            });
  }

  private Integer surface(World world, Rules rules, int x, int z) {
    if (world.getEnvironment() != World.Environment.NETHER)
      return world.getHighestBlockYAt(x, z, HeightMap.MOTION_BLOCKING);
    for (int y = Math.min(rules.maxY, 126); y >= rules.minY; y--) {
      Block ground = world.getBlockAt(x, y, z);
      if (ground.getType() == Material.BEDROCK || !ground.getType().isSolid()) continue;
      if (world.getBlockAt(x, y + 1, z).getType().isAir()
          && world.getBlockAt(x, y + 2, z).getType().isAir()) return y;
    }
    return null;
  }

  private Rejection evaluate(World world, Rules rules, Location at) {
    int groundY = at.getBlockY() - 1;
    if (groundY < rules.minY || groundY > rules.maxY) return Rejection.HEIGHT;
    if (!world.getWorldBorder().isInside(at)) return Rejection.BORDER;
    if (rules.safety) {
      Block feet = at.getBlock(),
          ground = feet.getRelative(0, -1, 0),
          head = feet.getRelative(0, 1, 0);
      if (rules.unsafe.contains(feet.getType())
          || rules.unsafe.contains(ground.getType())
          || rules.unsafe.contains(head.getType())) return Rejection.HAZARD;
      if (!ground.getType().isSolid()) return Rejection.GROUND;
      if (!feet.getType().isAir()) return Rejection.FEET;
      if (!head.getType().isAir()) return Rejection.HEAD;
    }
    if (rules.sky) {
      // Heightmap skips the empty air above the last non-air block without weakening the occlusion
      // check.
      int highest =
          world.getHighestBlockYAt(at.getBlockX(), at.getBlockZ(), HeightMap.WORLD_SURFACE);
      for (int y = at.getBlockY() + 1; y <= Math.min(highest, world.getMaxHeight() - 1); y++)
        if (world.getBlockAt(at.getBlockX(), y, at.getBlockZ()).getType().isOccluding())
          return Rejection.SKY;
    }
    if (rules.spawnRadius > 0
        && at.distanceSquared(world.getSpawnLocation())
            < (double) rules.spawnRadius * rules.spawnRadius) return Rejection.SPAWN;
    if (rules.avoidPlayers && players.nearby(at, rules.avoidRadius) != null)
      return Rejection.PLAYER;
    return null;
  }

  CompletableFuture<Void> preload(
      World world,
      int x,
      int z,
      int radius,
      BooleanSupplier live,
      Set<CompletableFuture<Chunk>> subscriptions) {
    var futures = new ArrayList<CompletableFuture<Chunk>>();
    for (int dx = -radius; dx <= radius; dx++)
      for (int dz = -radius; dz <= radius; dz++) {
        if (dx == 0 && dz == 0) continue;
        if (!live.getAsBoolean()) break;
        futures.add(load(world, x + dx, z + dz, live, subscriptions));
      }
    return CompletableFuture.allOf(futures.toArray(CompletableFuture[]::new));
  }
}
