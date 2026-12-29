package me.maybeizen.ZenRTP.manager;

import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.RejectedExecutionException;
import org.bukkit.Chunk;
import org.bukkit.World;

/**
 * Bounded, FIFO, shared in-flight loads. Cancelling a subscriber never cancels another request's
 * load.
 */
public final class ChunkLoader implements AutoCloseable {
  @FunctionalInterface
  public interface Loader {
    CompletableFuture<Chunk> load(World world, int x, int z);
  }

  private record Key(UUID world, int x, int z) {}

  private static final int QUEUE_CAPACITY = 4096;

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
  private int limit;
  private int running;
  private boolean draining;
  private boolean closed;

  public ChunkLoader(int limit, Loader loader) {
    this.loader = Objects.requireNonNull(loader);
    this.limit = Math.clamp(limit, 1, 32);
  }

  public CompletableFuture<Chunk> load(World world, int x, int z) {
    CompletableFuture<Chunk> subscriber = new CompletableFuture<>();
    Job job;
    synchronized (this) {
      if (closed)
        return CompletableFuture.failedFuture(new IllegalStateException("Chunk loader closed"));
      Key key = new Key(world.getUID(), x, z);
      job = jobs.get(key);
      if (job == null) {
        if (queue.size() >= QUEUE_CAPACITY)
          return CompletableFuture.failedFuture(
              new RejectedExecutionException("RTP chunk queue is full"));
        job = new Job(key, world);
        jobs.put(key, job);
        queue.addLast(job);
      }
      job.subscribers.add(subscriber);
    }
    Job subscribedJob = job;
    subscriber.whenComplete(
        (chunk, error) -> {
          if (subscriber.isCancelled()) unsubscribe(subscribedJob, subscriber);
        });
    drain();
    return subscriber;
  }

  private synchronized void unsubscribe(Job job, CompletableFuture<Chunk> subscriber) {
    job.subscribers.remove(subscriber);
    if (!job.started && job.subscribers.isEmpty()) {
      queue.remove(job);
      jobs.remove(job.key, job);
    }
  }

  public void setLimit(int value) {
    synchronized (this) {
      limit = Math.clamp(value, 1, 32);
    }
    drain();
  }

  private void drain() {
    synchronized (this) {
      if (draining) return;
      draining = true;
    }
    try {
      while (true) {
        Job job;
        synchronized (this) {
          if (closed || running >= limit || queue.isEmpty()) return;
          job = queue.removeFirst();
          job.started = true;
          running++;
        }
        try {
          loader
              .load(job.world, job.key.x, job.key.z)
              .whenComplete((chunk, error) -> finish(job, chunk, error));
        } catch (Exception error) {
          finish(job, null, error);
        }
      }
    } finally {
      boolean more;
      synchronized (this) {
        draining = false;
        more = !closed && running < limit && !queue.isEmpty();
      }
      if (more) drain();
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
    for (var subscriber : subscribers) {
      if (error == null) subscriber.complete(chunk);
      else subscriber.completeExceptionally(error);
    }
    drain();
  }

  @Override
  public void close() {
    List<CompletableFuture<Chunk>> subscribers;
    synchronized (this) {
      closed = true;
      subscribers = jobs.values().stream().flatMap(job -> job.subscribers.stream()).toList();
      jobs.clear();
      queue.clear();
    }
    subscribers.forEach(
        future -> future.completeExceptionally(new IllegalStateException("Chunk loader closed")));
  }
}
