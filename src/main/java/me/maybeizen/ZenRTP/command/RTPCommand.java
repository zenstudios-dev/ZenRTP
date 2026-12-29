package me.maybeizen.ZenRTP.command;

import io.papermc.paper.command.brigadier.BasicCommand;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import io.papermc.paper.plugin.lifecycle.event.types.LifecycleEvents;
import java.util.*;
import me.maybeizen.ZenRTP.ZenRTP;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.command.*;
import org.bukkit.entity.Player;

public final class RTPCommand implements BasicCommand {
  private final ZenRTP plugin;
  private final String name;

  public RTPCommand(ZenRTP plugin, String name) {
    this.plugin = plugin;
    this.name = name;
  }

  public static void register(ZenRTP plugin) {
    plugin
        .getLifecycleManager()
        .registerEventHandler(
            LifecycleEvents.COMMANDS,
            event -> {
              for (String name : List.of("rtp", "rtpo", "zenrtp"))
                event.registrar().register(name, "ZenRTP " + name, new RTPCommand(plugin, name));
            });
  }

  @Override
  public void execute(CommandSourceStack source, String[] args) {
    CommandSender sender = source.getSender();
    if (!executeCommand(sender, args))
      plugin
          .getMessageManager()
          .send(
              sender,
              name.equals("zenrtp")
                  ? "admin-usage"
                  : name.equals("rtpo") ? "rtpo-usage" : "rtp-usage");
  }

  public boolean executeCommand(CommandSender sender, String[] args) {
    var messages = plugin.getMessageManager();
    String permission = permission(name);
    if (!sender.hasPermission(permission)) {
      messages.send(sender, "no-permission");
      return true;
    }
    if (name.equals("zenrtp")) {
      if (args.length != 1 || !args[0].equalsIgnoreCase("reload")) return false;
      messages.send(sender, "config-reloading");
      plugin
          .getPlatform()
          .global(
              () -> {
                plugin.reloadPlugin();
                messages.send(sender, "config-reloaded");
              });
      return true;
    }
    boolean other = name.equals("rtpo");
    if (args.length > (other ? 2 : 1) || (other && args.length == 0)) return false;
    Player target;
    if (other) {
      target = Bukkit.getPlayerExact(args[0]);
      if (target == null) {
        messages.send(sender, "player-not-found");
        return true;
      }
      if (target.equals(sender)) {
        messages.send(sender, "cannot-teleport-self");
        return true;
      }
    } else if (sender instanceof Player player) target = player;
    else {
      messages.send(sender, "player-only");
      return true;
    }
    World explicit = args.length == (other ? 2 : 1) ? Bukkit.getWorld(args[other ? 1 : 0]) : null;
    if (args.length == (other ? 2 : 1) && explicit == null) {
      messages.send(sender, "world-not-found");
      return true;
    }
    plugin
        .getPlatform()
        .execute(
            target,
            () ->
                plugin
                    .getRTPManager()
                    .initiateRTP(target, explicit == null ? target.getWorld() : explicit, sender),
            () -> {});
    return true;
  }

  private String permission(String command) {
    return switch (command) {
      case "rtpo" -> "zenrtp.others";
      case "zenrtp" -> "zenrtp.admin";
      default -> "zenrtp.use";
    };
  }

  @Override
  public String permission() {
    return permission(name);
  }

  @Override
  public Collection<String> suggest(CommandSourceStack source, String[] args) {
    return suggestions(source.getSender(), args);
  }

  public List<String> suggestions(CommandSender sender, String[] args) {
    if (!sender.hasPermission(permission(name))) return List.of();
    List<String> values = new ArrayList<>();
    if (name.equals("zenrtp") && args.length == 1) values.add("reload");
    else if (name.equals("rtpo") && args.length == 1)
      Bukkit.getOnlinePlayers().forEach(player -> values.add(player.getName()));
    else if ((name.equals("rtp") && args.length == 1) || (name.equals("rtpo") && args.length == 2))
      Bukkit.getWorlds().stream()
          .map(World::getName)
          .filter(
              name ->
                  plugin.getConfigManager().isWorldAllowed(name)
                      && sender.hasPermission("zenrtp.rtp." + name))
          .forEach(values::add);
    String prefix = args.length == 0 ? "" : args[args.length - 1].toLowerCase(Locale.ROOT);
    return values.stream()
        .filter(value -> value.toLowerCase(Locale.ROOT).startsWith(prefix))
        .sorted()
        .toList();
  }
}
