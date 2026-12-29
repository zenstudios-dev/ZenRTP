package me.maybeizen.ZenRTP.manager;

import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import me.maybeizen.ZenRTP.config.ConfigManager;
import me.maybeizen.ZenRTP.config.MessageManager;
import net.kyori.adventure.title.Title;
import org.bukkit.entity.Player;

/**
 * Native Adventure titles. The caller owns the player; tokens prevent stale clears/replacements.
 */
public final class TitleManager implements AutoCloseable {
  private record Presentation(
      Player player, UUID request, Title success, Title cancelled, boolean shown) {}

  private final MessageManager messages;
  private final ConcurrentHashMap<UUID, Presentation> pending = new ConcurrentHashMap<>();

  public TitleManager(MessageManager messages) {
    this.messages = messages;
  }

  public void begin(Player player, UUID request, ConfigManager settings) {
    Title.Times terminal =
        Title.Times.times(
            Duration.ofMillis(settings.getTitleFadeIn() * 50L),
            Duration.ofMillis(settings.getTitleStay() * 50L),
            Duration.ofMillis(settings.getTitleFadeOut() * 50L));
    Title success = settings.isEnableTitles() ? title("success", terminal) : null;
    Title cancelled = settings.isEnableCancelTitle() ? title("cancelled", terminal) : null;
    Presentation previous =
        pending.put(
            player.getUniqueId(),
            new Presentation(player, request, success, cancelled, settings.isEnableTitles()));
    if (previous != null && previous.shown) player.clearTitle();
    if (settings.isEnableTitles()) {
      // No refresh timer: a terminal transition explicitly replaces/clears the held title.
      Title.Times held = Title.Times.times(terminal.fadeIn(), Duration.ofDays(1), Duration.ZERO);
      player.showTitle(title("teleporting", held));
    }
  }

  private Title title(String type, Title.Times times) {
    return Title.title(
        messages.getComponent("title-" + type), messages.getComponent("subtitle-" + type), times);
  }

  public void success(Player player, UUID request) {
    terminal(player, request, true);
  }

  public void cancelled(Player player, UUID request) {
    terminal(player, request, false);
  }

  private void terminal(Player player, UUID request, boolean success) {
    Presentation entry = remove(player, request);
    if (entry == null) return;
    Title title = success ? entry.success : entry.cancelled;
    if (entry.shown || title != null) player.clearTitle();
    if (title != null) player.showTitle(title);
  }

  public void clear(Player player, UUID request) {
    Presentation entry = remove(player, request);
    if (entry != null && entry.shown) player.clearTitle();
  }

  public void discard(Player player, UUID request) {
    remove(player, request);
  }

  private Presentation remove(Player player, UUID request) {
    Presentation entry = pending.get(player.getUniqueId());
    return entry != null
            && entry.request.equals(request)
            && pending.remove(player.getUniqueId(), entry)
        ? entry
        : null;
  }

  @Override
  public void close() {
    // On disable, entity tasks can no longer be scheduled. clearTitle only sends a connection
    // packet.
    pending
        .values()
        .forEach(
            entry -> {
              if (entry.shown) entry.player.clearTitle();
            });
    pending.clear();
  }
}
