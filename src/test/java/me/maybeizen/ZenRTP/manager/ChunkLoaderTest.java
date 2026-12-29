package me.maybeizen.ZenRTP.manager;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import org.bukkit.*;
import org.junit.jupiter.api.Test;

class ChunkLoaderTest {
  World world() {
    World world = mock(World.class);
    when(world.getUID()).thenReturn(UUID.randomUUID());
    return world;
  }

  @Test
  void boundedParallelLoadsAndFifoQueue() {
    List<Integer> started = new ArrayList<>();
    Map<Integer, CompletableFuture<Chunk>> loads = new HashMap<>();
    ChunkLoader loader =
        new ChunkLoader(
            2,
            (world, x, z) -> {
              started.add(x);
              var future = new CompletableFuture<Chunk>();
              loads.put(x, future);
              return future;
            });
    World world = world();
    var a = loader.load(world, 1, 0);
    var b = loader.load(world, 2, 0);
    var c = loader.load(world, 3, 0);
    assertEquals(List.of(1, 2), started);
    loads.get(1).complete(mock(Chunk.class));
    assertEquals(List.of(1, 2, 3), started);
    assertTrue(a.isDone());
    assertFalse(b.isDone());
    assertFalse(c.isDone());
  }

  @Test
  void deduplicatesInFlightButDoesNotCacheCompletedChunks() {
    AtomicInteger count = new AtomicInteger();
    CompletableFuture<Chunk> nativeLoad = new CompletableFuture<>();
    World world = world();
    ChunkLoader loader =
        new ChunkLoader(
            4,
            (w, x, z) -> {
              count.incrementAndGet();
              return nativeLoad;
            });
    var first = loader.load(world, 1, 2);
    var second = loader.load(world, 1, 2);
    first.cancel(false);
    assertEquals(1, count.get());
    assertFalse(nativeLoad.isCancelled());
    Chunk chunk = mock(Chunk.class);
    nativeLoad.complete(chunk);
    assertSame(chunk, second.join());
    loader.load(world, 1, 2);
    assertEquals(2, count.get());
  }

  @Test
  void cancelledQueuedDemandNeverStartsAndSharedSubscribersSurvive() {
    List<Integer> started = new ArrayList<>();
    CompletableFuture<Chunk> running = new CompletableFuture<>();
    World world = world();
    ChunkLoader loader =
        new ChunkLoader(
            1,
            (w, x, z) -> {
              started.add(x);
              return x == 0 ? running : new CompletableFuture<>();
            });
    loader.load(world, 0, 0);
    var first = loader.load(world, 1, 0);
    var shared = loader.load(world, 1, 0);
    var cancelled = loader.load(world, 2, 0);
    first.cancel(false);
    cancelled.cancel(false);
    running.complete(mock(Chunk.class));
    assertEquals(List.of(0, 1), started);
    assertFalse(shared.isDone());
  }

  @Test
  void failuresReleasePermitIncludingSynchronousExceptions() {
    AtomicInteger calls = new AtomicInteger();
    World world = world();
    ChunkLoader loader =
        new ChunkLoader(
            1,
            (w, x, z) -> {
              if (calls.getAndIncrement() == 0) throw new IllegalStateException("failed");
              return CompletableFuture.completedFuture(mock(Chunk.class));
            });
    assertThrows(CompletionException.class, () -> loader.load(world, 0, 0).join());
    assertNotNull(loader.load(world, 1, 0).join());
  }

  @Test
  void shutdownFailsQueuedAndRunningSubscribersWithoutCancellingServerFuture() {
    CompletableFuture<Chunk> nativeLoad = new CompletableFuture<>();
    World world = world();
    ChunkLoader loader = new ChunkLoader(1, (w, x, z) -> nativeLoad);
    var running = loader.load(world, 0, 0);
    var queued = loader.load(world, 1, 0);
    loader.close();
    assertTrue(running.isCompletedExceptionally());
    assertTrue(queued.isCompletedExceptionally());
    assertFalse(nativeLoad.isCancelled());
    assertTrue(loader.load(world, 3, 0).isCompletedExceptionally());
    nativeLoad.complete(mock(Chunk.class));
  }

  @Test
  void limitChangesRespectAlreadyRunningLoads() {
    List<CompletableFuture<Chunk>> nativeLoads = new ArrayList<>();
    World world = world();
    ChunkLoader loader =
        new ChunkLoader(
            1,
            (w, x, z) -> {
              var future = new CompletableFuture<Chunk>();
              nativeLoads.add(future);
              return future;
            });
    for (int i = 0; i < 4; i++) loader.load(world, i, 0);
    loader.setLimit(3);
    assertEquals(3, nativeLoads.size());
    loader.setLimit(1);
    nativeLoads.get(0).complete(mock(Chunk.class));
    nativeLoads.get(1).complete(mock(Chunk.class));
    assertEquals(3, nativeLoads.size());
    nativeLoads.get(2).complete(mock(Chunk.class));
    assertEquals(4, nativeLoads.size());
  }

  @Test
  void queueCapacityIsBounded() {
    World world = world();
    ChunkLoader loader = new ChunkLoader(1, (w, x, z) -> new CompletableFuture<>());
    loader.load(world, -1, 0);
    for (int i = 0; i < 4096; i++) loader.load(world, i, 0);
    assertTrue(loader.load(world, 4096, 0).isCompletedExceptionally());
    loader.close();
  }

  @Test
  void thousandsOfImmediateCompletionsDoNotRecurse() {
    World world = world();
    CompletableFuture<Chunk> first = new CompletableFuture<>();
    AtomicInteger calls = new AtomicInteger();
    ChunkLoader loader =
        new ChunkLoader(
            1,
            (w, x, z) ->
                calls.getAndIncrement() == 0
                    ? first
                    : CompletableFuture.completedFuture(mock(Chunk.class)));
    loader.load(world, -1, 0);
    List<CompletableFuture<Chunk>> queued = new ArrayList<>();
    for (int i = 0; i < 3000; i++) queued.add(loader.load(world, i, 0));
    first.complete(mock(Chunk.class));
    assertTrue(queued.stream().allMatch(CompletableFuture::isDone));
  }

  @Test
  void concurrentRequestsForSameChunkShareOneNativeLoad() throws Exception {
    World world = world();
    AtomicInteger count = new AtomicInteger();
    var nativeLoad = new CompletableFuture<Chunk>();
    ChunkLoader loader =
        new ChunkLoader(
            4,
            (w, x, z) -> {
              count.incrementAndGet();
              return nativeLoad;
            });
    try (var executor = Executors.newFixedThreadPool(8)) {
      var gate = new CountDownLatch(1);
      List<Future<CompletableFuture<Chunk>>> tasks = new ArrayList<>();
      for (int i = 0; i < 32; i++)
        tasks.add(
            executor.submit(
                () -> {
                  gate.await();
                  return loader.load(world, 5, 5);
                }));
      gate.countDown();
      List<CompletableFuture<Chunk>> results = new ArrayList<>();
      for (var task : tasks) results.add(task.get(5, TimeUnit.SECONDS));
      assertEquals(1, count.get());
      Chunk chunk = mock(Chunk.class);
      nativeLoad.complete(chunk);
      for (var result : results) assertSame(chunk, result.join());
    }
  }
}
