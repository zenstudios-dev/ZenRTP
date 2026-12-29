package me.maybeizen.ZenRTP.manager;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.function.LongSupplier;
import java.util.logging.Level;
import java.util.logging.Logger;
import me.maybeizen.ZenRTP.config.ConfigManager;
import me.maybeizen.ZenRTP.config.MessageManager;
import me.maybeizen.ZenRTP.util.Platform;
import me.maybeizen.ZenRTP.util.VersionAdapter;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

/**
 * Coordinates request services. Player mutations and terminal presentation belong to the entity
 * owner.
 */
public final class RTPManager {
  private final Platform platform;
  private final ConfigManager config;
  private final MessageManager messages;
  private final CooldownManager cooldown;
  private final CostManager costs;
  private final LocationFinder finder;
  private final TeleportExecutor teleporter;
  private final TitleManager titles;
  private final Logger logger;
  private final LongSupplier nanoTime;
  private final Map<UUID, RTPRequest> pending = new ConcurrentHashMap<>();
  private volatile boolean stopped;

  public RTPManager(
      Platform platform,
      ConfigManager config,
      MessageManager messages,
      CooldownManager cooldown,
      CostManager costs,
      LocationFinder finder,
      TeleportExecutor teleporter,
      TitleManager titles,
      Logger logger) {
    this(
        platform,
        config,
        messages,
        cooldown,
        costs,
        finder,
        teleporter,
        titles,
        logger,
        System::nanoTime);
  }

  RTPManager(
      Platform platform,
      ConfigManager config,
      MessageManager messages,
      CooldownManager cooldown,
      CostManager costs,
      LocationFinder finder,
      TeleportExecutor teleporter,
      TitleManager titles,
      Logger logger,
      LongSupplier nanoTime) {
    this.platform = platform;
    this.config = config;
    this.messages = messages;
    this.cooldown = cooldown;
    this.costs = costs;
    this.finder = finder;
    this.teleporter = teleporter;
    this.titles = titles;
    this.logger = logger;
    this.nanoTime = nanoTime;
  }

  public void initiateRTP(Player target, World world, CommandSender sender) {
    if (stopped || !target.isOnline()) return;
    ConfigManager settings = config.snapshot();
    UUID id = target.getUniqueId();
    if (pending.containsKey(id)) {
      messages.send(sender, "teleport-in-progress");
      return;
    }
    if (!settings.isWorldAllowed(world.getName())) {
      messages.send(sender, "teleport-world-disabled");
      return;
    }
    if (!target.hasPermission("zenrtp.rtp." + world.getName())) {
      messages.send(sender, "no-world-permission");
      return;
    }
    if (!target.hasPermission("zenrtp.bypass.cooldown") && cooldown.isOnCooldown(id)) {
      messages.send(sender, "cooldown", Map.of("time", "" + cooldown.getRemainingSeconds(id)));
      return;
    }
    if (!target.hasPermission("zenrtp.bypass.daily")
        && !cooldown.canUseDaily(id, settings.getDailyLimit())) {
      messages.send(sender, "daily-limit-reached");
      return;
    }
    var cost = costs.canAfford(target, settings);
    if (cost != CostManager.CostResult.SUCCESS) {
      costFailure(sender, cost, settings);
      return;
    }
    RTPRequest request = new RTPRequest(target, world, sender, settings, nanoTime.getAsLong());
    if (pending.putIfAbsent(id, request) != null) {
      messages.send(sender, "teleport-in-progress");
      return;
    }
    try {
      int delay = settings.getTeleportDelay();
      if (delay > 0) {
        if (sender.equals(target)) messages.send(sender, "teleport-starting");
        else messages.send(sender, "teleport-other-starting", Map.of("player", target.getName()));
      }
      titles.begin(target, request.id, settings);
      if (settings.isEnableSounds()) VersionAdapter.playRequestSound(target);
      countdown(request, delay);
    } catch (RuntimeException | LinkageError error) {
      fail(request, error);
    }
  }

  private boolean current(RTPRequest request) {
    return !stopped
        && pending.get(request.playerId) == request
        && request.phase() != RTPRequest.Phase.DONE;
  }

  private void onPlayer(RTPRequest request, Runnable action) {
    if (!current(request)) return;
    try {
      platform.execute(
          request.player,
          () -> {
            if (!current(request)) return;
            try {
              action.run();
            } catch (RuntimeException | LinkageError error) {
              fail(request, error);
            }
          },
          () -> retired(request));
    } catch (RuntimeException | LinkageError error) {
      retired(request);
      logger.log(Level.WARNING, "Unable to schedule RTP callback", error);
    }
  }

  private void countdown(RTPRequest request, int remaining) {
    if (!current(request)) return;
    if (remaining <= 0) {
      search(request);
      return;
    }
    messages.send(request.player, "teleport-countdown", Map.of("seconds", "" + remaining));
    request.countdown(
        platform.player(
            request.player,
            () -> {
              try {
                countdown(request, remaining - 1);
              } catch (RuntimeException | LinkageError error) {
                fail(request, error);
              }
            },
            20,
            () -> retired(request)));
  }

  private void search(RTPRequest request) {
    if (!request.advance(RTPRequest.Phase.WAITING, RTPRequest.Phase.SEARCHING)) return;
    var search =
        finder.findSafeLocation(
            request.world, request.player.getName(), () -> current(request), request.settings);
    request.search(search);
    search.whenComplete(
        (location, error) ->
            onPlayer(
                request,
                () -> {
                  if (error != null || location == null) {
                    fail(request, error);
                    return;
                  }
                  var cost = costs.canAfford(request.player, request.settings);
                  if (cost != CostManager.CostResult.SUCCESS) {
                    if (finish(request)) {
                      titles.clear(request.player, request.id);
                      costFailure(request.sender, cost, request.settings);
                    }
                    return;
                  }
                  if (!request.advance(RTPRequest.Phase.SEARCHING, RTPRequest.Phase.TELEPORTING))
                    return;
                  teleporter
                      .teleport(request.player, location)
                      .whenComplete(
                          (success, failure) ->
                              onPlayer(
                                  request,
                                  () -> {
                                    if (failure != null || !Boolean.TRUE.equals(success)) {
                                      fail(request, failure);
                                      return;
                                    }
                                    succeeded(request, location);
                                  }));
                }));
  }

  private void succeeded(RTPRequest request, Location location) {
    if (!finish(request)) return;
    // Replace the held title before optional third-party integrations can throw.
    titles.success(request.player, request.id);
    try {
      teleporter.completed(request.player, request.settings);
      costs.applyCosts(request.player, request.settings);
      cooldown.setCooldown(request.playerId, request.settings.getCooldown());
      cooldown.incrementDailyUse(request.playerId, request.settings.getDailyLimit());
      if (request.sender.equals(request.player)) messages.send(request.player, "teleport-success");
      else {
        messages.send(
            request.sender, "teleport-success-other", Map.of("player", request.player.getName()));
        messages.send(
            request.player, "teleport-other-success", Map.of("sender", request.sender.getName()));
      }
      messages.send(
          request.player,
          "teleport-location",
          Map.of(
              "x",
              "" + location.getBlockX(),
              "y",
              "" + location.getBlockY(),
              "z",
              "" + location.getBlockZ(),
              "world",
              request.world.getName()));
      messages.send(
          request.player,
          "teleport-time",
          Map.of(
              "time",
              "" + TimeUnit.NANOSECONDS.toMillis(nanoTime.getAsLong() - request.startedNanos)));
      if (request.settings.isLogTeleports())
        logger.info(request.player.getName() + " teleported to " + location);
    } catch (RuntimeException | LinkageError error) {
      logger.log(
          Level.SEVERE, "Post-teleport integration failed for " + request.player.getName(), error);
    }
  }

  private boolean finish(RTPRequest request) {
    return pending.remove(request.playerId, request) && request.finish();
  }

  private void retired(RTPRequest request) {
    if (finish(request)) titles.discard(request.player, request.id);
  }

  private void fail(RTPRequest request, Throwable error) {
    if (!finish(request)) return;
    titles.clear(request.player, request.id);
    if (error != null)
      logger.log(Level.WARNING, "RTP failed for " + request.player.getName(), error);
    messages.send(request.sender, "teleport-failed");
  }

  private void costFailure(
      CommandSender sender, CostManager.CostResult result, ConfigManager settings) {
    switch (result) {
      case INSUFFICIENT_HUNGER ->
          messages.send(
              sender, "insufficient-hunger", Map.of("hunger", "" + settings.getHungerCost()));
      case INSUFFICIENT_XP ->
          messages.send(sender, "insufficient-xp", Map.of("xp", "" + settings.getXpCost()));
      case INSUFFICIENT_CURRENCY ->
          messages.send(
              sender, "insufficient-currency", Map.of("amount", "" + settings.getCurrencyCost()));
      default -> {}
    }
  }

  public void cancelTeleport(UUID id) {
    RTPRequest request = pending.get(id);
    if (request == null || request.phase() == RTPRequest.Phase.TELEPORTING || !finish(request))
      return;
    messages.send(request.player, "teleport-cancelled");
    titles.cancelled(request.player, request.id);
    if (request.settings.isEnableCancelSound())
      VersionAdapter.playCancelSound(request.player, request.settings.getCancelSound());
  }

  public void disconnected(UUID id) {
    RTPRequest request = pending.get(id);
    if (request != null) retired(request);
  }

  public boolean shouldCancelOnMove(UUID id) {
    RTPRequest request = pending.get(id);
    return request != null
        && request.settings.isCancelOnMove()
        && request.phase() != RTPRequest.Phase.TELEPORTING;
  }

  public boolean hasPendingTeleport(UUID id) {
    return pending.containsKey(id);
  }

  public Location getPendingOrigin(UUID id) {
    var request = pending.get(id);
    return request == null ? null : request.origin.clone();
  }

  public void cancelAll() {
    stopped = true;
    pending.values().forEach(this::finish);
  }
}
