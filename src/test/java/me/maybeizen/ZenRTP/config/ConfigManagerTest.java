package me.maybeizen.ZenRTP.config;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import me.maybeizen.ZenRTP.ZenRTP;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

class ConfigManagerTest {
  @Test
  void reloadPublishesValidatedSnapshotAndRetainsFrozenSearchSettings() {
    ZenRTP plugin = mock(ZenRTP.class);
    YamlConfiguration first = new YamlConfiguration();
    first.set("preload-radius", 1000);
    first.set("teleport-delay", -10);
    first.set("per-world-settings.world.min-distance", 20);
    first.set("per-world-settings.world.max-distance", 10);
    when(plugin.getConfig()).thenReturn(first);
    ConfigManager manager = new ConfigManager(plugin);
    ConfigManager frozen = manager.snapshot();
    assertEquals(8, manager.getPreloadRadius());
    assertEquals(0, manager.getTeleportDelay());
    assertEquals(20, manager.getMaxDistance("world"));
    YamlConfiguration second = new YamlConfiguration();
    second.set("per-world-settings.world.min-distance", 50);
    when(plugin.getConfig()).thenReturn(second);
    manager.reload();
    assertEquals(50, manager.getMinDistance("world"));
    assertEquals(20, frozen.getMinDistance("world"));
  }

  @org.junit.jupiter.api.Test
  void concurrencyLimitsAreValidatedAndSnapshotsStayImmutable() {
    ZenRTP plugin = mock(ZenRTP.class);
    YamlConfiguration yaml = new YamlConfiguration();
    yaml.set("max-concurrent-chunk-loads", 100);
    when(plugin.getConfig()).thenReturn(yaml);
    ConfigManager manager = new ConfigManager(plugin);
    ConfigManager snapshot = manager.snapshot();
    assertEquals(32, manager.getMaxConcurrentChunkLoads());
    yaml.set("max-concurrent-chunk-loads", 0);
    manager.reload();
    assertEquals(1, manager.getMaxConcurrentChunkLoads());
    assertEquals(32, snapshot.getMaxConcurrentChunkLoads());
  }
}
