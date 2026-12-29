package me.maybeizen.ZenRTP.manager;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.time.*;
import java.util.UUID;
import me.maybeizen.ZenRTP.config.ConfigManager;
import org.junit.jupiter.api.Test;

class CooldownManagerTest {
  static final class TestClock extends Clock {
    Instant instant = Instant.parse("2026-10-24T23:59:59Z");

    public Instant instant() {
      return instant;
    }

    public ZoneId getZone() {
      return ZoneOffset.UTC;
    }

    public Clock withZone(ZoneId zone) {
      return Clock.fixed(instant, zone);
    }
  }

  @Test
  void cooldownExpiresAtBoundaryAndRoundsRemainingUp() {
    TestClock clock = new TestClock();
    CooldownManager manager = new CooldownManager(mock(ConfigManager.class), clock);
    UUID id = UUID.randomUUID();
    manager.setCooldown(id, 2);
    assertEquals(2, manager.getRemainingSeconds(id));
    clock.instant = clock.instant.plusMillis(1501);
    assertEquals(1, manager.getRemainingSeconds(id));
    assertTrue(manager.isOnCooldown(id));
    clock.instant = clock.instant.plusMillis(499);
    assertFalse(manager.isOnCooldown(id));
    assertEquals(0, manager.getRemainingSeconds(id));
  }

  @Test
  void dailyLimitResetsAtClockMidnight() {
    TestClock clock = new TestClock();
    CooldownManager manager = new CooldownManager(mock(ConfigManager.class), clock);
    UUID id = UUID.randomUUID();
    assertTrue(manager.canUseDaily(id, 1));
    manager.incrementDailyUse(id, 1);
    assertFalse(manager.canUseDaily(id, 1));
    clock.instant = clock.instant.plusSeconds(1);
    assertTrue(manager.canUseDaily(id, 1));
    assertTrue(manager.canUseDaily(id, 0));
  }

  @Test
  void housekeepingPrunesIdleExpiredEntriesAndKeepsActiveCooldowns() {
    TestClock clock = new TestClock();
    CooldownManager manager = new CooldownManager(mock(ConfigManager.class), clock);
    UUID expired = UUID.randomUUID(), active = UUID.randomUUID();
    manager.setCooldown(expired, 1);
    manager.setCooldown(active, 10);
    clock.instant = clock.instant.plusSeconds(2);
    assertEquals(1, manager.pruneExpired());
    assertEquals(0, manager.pruneExpired());
    assertTrue(manager.isOnCooldown(active));
  }
}
