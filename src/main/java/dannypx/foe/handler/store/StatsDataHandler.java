package dannypx.foe.handler.store;

import dannypx.foe.handler.logic.LoggerHandler;

import dannypx.foe.handler.Handler;
import dannypx.foe.handler.io.DataFileHandler;
import dannypx.foe.handler.io.DataModels;
import dannypx.foe.handler.logic.NotifierHandler;
import dannypx.foe.helper.TextHelper;
import dannypx.foe.item.FishTagObject;
import dannypx.foe.item.TagObject;
import dannypx.foe.item.PetTagObject;
import dannypx.foe.type.tuple.Pair;
import dannypx.foe.type.tuple.Triplet;
import org.jetbrains.annotations.NotNull;

import java.util.*;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

public class StatsDataHandler extends Handler {
    private static StatsDataHandler INSTANCE = new StatsDataHandler();

    public static StatsDataHandler instance() {
        if (INSTANCE == null) {
            INSTANCE = new StatsDataHandler();
        }
        return INSTANCE;
    }

    //region Fields
    private StatsDataModel statsData = new StatsDataModel();
    private boolean needsUpdate = false;

    public StatsDataModel getStatsData() {
        return statsData;
    }

    public void setStatsData(StatsDataModel statsData) {
        this.statsData = statsData;
        this.updateStatsData();
    }

    private void updateStatsData() {
        if(needsUpdate) {
            DataFileHandler.instance().saveToFile(DataModels.DataModelType.STATS_DATA);
        }
        this.needsUpdate = false;
    }
    //endregion

    //region Methods
    public void tick() {
        if(statsData.uuid == null && minecraft.player != null) {
            statsData.uuid = minecraft.player.getUUID();
        } else if(statsData.uuid != null && needsUpdate) {
            this.updateStatsData();
        } else if(!StatsDataModel.STATS_DATA_MODEL_VERSION.equals(statsData.version)) {
            statsData.version = StatsDataModel.STATS_DATA_MODEL_VERSION;
            this.fixDefault();
            needsUpdate = true;
        }
        dannypx.foe.helper.Safe.run("stats snapshots", dannypx.foe.handler.io.StatsSnapshots::tick);
    }

    public void init() {
        if(minecraft.player != null) this.setUUID(minecraft.player.getUUID());
    }

    private void setUUID(UUID uuid) {
        this.statsData.uuid = uuid;
    }

    private void fixDefault() {
        if(statsData.fishData == null) statsData.fishData = new HashMap<>();
        if(statsData.petData == null) statsData.petData = new HashMap<>();
        if(statsData.itemData == null) statsData.itemData = new HashMap<>();
        if(statsData.rareCatchData == null) statsData.rareCatchData = new HashMap<>();
        if(statsData.rareEventStreak == null) statsData.rareEventStreak = new HashMap<>();

        if(statsData.questItemData == null) statsData.questItemData = new HashMap<>();
        if(statsData.questPetData == null) statsData.questItemData = new HashMap<>();
    }

    public Triplet<Pair<String, Integer>, Pair<String, Integer>, Pair<String, Integer>> setFish(FishTagObject fish) {
        // Dry streak of this fish's variant: the fish caught since the last one, before this catch (the same number
        // the All-Time Stats HUD showed just before it: two in a row is 0, as the HUD shows 0 after the first).
        Map<String, Stat<Integer, Integer>> variants = statsData.fishData.getOrDefault(FishTagObject.VARIANT, Map.of());
        Stat<Integer, Integer> lastOfVariant = variants.get(fish.getVariant());
        int variantDryStreak = lastOfVariant == null || lastOfVariant.amount() == null || lastOfVariant.amount() == 0
                ? statsData.fishTotal : statsData.fishTotal - lastOfVariant.caughtOn();
        // Fabled's only counts fish caught while a Fabled event is on where you are (⭐ on the boss bar), and ends
        // at the Fabled: its "last caught on" moves along with every other fish, so those don't add to it.
        boolean fabled = FABLED.equalsIgnoreCase(fish.getVariant());
        if (fabled) variantDryStreak = lastOfVariant == null ? 0 : Math.max(0, statsData.fishTotal - lastOfVariant.caughtOn());
        // Same for Gigantic size.
        Stat<Integer, Integer> lastGigantic = statsData.fishData.getOrDefault(FishTagObject.FISH_SIZE, Map.of()).get("gigantic");
        int giganticDryStreak = lastGigantic == null || lastGigantic.amount() == null || lastGigantic.amount() == 0
                ? statsData.fishTotal : statsData.fishTotal - lastGigantic.caughtOn();
        statsData.fishTotal++;
        addValueXp(fish);
        countEventCatch();
        if (!fabled && !fabledEventOn()) skipFabled(statsData);
        dannypx.foe.handler.logic.SessionStatsHandler.instance().onFish(fish.getRarity(), fish.getVariant(), fish.getFishSize());
        dannypx.foe.helper.Safe.run("session best catch", () -> dannypx.foe.handler.logic.SessionStatsHandler.instance().onBest(fish));
        dannypx.foe.helper.Safe.run("event stats catch", () -> dannypx.foe.handler.logic.EventStats.onCatch(fish));

        Pair<String, Integer> rarityDrystreak = this.updateFishData(statsData, FishTagObject.RARITY, fish.getRarity(), 1);
        ConstantDataHandler.instance().updateFishData(FishTagObject.RARITY, fish.getRarity(), fish.getRarityComponent());

        Pair<String, Integer> variantDrystreak = this.updateFishData(statsData, FishTagObject.VARIANT, fish.getVariant(), 1);
        ConstantDataHandler.instance().updateFishData(FishTagObject.VARIANT, fish.getVariant(), fish.getVariantComponent());

        Pair<String, Integer> sizeDryStreak = this.updateFishData(statsData, FishTagObject.FISH_SIZE, fish.getFishSize(), 1);
        ConstantDataHandler.instance().updateFishData(FishTagObject.FISH_SIZE, fish.getFishSize(), fish.getFishSizeComponent());

        NotifierHandler.instance().chatVariant(fish, variantDryStreak);
        if ("gigantic".equalsIgnoreCase(fish.getFishSize())) NotifierHandler.instance().chatGigantic(fish, giganticDryStreak);

        return Triplet.of(rarityDrystreak, variantDrystreak, sizeDryStreak);
    }



    // Field, Old Drystreak
    private Pair<String, Integer> updateFishData(StatsDataModel statsData, String category, String field, int valueToAdd) {
        Map<String, Stat<Integer, Integer>> categoryMapData = statsData.fishData.getOrDefault(category, new HashMap<>());
        Stat<Integer, Integer> fieldStat = categoryMapData.getOrDefault(field, Stat.of(0, statsData.fishTotal));

        Stat<Integer, Integer> newFieldStat = Stat.of(fieldStat.amount() + valueToAdd, statsData.fishTotal);
        categoryMapData.put(field, newFieldStat);
        statsData.fishData.put(category, categoryMapData);
        markStreakKnown("fish:" + category + ":" + field);
        this.needsUpdate = true;

        // fish caught since the last before this catch (this catch is already counted in fishTotal): as the HUD showed
        return Pair.of(field, Math.max(0, statsData.fishTotal - 1 - fieldStat.caughtOn()));
    }

    public Pair<Pair<String, Integer>, Pair<String, Integer>> setPet(PetTagObject pet) {
        // Fish since the last pet of any rarity (the newest pet catch), before this one is added.
        int petDryStreak = statsData.fishTotal - this.lastPetCaughtOn();
        Map<String, Stat<Integer, Integer>> petRarities = statsData.petData.getOrDefault(PetTagObject.RARITY, Map.of());
        Stat<Integer, Integer> lastOfRarity = petRarities.get(pet.getRarity());
        int petRarityDryStreak = lastOfRarity == null || lastOfRarity.amount() == null || lastOfRarity.amount() == 0
                ? statsData.fishTotal : statsData.fishTotal - lastOfRarity.caughtOn();
        statsData.petTotal++;
        statsData.petCaughtOn = statsData.fishTotal;
        dannypx.foe.handler.logic.SessionStatsHandler.instance().onPet();
        String sessionRarity = dannypx.foe.helper.Safe.get("pet rarity", () -> dannypx.foe.screens.element.hud.PetPanelElement.rarityOf(pet), pet.getRarity());
        dannypx.foe.handler.logic.SessionStatsHandler.instance().onPetRarity(sessionRarity);
        dannypx.foe.helper.Safe.run("session pet", () -> dannypx.foe.handler.logic.SessionStatsHandler.instance().onPetPulled(pet, sessionRarity));
        markStreakKnown("pet:any");

        Pair<String, Integer> rarityDrystreak = this.updatePetData(statsData, PetTagObject.RARITY, pet.getRarity());
        ConstantDataHandler.instance().updatePetData(PetTagObject.RARITY, pet.getRarity(), pet.getRarityComponent());

        Pair<String, Integer> ratingDrystreak = this.updatePetData(statsData, PetTagObject.RATING, pet.getRatingComponent().getString());
        ConstantDataHandler.instance().updatePetData(PetTagObject.RATING, pet.getRatingComponent().getString(), pet.getRatingComponent());

        // Notify Pet
        NotifierHandler.instance().notifyPet(pet, rarityDrystreak, ratingDrystreak);
        NotifierHandler.instance().chatPet(pet, petDryStreak, petRarityDryStreak);

        return Pair.of(rarityDrystreak, ratingDrystreak);
    }

    /// A contest, event or quest pet came (`kind`: "contest", "event", "quest"): the fish caught since the last one
    /// of that kind (the first one FOE+ sees: every fish caught so far); from now on its streak starts again.
    public int rewardPet(String kind) {
        if (statsData.rewardPetCaughtOn == null) statsData.rewardPetCaughtOn = new HashMap<>();
        Integer last = statsData.rewardPetCaughtOn.get(kind);
        int dry = Math.max(0, statsData.fishTotal - (last == null ? 0 : last));
        statsData.rewardPetCaughtOn.put(kind, statsData.fishTotal);
        this.needsUpdate = true;
        return dry;
    }

    /// A quest, event or contest pet came (`kind`): the quests completed (quest and event pets) or contests entered
    /// (contest pets) since the last one of its kind, this one's included (the first one FOE+ sees: all of them so
    /// far); from now on its streak starts again.
    public int rewardPetCount(String kind) {
        if (statsData.rewardPetCountOn == null) statsData.rewardPetCountOn = new HashMap<>();
        int now = kind.equals("contest") ? statsData.contestsEntered : statsData.questsCompleted;
        Integer last = statsData.rewardPetCountOn.get(kind);
        int dry = Math.max(0, now - (last == null ? 0 : last));
        statsData.rewardPetCountOn.put(kind, now);
        this.needsUpdate = true;
        return dry;
    }

    /// A contest, event, quest or daily missions pet came in (counted apart from fished pets).
    public void addRewardPet(dannypx.foe.item.PetTagObject pet) {
        statsData.rewardPetTotal++;
        if (statsData.rewardPetData == null) statsData.rewardPetData = new HashMap<>();
        if (pet != null) {
            try {
                String rarity = pet.getRarity(), rating = pet.getRatingComponent().getString();
                if (rarity != null && !rarity.isBlank())
                    statsData.rewardPetData.computeIfAbsent(dannypx.foe.item.TagObject.RARITY, k -> new HashMap<>()).merge(rarity, 1, Integer::sum);
                if (rating != null && !rating.isBlank()) {
                    statsData.rewardPetData.computeIfAbsent(dannypx.foe.item.PetTagObject.RATING, k -> new HashMap<>()).merge(rating, 1, Integer::sum);
                    ConstantDataHandler.instance().updatePetData(dannypx.foe.item.PetTagObject.RATING, rating, pet.getRatingComponent());
                }
            } catch (RuntimeException ignored) {}
        }
        dannypx.foe.handler.logic.SessionStatsHandler.instance().onRewardPet();
        this.needsUpdate = true;
    }

    /// Shards from a contest, event, quest or daily missions reward, or a strongbox (counted apart from fished ones).
    public void addRewardShards(int count) {
        if (count <= 0) return;
        statsData.rewardShardTotal += count;
        dannypx.foe.handler.logic.SessionStatsHandler.instance().onRewardShards(count);
        this.needsUpdate = true;
    }

    /// Pets for the All-Time Stats: fished, and the reward pets too when that's switched on.
    /// Reward pets of one rarity or quality (`category`: "rarity" or "rating").
    public int rewardPets(String category, String key) {
        if (statsData.rewardPetData == null) return 0;
        return statsData.rewardPetData.getOrDefault(category, Map.of()).getOrDefault(key, 0);
    }

    public java.util.Set<String> rewardPetKeys(String category) {
        if (statsData.rewardPetData == null) return java.util.Set.of();
        return statsData.rewardPetData.getOrDefault(category, Map.of()).keySet();
    }

    public int petsShown() {
        return statsData.petTotal + (dannypx.foe.config.Configs.hudConfig.statsCountRewardPets.get() ? statsData.rewardPetTotal : 0);
    }

    /// Shards for the All-Time Stats: fished, and the reward shards too when that's switched on.
    public int shardsShown() {
        return shardTotal() + (dannypx.foe.config.Configs.hudConfig.statsCountRewardShards.get() ? statsData.rewardShardTotal : 0);
    }

    /// You're on a contest's board (`contest`: the hour it started): counted once per contest.
    public void addContestEntered(long contest) {
        if (statsData.lastContestEntered == contest) return;
        statsData.lastContestEntered = contest;
        statsData.contestsEntered++;
        this.needsUpdate = true;
    }

    /// Fish count at your most recent pet catch (0 if you have never caught one).
    int lastPetCaughtOn() {
        if (statsData.petCaughtOn != null) return statsData.petCaughtOn;
        return lastPetCaughtOnFromRarities(statsData);
    }

    /// The newest pet catch going by the pet rarities alone (older files have nothing else).
    public static int lastPetCaughtOnFromRarities(StatsDataModel statsData) {
        if (statsData.petData == null) return 0;
        Map<String, Stat<Integer, Integer>> byRarity = statsData.petData.get(PetTagObject.RARITY);
        if (byRarity == null) return 0;
        int last = 0;
        for (Stat<Integer, Integer> stat : byRarity.values()) {
            if (stat != null && stat.amount() != null && stat.amount() > 0 && stat.caughtOn() != null) last = Math.max(last, stat.caughtOn());
        }
        return last;
    }

    // Field, Old Drystreak
    private Pair<String, Integer> updatePetData(StatsDataModel statsData, String category, String field) {
        Map<String, Stat<Integer, Integer>> categoryMapData = statsData.petData.getOrDefault(category, new HashMap<>());
        Stat<Integer, Integer> fieldStat = categoryMapData.getOrDefault(field, Stat.of(0, statsData.fishTotal));

        Stat<Integer, Integer> newFieldStat = Stat.of(fieldStat.amount() + 1, statsData.fishTotal);
        categoryMapData.put(field, newFieldStat);
        statsData.petData.put(category, categoryMapData);
        markStreakKnown("pet:" + category + ":" + field);
        this.needsUpdate = true;

        return Pair.of(field, statsData.fishTotal - fieldStat.caughtOn());
    }

    public void setQuestPet(PetTagObject pet) {
        statsData.questPetTotal++;

        this.updateQuestPetData(statsData, PetTagObject.RARITY, pet.getRarity());
        ConstantDataHandler.instance().updatePetData(PetTagObject.RARITY, pet.getRarity(), pet.getRarityComponent());

        this.updateQuestPetData(statsData, PetTagObject.RATING, pet.getRatingComponent().getString());
        ConstantDataHandler.instance().updatePetData(PetTagObject.RATING, pet.getRatingComponent().getString(), pet.getRatingComponent());

        // Notify Pet
        // NotifierHandler.instance().notifyPet(pet, rarityDrystreak, ratingDrystreak);
    }

    // Field, Old Drystreak
    private void updateQuestPetData(StatsDataModel statsData, String category, String field) {
        Map<String, Integer> categoryMapData = statsData.questPetData.getOrDefault(category, new HashMap<>());
        Integer fieldStat = categoryMapData.getOrDefault(field, 0);

        categoryMapData.put(field, fieldStat + 1);
        statsData.questPetData.put(category, categoryMapData);
        this.needsUpdate = true;
    }

    // A shard comes as the server's "RARE CATCH!" line and as an item in your inventory, in either order, and two
    // can come back to back. Each chat line takes the streak of the item already in (not yet taken by a line), or
    // works it out itself and marks itself as the next item's line.
    /// The fish total at the last shard chat line (the streak starts again there, even before its item is in).
    private int chatShardFish = Integer.MIN_VALUE;
    /// Shard items in before their chat line: when, and the streak each ended.
    private final java.util.ArrayDeque<long[]> shardItems = new java.util.ArrayDeque<>();
    /// Shard chat lines whose item isn't in yet: when.
    private final java.util.ArrayDeque<Long> shardLines = new java.util.ArrayDeque<>();
    static final long SHARD_PAIR_MS = 15_000;

    /// A shard's chat line came in: its dry streak (fish since the shard before it).
    public int onShardLine() {
        long now = System.currentTimeMillis();
        shardItems.removeIf(i -> now - i[0] > SHARD_PAIR_MS);
        shardLines.removeIf(t -> now - t > SHARD_PAIR_MS);
        int streak;
        if (!shardItems.isEmpty()) {
            streak = (int) shardItems.pollFirst()[1];
        } else {
            streak = shardDryStreak();
            shardLines.addLast(now);
        }
        chatShardFish = statsData.fishTotal;
        return streak;
    }

    public Pair<String, Integer> setOtherItem(TagObject item, int count) {
        if (item.getType() != null && item.getType().toLowerCase(java.util.Locale.ROOT).contains("shard")) {
            long now = System.currentTimeMillis();
            shardLines.removeIf(t -> now - t > SHARD_PAIR_MS);
            if (!shardLines.isEmpty()) {
                shardLines.pollFirst();      // its chat line came first and has its streak
                // the item's own count takes over from the line (so an edited streak isn't overruled later)
                if (shardLines.isEmpty()) chatShardFish = Integer.MIN_VALUE;
            }
            else shardItems.addLast(new long[]{now, shardDryStreak()});
        }
        Pair<String, Integer> itemDrystreak = this.updateOtherItemData(statsData, item.getType(), count);
        dannypx.foe.handler.logic.SessionStatsHandler.instance().onItem(item.getType(), count);
        dannypx.foe.helper.Safe.run("session cryptid item", () -> dannypx.foe.handler.logic.SessionStatsHandler.instance().onPulledItem(item.getName().getString(), item.getType(), count));
        ConstantDataHandler.instance().updateItemData(item.getType(), item.getItemStack());

        // Notify Item
        NotifierHandler.instance().notifyItem(item, count, itemDrystreak);

        return itemDrystreak;
    }

    private Pair<String, Integer> updateOtherItemData(StatsDataModel statsData, String item, int valueToAdd) {
        Stat<Integer, Integer> itemStat = statsData.itemData.getOrDefault(item, Stat.of(0, statsData.fishTotal));

        Stat<Integer, Integer> newItemStat = Stat.of(itemStat.amount() + valueToAdd, statsData.fishTotal);
        statsData.itemData.put(item, newItemStat);
        markStreakKnown("item:" + item);
        this.needsUpdate = true;

        return Pair.of(item, statsData.fishTotal - itemStat.caughtOn());
    }

    /// A rare pull announced in chat ("RARE CATCH! You pulled 1x Infusion Capsule"), keyed like
    /// "infusion_capsule". Returns the dry streak (fish since the last one), or -1 when this is the
    /// first one this install has seen.
    public int onRareCatch(String key, int count) {
        if (statsData.rareCatchData == null) statsData.rareCatchData = new HashMap<>();
        if (statsData.rareEventStreak == null) statsData.rareEventStreak = new HashMap<>();
        Stat<Integer, Integer> old = statsData.rareCatchData.get(key);
        int streak = rareCatchStreak(key);
        int amount = (old == null || old.amount() == null ? 0 : old.amount()) + Math.max(1, count);
        statsData.rareCatchData.put(key, Stat.of(amount, statsData.fishTotal));
        dannypx.foe.handler.logic.SessionStatsHandler.instance().onRare(key, count);
        if (dannypx.foe.handler.logic.RareCatchHandler.isEventPull(key)) statsData.rareEventStreak.put(key, 0);
        markStreakKnown("rare:" + key);
        this.needsUpdate = true;
        return streak;
    }

    /// Fish since the last rare pull of this kind, or -1 if none has been seen (or set by hand).
    public int rareCatchStreak(String key) {
        if (dannypx.foe.handler.logic.RareCatchHandler.isEventPull(key)) {
            Integer streak = statsData.rareEventStreak == null ? null : statsData.rareEventStreak.get(key);
            return streak == null ? -1 : Math.max(0, streak);
        }
        Stat<Integer, Integer> stat = statsData.rareCatchData == null ? null : statsData.rareCatchData.get(key);
        return stat == null || stat.caughtOn() == null ? -1 : Math.max(0, statsData.fishTotal - stat.caughtOn());
    }

    static final String FABLED = "fabled";

    /// A Fabled event is on where you are: the server said one is on ("FABLED FISH EVENT", or "A Fabled Event is
    /// active at ...") and hasn't said it was caught, and the boss bar shows you at that place. (The ⭐ on the
    /// boss bar used to decide this, but it isn't always there during an event, nor only then.)
    static boolean fabledEventOn() {
        boolean on;
        String at = "", here = "";
        try {
            var alerts = dannypx.foe.handler.logic.AlertHandler.instance();
            at = alerts.fabledLocationName();
            here = dannypx.foe.handler.fetch.BossEventHandler.instance().getLocation().getString();
            var fabledAt = at == null || at.isBlank() ? null : dannypx.foe.helper.FoeLocations.fromName(at);
            var youAt = here == null || here.isBlank() ? null : dannypx.foe.helper.FoeLocations.fromName(here);
            on = alerts.isFabledActive() && fabledAt != null && fabledAt == youAt;
        } catch (RuntimeException | LinkageError e) {
            on = false;
        }
        // in the log each time it changes, so the Fabled dry streak can be checked against where you fished
        if (on != fabledCounting) {
            fabledCounting = on;
            LoggerHandler.info(on ? "Fabled dry streak counting: a Fabled event is on at " + at + ", where you are"
                    : "Fabled dry streak paused (you're at " + here + (at == null || at.isBlank() ? ", no Fabled event on)" : ", the Fabled event is at " + at + ")"));
        }
        return on;
    }

    private static boolean fabledCounting = false;

    /// A fish caught with no Fabled event on: the Fabled dry streak stays where it is (its "last caught on" moves
    /// along with the fish total). Package-private for tests.
    static void skipFabled(StatsDataModel statsData) {
        Map<String, Stat<Integer, Integer>> variants = statsData.fishData.get(FishTagObject.VARIANT);
        if (variants == null) {
            variants = new HashMap<>();
            statsData.fishData.put(FishTagObject.VARIANT, variants);
        }
        Stat<Integer, Integer> stat = variants.get(FABLED);
        if (stat == null || stat.caughtOn() == null) variants.put(FABLED, Stat.of(stat == null || stat.amount() == null ? 0 : stat.amount(), statsData.fishTotal));
        else variants.put(FABLED, Stat.of(stat.amount(), Math.min(statsData.fishTotal, stat.caughtOn() + 1)));
    }

    /// A fish was caught: the event-only dry streaks count it if their event is on.
    private void countEventCatch() {
        if (statsData.rareEventStreak == null) statsData.rareEventStreak = new HashMap<>();
        for (String key : dannypx.foe.handler.logic.RareCatchHandler.EVENT_PULLS) {
            if (!dannypx.foe.handler.logic.RareCatchHandler.eventOn(key)) continue;
            Integer streak = statsData.rareEventStreak.get(key);
            // Not known yet (no catch or import so far): don't guess, it starts at the next one.
            if (streak != null) statsData.rareEventStreak.put(key, streak + 1);
        }
    }

    /// How many of a rare pull you've had ("infusion_capsule").
    public int rareCatchAmount(String key) {
        Stat<Integer, Integer> stat = statsData.rareCatchData == null ? null : statsData.rareCatchData.get(key);
        return stat == null || stat.amount() == null ? 0 : stat.amount();
    }

    /// Fish since your last pet of any rarity.
    public int petDryStreak() {
        return Math.max(0, statsData.fishTotal - lastPetCaughtOn());
    }

    /// Shards of every kind you've caught.
    public int shardTotal() {
        int shards = 0;
        for (Map.Entry<String, Stat<Integer, Integer>> entry : statsData.itemData.entrySet()) {
            if (entry.getKey().toLowerCase(java.util.Locale.ROOT).contains("shard") && entry.getValue() != null && entry.getValue().amount() != null) {
                shards += entry.getValue().amount();
            }
        }
        return shards;
    }

    /// Fish since your last shard of any kind (your fish total if you've never had one).
    public int shardDryStreak() {
        int last = Integer.MIN_VALUE;
        for (Map.Entry<String, Stat<Integer, Integer>> entry : statsData.itemData.entrySet()) {
            if (entry.getKey().toLowerCase(java.util.Locale.ROOT).contains("shard") && entry.getValue() != null && entry.getValue().caughtOn() != null) {
                last = Math.max(last, entry.getValue().caughtOn());
            }
        }
        // a shard whose chat line is in but whose item isn't yet counts already
        last = Math.max(last, chatShardFish);
        return last == Integer.MIN_VALUE ? statsData.fishTotal : Math.max(0, statsData.fishTotal - last);
    }

    public void setQuestItem(TagObject item, int count) {
        this.updateQuestItemData(statsData, item.getType(), count);
        ConstantDataHandler.instance().updateItemData(item.getType(), item.getItemStack());

        // Notify Item
        // NotifierHandler.instance().notifyItem(item, count, itemDrystreak);
    }

    private void updateQuestItemData(StatsDataModel statsData, String item, int valueToAdd) {
        Integer itemStat = statsData.questItemData.getOrDefault(item, 0);

        statsData.questItemData.put(item, itemStat + valueToAdd);
        this.needsUpdate = true;
    }

    /// A catch's value and XP, from the fish's own data.
    private void addValueXp(FishTagObject fish) {
        double value = fish.getSellValue();
        double xp = fish.contains("xp") ? fish.getFloat("xp") : 0;
        if (!(value >= 0) || value > 1e12) value = 0;
        if (!(xp >= 0) || xp > 1e12) xp = 0;
        statsData.fishValueTotal += value;
        statsData.fishXpTotal += xp;
        statsData.fishTimeValue += value;
        statsData.fishTimeXp += xp;
    }

    public void addFishTime(long ms, int fish) {
        statsData.fishTimeMs += ms;
        statsData.fishTimeFish += fish;
        this.needsUpdate = true;
    }

    /// Sets how many fish ago a category was last caught (FOE's dry streak) without changing its count.
    public void setDryStreak(String category, String field, int dryStreak) {
        Map<String, Stat<Integer, Integer>> categoryMap = statsData.fishData.getOrDefault(category, new HashMap<>());
        Stat<Integer, Integer> stat = categoryMap.getOrDefault(field, Stat.of(0, 0));
        // May go below 0: the streak started before this install counted any fish.
        categoryMap.put(field, Stat.of(stat.amount(), statsData.fishTotal - Math.max(0, dryStreak)));
        statsData.fishData.put(category, categoryMap);
        this.needsUpdate = true;
    }

    //region Kept in line with the server's count
    /// The scoreboard's "Catches: 71.38K" is the server's own count. FOE+ counts every catch itself,
    /// and if it ever misses one (a catch while the game was busy, a disconnect mid-catch) the two
    /// drift apart. When FOE+'s total sits outside what the scoreboard's rounded number can mean
    /// (71.38K is 71,375 to 71,384) for a while, it's moved to the nearest number that fits, keeping
    /// every dry streak as it was. Only small drift is fixed: a big gap means something else (stats
    /// never imported), which is left to the import.
    static final long DRIFT_HOLD_MS = 30_000L;
    static final double MAX_DRIFT = 0.02;
    private long driftSince = 0L;

    /// {lowest, highest} total the scoreboard's text can mean, or null if it isn't a count.
    public static long[] range(String shown) {
        if (shown == null) return null;
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("([0-9][0-9,]*(?:\\.([0-9]+))?)\\s*([KMB]?)").matcher(shown.replace(" ", ""));
        if (!m.find()) return null;
        try {
            java.math.BigDecimal v = new java.math.BigDecimal(m.group(1).replace(",", ""));
            int decimals = m.group(2) == null ? 0 : m.group(2).length();
            long unit = switch (m.group(3)) { case "K" -> 1_000L; case "M" -> 1_000_000L; case "B" -> 1_000_000_000L; default -> 1L; };
            if (unit == 1L) { long n = v.longValue(); return new long[]{n, n}; }
            java.math.BigDecimal step = java.math.BigDecimal.ONE.movePointLeft(decimals); // 0.01
            java.math.BigDecimal half = step.divide(java.math.BigDecimal.valueOf(2));
            long lo = v.subtract(half).multiply(java.math.BigDecimal.valueOf(unit)).setScale(0, java.math.RoundingMode.CEILING).longValue();
            long hi = v.add(half).multiply(java.math.BigDecimal.valueOf(unit)).setScale(0, java.math.RoundingMode.CEILING).longValue() - 1;
            return new long[]{Math.max(0, lo), Math.max(0, hi)};
        } catch (RuntimeException e) {
            return null;
        }
    }

    /// The total FOE+ should have for the scoreboard's text, or -1 to leave it (it fits, or the
    /// gap is too big to be drift). Package-private for tests.
    static long fitted(long ours, String shown) {
        long[] r = range(shown);
        if (r == null || ours <= 0 || r[1] <= 0) return -1;
        if (ours >= r[0] && ours <= r[1]) return -1;
        long target = ours < r[0] ? r[0] : r[1];
        if (Math.abs(target - ours) > Math.max(10, ours * MAX_DRIFT)) return -1;
        return target;
    }

    /// Called every tick with the scoreboard's catches.
    public void keepInLineWith(String shown, long now) {
        // the scoreboard's catches are fish only: a shard, bottle or capsule comes with a fish, not as a pull of its own
        long target = fitted(statsData.fishTotal, shown);
        if (target < 0) { driftSince = 0L; return; }
        if (driftSince == 0L) { driftSince = now; return; }
        if (now - driftSince < DRIFT_HOLD_MS) return;   // a catch FOE+ just counted, the scoreboard not yet
        driftSince = 0L;
        LoggerHandler.info("Total caught " + statsData.fishTotal + " moved to " + target + " to match the scoreboard (" + shown + ")");
        setFishTotalKeepingStreaks((int) target);
    }
    //endregion

    public void markChanged() {
        this.needsUpdate = true;
    }

    /// Changes the fish total without changing any dry streak: every "caught on" fish count (fish,
    /// pets, items like shards, rare pulls, the last pet) moves by the same amount. Used when the
    /// total comes from the server's stats or is typed in by hand. Before, only the fish streaks
    /// moved, so pet and shard streaks jumped by the whole difference.
    public void setFishTotalKeepingStreaks(int newTotal) {
        shiftStreaks(statsData, newTotal);
        this.needsUpdate = true;
    }

    /// Package-private for tests.
    static void shiftStreaks(StatsDataModel data, int newTotal) {
        int delta = newTotal - data.fishTotal;
        data.fishTotal = newTotal;
        if (delta == 0) return;
        if (data.fishData != null) data.fishData.values().forEach(m -> shift(m, delta));
        if (data.petData != null) data.petData.values().forEach(m -> shift(m, delta));
        shift(data.itemData, delta);
        shift(data.rareCatchData, delta);
        if (data.petCaughtOn != null) data.petCaughtOn += delta;
        if (data.rewardPetCaughtOn != null) data.rewardPetCaughtOn.replaceAll((k, v) -> v == null ? null : v + delta);
    }

    private static void shift(Map<String, Stat<Integer, Integer>> map, int delta) {
        if (map == null) return;
        map.replaceAll((k, s) -> s == null || s.caughtOn() == null ? s : Stat.of(s.amount(), s.caughtOn() + delta));
    }

    /// Remembers that this install knows this dry streak first-hand (a catch here, or you set it),
    /// so an import never replaces it with older numbers.
    public void markStreakKnown(String key) {
        if (statsData.streakKnownAt == null) statsData.streakKnownAt = new HashMap<>();
        statsData.streakKnownAt.put(key, System.currentTimeMillis());
    }

    /// Sets a dry streak by hand (from the O menu), keeping the count.
    public void setStreakManually(String set, String category, String field, int dryStreak) {
        if (set.equals("rare") && dannypx.foe.handler.logic.RareCatchHandler.isEventPull(field)) {
            if (statsData.rareEventStreak == null) statsData.rareEventStreak = new HashMap<>();
            statsData.rareEventStreak.put(field, Math.max(0, dryStreak));
            markStreakKnown("rare:" + field);
            this.needsUpdate = true;
            return;
        }
        // the pets' streak: the edit screen sends ("pet", "pet", "any"); "any" was looked for in the wrong place,
        // so an edited pet streak never took (it went to a "pet" → "any" entry nothing reads)
        if (set.equals("pet") && (category.equals("any") || field.equals("any"))) {
            statsData.petCaughtOn = statsData.fishTotal - Math.max(0, dryStreak);
            markStreakKnown("pet:any");
            this.needsUpdate = true;
            return;
        }
        if (set.equals("item")) {
            // Every shard kind counts as one streak: set them all, so the newest is this one.
            boolean any = false;
            for (Map.Entry<String, Stat<Integer, Integer>> e : statsData.itemData.entrySet()) {
                if (!e.getKey().toLowerCase(java.util.Locale.ROOT).contains(field)) continue;
                int amount = e.getValue() == null || e.getValue().amount() == null ? 0 : e.getValue().amount();
                e.setValue(Stat.of(amount, statsData.fishTotal - Math.max(0, dryStreak)));
                markStreakKnown("item:" + e.getKey());
                any = true;
            }
            if (!any) {
                statsData.itemData.put(field, Stat.of(0, statsData.fishTotal - Math.max(0, dryStreak)));
                markStreakKnown("item:" + field);
            }
            this.needsUpdate = true;
            return;
        }
        if (set.equals("rare")) {
            if (statsData.rareCatchData == null) statsData.rareCatchData = new HashMap<>();
            Stat<Integer, Integer> stat = statsData.rareCatchData.get(field);
            int amount = stat == null || stat.amount() == null ? 0 : stat.amount();
            statsData.rareCatchData.put(field, Stat.of(amount, statsData.fishTotal - Math.max(0, dryStreak)));
            markStreakKnown("rare:" + field);
            this.needsUpdate = true;
            return;
        }
        Map<String, Map<String, Stat<Integer, Integer>>> target = set.equals("pet") ? statsData.petData : statsData.fishData;
        Map<String, Stat<Integer, Integer>> fields = target.computeIfAbsent(category, k -> new HashMap<>());
        Stat<Integer, Integer> stat = fields.get(field);
        int amount = stat == null || stat.amount() == null ? 0 : stat.amount();
        fields.put(field, Stat.of(amount, statsData.fishTotal - Math.max(0, dryStreak)));
        markStreakKnown(set + ":" + category + ":" + field);
        this.needsUpdate = true;
    }

    /// From Edit All-Time Stats: sets a total by hand. "fish" keeps every dry streak, "shards"
    /// puts the difference on one shard kind, rare pulls ("infusion_capsule") keep their streak.
    public void setTotalManually(String what, int value) {
        int v = Math.max(0, value);
        switch (what) {
            case "fish" -> {
                setFishTotalKeepingStreaks(v);
                StatsOverride.setByHand(statsData, StatsOverride.TOTAL);
            }
            case "pets" -> statsData.petTotal = v;
            case "quests" -> statsData.questsCompleted = v;
            case "shards" -> setShardTotal(statsData, v);
            default -> {
                if (statsData.rareCatchData == null) statsData.rareCatchData = new HashMap<>();
                Stat<Integer, Integer> stat = statsData.rareCatchData.get(what);
                statsData.rareCatchData.put(what, Stat.of(v, stat == null || stat.caughtOn() == null ? statsData.fishTotal : stat.caughtOn()));
            }
        }
        this.needsUpdate = true;
    }

    /// Package-private for tests: the shard total becomes {@code value}, other shard kinds kept
    /// where they fit and the rest on the main one.
    static void setShardTotal(StatsDataModel data, int value) {
        String main = null;
        int others = 0;
        for (Map.Entry<String, Stat<Integer, Integer>> e : data.itemData.entrySet()) {
            if (!e.getKey().toLowerCase(java.util.Locale.ROOT).contains("shard")) continue;
            if (main == null || e.getKey().length() < main.length()) main = e.getKey();
        }
        if (main == null) main = "shard";
        for (Map.Entry<String, Stat<Integer, Integer>> e : data.itemData.entrySet()) {
            if (e.getKey().equals(main) || !e.getKey().toLowerCase(java.util.Locale.ROOT).contains("shard")) continue;
            int amount = e.getValue() == null || e.getValue().amount() == null ? 0 : e.getValue().amount();
            if (others + amount > value) {
                amount = value - others;
                e.setValue(Stat.of(amount, e.getValue() == null ? null : e.getValue().caughtOn()));
            }
            others += amount;
        }
        Stat<Integer, Integer> stat = data.itemData.get(main);
        data.itemData.put(main, Stat.of(value - others, stat == null || stat.caughtOn() == null ? data.fishTotal : stat.caughtOn()));
    }

    /// From Edit All-Time Stats: how many of a rarity / variant / size you've caught, keeping its streak.
    public void setFishCountManually(String category, String field, int value) {
        StatsOverride.setByHand(statsData, StatsOverride.fishKey(category, field));
        Map<String, Stat<Integer, Integer>> fields = statsData.fishData.computeIfAbsent(category, k -> new HashMap<>());
        Stat<Integer, Integer> stat = fields.get(field);
        fields.put(field, Stat.of(Math.max(0, value), stat == null || stat.caughtOn() == null ? statsData.fishTotal : stat.caughtOn()));
        this.needsUpdate = true;
    }

    /// From Edit Fishing Stats: how many pets of a rarity or quality (`category`: "rarity" or "rating"), keeping its
    /// streak.
    public void setPetCountManually(String category, String field, int value) {
        Map<String, Stat<Integer, Integer>> fields = statsData.petData.computeIfAbsent(category, k -> new HashMap<>());
        Stat<Integer, Integer> stat = fields.get(field);
        fields.put(field, Stat.of(Math.max(0, value), stat == null || stat.caughtOn() == null ? statsData.fishTotal : stat.caughtOn()));
        this.needsUpdate = true;
    }

    public void addQuestCompleted() {
        statsData.questsCompleted++;
        dannypx.foe.handler.logic.SessionStatsHandler.instance().onQuest();
        this.needsUpdate = true;
    }

    public void updateData(String set, int value) {
        switch (set) {
            case "fish" -> setFishTotalKeepingStreaks(value);
            case "pet" -> {
                this.statsData.petTotal = value;
                this.needsUpdate = true;
            }
        }
    }

    public void updateData(String set, String category, String field, String type, int value) {
        switch (set) {
            case "fish" -> {
                Map<String, Stat<Integer, Integer>> statsData = this.statsData.fishData.get(category);
                Stat<Integer, Integer> stat = statsData.get(field);

                switch (type) {
                    case "amount" -> stat = new Stat<>(value, stat.caughtOn);
                    case "caught_on" -> stat = new Stat<>(stat.amount, value);
                }

                statsData.put(field, stat);
                this.statsData.fishData.put(category, statsData);
                this.needsUpdate = true;
            }
            case "pet" -> {
                if(Objects.equals(category, "rating")) field = TextHelper.smallCaps(field);
                Map<String, Stat<Integer, Integer>> statsData = this.statsData.petData.get(category);
                Stat<Integer, Integer> stat = statsData.get(field);

                switch (type) {
                    case "amount" -> stat = new Stat<>(value, stat.caughtOn);
                    case "caught_on" -> stat = new Stat<>(stat.amount, value);
                }

                statsData.put(field, stat);
                this.statsData.petData.put(category, statsData);
                this.needsUpdate = true;
            }
        }
    }

    public void updateData(String set, String field, String type, int value) {
        switch (set) {
            case "item" -> {
                Stat<Integer, Integer> stat = this.statsData.itemData.get(field);

                switch (type) {
                    case "amount" -> stat = new Stat<>(value, stat.caughtOn);
                    case "caught_on" -> stat = new Stat<>(stat.amount, value);
                }

                this.statsData.itemData.put(field, stat);
                this.needsUpdate = true;
            }
        }
    }

    public void updateImportStats(boolean updatedStats, @NotNull Map<String, Map<String, Stat<Integer, Integer>>> newData) {
        if(updatedStats) {
            this.statsData.fishData = newData;
            this.needsUpdate = true;
        }
    }

    public void resetStats() {
        this.reset();
        this.needsUpdate = true;
    }

    private void reset() {
        statsData.fishData = new HashMap<>();
        statsData.petData = new HashMap<>();
        statsData.itemData = new HashMap<>();
        statsData.fishTotal = 0;
        chatShardFish = Integer.MIN_VALUE;
        shardItems.clear();
        shardLines.clear();
        statsData.petTotal = 0;

        statsData.questPetData = new HashMap<>();
        statsData.questPetTotal = 0;
        statsData.questItemData = new HashMap<>();

        this.needsUpdate = true;
    }
    //endregion

    //region Model
    public static class StatsDataModel extends DataModels.DataModel {
        public static final String STATS_DATA_MODEL_VERSION = "0.3";

        /// FISHING

        /**
         * Fish
         * - Rarities
         * - Size
         * - Variants
         * Pair: Amount, Drystreak
         */
        public Map<String, Map<String, Stat<Integer, Integer>>> fishData = new HashMap<>();
        public int fishTotal = 0;
        /// Numbers typed in by hand (Edit All-Time Stats), key → when: the server's counts don't replace them without
        /// asking ("fish:total", "fish:<category>:<field>").
        public Map<String, Long> setByHand = new HashMap<>();
        /// Numbers you kept over the server's: key → the server's number you turned down (asked again if it changes).
        public Map<String, Integer> keptOverServer = new HashMap<>();

        /**
         * Pet
         * - Rarities
         * - Rating
         * Pair: Amount, Drystreak
         */
        public Map<String, Map<String, Stat<Integer, Integer>>> petData = new HashMap<>();
        public int petTotal = 0;

        /**
         * Other items
         */
        public Map<String, Stat<Integer, Integer>> itemData = new HashMap<>();

        /// Rare pulls announced in chat ("RARE CATCH! You pulled 1x Infusion Capsule"), keyed like
        /// "infusion_capsule": how many and the fish count at the last one (for the dry streak)
        public Map<String, Stat<Integer, Integer>> rareCatchData = new HashMap<>();

        /// Dry streaks of rare pulls that only drop during an event, like FOE: fish caught during
        /// that event since the last one ("infusion_capsule": Blood Moon catches,
        /// "lightning_bottle": thunderstorm / supercell catches). Missing = not known yet.
        public Map<String, Integer> rareEventStreak = new HashMap<>();

        /// Fish count at your last contest, event and quest pet ("contest", "event", "quest"), each its own dry
        /// streak (these pets are never counted with the pets you fish up). Missing: none seen yet.
        public Map<String, Integer> rewardPetCaughtOn = new HashMap<>();

        /// At your last quest, event and contest pet ("quest", "event", "contest"): the quests completed (quest and
        /// event pets come from quests) or the contests entered (contest pets). A pet's streak is how many since the
        /// last one of its kind. Missing: none seen yet.
        public Map<String, Integer> rewardPetCountOn = new HashMap<>();

        /// Contests you've been on the board of (your first catch that counted in each), and the last one counted
        /// (the hour it started, by the server's clock), so each is counted once.
        public int contestsEntered = 0;

        /// Pets from contests, events, quests and daily missions, and shards from their rewards (and strongboxes):
        /// kept apart from what you fish up, and added to the totals only when that's switched on.
        public int rewardPetTotal = 0;
        /// The reward pets by rarity and by quality ("rarity" → "epic" → 3, "rating" → "ɢʀᴇᴀᴛ" → 1).
        public Map<String, Map<String, Integer>> rewardPetData = new HashMap<>();
        public int rewardShardTotal = 0;
        public long lastContestEntered = -1L;

        /// Fish count at your last pet (any rarity), or null to work it out from the pet rarities.
        /// Set on every pet catch, by an import and by hand.
        public Integer petCaughtOn = null;

        /// QUESTS

        /**
         * Pet
         * - Rarities
         * - Rating
         */
        public Map<String, Map<String, Integer>> questPetData = new HashMap<>();
        public int questPetTotal = 0;

        /**
         * Other items
         */
        public Map<String, Integer> questItemData = new HashMap<>();

        /// Quests completed (counted from chat, used by the All-Time Stats panel)
        public int questsCompleted = 0;

        /// FOE-style fish timer: time spent fishing and fish caught during it (for fish/hour)
        public long fishTimeMs = 0L;
        public int fishTimeFish = 0;

        /// What your caught fish were worth ($, their "value") and the XP they gave ("xp"), added up from each catch
        /// since this was added; and the same since the fish timer was last reset (for "/HR", like Fish/Hour).
        public double fishValueTotal = 0;
        public double fishXpTotal = 0;
        public double fishTimeValue = 0;
        public double fishTimeXp = 0;

        /// The server's "Time Fishing" from your profile in /menu at the last read (once each
        /// login; 0 = never read), and FOE+'s fish timer at that moment, so Fish Time is the
        /// server's number plus what FOE+ has counted since.
        public long serverFishTimeMs = 0L;
        public long serverFishTimeBase = 0L;

        /// Set once stats from a previous FOE install have been imported
        public boolean importedFoeStats = false;

        /// Stats file of the other FOE-R install these stats were imported from (null if none), so
        /// the automatic import never runs twice
        public String importedFoerFrom = null;

        /// Set once FOE's dry streaks were imported with the corrected reading
        public boolean foeStreaksFixed = false;

        /// When this install last learned each dry streak first-hand (a catch here, or set by
        /// hand), keyed "fish:variant:albino", "pet:rarity:rare", "item:shard". Imports never
        /// replace these with older numbers.
        public Map<String, Long> streakKnownAt = new HashMap<>();

        public StatsDataModel() {
            super(STATS_DATA_MODEL_VERSION, null);
        }
    }

    public record Stat<Amount, CaughtOn>(Amount amount, CaughtOn caughtOn) {
        public static <Amount, CaughtOn> Stat<Amount, CaughtOn> of(Amount amount, CaughtOn caughtOn) {
            return new Stat<>(amount, caughtOn);
        }
    }
    //endregion

    //region Dev
    /// Field, Pair<Value, Tooltip>
    protected Map<String, Pair<MutableComponent, MutableComponent>> _getFields() {
        return Map.of(
                "statsData", Pair.of(Component.literal("[statsData]"), TextHelper.literal(getStatsData()))
        );
    }
    //endregion
}
