package com.zenstudios.zenrtp.domain;

/** Pure immutable 2D block coordinate with chunk helpers. */
public record CandidateCoordinate(int x, int z) {
  public int chunkX() {
    return x >> 4;
  }

  public int chunkZ() {
    return z >> 4;
  }
}
