package com.zenstudios.zenrtp.api.event;

import com.zenstudios.zenrtp.api.RtpProfileView;
import java.util.Objects;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;

/** Fired when a candidate safe destination has been selected (cancelling triggers a retry). */
public final class RandomTeleportDestinationEvent extends Event implements Cancellable {
  private static final HandlerList HANDLERS = new HandlerList();
  private final Player player;
  private final RtpProfileView profile;
  private final Location destination;
  private boolean cancelled;

  public RandomTeleportDestinationEvent(
      Player player, RtpProfileView profile, Location destination, boolean async) {
    super(async);
    this.player = Objects.requireNonNull(player, "player");
    this.profile = Objects.requireNonNull(profile, "profile");
    this.destination = Objects.requireNonNull(destination, "destination").clone();
  }

  public Player getPlayer() {
    return player;
  }

  public RtpProfileView getProfile() {
    return profile;
  }

  public Location getDestination() {
    return destination.clone();
  }

  @Override
  public boolean isCancelled() {
    return cancelled;
  }

  @Override
  public void setCancelled(boolean cancel) {
    this.cancelled = cancel;
  }

  @Override
  public HandlerList getHandlers() {
    return HANDLERS;
  }

  public static HandlerList getHandlerList() {
    return HANDLERS;
  }
}
