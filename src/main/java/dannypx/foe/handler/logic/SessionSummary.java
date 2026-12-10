package dannypx.foe.handler.logic;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import dannypx.foe.config.Configs;
import dannypx.foe.helper.FoeChat;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.item.ItemStack;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The Session Summary (O → Stats, or its key): this session at a glance, as a card (SessionSummaryScreen) and as a few
 * chat lines. When you log out it's kept as your last session (config/fishonmcextras/last_session.json): its chat lines
 * come up when you're next in game, with a button for its card.
 */
public final class SessionSummary {
    private SessionSummary() {}

    public static final String[] RARITIES = {"common", "rare", "epic", "legendary", "mythical"};
    public static final String[] VARIANTS = {"albino", "melanistic", "trophy", "fabled"};

    /// One session, as the card and the chat lines show it. Saved as JSON for your last session.
    public static final class Snapshot {
        public String player = "";
        public long startedAt, endedAt;
        public long fishMs;
        public int fish;
        public double perHour;
        public int pets;
        public int[] petRarities = new int[5];
        /// Fishing contests that paid you: how many, your best place, and what they paid.
        public int contests, contestBestRank, contestShards;
        public double contestMoney, contestXp;
        public java.util.Map<String, Integer> contestItems = new java.util.LinkedHashMap<>();
        /// Every pet pulled, in order (for the Pets tab).
        public List<SessionStatsHandler.PetPull> petPulls = new ArrayList<>();
        public int[] fishRarities = new int[5];
        public int shards;
        public int quests;
        public int variants;
        public int[] variantCounts = new int[4];
        public int cryptids;
        public double sold, rewards;
        public long tipped;
        public int tips;
        public String bestName, bestRarity;
        public double bestValue;
        public JsonElement bestIcon;
        /// Fishing time at each place, most first: {name, ms}.
        public List<Place> places = new ArrayList<>();
        /// The events you fished in (Fish Frenzies, mini events, Gold Rushes).
        public List<EventLine> events = new ArrayList<>();
        /// Shown in chat when you're next in game (once).
        public boolean announce;

        /// The best catch's picture, read once (kept in memory for this session's card).
        public transient ItemStack icon;

        public double earned() { return sold + rewards; }

        public boolean empty() {
            return fish == 0 && pets == 0 && shards == 0 && quests == 0 && cryptids == 0 && earned() <= 0 && tipped == 0;
        }

        public ItemStack icon() {
            if (icon == null) icon = dannypx.foe.helper.ItemIcons.decode(bestIcon);
            return icon;
        }
    }

    public record Place(String name, long ms) {}

    /// An event you fished in this session: what it was, where, your counts in it, how long you fished it, when it
    /// ended (or that it's still `on`), and whether it was your best Gold Rush.
    public record EventLine(String what, String place, int fish, int shards, int pets, int variants, long ms, long at, boolean on, boolean best,
                            EventDetail detail) {}

    /// What you got in an event, in full (for its page in the Session Summary): what your fish were worth, your best
    /// fish and pet, fish of each rarity, variants by name, gigantic fish, cryptid items, and each pet quality.
    public record EventDetail(double value, String bestFish, String bestFishRarity, double bestFishValue,
                              String bestPet, String bestPetRarity, String bestPetRating, int bestPetRatingColor, float bestPetPercent,
                              int[] rarities, java.util.Map<String, Integer> variantNames, int gigantic, int cryptids,
                              java.util.Map<String, Integer> petQualities) {}

    /// This session, now.
    public static Snapshot current() {
        SessionStatsHandler s = SessionStatsHandler.instance();
        Snapshot out = new Snapshot();
        Minecraft mc = Minecraft.getInstance();
        out.player = mc.player != null ? mc.player.getGameProfile().name() : mc.getUser().getName();
        out.startedAt = s.startedAt();
        out.endedAt = System.currentTimeMillis();
        out.fishMs = s.fishTimeMs();
        out.fish = s.fish();
        out.perHour = s.fishPerHour();
        out.pets = s.petsShown();
        out.petRarities = s.petRarities();
        out.petPulls = new ArrayList<>(s.petPulls());
        out.contests = ContestRewards.placed;
        out.contestBestRank = ContestRewards.bestRank;
        out.contestShards = ContestRewards.shards;
        out.contestMoney = ContestRewards.money;
        out.contestXp = ContestRewards.xp;
        out.contestItems = new java.util.LinkedHashMap<>(ContestRewards.items);
        for (int i = 0; i < RARITIES.length; i++) out.fishRarities[i] = s.rarity(RARITIES[i]);
        out.shards = s.shardsShown();
        out.quests = s.quests();
        out.variants = s.variantsTotal();
        for (int i = 0; i < VARIANTS.length; i++) out.variantCounts[i] = s.variant(VARIANTS[i]);
        out.cryptids = s.cryptids();
        out.sold = s.sold();
        out.rewards = s.rewards();
        long[] t = s.tipped();
        out.tipped = t[0];
        out.tips = (int) t[1];
        SessionStatsHandler.Best b = s.best();
        if (b != null) {
            out.bestName = b.name();
            out.bestRarity = b.rarity();
            out.bestValue = b.value();
            out.icon = b.icon();
            out.bestIcon = b.iconJson();
        }
        for (var e : s.places()) out.places.add(new Place(e.getKey(), e.getValue()));
        out.events = new ArrayList<>(EventStats.since(out.startedAt));
        return out;
    }

    //region Your last session
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static Snapshot last;
    private static boolean lastRead;

    private static Path file() {
        return net.fabricmc.loader.api.FabricLoader.getInstance().getConfigDir()
                .resolve(dannypx.foe.FishOnMCExtras.MOD_ID).resolve("last_session.json");
    }

    /// Your last session (before this one), or null.
    public static Snapshot last() {
        if (lastRead) return last;
        lastRead = true;
        try {
            Path f = file();
            if (Files.exists(f)) last = GSON.fromJson(Files.readString(f), Snapshot.class);
        } catch (Throwable e) {
            last = null;
        }
        if (last != null && last.places == null) last.places = new ArrayList<>();
        if (last != null && last.events == null) last.events = new ArrayList<>();
        if (last != null && (last.petRarities == null || last.petRarities.length != 5)) last.petRarities = new int[5];
        if (last != null && last.petPulls == null) last.petPulls = new ArrayList<>();
        if (last != null && (last.fishRarities == null || last.fishRarities.length != 5)) last.fishRarities = new int[5];
        if (last != null && (last.variantCounts == null || last.variantCounts.length != 4)) last.variantCounts = new int[4];
        return last;
    }

    private static void saveLast() {
        if (last == null) return;
        String json = GSON.toJson(last);
        Path f = file();
        net.minecraft.util.Util.ioPool().execute(() -> {
            try {
                Files.createDirectories(f.getParent());
                Files.writeString(f, json);
            } catch (Throwable ignored) {
                // kept in memory for this game
            }
        });
    }

    /// Logging out (before the session's counts are cleared): this session becomes your last one, if anything
    /// happened in it.
    public static void onLeave() {
        Snapshot now = current();
        if (now.empty()) return;
        now.announce = true;
        last = now;
        lastRead = true;
        saveLast();
    }

    /// Ticks since you joined the server (-1: not in game).
    private static int joinedTicks = -1;

    public static void onJoin() {
        joinedTicks = 0;
    }

    /// Each tick: a few seconds after you're in game, your last session's lines (once).
    public static void tick(Minecraft mc) {
        if (joinedTicks < 0) return;
        if (mc.player == null || mc.level == null) return;
        if (++joinedTicks < 100) return;
        joinedTicks = -1;
        Snapshot s = last();
        if (s == null || !s.announce) return;
        s.announce = false;
        saveLast();
        if (!Configs.mainConfig.enableMod.get() || !Configs.hudConfig.lastSessionChat.get()) return;
        for (Component line : chatLines(s, true)) FoeChat.send(line);
    }
    //endregion

    //region Chat
    /// The chat lines for a session: a heading, the counts, money, the best catch and (when `button`) [Open card].
    public static List<Component> chatLines(Snapshot s, boolean lastSession) {
        List<Component> out = new ArrayList<>();
        MutableComponent head = FoeChat.line(lastSession ? "LAST SESSION" : "SESSION", FoeChat.GOLD)
                .append(FoeChat.white(duration(s.fishMs))).append(FoeChat.text(" fished"));
        if (s.endedAt > 0 && lastSession) head.append(FoeChat.sep()).append(FoeChat.text(date(s.endedAt)));
        out.add(head);
        MutableComponent counts = indent()
                .append(FoeChat.text("Fish ")).append(FoeChat.number(s.fish))
                .append(Component.literal(" (" + Math.round(s.perHour) + "/h)").withStyle(ChatFormatting.DARK_GRAY))
                .append(FoeChat.sep()).append(FoeChat.text("Variants ")).append(FoeChat.number(s.variants))
                .append(FoeChat.sep()).append(FoeChat.text("Pets ")).append(FoeChat.number(s.pets));
        out.add(counts);
        out.add(indent()
                .append(FoeChat.text("Shards ")).append(FoeChat.number(s.shards))
                .append(FoeChat.sep()).append(FoeChat.text("Cryptid items ")).append(FoeChat.number(s.cryptids))
                .append(FoeChat.sep()).append(FoeChat.text("Quests ")).append(FoeChat.number(s.quests)));
        MutableComponent money = indent().append(FoeChat.text("Earned "))
                .append(Component.literal("+" + money(s.earned())).withStyle(ChatFormatting.GREEN));
        if (s.earned() > 0) money.append(Component.literal(" (sold " + money(s.sold) + ", rewards " + money(s.rewards) + ")").withStyle(ChatFormatting.DARK_GRAY));
        money.append(FoeChat.sep()).append(FoeChat.text("Tipped ")).append(Component.literal(money(s.tipped)).withStyle(ChatFormatting.YELLOW));
        out.add(money);
        if (s.events != null && !s.events.isEmpty()) {
            MutableComponent ev = indent().append(FoeChat.text("Events "));
            for (int i = 0; i < s.events.size(); i++) {
                EventLine e = s.events.get(i);
                if (i > 0) ev.append(FoeChat.sep());
                ev.append(FoeChat.white(e.what())).append(Component.literal(" " + e.fish() + " fish"
                        + (e.what().equals("Gold Rush") ? ", " + e.shards() + " shards" : "")).withStyle(ChatFormatting.GRAY));
            }
            out.add(ev);
        }
        if (s.bestName != null) {
            out.add(indent().append(FoeChat.text("Best catch "))
                    .append(Component.literal(s.bestName).withColor(rarityColor(s.bestRarity)))
                    .append(Component.literal(" (" + money(s.bestValue) + ")").withStyle(ChatFormatting.DARK_GRAY)));
        }
        if (lastSession) {
            out.add(indent().append(Component.literal("[Open card]").withStyle(st -> st.withColor(ChatFormatting.GREEN)
                    .withClickEvent(new ClickEvent.RunCommand("foe session last"))
                    .withHoverEvent(new HoverEvent.ShowText(Component.literal("Open your last session's Session Summary card"))))));
        }
        return out;
    }

    private static MutableComponent indent() {
        return Component.literal("  ");
    }

    /// The session as plain text, for the clipboard.
    public static String plain(Snapshot s, boolean lastSession) {
        StringBuilder out = new StringBuilder();
        for (Component c : chatLines(s, false)) {
            String t = c.getString().replace("[FOE+] ", "").strip();
            if (!t.isEmpty()) out.append(t).append('\n');
        }
        if (!s.places.isEmpty()) {
            out.append("Where: ");
            for (int i = 0; i < Math.min(3, s.places.size()); i++) {
                if (i > 0) out.append(", ");
                out.append(s.places.get(i).name()).append(' ').append(duration(s.places.get(i).ms()));
            }
            out.append('\n');
        }
        out.append("(foe+ Session Summary)");
        return out.toString();
    }
    //endregion

    //region Words
    /// "2h 14m", "34m", "45s".
    public static String duration(long ms) {
        long m = Math.max(0, ms) / 60_000L;
        if (m >= 60) return (m / 60) + "h " + (m % 60) + "m";
        if (m > 0) return m + "m";
        return Math.max(0, ms) / 1000L + "s";
    }

    /// "Dec 5".
    public static String date(long at) {
        return new java.text.SimpleDateFormat("MMM d", Locale.ENGLISH).format(new java.util.Date(at));
    }

    /// "$184K", "$3.2K", "$950", "$1.25M".
    public static String money(double v) {
        if (v >= 1_000_000_000) return "$" + trim(v / 1e9) + "B";
        if (v >= 1_000_000) return "$" + trim(v / 1e6) + "M";
        if (v >= 100_000) return "$" + Math.round(v / 1e3) + "K";
        if (v >= 1_000) return "$" + trim1(v / 1e3) + "K";
        return "$" + Math.round(v);
    }

    private static String trim(double v) {
        return String.format(Locale.ROOT, "%.2f", v).replaceAll("\\.?0+$", "");
    }

    private static String trim1(double v) {
        return String.format(Locale.ROOT, "%.1f", v).replaceAll("\\.0$", "");
    }

    /// The game's colour for a rarity, white when it isn't one.
    public static int rarityColor(String rarity) {
        int c = dannypx.foe.helper.FoeLocations.rarityColor(rarity);
        return c >= 0 ? c : 0xFFFFFF;
    }

    /// "mythical" → "Mythical".
    public static String rarityName(String rarity) {
        if (rarity == null || rarity.isEmpty()) return "";
        return Character.toUpperCase(rarity.charAt(0)) + rarity.substring(1).toLowerCase(Locale.ROOT);
    }
    //endregion
}
