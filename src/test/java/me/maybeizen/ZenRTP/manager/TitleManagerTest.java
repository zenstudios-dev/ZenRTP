package me.maybeizen.ZenRTP.manager;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import java.time.Duration;
import java.util.UUID;
import me.maybeizen.ZenRTP.config.*;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.title.Title;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.*;
import org.mockito.ArgumentCaptor;

class TitleManagerTest {
  ConfigManager settings;
  MessageManager messages;
  TitleManager manager;
  Player player;
  UUID request;

  @BeforeEach
  void setup() {
    settings = mock(ConfigManager.class);
    messages = mock(MessageManager.class);
    player = mock(Player.class);
    when(player.getUniqueId()).thenReturn(UUID.randomUUID());
    request = UUID.randomUUID();
    when(settings.isEnableTitles()).thenReturn(true);
    when(settings.isEnableCancelTitle()).thenReturn(true);
    when(settings.getTitleFadeIn()).thenReturn(10);
    when(settings.getTitleStay()).thenReturn(40);
    when(settings.getTitleFadeOut()).thenReturn(10);
    when(messages.getComponent(anyString()))
        .thenAnswer(call -> Component.text((String) call.getArgument(0)));
    manager = new TitleManager(messages);
  }

  @Test
  void pendingTitleRemainsVisibleBeyondDefaultCountdown() {
    manager.begin(player, request, settings);
    var title = ArgumentCaptor.forClass(Title.class);
    verify(player).showTitle(title.capture());
    assertEquals(Component.text("title-teleporting"), title.getValue().title());
    assertEquals(Component.text("subtitle-teleporting"), title.getValue().subtitle());
    assertTrue(title.getValue().times().stay().compareTo(Duration.ofSeconds(3)) > 0);
  }

  @Test
  void successReplacesPendingAndUsesConfiguredTimes() {
    manager.begin(player, request, settings);
    manager.success(player, request);
    var title = ArgumentCaptor.forClass(Title.class);
    verify(player, times(2)).showTitle(title.capture());
    Title last = title.getAllValues().getLast();
    assertEquals(Component.text("title-success"), last.title());
    assertEquals(Duration.ofMillis(500), last.times().fadeIn());
    assertEquals(Duration.ofSeconds(2), last.times().stay());
    assertEquals(Duration.ofMillis(500), last.times().fadeOut());
    verify(player).clearTitle();
  }

  @Test
  void staleCallbackCannotReplaceOrClearNewTitle() {
    manager.begin(player, request, settings);
    manager.begin(player, UUID.randomUUID(), settings);
    clearInvocations(player);
    manager.success(player, request);
    manager.clear(player, request);
    verify(player, never()).showTitle(any(Title.class));
    verify(player, never()).clearTitle();
  }

  @Test
  void cancelledTitleIsDistinctAndReplacesPending() {
    manager.begin(player, request, settings);
    manager.cancelled(player, request);
    var title = ArgumentCaptor.forClass(Title.class);
    verify(player, times(2)).showTitle(title.capture());
    assertEquals(Component.text("title-cancelled"), title.getAllValues().getLast().title());
  }

  @Test
  void failureClearsHeldTitleOnlyOnce() {
    manager.begin(player, request, settings);
    manager.clear(player, request);
    manager.clear(player, request);
    verify(player).clearTitle();
    verify(player).showTitle(any(Title.class));
  }

  @Test
  void disabledTitlesDoNotClearAnotherPluginsTitle() {
    when(settings.isEnableTitles()).thenReturn(false);
    when(settings.isEnableCancelTitle()).thenReturn(false);
    manager.begin(player, request, settings);
    manager.success(player, request);
    manager.close();
    verify(player, never()).showTitle(any(Title.class));
    verify(player, never()).clearTitle();
  }

  @Test
  void cancellationFlagSuppressesCancellationButClearsPending() {
    when(settings.isEnableCancelTitle()).thenReturn(false);
    manager.begin(player, request, settings);
    manager.cancelled(player, request);
    verify(player).showTitle(any(Title.class));
    verify(player).clearTitle();
  }

  @Test
  void disconnectDiscardsAndShutdownClearsRemainingHeldTitle() {
    manager.begin(player, request, settings);
    manager.discard(player, request);
    manager.close();
    verify(player, never()).clearTitle();
    manager.begin(player, UUID.randomUUID(), settings);
    manager.close();
    verify(player).clearTitle();
  }

  @Test
  void intentionallyBlankTitleIsPreserved() {
    when(messages.getComponent(anyString())).thenReturn(Component.empty());
    manager.begin(player, request, settings);
    var title = ArgumentCaptor.forClass(Title.class);
    verify(player).showTitle(title.capture());
    assertEquals(Component.empty(), title.getValue().title());
    assertEquals(Component.empty(), title.getValue().subtitle());
  }
}
