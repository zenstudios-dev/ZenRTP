package me.maybeizen.ZenRTP.util;

import me.maybeizen.ZenRTP.config.ConfigManager;
import org.bukkit.plugin.java.JavaPlugin;

public final class DebugLogger {

  private DebugLogger() {}

  public static void log(JavaPlugin plugin, ConfigManager config, String message) {
    if (config.isDebug()) {
      plugin.getLogger().info("[ZenRTP Debug] " + message);
    }
  }
}
