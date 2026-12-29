package me.maybeizen.ZenRTP.util;

import java.util.Map;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;

public final class MessageUtil {

  private static final MiniMessage MINI_MESSAGE = MiniMessage.miniMessage();
  private static final LegacyComponentSerializer LEGACY =
      LegacyComponentSerializer.legacyAmpersand();

  private MessageUtil() {}

  public static Component parse(String text) {
    if (text == null || text.isEmpty()) {
      return Component.empty();
    }

    // Let MiniMessage recognize its own tags: usage arguments such as <player> are literal.
    if (!MINI_MESSAGE.stripTags(text).equals(text)) {
      return MINI_MESSAGE.deserialize(text);
    }

    return LEGACY.deserialize(text);
  }

  public static Component parse(String text, Map<String, String> placeholders) {
    if (text == null || text.isEmpty()) {
      return Component.empty();
    }

    return replace(parse(text), placeholders);
  }

  public static Component replace(Component template, Map<String, String> placeholders) {
    Component result = template;
    for (var placeholder : placeholders.entrySet()) {
      result =
          result.replaceText(
              builder ->
                  builder
                      .matchLiteral("%" + placeholder.getKey() + "%")
                      .replacement(Component.text(placeholder.getValue())));
    }
    return placeholders.isEmpty() ? template : result.compact();
  }
}
