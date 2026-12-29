package com.zenstudios.zenrtp.paper;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.zenstudios.zenlib.api.ZenLibApi;
import com.zenstudios.zenlib.api.message.MessageBundle;
import com.zenstudios.zenlib.api.message.MessagePlaceholder;
import com.zenstudios.zenrtp.api.RtpProfileView;
import com.zenstudios.zenrtp.application.ChunkLoadCoordinator;
import com.zenstudios.zenrtp.application.RtpService;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import io.papermc.paper.command.brigadier.Commands;
import java.util.List;
import java.util.Locale;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

/** Paper Lifecycle Brigadier command registration for ZenRTP. */
@SuppressWarnings("UnstableApiUsage")
public final class ZenRtpCommands {

  private final Plugin plugin;
  private final ZenLibApi zenLib;
  private final RtpService service;
  private final ChunkLoadCoordinator chunks;
  private final MessageBundle messages;
  private final Runnable reloadAction;

  public ZenRtpCommands(
      Plugin plugin,
      ZenLibApi zenLib,
      RtpService service,
      ChunkLoadCoordinator chunks,
      MessageBundle messages,
      Runnable reloadAction) {
    this.plugin = plugin;
    this.zenLib = zenLib;
    this.service = service;
    this.chunks = chunks;
    this.messages = messages;
    this.reloadAction = reloadAction;
  }

  public void register(Commands commands) {
    // /rtp [profile|cancel]
    LiteralArgumentBuilder<CommandSourceStack> rtp =
        Commands.literal("rtp")
            .requires(src -> src.getSender().hasPermission("zenrtp.use"))
            .executes(ctx -> rtpSelf(ctx.getSource(), null))
            .then(
                Commands.literal("cancel")
                    .requires(src -> src.getSender().hasPermission("zenrtp.cancel"))
                    .executes(ctx -> {
                      if (ctx.getSource().getSender() instanceof Player player) {
                        if (!service.cancelTeleport(player.getUniqueId())) {
                          messages.send(player, "nothing-to-cancel");
                        }
                      } else {
                        messages.send(ctx.getSource().getSender(), "player-only");
                      }
                      return Command.SINGLE_SUCCESS;
                    }))
            .then(
                Commands.argument("profile", StringArgumentType.word())
                    .suggests(this::suggestProfiles)
                    .executes(ctx ->
                        rtpSelf(ctx.getSource(), StringArgumentType.getString(ctx, "profile"))));
    commands.register(rtp.build(), "Randomly teleport using a configured profile", List.of());

    // Preserved legacy alias: /rtpo <player> [profile|world]
    LiteralArgumentBuilder<CommandSourceStack> rtpo =
        Commands.literal("rtpo")
            .requires(src -> src.getSender().hasPermission("zenrtp.others"))
            .then(
                Commands.argument("player", StringArgumentType.word())
                    .suggests(this::suggestOnlinePlayers)
                    .executes(ctx ->
                        rtpOther(
                            ctx.getSource().getSender(),
                            StringArgumentType.getString(ctx, "player"),
                            null))
                    .then(
                        Commands.argument("profile", StringArgumentType.word())
                            .suggests(this::suggestProfiles)
                            .executes(ctx ->
                                rtpOther(
                                    ctx.getSource().getSender(),
                                    StringArgumentType.getString(ctx, "player"),
                                    StringArgumentType.getString(ctx, "profile")))));
    commands.register(rtpo.build(), "Randomly teleport another player", List.of());

    // /zenrtp [help|version|reload|profiles|status|teleport <player> [profile]]
    LiteralArgumentBuilder<CommandSourceStack> admin =
        Commands.literal("zenrtp")
            .executes(ctx -> sendHelp(ctx.getSource().getSender()))
            .then(Commands.literal("help").executes(ctx -> sendHelp(ctx.getSource().getSender())))
            .then(
                Commands.literal("version")
                    .requires(src -> src.getSender().hasPermission("zenrtp.admin.version"))
                    .executes(ctx -> {
                      messages.send(
                          ctx.getSource().getSender(),
                          "version-info",
                          MessagePlaceholder.unparsed(
                              "version", plugin.getPluginMeta().getVersion()),
                          MessagePlaceholder.unparsed("zenlib", zenLib.apiVersion().toString()));
                      return Command.SINGLE_SUCCESS;
                    }))
            .then(
                Commands.literal("profiles")
                    .requires(src -> src.getSender().hasPermission("zenrtp.admin.debug"))
                    .executes(ctx -> {
                      CommandSender sender = ctx.getSource().getSender();
                      messages.send(sender, "profiles-header");
                      for (RtpProfileView p : service.getProfiles()) {
                        messages.sendRaw(
                            sender,
                            "profiles-entry",
                            MessagePlaceholder.unparsed("name", p.name()),
                            MessagePlaceholder.unparsed("world", p.targetWorld()),
                            MessagePlaceholder.unparsed("shape", p.shape()),
                            MessagePlaceholder.number("min", p.minRadius()),
                            MessagePlaceholder.number("max", p.maxRadius()));
                      }
                      return Command.SINGLE_SUCCESS;
                    }))
            .then(
                Commands.literal("status")
                    .requires(src -> src.getSender().hasPermission("zenrtp.admin.debug"))
                    .executes(ctx -> {
                      messages.send(
                          ctx.getSource().getSender(),
                          "debug-status",
                          MessagePlaceholder.number("active", service.activeSearchCount()),
                          MessagePlaceholder.number("queue", chunks.queueSize()),
                          MessagePlaceholder.number("loads", chunks.activeLoads()),
                          MessagePlaceholder.number("searches", service.totalSearches()),
                          MessagePlaceholder.number("attempts", service.totalAttempts()),
                          MessagePlaceholder.number("failures", service.totalFailures()));
                      return Command.SINGLE_SUCCESS;
                    }))
            .then(
                Commands.literal("reload")
                    .requires(src -> src.getSender().hasPermission("zenrtp.admin.reload"))
                    .executes(ctx -> {
                      CommandSender sender = ctx.getSource().getSender();
                      messages.send(sender, "config-reloading");
                      zenLib
                          .scheduler()
                          .runGlobal(
                              plugin,
                              () -> {
                                try {
                                  reloadAction.run();
                                  messages.send(sender, "config-reloaded");
                                } catch (RuntimeException error) {
                                  messages.send(sender, "config-reload-failed");
                                }
                              });
                      return Command.SINGLE_SUCCESS;
                    }))
            .then(
                Commands.literal("teleport")
                    .requires(src -> src.getSender().hasPermission("zenrtp.admin.teleport"))
                    .then(
                        Commands.argument("player", StringArgumentType.word())
                            .suggests(this::suggestOnlinePlayers)
                            .executes(ctx ->
                                rtpOther(
                                    ctx.getSource().getSender(),
                                    StringArgumentType.getString(ctx, "player"),
                                    null))
                            .then(
                                Commands.argument("profile", StringArgumentType.word())
                                    .suggests(this::suggestProfiles)
                                    .executes(ctx ->
                                        rtpOther(
                                            ctx.getSource().getSender(),
                                            StringArgumentType.getString(ctx, "player"),
                                            StringArgumentType.getString(ctx, "profile"))))));
    commands.register(admin.build(), "ZenRTP administration and diagnostics", List.of());
  }

  private int rtpSelf(CommandSourceStack source, String profile) {
    if (source.getSender() instanceof Player player) {
      zenLib
          .scheduler()
          .runEntity(
              plugin, player, () -> service.initiate(player, profile, player, false), () -> {});
    } else {
      messages.send(source.getSender(), "player-only");
    }
    return Command.SINGLE_SUCCESS;
  }

  private int rtpOther(CommandSender sender, String targetName, String profile) {
    Player target = Bukkit.getPlayerExact(targetName);
    if (target == null) {
      messages.send(sender, "player-not-found");
      return Command.SINGLE_SUCCESS;
    }
    zenLib
        .scheduler()
        .runEntity(plugin, target, () -> service.initiate(target, profile, sender, true), () -> {});
    return Command.SINGLE_SUCCESS;
  }

  private int sendHelp(CommandSender sender) {
    messages.send(sender, "help-header");
    messages.sendRaw(sender, "help-body");
    return Command.SINGLE_SUCCESS;
  }

  private java.util.concurrent.CompletableFuture<com.mojang.brigadier.suggestion.Suggestions>
      suggestProfiles(
          com.mojang.brigadier.context.CommandContext<CommandSourceStack> ctx,
          com.mojang.brigadier.suggestion.SuggestionsBuilder builder) {
    String prefix = builder.getRemaining().toLowerCase(Locale.ROOT);
    for (RtpProfileView p : service.getProfiles()) {
      if (p.name().toLowerCase(Locale.ROOT).startsWith(prefix)) {
        builder.suggest(p.name());
      }
    }
    return builder.buildFuture();
  }

  private java.util.concurrent.CompletableFuture<com.mojang.brigadier.suggestion.Suggestions>
      suggestOnlinePlayers(
          com.mojang.brigadier.context.CommandContext<CommandSourceStack> ctx,
          com.mojang.brigadier.suggestion.SuggestionsBuilder builder) {
    String prefix = builder.getRemaining().toLowerCase(Locale.ROOT);
    for (Player p : Bukkit.getOnlinePlayers()) {
      if (p.getName().toLowerCase(Locale.ROOT).startsWith(prefix)) {
        builder.suggest(p.getName());
      }
    }
    return builder.buildFuture();
  }
}
