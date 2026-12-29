package me.maybeizen.ZenRTP.config;

import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import me.maybeizen.ZenRTP.ZenRTP;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;

public class ConfigManager {

  private final ZenRTP plugin;

  private volatile Values values;

  private record Values(
      int cooldown,
      boolean enableSounds,
      int teleportDelay,
      int maxAttempts,
      int minDistance,
      int maxDistance,
      int centerX,
      int centerZ,
      int minY,
      int maxY,
      boolean safeLocationCheck,
      boolean requireSkyVisibility,
      List<String> worldBlacklist,
      List<String> worldWhitelist,
      boolean preloadChunks,
      int preloadRadius,
      boolean cancelOnMove,
      int spawnRadius,
      boolean avoidNearPlayers,
      int avoidPlayerRadius,
      int hungerCost,
      int xpCost,
      double currencyCost,
      boolean requireCosts,
      int dailyLimit,
      boolean enableTitles,
      int titleFadeIn,
      int titleStay,
      int titleFadeOut,
      boolean enableCancelTitle,
      int blindnessDuration,
      int nauseaDuration,
      int invulnerabilitySeconds,
      int fireResistanceSeconds,
      boolean enableCancelSound,
      String cancelSound,
      boolean asyncChunkLoading,
      boolean teleportOnLogin,
      boolean logTeleports,
      boolean debug,
      Set<Material> unsafeBlocks,
      java.util.Map<String, java.util.Map<String, Object>> worlds,
      int maxConcurrentChunkLoads) {}

  private static final class Builder {
    private int maxConcurrentChunkLoads;
    private int cooldown;
    private boolean enableSounds;
    private int teleportDelay;
    private int maxAttempts;
    private int minDistance;
    private int maxDistance;
    private int centerX;
    private int centerZ;
    private int minY;
    private int maxY;
    private boolean safeLocationCheck;
    private boolean requireSkyVisibility;
    private List<String> worldBlacklist;
    private List<String> worldWhitelist;
    private boolean preloadChunks;
    private int preloadRadius;
    private boolean cancelOnMove;

    private int spawnRadius;
    private boolean avoidNearPlayers;
    private int avoidPlayerRadius;

    private int hungerCost;
    private int xpCost;
    private double currencyCost;
    private boolean requireCosts;

    private int dailyLimit;

    private boolean enableTitles;
    private int titleFadeIn;
    private int titleStay;
    private int titleFadeOut;
    private boolean enableCancelTitle;

    private int blindnessDuration;
    private int nauseaDuration;
    private int invulnerabilitySeconds;
    private int fireResistanceSeconds;
    private boolean enableCancelSound;
    private String cancelSound;

    private boolean asyncChunkLoading;
    private boolean teleportOnLogin;
    private boolean logTeleports;
    private boolean debug;

    private Set<Material> unsafeBlocks;

    private java.util.Map<String, java.util.Map<String, Object>> worlds;
  }

  public ConfigManager(ZenRTP plugin) {
    this.plugin = plugin;
    plugin.saveDefaultConfig();
    loadValues();
  }

  public void reload() {
    plugin.reloadConfig();
    loadValues();
  }

  private void loadValues() {
    Builder values = new Builder();
    FileConfiguration config = plugin.getConfig();
    var worlds = new java.util.HashMap<String, java.util.Map<String, Object>>();
    ConfigurationSection perWorld = config.getConfigurationSection("per-world-settings");
    if (perWorld != null)
      for (String name : perWorld.getKeys(false)) {
        ConfigurationSection section = perWorld.getConfigurationSection(name);
        if (section != null) worlds.put(name, java.util.Map.copyOf(section.getValues(false)));
      }
    values.worlds = java.util.Map.copyOf(worlds);

    values.cooldown = config.getInt("cooldown", 30);
    values.enableSounds = config.getBoolean("enable-sounds", true);
    values.teleportDelay = config.getInt("teleport-delay", 3);
    values.maxAttempts = config.getInt("max-attempts", 100);
    values.minDistance = config.getInt("min-distance", 1000);
    values.maxDistance = config.getInt("max-distance", 10000);
    values.centerX = config.getInt("center-x", 0);
    values.centerZ = config.getInt("center-z", 0);
    values.minY = config.getInt("min-y", 60);
    values.maxY = config.getInt("max-y", 120);
    values.safeLocationCheck = config.getBoolean("safe-location-check", true);
    values.requireSkyVisibility = config.getBoolean("require-sky-visibility", true);
    values.worldBlacklist = List.copyOf(config.getStringList("world-blacklist"));
    values.worldWhitelist = List.copyOf(config.getStringList("world-whitelist"));
    values.preloadChunks = config.getBoolean("preload-chunks", true);
    values.preloadRadius = config.getInt("preload-radius", 2);
    values.cancelOnMove = config.getBoolean("cancel-on-move", true);

    values.spawnRadius = config.getInt("spawn-radius", 0);
    values.avoidNearPlayers = config.getBoolean("avoid-near-players", false);
    values.avoidPlayerRadius = config.getInt("avoid-player-radius", 200);

    values.hungerCost = config.getInt("hunger-cost", 0);
    values.xpCost = config.getInt("xp-cost", 0);
    values.currencyCost = config.getDouble("currency-cost", 0);
    values.requireCosts = config.getBoolean("require-costs", false);

    values.dailyLimit = config.getInt("daily-limit", 0);

    values.enableTitles = config.getBoolean("enable-titles", true);
    values.titleFadeIn = config.getInt("title-fade-in", 10);
    values.titleStay = config.getInt("title-stay", 40);
    values.titleFadeOut = config.getInt("title-fade-out", 10);
    values.enableCancelTitle = config.getBoolean("enable-cancel-title", true);

    values.blindnessDuration = config.getInt("blindness-duration", 1);
    values.nauseaDuration = config.getInt("nausea-duration", 0);
    values.invulnerabilitySeconds = config.getInt("invulnerability-seconds", 2);
    values.fireResistanceSeconds = config.getInt("fire-resistance-seconds", 0);
    values.enableCancelSound = config.getBoolean("enable-cancel-sound", true);
    values.cancelSound = config.getString("cancel-sound", "BLOCK_NOTE_BLOCK_BASS");

    values.asyncChunkLoading = config.getBoolean("asynchronous-chunk-loading", true);
    values.teleportOnLogin = config.getBoolean("teleport-on-login", false);
    values.logTeleports = config.getBoolean("log-teleports", false);
    values.debug = config.getBoolean("debug", false);

    values.unsafeBlocks = loadUnsafeBlocks(config);
    values.cooldown = Math.max(0, values.cooldown);
    values.teleportDelay = Math.max(0, values.teleportDelay);
    values.maxAttempts = Math.max(1, Math.min(10000, values.maxAttempts));
    values.preloadRadius = Math.max(0, Math.min(8, values.preloadRadius));
    values.hungerCost = Math.max(0, values.hungerCost);
    values.xpCost = Math.max(0, values.xpCost);
    values.currencyCost =
        Double.isFinite(values.currencyCost) ? Math.max(0, values.currencyCost) : 0;
    values.spawnRadius = Math.max(0, values.spawnRadius);
    values.avoidPlayerRadius = Math.max(0, values.avoidPlayerRadius);
    values.blindnessDuration =
        Math.min(Integer.MAX_VALUE / 20, Math.max(0, values.blindnessDuration));
    values.nauseaDuration = Math.min(Integer.MAX_VALUE / 20, Math.max(0, values.nauseaDuration));
    values.invulnerabilitySeconds =
        Math.min(Integer.MAX_VALUE / 20, Math.max(0, values.invulnerabilitySeconds));
    values.fireResistanceSeconds =
        Math.min(Integer.MAX_VALUE / 20, Math.max(0, values.fireResistanceSeconds));
    values.titleFadeIn = Math.max(0, values.titleFadeIn);
    values.titleStay = Math.max(0, values.titleStay);
    values.titleFadeOut = Math.max(0, values.titleFadeOut);
    values.hungerCost = Math.min(20, values.hungerCost);
    values.maxConcurrentChunkLoads =
        Math.clamp(config.getInt("max-concurrent-chunk-loads", 4), 1, 32);
    this.values =
        new Values(
            values.cooldown,
            values.enableSounds,
            values.teleportDelay,
            values.maxAttempts,
            values.minDistance,
            values.maxDistance,
            values.centerX,
            values.centerZ,
            values.minY,
            values.maxY,
            values.safeLocationCheck,
            values.requireSkyVisibility,
            values.worldBlacklist,
            values.worldWhitelist,
            values.preloadChunks,
            values.preloadRadius,
            values.cancelOnMove,
            values.spawnRadius,
            values.avoidNearPlayers,
            values.avoidPlayerRadius,
            values.hungerCost,
            values.xpCost,
            values.currencyCost,
            values.requireCosts,
            values.dailyLimit,
            values.enableTitles,
            values.titleFadeIn,
            values.titleStay,
            values.titleFadeOut,
            values.enableCancelTitle,
            values.blindnessDuration,
            values.nauseaDuration,
            values.invulnerabilitySeconds,
            values.fireResistanceSeconds,
            values.enableCancelSound,
            values.cancelSound,
            values.asyncChunkLoading,
            values.teleportOnLogin,
            values.logTeleports,
            values.debug,
            values.unsafeBlocks,
            values.worlds,
            values.maxConcurrentChunkLoads);
  }

  private Set<Material> loadUnsafeBlocks(FileConfiguration config) {
    List<String> list = config.getStringList("unsafe-blocks");
    if (list.isEmpty()) {
      return defaultUnsafeBlocks();
    }
    Set<Material> parsed = new HashSet<>();
    for (String entry : list) {
      if (entry == null || entry.isBlank()) {
        continue;
      }
      Material material = Material.matchMaterial(entry.trim());
      if (material != null) {
        parsed.add(material);
      } else {
        plugin.getLogger().warning("[ZenRTP] Unknown material in unsafe-blocks: " + entry);
      }
    }
    if (parsed.isEmpty()) {
      plugin.getLogger().warning("[ZenRTP] unsafe-blocks was empty or invalid; using defaults.");
      return defaultUnsafeBlocks();
    }
    return Collections.unmodifiableSet(parsed);
  }

  private static Set<Material> defaultUnsafeBlocks() {
    return Set.of(
        Material.LAVA,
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

  /** A frozen view for multi-step searches; reload publishes a different Values object. */
  public ConfigManager snapshot() {
    return new ConfigManager(plugin, values);
  }

  private ConfigManager(ZenRTP plugin, Values values) {
    this.plugin = plugin;
    this.values = values;
  }

  public int getWorldInt(String worldName, String key, int globalDefault) {
    Object value = values.worlds.getOrDefault(worldName, java.util.Map.of()).get(key);
    return value instanceof Number number ? number.intValue() : globalDefault;
  }

  public boolean getWorldBoolean(String worldName, String key, boolean globalDefault) {
    Object value = values.worlds.getOrDefault(worldName, java.util.Map.of()).get(key);
    return value instanceof Boolean bool ? bool : globalDefault;
  }

  public int getMinDistance(String worldName) {
    return Math.max(0, getWorldInt(worldName, "min-distance", values.minDistance));
  }

  public int getMaxDistance(String worldName) {
    return Math.max(
        getMinDistance(worldName), getWorldInt(worldName, "max-distance", values.maxDistance));
  }

  public int getMinY(String worldName) {
    return getWorldInt(worldName, "min-y", values.minY);
  }

  public int getMaxY(String worldName) {
    return getWorldInt(worldName, "max-y", values.maxY);
  }

  public boolean getRequireSkyVisibility(String worldName) {
    return getWorldBoolean(worldName, "require-sky-visibility", values.requireSkyVisibility);
  }

  public boolean isWorldAllowed(String worldName) {
    if (values.worldBlacklist.contains(worldName)) {
      return false;
    }
    if (!values.worldWhitelist.isEmpty()) {
      return values.worldWhitelist.contains(worldName);
    }
    return true;
  }

  public int getMaxConcurrentChunkLoads() {
    return values.maxConcurrentChunkLoads;
  }

  public int getCooldown() {
    return values.cooldown;
  }

  public boolean isEnableSounds() {
    return values.enableSounds;
  }

  public int getTeleportDelay() {
    return values.teleportDelay;
  }

  public int getMaxAttempts() {
    return values.maxAttempts;
  }

  public int getMinDistance() {
    return values.minDistance;
  }

  public int getMaxDistance() {
    return values.maxDistance;
  }

  public int getCenterX() {
    return values.centerX;
  }

  public int getCenterZ() {
    return values.centerZ;
  }

  public int getMinY() {
    return values.minY;
  }

  public int getMaxY() {
    return values.maxY;
  }

  public boolean isSafeLocationCheck() {
    return values.safeLocationCheck;
  }

  public boolean isRequireSkyVisibility() {
    return values.requireSkyVisibility;
  }

  public List<String> getWorldBlacklist() {
    return values.worldBlacklist;
  }

  public List<String> getWorldWhitelist() {
    return values.worldWhitelist;
  }

  public boolean isPreloadChunks() {
    return values.preloadChunks;
  }

  public int getPreloadRadius() {
    return values.preloadRadius;
  }

  public boolean isCancelOnMove() {
    return values.cancelOnMove;
  }

  public int getSpawnRadius() {
    return values.spawnRadius;
  }

  public boolean isAvoidNearPlayers() {
    return values.avoidNearPlayers;
  }

  public int getAvoidPlayerRadius() {
    return values.avoidPlayerRadius;
  }

  public int getHungerCost() {
    return values.hungerCost;
  }

  public int getXpCost() {
    return values.xpCost;
  }

  public double getCurrencyCost() {
    return values.currencyCost;
  }

  public boolean isRequireCosts() {
    return values.requireCosts;
  }

  public int getDailyLimit() {
    return values.dailyLimit;
  }

  public boolean isEnableTitles() {
    return values.enableTitles;
  }

  public int getTitleFadeIn() {
    return values.titleFadeIn;
  }

  public int getTitleStay() {
    return values.titleStay;
  }

  public int getTitleFadeOut() {
    return values.titleFadeOut;
  }

  public boolean isEnableCancelTitle() {
    return values.enableCancelTitle;
  }

  public int getBlindnessDuration() {
    return values.blindnessDuration;
  }

  public int getNauseaDuration() {
    return values.nauseaDuration;
  }

  public int getInvulnerabilitySeconds() {
    return values.invulnerabilitySeconds;
  }

  public int getFireResistanceSeconds() {
    return values.fireResistanceSeconds;
  }

  public boolean isEnableCancelSound() {
    return values.enableCancelSound;
  }

  public String getCancelSound() {
    return values.cancelSound;
  }

  public boolean isAsyncChunkLoading() {
    return values.asyncChunkLoading;
  }

  public boolean isTeleportOnLogin() {
    return values.teleportOnLogin;
  }

  public boolean isLogTeleports() {
    return values.logTeleports;
  }

  public boolean isDebug() {
    return values.debug;
  }

  public Set<Material> getUnsafeBlocks() {
    return values.unsafeBlocks;
  }
}
