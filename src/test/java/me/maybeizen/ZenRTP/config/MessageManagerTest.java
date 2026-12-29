package me.maybeizen.ZenRTP.config;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.nio.file.*;
import java.util.Map;
import me.maybeizen.ZenRTP.ZenRTP;
import me.maybeizen.ZenRTP.util.Platform;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class MessageManagerTest {
  @TempDir Path directory;

  MessageManager manager() throws Exception {
    ZenRTP plugin = mock(ZenRTP.class);
    when(plugin.getDataFolder()).thenReturn(directory.toFile());
    when(plugin.getResource("messages.yml"))
        .thenAnswer(call -> getClass().getResourceAsStream("/messages.yml"));
    return new MessageManager(plugin, mock(Platform.class));
  }

  @Test
  void missingTitleKeysUseBundledDefaultsAndCustomValuesSurvive() throws Exception {
    Files.writeString(
        directory.resolve("messages.yml"), "prefix: 'Custom '\ntitle-success: 'My title'\n");
    MessageManager manager = manager();
    assertEquals("My title", manager.getRaw("title-success"));
    assertEquals(
        "TELEPORTING...",
        PlainTextComponentSerializer.plainText()
            .serialize(manager.getComponent("title-teleporting")));
    assertEquals(Component.text("Custom "), manager.getPrefix());
  }

  @Test
  void staticComponentsAreCachedAndReloadReplacesSnapshot() throws Exception {
    Path file = directory.resolve("messages.yml");
    Files.writeString(file, "title-success: 'Before'\n");
    MessageManager manager = manager();
    Component first = manager.getComponent("title-success");
    assertSame(first, manager.getComponent("title-success"));
    Files.writeString(file, "title-success: 'After'\n");
    manager.reload();
    assertEquals(Component.text("After"), manager.getComponent("title-success"));
    assertEquals(Component.text("Before"), first);
  }

  @Test
  void blankCustomTitleDoesNotBecomeDefaultAndPlaceholdersAreLiteral() throws Exception {
    Files.writeString(
        directory.resolve("messages.yml"), "title-success: ''\nexample: 'Hello %name%'\n");
    MessageManager manager = manager();
    assertEquals(Component.empty(), manager.getComponent("title-success"));
    assertEquals(
        "Hello <red>Alex",
        PlainTextComponentSerializer.plainText()
            .serialize(manager.getComponent("example", Map.of("name", "<red>Alex"))));
  }
}
