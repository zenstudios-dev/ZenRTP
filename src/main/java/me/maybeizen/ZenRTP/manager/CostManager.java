package me.maybeizen.ZenRTP.manager;

import java.util.logging.Level;
import me.maybeizen.ZenRTP.config.ConfigManager;
import net.milkbowl.vault.economy.Economy;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.RegisteredServiceProvider;

public class CostManager {

  private final ConfigManager configManager;
  private volatile EconomyAccess economy;

  private interface EconomyAccess {
    boolean has(Player player, double amount);

    void withdraw(Player player, double amount);
  }

  /** Loaded only when Vault is installed; no Vault types occur in the outer class ABI. */
  private static final class VaultAccess implements EconomyAccess {
    private final Economy provider;

    VaultAccess() {
      RegisteredServiceProvider<Economy> registration =
          Bukkit.getServicesManager().getRegistration(Economy.class);
      provider = registration == null ? null : registration.getProvider();
    }

    public boolean has(Player player, double amount) {
      return provider.has(player, amount);
    }

    public void withdraw(Player player, double amount) {
      provider.withdrawPlayer(player, amount);
    }
  }

  public CostManager(ConfigManager configManager) {
    this.configManager = configManager;
    hookVault();
  }

  public void hookVault() {
    if (Bukkit.getPluginManager().getPlugin("Vault") == null) {
      economy = null;
      return;
    }

    try {
      VaultAccess access = new VaultAccess();
      economy = access.provider == null ? null : access;
      if (economy != null) Bukkit.getLogger().info("[ZenRTP] Vault economy hooked successfully.");
      else Bukkit.getLogger().warning("[ZenRTP] Vault found but no economy provider registered.");
    } catch (Exception e) {
      economy = null;
      Bukkit.getLogger().log(Level.WARNING, "[ZenRTP] Failed to hook Vault economy", e);
    }
  }

  public CostResult canAfford(Player player) {
    return canAfford(player, configManager.snapshot());
  }

  public CostResult canAfford(Player player, ConfigManager settings) {
    if (player.hasPermission("zenrtp.bypass.cost") && !settings.isRequireCosts()) {
      return CostResult.SUCCESS;
    }

    int hungerCost = settings.getHungerCost();
    if (hungerCost > 0 && player.getFoodLevel() < hungerCost) {
      return CostResult.INSUFFICIENT_HUNGER;
    }

    int xpCost = settings.getXpCost();
    if (xpCost > 0 && player.getLevel() < xpCost) {
      return CostResult.INSUFFICIENT_XP;
    }

    EconomyAccess economy = this.economy;
    double currencyCost = settings.getCurrencyCost();
    if (currencyCost > 0) {
      if (economy == null) {
        Bukkit.getLogger()
            .warning("[ZenRTP] Currency cost configured but no economy provider available.");
        return CostResult.SUCCESS;
      }
      if (!economy.has(player, currencyCost)) {
        return CostResult.INSUFFICIENT_CURRENCY;
      }
    }

    return CostResult.SUCCESS;
  }

  public void applyCosts(Player player) {
    applyCosts(player, configManager.snapshot());
  }

  public void applyCosts(Player player, ConfigManager settings) {
    if (player.hasPermission("zenrtp.bypass.cost") && !settings.isRequireCosts()) {
      return;
    }

    int hungerCost = settings.getHungerCost();
    if (hungerCost > 0) {
      player.setFoodLevel(Math.max(0, player.getFoodLevel() - hungerCost));
    }

    int xpCost = settings.getXpCost();
    if (xpCost > 0) {
      player.setLevel(Math.max(0, player.getLevel() - xpCost));
    }

    EconomyAccess economy = this.economy;
    double currencyCost = settings.getCurrencyCost();
    if (currencyCost > 0 && economy != null) {
      economy.withdraw(player, currencyCost);
    }
  }

  public boolean hasEconomy() {
    return economy != null;
  }

  public enum CostResult {
    SUCCESS,
    INSUFFICIENT_HUNGER,
    INSUFFICIENT_XP,
    INSUFFICIENT_CURRENCY
  }
}
