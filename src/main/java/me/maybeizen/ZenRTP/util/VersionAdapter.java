package me.maybeizen.ZenRTP.util;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.sound.Sound;
import org.bukkit.Bukkit;
import org.bukkit.Keyed;
import org.bukkit.Registry;
import org.bukkit.entity.Player;

/** Native sound keys avoid relying on Bukkit Sound's changing enum/interface implementation. */
public final class VersionAdapter {
  private static volatile Map<String, Key> sounds = Map.of();
  private static final Set<String> warned = ConcurrentHashMap.newKeySet();
  private static String serverVersion;

  private VersionAdapter() {}

  public static void init() {
    serverVersion = Bukkit.getMinecraftVersion();
    sounds = soundNames(Registry.SOUNDS);
    warned.clear();
    Bukkit.getLogger().info("[ZenRTP] Detected server version: " + serverVersion);
  }

  static Map<String, Key> soundNames(Iterable<? extends Keyed> registry) {
    Map<String, Key> names = new HashMap<>();
    for (Keyed value : registry) {
      var name = value.getKey();
      Key key = Key.key(name.getNamespace(), name.getKey());
      names.put(key.asString(), key);
      if (name.getNamespace().equals("minecraft")) {
        names.put(name.getKey(), key);
        names.put(name.getKey().replace('.', '_').toUpperCase(Locale.ROOT), key);
      }
    }
    return Map.copyOf(names);
  }

  public static void playTeleportSound(Player player) {
    play(player, Key.key("minecraft:entity.enderman.teleport"), 1f);
  }

  public static void playRequestSound(Player player) {
    play(player, Key.key("minecraft:block.note_block.pling"), 1f);
  }

  public static void playCancelSound(Player player, String name) {
    Key key = sounds.get(name);
    if (key == null) {
      key = Key.key("minecraft:block.note_block.bass");
      if (warned.add(name))
        Bukkit.getLogger()
            .warning("[ZenRTP] Unknown cancel sound: " + name + "; using block.note_block.bass");
    }
    play(player, key, .5f);
  }

  private static void play(Player player, Key name, float pitch) {
    player.playSound(Sound.sound(name, Sound.Source.MASTER, 1f, pitch));
  }

  public static String getServerVersion() {
    return serverVersion;
  }
}
