package dannypx.foe.handler.logic;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import dannypx.foe.config.Configs;
import dannypx.foe.helper.FoeChat;
import dannypx.foe.helper.FoeLocations;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Your stats for each event, as it ends: a Fish Frenzy and a mini event count what you caught at their place while
 * they were on; a Gold Rush (it's everywhere) counts what you caught anywhere, with your shards and your best Gold Rush
 * yet. A line in chat for each event you fished in, none for one you didn't (each can be turned off).
 */
public final class EventStats {
    private EventStats() {}

    public enum Kind { FRENZY, MINI, GOLD_RUSH }

    /// One event's counts.
    static final class Bucket {
        final Kind kind;
        final String label;
        final FoeLocations.Location place;   // null: anywhere (Gold Rush)
        final long startedAt;
        long firstAt, lastAt, offSince;
        int fish, variants, pets, shards, cryptids, gigantic;
        final int[] rarities = new int[5];
        /// What the fish you caught in it were worth, your best one, and your best pet.
        double value;
        String bestFish, bestFishRarity;
        double bestFishValue = -1;
        SessionStatsHandler.PetPull bestPet;
        final Map<String, Integer> variantNames = new LinkedHashMap<>();
        final Map<String, Integer> petQualities = new LinkedHashMap<>();

        SessionSummary.EventDetail detail() {
            return new SessionSummary.EventDetail(value, bestFish, bestFishRarity, Math.max(0, bestFishValue),
                    bestPet == null ? null : bestPet.name(), bestPet == null ? null : bestPet.rarity(),
                    bestPet == null ? null : bestPet.rating(), bestPet == null ? 0 : bestPet.ratingColor(),
                    bestPet == null ? 0f : bestPet.percent(), rarities.clone(), new LinkedHashMap<>(variantNames), gigantic, cryptids,
                    new LinkedHashMap<>(petQualities));
        }

        Bucket(Kind kind, String label, FoeLocations.Location place, long now) {
            this.kind = kind;
            this.label = label;
            this.place = place;
            this.startedAt = now;
        }

        boolean here() {
            return place == null || place == PetLocationHandler.currentLocation();
        }
    }

    private static final Map<Kind, Bucket> open = new LinkedHashMap<>();

    /// Events that ended, that you fished in (newest last), for the Session Summary.
    private static final List<SessionSummary.EventLine> done = new ArrayList<>();

    static String title(Kind k) {
        return switch (k) {
            case FRENZY -> "Fish Frenzy";
            case MINI -> "Mini Event";
            case GOLD_RUSH -> "Gold Rush";
        };
    }

    static SessionSummary.EventLine line(Bucket b, boolean on, boolean best) {
        return new SessionSummary.EventLine(title(b.kind), b.label, b.fish, b.shards, b.pets, b.variants,
                Math.max(0L, b.lastAt - b.firstAt), b.lastAt, on, best, b.detail());
    }

    /// The events you fished in since `since` (ended ones, then any going on now), for the Session Summary.
    public static List<SessionSummary.EventLine> since(long since) {
        List<SessionSummary.EventLine> out = new ArrayList<>();
        for (var e : done) if (e.at() >= since) out.add(e);
        for (Bucket b : open.values()) if (b.fish > 0 && b.lastAt >= since) out.add(line(b, true, false));
        return out;
    }
    /// An event's "on" can blink off for a moment (a teleport, an instance change): it has to stay off this long.
    static final long END_AFTER_MS = 30_000L;

    public static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        long now = System.currentTimeMillis();
        EventTimesHandler ev = EventTimesHandler.instance();
        MiniEventHandler mini = MiniEventHandler.instance();
        // a new frenzy somewhere else while the last was still counted as on: the last one's over
        Bucket f = open.get(Kind.FRENZY);
        if (f != null && ev.frenzyActive() && ev.frenzyLocation() != null && !ev.frenzyLocation().isBlank()
                && !f.label.isEmpty() && !ev.frenzyLocation().equalsIgnoreCase(f.label)) {
            open.remove(Kind.FRENZY);
            finish(f);
        }
        check(Kind.FRENZY, ev.frenzyActive(), () -> {
            String where = ev.frenzyLocation();
            return new Bucket(Kind.FRENZY, where == null || where.isBlank() ? "" : where, FoeLocations.fromName(where), now);
        }, now);
        check(Kind.MINI, mini.active() && mini.location() != null, () -> {
            FoeLocations.Location l = mini.location();
            return new Bucket(Kind.MINI, FoeLocations.displayName(l), l, now);
        }, now);
        check(Kind.GOLD_RUSH, ev.goldRushActive(), () -> new Bucket(Kind.GOLD_RUSH, "", null, now), now);
    }

    private static void check(Kind kind, boolean on, java.util.function.Supplier<Bucket> start, long now) {
        Bucket b = open.get(kind);
        if (on) {
            if (b == null) open.put(kind, start.get());
            else b.offSince = 0L;
            return;
        }
        if (b == null) return;
        if (b.offSince == 0L) { b.offSince = now; return; }
        if (now - b.offSince < END_AFTER_MS) return;
        open.remove(kind);
        finish(b);
    }

    /// The server said this event is over ("The Fish Frenzy has ended at Key West"): finished straight away.
    public static void endedNow(Kind kind) {
        Bucket b = open.remove(kind);
        if (b != null) finish(b);
    }

    //region Counting
    public static void onFish(String rarity, String variant, String size) {
        if (open.isEmpty()) return;
        long now = System.currentTimeMillis();
        String r = rarity == null ? "" : rarity.toLowerCase(java.util.Locale.ROOT).trim();
        String v = variant == null ? "" : variant.toLowerCase(java.util.Locale.ROOT).trim();
        for (Bucket b : open.values()) {
            if (!b.here()) continue;
            b.fish++;
            if (b.firstAt == 0L) b.firstAt = now;
            b.lastAt = now;
            for (int i = 0; i < SessionSummary.RARITIES.length; i++) if (SessionSummary.RARITIES[i].equals(r)) b.rarities[i]++;
            if (!v.isEmpty() && !v.equals("normal") && !v.equals("none")) {
                b.variants++;
                b.variantNames.merge(SessionSummary.rarityName(v), 1, Integer::sum);
            }
            if (size != null && size.equalsIgnoreCase("gigantic")) b.gigantic++;
        }
    }

    /// A fish caught (its worth and name): what your fish were worth, and your best one, in each event you're in.
    public static void onCatch(dannypx.foe.item.FishTagObject fish) {
        if (open.isEmpty() || fish == null) return;
        double v = fish.getSellValue();
        String name = SessionStatsHandler.catchName(fish), rarity = fish.getRarity() == null ? "" : fish.getRarity().toLowerCase(java.util.Locale.ROOT);
        for (Bucket b : open.values()) {
            if (!b.here()) continue;
            if (v > 0) b.value += v;
            if (v > b.bestFishValue) { b.bestFishValue = v; b.bestFish = name; b.bestFishRarity = rarity; }
        }
    }

    /// A pet pulled: each event's best pet (the highest %) and how many of each quality.
    public static void onPetPulled(SessionStatsHandler.PetPull p) {
        for (Bucket b : open.values()) {
            if (!b.here()) continue;
            if (b.bestPet == null || p.percent() > b.bestPet.percent()) b.bestPet = p;
            if (!p.rating().isEmpty()) b.petQualities.merge(p.rating(), 1, Integer::sum);
        }
    }

    public static void onPet() {
        for (Bucket b : open.values()) if (b.here()) b.pets++;
    }

    public static void onShards(int count) {
        for (Bucket b : open.values()) if (b.here()) b.shards += Math.max(1, count);
    }

    public static void onCryptid(int count) {
        for (Bucket b : open.values()) if (b.here()) b.cryptids += Math.max(1, count);
    }
    //endregion

    //region The chat lines
    static boolean chatOn(Kind kind) {
        var c = Configs.hudConfig;
        return switch (kind) {
            case FRENZY -> c.eventStatsFrenzyChat.get();
            case MINI -> c.eventStatsMiniChat.get();
            case GOLD_RUSH -> c.eventStatsGoldRushChat.get();
        };
    }

    private static void finish(Bucket b) {
        if (b.fish <= 0) return;                       // you didn't fish in it: no line
        boolean best = false;
        int before = 0;
        if (b.kind == Kind.GOLD_RUSH) {
            before = bestGoldRush();
            if (b.shards > before) { best = before > 0 || b.shards > 0; saveBestGoldRush(b.shards); }
        }
        SessionSummary.EventLine finished = line(b, false, best);
        done.add(finished);
        dannypx.foe.helper.Safe.run("history event", () -> dannypx.foe.handler.store.History.addEvent(finished));
        if (done.size() > 40) done.removeFirst();
        LoggerHandler.info("Event stats: " + b.kind + " " + b.label + ": " + b.fish + " fish, " + b.shards + " shards");
        if (!Configs.mainConfig.enableMod.get() || !chatOn(b.kind)) return;
        for (Component line : lines(b, best, before)) FoeChat.send(line);
    }

    static List<Component> lines(Bucket b, boolean best, int before) {
        List<Component> out = new ArrayList<>();
        String tag = switch (b.kind) {
            case FRENZY -> "FISH FRENZY";
            case MINI -> "MINI EVENT";
            case GOLD_RUSH -> "GOLD RUSH";
        };
        int color = switch (b.kind) {
            case FRENZY -> FoeChat.AQUA;
            case MINI -> FoeChat.PURPLE;
            case GOLD_RUSH -> FoeChat.GOLD;
        };
        MutableComponent head = FoeChat.line(tag, color);
        if (!b.label.isEmpty()) head.append(FoeChat.place(b.label)).append(FoeChat.sep());
        long fished = Math.max(0L, b.lastAt - b.firstAt);
        head.append(FoeChat.white(SessionSummary.duration(fished))).append(FoeChat.text(" fishing it"));
        out.add(head);
        MutableComponent counts = Component.literal("  ")
                .append(FoeChat.text("Fish ")).append(FoeChat.number(b.fish));
        if (fished > 60_000L) counts.append(Component.literal(" (" + Math.round(b.fish * 3_600_000.0 / fished) + "/h)").withStyle(ChatFormatting.DARK_GRAY));
        counts.append(FoeChat.sep()).append(FoeChat.text("Variants ")).append(FoeChat.number(b.variants))
                .append(FoeChat.sep()).append(FoeChat.text("Pets ")).append(FoeChat.number(b.pets));
        if (b.kind != Kind.GOLD_RUSH) counts.append(FoeChat.sep()).append(FoeChat.text("Shards ")).append(FoeChat.number(b.shards));
        out.add(counts);
        // what it was worth, and your best pet in it
        if (b.value > 0 || b.bestPet != null) {
            MutableComponent worth = Component.literal("  ");
            if (b.value > 0) worth.append(FoeChat.text("Money ")).append(Component.literal(SessionSummary.money(b.value)).withStyle(ChatFormatting.GOLD));
            if (b.bestPet != null) {
                if (b.value > 0) worth.append(FoeChat.sep());
                worth.append(FoeChat.text("Best pet ")).append(Component.literal(b.bestPet.name()).withColor(SessionSummary.rarityColor(b.bestPet.rarity())));
                if (!b.bestPet.rating().isEmpty()) worth.append(Component.literal(" " + b.bestPet.rating()).withColor(b.bestPet.ratingColor()));
                worth.append(Component.literal(String.format(java.util.Locale.ROOT, " %.0f%%", b.bestPet.percent())).withStyle(ChatFormatting.GRAY));
            }
            out.add(worth);
        }
        // the rarer fish, only those you got
        MutableComponent rare = Component.literal("  ");
        boolean any = false;
        String[] names = {"Legendary", "Mythical"};
        int[] counts2 = {b.rarities[3], b.rarities[4]};
        for (int i = 0; i < names.length; i++) {
            if (counts2[i] <= 0) continue;
            if (any) rare.append(FoeChat.sep());
            rare.append(Component.literal(names[i] + " ").withColor(SessionSummary.rarityColor(names[i].toLowerCase(java.util.Locale.ROOT)))).append(FoeChat.number(counts2[i]));
            any = true;
        }
        if (b.gigantic > 0) { if (any) rare.append(FoeChat.sep()); rare.append(FoeChat.text("Gigantic ")).append(FoeChat.number(b.gigantic)); any = true; }
        if (b.cryptids > 0) { if (any) rare.append(FoeChat.sep()); rare.append(FoeChat.text("Cryptid items ")).append(FoeChat.number(b.cryptids)); any = true; }
        if (any) out.add(rare);
        if (b.kind == Kind.GOLD_RUSH) {
            MutableComponent shards = Component.literal("  ").append(FoeChat.text("Shards ")).append(Component.literal(String.valueOf(b.shards)).withStyle(ChatFormatting.GOLD));
            if (best) shards.append(Component.literal("  NEW BEST!").withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD))
                    .append(Component.literal(before > 0 ? " (was " + before + ")" : "").withStyle(ChatFormatting.DARK_GRAY));
            else shards.append(Component.literal("  (best " + Math.max(before, b.shards) + ")").withStyle(ChatFormatting.DARK_GRAY));
            out.add(shards);
        }
        return out;
    }
    //endregion

    //region Your best Gold Rush
    private static final Gson GSON = new Gson();

    private static Path file() {
        return net.fabricmc.loader.api.FabricLoader.getInstance().getConfigDir()
                .resolve(dannypx.foe.FishOnMCExtras.MOD_ID).resolve("event_stats.json");
    }

    private static int bestGoldRush() {
        try {
            if (!Files.exists(file())) return 0;
            JsonObject o = GSON.fromJson(Files.readString(file()), JsonObject.class);
            return o != null && o.has("goldRushBestShards") ? o.get("goldRushBestShards").getAsInt() : 0;
        } catch (Exception e) {
            return 0;
        }
    }

    private static void saveBestGoldRush(int shards) {
        try {
            JsonObject o = new JsonObject();
            o.addProperty("goldRushBestShards", shards);
            o.addProperty("goldRushBestAt", System.currentTimeMillis());
            Files.createDirectories(file().getParent());
            Files.writeString(file(), GSON.toJson(o));
        } catch (Exception e) {
            LoggerHandler.error(e);
        }
    }
    //endregion
}
