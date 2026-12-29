package me.maybeizen.ZenRTP.manager;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import me.maybeizen.ZenRTP.config.ConfigManager;
import me.maybeizen.ZenRTP.util.Platform;
import org.bukkit.*;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.Test;

class RTPRequestTest {
  RTPRequest request() {
    Player player = mock(Player.class);
    when(player.getUniqueId()).thenReturn(UUID.randomUUID());
    World world = mock(World.class);
    when(player.getLocation()).thenReturn(new Location(world, 0, 64, 0));
    return new RTPRequest(player, world, player, mock(ConfigManager.class), 100);
  }

  @Test
  void transitionsAndCleanupAreIdempotent() {
    RTPRequest request = request();
    Platform.Task task = mock(Platform.Task.class);
    var future = new CompletableFuture<Location>();
    request.countdown(task);
    request.search(future);
    assertTrue(request.advance(RTPRequest.Phase.WAITING, RTPRequest.Phase.SEARCHING));
    assertFalse(request.advance(RTPRequest.Phase.WAITING, RTPRequest.Phase.SEARCHING));
    assertTrue(request.finish());
    assertFalse(request.finish());
    assertTrue(future.isCancelled());
    verify(task).cancel();
    assertFalse(request.advance(RTPRequest.Phase.SEARCHING, RTPRequest.Phase.TELEPORTING));
  }

  @Test
  void resourcesAssignedAfterRetirementAreImmediatelyCancelled() {
    RTPRequest request = request();
    request.finish();
    Platform.Task task = mock(Platform.Task.class);
    var future = new CompletableFuture<Location>();
    request.countdown(task);
    request.search(future);
    verify(task).cancel();
    assertTrue(future.isCancelled());
  }
}
