package me.maybeizen.ZenRTP.command;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import me.maybeizen.ZenRTP.ZenRTP;
import me.maybeizen.ZenRTP.config.MessageManager;
import org.bukkit.command.CommandSender;
import org.junit.jupiter.api.Test;

class RTPCommandTest {
  @Test
  void permissionDenialDoesNotAccessTargetOrScheduleWork() {
    ZenRTP plugin = mock(ZenRTP.class);
    MessageManager messages = mock(MessageManager.class);
    when(plugin.getMessageManager()).thenReturn(messages);
    CommandSender sender = mock(CommandSender.class);
    RTPCommand handler = new RTPCommand(plugin, "rtpo");
    assertTrue(handler.executeCommand(sender, new String[] {"Victim"}));
    verify(messages).send(sender, "no-permission");
    verify(plugin, never()).getPlatform();
    assertTrue(handler.suggestions(sender, new String[] {""}).isEmpty());
    assertEquals("zenrtp.others", handler.permission());
  }

  @Test
  void invalidAdminUsageDoesNotReload() {
    ZenRTP plugin = mock(ZenRTP.class);
    when(plugin.getMessageManager()).thenReturn(mock(MessageManager.class));
    CommandSender sender = mock(CommandSender.class);
    when(sender.hasPermission("zenrtp.admin")).thenReturn(true);
    assertFalse(new RTPCommand(plugin, "zenrtp").executeCommand(sender, new String[] {"unknown"}));
    verify(plugin, never()).reloadPlugin();
  }
}
