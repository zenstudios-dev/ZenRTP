package com.zenstudios.zenrtp.api.event;

import com.zenstudios.zenrtp.api.RtpProfileView;
import java.util.Objects;
import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;

/** Fired before a random teleportation search begins. */
public final class RandomTeleportRequestEvent extends Event implements Cancellable {
  private static final HandlerList HANDLERS = new HandlerList();
  private final Player player;
  private final RtpProfileView profile;
  private boolean cancelled;

  public RandomTeleportRequestEvent(Player player, RtpProfileView profile, boolean async) {
    super(async);
    this.player = Objects.requireNonNull(player, "player");
    this.profile = Objects.requireNonNull(profile, "profile");
  }

  public Player getPlayer() {
    return player;
  }

  public RtpProfileView getProfile() {
    return profile;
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
