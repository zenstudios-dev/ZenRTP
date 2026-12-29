package me.maybeizen.ZenRTP.manager;

import java.time.Clock;
import java.time.LocalDate;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import me.maybeizen.ZenRTP.config.ConfigManager;

public class CooldownManager {

  private final ConfigManager configManager;
  private final Clock clock;
  private final ConcurrentHashMap<UUID, Long> cooldowns = new ConcurrentHashMap<>();
  private final ConcurrentHashMap<UUID, DailyUsage> dailyUsage = new ConcurrentHashMap<>();

  public CooldownManager(ConfigManager configManager) {
    this(configManager, Clock.systemDefaultZone());
  }

  public CooldownManager(ConfigManager configManager, Clock clock) {
    this.configManager = configManager;
    this.clock = clock;
  }

  public boolean isOnCooldown(UUID uuid) {
    Long expiry = cooldowns.get(uuid);
    if (expiry == null) return false;

    if (clock.millis() >= expiry) {
      cooldowns.remove(uuid);
      return false;
    }

    return true;
  }

  public int getRemainingSeconds(UUID uuid) {
    Long expiry = cooldowns.get(uuid);
    if (expiry == null) return 0;

    long remaining = expiry - clock.millis();
    if (remaining <= 0) {
      cooldowns.remove(uuid);
      return 0;
    }

    return (int) Math.ceil(remaining / 1000.0);
  }

  public void setCooldown(UUID uuid) {
    setCooldown(uuid, configManager.getCooldown());
  }

  public void setCooldown(UUID uuid, int seconds) {
    if (seconds > 0) {
      cooldowns.put(uuid, clock.millis() + (seconds * 1000L));
    }
  }

  public boolean canUseDaily(UUID uuid) {
    return canUseDaily(uuid, configManager.getDailyLimit());
  }

  public boolean canUseDaily(UUID uuid, int limit) {
    if (limit <= 0) return true;

    DailyUsage usage = dailyUsage.get(uuid);
    if (usage == null) return true;

    if (!usage.date.equals(LocalDate.now(clock))) {
      dailyUsage.remove(uuid);
      return true;
    }

    return usage.count < limit;
  }

  public void incrementDailyUse(UUID uuid) {
    incrementDailyUse(uuid, configManager.getDailyLimit());
  }

  public void incrementDailyUse(UUID uuid, int limit) {
    if (limit <= 0) return;

    dailyUsage.compute(
        uuid,
        (key, existing) -> {
          LocalDate today = LocalDate.now(clock);
          if (existing == null || !existing.date.equals(today)) {
            return new DailyUsage(today, 1);
          }
          return new DailyUsage(today, existing.count + 1);
        });
  }

  /** Bound idle-player cache growth without touching any entity state. */
  public int pruneExpired() {
    long now = clock.millis();
    LocalDate today = LocalDate.now(clock);
    var removed = new java.util.concurrent.atomic.AtomicInteger();
    cooldowns.forEach(
        (id, expiry) -> {
          if (expiry <= now && cooldowns.remove(id, expiry)) removed.incrementAndGet();
        });
    dailyUsage.forEach(
        (id, usage) -> {
          if (!usage.date.equals(today) && dailyUsage.remove(id, usage)) removed.incrementAndGet();
        });
    return removed.get();
  }

  public void clearAll() {
    cooldowns.clear();
    dailyUsage.clear();
  }

  private record DailyUsage(LocalDate date, int count) {}
}
