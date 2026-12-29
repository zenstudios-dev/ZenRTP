package com.zenstudios.zenrtp.api.event;

import com.zenstudios.zenrtp.api.RtpProfileView;
import java.util.Objects;
import java.util.UUID;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;

/** Fired when a random teleport fails (search exhausted, timeout, or teleport error). */
public final class RandomTeleportFailEvent extends Event {
  private static final HandlerList HANDLERS = new HandlerList();
  private final UUID playerId;
  private final RtpProfileView profile;
  private final String reason;

  public RandomTeleportFailEvent(
      UUID playerId, RtpProfileView profile, String reason, boolean async) {
    super(async);
    this.playerId = Objects.requireNonNull(playerId, "playerId");
    this.profile = Objects.requireNonNull(profile, "profile");
    this.reason = reason == null ? "" : reason;
  }

  public UUID getPlayerId() {
    return playerId;
  }

  public RtpProfileView getProfile() {
    return profile;
  }

  public String getReason() {
    return reason;
  }

  @Override
  public HandlerList getHandlers() {
    return HANDLERS;
  }

  public static HandlerList getHandlerList() {
    return HANDLERS;
  }
}
