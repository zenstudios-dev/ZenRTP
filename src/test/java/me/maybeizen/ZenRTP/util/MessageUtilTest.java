package me.maybeizen.ZenRTP.util;

import static org.junit.jupiter.api.Assertions.*;

import java.util.Map;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.junit.jupiter.api.Test;

class MessageUtilTest {
  @Test
  void legacyUsageArgumentsAreNotMiniMessageTags() {
    assertEquals(
        Component.text("Usage: /rtpo <player> [world]", NamedTextColor.RED),
        MessageUtil.parse("&cUsage: /rtpo <player> [world]"));
    assertEquals(
        Component.text("Usage: /rtp <world>", NamedTextColor.RED),
        MessageUtil.parse("&cUsage: /rtp <world>"));
  }

  @Test
  void miniMessageUsagePreservesLiteralArguments() {
    assertEquals(
        Component.text("Usage: /rtpo <player> [world]", NamedTextColor.RED),
        MessageUtil.parse("<red>Usage: /rtpo <player> [world]</red>"));
    assertEquals(
        Component.text("Hello", net.kyori.adventure.text.format.TextColor.color(0x123456)),
        MessageUtil.parse("<#123456>Hello</#123456>"));
  }

  @Test
  void supportsLegacyMiniMessageAndPlaceholders() {
    assertEquals(Component.text("Hello", NamedTextColor.GREEN), MessageUtil.parse("&aHello"));
    assertEquals(
        Component.text("Hello", NamedTextColor.GREEN), MessageUtil.parse("<green>Hello</green>"));
    assertEquals(
        Component.text("Hi Alex"), MessageUtil.parse("Hi %player%", Map.of("player", "Alex")));
    assertEquals(Component.empty(), MessageUtil.parse(null));
  }
}
