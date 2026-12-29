package com.zenstudios.zenrtp.domain;

import static org.junit.jupiter.api.Assertions.*;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;

final class DailyLimitLedgerTest {

  @Test
  void enforcesDailyLimitAndResetsAcrossUtcMidnight() {
    AtomicReference<Instant> now = new AtomicReference<>(Instant.parse("2026-06-01T23:59:50Z"));
    Clock clock =
        new Clock() {
          @Override
          public ZoneOffset getZone() {
            return ZoneOffset.UTC;
          }

          @Override
          public Clock withZone(java.time.ZoneId zone) {
            return this;
          }

          @Override
          public Instant instant() {
            return now.get();
          }
        };

    DailyLimitLedger ledger = new DailyLimitLedger(clock);
    UUID player = UUID.randomUUID();

    assertTrue(ledger.canUse(player, 0)); // unlimited
    assertTrue(ledger.canUse(player, 2));
    ledger.recordUse(player, 2);
    assertTrue(ledger.canUse(player, 2));
    ledger.recordUse(player, 2);
    assertFalse(ledger.canUse(player, 2));

    // Advance past UTC midnight.
    now.set(Instant.parse("2026-06-02T00:00:05Z"));
    assertTrue(ledger.canUse(player, 2));
    ledger.pruneStale();
  }
}
