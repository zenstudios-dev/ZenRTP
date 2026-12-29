package com.zenstudios.zenrtp.application;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.*;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import org.bukkit.Chunk;
import org.bukkit.World;
import org.junit.jupiter.api.Test;

final class ChunkLoadCoordinatorTest {

  private static World mockWorld() {
    World world = mock(World.class);
    when(world.getName()).thenReturn("world");
    when(world.getUID()).thenReturn(UUID.randomUUID());
    return world;
  }

  @Test
  void deduplicatesIdenticalChunkRequestsAndIsolatesSubscriberCancellation() throws Exception {
    World world = mockWorld();
    CompletableFuture<Chunk> upstream = new CompletableFuture<>();
    when(world.getChunkAtAsync(5, -3, true)).thenReturn(upstream);

    try (ChunkLoadCoordinator coord = new ChunkLoadCoordinator(2, World::getChunkAtAsync)) {
      CompletableFuture<Chunk> sub1 = coord.load(world, 5, -3, true);
      CompletableFuture<Chunk> sub2 = coord.load(world, 5, -3, true);

      // Only one upstream chunk load issued despite two callers.
      verify(world, times(1)).getChunkAtAsync(5, -3, true);

      // Cancelling sub1 must NOT cancel sub2.
      sub1.cancel(false);
      assertTrue(sub1.isCancelled());
      assertFalse(sub2.isDone());

      Chunk chunk = mock(Chunk.class);
      upstream.complete(chunk);
      assertSame(chunk, sub2.get(2, TimeUnit.SECONDS));
    }
  }

  @Test
  void enforcesConcurrencyLimitAndFifoOrdering() {
    World world = mockWorld();
    List<CompletableFuture<Chunk>> upstreams = new ArrayList<>();
    when(world.getChunkAtAsync(anyInt(), anyInt(), anyBoolean()))
        .thenAnswer(inv -> {
          CompletableFuture<Chunk> f = new CompletableFuture<>();
          upstreams.add(f);
          return f;
        });

    try (ChunkLoadCoordinator coord = new ChunkLoadCoordinator(2, World::getChunkAtAsync)) {
      CompletableFuture<Chunk> f1 = coord.load(world, 1, 0, true);
      CompletableFuture<Chunk> f2 = coord.load(world, 2, 0, true);
      CompletableFuture<Chunk> f3 = coord.load(world, 3, 0, true);

      assertEquals(2, coord.activeLoads());
      assertEquals(1, coord.queueSize());
      assertEquals(2, upstreams.size());

      upstreams.get(0).complete(mock(Chunk.class));
      assertTrue(f1.isDone());
      assertEquals(3, upstreams.size());
      assertEquals(0, coord.queueSize());

      upstreams.get(1).complete(mock(Chunk.class));
      upstreams.get(2).complete(mock(Chunk.class));
      assertTrue(f2.isDone());
      assertTrue(f3.isDone());
      assertEquals(0, coord.activeLoads());
    }
  }

  @Test
  void closeCancelsPendingRequestsAndRejectsNewOnes() {
    World world = mockWorld();
    when(world.getChunkAtAsync(anyInt(), anyInt(), anyBoolean()))
        .thenReturn(new CompletableFuture<>());

    ChunkLoadCoordinator coord = new ChunkLoadCoordinator(1, World::getChunkAtAsync);
    CompletableFuture<Chunk> pending = coord.load(world, 10, 10, true);
    coord.close();

    assertTrue(pending.isCompletedExceptionally());
    assertTrue(coord.load(world, 11, 11, true).isCompletedExceptionally());
  }
}
