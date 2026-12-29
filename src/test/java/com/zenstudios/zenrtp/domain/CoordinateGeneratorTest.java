package com.zenstudios.zenrtp.domain;

import static org.junit.jupiter.api.Assertions.*;

import com.zenstudios.zenrtp.domain.CoordinateGenerator.BorderBounds;
import java.util.Optional;
import java.util.Random;
import java.util.Set;
import org.junit.jupiter.api.Test;

final class CoordinateGeneratorTest {

  private static RtpProfile profile(RtpShape shape, int cx, int cz, int minR, int maxR, int maxZ) {
    return new RtpProfile(
        "test", "world", "Test", "", "", cx, cz, minR, maxR, maxZ, shape, -60, 256, true, true,
        true, Set.of(), Set.of(), 30, 3, 0.0, 0, 0, 64, 15);
  }

  @Test
  void circleSamplingIsAreaUniformWithoutCenterBias() {
    RtpProfile p = profile(RtpShape.CIRCLE, 0, 0, 0, 1000, 1000);
    BorderBounds border = new BorderBounds(-100_000, 100_000, -100_000, 100_000);
    Random rng = new Random(42L);
    int innerCount = 0;
    int total = 10_000;
    for (int i = 0; i < total; i++) {
      CandidateCoordinate c = CoordinateGenerator.nextCandidate(p, border, rng, 8).orElseThrow();
      double dist = Math.hypot(c.x(), c.z());
      assertTrue(dist <= 1001.5, "distance exceeded maxRadius: " + dist);
      // Area of r <= 500 is 25% of area of r <= 1000. Linear r sampling would give ~50%.
      if (dist <= 500.0) {
        innerCount++;
      }
    }
    double ratio = (double) innerCount / total;
    assertTrue(ratio > 0.22 && ratio < 0.28, "Expected ~0.25 area-uniform ratio, got " + ratio);
  }

  @Test
  void annulusRespectsMinimumAndMaximumRadius() {
    RtpProfile p = profile(RtpShape.ANNULUS, 100, -200, 500, 1500, 1500);
    BorderBounds border = new BorderBounds(-100_000, 100_000, -100_000, 100_000);
    Random rng = new Random(7L);
    for (int i = 0; i < 1000; i++) {
      CandidateCoordinate c = CoordinateGenerator.nextCandidate(p, border, rng, 8).orElseThrow();
      double dist = Math.hypot(c.x() - 100, c.z() + 200);
      assertTrue(dist >= 498.5 && dist <= 1501.5, "Out of annulus bounds: " + dist);
    }
  }

  @Test
  void squareAndRectangleRespectBounds() {
    BorderBounds border = new BorderBounds(-100_000, 100_000, -100_000, 100_000);
    Random rng = new Random(99L);

    RtpProfile sq = profile(RtpShape.SQUARE, 0, 0, 200, 500, 500);
    for (int i = 0; i < 500; i++) {
      CandidateCoordinate c = CoordinateGenerator.nextCandidate(sq, border, rng, 8).orElseThrow();
      int chebyshev = Math.max(Math.abs(c.x()), Math.abs(c.z()));
      assertTrue(chebyshev >= 200 && chebyshev <= 500, "Chebyshev out of range: " + chebyshev);
    }

    RtpProfile rect = profile(RtpShape.RECTANGLE, 50, -50, 0, 300, 600);
    for (int i = 0; i < 500; i++) {
      CandidateCoordinate c = CoordinateGenerator.nextCandidate(rect, border, rng, 8).orElseThrow();
      assertTrue(Math.abs(c.x() - 50) <= 300);
      assertTrue(Math.abs(c.z() + 50) <= 600);
    }
  }

  @Test
  void rejectsCoordinatesOutsideWorldBorderBeforeChunkLoad() {
    RtpProfile p = profile(RtpShape.ANNULUS, 0, 0, 5000, 6000, 6000);
    BorderBounds tinyBorder = new BorderBounds(-100, 100, -100, 100);
    Optional<CandidateCoordinate> candidate =
        CoordinateGenerator.nextCandidate(p, tinyBorder, new Random(1L), 16);
    assertTrue(candidate.isEmpty());
  }
}
