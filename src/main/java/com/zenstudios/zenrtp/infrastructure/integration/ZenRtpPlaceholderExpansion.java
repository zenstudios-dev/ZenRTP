package com.zenstudios.zenrtp.infrastructure.integration;

import com.zenstudios.zenrtp.application.RtpService;
import java.util.Objects;
import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import org.bukkit.OfflinePlayer;

/** Optional PlaceholderAPI expansion isolated from core ZenRTP business logic. */
public final class ZenRtpPlaceholderExpansion extends PlaceholderExpansion {

  private final String version;
  private final RtpService service;

  public ZenRtpPlaceholderExpansion(String version, RtpService service) {
    this.version = Objects.requireNonNull(version, "version");
    this.service = Objects.requireNonNull(service, "service");
  }

  @Override
  public String getIdentifier() {
    return "zenrtp";
  }

  @Override
  public String getAuthor() {
    return "Zen Studios";
  }

  @Override
  public String getVersion() {
    return version;
  }

  @Override
  public boolean persist() {
    return true;
  }

  @Override
  public String onRequest(OfflinePlayer player, String params) {
    if (player == null || params == null) {
      return "";
    }
    return switch (params) {
      case "cooldown_remaining" ->
          String.valueOf(service.cooldownRemainingSeconds(player.getUniqueId()));
      case "searching" -> String.valueOf(service.isSearching(player.getUniqueId()));
      case "profile" -> service.activeProfileName(player.getUniqueId());
      default -> null;
    };
  }
}
