package com.zenstudios.zenrtp.config;

import static org.junit.jupiter.api.Assertions.*;

import com.zenstudios.zenlib.internal.YamlConfigService;
import com.zenstudios.zenlib.internal.YamlMessageService;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

final class ZenRtpMigrationTest {

  @Test
  void migratesLegacyV1ConfigAndPerWorldSettingsWithBackup(@TempDir Path tempDir) throws Exception {
    Path configFile = tempDir.resolve("config.yml");
    Files.writeString(
        configFile,
        """
        min-distance: 500
        max-distance: 7500
        cooldown: 45
        teleport-delay: 5
        currency-cost: 25.5
        max-attempts: 80
        asynchronous-chunk-loading: true
        per-world-settings:
          resource_world:
            min-distance: 200
            max-distance: 3000
            require-sky-visibility: false
        """);

    var managed = new YamlConfigService().load(configFile, null, ZenRtpConfig.schema());
    ZenRtpConfig cfg = managed.current();

    assertEquals(2, managed.schemaVersion());
    assertTrue(Files.exists(tempDir.resolve("config.yml.v1.bak")));
    var def = cfg.findProfile("default").orElseThrow();
    assertEquals(500, def.minRadius());
    assertEquals(7500, def.maxRadius());
    assertEquals(45, def.cooldownSeconds());
    assertEquals(5, def.warmupSeconds());
    assertEquals(25.5, def.currencyCost());
    assertEquals(80, def.maxAttempts());

    var resource = cfg.findProfile("resource_world").orElseThrow();
    assertEquals("resource_world", resource.targetWorld());
    assertEquals(200, resource.minRadius());
    assertEquals(3000, resource.maxRadius());
    assertFalse(resource.requireSkyVisibility());
  }

  @Test
  void invalidReloadPreservesPreviousValidSnapshot(@TempDir Path tempDir) throws Exception {
    Path configFile = tempDir.resolve("config.yml");
    Files.writeString(
        configFile,
        """
        schema-version: 2
        default-profile: "default"
        profiles:
          default:
            world: "world"
            shape: "CIRCLE"
            min-radius: 100
            max-radius: 500
        """);

    var managed = new YamlConfigService().load(configFile, null, ZenRtpConfig.schema());
    ZenRtpConfig initial = managed.current();
    assertEquals(500, initial.findProfile("default").orElseThrow().maxRadius());

    Files.writeString(
        configFile,
        """
        schema-version: 2
        default-profile: "missing_profile"
        profiles:
          default:
            world: "world"
            shape: "NOT_A_SHAPE"
        """);

    var result = managed.reload();
    assertFalse(result.success());
    assertFalse(result.errors().isEmpty());
    assertSame(initial, managed.current());
  }

  @Test
  void bundledEnglishMessagesAreValidMiniMessage(@TempDir Path tempDir) {
    var bundle =
        new YamlMessageService()
            .load(
                tempDir.resolve("messages"),
                Locale.US,
                "prefix",
                Map.of("en_US", () -> getClass().getResourceAsStream("/messages/en_US.yml")));
    assertNotNull(bundle.renderRaw("teleport-success"));
    assertNotNull(bundle.renderRaw("profiles-entry"));
    assertNotNull(bundle.renderRaw("help-body"));
  }
}
