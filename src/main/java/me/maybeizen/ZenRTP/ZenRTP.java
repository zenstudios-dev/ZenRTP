package me.maybeizen.ZenRTP;

import me.maybeizen.ZenRTP.command.RTPCommand;
import me.maybeizen.ZenRTP.config.ConfigManager;
import me.maybeizen.ZenRTP.config.MessageManager;
import me.maybeizen.ZenRTP.listener.PlayerMoveListener;
import me.maybeizen.ZenRTP.manager.*;
import me.maybeizen.ZenRTP.util.Metrics;
import me.maybeizen.ZenRTP.util.Platform;
import me.maybeizen.ZenRTP.util.VersionAdapter;
import org.bukkit.plugin.java.JavaPlugin;

@SuppressWarnings("UnstableApiUsage")
public class ZenRTP extends JavaPlugin {

  private Platform platform;
  private ChunkLoader chunkLoader;
  private Metrics metrics;
  private final PlayerLocations playerLocations = new PlayerLocations();

  public PlayerLocations getPlayerLocations() {
    return playerLocations;
  }

  public Platform getPlatform() {
    return platform;
  }

  private ConfigManager configManager;
  private MessageManager messageManager;
  private CooldownManager cooldownManager;
  private CostManager costManager;
  private TitleManager titleManager;
  private LocationFinder locationFinder;
  private TeleportExecutor teleportExecutor;
  private RTPManager rtpManager;

  @Override
  public void onEnable() {
    platform = new Platform(this);
    VersionAdapter.init();

    configManager = new ConfigManager(this);
    messageManager = new MessageManager(this, platform);
    cooldownManager = new CooldownManager(configManager);
    costManager = new CostManager(configManager);
    titleManager = new TitleManager(messageManager);
    chunkLoader =
        new ChunkLoader(
            configManager.getMaxConcurrentChunkLoads(),
            (world, x, z) -> world.getChunkAtAsync(x, z, true));
    locationFinder = new LocationFinder(platform, chunkLoader, playerLocations, getLogger());
    teleportExecutor = new TeleportExecutor();
    rtpManager =
        new RTPManager(
            platform,
            configManager,
            messageManager,
            cooldownManager,
            costManager,
            locationFinder,
            teleportExecutor,
            titleManager,
            getLogger());

    getServer()
        .getPluginManager()
        .registerEvents(new PlayerMoveListener(this, configManager, rtpManager), this);

    getServer().getPluginManager().registerEvents(playerLocations, this);
    getServer()
        .getOnlinePlayers()
        .forEach(
            player ->
                platform.player(
                    player,
                    () -> playerLocations.update(player, player.getLocation()),
                    1,
                    () -> {}));
    RTPCommand.register(this);

    int pluginId = 30733;
    metrics = new Metrics(this, pluginId, platform::global);
    scheduleHousekeeping();

    getLogger().info("ZenRTP " + getPluginMeta().getVersion() + " has been enabled!");
  }

  private void scheduleHousekeeping() {
    platform.async(
        () -> {
          cooldownManager.pruneExpired();
          scheduleHousekeeping();
        },
        5,
        java.util.concurrent.TimeUnit.MINUTES);
  }

  @Override
  public void onDisable() {
    if (rtpManager != null) {
      rtpManager.cancelAll();
    }

    getLogger().info("ZenRTP has been disabled!");
    if (metrics != null) metrics.shutdown();
    if (titleManager != null) titleManager.close();
    if (chunkLoader != null) chunkLoader.close();
    if (platform != null) platform.close();
  }

  public void reloadPlugin() {
    configManager.reload();
    messageManager.reload();
    costManager.hookVault();
    chunkLoader.setLimit(configManager.getMaxConcurrentChunkLoads());
  }

  public ConfigManager getConfigManager() {
    return configManager;
  }

  public MessageManager getMessageManager() {
    return messageManager;
  }

  public CooldownManager getCooldownManager() {
    return cooldownManager;
  }

  public CostManager getCostManager() {
    return costManager;
  }

  public TitleManager getTitleManager() {
    return titleManager;
  }

  public LocationFinder getLocationFinder() {
    return locationFinder;
  }

  public TeleportExecutor getTeleportExecutor() {
    return teleportExecutor;
  }

  public RTPManager getRTPManager() {
    return rtpManager;
  }
}
