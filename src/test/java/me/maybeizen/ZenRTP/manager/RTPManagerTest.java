package me.maybeizen.ZenRTP.manager;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.function.BooleanSupplier;
import me.maybeizen.ZenRTP.ZenRTP;
import me.maybeizen.ZenRTP.config.*;
import me.maybeizen.ZenRTP.util.Platform;
import org.bukkit.*;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.*;

class RTPManagerTest {
  ZenRTP plugin;
  ConfigManager config;
  MessageManager messages;
  CostManager costs;
  CooldownManager cooldown;
  LocationFinder finder;
  TeleportExecutor teleporter;
  TitleManager titles;
  Player player;
  World world;
  Platform platform;
  RTPManager manager;
  CompletableFuture<Location> search;
  List<Runnable> queue;

  @BeforeEach
  void setup() {
    plugin = mock(ZenRTP.class);
    config = mock(ConfigManager.class);
    messages = mock(MessageManager.class);
    costs = mock(CostManager.class);
    cooldown = mock(CooldownManager.class);
    finder = mock(LocationFinder.class);
    teleporter = mock(TeleportExecutor.class);
    titles = mock(TitleManager.class);
    platform = mock(Platform.class);
    player = mock(Player.class);
    world = mock(World.class);
    search = new CompletableFuture<>();
    queue = new ArrayList<>();
    when(config.snapshot()).thenReturn(config);
    when(plugin.getLogger()).thenReturn(java.util.logging.Logger.getAnonymousLogger());
    when(player.getUniqueId()).thenReturn(UUID.randomUUID());
    when(player.getName()).thenReturn("Tester");
    when(player.isOnline()).thenReturn(true);
    when(player.hasPermission(anyString())).thenReturn(true);
    when(world.getName()).thenReturn("world");
    when(player.getLocation()).thenReturn(new Location(world, 0, 64, 0));
    when(config.isWorldAllowed("world")).thenReturn(true);
    when(costs.canAfford(player, config)).thenReturn(CostManager.CostResult.SUCCESS);
    when(finder.findSafeLocation(eq(world), anyString(), any(BooleanSupplier.class), eq(config)))
        .thenReturn(search);
    when(platform.player(eq(player), any(Runnable.class), anyLong(), any(Runnable.class)))
        .thenAnswer(
            call -> {
              queue.add(call.getArgument(1));
              return (Platform.Task) () -> {};
            });
    doAnswer(
            call -> {
              queue.add(call.getArgument(1));
              return null;
            })
        .when(platform)
        .execute(eq(player), any(Runnable.class), any(Runnable.class));
    manager =
        new RTPManager(
            platform,
            config,
            messages,
            cooldown,
            costs,
            finder,
            teleporter,
            titles,
            java.util.logging.Logger.getAnonymousLogger());
  }

  void drain() {
    while (!queue.isEmpty()) queue.removeFirst().run();
  }

  void start() {
    manager.initiateRTP(player, world, player);
  }

  @Test
  void cancelledSearchCannotTeleportOrRemoveReplacement() {
    start();
    manager.cancelTeleport(player.getUniqueId());
    CompletableFuture<Location> second = new CompletableFuture<>();
    when(finder.findSafeLocation(eq(world), anyString(), any(BooleanSupplier.class), eq(config)))
        .thenReturn(second);
    start();
    search.complete(new Location(world, 10, 64, 10));
    drain();
    verifyNoInteractions(teleporter);
    assertTrue(manager.hasPendingTeleport(player.getUniqueId()));
  }

  @Test
  void successAppliesCostsAndLimitsOnceOnPlayerScheduler() {
    when(teleporter.teleport(eq(player), any()))
        .thenReturn(CompletableFuture.completedFuture(true));
    start();
    search.complete(new Location(world, 10, 64, 10));
    verifyNoInteractions(teleporter);
    drain();
    verify(costs).applyCosts(player, config);
    verify(cooldown).setCooldown(player.getUniqueId(), 0);
    verify(cooldown).incrementDailyUse(player.getUniqueId(), 0);
    verify(teleporter).completed(player, config);
    assertFalse(manager.hasPendingTeleport(player.getUniqueId()));
  }

  @Test
  void exceptionalSearchReleasesRequestWithoutCharges() {
    start();
    search.completeExceptionally(new IllegalStateException("test failure"));
    drain();
    assertFalse(manager.hasPendingTeleport(player.getUniqueId()));
    verify(costs, never()).applyCosts(any(), any());
    verify(messages).send(player, "teleport-failed");
  }

  @Test
  void disconnectAndDisableMakeCallbacksHarmless() {
    start();
    manager.disconnected(player.getUniqueId());
    search.complete(new Location(world, 1, 64, 1));
    drain();
    verifyNoInteractions(teleporter);
    manager.cancelAll();
    start();
    assertFalse(manager.hasPendingTeleport(player.getUniqueId()));
  }

  @Test
  void countdownWaitsFullConfiguredNumberOfSeconds() {
    when(config.getTeleportDelay()).thenReturn(3);
    start();
    verifyNoInteractions(finder);
    queue.removeFirst().run();
    queue.removeFirst().run();
    verifyNoInteractions(finder);
    queue.removeFirst().run();
    verify(finder).findSafeLocation(eq(world), anyString(), any(), eq(config));
    verify(platform, times(3)).player(eq(player), any(), eq(20L), any());
  }

  @Test
  void synchronousSearchFailureClearsPendingTitleAndRequest() {
    when(finder.findSafeLocation(eq(world), anyString(), any(), eq(config)))
        .thenThrow(new IllegalStateException("sync"));
    start();
    assertFalse(manager.hasPendingTeleport(player.getUniqueId()));
    verify(titles).clear(eq(player), any());
    verify(messages).send(player, "teleport-failed");
  }

  @Test
  void falseTeleportDoesNotChargeAndClearsTitle() {
    when(teleporter.teleport(eq(player), any()))
        .thenReturn(CompletableFuture.completedFuture(false));
    start();
    search.complete(new Location(world, 1, 64, 1));
    drain();
    verify(costs, never()).applyCosts(any(), any());
    verify(titles).clear(eq(player), any());
    assertFalse(manager.hasPendingTeleport(player.getUniqueId()));
  }

  @Test
  void synchronousTeleportFailureReleasesRequest() {
    when(teleporter.teleport(eq(player), any()))
        .thenThrow(new IllegalStateException("teleport failure"));
    start();
    search.complete(new Location(world, 1, 64, 1));
    drain();
    assertFalse(manager.hasPendingTeleport(player.getUniqueId()));
    verify(titles).clear(eq(player), any());
  }

  @Test
  void requestRetainsSnapshotAcrossReload() {
    ConfigManager next = mock(ConfigManager.class);
    start();
    when(config.snapshot()).thenReturn(next);
    when(teleporter.teleport(eq(player), any()))
        .thenReturn(CompletableFuture.completedFuture(true));
    search.complete(new Location(world, 1, 64, 1));
    drain();
    verify(costs).applyCosts(player, config);
    verify(costs, never()).applyCosts(player, next);
  }

  @Test
  void duplicateCommandDoesNotStartAnotherSearch() {
    start();
    start();
    verify(finder).findSafeLocation(eq(world), anyString(), any(), eq(config));
    verify(messages).send(player, "teleport-in-progress");
  }

  @Test
  void cancellationStopsSearchSubscriptions() {
    start();
    manager.cancelTeleport(player.getUniqueId());
    assertTrue(search.isCancelled());
    verify(titles).cancelled(eq(player), any());
  }

  @Test
  void entityRetirementDiscardsTitleWithoutPlayerMutation() {
    doAnswer(
            call -> {
              ((Runnable) call.getArgument(2)).run();
              return null;
            })
        .when(platform)
        .execute(eq(player), any(), any());
    start();
    search.complete(new Location(world, 1, 64, 1));
    assertFalse(manager.hasPendingTeleport(player.getUniqueId()));
    verify(titles).discard(eq(player), any());
    verifyNoInteractions(teleporter);
  }

  @Test
  void teleportMovementDoesNotCancelCommittedRequest() {
    CompletableFuture<Boolean> result = new CompletableFuture<>();
    when(teleporter.teleport(eq(player), any())).thenReturn(result);
    start();
    search.complete(new Location(world, 1, 64, 1));
    drain();
    manager.cancelTeleport(player.getUniqueId());
    assertTrue(manager.hasPendingTeleport(player.getUniqueId()));
    result.complete(true);
    drain();
    verify(costs).applyCosts(player, config);
  }

  @Test
  void linkageFailureIsContainedInsteadOfCrashingRegionThread() {
    when(finder.findSafeLocation(eq(world), anyString(), any(), eq(config)))
        .thenThrow(new IncompatibleClassChangeError("test API linkage"));
    assertDoesNotThrow(this::start);
    assertFalse(manager.hasPendingTeleport(player.getUniqueId()));
    verify(titles).clear(eq(player), any());
  }

  @Test
  void movementPolicyBelongsToTheRequestSnapshot() {
    when(config.isCancelOnMove()).thenReturn(true);
    start();
    ConfigManager next = mock(ConfigManager.class);
    when(next.isCancelOnMove()).thenReturn(false);
    when(config.snapshot()).thenReturn(next);
    assertTrue(manager.shouldCancelOnMove(player.getUniqueId()));
  }
}
