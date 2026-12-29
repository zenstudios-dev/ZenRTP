package me.maybeizen.ZenRTP.listener;

import java.util.UUID;
import me.maybeizen.ZenRTP.ZenRTP;
import me.maybeizen.ZenRTP.config.ConfigManager;
import me.maybeizen.ZenRTP.manager.RTPManager;
import me.maybeizen.ZenRTP.util.DebugLogger;
import org.bukkit.Location;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerMoveEvent;

public class PlayerMoveListener implements Listener {

  private final ZenRTP plugin;
  private final ConfigManager configManager;
  private final RTPManager rtpManager;

  public PlayerMoveListener(ZenRTP plugin, ConfigManager configManager, RTPManager rtpManager) {
    this.plugin = plugin;
    this.configManager = configManager;
    this.rtpManager = rtpManager;
  }

  @EventHandler
  public void onJoin(org.bukkit.event.player.PlayerJoinEvent event) {
    if (configManager.isTeleportOnLogin() && !event.getPlayer().hasPlayedBefore()) {
      var player = event.getPlayer();
      plugin
          .getPlatform()
          .player(
              player, () -> rtpManager.initiateRTP(player, player.getWorld(), player), 1, () -> {});
    }
  }

  @EventHandler
  public void onQuit(org.bukkit.event.player.PlayerQuitEvent event) {
    rtpManager.disconnected(event.getPlayer().getUniqueId());
  }

  @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
  public void onPlayerMove(PlayerMoveEvent event) {
    UUID uuid = event.getPlayer().getUniqueId();
    if (!rtpManager.shouldCancelOnMove(uuid)) return;

    Location from = event.getFrom();
    Location to = event.getTo();
    if (to == null) return;

    if (from.getBlockX() == to.getBlockX()
        && from.getBlockY() == to.getBlockY()
        && from.getBlockZ() == to.getBlockZ()) {
      return;
    }

    if (configManager.isDebug())
      DebugLogger.log(
          plugin,
          configManager,
          String.format(
              "Cancelling RTP for player='%s' due to movement from (%d, %d, %d) to (%d, %d, %d)",
              event.getPlayer().getName(),
              from.getBlockX(),
              from.getBlockY(),
              from.getBlockZ(),
              to.getBlockX(),
              to.getBlockY(),
              to.getBlockZ()));

    rtpManager.cancelTeleport(uuid);
  }
}
