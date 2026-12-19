package dannypx.foe.handler.fetch;

import dannypx.foe.config.Configs;
import dannypx.foe.handler.io.StatsSnapshots;
import dannypx.foe.handler.store.StatsDataHandler;
import dannypx.foe.handler.store.StatsDataHandler.Stat;
import dannypx.foe.item.FishTagObject;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.ItemStack;

import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The /collections menu holds the server's own counts: "All Fish Collection (99,107/100K)", one for each rarity
 * (Common … Mythical), Gigantic, and each variant (Albino, Melanistic, Trophy, Fabled). When it's open, the All-Time
 * stats take those (fish caught, rarities, Gigantic, variants), keeping every dry streak. Counts the mod missed (a
 * catch while it wasn't running, an import that read /stats wrong) come right this way.
 */
public final class CollectionsSync {
    private CollectionsSync() {}

    /// "(9,383/10K)": the first number is your count, exact.
    private static final Pattern COUNT = Pattern.compile("\\(([\\d,]+)\\s*/");

    private static final Map<String, String[]> WHERE = Map.ofEntries(
            Map.entry("Common", new String[]{FishTagObject.RARITY, "common"}),
            Map.entry("Rare", new String[]{FishTagObject.RARITY, "rare"}),
            Map.entry("Epic", new String[]{FishTagObject.RARITY, "epic"}),
            Map.entry("Legendary", new String[]{FishTagObject.RARITY, "legendary"}),
            Map.entry("Mythical", new String[]{FishTagObject.RARITY, "mythical"}),
            Map.entry("Gigantic", new String[]{FishTagObject.FISH_SIZE, "gigantic"}),
            Map.entry("Albino", new String[]{FishTagObject.VARIANT, "albino"}),
            Map.entry("Melanistic", new String[]{FishTagObject.VARIANT, "melanistic"}),
            Map.entry("Trophy", new String[]{FishTagObject.VARIANT, "trophy"}),
            Map.entry("Fabled", new String[]{FishTagObject.VARIANT, "fabled"}));

    private static long lastAt = 0L;

    //region Whose collection
    /// When you started looking at someone else (a command with their name, or right-clicking them); 0: you aren't.
    private static long otherSince = 0L;
    /// When the last menu was open, while looking at someone else (it ends a moment after the menus close).
    private static long otherMenuAt = 0L;
    /// Commands that open your own collections or profile with no name, and someone else's with one.
    private static final Pattern VIEW = Pattern.compile("^(?:collections?|colls?|col|profile|prof|p|stats|view|inspect|showcase|pets?|player)\\s+(\\S+)", Pattern.CASE_INSENSITIVE);

    /// A command you typed: "/collections Steve" (or /profile Steve...) is a look at Steve's, never yours; any other
    /// command naming a player on the server is too (the menus it opens may be theirs).
    public static void onCommand(String command) {
        if (command == null) return;
        String c = command.trim();
        if (c.startsWith("/")) c = c.substring(1);
        String mine = myName();
        Matcher m = VIEW.matcher(c);
        if (m.find()) {
            if (mine == null || !m.group(1).equalsIgnoreCase(mine)) lookingAtOther();
            else otherSince = 0L;
            return;
        }
        String[] words = c.split("\\s+");
        if (words.length < 2) {
            // a plain "/collections" (or "/profile"): yours again
            if (words.length == 1 && (words[0].toLowerCase(Locale.ROOT).startsWith("col") || words[0].equalsIgnoreCase("profile"))) otherSince = 0L;
            return;
        }
        var conn = Minecraft.getInstance().getConnection();
        if (conn == null) return;
        for (int i = 1; i < words.length; i++) {
            String w = words[i];
            if (mine != null && w.equalsIgnoreCase(mine)) continue;
            for (var info : conn.getOnlinePlayers()) {
                if (info.getProfile().name().equalsIgnoreCase(w)) { lookingAtOther(); return; }
            }
        }
    }

    /// You're looking at someone else (their name in a command, or you right-clicked them).
    public static void lookingAtOther() {
        otherSince = System.currentTimeMillis();
        otherMenuAt = 0L;
    }

    /// Each tick: looking at someone else ends 2 s after their menus close (or 10 s on, if none opened).
    public static void tick() {
        if (otherSince == 0L) return;
        long now = System.currentTimeMillis();
        if (Minecraft.getInstance().screen instanceof net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?>) {
            otherMenuAt = now;
            return;
        }
        long since = otherMenuAt != 0L ? now - otherMenuAt : now - otherSince;
        if (since > (otherMenuAt != 0L ? 2_000L : 10_000L)) otherSince = 0L;
    }

    private static String myName() {
        var p = Minecraft.getInstance().player;
        return p == null ? null : p.getGameProfile().name();
    }

    /// Whose menu this is, from the player heads in it: 1 yours, -1 someone else's, 0 no head says.
    static int headsSay(List<ItemStack> items) {
        var p = Minecraft.getInstance().player;
        if (p == null) return 0;
        java.util.UUID me = p.getUUID();
        String mine = p.getGameProfile().name();
        int say = 0;
        for (ItemStack st : items) {
            if (st.isEmpty()) continue;
            var profile = st.get(DataComponents.PROFILE);
            if (profile == null) continue;
            try {
                java.util.UUID id = profile.partialProfile().id();
                String name = profile.name().orElse(null);
                boolean named = name != null && !name.isBlank();
                if ((id != null && id.equals(me)) || (named && name.equalsIgnoreCase(mine))) say = 1;
                // only a real player's head (named like a player); decorative heads have no name
                else if (named && name.matches("[A-Za-z0-9_]{3,16}")) return -1;
            } catch (RuntimeException ignored) { }
        }
        return say;
    }
    //endregion


    /// The collection counts on this menu (name without " Collection" → count); empty when it isn't /collections.
    static Map<String, Integer> read(List<ItemStack> items) {
        Map<String, Integer> out = new LinkedHashMap<>();
        for (ItemStack st : items) {
            if (st.isEmpty()) continue;
            String name = st.getHoverName().getString().trim();
            if (!name.endsWith(" Collection")) continue;
            var lore = st.get(DataComponents.LORE);
            if (lore == null) continue;
            for (Component line : lore.lines()) {
                Matcher m = COUNT.matcher(line.getString());
                if (m.find()) {
                    try {
                        out.put(name.substring(0, name.length() - " Collection".length()), Integer.parseInt(m.group(1).replace(",", "")));
                    } catch (NumberFormatException ignored) {}
                    break;
                }
            }
        }
        return out;
    }

    private static List<ItemStack> itemsOf(ChestMenu menu) {
        List<ItemStack> out = new ArrayList<>();
        int slots = menu.getRowCount() * 9;
        for (int i = 0; i < slots; i++) out.add(menu.getSlot(i).getItem());
        return out;
    }

    /// Called a moment after a /collections menu opens.
    public static void check(ChestMenu menu) {
        check(itemsOf(menu), false);
    }

    //region Once, on your first join on this version
    /// The first time you join on a version with this, FOE+ reads your /collections once in the background
    /// (hidden, like the Luck & Scale read of /menu) and puts its counts into your All-Time stats, whatever "Update
    /// from /collections" is set to. Never again after it worked once: a file in your data folder notes it.
    private static final long ONCE_AFTER_JOIN_MS = 20_000L;
    private static final long ONCE_RETRY_MS = 11 * 60_000L;
    private static long joinedAt = 0L;
    private static long onceAskedAt = 0L;
    private static Boolean onceDone = null;

    private static java.nio.file.Path onceFile() {
        var p = Minecraft.getInstance().player;
        if (p == null) return null;
        return net.fabricmc.loader.api.FabricLoader.getInstance().getConfigDir().resolve(dannypx.foe.FishOnMCExtras.MOD_ID)
                .resolve("data").resolve(p.getUUID().toString()).resolve("collections-read-once");
    }

    public static void onJoin() {
        joinedAt = System.currentTimeMillis();
        onceDone = null;
        onceAskedAt = 0L;
    }

    /// Each tick: asks for the one read when it's due (and again if it couldn't run, e.g. you fished the whole time).
    public static void onceTick() {
        if (joinedAt == 0L || Minecraft.getInstance().player == null) return;
        if (onceDone == null) {
            java.nio.file.Path f = onceFile();
            if (f == null) return;
            onceDone = java.nio.file.Files.exists(f);
        }
        if (onceDone) return;
        long now = System.currentTimeMillis();
        if (now - joinedAt < ONCE_AFTER_JOIN_MS) return;
        if (onceAskedAt != 0L && now - onceAskedAt < ONCE_RETRY_MS) return;
        onceAskedAt = now;
        dannypx.foe.handler.logic.LoggerHandler.info("Collections: reading /collections once to bring your stats up to date");
        dannypx.foe.handler.logic.SilentMenuHandler.instance().requestCollections();
    }

    /// The background read's items.
    public static boolean readSilently(List<ItemStack> items) {
        if (!check(items, true)) return false;
        {
            onceDone = true;
            java.nio.file.Path f = onceFile();
            try {
                if (f != null) {
                    java.nio.file.Files.createDirectories(f.getParent());
                    java.nio.file.Files.writeString(f, "Read /collections once on " + java.time.LocalDateTime.now() + "\n");
                }
            } catch (java.io.IOException e) {
                dannypx.foe.handler.logic.LoggerHandler.info("Collections: couldn't note the one read: " + e);
            }
        }
        return true;
    }
    //endregion

    /// Reads /collections' counts. `apply`: put them into your stats whatever the setting says (the one read). True
    /// when they were your counts and were read.
    private static boolean check(List<ItemStack> items, boolean apply) {
        Map<String, Integer> counts = read(items);
        Integer all = counts.get("All Fish");
        if (all == null || all <= 0) return false;
        // the one read only takes a complete menu (it can fill in slot by slot)
        if (apply && !counts.keySet().containsAll(WHERE.keySet())) return false;
        // someone else's collection is never taken as yours
        int heads = headsSay(items);
        if (heads < 0 || (!apply && heads == 0 && otherSince != 0L)) {
            dannypx.foe.handler.logic.LoggerHandler.info("Collections: someone else's, not read into your stats");
            return false;
        }
        long now = System.currentTimeMillis();
        if (!apply && now - lastAt < 3_000L) return false;      // a page flip, not a new look
        lastAt = now;

        java.util.Map<String, java.util.Map<String, Integer>> byCat = new LinkedHashMap<>();
        for (var e : WHERE.entrySet()) {
            Integer n = counts.get(e.getKey());
            if (n != null) byCat.computeIfAbsent(e.getValue()[0], k -> new LinkedHashMap<>()).put(e.getValue()[1], n);
        }
        if (!apply && !Configs.hudConfig.statsFromCollections.get()) {
            // nothing changed: only checked, so you can see FOE+'s counts are the server's
            List<String> diff = dannypx.foe.handler.store.StatsOverride.differences(all, byCat);
            dannypx.foe.handler.logic.LoggerHandler.info("Collections check: " + (diff.isEmpty() ? "all the same as FOE+'s" : String.join(", ", diff)));
            Minecraft mc = Minecraft.getInstance();
            if (mc.player != null) {
                var line = dannypx.foe.helper.FoeChat.line("STATS", dannypx.foe.helper.FoeChat.AQUA);
                if (diff.isEmpty()) line.append(Component.literal("Caught and every rarity, size and variant match /collections").withStyle(ChatFormatting.GREEN));
                else line.append(Component.literal("Not the same as /collections: ").withStyle(ChatFormatting.YELLOW))
                        .append(Component.literal(String.join(", ", diff.subList(0, Math.min(4, diff.size())))
                                + (diff.size() > 4 ? " and " + (diff.size() - 4) + " more" : "")).withStyle(ChatFormatting.GRAY));
                mc.player.displayClientMessage(line, false);
            }
            return true;
        }
        StatsSnapshots.take(StatsSnapshots.BEFORE_COLLECTIONS);
        // what you typed in yourself is asked about, the rest put in (keeping every dry streak)
        List<String> changed = dannypx.foe.handler.store.StatsOverride.offer("/collections", all, byCat);
        dannypx.foe.handler.logic.LoggerHandler.info("Collections" + (apply ? " (read once)" : "") + ": "
                + (changed.isEmpty() ? "nothing to change" : "updated " + String.join(", ", changed)));
        if (changed.isEmpty()) return true;

        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null) {
            String shown = String.join(", ", changed.subList(0, Math.min(4, changed.size())))
                    + (changed.size() > 4 ? " and " + (changed.size() - 4) + " more" : "");
            mc.player.displayClientMessage(dannypx.foe.helper.FoeChat.line("STATS", dannypx.foe.helper.FoeChat.AQUA)
                    .append(Component.literal("Updated from /collections: ").withStyle(ChatFormatting.GREEN))
                    .append(Component.literal(shown).withStyle(ChatFormatting.GRAY)), false);
        }
        return true;
    }
}
