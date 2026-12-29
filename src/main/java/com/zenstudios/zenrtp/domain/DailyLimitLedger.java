package com.zenstudios.zenrtp.domain;

import java.time.Clock;
import java.time.LocalDate;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Thread-safe per-player UTC daily usage counter. */
public final class DailyLimitLedger {

  private record Usage(LocalDate day, int count) {}

  private final Clock clock;
  private final ConcurrentHashMap<UUID, Usage> usage = new ConcurrentHashMap<>();

  public DailyLimitLedger(Clock clock) {
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  public boolean canUse(UUID playerId, int dailyLimit) {
    if (dailyLimit <= 0) {
      return true;
    }
    LocalDate today = LocalDate.now(clock);
    Usage current = usage.get(playerId);
    return current == null || !current.day().equals(today) || current.count() < dailyLimit;
  }

  public void recordUse(UUID playerId, int dailyLimit) {
    if (dailyLimit <= 0) {
      return;
    }
    LocalDate today = LocalDate.now(clock);
    usage.compute(
        playerId,
        (id, existing) -> {
          if (existing == null || !existing.day().equals(today)) {
            return new Usage(today, 1);
          }
          return new Usage(today, existing.count() + 1);
        });
  }

  public int pruneStale() {
    LocalDate today = LocalDate.now(clock);
    int removed = 0;
    for (var entry : usage.entrySet()) {
      if (!entry.getValue().day().equals(today) && usage.remove(entry.getKey(), entry.getValue())) {
        removed++;
      }
    }
    return removed;
  }
}
