package me.maybeizen.ZenRTP.manager;

import java.util.concurrent.CompletableFuture;
import me.maybeizen.ZenRTP.config.ConfigManager;
import me.maybeizen.ZenRTP.util.VersionAdapter;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

public class TeleportExecutor {

  public CompletableFuture<Boolean> teleport(Player player, Location location) {
    return player.teleportAsync(location);
  }

  public void completed(Player player, ConfigManager settings) {
    applyPostTeleportEffects(player, settings);
    if (settings.isEnableSounds()) VersionAdapter.playTeleportSound(player);
  }

  private void applyPostTeleportEffects(Player player, ConfigManager settings) {
    int blindness = settings.getBlindnessDuration();
    if (blindness > 0) {
      player.addPotionEffect(
          new PotionEffect(PotionEffectType.BLINDNESS, blindness * 20, 0, false, false, false));
    }

    int nausea = settings.getNauseaDuration();
    if (nausea > 0) {
      player.addPotionEffect(
          new PotionEffect(PotionEffectType.NAUSEA, nausea * 20, 0, false, false, false));
    }

    int invulnerability = settings.getInvulnerabilitySeconds();
    if (invulnerability > 0) {
      player.addPotionEffect(
          new PotionEffect(
              PotionEffectType.RESISTANCE, invulnerability * 20, 255, false, false, false));
    }

    int fireResistance = settings.getFireResistanceSeconds();
    if (fireResistance > 0) {
      player.addPotionEffect(
          new PotionEffect(
              PotionEffectType.FIRE_RESISTANCE, fireResistance * 20, 0, false, false, false));
    }
  }
}
