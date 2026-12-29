package me.maybeizen.ZenRTP.util;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import io.papermc.paper.threadedregions.scheduler.*;
import org.bukkit.*;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class PlatformTest {
  @Test
  void playerDelayUsesEntitySchedulerAndCancellableTask() {
    Plugin plugin = mock(Plugin.class);
    when(plugin.isEnabled()).thenReturn(true);
    Player player = mock(Player.class);
    EntityScheduler scheduler = mock(EntityScheduler.class);
    when(player.getScheduler()).thenReturn(scheduler);
    ScheduledTask task = mock(ScheduledTask.class);
    when(scheduler.runDelayed(eq(plugin), any(), any(), eq(1L))).thenReturn(task);
    Platform platform = new Platform(plugin);
    Runnable retired = mock(Runnable.class), action = mock(Runnable.class);
    var handle = platform.player(player, action, 0, retired);
    var callback = ArgumentCaptor.<java.util.function.Consumer<ScheduledTask>>captor();
    verify(scheduler).runDelayed(eq(plugin), callback.capture(), eq(retired), eq(1L));
    callback.getValue().accept(task);
    verify(action).run();
    handle.cancel();
    verify(task).cancel();
  }

  @Test
  void alreadyRetiredPlayerInvokesCleanup() {
    Plugin plugin = mock(Plugin.class);
    when(plugin.isEnabled()).thenReturn(true);
    Player player = mock(Player.class);
    EntityScheduler scheduler = mock(EntityScheduler.class);
    when(player.getScheduler()).thenReturn(scheduler);
    Runnable retired = mock(Runnable.class);
    new Platform(plugin).player(player, () -> {}, 1, retired);
    verify(retired).run();
  }

  @Test
  void ownedPlayerExecutesWithoutAnotherTick() {
    Plugin plugin = mock(Plugin.class);
    Server server = mock(Server.class);
    when(plugin.getServer()).thenReturn(server);
    when(plugin.isEnabled()).thenReturn(true);
    Player player = mock(Player.class);
    when(player.isOnline()).thenReturn(true);
    when(server.isOwnedByCurrentRegion(player)).thenReturn(true);
    Runnable action = mock(Runnable.class);
    new Platform(plugin).execute(player, action, () -> {});
    verify(action).run();
    verify(player, never()).getScheduler();
  }

  @Test
  void regionWorkYieldsAndShutdownCompletesWaitingFuture() {
    Plugin plugin = mock(Plugin.class);
    when(plugin.isEnabled()).thenReturn(true);
    Server server = mock(Server.class);
    when(plugin.getServer()).thenReturn(server);
    RegionScheduler scheduler = mock(RegionScheduler.class);
    when(server.getRegionScheduler()).thenReturn(scheduler);
    when(server.getGlobalRegionScheduler()).thenReturn(mock(GlobalRegionScheduler.class));
    when(server.getAsyncScheduler()).thenReturn(mock(AsyncScheduler.class));
    World world = mock(World.class);
    Platform platform = new Platform(plugin);
    var future = platform.region(world, 2, 3, () -> 42);
    verify(scheduler).runDelayed(eq(plugin), eq(world), eq(2), eq(3), any(), eq(1L));
    assertFalse(future.isDone());
    platform.close();
    assertTrue(future.isCompletedExceptionally());
  }
}
