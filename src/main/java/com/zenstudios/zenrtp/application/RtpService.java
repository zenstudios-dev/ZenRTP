package com.zenstudios.zenrtp.application;

import com.zenstudios.zenlib.api.ScheduledTask;
import com.zenstudios.zenlib.api.ZenLibApi;
import com.zenstudios.zenlib.api.cooldown.CooldownTracker;
import com.zenstudios.zenlib.api.economy.EconomyProvider;
import com.zenstudios.zenlib.api.economy.EconomyResult;
import com.zenstudios.zenlib.api.message.MessageBundle;
import com.zenstudios.zenlib.api.message.MessagePlaceholder;
import com.zenstudios.zenlib.api.teleport.TeleportState;
import com.zenstudios.zenrtp.api.DestinationValidator;
import com.zenstudios.zenrtp.api.RtpProfileView;
import com.zenstudios.zenrtp.api.ZenRtpApi;
import com.zenstudios.zenrtp.api.event.RandomTeleportCancelEvent;
import com.zenstudios.zenrtp.api.event.RandomTeleportCompleteEvent;
import com.zenstudios.zenrtp.api.event.RandomTeleportDestinationEvent;
import com.zenstudios.zenrtp.api.event.RandomTeleportFailEvent;
import com.zenstudios.zenrtp.api.event.RandomTeleportRequestEvent;
import com.zenstudios.zenrtp.config.ZenRtpConfig;
import com.zenstudios.zenrtp.domain.CandidateCoordinate;
import com.zenstudios.zenrtp.domain.CoordinateGenerator;
import com.zenstudios.zenrtp.domain.CoordinateGenerator.BorderBounds;
import com.zenstudios.zenrtp.domain.DailyLimitLedger;
import com.zenstudios.zenrtp.domain.RtpProfile;
import java.time.Clock;
import java.time.Duration;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Supplier;
import java.util.logging.Level;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.HeightMap;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.WorldBorder;
import org.bukkit.block.Block;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

/**
 * Core Folia-safe random teleportation orchestrator implementing {@link ZenRtpApi}.
 *
 * <p>Uses immutable config snapshots per search, pre-chunk world-border rejection, bounded FIFO
 * deduplicated async chunk loading, region-thread surface/biome/safety checks, explicit timeouts,
 * warmups with cancellation, and fail-closed economy handling with automatic refund on failure.
 */
public final class RtpService implements ZenRtpApi, AutoCloseable {

  private static final class ActiveOperation {
    final UUID playerId;
    final RtpProfile profile;
    final ZenRtpConfig config;
    final CommandSender initiator;
    final long startedNanos;
    final long deadlineMillis;
    final Location origin;
    final AtomicBoolean finished = new AtomicBoolean(false);
    volatile TeleportState state = TeleportState.PREPARING;
    volatile ScheduledTask warmupTask;
    final Set<CompletableFuture<Chunk>> chunkSubs = ConcurrentHashMap.newKeySet();

    ActiveOperation(
        UUID playerId,
        RtpProfile profile,
        ZenRtpConfig config,
        CommandSender initiator,
        long startedNanos,
        long deadlineMillis,
        Location origin) {
      this.playerId = playerId;
      this.profile = profile;
      this.config = config;
      this.initiator = initiator;
      this.startedNanos = startedNanos;
      this.deadlineMillis = deadlineMillis;
      this.origin = origin;
    }

    boolean isLive() {
      return !finished.get();
    }

    boolean finish() {
      if (!finished.compareAndSet(false, true)) {
        return false;
      }
      ScheduledTask wt = warmupTask;
      if (wt != null) {
        wt.cancel();
      }
      for (CompletableFuture<Chunk> sub : chunkSubs) {
        sub.cancel(false);
      }
      chunkSubs.clear();
      return true;
    }
  }

  private final Plugin plugin;
  private final ZenLibApi zenLib;
  private final Supplier<ZenRtpConfig> configSupplier;
  private final MessageBundle messages;
  private final ChunkLoadCoordinator chunks;
  private final CooldownTracker<UUID> cooldowns;
  private final DailyLimitLedger dailyLimits;
  private final Clock clock;

  private final ConcurrentHashMap<UUID, ActiveOperation> active = new ConcurrentHashMap<>();
  private final CopyOnWriteArrayList<DestinationValidator> validators =
      new CopyOnWriteArrayList<>();
  private final AtomicLong totalSearches = new AtomicLong();
  private final AtomicLong totalAttempts = new AtomicLong();
  private final AtomicLong totalFailures = new AtomicLong();
  private final AtomicLong totalCancellations = new AtomicLong();
  private ScheduledTask housekeepingTask;
  private volatile boolean closed;

  public RtpService(
      Plugin plugin,
      ZenLibApi zenLib,
      Supplier<ZenRtpConfig> configSupplier,
      MessageBundle messages,
      ChunkLoadCoordinator chunks,
      Clock clock) {
    this.plugin = Objects.requireNonNull(plugin, "plugin");
    this.zenLib = Objects.requireNonNull(zenLib, "zenLib");
    this.configSupplier = Objects.requireNonNull(configSupplier, "configSupplier");
    this.messages = Objects.requireNonNull(messages, "messages");
    this.chunks = Objects.requireNonNull(chunks, "chunks");
    this.clock = Objects.requireNonNull(clock, "clock");
    this.cooldowns = zenLib.cooldowns().createTracker(clock);
    this.dailyLimits = new DailyLimitLedger(clock);
  }

  public void start() {
    housekeepingTask =
        zenLib
            .scheduler()
            .runAsyncRepeating(
                plugin,
                () -> {
                  cooldowns.pruneExpired();
                  dailyLimits.pruneStale();
                },
                5L,
                5L,
                TimeUnit.MINUTES);
  }

  @Override
  public boolean requestRandomTeleport(Player player, String profileName) {
    return initiate(player, profileName, player, false);
  }

  public boolean initiate(
      Player target, String profileOrWorld, CommandSender initiator, boolean adminOverride) {
    if (closed || !target.isOnline()) {
      return false;
    }
    ZenRtpConfig cfg = configSupplier.get();
    UUID id = target.getUniqueId();
    if (active.containsKey(id)) {
      messages.send(initiator, "teleport-in-progress");
      return false;
    }

    RtpProfile profile = resolveProfile(cfg, profileOrWorld, target.getWorld().getName());
    if (profile == null) {
      messages.send(
          initiator,
          "profile-not-found",
          MessagePlaceholder.unparsed(
              "profile", profileOrWorld == null ? cfg.defaultProfile() : profileOrWorld));
      return false;
    }

    World world = Bukkit.getWorld(profile.targetWorld());
    if (world == null) {
      messages.send(
          initiator,
          "world-not-found",
          MessagePlaceholder.unparsed("world", profile.targetWorld()));
      return false;
    }

    if (!adminOverride) {
      if (!cfg.isWorldAllowed(world.getName()) && !target.hasPermission("zenrtp.bypass.world")) {
        messages.send(initiator, "teleport-world-disabled");
        return false;
      }
      if (!profile.permission().isBlank() && !target.hasPermission(profile.permission())) {
        messages.send(initiator, "no-permission");
        return false;
      }
      if (!target.hasPermission("zenrtp.bypass.cooldown") && cooldowns.isOnCooldown(id)) {
        messages.send(
            initiator,
            "cooldown",
            MessagePlaceholder.number("time", cooldowns.remainingSeconds(id)));
        return false;
      }
      if (!target.hasPermission("zenrtp.bypass.daily")
          && !dailyLimits.canUse(id, cfg.dailyLimit())) {
        messages.send(initiator, "daily-limit-reached");
        return false;
      }
      if (!checkAffordability(target, profile, cfg)) {
        return false;
      }
    }

    RandomTeleportRequestEvent reqEvent =
        new RandomTeleportRequestEvent(
            target, profile.toView(), !zenLib.scheduler().isGlobalTickThread());
    Bukkit.getPluginManager().callEvent(reqEvent);
    if (reqEvent.isCancelled()) {
      return false;
    }

    long deadline = clock.millis() + profile.timeoutSeconds() * 1000L;
    ActiveOperation op =
        new ActiveOperation(
            id, profile, cfg, initiator, System.nanoTime(), deadline, target.getLocation().clone());
    if (active.putIfAbsent(id, op) != null) {
      messages.send(initiator, "teleport-in-progress");
      return false;
    }
    totalSearches.incrementAndGet();

    if (cfg.enableSounds()) {
      zenLib.teleports().playSound(target, cfg.requestSound(), 1.0f, 1.0f);
    }

    int warmup =
        (adminOverride || target.hasPermission("zenrtp.bypass.warmup"))
            ? 0
            : profile.warmupSeconds();
    if (warmup > 0) {
      op.state = TeleportState.WARMING_UP;
      messages.send(target, "teleport-starting");
      showTitle(target, "title-teleporting", "subtitle-teleporting", cfg);
      AtomicInteger remaining = new AtomicInteger(warmup);
      op.warmupTask =
          zenLib
              .scheduler()
              .runEntityRepeating(
                  plugin,
                  target,
                  () -> {
                    if (!op.isLive()) {
                      return;
                    }
                    int left = remaining.decrementAndGet();
                    if (left <= 0) {
                      if (op.warmupTask != null) {
                        op.warmupTask.cancel();
                      }
                      beginSearch(target, world, op, adminOverride);
                    } else if (cfg.actionBarCountdown()) {
                      target.sendActionBar(
                          messages.renderRaw(
                              "teleport-countdown", MessagePlaceholder.number("seconds", left)));
                    } else {
                      messages.send(
                          target, "teleport-countdown", MessagePlaceholder.number("seconds", left));
                    }
                  },
                  () -> cancelOperation(op, "disconnected", false),
                  20L,
                  20L);
    } else {
      beginSearch(target, world, op, adminOverride);
    }
    return true;
  }

  private void beginSearch(Player target, World world, ActiveOperation op, boolean adminOverride) {
    if (!op.isLive()) {
      return;
    }
    op.state = TeleportState.PREPARING;
    BorderBounds border = captureBorderBounds(world);
    attemptSearch(target, world, border, op, 0, adminOverride);
  }

  private void attemptSearch(
      Player target,
      World world,
      BorderBounds border,
      ActiveOperation op,
      int attempt,
      boolean adminOverride) {
    if (!op.isLive()) {
      return;
    }
    if (clock.millis() > op.deadlineMillis || attempt >= op.profile.maxAttempts()) {
      failOperation(
          op, attempt >= op.profile.maxAttempts() ? "attempts-exhausted" : "timeout", null);
      return;
    }

    Optional<CandidateCoordinate> maybeCoord =
        CoordinateGenerator.nextCandidate(op.profile, border, ThreadLocalRandom.current(), 32);
    if (maybeCoord.isEmpty()) {
      failOperation(op, "no-valid-coordinates-in-border", null);
      return;
    }
    CandidateCoordinate coord = maybeCoord.get();
    totalAttempts.incrementAndGet();

    CompletableFuture<Chunk> chunkFuture =
        chunks.load(world, coord.chunkX(), coord.chunkZ(), op.profile.generateChunks());
    op.chunkSubs.add(chunkFuture);
    chunkFuture.whenComplete((chunk, error) -> {
      op.chunkSubs.remove(chunkFuture);
      if (!op.isLive()) {
        return;
      }
      if (error != null || chunk == null) {
        attemptSearch(target, world, border, op, attempt + 1, adminOverride);
        return;
      }
      // Inspect surface, biome, and safety strictly on the candidate's owning region thread!
      zenLib
          .scheduler()
          .runRegion(
              plugin,
              world,
              coord.chunkX(),
              coord.chunkZ(),
              () -> {
                if (!op.isLive()) {
                  return;
                }
                Location safe = evaluateCandidateOnRegion(target, world, coord, op);
                if (safe == null) {
                  attemptSearch(target, world, border, op, attempt + 1, adminOverride);
                  return;
                }
                RandomTeleportDestinationEvent destEvent =
                    new RandomTeleportDestinationEvent(
                        target,
                        op.profile.toView(),
                        safe,
                        !zenLib.scheduler().isGlobalTickThread());
                Bukkit.getPluginManager().callEvent(destEvent);
                if (destEvent.isCancelled()) {
                  attemptSearch(target, world, border, op, attempt + 1, adminOverride);
                  return;
                }
                commitTeleport(target, safe, op, adminOverride);
              });
    });
  }

  private Location evaluateCandidateOnRegion(
      Player player, World world, CandidateCoordinate coord, ActiveOperation op) {
    RtpProfile profile = op.profile;
    ZenRtpConfig cfg = op.config;

    Integer groundY = findSurfaceY(world, profile, coord.x(), coord.z());
    if (groundY == null || groundY < profile.minY() || groundY > profile.maxY()) {
      return null;
    }
    Location loc = new Location(world, coord.x() + 0.5, groundY + 1.0, coord.z() + 0.5);

    if (cfg.spawnRadius() > 0) {
      double minDistSq = (double) cfg.spawnRadius() * cfg.spawnRadius();
      if (loc.distanceSquared(world.getSpawnLocation()) < minDistSq) {
        return null;
      }
    }

    String biomeKey =
        world
            .getBiome(coord.x(), groundY + 1, coord.z())
            .getKey()
            .getKey()
            .toLowerCase(Locale.ROOT);
    if (!profile.allowedBiomes().isEmpty() && !profile.allowedBiomes().contains(biomeKey)) {
      return null;
    }
    if (profile.deniedBiomes().contains(biomeKey)) {
      return null;
    }

    if (profile.safeLocationCheck()
        && !zenLib.teleports().isSafeStandingSpot(loc, cfg.unsafeBlocks(), true)) {
      return null;
    }

    if (world.getEnvironment() == World.Environment.NORMAL && profile.requireSkyVisibility()) {
      int top = world.getHighestBlockYAt(coord.x(), coord.z(), HeightMap.WORLD_SURFACE);
      for (int y = groundY + 2; y <= Math.min(top, world.getMaxHeight() - 1); y++) {
        if (world.getBlockAt(coord.x(), y, coord.z()).getType().isOccluding()) {
          return null;
        }
      }
    }

    RtpProfileView view = profile.toView();
    for (DestinationValidator validator : validators) {
      if (!validator.isAllowed(player, view, loc)) {
        return null;
      }
    }
    return loc;
  }

  private Integer findSurfaceY(World world, RtpProfile profile, int x, int z) {
    if (world.getEnvironment() == World.Environment.NETHER) {
      // Never place players on top of the Nether bedrock roof (Y >= 127).
      int maxSearchY = Math.min(profile.maxY(), 125);
      int minSearchY = Math.max(profile.minY(), world.getMinHeight() + 1);
      for (int y = maxSearchY; y >= minSearchY; y--) {
        Block ground = world.getBlockAt(x, y, z);
        if (ground.getType() == Material.BEDROCK || !ground.isSolid()) {
          continue;
        }
        Block feet = world.getBlockAt(x, y + 1, z);
        Block head = world.getBlockAt(x, y + 2, z);
        if (feet.isPassable() && !feet.isLiquid() && head.isPassable() && !head.isLiquid()) {
          return y;
        }
      }
      return null;
    }
    int highest = world.getHighestBlockYAt(x, z, HeightMap.MOTION_BLOCKING);
    return highest >= world.getMinHeight() ? highest : null;
  }

  private void commitTeleport(
      Player target, Location destination, ActiveOperation op, boolean adminOverride) {
    zenLib
        .scheduler()
        .runEntity(
            plugin,
            target,
            () -> {
              if (!op.isLive()) {
                return;
              }
              if (!adminOverride && !checkAffordability(target, op.profile, op.config)) {
                retireActive(op);
                return;
              }
              op.state = TeleportState.EXECUTING;

              boolean chargedCurrency = false;
              double cost = op.profile.currencyCost();
              if (!adminOverride && cost > 0.0 && shouldCharge(target, op.config)) {
                Optional<EconomyProvider> econ = zenLib.economy().provider();
                if (econ.isEmpty()) {
                  if (op.config.failClosedEconomy()) {
                    messages.send(target, "economy-unavailable");
                    retireActive(op);
                    return;
                  }
                } else {
                  EconomyResult res = econ.get().withdraw(target, cost);
                  if (!res.isSuccess()) {
                    messages.send(
                        target,
                        "insufficient-currency",
                        MessagePlaceholder.unparsed(
                            "amount", String.format(Locale.ROOT, "%.2f", cost)));
                    retireActive(op);
                    return;
                  }
                  chargedCurrency = true;
                }
              }

              final boolean finalCharged = chargedCurrency;
              zenLib
                  .teleports()
                  .teleportAsync(target, destination)
                  .whenComplete((success, error) ->
                      zenLib
                          .scheduler()
                          .runEntity(
                              plugin,
                              target,
                              () -> {
                                if (!retireActive(op)) {
                                  return;
                                }
                                if (error != null || !Boolean.TRUE.equals(success)) {
                                  if (finalCharged && op.config.refundOnFailure()) {
                                    refundCurrency(target.getUniqueId(), cost);
                                  }
                                  failAfterRetire(op, "teleport-failed", error);
                                  return;
                                }
                                if (!adminOverride) {
                                  applyNonCurrencyCosts(target, op.profile, op.config);
                                  if (op.profile.cooldownSeconds() > 0
                                      && !target.hasPermission("zenrtp.bypass.cooldown")) {
                                    cooldowns.start(
                                        target.getUniqueId(),
                                        Duration.ofSeconds(op.profile.cooldownSeconds()));
                                  }
                                  dailyLimits.recordUse(
                                      target.getUniqueId(), op.config.dailyLimit());
                                }
                                applyEffects(target, op.config);
                                long elapsedMs =
                                    TimeUnit.NANOSECONDS.toMillis(
                                        System.nanoTime() - op.startedNanos);
                                messages.send(
                                    target,
                                    "teleport-success",
                                    MessagePlaceholder.number("x", destination.getBlockX()),
                                    MessagePlaceholder.number("y", destination.getBlockY()),
                                    MessagePlaceholder.number("z", destination.getBlockZ()),
                                    MessagePlaceholder.unparsed(
                                        "world", destination.getWorld().getName()),
                                    MessagePlaceholder.number("time", elapsedMs));
                                showTitle(target, "title-success", "subtitle-success", op.config);
                                if (op.config.enableSounds()) {
                                  zenLib
                                      .teleports()
                                      .playSound(target, op.config.teleportSound(), 1.0f, 1.0f);
                                }
                                if (!op.initiator.equals(target)) {
                                  messages.send(
                                      op.initiator,
                                      "teleport-success-other",
                                      MessagePlaceholder.unparsed("player", target.getName()));
                                }
                                Bukkit.getPluginManager()
                                    .callEvent(
                                        new RandomTeleportCompleteEvent(
                                            target,
                                            op.profile.toView(),
                                            destination,
                                            elapsedMs,
                                            !zenLib.scheduler().isGlobalTickThread()));
                              },
                              () -> {
                                if (finalCharged && op.config.refundOnFailure()) {
                                  refundCurrency(target.getUniqueId(), cost);
                                }
                                retireActive(op);
                              }));
            },
            () -> cancelOperation(op, "disconnected", false));
  }

  private void refundCurrency(UUID playerId, double amount) {
    zenLib
        .economy()
        .provider()
        .ifPresent(econ -> {
          EconomyResult res = econ.deposit(Bukkit.getOfflinePlayer(playerId), amount);
          if (!res.isSuccess()) {
            plugin
                .getLogger()
                .severe(
                    "Failed to refund RTP cost "
                        + amount
                        + " to "
                        + playerId
                        + ": "
                        + res.errorMessage());
          }
        });
  }

  @Override
  public boolean cancelTeleport(UUID playerId) {
    ActiveOperation op = active.get(playerId);
    if (op == null || op.state == TeleportState.EXECUTING) {
      return false;
    }
    return cancelOperation(op, "cancelled", true);
  }

  public void handleMovement(Player player, Location to) {
    ActiveOperation op = active.get(player.getUniqueId());
    if (op == null
        || !op.config.cancelOnMove()
        || op.state == TeleportState.EXECUTING
        || !op.origin.getWorld().equals(to.getWorld())) {
      return;
    }
    double tol = op.config.movementTolerance();
    if (op.origin.distanceSquared(to) > tol * tol) {
      cancelOperation(op, "moved", true);
    }
  }

  public void handleDamage(Player player) {
    ActiveOperation op = active.get(player.getUniqueId());
    if (op != null && op.config.cancelOnDamage() && op.state != TeleportState.EXECUTING) {
      cancelOperation(op, "damaged", true);
    }
  }

  public void handleDeath(Player player) {
    ActiveOperation op = active.get(player.getUniqueId());
    if (op != null && op.config.cancelOnDeath() && op.state != TeleportState.EXECUTING) {
      cancelOperation(op, "died", false);
    }
  }

  public void handleQuit(UUID playerId) {
    ActiveOperation op = active.get(playerId);
    if (op != null) {
      cancelOperation(op, "disconnected", false);
    }
  }

  public void handleWorldUnload(String worldName) {
    for (ActiveOperation op : active.values()) {
      if (op.profile.targetWorld().equals(worldName)) {
        cancelOperation(op, "world-unloaded", true);
      }
    }
  }

  @Override
  public boolean isSearching(UUID playerId) {
    return active.containsKey(playerId);
  }

  public String activeProfileName(UUID playerId) {
    ActiveOperation op = active.get(playerId);
    return op != null ? op.profile.name() : "";
  }

  public long cooldownRemainingSeconds(UUID playerId) {
    return cooldowns.remainingSeconds(playerId);
  }

  public int activeSearchCount() {
    return active.size();
  }

  public long totalSearches() {
    return totalSearches.get();
  }

  public long totalAttempts() {
    return totalAttempts.get();
  }

  public long totalFailures() {
    return totalFailures.get();
  }

  public long totalCancellations() {
    return totalCancellations.get();
  }

  @Override
  public Collection<RtpProfileView> getProfiles() {
    return configSupplier.get().profiles().values().stream().map(RtpProfile::toView).toList();
  }

  @Override
  public Optional<RtpProfileView> findProfile(String name) {
    return configSupplier.get().findProfile(name).map(RtpProfile::toView);
  }

  @Override
  public void registerDestinationValidator(DestinationValidator validator) {
    validators.addIfAbsent(Objects.requireNonNull(validator, "validator"));
  }

  @Override
  public void unregisterDestinationValidator(DestinationValidator validator) {
    validators.remove(validator);
  }

  private boolean cancelOperation(ActiveOperation op, String reason, boolean notifyPlayer) {
    if (!retireActive(op)) {
      return false;
    }
    totalCancellations.incrementAndGet();
    if (notifyPlayer) {
      Player player = Bukkit.getPlayer(op.playerId);
      if (player != null) {
        zenLib
            .scheduler()
            .runEntity(
                plugin,
                player,
                () -> {
                  messages.send(player, "teleport-cancelled");
                  showTitle(player, "title-cancelled", "subtitle-cancelled", op.config);
                  if (op.config.enableSounds()) {
                    zenLib.teleports().playSound(player, op.config.cancelSound(), 1.0f, 0.8f);
                  }
                },
                () -> {});
      }
    }
    Bukkit.getPluginManager()
        .callEvent(
            new RandomTeleportCancelEvent(
                op.playerId,
                op.profile.toView(),
                reason,
                !zenLib.scheduler().isGlobalTickThread()));
    return true;
  }

  private void failOperation(ActiveOperation op, String reason, Throwable error) {
    if (!retireActive(op)) {
      return;
    }
    failAfterRetire(op, reason, error);
  }

  private void failAfterRetire(ActiveOperation op, String reason, Throwable error) {
    totalFailures.incrementAndGet();
    if (error != null) {
      plugin.getLogger().log(Level.WARNING, "ZenRTP operation failed (" + reason + ")", error);
    }
    messages.send(op.initiator, "teleport-failed");
    Bukkit.getPluginManager()
        .callEvent(
            new RandomTeleportFailEvent(
                op.playerId,
                op.profile.toView(),
                reason,
                !zenLib.scheduler().isGlobalTickThread()));
  }

  private boolean retireActive(ActiveOperation op) {
    return active.remove(op.playerId, op) && op.finish();
  }

  private RtpProfile resolveProfile(ZenRtpConfig cfg, String profileOrWorld, String currentWorld) {
    if (profileOrWorld != null && !profileOrWorld.isBlank()) {
      Optional<RtpProfile> exact = cfg.findProfile(profileOrWorld);
      if (exact.isPresent()) {
        return exact.get();
      }
      // Match by target world name for backward compatibility with `/rtp <world>`.
      for (RtpProfile p : cfg.profiles().values()) {
        if (p.targetWorld().equalsIgnoreCase(profileOrWorld)) {
          return p;
        }
      }
      return null;
    }
    // Prefer a profile targeting the player's current world if one exists, else default profile.
    for (RtpProfile p : cfg.profiles().values()) {
      if (p.targetWorld().equalsIgnoreCase(currentWorld)) {
        return p;
      }
    }
    return cfg.findProfile(cfg.defaultProfile()).orElse(null);
  }

  private boolean checkAffordability(Player player, RtpProfile profile, ZenRtpConfig cfg) {
    if (!shouldCharge(player, cfg)) {
      return true;
    }
    if (profile.hungerCost() > 0 && player.getFoodLevel() < profile.hungerCost()) {
      messages.send(
          player, "insufficient-hunger", MessagePlaceholder.number("hunger", profile.hungerCost()));
      return false;
    }
    if (profile.xpCost() > 0 && player.getLevel() < profile.xpCost()) {
      messages.send(player, "insufficient-xp", MessagePlaceholder.number("xp", profile.xpCost()));
      return false;
    }
    if (profile.currencyCost() > 0.0) {
      Optional<EconomyProvider> econ = zenLib.economy().provider();
      if (econ.isEmpty()) {
        if (cfg.failClosedEconomy()) {
          messages.send(player, "economy-unavailable");
          return false;
        }
      } else if (!econ.get().has(player, profile.currencyCost())) {
        messages.send(
            player,
            "insufficient-currency",
            MessagePlaceholder.unparsed(
                "amount", String.format(Locale.ROOT, "%.2f", profile.currencyCost())));
        return false;
      }
    }
    return true;
  }

  private boolean shouldCharge(Player player, ZenRtpConfig cfg) {
    return cfg.requireCosts() || !player.hasPermission("zenrtp.bypass.cost");
  }

  private void applyNonCurrencyCosts(Player player, RtpProfile profile, ZenRtpConfig cfg) {
    if (!shouldCharge(player, cfg)) {
      return;
    }
    if (profile.hungerCost() > 0) {
      player.setFoodLevel(Math.max(0, player.getFoodLevel() - profile.hungerCost()));
    }
    if (profile.xpCost() > 0) {
      player.setLevel(Math.max(0, player.getLevel() - profile.xpCost()));
    }
  }

  private void applyEffects(Player player, ZenRtpConfig cfg) {
    if (cfg.blindnessSeconds() > 0) {
      player.addPotionEffect(
          new PotionEffect(
              PotionEffectType.BLINDNESS, cfg.blindnessSeconds() * 20, 0, false, false));
    }
    if (cfg.nauseaSeconds() > 0) {
      player.addPotionEffect(
          new PotionEffect(PotionEffectType.NAUSEA, cfg.nauseaSeconds() * 20, 0, false, false));
    }
    if (cfg.invulnerabilitySeconds() > 0) {
      player.addPotionEffect(
          new PotionEffect(
              PotionEffectType.RESISTANCE, cfg.invulnerabilitySeconds() * 20, 4, false, false));
    }
    if (cfg.fireResistanceSeconds() > 0) {
      player.addPotionEffect(
          new PotionEffect(
              PotionEffectType.FIRE_RESISTANCE, cfg.fireResistanceSeconds() * 20, 0, false, false));
    }
  }

  private void showTitle(Player player, String titleKey, String subtitleKey, ZenRtpConfig cfg) {
    if (!cfg.enableTitles()) {
      return;
    }
    Component title = messages.renderRaw(titleKey);
    Component subtitle = messages.renderRaw(subtitleKey);
    Title.Times times =
        Title.Times.times(
            Duration.ofMillis(cfg.titleFadeInTicks() * 50L),
            Duration.ofMillis(cfg.titleStayTicks() * 50L),
            Duration.ofMillis(cfg.titleFadeOutTicks() * 50L));
    player.showTitle(Title.title(title, subtitle, times));
  }

  private static BorderBounds captureBorderBounds(World world) {
    WorldBorder border = world.getWorldBorder();
    Location center = border.getCenter();
    double half = border.getSize() / 2.0;
    return new BorderBounds(
        center.getX() - half, center.getX() + half, center.getZ() - half, center.getZ() + half);
  }

  @Override
  public void close() {
    closed = true;
    if (housekeepingTask != null) {
      housekeepingTask.cancel();
      housekeepingTask = null;
    }
    for (ActiveOperation op : List.copyOf(active.values())) {
      retireActive(op);
    }
    active.clear();
  }
}
