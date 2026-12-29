package me.maybeizen.ZenRTP.manager;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.UUID;
import org.bukkit.*;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.Test;

class PlayerLocationsTest {
  @Test
  void avoidanceUsesImmutableCoordinatesWithoutTouchingOtherPlayers() {
    Player player = mock(Player.class);
    when(player.getUniqueId()).thenReturn(UUID.randomUUID());
    when(player.getName()).thenReturn("Nearby");
    World world = mock(World.class);
    when(world.getUID()).thenReturn(UUID.randomUUID());
    PlayerLocations locations = new PlayerLocations();
    Location original = new Location(world, 10, 64, 10);
    locations.update(player, original);
    original.setX(10000);
    clearInvocations(player);
    assertEquals("Nearby", locations.nearby(new Location(world, 11, 64, 10), 2));
    assertNull(locations.nearby(new Location(world, 12, 64, 10), 2));
    World another = mock(World.class);
    when(another.getUID()).thenReturn(UUID.randomUUID());
    assertNull(locations.nearby(new Location(another, 10, 64, 10), 2));
    verifyNoInteractions(player);
  }

  @org.junit.jupiter.api.Test
  void rotationOnlyMoveDoesNotReadOrAllocatePlayerSnapshot() {
    Player player = mock(Player.class);
    World world = mock(World.class);
    var from = new Location(world, 1, 64, 1);
    var to = from.clone();
    to.setYaw(90);
    var event = mock(org.bukkit.event.player.PlayerMoveEvent.class);
    when(event.getFrom()).thenReturn(from);
    when(event.getTo()).thenReturn(to);
    when(event.getPlayer()).thenReturn(player);
    new PlayerLocations().move(event);
    verifyNoInteractions(player);
  }

  @org.junit.jupiter.api.Test
  void worldTransferAndQuitRemoveOldCoordinates() {
    Player player = mock(Player.class);
    when(player.getUniqueId()).thenReturn(UUID.randomUUID());
    when(player.getName()).thenReturn("Traveler");
    World first = mock(World.class), second = mock(World.class);
    when(first.getUID()).thenReturn(UUID.randomUUID());
    when(second.getUID()).thenReturn(UUID.randomUUID());
    PlayerLocations locations = new PlayerLocations();
    locations.update(player, new Location(first, 0, 64, 0));
    locations.update(player, new Location(second, 0, 64, 0));
    assertNull(locations.nearby(new Location(first, 0, 64, 0), 10));
    assertEquals("Traveler", locations.nearby(new Location(second, 0, 64, 0), 10));
    var quit = mock(org.bukkit.event.player.PlayerQuitEvent.class);
    when(quit.getPlayer()).thenReturn(player);
    locations.quit(quit);
    assertNull(locations.nearby(new Location(second, 0, 64, 0), 10));
  }
}
