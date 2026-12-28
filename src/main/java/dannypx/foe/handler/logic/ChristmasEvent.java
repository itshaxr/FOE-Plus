package dannypx.foe.handler.logic;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import dannypx.foe.FishOnMCExtras;
import dannypx.foe.config.Configs;
import dannypx.foe.helper.FoeChat;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * The Christmas event, as one thing from when FOE+ first sees it (/event read) until it ends (2026: January 2 at 1 PM, Eastern),
 * across every time you play (kept in config/fishonmcextras/christmas_event.json). Like the mini event weekend, but
 * everywhere: your fish (by rarity, variants, Gigantic), what they were worth, your best catch, shards, pets pulled
 * with your best pulled and best quest pet, and your Candy Canes: how many in all, the different ones, and the last
 * one you caught. At the top of All time's Events while it's on; summed up in chat once it's over.
 */
public final class ChristmasEvent {
    private ChristmasEvent() {}

    public static final String WHAT = "Christmas Event";

    static final class Data {
        int year;
        long startedAt, endsAt, firstAt, lastAt;
        int fish, variants, gigantic, cryptids, pets, shards, candyCaught;
        int[] rarities = new int[5];
        double value;
        String bestFish, bestFishRarity;
        JsonElement bestFishIcon;
        int bestFishColor;
        double bestFishValue = -1;
        SessionStatsHandler.PetPull bestPulled, bestQuest;
        SessionSummary.LastVariant lastVariant, lastCandy;
        /// Your Candy Canes as the server last said (/event), -1 before; and the different ones at the end.
        long candyTotal = -1;
        int uniqueEnd, uniqueOfEnd;
        Map<String, Integer> variantNames = new LinkedHashMap<>();
        Map<String, Integer> petQualities = new LinkedHashMap<>();
        boolean done;
        /// What FOE+ already had from before it started counting this event (the last 24 hours' record, your pets)
        /// has been put in.
        boolean backfilled;
    }

    /// When each year's Christmas event began (the server's "CHRISTMAS 2026 EVENT ACTIVE!"), Eastern; a year not
    /// listed starts when FOE+ first sees it.
    static long knownStart(int year) {
        if (year == 2026) return java.time.ZonedDateTime.of(2026, 12, 19, 13, 0, 0, 0, java.time.ZoneId.of("America/New_York")).toInstant().toEpochMilli();
        return 0L;
    }

    /// When each year's Christmas event ends (as the server gave it), Eastern; 0 for a year not listed.
    static long knownEnd(int year) {
        if (year == 2026) return java.time.ZonedDateTime.of(2027, 1, 2, 13, 0, 0, 0, java.time.ZoneId.of("America/New_York")).toInstant().toEpochMilli();
        return 0L;
    }

    /// The event began before FOE+ was counting it: what it already has from then (the last 24 hours' 10-minute
    /// record of your fish, shards, rarities and variants, and your pets with when you got them) is put in, once.
    static void backfill(Data d) {
        d.backfilled = true;
        long start = knownStart(d.year);
        long until = d.startedAt;
        if (start <= 0L || start >= until) return;
        Last24h.Totals t = Last24h.between(start, until);
        d.fish += t.fish();
        d.shards += t.shards();
        d.cryptids += t.cryptids();
        d.variants += t.variants();
        for (int i = 0; i < 5; i++) d.rarities[i] += t.rarities()[i];
        String[] names = {"Albino", "Melanistic", "Trophy", "Fabled"};
        int known = 0;
        for (int i = 0; i < 4; i++) {
            if (t.variantCounts()[i] > 0) d.variantNames.merge(names[i], t.variantCounts()[i], Integer::sum);
            known += t.variantCounts()[i];
        }
        // the record keeps the four variants on their own; the rest of its variants were Candy Canes
        int candy = Math.max(0, t.variants() - known);
        if (candy > 0) { d.variantNames.merge("Candycane", candy, Integer::sum); d.candyCaught += candy; }
        if (t.firstAt() > 0L && (d.firstAt == 0L || t.firstAt() < d.firstAt)) d.firstAt = t.firstAt();
        if (d.lastAt == 0L) d.lastAt = t.lastAt();
        if (t.bestName() != null && t.bestValue() > d.bestFishValue) {
            d.bestFishValue = t.bestValue();
            d.bestFish = t.bestName();
            d.bestFishRarity = t.bestRarity();
            d.bestFishIcon = t.bestIcon();
        }
        var lv = t.lastVariant();
        if (lv != null && d.lastVariant == null) d.lastVariant = lv;
        if (lv != null && d.lastCandy == null && lv.kind() != null && lv.kind().replaceAll("[^a-z]", "").equals("candycane")) d.lastCandy = lv;
        for (var p : dannypx.foe.handler.store.History.pets()) {
            if (p == null || p.at() < start || p.at() >= until) continue;
            String src = p.source() == null ? "Pulled" : p.source();
            if (src.equals("Pulled")) {
                d.pets++;
                if (d.bestPulled == null || p.percent() > d.bestPulled.percent()) d.bestPulled = p;
                if (!p.rating().isEmpty()) d.petQualities.merge(p.rating(), 1, Integer::sum);
            } else if (src.equals("Quest") && (d.bestQuest == null || p.percent() > d.bestQuest.percent())) d.bestQuest = p;
        }
        d.startedAt = start;
        LoggerHandler.info("Christmas event: put in " + t.fish() + " fish from before FOE+ was counting it (since "
                + new java.text.SimpleDateFormat("MMM d h:mm a", Locale.ENGLISH).format(new java.util.Date(start)) + ")");
    }

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static Data data;
    private static boolean loaded, dirty;
    private static long lastSave;

    private static Path file() {
        return FabricLoader.getInstance().getConfigDir().resolve(FishOnMCExtras.MOD_ID).resolve("christmas_event.json");
    }

    private static Data data() {
        if (!loaded) {
            loaded = true;
            try {
                if (Files.exists(file())) data = GSON.fromJson(Files.readString(file()), Data.class);
            } catch (Exception e) {
                LoggerHandler.info("Christmas event: couldn't read christmas_event.json (" + e.getMessage() + ")");
                data = null;
            }
            if (data != null) {
                if (data.rarities == null || data.rarities.length != 5) data.rarities = new int[5];
                if (data.variantNames == null) data.variantNames = new LinkedHashMap<>();
                if (data.petQualities == null) data.petQualities = new LinkedHashMap<>();
                // (older versions saved January 7, before the server gave its end)
                long end = knownEnd(data.year);
                if (!data.done && end > 0L && data.endsAt != end) {
                    data.endsAt = end;
                    dirty = true;
                }
            }
        }
        return data;
    }

    private static void save() {
        Data d = data();
        if (d == null) return;
        try {
            Files.createDirectories(file().getParent());
            dannypx.foe.helper.WholeFile.write(file(), GSON.toJson(d));
            dirty = false;
            lastSave = System.currentTimeMillis();
        } catch (Exception e) {
            LoggerHandler.error(e);
        }
    }

    /// The event's end: as the server gave it, else January 7, midnight Eastern, after `now`.
    static long endAfter(long now) {
        long known = knownEnd(seasonYear(now));
        if (known > 0L) return known;
        java.time.ZoneId et = java.time.ZoneId.of("America/New_York");
        java.time.ZonedDateTime t = java.time.Instant.ofEpochMilli(now).atZone(et);
        int year = t.getMonthValue() == 1 ? t.getYear() : t.getYear() + 1;
        return java.time.ZonedDateTime.of(year, 1, 7, 0, 0, 0, 0, et).toInstant().toEpochMilli();
    }

    /// Whether the event's end has passed since `at`.
    static boolean endedSince(long at) {
        long end = knownEnd(seasonYear(at));
        return end > 0L && at < end && System.currentTimeMillis() >= end;
    }

    /// The season's year (December's), for telling one Christmas event from the next.
    static int seasonYear(long now) {
        java.time.ZonedDateTime t = java.time.Instant.ofEpochMilli(now).atZone(java.time.ZoneId.of("America/New_York"));
        return t.getMonthValue() == 1 ? t.getYear() - 1 : t.getYear();
    }

    /// Whether it's being counted now: on, and not over.
    static boolean on() {
        Data d = data();
        return d != null && !d.done && System.currentTimeMillis() < d.endsAt;
    }

    public static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || !ConnectionHandler.instance().isOnServer()) return;
        long now = System.currentTimeMillis();
        Data d = data();
        SeasonEventHandler season = SeasonEventHandler.instance();
        if (season.active()) {
            boolean same = d != null && !d.done && d.year == seasonYear(now) && now < d.endsAt;
            if (!same && (d == null || d.year != seasonYear(now))) {
                // a new Christmas event (last year's, if never summed up, first)
                if (d != null && !d.done) finish(d);
                d = new Data();
                d.year = seasonYear(now);
                d.startedAt = now;
                d.endsAt = endAfter(now);
                data = d;
                dirty = true;
            }
            if (d != null && !d.done && !d.backfilled) {
                Data fd = d;
                dannypx.foe.helper.Safe.run("christmas event backfill", () -> backfill(fd));
                dirty = true;
            }
            if (d != null && !d.done && season.candyCanes() >= 0 && season.candyCanes() != d.candyTotal) {
                d.candyTotal = season.candyCanes();
                dirty = true;
            }
        }
        if (d != null && !d.done && now >= d.endsAt) finish(d);
        if (dirty && now - lastSave > 30_000L) save();
    }

    public static void flush() {
        if (dirty) save();
    }

    //region Counting (everywhere, while it's on)
    public static void onFish(String rarity, String variant, String size) {
        if (!on()) return;
        Data d = data();
        long now = System.currentTimeMillis();
        d.fish++;
        if (d.firstAt == 0L) d.firstAt = now;
        d.lastAt = now;
        String r = rarity == null ? "" : rarity.toLowerCase(Locale.ROOT).trim();
        String v = variant == null ? "" : variant.toLowerCase(Locale.ROOT).trim();
        for (int i = 0; i < SessionSummary.RARITIES.length; i++) if (SessionSummary.RARITIES[i].equals(r)) d.rarities[i]++;
        if (!v.isEmpty() && !v.equals("normal") && !v.equals("none")) {
            d.variants++;
            d.variantNames.merge(SessionSummary.rarityName(v), 1, Integer::sum);
        }
        if (size != null && size.equalsIgnoreCase("gigantic")) d.gigantic++;
        dirty = true;
    }

    public static void onCatch(dannypx.foe.item.FishTagObject fish) {
        if (!on() || fish == null) return;
        Data d = data();
        double v = fish.getSellValue();
        SessionSummary.LastVariant lv = dannypx.foe.helper.Safe.get("last variant", () -> SessionSummary.LastVariant.of(fish), null);
        if (lv != null) {
            d.lastVariant = lv;
            if (lv.kind() != null && lv.kind().replaceAll("[^a-z]", "").equals("candycane")) {
                d.lastCandy = lv;
                d.candyCaught++;
            }
        }
        if (v > 0) d.value += v;
        if (v > d.bestFishValue) {
            d.bestFishValue = v;
            d.bestFish = SessionStatsHandler.catchName(fish);
            d.bestFishRarity = fish.getRarity() == null ? "" : fish.getRarity().toLowerCase(Locale.ROOT);
            d.bestFishIcon = dannypx.foe.helper.Safe.get("christmas fish icon", () -> dannypx.foe.helper.ItemIcons.encode(dannypx.foe.helper.ItemIcons.pictureOf(fish.getItemStack())), null);
            d.bestFishColor = dannypx.foe.helper.Safe.get("christmas fish color", () -> dannypx.foe.handler.store.PetNameColours.colourOf(fish.getItemStack().getHoverName()), 0);
        }
        dirty = true;
    }

    public static void onPetPulled(SessionStatsHandler.PetPull p) {
        if (!on() || p == null) return;
        Data d = data();
        d.pets++;
        if (d.bestPulled == null || p.percent() > d.bestPulled.percent()) d.bestPulled = p;
        if (!p.rating().isEmpty()) d.petQualities.merge(p.rating(), 1, Integer::sum);
        dirty = true;
    }

    /// A quest's pet (the Christmas event has no event pet).
    public static void onRewardPet(SessionStatsHandler.PetPull p) {
        if (!on() || p == null || !"Quest".equals(p.source())) return;
        Data d = data();
        if (d.bestQuest == null || p.percent() > d.bestQuest.percent()) { d.bestQuest = p; dirty = true; }
    }

    public static void onShards(int count) {
        if (!on()) return;
        data().shards += Math.max(1, count);
        dirty = true;
    }

    public static void onRewardShards(int kind, String shard, int count) {
        if (!on() || count <= 0) return;
        data().shards += count;
        dirty = true;
    }

    public static void onCryptid(int count) {
        if (!on()) return;
        data().cryptids += Math.max(1, count);
        dirty = true;
    }
    //endregion

    //region Shown
    /// The Christmas event going on now (at the top of All time's Events while it's on), or null.
    public static SessionSummary.EventLine current() {
        if (!on()) return null;
        return line(data(), true);
    }

    /// Your Candy Canes in all: the server's count once /event has been read, else the ones FOE+ saw.
    private static long candyTotal(Data d) {
        return d.candyTotal >= 0 ? d.candyTotal : d.candyCaught;
    }

    private static SessionSummary.EventLine line(Data d, boolean on) {
        int[] unique = on ? dannypx.foe.helper.Safe.get("christmas unique", dannypx.foe.screens.VariantBook::uniqueCandyCanes, new int[]{0, 0})
                : new int[]{d.uniqueEnd, d.uniqueOfEnd};
        SessionStatsHandler.PetPull best = d.bestPulled;
        if (d.bestQuest != null && (best == null || d.bestQuest.percent() > best.percent())) best = d.bestQuest;
        SessionStatsHandler.PetPull b = best;
        SessionSummary.EventDetail detail = new SessionSummary.EventDetail(d.value, d.bestFish, d.bestFishRarity, Math.max(0, d.bestFishValue),
                b == null ? null : b.name(), b == null ? null : b.rarity(), b == null ? null : b.rating(), b == null ? 0 : b.ratingColor(),
                b == null ? 0f : b.percent(), d.rarities.clone(), new LinkedHashMap<>(d.variantNames), d.gigantic, d.cryptids,
                new LinkedHashMap<>(d.petQualities), b == null ? null : b.source(), d.bestFishIcon, d.bestFishColor,
                d.bestPulled, null, d.bestQuest, 0, 0, d.lastVariant,
                candyTotal(d), unique[0], unique[1], d.lastCandy);
        return new SessionSummary.EventLine(WHAT, "", d.fish, d.shards, d.pets, d.variants,
                Math.max(0L, d.lastAt - d.firstAt), on ? System.currentTimeMillis() : Math.min(d.endsAt, System.currentTimeMillis()), on, false, detail);
    }

    private static void finish(Data d) {
        int[] unique = dannypx.foe.helper.Safe.get("christmas unique", dannypx.foe.screens.VariantBook::uniqueCandyCanes, new int[]{0, 0});
        d.uniqueEnd = unique[0];
        d.uniqueOfEnd = unique[1];
        d.done = true;
        save();
        if (d.fish <= 0) return;                   // you didn't fish in it
        SessionSummary.EventLine ended = line(d, false);
        dannypx.foe.helper.Safe.run("history christmas event", () -> dannypx.foe.handler.store.History.addEvent(ended));
        LoggerHandler.info("Christmas event over: " + d.fish + " fish, " + candyTotal(d) + " Candy Canes");
        if (!Configs.mainConfig.enableMod.get() || !Configs.hudConfig.eventStatsChristmasChat.get()) return;
        int c = 0xFF5555;
        FoeChat.send(Component.literal("━━━━━━━ ").withColor(c)
                .append(Component.literal("✦ CHRISTMAS EVENT ✦").withColor(c).withStyle(ChatFormatting.BOLD))
                .append(Component.literal(" ━━━━━━━").withColor(c)));
        FoeChat.send(Component.literal("  Fish ").withStyle(ChatFormatting.GRAY).append(FoeChat.number(d.fish))
                .append(FoeChat.sep()).append(Component.literal("Worth ").withStyle(ChatFormatting.GRAY))
                .append(Component.literal(SessionSummary.money(d.value)).withStyle(ChatFormatting.GREEN))
                .append(FoeChat.sep()).append(Component.literal("Pets ").withStyle(ChatFormatting.GRAY)).append(FoeChat.number(d.pets))
                .append(FoeChat.sep()).append(Component.literal("Shards ").withStyle(ChatFormatting.GRAY)).append(FoeChat.number(d.shards)));
        MutableComponent candy = Component.literal("  Total ").withStyle(ChatFormatting.GRAY)
                .append(dannypx.foe.screens.element.hud.SeasonEventPanelElement.caneWord("Candy Canes"))
                .append(Component.literal(" " + candyTotal(d)).withStyle(ChatFormatting.RED))
                .append(FoeChat.sep()).append(Component.literal("Unique ").withStyle(ChatFormatting.GRAY))
                .append(Component.literal(String.valueOf(d.uniqueEnd)).withStyle(ChatFormatting.RED))
                .append(Component.literal("/" + d.uniqueOfEnd).withStyle(ChatFormatting.GRAY));
        FoeChat.send(candy);
        if (d.lastCandy != null) FoeChat.send(MiniWeekend.variantLine(d.lastCandy));
        FoeChat.send(MiniWeekend.petLine("Best pet pulled", d.bestPulled));
        FoeChat.send(MiniWeekend.petLine("Best quest pet", d.bestQuest));
        FoeChat.send(Component.literal("━".repeat(38)).withColor(c));
    }
    //endregion
}
