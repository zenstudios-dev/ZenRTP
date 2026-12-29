package me.maybeizen.ZenRTP.manager;

import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicReference;
import me.maybeizen.ZenRTP.config.ConfigManager;
import me.maybeizen.ZenRTP.util.Platform;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

/**
 * State is independent of Bukkit scheduling, so retirement and shutdown are safe and idempotent.
 */
final class RTPRequest {
  enum Phase {
    WAITING,
    SEARCHING,
    TELEPORTING,
    DONE
  }

  final UUID id = UUID.randomUUID();
  final UUID playerId;
  final Player player;
  final World world;
  final CommandSender sender;
  final Location origin;
  final ConfigManager settings;
  final long startedNanos;
  private final AtomicReference<Phase> phase = new AtomicReference<>(Phase.WAITING);
  private final AtomicReference<Platform.Task> countdown = new AtomicReference<>();
  private final AtomicReference<CompletableFuture<Location>> search = new AtomicReference<>();

  RTPRequest(
      Player player, World world, CommandSender sender, ConfigManager settings, long startedNanos) {
    this.player = player;
    this.playerId = player.getUniqueId();
    this.world = world;
    this.sender = sender;
    this.origin = player.getLocation().clone();
    this.settings = settings;
    this.startedNanos = startedNanos;
  }

  Phase phase() {
    return phase.get();
  }

  boolean advance(Phase from, Phase to) {
    return phase.compareAndSet(from, to);
  }

  void countdown(Platform.Task task) {
    countdown.set(task);
    if (phase() == Phase.DONE) task.cancel();
  }

  void search(CompletableFuture<Location> future) {
    search.set(future);
    if (phase() == Phase.DONE) future.cancel(false);
  }

  boolean finish() {
    if (phase.getAndSet(Phase.DONE) == Phase.DONE) return false;
    Platform.Task task = countdown.getAndSet(null);
    if (task != null) task.cancel();
    CompletableFuture<Location> future = search.getAndSet(null);
    if (future != null && !future.isDone()) future.cancel(false);
    return true;
  }
}
