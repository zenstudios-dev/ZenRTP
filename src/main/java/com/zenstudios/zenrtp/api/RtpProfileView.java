package com.zenstudios.zenrtp.api;

import java.util.Set;

/** Immutable public view of a configured random teleportation profile. */
public record RtpProfileView(
    String name,
    String targetWorld,
    String displayName,
    String description,
    String permission,
    int centerX,
    int centerZ,
    int minRadius,
    int maxRadius,
    String shape,
    int cooldownSeconds,
    int warmupSeconds,
    double currencyCost,
    boolean generateChunks,
    Set<String> allowedBiomes,
    Set<String> deniedBiomes) {

  public RtpProfileView {
    allowedBiomes = allowedBiomes == null ? Set.of() : Set.copyOf(allowedBiomes);
    deniedBiomes = deniedBiomes == null ? Set.of() : Set.copyOf(deniedBiomes);
  }
}
