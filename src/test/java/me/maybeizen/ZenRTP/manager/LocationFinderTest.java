package me.maybeizen.ZenRTP.manager;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;
import java.util.logging.Logger;
import me.maybeizen.ZenRTP.config.ConfigManager;
import me.maybeizen.ZenRTP.util.Platform;
import org.bukkit.*;
import org.bukkit.block.Block;
import org.junit.jupiter.api.*;

class LocationFinderTest {
  Platform platform;
  ChunkLoader chunks;
  ConfigManager config;
  World world;
  Block feet, head, ground;
  LocationFinder finder;
  Queue<Runnable> ticks;
  Material solid, air;

  @BeforeEach
  void setup() {
    platform = mock(Platform.class);
    chunks = mock(ChunkLoader.class);
    config = mock(ConfigManager.class);
    world = mock(World.class);
    when(world.getName()).thenReturn("world");
    when(world.getUID()).thenReturn(UUID.randomUUID());
    when(world.getEnvironment()).thenReturn(World.Environment.NORMAL);
    when(world.getMaxHeight()).thenReturn(320);
    when(world.getMinHeight()).thenReturn(-64);
    when(config.getMaxAttempts()).thenReturn(3);
    when(config.getMinY("world")).thenReturn(0);
    when(config.getMaxY("world")).thenReturn(100);
    when(config.isSafeLocationCheck()).thenReturn(true);
    when(config.getUnsafeBlocks()).thenReturn(Set.of(Material.LAVA));
    when(world.getHighestBlockYAt(anyInt(), anyInt(), eq(HeightMap.MOTION_BLOCKING)))
        .thenReturn(64);
    when(world.getHighestBlockYAt(anyInt(), anyInt(), eq(HeightMap.WORLD_SURFACE))).thenReturn(64);
    WorldBorder border = mock(WorldBorder.class);
    when(world.getWorldBorder()).thenReturn(border);
    when(border.isInside(any())).thenReturn(true);
    feet = mock(Block.class);
    head = mock(Block.class);
    ground = mock(Block.class);
    when(world.getBlockAt(0, 65, 0)).thenReturn(feet);
    when(world.getBlockAt(any(Location.class))).thenReturn(feet);
    when(feet.getRelative(0, -1, 0)).thenReturn(ground);
    when(feet.getRelative(0, 1, 0)).thenReturn(head);
    solid = mock(Material.class);
    when(solid.isSolid()).thenReturn(true);
    air = mock(Material.class);
    when(air.isAir()).thenReturn(true);
    when(feet.getType()).thenReturn(air);
    when(head.getType()).thenReturn(air);
    when(ground.getType()).thenReturn(solid);
    when(chunks.load(eq(world), anyInt(), anyInt()))
        .thenAnswer(call -> CompletableFuture.completedFuture(mock(Chunk.class)));
    ticks = new ArrayDeque<>();
    when(platform.region(eq(world), anyInt(), anyInt(), any()))
        .thenAnswer(
            call -> {
              Supplier<?> supplier = call.getArgument(3);
              CompletableFuture<Object> future = new CompletableFuture<>();
              ticks.add(
                  () -> {
                    try {
                      future.complete(supplier.get());
                    } catch (Exception error) {
                      future.completeExceptionally(error);
                    }
                  });
              return future;
            });
    finder =
        new LocationFinder(
            platform, chunks, new PlayerLocations(), Logger.getAnonymousLogger(), new Random(1));
  }

  CompletableFuture<Location> search() {
    return finder.findSafeLocation(world, "Tester", () -> true, config);
  }

  void drain() {
    while (!ticks.isEmpty()) ticks.remove().run();
  }

  @Test
  void safeCandidateWithoutPreloadingAvoidsUnnecessaryRegionHop() {
    var result = search();
    assertFalse(result.isDone());
    verify(world, never()).getBlockAt(anyInt(), anyInt(), anyInt());
    drain();
    assertEquals(65, result.join().getBlockY());
    verify(platform).region(eq(world), anyInt(), anyInt(), any());
  }

  @Test
  void outsideBorderRejectedAfterBoundedAttempts() {
    when(world.getWorldBorder().isInside(any())).thenReturn(false);
    var result = search();
    drain();
    assertNull(result.join());
    verify(chunks, times(3)).load(world, 0, 0);
  }

  @Test
  void unsafeGroundOrObstructedHeadRejected() {
    when(ground.getType()).thenReturn(Material.LAVA);
    var first = search();
    drain();
    assertNull(first.join());
    when(ground.getType()).thenReturn(solid);
    when(head.getType()).thenReturn(solid);
    var second = search();
    drain();
    assertNull(second.join());
  }

  @Test
  void emptySkyUsesHeightmapInsteadOfScanningBuildHeight() {
    when(config.getRequireSkyVisibility("world")).thenReturn(true);
    var result = search();
    drain();
    assertNotNull(result.join());
    verify(world, never()).getBlockAt(0, 66, 0);
    verify(world, never()).getBlockAt(0, 319, 0);
  }

  @Test
  void preloadSkipsCenterAndEnqueuesNeighborsTogether() {
    when(config.isPreloadChunks()).thenReturn(true);
    when(config.getPreloadRadius()).thenReturn(1);
    var result = search();
    drain();
    assertNotNull(result.join());
    verify(chunks, times(9)).load(eq(world), anyInt(), anyInt());
    verify(chunks).load(world, 0, 0);
  }

  @Test
  void cancelledSearchUnsubscribesQueuedOrRunningChunkDemand() {
    CompletableFuture<Chunk> subscription = new CompletableFuture<>();
    when(chunks.load(world, 0, 0)).thenReturn(subscription);
    var result = search();
    result.cancel(false);
    assertTrue(subscription.isCancelled());
  }

  @Test
  void changedSafetyAfterPreloadRetriesInsteadOfReturningStaleLocation() {
    when(config.isPreloadChunks()).thenReturn(true);
    when(config.getPreloadRadius()).thenReturn(1);
    var result = search();
    ticks.remove().run();
    when(head.getType()).thenReturn(solid);
    drain();
    assertNull(result.join());
  }

  @Test
  void invalidHeightRangeDoesNotLoadChunks() {
    when(config.getMinY("world")).thenReturn(200);
    var result = search();
    assertNull(result.join());
    verifyNoInteractions(chunks);
  }

  @Test
  void cancelledBeforeSearchDoesNotLoadChunks() {
    assertNull(finder.findSafeLocation(world, "Tester", () -> false, config).join());
    verifyNoInteractions(chunks);
  }

  @Test
  void skyOcclusionIsStillCheckedUpToHighestNonAirBlock() {
    when(config.getRequireSkyVisibility("world")).thenReturn(true);
    when(world.getHighestBlockYAt(0, 0, HeightMap.WORLD_SURFACE)).thenReturn(70);
    Block empty = mock(Block.class), ceiling = mock(Block.class);
    Material occluding = mock(Material.class);
    when(empty.getType()).thenReturn(air);
    when(ceiling.getType()).thenReturn(occluding);
    when(occluding.isOccluding()).thenReturn(true);
    for (int y = 66; y < 70; y++) when(world.getBlockAt(0, y, 0)).thenReturn(empty);
    when(world.getBlockAt(0, 70, 0)).thenReturn(ceiling);
    var result = search();
    drain();
    assertNull(result.join());
  }

  @Test
  void netherSearchSkipsRoofAndFindsTwoBlockHeadroom() {
    when(world.getEnvironment()).thenReturn(World.Environment.NETHER);
    when(world.getMaxHeight()).thenReturn(128);
    when(config.getMinY("world")).thenReturn(50);
    when(config.getMaxY("world")).thenReturn(140);
    Block empty = mock(Block.class), floor = mock(Block.class), roof = mock(Block.class);
    when(empty.getType()).thenReturn(air);
    when(floor.getType()).thenReturn(solid);
    when(roof.getType()).thenReturn(Material.BEDROCK);
    when(world.getBlockAt(anyInt(), anyInt(), anyInt())).thenReturn(empty);
    when(world.getBlockAt(0, 125, 0)).thenReturn(roof);
    when(world.getBlockAt(0, 80, 0)).thenReturn(floor);
    var result = search();
    drain();
    assertEquals(81, result.join().getBlockY());
    verify(world, never()).getHighestBlockYAt(anyInt(), anyInt(), any(HeightMap.class));
  }
}
