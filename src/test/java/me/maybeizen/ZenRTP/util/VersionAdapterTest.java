package me.maybeizen.ZenRTP.util;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.List;
import net.kyori.adventure.key.Key;
import org.bukkit.Keyed;
import org.bukkit.NamespacedKey;
import org.junit.jupiter.api.Test;

class VersionAdapterTest {
  @Test
  void soundAliasesResolveThroughStableKeyedInterface() {
    Keyed sound = mock(Keyed.class);
    when(sound.getKey()).thenReturn(NamespacedKey.minecraft("block.note_block.bass"));
    var names = VersionAdapter.soundNames(List.of(sound));
    Key expected = Key.key("minecraft:block.note_block.bass");
    assertEquals(expected, names.get("BLOCK_NOTE_BLOCK_BASS"));
    assertEquals(expected, names.get("block.note_block.bass"));
    assertEquals(expected, names.get("minecraft:block.note_block.bass"));
  }
}
