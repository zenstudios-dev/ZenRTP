package me.maybeizen.ZenRTP.util;

import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;
import org.bukkit.Server;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

/** Typed Paper schedulers work on Paper, Purpur, and Folia without server detection. */
public final class Platform implements AutoCloseable {
  public interface Task {
    void cancel();
  }

  private final Plugin plugin;
  private final Server server;
  private final Set<CompletableFuture<?>> regionFutures = ConcurrentHashMap.newKeySet();
  private volatile boolean closed;

  public Platform(Plugin plugin) {
    this.plugin = plugin;
    this.server = plugin.getServer();
  }

  public Task player(Player player, Runnable action, long delay, Runnable retired) {
    if (closed || !plugin.isEnabled()) {
      retired.run();
      return () -> {};
    }
    var task =
        player
            .getScheduler()
            .runDelayed(
                plugin,
                ignored -> {
                  if (closed || !plugin.isEnabled()) retired.run();
                  else action.run();
                },
                retired,
                Math.max(1, delay));
    if (task == null) {
      retired.run();
      return () -> {};
    }
    return task::cancel;
  }

  /** Avoid another tick of latency when a callback already owns the entity. */
  public void execute(Player player, Runnable action, Runnable retired) {
    if (closed || !plugin.isEnabled()) retired.run();
    else if (server.isOwnedByCurrentRegion(player)) {
      if (player.isOnline()) action.run();
      else retired.run();
    } else player(player, action, 1, retired);
  }

  public void global(Runnable action) {
    if (!closed && plugin.isEnabled()) server.getGlobalRegionScheduler().execute(plugin, action);
  }

  public Task async(Runnable action, long delay, TimeUnit unit) {
    if (closed || !plugin.isEnabled()) return () -> {};
    var task = server.getAsyncScheduler().runDelayed(plugin, ignored -> action.run(), delay, unit);
    return task::cancel;
  }

  /** Always yield before another candidate check, including for already loaded chunks. */
  public <T> CompletableFuture<T> region(World world, int x, int z, Supplier<T> action) {
    CompletableFuture<T> future = new CompletableFuture<>();
    regionFutures.add(future);
    future.whenComplete((result, error) -> regionFutures.remove(future));
    if (closed || !plugin.isEnabled())
      future.completeExceptionally(new IllegalStateException("Plugin disabled"));
    else {
      try {
        server
            .getRegionScheduler()
            .runDelayed(
                plugin,
                world,
                x,
                z,
                ignored -> {
                  if (future.isDone()) return;
                  try {
                    future.complete(action.get());
                  } catch (Exception error) {
                    future.completeExceptionally(error);
                  }
                },
                1L);
      } catch (RuntimeException error) {
        future.completeExceptionally(error);
      }
    }
    return future;
  }

  @Override
  public void close() {
    closed = true;
    regionFutures.forEach(
        future -> future.completeExceptionally(new IllegalStateException("Plugin disabled")));
    server.getGlobalRegionScheduler().cancelTasks(plugin);
    server.getAsyncScheduler().cancelTasks(plugin);
  }
}
