package com.zenstudios.zenrtp.api;

import java.util.Collection;
import java.util.Optional;
import java.util.UUID;
import org.bukkit.entity.Player;

/**
 * Public developer API for ZenRTP, registered in Paper's {@link org.bukkit.plugin.ServicesManager}.
 *
 * <p><strong>Thread safety:</strong> All query methods and validator registrations are thread-safe.
 * {@link #requestRandomTeleport} schedules player and region work asynchronously via ZenLib.
 */
public interface ZenRtpApi {

  /**
   * Initiates a random teleport for {@code player} using the named profile (or default if null).
   */
  boolean requestRandomTeleport(Player player, String profileName);

  /** Cancels any active random teleport search or warmup for {@code playerId}. */
  boolean cancelTeleport(UUID playerId);

  /** Returns whether {@code playerId} currently has an active random teleport operation. */
  boolean isSearching(UUID playerId);

  /** Returns an unmodifiable collection of all configured profiles. */
  Collection<RtpProfileView> getProfiles();

  /** Looks up a configured profile by name (case-insensitive). */
  Optional<RtpProfileView> findProfile(String name);

  /** Registers an additional custom destination validator. */
  void registerDestinationValidator(DestinationValidator validator);

  /** Unregisters a previously registered custom destination validator. */
  void unregisterDestinationValidator(DestinationValidator validator);
}
