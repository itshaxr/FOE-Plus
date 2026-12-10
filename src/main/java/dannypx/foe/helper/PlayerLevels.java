package dannypx.foe.helper;

import net.minecraft.client.Minecraft;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Other players' fishing levels, as the server shows them: before their name in chat ("! [302] cceddie » hi") and,
 * where it's there, in the player list's line. For the Contest panel's "who's in this bracket" list.
 */
public final class PlayerLevels {
    private PlayerLevels() {}

    /// Lower-case name → level, last seen.
    private static final Map<String, Integer> LEVELS = new ConcurrentHashMap<>();
    // kept between games (a few thousand names is tiny), so never thrown away under memory pressure
    static { dannypx.foe.handler.logic.MemoryGuard.register("playerLevels", LEVELS::size, () -> {}); }
    static final int MAX = 30_000;
    private static volatile boolean loaded, dirty;

    private static java.nio.file.Path file() {
        return net.fabricmc.loader.api.FabricLoader.getInstance().getConfigDir().resolve(dannypx.foe.FishOnMCExtras.MOD_ID).resolve("player_levels.json");
    }

    /// The levels seen in earlier games (and read from your old logs).
    public static synchronized void load() {
        if (loaded) return;
        loaded = true;
        try {
            java.nio.file.Path f = file();
            if (!java.nio.file.Files.exists(f)) return;
            java.lang.reflect.Type t = new com.google.gson.reflect.TypeToken<Map<String, Integer>>() {}.getType();
            Map<String, Integer> m = new com.google.gson.Gson().fromJson(java.nio.file.Files.readString(f), t);
            if (m != null) m.forEach(LEVELS::putIfAbsent);
        } catch (Exception e) {
            dannypx.foe.handler.logic.LoggerHandler.info("PlayerLevels: couldn't read player_levels.json (" + e.getMessage() + ")");
        }
    }

    public static synchronized void save() {
        if (!dirty) return;
        dirty = false;
        try {
            java.nio.file.Path f = file(), tmp = f.resolveSibling("player_levels.json.tmp");
            java.nio.file.Files.createDirectories(f.getParent());
            java.nio.file.Files.writeString(tmp, new com.google.gson.Gson().toJson(new java.util.TreeMap<>(LEVELS)));
            java.nio.file.Files.move(tmp, f, java.nio.file.StandardCopyOption.REPLACE_EXISTING, java.nio.file.StandardCopyOption.ATOMIC_MOVE);
        } catch (Exception e) {
            dannypx.foe.handler.logic.LoggerHandler.error(e);
        }
    }

    /// Names and levels read from old logs, oldest first (a later one wins).
    public static void seed(Map<String, Integer> seen) {
        load();
        if (seen.isEmpty()) return;
        seen.forEach(LEVELS::put);
        dirty = true;
        save();
    }

    private static long savedAt;

    /// Saved now and then as it changes (and when the game closes), so a crash loses little.
    private static void saveNowAndThen() {
        long now = System.currentTimeMillis();
        if (!dirty || now - savedAt < 120_000L) return;
        savedAt = now;
        save();
    }

    private static void put(String name, int level) {
        if (LEVELS.size() >= MAX && !LEVELS.containsKey(name)) return;
        Integer was = LEVELS.put(name, level);
        if (was == null || was != level) dirty = true;
    }

    /// "! [302]   cceddie » ..." (rank badges between, already taken out): the level, then the name before the "»".
    static final Pattern CHAT = Pattern.compile("^!\\s*\\[(\\d{1,4})]\\s*(?:.*?\\s)?([A-Za-z0-9_]{2,16})\\s*»");
    /// A level in brackets anywhere in a player-list line ("[302] cceddie").
    static final Pattern TAB = Pattern.compile("\\[(\\d{1,4})]");

    static String clean(String raw) {
        String t = net.minecraft.ChatFormatting.stripFormatting(raw == null ? "" : raw);
        return t == null ? "" : t.replaceAll("[\\uE000-\\uF8FF]", " ").trim();
    }

    /// A chat line's name and level ("! [302] cceddie » hi" → cceddie, 302), or null.
    public static Map.Entry<String, Integer> levelIn(String raw) {
        Matcher m = CHAT.matcher(clean(raw));
        if (!m.find()) return null;
        try {
            int level = Integer.parseInt(m.group(1));
            return level > 0 && level < 10_000 ? Map.entry(m.group(2).toLowerCase(Locale.ROOT), level) : null;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /// Every chat line.
    public static void onChat(String raw) {
        Matcher m = CHAT.matcher(clean(raw));
        if (!m.find()) return;
        try {
            int level = Integer.parseInt(m.group(1));
            if (level > 0 && level < 10_000) {
                load();
                put(m.group(2).toLowerCase(Locale.ROOT), level);
                saveNowAndThen();
            }
        } catch (NumberFormatException ignored) {
        }
    }

    /// A player's level: from their player-list line if it has one, else as last seen in chat; -1 if not known.
    public static int of(net.minecraft.client.multiplayer.PlayerInfo info) {
        if (info == null) return -1;
        if (info.getTabListDisplayName() != null) {
            Matcher m = TAB.matcher(clean(info.getTabListDisplayName().getString()));
            if (m.find()) {
                try {
                    int l = Integer.parseInt(m.group(1));
                    put(info.getProfile().name().toLowerCase(Locale.ROOT), l);
                    return l;
                } catch (NumberFormatException ignored) {
                }
            }
        }
        return LEVELS.getOrDefault(info.getProfile().name().toLowerCase(Locale.ROOT), -1);
    }

    /// Who's online in a level bracket (highest first), and how many others are online whose level isn't known yet.
    public record Bracket(List<Map.Entry<String, Integer>> players, int unknown) {}

    private static boolean toldTab;

    public static Bracket online(int low, int high) {
        load();
        List<Map.Entry<String, Integer>> in = new ArrayList<>();
        int unknown = 0;
        Minecraft mc = Minecraft.getInstance();
        if (mc.getConnection() != null) {
            for (var info : mc.getConnection().getOnlinePlayers()) {
                String name = info.getProfile().name();
                if (name == null || name.isEmpty() || name.startsWith("CIT-") || name.contains(" ")) continue;
                if (!toldTab && info.getTabListDisplayName() != null) {
                    toldTab = true;   // what the player list shows, once, to see whether it has levels
                    dannypx.foe.handler.logic.LoggerHandler.info("PlayerLevels: a player list line reads \"" + clean(info.getTabListDisplayName().getString()) + "\"");
                }
                int l = of(info);
                if (l < 0) unknown++;
                else if (l >= low && l <= high) in.add(Map.entry(name, l));
            }
        }
        in.sort((a, b) -> b.getValue() != a.getValue().intValue() ? Integer.compare(b.getValue(), a.getValue()) : a.getKey().compareToIgnoreCase(b.getKey()));
        return new Bracket(in, unknown);
    }
}
