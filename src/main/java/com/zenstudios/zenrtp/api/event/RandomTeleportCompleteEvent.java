package com.zenstudios.zenrtp.api.event;

import com.zenstudios.zenrtp.api.RtpProfileView;
import java.util.Objects;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;

/** Fired when a random teleport completes successfully. */
public final class RandomTeleportCompleteEvent extends Event {
  private static final HandlerList HANDLERS = new HandlerList();
  private final Player player;
  private final RtpProfileView profile;
  private final Location destination;
  private final long durationMillis;

  public RandomTeleportCompleteEvent(
      Player player,
      RtpProfileView profile,
      Location destination,
      long durationMillis,
      boolean async) {
    super(async);
    this.player = Objects.requireNonNull(player, "player");
    this.profile = Objects.requireNonNull(profile, "profile");
    this.destination = Objects.requireNonNull(destination, "destination").clone();
    this.durationMillis = durationMillis;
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

  public long getDurationMillis() {
    return durationMillis;
  }

  @Override
  public HandlerList getHandlers() {
    return HANDLERS;
  }

  public static HandlerList getHandlerList() {
    return HANDLERS;
  }
}
