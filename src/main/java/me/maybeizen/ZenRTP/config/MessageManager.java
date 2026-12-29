package me.maybeizen.ZenRTP.config;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import me.maybeizen.ZenRTP.ZenRTP;
import me.maybeizen.ZenRTP.util.MessageUtil;
import me.maybeizen.ZenRTP.util.Platform;
import net.kyori.adventure.text.Component;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;

/** A reload publishes raw defaults, cached components, and prefix together. */
public class MessageManager {
  private record Messages(
      Map<String, String> raw, Map<String, Component> components, Component prefix) {}

  private final File file;
  private final Map<String, String> defaults;
  private final Platform platform;
  private volatile Messages snapshot;

  public MessageManager(ZenRTP plugin, Platform platform) {
    this.platform = platform;
    file = new File(plugin.getDataFolder(), "messages.yml");
    defaults = new HashMap<>();
    try (InputStream stream = Objects.requireNonNull(plugin.getResource("messages.yml"))) {
      var bundled =
          YamlConfiguration.loadConfiguration(
              new InputStreamReader(stream, StandardCharsets.UTF_8));
      bundled
          .getKeys(false)
          .forEach(
              key -> {
                if (bundled.isString(key)) defaults.put(key, bundled.getString(key));
              });
    } catch (IOException error) {
      throw new UncheckedIOException(error);
    }
    if (!file.exists()) plugin.saveResource("messages.yml", false);
    reload();
  }

  public void reload() {
    Map<String, String> raw = new HashMap<>(defaults);
    var user = YamlConfiguration.loadConfiguration(file);
    user.getKeys(false)
        .forEach(
            key -> {
              if (user.isString(key)) raw.put(key, user.getString(key));
            });
    Map<String, Component> components = new HashMap<>();
    raw.forEach((key, value) -> components.put(key, MessageUtil.parse(value)));
    snapshot =
        new Messages(
            Map.copyOf(raw),
            Map.copyOf(components),
            components.getOrDefault("prefix", Component.empty()));
  }

  public String getRaw(String key) {
    return snapshot.raw.getOrDefault(key, key);
  }

  public Component getComponent(String key) {
    return component(snapshot, key);
  }

  public Component getComponent(String key, Map<String, String> placeholders) {
    return MessageUtil.replace(getComponent(key), placeholders);
  }

  public Component getPrefix() {
    return snapshot.prefix;
  }

  private Component component(Messages messages, String key) {
    return messages.components.getOrDefault(key, Component.text(key));
  }

  public void send(CommandSender sender, String key) {
    send(sender, key, Map.of());
  }

  public void send(CommandSender sender, String key, Map<String, String> placeholders) {
    Messages messages = snapshot;
    deliver(
        sender,
        messages.prefix.append(MessageUtil.replace(component(messages, key), placeholders)));
  }

  public void sendRaw(CommandSender sender, String key) {
    sendRaw(sender, key, Map.of());
  }

  public void sendRaw(CommandSender sender, String key, Map<String, String> placeholders) {
    deliver(sender, getComponent(key, placeholders));
  }

  private void deliver(CommandSender sender, Component message) {
    Runnable action = () -> sender.sendMessage(message);
    if (sender instanceof Player player) platform.execute(player, action, () -> {});
    else platform.global(action);
  }
}
