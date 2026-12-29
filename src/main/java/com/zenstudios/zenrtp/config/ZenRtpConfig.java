package com.zenstudios.zenrtp.config;

import com.zenstudios.zenlib.api.config.ConfigMigration;
import com.zenstudios.zenlib.api.config.ConfigNode;
import com.zenstudios.zenlib.api.config.ConfigSchema;
import com.zenstudios.zenlib.api.config.MutableConfigNode;
import com.zenstudios.zenlib.api.config.ValidationContext;
import com.zenstudios.zenrtp.domain.RtpProfile;
import com.zenstudios.zenrtp.domain.RtpShape;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.bukkit.Material;

/** Immutable validated ZenRTP configuration model with automated v1 -> v2 migration. */
public record ZenRtpConfig(
    String defaultProfile,
    Map<String, RtpProfile> profiles,
    Set<String> worldBlacklist,
    Set<String> worldWhitelist,
    int maxConcurrentChunkLoads,
    int preloadRadius,
    boolean cancelOnMove,
    double movementTolerance,
    boolean cancelOnDamage,
    boolean cancelOnDeath,
    boolean actionBarCountdown,
    int dailyLimit,
    boolean requireCosts,
    boolean failClosedEconomy,
    boolean refundOnFailure,
    int spawnRadius,
    int blindnessSeconds,
    int nauseaSeconds,
    int invulnerabilitySeconds,
    int fireResistanceSeconds,
    boolean enableTitles,
    int titleFadeInTicks,
    int titleStayTicks,
    int titleFadeOutTicks,
    boolean enableSounds,
    String requestSound,
    String teleportSound,
    String cancelSound,
    Set<Material> unsafeBlocks,
    boolean logTeleports,
    boolean debug) {

  public static final int CURRENT_SCHEMA_VERSION = 2;

  public Optional<RtpProfile> findProfile(String name) {
    if (name == null || name.isBlank()) {
      return Optional.ofNullable(profiles.get(defaultProfile.toLowerCase(Locale.ROOT)));
    }
    return Optional.ofNullable(profiles.get(name.trim().toLowerCase(Locale.ROOT)));
  }

  public boolean isWorldAllowed(String worldName) {
    if (worldBlacklist.contains(worldName)) {
      return false;
    }
    return worldWhitelist.isEmpty() || worldWhitelist.contains(worldName);
  }

  public static ConfigSchema<ZenRtpConfig> schema() {
    return ConfigSchema.builder(CURRENT_SCHEMA_VERSION, ZenRtpConfig::map)
        .addMigration(v1ToV2Migration())
        .build();
  }

  private static ConfigMigration v1ToV2Migration() {
    return new ConfigMigration() {
      @Override
      public int fromVersion() {
        return 1;
      }

      @Override
      public int toVersion() {
        return 2;
      }

      @Override
      public void migrate(MutableConfigNode root) {
        // Migrate legacy v1 top-level radius/cooldown/delay settings into profiles.default.
        root.setIfAbsent("default-profile", "default");
        root.setIfAbsent("profiles.default.world", "world");
        root.setIfAbsent("profiles.default.display-name", "Wilderness");
        root.setIfAbsent("profiles.default.shape", "CIRCLE");
        root.setIfAbsent("profiles.default.center-x", root.getInt("center-x", 0));
        root.setIfAbsent("profiles.default.center-z", root.getInt("center-z", 0));
        root.setIfAbsent("profiles.default.min-radius", root.getInt("min-distance", 1000));
        root.setIfAbsent("profiles.default.max-radius", root.getInt("max-distance", 10000));
        root.setIfAbsent("profiles.default.min-y", root.getInt("min-y", 60));
        root.setIfAbsent("profiles.default.max-y", root.getInt("max-y", 120));
        root.setIfAbsent(
            "profiles.default.safe-location-check", root.getBoolean("safe-location-check", true));
        root.setIfAbsent(
            "profiles.default.require-sky-visibility",
            root.getBoolean("require-sky-visibility", true));
        root.setIfAbsent("profiles.default.generate-chunks", true);
        root.setIfAbsent("profiles.default.cooldown", root.getInt("cooldown", 30));
        root.setIfAbsent("profiles.default.warmup", root.getInt("teleport-delay", 3));
        root.setIfAbsent("profiles.default.currency-cost", root.getDouble("currency-cost", 0.0));
        root.setIfAbsent("profiles.default.hunger-cost", root.getInt("hunger-cost", 0));
        root.setIfAbsent("profiles.default.xp-cost", root.getInt("xp-cost", 0));
        root.setIfAbsent("profiles.default.max-attempts", root.getInt("max-attempts", 100));
        root.setIfAbsent("profiles.default.timeout-seconds", 15);

        // Migrate any legacy per-world-settings entries into named profiles.
        root.findSection("per-world-settings")
            .ifPresent(perWorld -> {
              for (String worldName : perWorld.keys()) {
                perWorld
                    .findSection(worldName)
                    .ifPresent(ws -> {
                      String base = "profiles." + worldName;
                      root.setIfAbsent(base + ".world", worldName);
                      root.setIfAbsent(base + ".shape", "CIRCLE");
                      root.setIfAbsent(
                          base + ".min-radius",
                          ws.getInt("min-distance", root.getInt("min-distance", 1000)));
                      root.setIfAbsent(
                          base + ".max-radius",
                          ws.getInt("max-distance", root.getInt("max-distance", 10000)));
                      root.setIfAbsent(
                          base + ".min-y", ws.getInt("min-y", root.getInt("min-y", 60)));
                      root.setIfAbsent(
                          base + ".max-y", ws.getInt("max-y", root.getInt("max-y", 120)));
                      root.setIfAbsent(
                          base + ".require-sky-visibility",
                          ws.getBoolean(
                              "require-sky-visibility",
                              root.getBoolean("require-sky-visibility", true)));
                    });
              }
            });

        root.setIfAbsent("movement-tolerance", 0.35);
        root.setIfAbsent("cancel-on-damage", true);
        root.setIfAbsent("cancel-on-death", true);
        root.setIfAbsent("action-bar-countdown", true);
        root.setIfAbsent("fail-closed-economy", true);
        root.setIfAbsent("refund-on-failure", true);
        root.remove("asynchronous-chunk-loading");
      }
    };
  }

  private static ZenRtpConfig map(ConfigNode root, ValidationContext v) {
    String defaultProfile =
        v.requireNonBlank("default-profile", root.getString("default-profile", "default"));

    Map<String, RtpProfile> profiles = new LinkedHashMap<>();
    var profilesSection = root.findSection("profiles");
    if (profilesSection.isEmpty() || profilesSection.get().keys().isEmpty()) {
      v.error("profiles", "must define at least one profile");
    } else {
      for (String name : profilesSection.get().keys()) {
        profilesSection
            .get()
            .findSection(name)
            .ifPresent(
                sec -> profiles.put(name.toLowerCase(Locale.ROOT), parseProfile(name, sec, v)));
      }
    }
    if (!profiles.isEmpty() && !profiles.containsKey(defaultProfile.toLowerCase(Locale.ROOT))) {
      v.error("default-profile", "references unknown profile '" + defaultProfile + "'");
    }

    int maxConcurrent =
        v.requireRange(
            "max-concurrent-chunk-loads", root.getInt("max-concurrent-chunk-loads", 4), 1, 32);
    int preloadRadius = v.requireRange("preload-radius", root.getInt("preload-radius", 1), 0, 4);
    boolean cancelMove = root.getBoolean("cancel-on-move", true);
    double moveTol =
        v.requireNonNegative("movement-tolerance", root.getDouble("movement-tolerance", 0.35));
    boolean cancelDamage = root.getBoolean("cancel-on-damage", true);
    boolean cancelDeath = root.getBoolean("cancel-on-death", true);
    boolean actionBar = root.getBoolean("action-bar-countdown", true);
    int dailyLimit = v.requireRange("daily-limit", root.getInt("daily-limit", 0), 0, 10000);
    boolean requireCosts = root.getBoolean("require-costs", false);
    boolean failClosed = root.getBoolean("fail-closed-economy", true);
    boolean refund = root.getBoolean("refund-on-failure", true);
    int spawnRadius = v.requireRange("spawn-radius", root.getInt("spawn-radius", 0), 0, 100000);

    int blind = v.requireRange("blindness-duration", root.getInt("blindness-duration", 1), 0, 600);
    int nausea = v.requireRange("nausea-duration", root.getInt("nausea-duration", 0), 0, 600);
    int invuln =
        v.requireRange(
            "invulnerability-seconds", root.getInt("invulnerability-seconds", 2), 0, 600);
    int fireRes =
        v.requireRange(
            "fire-resistance-seconds", root.getInt("fire-resistance-seconds", 0), 0, 600);

    boolean titles = root.getBoolean("enable-titles", true);
    int fadeIn = v.requireRange("title-fade-in", root.getInt("title-fade-in", 10), 0, 200);
    int stay = v.requireRange("title-stay", root.getInt("title-stay", 40), 0, 1200);
    int fadeOut = v.requireRange("title-fade-out", root.getInt("title-fade-out", 10), 0, 200);

    boolean sounds = root.getBoolean("enable-sounds", true);
    String reqSound = root.getString("request-sound", "BLOCK_NOTE_BLOCK_PLING");
    String tpSound = root.getString("teleport-sound", "ENTITY_ENDERMAN_TELEPORT");
    String cancelSound = root.getString("cancel-sound", "BLOCK_NOTE_BLOCK_BASS");

    Set<Material> unsafe = parseMaterials(root.getStringList("unsafe-blocks"));

    return new ZenRtpConfig(
        defaultProfile,
        Map.copyOf(profiles),
        Set.copyOf(root.getStringList("world-blacklist")),
        Set.copyOf(root.getStringList("world-whitelist")),
        maxConcurrent,
        preloadRadius,
        cancelMove,
        moveTol,
        cancelDamage,
        cancelDeath,
        actionBar,
        dailyLimit,
        requireCosts,
        failClosed,
        refund,
        spawnRadius,
        blind,
        nausea,
        invuln,
        fireRes,
        titles,
        fadeIn,
        stay,
        fadeOut,
        sounds,
        reqSound,
        tpSound,
        cancelSound,
        unsafe,
        root.getBoolean("log-teleports", false),
        root.getBoolean("debug", false));
  }

  private static RtpProfile parseProfile(String name, ConfigNode sec, ValidationContext v) {
    String prefix = "profiles." + name + ".";
    String world = v.requireNonBlank(prefix + "world", sec.getString("world", "world"));
    int minR = v.requireRange(prefix + "min-radius", sec.getInt("min-radius", 1000), 0, 29_000_000);
    int maxR =
        v.requireRange(
            prefix + "max-radius", sec.getInt("max-radius", 10000), Math.max(1, minR), 29_000_000);
    int maxZ =
        v.requireRange(
            prefix + "max-radius-z",
            sec.getInt("max-radius-z", maxR),
            Math.max(1, minR),
            29_000_000);
    RtpShape shape = parseShape(sec.getString("shape", "CIRCLE"), prefix + "shape", v);
    int minY = v.requireRange(prefix + "min-y", sec.getInt("min-y", -60), -64, 319);
    int maxY = v.requireRange(prefix + "max-y", sec.getInt("max-y", 256), minY, 320);

    return new RtpProfile(
        name,
        world,
        sec.getString("display-name", name),
        sec.getString("description", ""),
        sec.getString("permission", ""),
        sec.getInt("center-x", 0),
        sec.getInt("center-z", 0),
        minR,
        maxR,
        maxZ,
        shape,
        minY,
        maxY,
        sec.getBoolean("safe-location-check", true),
        sec.getBoolean("require-sky-visibility", true),
        sec.getBoolean("generate-chunks", true),
        normalizeLowerSet(sec.getStringList("allowed-biomes")),
        normalizeLowerSet(sec.getStringList("denied-biomes")),
        v.requireRange(prefix + "cooldown", sec.getInt("cooldown", 30), 0, 86400),
        v.requireRange(prefix + "warmup", sec.getInt("warmup", 3), 0, 600),
        v.requireNonNegative(prefix + "currency-cost", sec.getDouble("currency-cost", 0.0)),
        v.requireRange(prefix + "hunger-cost", sec.getInt("hunger-cost", 0), 0, 20),
        v.requireRange(prefix + "xp-cost", sec.getInt("xp-cost", 0), 0, 1000),
        v.requireRange(prefix + "max-attempts", sec.getInt("max-attempts", 64), 1, 1000),
        v.requireRange(prefix + "timeout-seconds", sec.getInt("timeout-seconds", 15), 2, 120));
  }

  private static RtpShape parseShape(String raw, String path, ValidationContext v) {
    try {
      return RtpShape.valueOf(raw.trim().toUpperCase(Locale.ROOT));
    } catch (IllegalArgumentException ignored) {
      v.error(path, "must be one of CIRCLE, ANNULUS, SQUARE, RECTANGLE (got " + raw + ")");
      return RtpShape.CIRCLE;
    }
  }

  private static Set<String> normalizeLowerSet(List<String> list) {
    Set<String> set = new HashSet<>();
    for (String s : list) {
      if (s != null && !s.isBlank()) {
        set.add(s.trim().toLowerCase(Locale.ROOT));
      }
    }
    return Set.copyOf(set);
  }

  private static Set<Material> parseMaterials(List<String> entries) {
    if (entries.isEmpty()) {
      return defaultUnsafeMaterials();
    }
    Set<Material> parsed = new HashSet<>();
    for (String entry : entries) {
      Material m = Material.matchMaterial(entry.trim());
      if (m != null) {
        parsed.add(m);
      }
    }
    return parsed.isEmpty() ? defaultUnsafeMaterials() : Set.copyOf(parsed);
  }

  public static Set<Material> defaultUnsafeMaterials() {
    return Set.of(
        Material.LAVA,
        Material.WATER,
        Material.FIRE,
        Material.SOUL_FIRE,
        Material.CACTUS,
        Material.MAGMA_BLOCK,
        Material.SWEET_BERRY_BUSH,
        Material.WITHER_ROSE,
        Material.POWDER_SNOW,
        Material.CAMPFIRE,
        Material.SOUL_CAMPFIRE,
        Material.POINTED_DRIPSTONE);
  }
}
