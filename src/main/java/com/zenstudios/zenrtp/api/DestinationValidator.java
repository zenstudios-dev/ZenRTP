package com.zenstudios.zenrtp.api;

import org.bukkit.Location;
import org.bukkit.entity.Player;

/**
 * Extension point allowing third-party plugins (such as claim or protection plugins) to reject
 * candidate random teleport destinations.
 *
 * <p><strong>Thread ownership:</strong> Invoked on the region thread owning {@code candidate}.
 */
@FunctionalInterface
public interface DestinationValidator {

  /**
   * Returns {@code true} if {@code candidate} is permitted for {@code player} under {@code
   * profile}.
   */
  boolean isAllowed(Player player, RtpProfileView profile, Location candidate);
}
