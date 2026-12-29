package me.maybeizen.ZenRTP.manager;

import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.player.*;

/** Only immutable coordinates cross regions. Queries visit players in the candidate world. */
public final class PlayerLocations implements Listener {
  private record Position(UUID world, double x, double y, double z, String name) {}

  private final ConcurrentHashMap<UUID, Position> players = new ConcurrentHashMap<>();
  private final ConcurrentHashMap<UUID, ConcurrentHashMap<UUID, Position>> worlds =
      new ConcurrentHashMap<>();

  public void update(Player player, Location at) {
    UUID id = player.getUniqueId();
    Position next =
        new Position(at.getWorld().getUID(), at.getX(), at.getY(), at.getZ(), player.getName());
    players.compute(
        id,
        (key, previous) -> {
          if (previous != null && !previous.world.equals(next.world))
            removeFromWorld(previous.world, id);
          worlds.compute(
              next.world,
              (world, positions) -> {
                if (positions == null) positions = new ConcurrentHashMap<>();
                positions.put(id, next);
                return positions;
              });
          return next;
        });
  }

  private void removeFromWorld(UUID world, UUID player) {
    worlds.computeIfPresent(
        world,
        (key, positions) -> {
          positions.remove(player);
          return positions.isEmpty() ? null : positions;
        });
  }

  @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
  public void move(PlayerMoveEvent event) {
    Location from = event.getFrom(), to = event.getTo();
    if (to != null
        && (from.getX() != to.getX()
            || from.getY() != to.getY()
            || from.getZ() != to.getZ()
            || !from.getWorld().equals(to.getWorld()))) update(event.getPlayer(), to);
  }

  @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
  public void teleport(PlayerTeleportEvent event) {
    if (event.getTo() != null) update(event.getPlayer(), event.getTo());
  }

  @EventHandler(priority = EventPriority.MONITOR)
  public void join(PlayerJoinEvent event) {
    update(event.getPlayer(), event.getPlayer().getLocation());
  }

  @EventHandler(priority = EventPriority.MONITOR)
  public void respawn(PlayerRespawnEvent event) {
    update(event.getPlayer(), event.getRespawnLocation());
  }

  @EventHandler(priority = EventPriority.MONITOR)
  public void changedWorld(PlayerChangedWorldEvent event) {
    update(event.getPlayer(), event.getPlayer().getLocation());
  }

  @EventHandler(priority = EventPriority.MONITOR)
  public void quit(PlayerQuitEvent event) {
    UUID id = event.getPlayer().getUniqueId();
    players.computeIfPresent(
        id,
        (key, previous) -> {
          removeFromWorld(previous.world, id);
          return null;
        });
  }

  public String nearby(Location at, double radius) {
    var positions = worlds.get(at.getWorld().getUID());
    if (positions == null) return null;
    double squared = radius * radius;
    for (Position position : positions.values()) {
      double x = position.x - at.getX(), y = position.y - at.getY(), z = position.z - at.getZ();
      if (x * x + y * y + z * z < squared) return position.name;
    }
    return null;
  }
}
