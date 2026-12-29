package com.zenstudios.zenrtp.domain;

import com.zenstudios.zenrtp.api.RtpProfileView;
import java.util.Objects;
import java.util.Set;

/** Immutable domain configuration for a named random teleportation profile. */
public record RtpProfile(
    String name,
    String targetWorld,
    String displayName,
    String description,
    String permission,
    int centerX,
    int centerZ,
    int minRadius,
    int maxRadius,
    int maxRadiusZ,
    RtpShape shape,
    int minY,
    int maxY,
    boolean safeLocationCheck,
    boolean requireSkyVisibility,
    boolean generateChunks,
    Set<String> allowedBiomes,
    Set<String> deniedBiomes,
    int cooldownSeconds,
    int warmupSeconds,
    double currencyCost,
    int hungerCost,
    int xpCost,
    int maxAttempts,
    int timeoutSeconds) {

  public RtpProfile {
    Objects.requireNonNull(name, "name");
    Objects.requireNonNull(targetWorld, "targetWorld");
    Objects.requireNonNull(shape, "shape");
    displayName = displayName == null || displayName.isBlank() ? name : displayName;
    description = description == null ? "" : description;
    permission = permission == null ? "" : permission;
    allowedBiomes = allowedBiomes == null ? Set.of() : Set.copyOf(allowedBiomes);
    deniedBiomes = deniedBiomes == null ? Set.of() : Set.copyOf(deniedBiomes);
  }

  public RtpProfileView toView() {
    return new RtpProfileView(
        name,
        targetWorld,
        displayName,
        description,
        permission,
        centerX,
        centerZ,
        minRadius,
        maxRadius,
        shape.name(),
        cooldownSeconds,
        warmupSeconds,
        currencyCost,
        generateChunks,
        allowedBiomes,
        deniedBiomes);
  }
}
