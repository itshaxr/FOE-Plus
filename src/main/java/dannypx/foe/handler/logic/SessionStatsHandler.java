package dannypx.foe.handler.logic;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * This session's catches, for the Session Stats panel: the same things All-Time Stats counts,
 * from the same catch hooks (so imports, edits and the server's stats sync never count here),
 * kept in memory. A session lasts until you close the game (a time out or a relog doesn't end it), or until you
 * disconnect when "Keep it when I disconnect" is off.
 */
public final class SessionStatsHandler {
    private static SessionStatsHandler INSTANCE;

    public static SessionStatsHandler instance() {
        if (INSTANCE == null) INSTANCE = new SessionStatsHandler();
        return INSTANCE;
    }

    private int fish = 0, pets = 0, shards = 0, quests = 0, rewardPets = 0, rewardShards = 0;
    private final Map<String, Integer> rarities = new HashMap<>();
    private final Map<String, Integer> variants = new HashMap<>();
    private final Map<String, Integer> sizes = new HashMap<>();
    private final Map<String, Integer> rare = new HashMap<>();
    /// Fish count (this session) at the last catch of each thing, for "fish since".
    private final Map<String, Integer> lastAt = new HashMap<>();
    /// Catches during each rare pull's event this session (Blood Moon for capsules, thunderstorm
    /// or supercell for bottles), and that count at the last pull: their "since" only counts
    /// those catches, like All-Time Stats.
    private final Map<String, Integer> eventFish = new HashMap<>();
    private final Map<String, Integer> eventFishAtLast = new HashMap<>();
    /// How long you've fished this session. Counted step by step: FOE+'s own timer is read from its file again each time
    /// you join, so the difference with what it was as the session began can't be trusted.
    private long fishedMs = 0L;
    /// Whose session it is (another account in the same game starts its own), null until you've joined.
    private java.util.UUID owner = null;

    // for the Session Summary
    /// Pets pulled by rarity (common, rare, epic, legendary, mythical).
    private final int[] petRarities = new int[5];
    /// Cryptid items pulled (Bigfoot Tooth, Silver Scale...).
    private int cryptids = 0;
    /// This session's most valuable catch, or null.
    private Best best;
    /// Money from selling fish ("SELL » You just earned $2.97K...") and from rewards (quests, missions, contests).
    private double sold = 0, rewards = 0;
    /// Fishing time at each place (its name, as the boss bar shows it), in the order you went.
    private final Map<String, Long> places = new java.util.LinkedHashMap<>();
    /// Fish caught at each place: only places you caught something at are shown.
    private final Map<String, Integer> placeFish = new HashMap<>();
    /// FOE+'s fishing timer at the last tick (-1: not read yet), to share its time out between places.
    private long lastActive = -1L;
    /// Auto Tip's own totals when the session began (-1: not read yet): what's tipped this session is the rest.
    private long tipBase = -1L;
    private int tipCountBase = 0;
    /// When the session began (the first tick in game), 0 until then.
    private long startedAt = 0L;

    /// A catch for the Session Summary: its name ("Gigantic Bluegill"), rarity ("mythical"), worth and picture.
    public record Best(String name, String rarity, double value, net.minecraft.world.item.ItemStack icon, com.google.gson.JsonElement iconJson) {}

    private SessionStatsHandler() {}

    /// Whether a session goes on after you disconnect, until the game's closed.
    public static boolean kept() {
        return dannypx.foe.config.Configs.hudConfig.sessionKept.get();
    }

    /// You joined the server.
    public void onJoin(java.util.UUID me) {
        if (owner != null && !owner.equals(me)) {
            SessionSummary.end();
            reset();
            PowerHandler.instance().newSession();
        }
        owner = me;
        lastActive = -1L;
    }

    /// The fish timer was reset: this session's starts over too.
    public void timerReset() {
        fishedMs = 0L;
        lastActive = -1L;
    }

    /// Start over.
    public void reset() {
        fish = pets = shards = quests = rewardPets = rewardShards = 0;
        rarities.clear();
        variants.clear();
        sizes.clear();
        rare.clear();
        lastAt.clear();
        eventFish.clear();
        eventFishAtLast.clear();
        fishedMs = 0L;
        java.util.Arrays.fill(petRarities, 0);
        petPulls.clear();
        ContestRewards.reset();
        cryptids = 0;
        best = null;
        sold = rewards = 0;
        places.clear();
        placeFish.clear();
        lastActive = -1L;
        tipBase = -1L;
        tipCountBase = 0;
        startedAt = 0L;
    }

    /// A catch (from the catch hook): kept when it's worth more than this session's best so far.
    public void onBest(dannypx.foe.item.FishTagObject fish) {
        if (fish == null) return;
        double value = fish.getSellValue();
        if (best != null && value <= best.value()) return;
        net.minecraft.world.item.ItemStack pic = dannypx.foe.helper.ItemIcons.pictureOf(fish.getItemStack());
        best = new Best(catchName(fish), key(fish.getRarity()), value, pic, dannypx.foe.helper.ItemIcons.encode(pic));
    }

    /// "Gigantic Albino Bluegill": the fish's name, with its size (Gigantic) and variant before it when its name
    /// doesn't already say them.
    static String catchName(dannypx.foe.item.FishTagObject fish) {
        String name = clean(fish.getName().getString());
        if (name.isEmpty()) name = words(fish.getFish());
        String lower = name.toLowerCase(Locale.ROOT);
        String variant = words(fish.getVariant());
        if (!variant.isEmpty() && !variant.equalsIgnoreCase("normal") && !variant.equalsIgnoreCase("none")
                && !lower.contains(variant.toLowerCase(Locale.ROOT))) name = variant + " " + name;
        if ("gigantic".equalsIgnoreCase(fish.getFishSize()) && !lower.contains("gigantic")) name = "Gigantic " + name;
        return name;
    }

    /// Text without the server's icon glyphs and formatting.
    static String clean(String s) {
        if (s == null) return "";
        String t = net.minecraft.ChatFormatting.stripFormatting(s);
        return t == null ? "" : t.replaceAll("[\\uE000-\\uF8FF]", "").replaceAll("\\s+", " ").trim();
    }

    /// "giant_squid" → "Giant Squid".
    static String words(String id) {
        if (id == null || id.isBlank()) return "";
        StringBuilder out = new StringBuilder();
        for (String w : id.trim().replace('_', ' ').split("\\s+")) {
            if (w.isEmpty()) continue;
            if (out.length() > 0) out.append(' ');
            out.append(Character.toUpperCase(w.charAt(0))).append(w.substring(1).toLowerCase(Locale.ROOT));
        }
        return out.toString();
    }

    /// A pet pulled (from the catch hook), by its rarity.
    public void onPetRarity(String rarity) {
        int i = dannypx.foe.handler.store.PetPrices.rarityIndex(rarity);
        if (i >= 0 && i < petRarities.length) petRarities[i]++;
    }

    /// An item pulled (from the catch hook): a cryptid's item is counted.
    public void onPulledItem(String name, String type, int count) {
        var item = dannypx.foe.handler.store.ItemPrices.of(name);
        if (item == null && type != null) item = dannypx.foe.handler.store.ItemPrices.of(type.replace('_', ' '));
        if (item != null && item.kind() == dannypx.foe.handler.store.ItemPrices.Kind.CRYPTID) {
            cryptids += Math.max(1, count);
            dannypx.foe.helper.Safe.run("event stats cryptid", () -> EventStats.onCryptid(count));
        }
    }

    public int cryptids() { return cryptids; }

    /// Fish of any variant (not the normal ones) this session.
    public int variantsTotal() {
        int n = 0;
        for (var e : variants.entrySet()) if (!e.getKey().isEmpty() && !e.getKey().equals("normal") && !e.getKey().equals("none")) n += e.getValue();
        return n;
    }

    public void onSold(double amount) {
        if (amount > 0) sold += amount;
    }

    public void onReward(double amount) {
        if (amount > 0) rewards += amount;
    }

    public int[] petRarities() { return petRarities.clone(); }

    /// Each pet you pulled this session: its name, rarity, quality ("ᴀᴍᴀᴢɪɴɢ") in its colour, its overall %, when and
    /// where. For the Session Summary's Pets tab.
    /// `source`: how you got it (Pulled, Contest, Event, Quest, Daily); null in sessions from before it was kept.
    public record PetPull(String name, String rarity, String rating, int ratingColor, float percent, long at, String place, String source, int nameColor,
                          boolean maxLuck, boolean maxScale) {
        public PetPull(String name, String rarity, String rating, int ratingColor, float percent, long at, String place, String source) {
            this(name, rarity, rating, ratingColor, percent, at, place, source, 0, false, false);
        }

        public PetPull(String name, String rarity, String rating, int ratingColor, float percent, long at, String place, String source, int nameColor) {
            this(name, rarity, rating, ratingColor, percent, at, place, source, nameColor, false, false);
        }

        /// A Perfect pet is at Max Luck and Max Scale both (kept for each pet since 1.1.14; Perfects from before too).
        public boolean perfect() {
            return percent >= 99.95f || (rating != null && rating.equalsIgnoreCase("ᴘᴇʀꜰᴇᴄᴛ")) || (rating != null && rating.equalsIgnoreCase("perfect"));
        }

        public boolean luckMaxed() { return maxLuck || perfect(); }
        public boolean scaleMaxed() { return maxScale || perfect(); }

        /// The pet's name colour as the server shows it (kept since 1.1.14), else its rarity's colour.
        public int shownColor() {
            if (nameColor != 0) return nameColor & 0xFFFFFF;
            int learnt = dannypx.foe.handler.store.PetNameColours.get(name, rarity);
            return learnt != 0 ? learnt & 0xFFFFFF : SessionSummary.rarityColor(rarity);
        }
    }

    /// A pet as the Session Summary and the all-time history keep it.
    public static PetPull pullOf(dannypx.foe.item.PetTagObject pet, String rarity, String source) {
        String name = dannypx.foe.helper.Safe.get("pet name", () -> pet.getItemStack().getHoverName().getString().trim(), "Pet");
        net.minecraft.network.chat.Component rating = dannypx.foe.helper.Safe.get("pet rating", pet::getRatingComponent, net.minecraft.network.chat.Component.empty());
        int colour = 0xFFFFFF;
        var tc = rating.getStyle().getColor();
        if (tc == null && !rating.getSiblings().isEmpty()) tc = rating.getSiblings().getFirst().getStyle().getColor();
        if (tc != null) colour = tc.getValue();
        // its rating % as the tooltip shows it (20-100): the pet's own number is 0-1
        float pct = dannypx.foe.helper.Safe.get("pet percent", pet::getTotalPercent, 0f) * 100f;
        var loc = PetLocationHandler.currentLocation();
        String place = loc == null ? "" : dannypx.foe.helper.FoeLocations.displayName(loc);
        int nameColour = dannypx.foe.helper.Safe.get("pet name color",
                () -> dannypx.foe.handler.store.PetNameColours.colourOf(pet.getItemStack().getHoverName()), 0);
        dannypx.foe.helper.Safe.run("pet name color learn", () -> dannypx.foe.handler.store.PetNameColours.learn(pet.getItemStack(), rarity));
        boolean maxLuck = dannypx.foe.helper.Safe.get("pet max luck", () -> pet.getClimatePercentMaxLuck() >= 1.0f && pet.getLocationPercentMaxLuck() >= 1.0f, false);
        boolean maxScale = dannypx.foe.helper.Safe.get("pet max scale", () -> pet.getClimatePercentMaxScale() >= 1.0f && pet.getLocationPercentMaxScale() >= 1.0f, false);
        return new PetPull(name, rarity == null ? "" : rarity, rating.getString().trim(), colour, pct, System.currentTimeMillis(), place == null ? "" : place, source, nameColour,
                maxLuck, maxScale);
    }
    private final java.util.List<PetPull> petPulls = new java.util.ArrayList<>();

    public void onPetPulled(dannypx.foe.item.PetTagObject pet, String rarity) {
        if (dannypx.foe.handler.store.PetNameColours.isSkin(pet)) return;
        PetPull pull = pullOf(pet, rarity, "Pulled");
        petPulls.add(pull);
        dannypx.foe.helper.Safe.run("history pet", () -> dannypx.foe.handler.store.History.addPet(pull));
        dannypx.foe.helper.Safe.run("event stats pet pull", () -> EventStats.onPetPulled(pull));
        if (petPulls.size() > 500) petPulls.removeFirst();
    }

    public java.util.List<PetPull> petPulls() {
        return petPulls.stream().filter(p -> !dannypx.foe.handler.store.PetNameColours.isSkinName(p.name())).toList();
    }

    /// A pet from a contest, an event, a quest or your dailies: listed with this session's pets (with how you got
    /// it), though only pulled pets count in the session's numbers.
    public void addRewardPull(PetPull p) {
        if (p == null || dannypx.foe.handler.store.PetNameColours.isSkinName(p.name())) return;
        petPulls.add(p);
        dannypx.foe.helper.Safe.run("event stats reward pet", () -> EventStats.onRewardPet(p));
        if (petPulls.size() > 500) petPulls.removeFirst();
    }
    public Best best() { return best; }
    public double sold() { return sold; }
    public double rewards() { return rewards; }
    public long startedAt() { return startedAt; }

    /// Fishing time at each place you caught fish at, most first.
    public java.util.List<Map.Entry<String, Long>> places() {
        java.util.List<Map.Entry<String, Long>> out = new java.util.ArrayList<>();
        for (var e : places.entrySet()) if (placeFish.getOrDefault(e.getKey(), 0) > 0) out.add(e);
        out.sort((a, b) -> Long.compare(b.getValue(), a.getValue()));
        return out;
    }

    /// What Auto Tip has tipped this session: {amount, tips}.
    public long[] tipped() {
        var h = AutotipHandler.instance();
        if (tipBase < 0) return new long[]{0, 0};
        return new long[]{Math.max(0, h.getSessionTotal() - tipBase), Math.max(0, h.getSessionCount() - tipCountBase)};
    }

    public void onFish(String rarity, String variant, String size) {
        onFish(rarity, variant, size, RareCatchHandler::eventOn);
        dannypx.foe.helper.Safe.run("event stats fish", () -> EventStats.onFish(rarity, variant, size));
    }

    /// Package-private for tests: {@code eventOn} says whether a rare pull's event is on now.
    void onFish(String rarity, String variant, String size, java.util.function.Predicate<String> eventOn) {
        for (String key : RareCatchHandler.EVENT_PULLS) {
            if (eventOn.test(key)) eventFish.merge(key, 1, Integer::sum);
        }
        fish++;
        try {
            String place = placeName();
            if (place != null) placeFish.merge(place, 1, Integer::sum);
        } catch (RuntimeException ignored) {}
        add(rarities, key(rarity), "rarity:");
        add(variants, key(variant), "variant:");
        add(sizes, key(size), "size:");
    }

    public void onPet() {
        dannypx.foe.helper.Safe.run("event stats pet", EventStats::onPet);
        pets++;
        lastAt.put("pet", fish);
    }

    public void onItem(String type, int count) {
        if (type == null || !type.toLowerCase(Locale.ROOT).contains("shard")) return;
        shards += Math.max(1, count);
        lastAt.put("shard", fish);
        dannypx.foe.helper.Safe.run("event stats shard", () -> EventStats.onShards(count));
    }

    public void onRare(String key, int count) {
        rare.merge(key, Math.max(1, count), Integer::sum);
        lastAt.put("rare:" + key, fish);
        eventFishAtLast.put(key, eventFish.getOrDefault(key, 0));
    }

    public void onRewardPet() {
        rewardPets++;
    }

    public void onRewardShards(int count) {
        rewardShards += Math.max(0, count);
    }

    /// Pets and shards for Session Stats: fished, and the reward ones too when that's switched on.
    public int petsShown() {
        return pets + (dannypx.foe.config.Configs.hudConfig.statsCountRewardPets.get() ? rewardPets : 0);
    }

    public int shardsShown() {
        return shards + (dannypx.foe.config.Configs.hudConfig.statsCountRewardShards.get() ? rewardShards : 0);
    }

    public void onQuest() {
        quests++;
    }

    private void add(Map<String, Integer> map, String k, String prefix) {
        if (k.isEmpty()) return;
        map.merge(k, 1, Integer::sum);
        lastAt.put(prefix + k, fish);
    }

    private static String key(String s) {
        return s == null ? "" : s.toLowerCase(Locale.ROOT).trim();
    }

    public int fish() { return fish; }
    public int pets() { return pets; }
    public int shards() { return shards; }
    public int quests() { return quests; }
    public int rarity(String r) { return rarities.getOrDefault(key(r), 0); }
    public int variant(String v) { return variants.getOrDefault(key(v), 0); }
    public int size(String s) { return sizes.getOrDefault(key(s), 0); }
    public int rare(String k) { return rare.getOrDefault(k, 0); }

    /// Fish caught this session since the last pet / shard / rare pull / variant ("variant:albino")
    /// or size ("size:gigantic"); all of this session's fish when there's been none yet.
    public int since(String what) {
        if (what.startsWith("rare:") && RareCatchHandler.isEventPull(what.substring(5))) {
            String key = what.substring(5);
            return eventFish.getOrDefault(key, 0) - eventFishAtLast.getOrDefault(key, 0);
        }
        Integer at = lastAt.get(what);
        return at == null ? fish : fish - at;
    }

    /// How long you've fished this session.
    public long fishTimeMs() {
        return fishedMs;
    }

    public double fishPerHour() {
        long ms = fishTimeMs();
        return ms <= 0 ? 0.0 : fish / (ms / 3_600_000.0);
    }

    /// Each tick in game: the time you've fished since the last one.
    public void tick() {
        long active = FishSessionHandler.instance().getActiveTimeMs();
        if (startedAt == 0L) startedAt = System.currentTimeMillis();
        if (tipBase < 0) {
            tipBase = AutotipHandler.instance().getSessionTotal();
            tipCountBase = AutotipHandler.instance().getSessionCount();
        }
        // the fishing time since the last tick goes to the place you're at (a jump, as when your stats load or the
        // timer is reset, goes nowhere)
        long step = lastActive < 0 ? 0 : active - lastActive;
        lastActive = active;
        if (step > 0 && step <= 5_000L) {
            fishedMs += step;
            String place = placeName();
            if (place != null) places.merge(place, step, Long::sum);
        }
    }

    /// The boss bar's place text last tick, and the name it gave (worked out again only when the text changes).
    private static String lastPlaceText = null, lastPlace = null;

    /// The place you're at, as its proper name ("Everglades"), or null when it isn't one.
    private static String placeName() {
        try {
            String raw = dannypx.foe.handler.fetch.BossEventHandler.instance().getLocation().getString();
            if (raw.equals(lastPlaceText)) return lastPlace;
            lastPlaceText = raw;
            var loc = dannypx.foe.helper.FoeLocations.fromName(clean(raw));
            lastPlace = loc == null ? null : dannypx.foe.helper.FoeLocations.displayName(loc);
            return lastPlace;
        } catch (RuntimeException e) {
            return null;
        }
    }
}
