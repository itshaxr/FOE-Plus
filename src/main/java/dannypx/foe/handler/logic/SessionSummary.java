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
 * The Session Summary (O → Fishing, or its key): this session at a glance, as a card (SessionPage, in the FOE+ menu) and as a few
 * chat lines. When you close the game it's kept as your last session (config/fishonmcextras/last_session.json): its chat
 * lines come up when you're next in game, with a button for its card.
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
        /// The last true variant caught (null: none).
        public LastVariant lastVariant;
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
                              java.util.Map<String, Integer> petQualities, String bestPetSource,
                              com.google.gson.JsonElement bestFishIcon, int bestFishColor,
                              /// the mini event weekend's: its best pulled, event and quest pet, and its quest and mission shards
                              SessionStatsHandler.PetPull bestPulled, SessionStatsHandler.PetPull bestEventPet,
                              SessionStatsHandler.PetPull bestQuestPet, int questShards, int missionShards,
                              /// the last variant (or Gigantic) you caught in it
                              LastVariant lastVariant,
                              /// the Christmas event's: your Candy Canes in all, the different ones of the server's
                              /// (caught, there are), and the last one you caught
                              long candyTotal, int candyUnique, int candyUniqueOf, LastVariant lastCandy) {}

    /// A variant fish caught: its name, its variant ("albino", "gigantic"...), rarity, when, picture and name colour.
    public record LastVariant(String fish, String kind, String rarity, long at, com.google.gson.JsonElement icon, int color) {
        /// A true variant (one kept from before, when a Gigantic fish counted too, isn't).
        public static LastVariant shown(LastVariant lv) {
            return lv == null || lv.kind() == null || "gigantic".equalsIgnoreCase(lv.kind()) ? null : lv;
        }

        /// From a fish just caught, if it's a true variant (Albino, Melanistic, Trophy, Fabled; else null: Gigantic is
        /// a size, not a variant).
        public static LastVariant of(dannypx.foe.item.FishTagObject fish) {
            if (fish == null) return null;
            String v = fish.getVariant() == null ? "" : fish.getVariant().toLowerCase(java.util.Locale.ROOT).trim();
            boolean variant = !v.isEmpty() && !v.equals("normal") && !v.equals("none");
            if (!variant) return null;
            return new LastVariant(SessionStatsHandler.catchName(fish), v,
                    fish.getRarity() == null ? "" : fish.getRarity().toLowerCase(java.util.Locale.ROOT), System.currentTimeMillis(),
                    dannypx.foe.helper.Safe.get("variant icon", () -> dannypx.foe.helper.ItemIcons.encode(dannypx.foe.helper.ItemIcons.pictureOf(fish.getItemStack())), null),
                    dannypx.foe.helper.Safe.get("variant color", () -> dannypx.foe.handler.store.PetNameColours.colourOf(fish.getItemStack().getHoverName()), 0));
        }
    }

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
        LastVariant lv = latestVariant;
        if (lv != null && lv.at() >= out.startedAt) out.lastVariant = lv;
        out.events = new ArrayList<>(EventStats.since(out.startedAt));
        return out;
    }

    /// The last true variant you caught (anywhere, this game).
    static volatile LastVariant latestVariant;

    /// A fish caught: the last variant, if it's one.
    static void noteVariant(LastVariant lv) {
        if (lv != null) latestVariant = lv;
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
        if (last != null) write(last, false);
    }

    /// Which write is the newest asked for, and the newest done: one that was still waiting never goes over a later one.
    private static long asked = 0L, done = 0L;

    /// `now`: before going on (the game's closing), else when there's time.
    private static void write(Snapshot s, boolean now) {
        String json = GSON.toJson(s);
        Path f = file();
        long at = ++asked;
        Runnable save = () -> {
            try {
                synchronized (GSON) {
                    if (at < done) return;
                    done = at;
                    Files.createDirectories(f.getParent());
                    dannypx.foe.helper.WholeFile.write(f, json);
                }
            } catch (Throwable ignored) {
                // kept in memory for this game
            }
        };
        if (now) save.run();
        else net.minecraft.util.Util.ioPool().execute(save);
    }

    /// You disconnected. The session goes on until the game's closed, so it's only written down (for the next time you
    /// play, should the game close any other way); your last one is still the one before it. With "Keep it when I
    /// disconnect" off it ends here. True: it ended.
    public static boolean onLeave() {
        if (!SessionStatsHandler.kept()) {
            end();
            return true;
        }
        keep(false);
        return false;
    }

    /// The game's closing.
    public static void onClose() {
        keep(true);
    }

    private static void keep(boolean closing) {
        last();   // (read first: this takes its file's place)
        Snapshot now = current();
        if (now.empty()) return;
        now.announce = true;
        write(now, closing);
    }

    /// This session becomes your last one, if anything happened in it (before its counts are cleared).
    static void end() {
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
        // a session you didn't fish in (no fish, under a minute fishing: only joined, claimed rewards): no lines
        if (s.fish == 0 && s.fishMs < 60_000L) return;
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
            // one entry for each kind (×2 when there were two), the totals added up; hovering it lists each one, and a
            // click opens the card on its Events tab. Events you caught nothing in are left out.
            java.util.LinkedHashMap<String, List<EventLine>> kinds = new java.util.LinkedHashMap<>();
            for (EventLine e : s.events) if (e != null && e.what() != null && e.fish() > 0) kinds.computeIfAbsent(e.what(), k -> new ArrayList<>()).add(e);
            if (!kinds.isEmpty()) {
                MutableComponent ev = indent().append(FoeChat.text("Events "));
                boolean first = true;
                for (var k : kinds.entrySet()) {
                    List<EventLine> list = k.getValue();
                    int fish = 0, shards = 0;
                    for (EventLine e : list) { fish += e.fish(); shards += e.shards(); }
                    // each in the server's colour for it (Gold Rush gold, Fish Frenzy aqua), as on the card's Events tab
                    int kc = switch (k.getKey()) {
                        case "Gold Rush" -> 0xFFAA00;
                        case "Fish Frenzy" -> 0x55FFFF;
                        case "Christmas Event" -> 0xFF5555;
                        default -> 0xFF77FF;
                    };
                    MutableComponent hover = Component.literal(k.getKey() + (list.size() > 1 ? " ×" + list.size() : "")).withColor(kc);
                    for (EventLine e : list) hover.append(Component.literal("\n" + eventDetail(e)).withStyle(ChatFormatting.GRAY));
                    hover.append(Component.literal("\nClick to see them in the card").withStyle(ChatFormatting.DARK_GRAY));
                    MutableComponent entry = Component.empty()
                            .append(Component.literal(k.getKey() + (list.size() > 1 ? " ×" + list.size() : "")).withColor(kc))
                            .append(Component.literal(" " + fish + " fish" + (shards > 0 ? ", " + shards + (shards == 1 ? " shard" : " shards") : ""))
                                    .withStyle(ChatFormatting.GRAY));
                    final MutableComponent tip = hover;
                    if (lastSession) entry.withStyle(st -> st.withHoverEvent(new HoverEvent.ShowText(tip))
                            .withClickEvent(new ClickEvent.RunCommand("foe session last events")));
                    else entry.withStyle(st -> st.withHoverEvent(new HoverEvent.ShowText(tip)));
                    if (!first) ev.append(FoeChat.sep());
                    first = false;
                    ev.append(entry);
                }
                out.add(ev);
            }
        }
        if (s.bestName != null) {
            out.add(indent().append(FoeChat.text("Best catch "))
                    .append(badged(s.bestName, rarityColor(s.bestRarity)))
                    .append(Component.literal(" (" + money(s.bestValue) + ")").withStyle(ChatFormatting.DARK_GRAY)));
        }
        if (lastSession) {
            out.add(indent().append(Component.literal("[Open card]").withStyle(st -> st.withColor(ChatFormatting.GREEN)
                    .withClickEvent(new ClickEvent.RunCommand("foe session last"))
                    .withHoverEvent(new HoverEvent.ShowText(Component.literal("Open your last session's Session Summary card"))))));
        }
        return out;
    }

    /// One event, for the hover: "9:12 PM · Key West · 13m · 23 fish, 3 shards · best pet Fox (82%)".
    static String eventDetail(EventLine e) {
        StringBuilder b = new StringBuilder();
        if (e.at() > 0) b.append(new java.text.SimpleDateFormat("h:mm a", java.util.Locale.ENGLISH).format(new java.util.Date(e.at())));
        if (e.place() != null && !e.place().isBlank()) b.append(b.length() > 0 ? " · " : "").append(e.place());
        if (e.ms() > 0) b.append(b.length() > 0 ? " · " : "").append(duration(e.ms()));
        b.append(b.length() > 0 ? " · " : "").append(e.fish()).append(" fish");
        if (e.shards() > 0) b.append(", ").append(e.shards()).append(e.shards() == 1 ? " shard" : " shards");
        var d = e.detail();
        if (d != null && d.bestPet() != null && !d.bestPet().isBlank()) {
            float pct = d.bestPetPercent() > 0 && d.bestPetPercent() <= 1 ? d.bestPetPercent() * 100 : d.bestPetPercent();
            b.append(" · best pet ").append(d.bestPet().replaceFirst("\\s+Pet$", ""));
            if (pct > 0) b.append(String.format(java.util.Locale.ROOT, " (%.0f%%)", pct));
        }
        return b.toString();
    }

    private static MutableComponent indent() {
        return Component.literal("  ");
    }

    /// A catch's name taken apart: the size and variants said before it ("gigantic", "candycane"), and the fish.
    public record FishName(List<String> kinds, String fish) {}

    /// Its size and variants as they can start a name, and what each is called in FOE+.
    private static final String[][] KINDS = {{"gigantic", "gigantic"}, {"albino", "albino"}, {"melanistic", "melanistic"}, {"trophy", "trophy"},
            {"fabled", "fabled"}, {"candycane", "candycane"}, {"candy cane", "candycane"}};

    /// "Gigantic Candycane Bluegill" → gigantic, candycane and "Bluegill".
    public static FishName fishName(String name) {
        List<String> kinds = new ArrayList<>();
        String left = name == null ? "" : name.trim();
        for (boolean again = true; again; ) {
            again = false;
            String lower = left.toLowerCase(java.util.Locale.ROOT);
            for (String[] k : KINDS) {
                if (!lower.startsWith(k[0] + " ")) continue;
                if (!kinds.contains(k[1])) kinds.add(k[1]);
                left = left.substring(k[0].length() + 1).trim();
                again = true;
                break;
            }
        }
        return new FishName(kinds, left);
    }

    /// A size's or variant's badge for a chat line: copied, it reads as its word.
    public static Component kindBadge(String kind) {
        if ("gigantic".equals(kind)) return FoeChat.GIGANTIC_WORD;
        Component word = FoeChat.variantWord(kind);
        return word != null ? word : EventStats.variantBadge(kind);
    }

    /// A catch for a chat line: its size's and variants' badges, then the fish in `colour`.
    private static Component badged(String name, int colour) {
        FishName n = fishName(name);
        MutableComponent out = Component.empty();
        for (String k : n.kinds()) out.append(kindBadge(k)).append(Component.literal(" "));
        return out.append(Component.literal(n.fish()).withColor(colour));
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
        out.append("(FOE+ Session Summary)");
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
