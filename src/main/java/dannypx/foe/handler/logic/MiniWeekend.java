package dannypx.foe.handler.logic;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import dannypx.foe.FishOnMCExtras;
import dannypx.foe.config.Configs;
import dannypx.foe.helper.FoeChat;
import dannypx.foe.helper.FoeLocations;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.item.ItemStack;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * The mini event weekend: it runs from when it starts until Monday 1 PM Eastern, across every time you play, so it's
 * counted as one thing (kept in config/fishonmcextras/mini_event.json between sessions), only while you fish at its
 * place (Cairns, say), and summed up once, in chat, when it has ended (the next time you play, if you weren't on).
 * It's left out of each day's session line; once over it's on the card's Events tab with the rest.
 * <p>
 * It counts your fish (by rarity, variants, Gigantic), what they were worth, your best catch, the shards you fished up
 * and those from quests and mini event missions, the pets you pulled, and your best pulled, event and quest pet.
 */
public final class MiniWeekend {
    private MiniWeekend() {}

    static final class Data {
        String location;
        String eventName;
        int colour = 0xFF55FF;
        long startedAt, endsAt, firstAt, lastAt;
        int fish, variants, gigantic, cryptids, pets, fishShards, questShards, missionShards, otherShards;
        int[] rarities = new int[5];
        double value;
        String bestFish, bestFishRarity;
        JsonElement bestFishIcon;
        int bestFishColor;
        double bestFishValue = -1;
        SessionStatsHandler.PetPull bestPulled, bestEvent, bestQuest;
        SessionSummary.LastVariant lastVariant;
        Map<String, Integer> variantNames = new LinkedHashMap<>();
        Map<String, Integer> petQualities = new LinkedHashMap<>();
        boolean done;

        int shards() { return fishShards + questShards + missionShards + otherShards; }
    }

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static Data data;
    private static boolean loaded;
    private static long lastSave;
    private static boolean dirty;

    private static Path file() {
        return FabricLoader.getInstance().getConfigDir().resolve(FishOnMCExtras.MOD_ID).resolve("mini_event.json");
    }

    private static Data data() {
        if (!loaded) {
            loaded = true;
            try {
                if (Files.exists(file())) data = GSON.fromJson(Files.readString(file()), Data.class);
            } catch (Exception e) {
                LoggerHandler.info("Mini event: couldn't read mini_event.json (" + e.getMessage() + ")");
            }
            if (data != null && data.rarities == null) data.rarities = new int[5];
            if (data != null && data.variantNames == null) data.variantNames = new LinkedHashMap<>();
            if (data != null && data.petQualities == null) data.petQualities = new LinkedHashMap<>();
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

    private static void changed() {
        dirty = true;
    }

    /// The Monday 1 PM Eastern after this moment (when a mini event weekend ends).
    static long mondayOnePm(long after) {
        java.time.ZoneId et = java.time.ZoneId.of("America/New_York");
        java.time.ZonedDateTime t = java.time.Instant.ofEpochMilli(after).atZone(et);
        java.time.ZonedDateTime monday = t.with(java.time.temporal.TemporalAdjusters.nextOrSame(java.time.DayOfWeek.MONDAY))
                .withHour(13).withMinute(0).withSecond(0).withNano(0);
        if (!monday.isAfter(t)) monday = monday.plusWeeks(1);
        return monday.toInstant().toEpochMilli();
    }

    /// Friday 6 AM to Monday 1 PM Eastern.
    static final long WEEKEND_MS = 79L * 3_600_000L;

    /// The pets you got there since it started, before FOE+ was counting it (they're kept with where and when).
    private static void backfillPets(Data d) {
        for (var p : dannypx.foe.handler.store.History.pets()) {
            if (p == null || p.at() < d.startedAt || p.place() == null) continue;
            FoeLocations.Location at = FoeLocations.fromName(p.place());
            if (at == null || !at.name().equals(d.location)) continue;
            String src = p.source() == null ? "Pulled" : p.source();
            switch (src) {
                case "Pulled" -> {
                    d.pets++;
                    if (d.bestPulled == null || p.percent() > d.bestPulled.percent()) d.bestPulled = p;
                    if (!p.rating().isEmpty()) d.petQualities.merge(p.rating(), 1, Integer::sum);
                }
                case "Event" -> { if (d.bestEvent == null || p.percent() > d.bestEvent.percent()) d.bestEvent = p; }
                case "Quest" -> { if (d.bestQuest == null || p.percent() > d.bestQuest.percent()) d.bestQuest = p; }
                default -> { }
            }
        }
    }

    /// Whether you're fishing in it now: it's on, not over, and you're at its place.
    static boolean here() {
        Data d = data();
        if (d == null || d.done || d.location == null) return false;
        if (System.currentTimeMillis() >= d.endsAt) return false;
        FoeLocations.Location at = PetLocationHandler.currentLocation();
        return at != null && at.name().equals(d.location);
    }

    public static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || !ConnectionHandler.instance().isOnServer()) return;
        long now = System.currentTimeMillis();
        Data d = data();
        MiniEventHandler mini = MiniEventHandler.instance();
        FoeLocations.Location loc = mini.active() ? mini.location() : null;
        if (loc != null) {
            boolean same = d != null && !d.done && loc.name().equals(d.location) && now < d.endsAt;
            if (!same) {
                // a new weekend (or a new place): the last one, if it was never summed up, first
                if (d != null && !d.done) finish(d);
                d = new Data();
                d.location = loc.name();
                d.endsAt = mondayOnePm(now);
                // it starts Friday 6 AM Eastern (79 hours before it ends), whenever FOE+ first sees it
                d.startedAt = Math.min(now, d.endsAt - WEEKEND_MS);
                data = d;
                backfillPets(d);
                changed();
            }
            // the server's own time left, when it says (it's the same Monday 1 PM, give or take)
            long left = mini.endsInMs();
            if (left > 60_000L && left < 4L * 86_400_000L) {
                long ends = now + left;
                if (Math.abs(ends - d.endsAt) > 120_000L) { d.endsAt = ends; changed(); }
            }
            if (mini.eventName() != null && !mini.eventName().isBlank() && !mini.eventName().equals(d.eventName)) { d.eventName = mini.eventName(); changed(); }
            if (mini.eventColor() != 0 && mini.eventColor() != d.colour) { d.colour = mini.eventColor(); changed(); }
        }
        // over: summed up, once
        if (d != null && !d.done && now >= d.endsAt) finish(d);
        if (dirty && now - lastSave > 30_000L) save();
    }

    /// The game is closing or you're leaving: what's counted is kept.
    public static void flush() {
        if (dirty) save();
    }

    //region Counting (each only while you're at its place)
    public static void onFish(String rarity, String variant, String size) {
        if (!here()) return;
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
        changed();
    }

    public static void onCatch(dannypx.foe.item.FishTagObject fish) {
        if (!here() || fish == null) return;
        Data d = data();
        double v = fish.getSellValue();
        SessionSummary.LastVariant lv = dannypx.foe.helper.Safe.get("last variant", () -> SessionSummary.LastVariant.of(fish), null);
        if (lv != null) d.lastVariant = lv;
        if (v > 0) d.value += v;
        if (v > d.bestFishValue) {
            d.bestFishValue = v;
            d.bestFish = SessionStatsHandler.catchName(fish);
            d.bestFishRarity = fish.getRarity() == null ? "" : fish.getRarity().toLowerCase(Locale.ROOT);
            d.bestFishIcon = dannypx.foe.helper.Safe.get("mini fish icon", () -> dannypx.foe.helper.ItemIcons.encode(dannypx.foe.helper.ItemIcons.pictureOf(fish.getItemStack())), null);
            d.bestFishColor = dannypx.foe.helper.Safe.get("mini fish color", () -> dannypx.foe.handler.store.PetNameColours.colourOf(fish.getItemStack().getHoverName()), 0);
        }
        changed();
    }

    public static void onPetPulled(SessionStatsHandler.PetPull p) {
        if (!here() || p == null) return;
        Data d = data();
        d.pets++;
        if (d.bestPulled == null || p.percent() > d.bestPulled.percent()) d.bestPulled = p;
        if (!p.rating().isEmpty()) d.petQualities.merge(p.rating(), 1, Integer::sum);
        changed();
    }

    /// A pet from an event (a mini event mission) or a quest.
    public static void onRewardPet(SessionStatsHandler.PetPull p) {
        if (!here() || p == null || p.source() == null) return;
        Data d = data();
        if (p.source().equals("Event") && (d.bestEvent == null || p.percent() > d.bestEvent.percent())) { d.bestEvent = p; changed(); }
        if (p.source().equals("Quest") && (d.bestQuest == null || p.percent() > d.bestQuest.percent())) { d.bestQuest = p; changed(); }
    }

    public static void onShards(int count) {
        if (!here()) return;
        data().fishShards += Math.max(1, count);
        changed();
    }

    /// Shards given as a reward there: `kind` 0 a quest's, 1 a mission's (the mini event's or a daily), 2 a contest's
    /// (a strongbox's never come here).
    public static void onRewardShards(int kind, String shard, int count) {
        if (!here() || count <= 0) return;
        Data d = data();
        // only its place's own shard (Cairns: Monsoon), however you got it
        FoeLocations.Location at = FoeLocations.Location.valueOf(d.location);
        if (shard != null && !shard.isEmpty() && at.climate != null && !shard.toLowerCase(Locale.ROOT).contains(at.climate.id.replace("-", " "))
                && !shard.toLowerCase(Locale.ROOT).contains(at.climate.id)) return;
        if (kind == 0) d.questShards += count;
        else if (kind == 1) d.missionShards += count;
        else d.otherShards += count;
        changed();
    }

    public static void onCryptid(int count) {
        if (!here()) return;
        data().cryptids += Math.max(1, count);
        changed();
    }
    //endregion

    //region The end
    /// The weekend going on now (while it's on: at the top of All time's Events), or null.
    public static SessionSummary.EventLine current() {
        Data d = data();
        if (d == null || d.done || d.location == null || System.currentTimeMillis() >= d.endsAt) return null;
        return line(d, true);
    }

    private static SessionSummary.EventLine line(Data d) {
        return line(d, false);
    }

    private static SessionSummary.EventLine line(Data d, boolean on) {
        String label = d.location == null ? "" : FoeLocations.displayName(FoeLocations.Location.valueOf(d.location));
        SessionStatsHandler.PetPull best = d.bestPulled;
        for (var p : new SessionStatsHandler.PetPull[]{d.bestEvent, d.bestQuest}) if (p != null && (best == null || p.percent() > best.percent())) best = p;
        SessionStatsHandler.PetPull b = best;
        SessionSummary.EventDetail detail = new SessionSummary.EventDetail(d.value, d.bestFish, d.bestFishRarity, Math.max(0, d.bestFishValue),
                b == null ? null : b.name(), b == null ? null : b.rarity(), b == null ? null : b.rating(), b == null ? 0 : b.ratingColor(),
                b == null ? 0f : b.percent(), d.rarities.clone(), new LinkedHashMap<>(d.variantNames), d.gigantic, d.cryptids,
                new LinkedHashMap<>(d.petQualities), b == null ? null : b.source(), d.bestFishIcon, d.bestFishColor,
                d.bestPulled, d.bestEvent, d.bestQuest, d.questShards, d.missionShards, d.lastVariant, 0L, 0, 0, null);
        return new SessionSummary.EventLine("Mini Event", label, d.fish, d.shards(), d.pets, d.variants,
                Math.max(0L, d.lastAt - d.firstAt), on ? System.currentTimeMillis() : Math.min(d.endsAt, System.currentTimeMillis()), on, false, detail);
    }

    private static void finish(Data d) {
        d.done = true;
        save();
        if (d.fish <= 0) return;                   // you didn't fish in it
        SessionSummary.EventLine ended = line(d);
        dannypx.foe.helper.Safe.run("history mini event", () -> dannypx.foe.handler.store.History.addEvent(ended));
        LoggerHandler.info("Mini event weekend over: " + d.location + ": " + d.fish + " fish, " + d.shards() + " shards");
        if (!Configs.mainConfig.enableMod.get() || !Configs.hudConfig.eventStatsMiniChat.get()) return;
        for (Component c : lines(d, ended)) FoeChat.send(c);
    }

    /// The summary: framed in the event's own colour, with each best one's picture (the fish, the pet's head).
    static java.util.List<Component> lines(Data d, SessionSummary.EventLine ended) {
        java.util.List<Component> out = new java.util.ArrayList<>();
        int c = d.colour == 0 ? 0xFF55FF : d.colour & 0xFFFFFF;
        String place = d.location == null ? "" : FoeLocations.displayName(FoeLocations.Location.valueOf(d.location));
        String name = d.eventName != null && !d.eventName.isBlank() ? d.eventName : "Mini Event";
        java.text.SimpleDateFormat day = new java.text.SimpleDateFormat("EEE MMM d", Locale.ENGLISH);
        out.add(Component.literal("━━━━━━━ ").withColor(c)
                .append(Component.literal("✦ " + name.toUpperCase(Locale.ROOT) + " WEEKEND ✦").withColor(c).withStyle(ChatFormatting.BOLD))
                .append(Component.literal(" ━━━━━━━").withColor(c)));
        out.add(Component.literal("  ").append(FoeChat.place(place)).append(FoeChat.sep())
                .append(Component.literal(day.format(new java.util.Date(d.startedAt)) + " – " + day.format(new java.util.Date(d.endsAt))).withStyle(ChatFormatting.GRAY)));
        // the numbers
        MutableComponent nums = Component.literal("  Fish ").withStyle(ChatFormatting.GRAY).append(FoeChat.number(d.fish))
                .append(FoeChat.sep()).append(Component.literal("Worth ").withStyle(ChatFormatting.GRAY))
                .append(Component.literal(SessionSummary.money(d.value)).withStyle(ChatFormatting.GREEN))
                .append(FoeChat.sep()).append(Component.literal("Pets ").withStyle(ChatFormatting.GRAY)).append(FoeChat.number(d.pets));
        out.add(nums);
        MutableComponent shards = Component.literal("  Shards ").withStyle(ChatFormatting.GRAY).append(Component.literal(String.valueOf(d.shards())).withColor(0x55FFFF))
                .append(Component.literal("  (fished " + d.fishShards + " · quests " + d.questShards + " · missions " + d.missionShards
                        + (d.otherShards > 0 ? " · other " + d.otherShards : "") + ")").withStyle(ChatFormatting.DARK_GRAY));
        if (d.cryptids > 0) shards.append(FoeChat.sep()).append(Component.literal("Cryptid items ").withStyle(ChatFormatting.GRAY)).append(FoeChat.number(d.cryptids));
        out.add(shards);
        // by rarity, then variants
        MutableComponent rar = Component.literal("  ");
        for (int i = 0; i < SessionSummary.RARITIES.length; i++) {
            if (d.rarities[i] <= 0) continue;
            rar.append(EventStats.rarityBadge(SessionSummary.RARITIES[i])).append(Component.literal(" " + d.rarities[i] + "  ").withStyle(ChatFormatting.WHITE));
        }
        if (!rar.getSiblings().isEmpty()) out.add(rar);
        // the variants only (Gigantic is a size, not one of them)
        if (!d.variantNames.isEmpty()) {
            MutableComponent v = Component.literal("  ");
            for (var e : d.variantNames.entrySet())
                v.append(EventStats.variantBadge(e.getKey().toLowerCase(Locale.ROOT))).append(Component.literal(" " + e.getValue() + "  ").withStyle(ChatFormatting.WHITE));
            out.add(v);
        }
        // the best catch, with its picture
        if (d.bestFish != null) {
            ItemStack pic = d.bestFishIcon == null ? null : dannypx.foe.helper.Safe.get("mini fish pic", () -> dannypx.foe.helper.ItemIcons.decode(d.bestFishIcon), null);
            int fc = d.bestFishColor != 0 ? d.bestFishColor & 0xFFFFFF : SessionSummary.rarityColor(d.bestFishRarity);
            MutableComponent fish = Component.literal("  Best catch  ").withStyle(ChatFormatting.GRAY);
            if (pic != null) fish.append(FoeChat.itemIcon(pic));
            SessionSummary.FishName bn = SessionSummary.fishName(d.bestFish);
            MutableComponent fname = Component.literal(bn.fish()).withColor(fc);
            if (pic != null) fname.withStyle(s -> s.withHoverEvent(new HoverEvent.ShowItem(net.minecraft.world.item.ItemStackTemplate.fromNonEmptyStack(pic))));
            fish.append(fname).append(Component.literal(" "));
            for (String k : bn.kinds()) fish.append(SessionSummary.kindBadge(k)).append(Component.literal(" "));
            fish.append(EventStats.rarityBadge(d.bestFishRarity))
                    .append(Component.literal("  " + SessionSummary.money(Math.max(0, d.bestFishValue))).withColor(0xFFD34F));
            out.add(fish);
        }
        if (SessionSummary.LastVariant.shown(d.lastVariant) != null) out.add(variantLine(d.lastVariant));
        out.add(petLine("Best pet pulled", d.bestPulled));
        out.add(petLine("Best event pet", d.bestEvent));
        out.add(petLine("Best quest pet", d.bestQuest));
        out.add(Component.literal("  ").append(Component.literal("[Open card]").withStyle(s -> s.withColor(ChatFormatting.GREEN)
                .withClickEvent(new ClickEvent.RunCommand("/foe session last mini"))
                .withHoverEvent(new HoverEvent.ShowText(Component.literal("This weekend on the Session Summary card"))))));
        out.add(Component.literal("━".repeat(38)).withColor(c));
        return out;
    }

    /// "Last variant  [fish] Barramundi  ALBINO  EPIC  · Sun 4:12 PM"
    static Component variantLine(SessionSummary.LastVariant lv) {
        MutableComponent line = Component.literal("  Last variant  ").withStyle(ChatFormatting.GRAY);
        SessionSummary.FishName ln = SessionSummary.fishName(lv.fish());
        ItemStack pic = lv.icon() == null ? null : dannypx.foe.helper.Safe.get("variant pic", () -> dannypx.foe.helper.ItemIcons.decode(lv.icon()), null);
        if (pic != null) line.append(FoeChat.itemIcon(pic));
        MutableComponent name = Component.literal(ln.fish()).withColor(lv.color() != 0 ? lv.color() & 0xFFFFFF : SessionSummary.rarityColor(lv.rarity()));
        if (pic != null) name.withStyle(s -> s.withHoverEvent(new HoverEvent.ShowItem(net.minecraft.world.item.ItemStackTemplate.fromNonEmptyStack(pic))));
        line.append(name).append(Component.literal(" "));
        for (String k : ln.kinds()) line.append(SessionSummary.kindBadge(k)).append(Component.literal(" "));
        if (!ln.kinds().contains(lv.kind())) line.append(SessionSummary.kindBadge(lv.kind())).append(Component.literal(" "));
        line.append(EventStats.rarityBadge(lv.rarity()))
                .append(Component.literal("  " + new java.text.SimpleDateFormat("EEE h:mm a", Locale.ENGLISH).format(new java.util.Date(lv.at()))).withStyle(ChatFormatting.DARK_GRAY));
        return line;
    }

    /// "Best quest pet  [head] Duck  COMMON  Amazing 93% 🍀": its head, name in its colour, badge, quality, %.
    static Component petLine(String label, SessionStatsHandler.PetPull p) {
        MutableComponent line = Component.literal("  " + label + "  ").withStyle(ChatFormatting.GRAY);
        if (p == null) return line.append(Component.literal("—").withStyle(ChatFormatting.DARK_GRAY));
        ItemStack head = dannypx.foe.handler.store.PetNameColours.head(p.name());
        if (head != null) {
            var profile = head.get(net.minecraft.core.component.DataComponents.PROFILE);
            if (profile != null)
                line.append(Component.object(new net.minecraft.network.chat.contents.objects.PlayerSprite(profile, true))).append(Component.literal(" "));
        }
        MutableComponent name = Component.literal(p.name()).withColor(p.shownColor());
        if (head != null) name.withStyle(s -> s.withHoverEvent(new HoverEvent.ShowItem(net.minecraft.world.item.ItemStackTemplate.fromNonEmptyStack(head))));
        line.append(name).append(Component.literal(" ")).append(EventStats.rarityBadge(p.rarity())).append(Component.literal(" "));
        if (!p.rating().isEmpty()) line.append(Component.literal(p.rating()).withColor(p.ratingColor())).append(Component.literal(" "));
        line.append(Component.literal(String.format(Locale.ROOT, "%.0f%%", p.percent() <= 1f ? p.percent() * 100f : p.percent())).withColor(0xFFD34F));
        if (p.luckMaxed()) line.append(Component.literal(" Max Luck").withColor(0x55FF55));
        if (p.scaleMaxed()) line.append(Component.literal(" Max Scale").withColor(0x55FFFF));
        return line;
    }

    /// The last weekend summed up (for the [Open card]).
    public static SessionSummary.EventLine lastEnded() {
        var all = dannypx.foe.handler.store.History.events();
        for (int i = all.size() - 1; i >= 0; i--) if ("Mini Event".equals(all.get(i).what())) return all.get(i);
        return null;
    }
    //endregion
}
