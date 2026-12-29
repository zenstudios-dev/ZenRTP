package com.zenstudios.zenrtp.domain;

import java.util.Objects;
import java.util.Optional;
import java.util.random.RandomGenerator;

/**
 * Pure-Java, mathematically unbiased random coordinate sampler with pre-chunk world-border and
 * Minecraft world-bound validation.
 *
 * <p>For circular and annular regions, radius is sampled via {@code sqrt(u * (R^2 - r0^2) + r0^2)}
 * so point density is uniform by area rather than biased toward the center.
 */
public final class CoordinateGenerator {

  public static final int MAX_WORLD_COORD = 29_999_983;

  /** Immutable axis-aligned world-border bounds captured cheaply before chunk loading. */
  public record BorderBounds(double minX, double maxX, double minZ, double maxZ) {
    public boolean contains(int x, int z) {
      return x >= minX && x <= maxX && z >= minZ && z <= maxZ;
    }

    public static BorderBounds worldMaximum() {
      return new BorderBounds(-MAX_WORLD_COORD, MAX_WORLD_COORD, -MAX_WORLD_COORD, MAX_WORLD_COORD);
    }
  }

  private CoordinateGenerator() {}

  /**
   * Samples a valid candidate coordinate inside both the profile shape and {@code border},
   * performing up to {@code preFilterBudget} inexpensive in-memory rejections before giving up.
   */
  public static Optional<CandidateCoordinate> nextCandidate(
      RtpProfile profile, BorderBounds border, RandomGenerator random, int preFilterBudget) {
    Objects.requireNonNull(profile, "profile");
    Objects.requireNonNull(border, "border");
    Objects.requireNonNull(random, "random");

    int budget = Math.max(1, preFilterBudget);
    for (int i = 0; i < budget; i++) {
      CandidateCoordinate candidate = sampleRaw(profile, random);
      if (Math.abs(candidate.x()) > MAX_WORLD_COORD || Math.abs(candidate.z()) > MAX_WORLD_COORD) {
        continue;
      }
      if (!border.contains(candidate.x(), candidate.z())) {
        continue;
      }
      return Optional.of(candidate);
    }
    return Optional.empty();
  }

  static CandidateCoordinate sampleRaw(RtpProfile profile, RandomGenerator random) {
    double minR = Math.max(0, profile.minRadius());
    double maxR = Math.max(minR, profile.maxRadius());
    int cx = profile.centerX();
    int cz = profile.centerZ();

    return switch (profile.shape()) {
      case CIRCLE, ANNULUS -> {
        double angle = random.nextDouble() * (Math.PI * 2.0);
        // Area-uniform radial sampling: r = sqrt(u * (R^2 - r0^2) + r0^2)
        double rSquared = minR * minR + random.nextDouble() * (maxR * maxR - minR * minR);
        double r = Math.sqrt(rSquared);
        int x = (int) Math.round(cx + Math.cos(angle) * r);
        int z = (int) Math.round(cz + Math.sin(angle) * r);
        yield new CandidateCoordinate(x, z);
      }
      case SQUARE -> {
        long maxL = (long) maxR;
        long minL = (long) minR;
        for (int tries = 0; tries < 64; tries++) {
          int dx = (int) (random.nextLong(-maxL, maxL + 1));
          int dz = (int) (random.nextLong(-maxL, maxL + 1));
          if (Math.max(Math.abs(dx), Math.abs(dz)) >= minL) {
            yield new CandidateCoordinate(cx + dx, cz + dz);
          }
        }
        yield new CandidateCoordinate(cx + (int) maxL, cz);
      }
      case RECTANGLE -> {
        long maxX = (long) maxR;
        long maxZ = Math.max(1L, profile.maxRadiusZ());
        long minL = (long) minR;
        for (int tries = 0; tries < 64; tries++) {
          int dx = (int) (random.nextLong(-maxX, maxX + 1));
          int dz = (int) (random.nextLong(-maxZ, maxZ + 1));
          if (Math.max(Math.abs(dx), Math.abs(dz)) >= minL) {
            yield new CandidateCoordinate(cx + dx, cz + dz);
          }
        }
        yield new CandidateCoordinate(cx + (int) maxX, cz);
      }
    };
  }
}
