package com.zenstudios.zenrtp.paper;

import com.zenstudios.zenrtp.application.RtpService;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.world.WorldUnloadEvent;

/** Paper event listener forwarding cancellation and cleanup signals to {@link RtpService}. */
public final class ZenRtpListeners implements Listener {

  private final RtpService service;

  public ZenRtpListeners(RtpService service) {
    this.service = service;
  }

  @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
  public void onMove(PlayerMoveEvent event) {
    if (event.getTo() == null) {
      return;
    }
    if (event.getFrom().getX() == event.getTo().getX()
        && event.getFrom().getY() == event.getTo().getY()
        && event.getFrom().getZ() == event.getTo().getZ()) {
      return;
    }
    service.handleMovement(event.getPlayer(), event.getTo());
  }

  @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
  public void onDamage(EntityDamageEvent event) {
    if (event.getEntity() instanceof Player player) {
      service.handleDamage(player);
    }
  }

  @EventHandler(priority = EventPriority.MONITOR)
  public void onDeath(PlayerDeathEvent event) {
    service.handleDeath(event.getEntity());
  }

  @EventHandler
  public void onQuit(PlayerQuitEvent event) {
    service.handleQuit(event.getPlayer().getUniqueId());
  }

  @EventHandler
  public void onWorldUnload(WorldUnloadEvent event) {
    service.handleWorldUnload(event.getWorld().getName());
  }
}
