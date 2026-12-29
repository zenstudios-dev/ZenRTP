package com.zenstudios.zenrtp.application;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.RejectedExecutionException;
import org.bukkit.Chunk;
import org.bukkit.World;

/**
 * Bounded, FIFO, deduplicated asynchronous chunk load coordinator.
 *
 * <p>Coalesces concurrent in-flight requests for the same {@code (world, chunkX, chunkZ, generate)}
 * key, enforces a plugin-wide concurrency budget ({@code 1..32}) and queue cap ({@code 4096}), and
 * isolates subscriber cancellation so cancelling one player's search never disrupts another
 * player's shared chunk load.
 */
public final class ChunkLoadCoordinator implements AutoCloseable {

  @FunctionalInterface
  public interface Loader {
    CompletableFuture<Chunk> load(World world, int chunkX, int chunkZ, boolean generate);
  }

  private record Key(UUID worldId, int x, int z, boolean generate) {}

  public static final int QUEUE_CAPACITY = 4096;

  private static final class Job {
    final Key key;
    final World world;
    final Set<CompletableFuture<Chunk>> subscribers = new LinkedHashSet<>();
    boolean started;

    Job(Key key, World world) {
      this.key = key;
      this.world = world;
    }
  }

  private final Loader loader;
  private final Map<Key, Job> jobs = new HashMap<>();
  private final Deque<Job> queue = new ArrayDeque<>();
  private int concurrencyLimit;
  private int running;
  private boolean draining;
  private boolean closed;

  public ChunkLoadCoordinator(int concurrencyLimit, Loader loader) {
    this.loader = Objects.requireNonNull(loader, "loader");
    this.concurrencyLimit = Math.clamp(concurrencyLimit, 1, 32);
  }

  public CompletableFuture<Chunk> load(World world, int chunkX, int chunkZ, boolean generate) {
    Objects.requireNonNull(world, "world");
    CompletableFuture<Chunk> subscriber = new CompletableFuture<>();
    Job job;
    synchronized (this) {
      if (closed) {
        return CompletableFuture.failedFuture(
            new IllegalStateException("Chunk coordinator closed"));
      }
      Key key = new Key(world.getUID(), chunkX, chunkZ, generate);
      job = jobs.get(key);
      if (job == null) {
        if (queue.size() >= QUEUE_CAPACITY) {
          return CompletableFuture.failedFuture(
              new RejectedExecutionException("ZenRTP chunk load queue is full"));
        }
        job = new Job(key, world);
        jobs.put(key, job);
        queue.addLast(job);
      }
      job.subscribers.add(subscriber);
    }

    Job finalJob = job;
    subscriber.whenComplete((chunk, error) -> {
      if (subscriber.isCancelled()) {
        unsubscribe(finalJob, subscriber);
      }
    });
    drain();
    return subscriber;
  }

  public synchronized void setConcurrencyLimit(int limit) {
    this.concurrencyLimit = Math.clamp(limit, 1, 32);
  }

  public synchronized int queueSize() {
    return queue.size();
  }

  public synchronized int activeLoads() {
    return running;
  }

  private synchronized void unsubscribe(Job job, CompletableFuture<Chunk> subscriber) {
    job.subscribers.remove(subscriber);
    if (!job.started && job.subscribers.isEmpty()) {
      queue.remove(job);
      jobs.remove(job.key, job);
    }
  }

  private void drain() {
    synchronized (this) {
      if (draining) {
        return;
      }
      draining = true;
    }
    try {
      while (true) {
        Job job;
        synchronized (this) {
          if (closed || running >= concurrencyLimit || queue.isEmpty()) {
            return;
          }
          job = queue.removeFirst();
          job.started = true;
          running++;
        }
        try {
          loader
              .load(job.world, job.key.x, job.key.z, job.key.generate)
              .whenComplete((chunk, error) -> finish(job, chunk, error));
        } catch (RuntimeException error) {
          finish(job, null, error);
        }
      }
    } finally {
      boolean more;
      synchronized (this) {
        draining = false;
        more = !closed && running < concurrencyLimit && !queue.isEmpty();
      }
      if (more) {
        drain();
      }
    }
  }

  private void finish(Job job, Chunk chunk, Throwable error) {
    List<CompletableFuture<Chunk>> subscribers;
    synchronized (this) {
      running--;
      jobs.remove(job.key, job);
      subscribers = List.copyOf(job.subscribers);
      job.subscribers.clear();
    }
    for (CompletableFuture<Chunk> sub : subscribers) {
      if (error == null) {
        sub.complete(chunk);
      } else {
        sub.completeExceptionally(error);
      }
    }
    drain();
  }

  @Override
  public void close() {
    List<CompletableFuture<Chunk>> subscribers;
    synchronized (this) {
      closed = true;
      subscribers = jobs.values().stream().flatMap(j -> j.subscribers.stream()).toList();
      jobs.clear();
      queue.clear();
    }
    for (CompletableFuture<Chunk> sub : subscribers) {
      sub.completeExceptionally(new IllegalStateException("Chunk coordinator closed"));
    }
  }
}
