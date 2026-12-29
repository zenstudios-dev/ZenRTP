package com.zenstudios.zenrtp;

import com.zenstudios.zenlib.api.ZenLibApi;
import com.zenstudios.zenlib.api.ZenLibProvider;
import com.zenstudios.zenlib.api.ZenVersion;
import com.zenstudios.zenlib.api.config.ManagedConfig;
import com.zenstudios.zenlib.api.lifecycle.PluginLifecycle;
import com.zenstudios.zenlib.api.message.MessageBundle;
import com.zenstudios.zenrtp.api.ZenRtpApi;
import com.zenstudios.zenrtp.application.ChunkLoadCoordinator;
import com.zenstudios.zenrtp.application.RtpService;
import com.zenstudios.zenrtp.config.ZenRtpConfig;
import com.zenstudios.zenrtp.infrastructure.integration.ZenRtpPlaceholderExpansion;
import com.zenstudios.zenrtp.paper.ZenRtpCommands;
import com.zenstudios.zenrtp.paper.ZenRtpListeners;
import io.papermc.paper.plugin.lifecycle.event.types.LifecycleEvents;
import java.time.Clock;
import java.util.Locale;
import org.bukkit.plugin.ServicePriority;
import org.bukkit.plugin.java.JavaPlugin;

/** Composition root and lifecycle coordinator for ZenRTP. */
public final class ZenRtpPlugin extends JavaPlugin {

  public static final ZenVersion MINIMUM_ZENLIB_VERSION = ZenVersion.parse("0.1.0");

  private PluginLifecycle lifecycle;

  @Override
  public void onEnable() {
    ZenLibApi zenLib = getServer().getServicesManager().load(ZenLibApi.class);
    if (zenLib == null) {
      zenLib = ZenLibProvider.find().orElse(null);
    }
    if (zenLib == null || !zenLib.isApiCompatible(MINIMUM_ZENLIB_VERSION)) {
      getLogger()
          .severe(
              "ZenRTP requires ZenLib compatible with "
                  + MINIMUM_ZENLIB_VERSION
                  + ". Disabling plugin.");
      getServer().getPluginManager().disablePlugin(this);
      return;
    }

    final ZenLibApi api = zenLib;
    lifecycle = api.lifecycle(this);
    lifecycle.initialize(() -> {
      ManagedConfig<ZenRtpConfig> config =
          api.configs().load(this, "config.yml", ZenRtpConfig.schema());
      MessageBundle messages = api.messages().load(this, Locale.US, "en_US");

      ChunkLoadCoordinator chunks =
          lifecycle.track(
              new ChunkLoadCoordinator(
                  config.current().maxConcurrentChunkLoads(),
                  (world, cx, cz, generate) -> world.getChunkAtAsync(cx, cz, generate)));

      RtpService service =
          lifecycle.track(
              new RtpService(this, api, config::current, messages, chunks, Clock.systemUTC()));
      service.start();

      lifecycle.registerService(ZenRtpApi.class, service);
      getServer()
          .getServicesManager()
          .register(ZenRtpApi.class, service, this, ServicePriority.Normal);
      lifecycle.onClose(() -> getServer().getServicesManager().unregisterAll(this));

      getServer().getPluginManager().registerEvents(new ZenRtpListeners(service), this);

      ZenRtpCommands commands =
          new ZenRtpCommands(
              this,
              api,
              service,
              chunks,
              messages,
              () -> {
                var cfgRes = config.reload();
                var msgRes = messages.reload();
                api.economy().refresh();
                if (!cfgRes.success() || !msgRes.success()) {
                  throw new IllegalStateException("Reload validation failed");
                }
                chunks.setConcurrencyLimit(config.current().maxConcurrentChunkLoads());
              });
      getLifecycleManager()
          .registerEventHandler(
              LifecycleEvents.COMMANDS, event -> commands.register(event.registrar()));

      registerOptionalPlaceholders(service);
      getLogger()
          .info(
              "ZenRTP "
                  + getPluginMeta().getVersion()
                  + " enabled with "
                  + config.current().profiles().size()
                  + " profile(s) (ZenLib "
                  + api.apiVersion()
                  + ").");
    });
  }

  private void registerOptionalPlaceholders(RtpService service) {
    if (getServer().getPluginManager().getPlugin("PlaceholderAPI") == null) {
      return;
    }
    try {
      ZenRtpPlaceholderExpansion expansion =
          new ZenRtpPlaceholderExpansion(getPluginMeta().getVersion(), service);
      if (expansion.register()) {
        lifecycle.onClose(expansion::unregister);
        getLogger().info("Registered ZenRTP PlaceholderAPI expansion.");
      }
    } catch (LinkageError | RuntimeException error) {
      getLogger().warning("Could not register PlaceholderAPI expansion: " + error.getMessage());
    }
  }

  @Override
  public void onDisable() {
    if (lifecycle != null) {
      lifecycle.close();
      lifecycle = null;
    }
    getLogger().info("ZenRTP disabled.");
  }
}
