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
        /// The best fish's picture and its name's colour (as the server shows it).
        com.google.gson.JsonElement bestFishIcon;
        int bestFishColor;
        double bestFishValue = -1;
        SessionStatsHandler.PetPull bestPet;
        SessionSummary.LastVariant lastVariant;
        final Map<String, Integer> variantNames = new LinkedHashMap<>();
        final Map<String, Integer> petQualities = new LinkedHashMap<>();

        SessionSummary.EventDetail detail() {
            return new SessionSummary.EventDetail(value, bestFish, bestFishRarity, Math.max(0, bestFishValue),
                    bestPet == null ? null : bestPet.name(), bestPet == null ? null : bestPet.rarity(),
                    bestPet == null ? null : bestPet.rating(), bestPet == null ? 0 : bestPet.ratingColor(),
                    bestPet == null ? 0f : bestPet.percent(), rarities.clone(), new LinkedHashMap<>(variantNames), gigantic, cryptids,
                    new LinkedHashMap<>(petQualities), bestPet == null ? null : bestPet.source(), bestFishIcon, bestFishColor,
                    null, null, null, 0, 0, lastVariant, 0L, 0, 0, null);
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
    static final long SERVER_ENDS_MS = 5L * 60_000L;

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
        // (the mini event runs all weekend: MiniWeekend counts it, across sessions, and sums it up when it's over)
        check(Kind.GOLD_RUSH, ev.goldRushActive(), () -> new Bucket(Kind.GOLD_RUSH, "", null, now), now);
    }

    /// When the server said each kind ended: it isn't counted again until it has gone off (the boss bar can keep
    /// its sign up after "The event has ended"), a new one starts, or ten minutes have passed.
    private static final java.util.EnumMap<Kind, Long> endedAt = new java.util.EnumMap<>(Kind.class);
    static final long ENDED_HOLD_MS = 10L * 60_000L;

    /// A new one of this kind was announced: it can be counted straight away, even if the last one's sign never went.
    public static void startedNow(Kind kind) {
        endedAt.remove(kind);
    }

    private static void check(Kind kind, boolean on, java.util.function.Supplier<Bucket> start, long now) {
        Bucket b = open.get(kind);
        Long ended = endedAt.get(kind);
        if (ended != null) {
            if (!on || now - ended > ENDED_HOLD_MS) endedAt.remove(kind);
            else if (b == null) return;   // still showing after the server said it ended: not a new one
        }
        if (on) {
            if (b == null) open.put(kind, start.get());
            else b.offSince = 0L;
            return;
        }
        if (b == null) return;
        if (b.offSince == 0L) { b.offSince = now; return; }
        // a Gold Rush or Fish Frenzy ends when the server says so ("The event has ended", finished at once): one only
        // seeming to stop (its guessed time ran out, the boss bar's sign went on a teleport) waits five minutes, so
        // it isn't summed up early and then counted again as a new one when /events says it's still on
        long wait = kind == Kind.GOLD_RUSH || kind == Kind.FRENZY ? SERVER_ENDS_MS : END_AFTER_MS;
        if (now - b.offSince < wait) return;
        open.remove(kind);
        finish(b);
    }

    /// The server said this event is over ("The Fish Frenzy has ended at Key West"): finished straight away.
    public static void endedNow(Kind kind) {
        endedAt.put(kind, System.currentTimeMillis());
        Bucket b = open.remove(kind);
        if (b != null) finish(b);
    }

    //region Counting
    public static void onFish(String rarity, String variant, String size) {
        dannypx.foe.helper.Safe.run("mini weekend fish", () -> MiniWeekend.onFish(rarity, variant, size));
        dannypx.foe.helper.Safe.run("christmas event fish", () -> ChristmasEvent.onFish(rarity, variant, size));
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
        dannypx.foe.helper.Safe.run("mini weekend catch", () -> MiniWeekend.onCatch(fish));
        dannypx.foe.helper.Safe.run("christmas event catch", () -> ChristmasEvent.onCatch(fish));
        if (fish == null) return;
        SessionSummary.LastVariant lv = dannypx.foe.helper.Safe.get("last variant", () -> SessionSummary.LastVariant.of(fish), null);
        SessionSummary.noteVariant(lv);
        if (open.isEmpty()) return;
        double v = fish.getSellValue();
        String name = SessionStatsHandler.catchName(fish), rarity = fish.getRarity() == null ? "" : fish.getRarity().toLowerCase(java.util.Locale.ROOT);
        for (Bucket b : open.values()) {
            if (!b.here()) continue;
            if (lv != null) b.lastVariant = lv;
            if (v > 0) b.value += v;
            if (v > b.bestFishValue) {
                b.bestFishValue = v; b.bestFish = name; b.bestFishRarity = rarity;
                b.bestFishIcon = dannypx.foe.helper.Safe.get("event fish icon", () -> dannypx.foe.helper.ItemIcons.encode(dannypx.foe.helper.ItemIcons.pictureOf(fish.getItemStack())), null);
                b.bestFishColor = dannypx.foe.helper.Safe.get("event fish color", () -> dannypx.foe.handler.store.PetNameColours.colourOf(fish.getItemStack().getHoverName()), 0);
            }
        }
    }

    /// A pet from a quest, an event, a contest or your dailies while an event is on here: it can be the event's
    /// best pet (shown with how you got it), though only pulled pets count in its numbers.
    public static void onRewardPet(SessionStatsHandler.PetPull p) {
        dannypx.foe.helper.Safe.run("mini weekend reward pet", () -> MiniWeekend.onRewardPet(p));
        dannypx.foe.helper.Safe.run("christmas event reward pet", () -> ChristmasEvent.onRewardPet(p));
        for (Bucket b : open.values()) {
            if (!b.here()) continue;
            if (b.bestPet == null || p.percent() > b.bestPet.percent()) b.bestPet = p;
        }
    }

    /// A pet pulled: each event's best pet (the highest %) and how many of each quality.
    public static void onPetPulled(SessionStatsHandler.PetPull p) {
        dannypx.foe.helper.Safe.run("mini weekend pet", () -> MiniWeekend.onPetPulled(p));
        dannypx.foe.helper.Safe.run("christmas event pet", () -> ChristmasEvent.onPetPulled(p));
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
        dannypx.foe.helper.Safe.run("mini weekend shards", () -> MiniWeekend.onShards(count));
        dannypx.foe.helper.Safe.run("christmas event shards", () -> ChristmasEvent.onShards(count));
        for (Bucket b : open.values()) if (b.here()) b.shards += Math.max(1, count);
    }

    public static void onCryptid(int count) {
        dannypx.foe.helper.Safe.run("mini weekend cryptid", () -> MiniWeekend.onCryptid(count));
        dannypx.foe.helper.Safe.run("christmas event cryptid", () -> ChristmasEvent.onCryptid(count));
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
        // the mini event runs all weekend with no real end, so it gets no summary in chat (it's still kept, on the
        // card's Events tab)
        if (b.kind == Kind.MINI) return;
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
                if (b.bestPet.source() != null && !b.bestPet.source().equals("Pulled"))
                    worth.append(Component.literal(" (" + b.bestPet.source() + ")").withStyle(ChatFormatting.GRAY));
                if (!b.bestPet.rating().isEmpty()) worth.append(Component.literal(" " + b.bestPet.rating()).withColor(b.bestPet.ratingColor()));
                worth.append(Component.literal(String.format(java.util.Locale.ROOT, " %.0f%%", b.bestPet.percent())).withStyle(ChatFormatting.GRAY));
            }
            out.add(worth);
        }
        // the variants you got, each with the server's own badge (Gigantic, Albino, Melanistic, Trophy, Fabled), in
        // every event (a Fish Frenzy also its cryptid items)
        {
            MutableComponent vs = Component.literal("  ");
            boolean got = false;
            if (b.gigantic > 0) { vs.append(sizeBadge("gigantic")).append(Component.literal(" ")).append(FoeChat.number(b.gigantic)); got = true; }
            for (String v : new String[]{"albino", "melanistic", "trophy", "fabled", "candycane"}) {
                int n = b.variantNames.getOrDefault(SessionSummary.rarityName(v), 0);
                if (n <= 0) continue;
                if (got) vs.append(FoeChat.sep());
                vs.append(SessionSummary.kindBadge(v)).append(Component.literal(" ")).append(FoeChat.number(n));
                got = true;
            }
            if (b.kind == Kind.FRENZY && b.cryptids > 0) {
                if (got) vs.append(FoeChat.sep());
                vs.append(FoeChat.text("Cryptid items ")).append(FoeChat.number(b.cryptids));
                got = true;
            }
            if (got) out.add(vs);
        }
        // the rarer fish, only those you got
        MutableComponent rare = Component.literal("  ");
        boolean any = false;
        if (false) {   // (the rarer rarities: no longer shown, the variants above instead)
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
        }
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

    /// The server's badge for a rarity (COMMON ... MYTHICAL), as on fish.
    public static Component rarityBadge(String rarity) {
        if (rarity == null || rarity.isEmpty()) return Component.empty();
        try {
            Component c = dannypx.foe.handler.store.ConstantDataHandler.instance().getConstantFishComponent(rarity.toLowerCase(java.util.Locale.ROOT));
            return c == null ? Component.literal(SessionSummary.rarityName(rarity)) : c;
        } catch (RuntimeException e) {
            return Component.literal(SessionSummary.rarityName(rarity));
        }
    }

    /// The server's badge for a variant (ALBINO, MELANISTIC, TROPHY, FABLED: its own glyphs, as on fish and in chat).
    public static Component variantBadge(String variant) {
        String glyph = switch (variant) {
            case "albino" -> "\uF041";
            case "melanistic" -> "\uF042";
            case "trophy" -> "\uF043";
            case "fabled" -> "\uF044";
            case "candycane", "candy cane" -> "\uF225";
            default -> null;
        };
        return glyph != null ? Component.literal(glyph).withStyle(ChatFormatting.WHITE) : Component.literal(SessionSummary.rarityName(variant));
    }

    /// The server's look for a size (GIGANTIC: as it last showed it on a fish), else its name in its colour.
    public static Component sizeBadge(String size) {
        // Gigantic: FOE+'s own badge (as on the stats HUDs and catch lines); it reads "GIGANTIC" when copied
        if ("gigantic".equalsIgnoreCase(size)) return dannypx.foe.helper.FoeChat.GIGANTIC_WORD;
        try {
            var data = dannypx.foe.handler.store.ConstantDataHandler.instance().getConstantData();
            var sizes = data == null || data.fishData == null ? null : data.fishData.get("size");
            Component c = sizes == null ? null : sizes.get(size);
            if (c != null) return c;
        } catch (RuntimeException ignored) {
        }
        return Component.literal("ɢɪɢᴀɴᴛɪᴄ").withColor(0xAF3333);
    }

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
            dannypx.foe.helper.WholeFile.write(file(), GSON.toJson(o));
        } catch (Exception e) {
            LoggerHandler.error(e);
        }
    }
    //endregion
}
