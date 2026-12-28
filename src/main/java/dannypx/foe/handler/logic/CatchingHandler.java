package dannypx.foe.handler.logic;

import dannypx.foe.handler.Handler;
import dannypx.foe.handler.store.QuestDataHandler;
import dannypx.foe.handler.store.StatsDataHandler;
import dannypx.foe.item.FishTagObject;
import dannypx.foe.item.PetTagObject;
import dannypx.foe.item.TagObject;
import dannypx.foe.item.ValidateItem;
import dannypx.foe.type.placeholder.PlaceholderValue;
import dannypx.foe.type.placeholder.StringValue;
import dannypx.foe.type.placeholder.ComponentValue;
import dannypx.foe.type.tuple.Pair;
import dannypx.foe.config.Configs;
import dannypx.foe.type.tuple.Triplet;

import java.util.*;
import java.util.concurrent.atomic.AtomicReference;
import java.util.regex.Pattern;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;

public class CatchingHandler extends Handler {
    private static CatchingHandler INSTANCE = new CatchingHandler();

    public static CatchingHandler instance() {
        if (INSTANCE == null) {
            INSTANCE = new CatchingHandler();
        }
        return INSTANCE;
    }

    //region Fields
    private long startScanTime = 0L;
    private boolean scanDone = true;
    private String fishNameToFind = "";

    private FishTagObject lastCaughtFish = FishTagObject.empty();
    private PetTagObject lastCaughtPet = PetTagObject.empty();
    // Rarity Variant Size
    private Triplet<Pair<String, Integer>, Pair<String, Integer>, Pair<String, Integer>> lastDataFish = null;

    // Rarity Rating
    private Pair<Pair<String, Integer>, Pair<String, Integer>> lastDataPet = null;

    // Item RawItemName
    private List<Triplet<TagObject, Integer, Pair<String, Integer>>> lastCaughtItems = new ArrayList<>();

    public boolean isScanDone() {
        return scanDone;
    }

    public FishTagObject getLastCaughtFish() {
        return lastCaughtFish;
    }

    public Triplet<Pair<String, Integer>, Pair<String, Integer>, Pair<String, Integer>> getLastDataFish() {
        return lastDataFish;
    }

    public List<Triplet<TagObject, Integer, Pair<String, Integer>>> getLastCaughtItems() {
        return Collections.unmodifiableList(lastCaughtItems);
    }

    public PetTagObject getLastCaughtPet() {
        return lastCaughtPet;
    }

    public Pair<Pair<String, Integer>, Pair<String, Integer>> getLastDataPet() {
        return lastDataPet;
    }
    //endregion

    //region Methods
    public void tick() {
        this.scanFish();
        safely("catch ledger", () -> CatchLedger.tick(minecraft));
        if (++petTicks % 10 == 0) safely("owned pets", this::notePets);
    }

    private int petTicks = 0;
    /// When each pet you have (in your inventory, or equipped) was first seen; 0 for those you already had when FOE+
    /// first looked. A pet seen long before is never taken for a new one (your equipped pet, wearing a skin, coming
    /// back into your inventory used to get a "QUEST PET!" line in place of the real reward).
    private final java.util.Map<java.util.UUID, Long> petFirstSeen = new java.util.HashMap<>();
    private boolean petsLooked = false;
    static final long NEW_PET_MS = 15_000L;

    private void notePets() {
        if (minecraft.player == null) {
            petsLooked = false;
            petFirstSeen.clear();
            return;
        }
        long now = System.currentTimeMillis();
        long when = petsLooked ? now : 0L;
        for (ItemStack stack : minecraft.player.getInventory().getNonEquipmentItems()) notePet(stack, when);
        try {
            PetTagObject equipped = InventoryHandler.instance().getCurrentPet();
            if (equipped != null && equipped.getID() != null) petFirstSeen.putIfAbsent(equipped.getID(), when);
        } catch (RuntimeException ignored) {}
        petsLooked = true;
    }

    private void notePet(ItemStack stack, long when) {
        if (stack == null || stack.isEmpty()) return;
        Pair<Boolean, TagObject> t = ValidateItem.isType(stack);
        if (!t.value1()) return;
        Pair<Boolean, PetTagObject> p = ValidateItem.isPet(t.value2());
        if (!p.value1()) return;
        try {
            java.util.UUID id = p.value2().getID();
            if (id != null) petFirstSeen.putIfAbsent(id, when);
        } catch (RuntimeException ignored) {}
    }

    /// A pet that came into your inventory from your vault, a chest or a trade: yours already, never a new pet.
    public void markOwned(ItemStack stack) {
        try {
            Pair<Boolean, TagObject> t = ValidateItem.isType(stack);
            if (!t.value1()) return;
            Pair<Boolean, PetTagObject> p = ValidateItem.isPet(t.value2());
            if (!p.value1()) return;
            java.util.UUID id = p.value2().getID();
            if (id != null) petFirstSeen.put(id, 0L);
            String key = id != null ? id.toString() : p.value2().getName().getString() + "|" + p.value2().getTotalPercent();
            handledPets.add(key);
        } catch (RuntimeException ignored) {}
    }

    /// A pet you had before now (seen a while ago, or your equipped one): not a new pet.
    private boolean hadBefore(PetTagObject pet) {
        try {
            java.util.UUID id = pet.getID();
            if (id == null) return false;
            PetTagObject equipped = InventoryHandler.instance().getCurrentPet();
            if (equipped != null && id.equals(equipped.getID())) return true;
            Long seen = petFirstSeen.get(id);
            return seen != null && System.currentTimeMillis() - seen > NEW_PET_MS;
        } catch (RuntimeException e) {
            return false;
        }
    }

    private void scanFish() {
        if(!scanDone && System.currentTimeMillis() < startScanTime + (Configs.handlerConfig.catchingStatusCooldown.get() * 1000L)) {
            Pair<Boolean, FishTagObject> foundFish = this.findFish();
            if(foundFish.value1()) {
                InventoryHandler.instance().trackAllFish();
                this.scanDone = true;
                UUID foundId;
                try { foundId = foundFish.value2().getID(); } catch (RuntimeException e) { foundId = null; }
                // each fish counted once: this one was counted already (from your inventory, or an earlier title)
                if (!CatchLedger.claim(foundId)) {
                    LoggerHandler.info("catch already counted: " + foundFish.value2().getName().getString().trim());
                    return;
                }
                this.countCatch(foundFish.value2(), false);
            }
        } else if (!scanDone && System.currentTimeMillis() > startScanTime + (Configs.handlerConfig.catchingStatusCooldown.get() * 1000L)){
            this.scanDone = true;
            // in the log, so a catch that was missed (no variant line, no dry streak) can be looked into
            LoggerHandler.info("catch not found: looked for \"" + fishNameToFind + "\" among your new fish");
        }
    }

    /// A fish of yours that came in while you were fishing (or dropped at your feet, your inventory full) whose title
    /// and catch summary never reached FOE+: counted now, the same as any catch (CatchLedger only hands over fish that
    /// weren't counted).
    void countFromInventory(FishTagObject fish) {
        UUID id;
        try { id = fish.getID(); } catch (RuntimeException e) { id = null; }
        if (!CatchLedger.claim(id)) return;
        LoggerHandler.info("catch counted from the fish itself, in your inventory or on the ground (its title and catch summary never came): "
                + fish.getName().getString().trim() + " · " + fish.getRarity() + (fish.getVariant() == null || "normal".equalsIgnoreCase(fish.getVariant()) ? "" : " · " + fish.getVariant()));
        InventoryHandler.instance().addToTrackedFish(id);
        this.countCatch(fish, true);
    }

    /// `late`: counted from your inventory a few seconds on, so what came with it (a pet, a shard) isn't looked
    /// for here (that looks back from the catch's title, which never came).
    private void countCatch(FishTagObject found, boolean late) {
        Pair<Boolean, FishTagObject> foundFish = Pair.ofTrue(found);
        if (!late) SnappedFish.onCatch();
        safely("variant tracker", () -> dannypx.foe.handler.store.VariantTracker.instance().onCatch(found));
        {
            {
                // Store to Stats
                Triplet<Pair<String, Integer>, Pair<String, Integer>, Pair<String, Integer>> prevStats = StatsDataHandler.instance().setFish(foundFish.value2());
                NotifierHandler.instance().notifyFish(foundFish.value2(), prevStats.value1(), prevStats.value2(), prevStats.value3());

                // Each panel gets the catch on its own: one that fails can't keep the catch from the others (a
                // failure here used to leave the daily quests waiting for /menu).
                FishTagObject caught = foundFish.value2();
                safely("catch sound", CatchSound::onCatch);
                safely("catch sound (Common, Rare, Epic)", () -> CatchSound.onCaughtFish(caught.getRarity()));
                safely("water rings", () -> dannypx.foe.handler.renderer.WaterRings.onCatch(caught.getRarity()));
                safely("big catch sound", () -> dannypx.foe.handler.store.NotifySounds.playCatch(caught.getRarity(), caught.getVariant(), caught.getFishSize()));
                safely("inventory full sound", () -> FullInventoryHandler.instance().onCatch());
                safely("variant pulse", dannypx.foe.handler.renderer.VariantPulse::onCatch);
                safely("big catch", () -> dannypx.foe.handler.renderer.BigCatchMoment.onCatch(caught));
                safely("quests", () -> QuestDataHandler.instance().setFish(caught));
                safely("contest", () -> ContestTrackerHandler.instance().onFishCaught(caught));
                safely("daily quests", () -> DailyQuestHandler.instance().onFishCaught(caught));
                safely("community event", () -> CommunityEventHandler.instance().onFishCaught());
                safely("mini event", () -> MiniEventHandler.instance().onFishCaught(caught));
                safely("season event", () -> SeasonEventHandler.instance().onFishCaught(caught));
                LoggerHandler._debug("Found Fish: " + foundFish.value2().getName().getString());

                if (!late) CodeExecuterHandler.runLater(Configs.handlerConfig.catchingItemsDelayCheck.get(), this::checkForCaughtItems);

                lastCaughtFish = foundFish.value2();
                lastDataFish = prevStats;
                CodeExecuterHandler.runLater(1, EventHandler.instance()::onCatch);
            }
        }
    }

    private static void safely(String what, Runnable r) {
        try {
            r.run();
        } catch (RuntimeException e) {
            LoggerHandler.error(e);
        }
    }

    private void checkForCaughtItems() {
        LoggerHandler._debug("Start finding items");
        LoggerHandler._debug("Start Time: " + System.currentTimeMillis());
        LoggerHandler._debug("Search Window: " + (Configs.handlerConfig.catchingItemsCheckWindow.get() + (System.currentTimeMillis() - startScanTime)));
        this.lastCaughtItems.clear();
        if(minecraft.player != null) {
            InventoryHandler.instance().getSnapshottedItems().stream()
                    .filter(item -> System.currentTimeMillis() - item.value1()
                            < Configs.handlerConfig.catchingItemsCheckWindow.get() + (System.currentTimeMillis() - startScanTime))
                    .toList().forEach(item -> scanItem(item.value2(), item.value3()));
        }
    }

    private void scanItem(ItemStack itemStack, int count) {
        Pair<Boolean, TagObject> validatedItem = ValidateItem.isType(itemStack);

        if(validatedItem.value1()) {
            // Store to Stats
            Pair<Boolean, PetTagObject> validatePet = ValidateItem.isPet(validatedItem.value2());
            if(validatePet.value1()) {
                // a pet you already had (moved, unequipped, its skin changed) is no new pet
                if (hadBefore(validatePet.value2())) return;
                // each pet once: it can be found both after a catch and from the server's line about it
                if (!firstTime(validatePet.value2())) return;
                // Only a pet fished up ("PET DROP!") counts; one from a contest, an event or a quest gets its own popup
                PetSourceHandler.Source source = PetSourceHandler.instance().sourceOfNewPet();
                if (source == PetSourceHandler.Source.FISHED) {
                    fished(validatePet.value2());
                } else {
                    // not (yet) a "PET DROP!": look again in two seconds. Its line can come a moment after the pet,
                    // and it wins: a pet pulled just as a quest is completed is the pulled pet, not the quest's
                    // reward. So can the reward line ("QUEST Complete [#3] ... 1x Fox Pet").
                    resolvePet(itemStack.copy(), validatePet.value2(), 0);
                }
            } else {
                // a quest's, event's, contest's or strongbox's shard that came in with the catch: counted as a reward
                String type = validatedItem.value2().getType();
                if (type != null && type.toLowerCase(java.util.Locale.ROOT).contains("shard")) {
                    count -= RewardShards.rewardPart(itemStack.getHoverName().getString(), count);
                }
                // (all of it a reward, or a stack that got smaller: nothing was caught)
                if (count <= 0) return;
                final int caught = count;
                Pair<String, Integer> prevStats = dannypx.foe.helper.Safe.get("caught item", () -> StatsDataHandler.instance().setOtherItem(validatedItem.value2(), caught), null);
                if (prevStats == null) return;
                lastCaughtItems.add(Triplet.of(validatedItem.value2(), count, prevStats));
                DailyQuestHandler.instance().onItemCaught(validatedItem.value2(), count);
            }
            LoggerHandler._debug("Found Item: " + itemStack.getHoverName().getString(), itemStack);
        }
    }

    /// A new pet whose line hasn't come yet: looked at again every 2 ticks, and told the moment it's known. Its
    /// "PET DROP!" (fished) is told at once; a contest, event or quest reward after half a second (a "PET DROP!" can
    /// come a moment after the pet, and wins: a pet pulled just as a quest is completed is the pulled pet); with
    /// neither, it's given up on after 2 seconds.
    private void resolvePet(ItemStack copy, PetTagObject pet, int ticks) {
        CodeExecuterHandler.runLater(2, () -> safely("new pet", () -> {
            int t = ticks + 2;
            PetSourceHandler.instance().notePetMenu();
            PetSourceHandler.Source s = PetSourceHandler.instance().sourceOfNewPet();
            if (s == PetSourceHandler.Source.FISHED) { fished(pet); return; }
            // a second, so an auction house purchase's line (which can come a moment after the pet) is in
            if ((s != PetSourceHandler.Source.UNKNOWN && t >= 20) || t >= 40) {
                // a pet bought on the auction house just as a reward line came is the purchase, not the reward
                // and one you just merged, moved, equipped or unequipped (a "PETS »" line or a pet menu) is yours already
                // and one that's gone again (a menu's item shown in your inventory for a moment after a click or a
                // number key, as on the auction house, before the server takes it back) never came at all
                // and a reward's pet is one its reward named (" +  Koala Pet"): any other pet that came then wasn't it
                boolean reward = s == PetSourceHandler.Source.QUEST || s == PetSourceHandler.Source.EVENT
                        || s == PetSourceHandler.Source.CONTEST || s == PetSourceHandler.Source.DAILY;
                if (!PetSourceHandler.instance().wasBought(pet.getName().getString()) && !PetSourceHandler.instance().petYouMoved()
                        && stillHave(pet)) {
                    if (!reward) RewardPets.notify(copy, pet, s);
                    else {
                        // the reward that listed it (daily missions and a mini event mission can finish together)
                        PetSourceHandler.Source from = PetSourceHandler.instance().claimListed(pet.getName().getString());
                        if (from != null) RewardPets.notify(copy, pet, from == PetSourceHandler.Source.UNKNOWN ? s : from);
                    }
                }
                return;
            }
            resolvePet(copy, pet, t);
        }));
    }

    /// Whether this pet is still in your inventory.
    private static boolean stillHave(PetTagObject pet) {
        var player = net.minecraft.client.Minecraft.getInstance().player;
        if (player == null) return false;
        java.util.UUID id;
        try { id = pet.getID(); } catch (RuntimeException e) { id = null; }
        boolean real = id != null && (id.getMostSignificantBits() != 0L || id.getLeastSignificantBits() != 0L);
        String name = pet.getName().getString();
        for (ItemStack stack : player.getInventory().getNonEquipmentItems()) {
            if (stack.isEmpty()) continue;
            var t = ValidateItem.isType(stack);
            if (!t.value1()) continue;
            var p = ValidateItem.isPet(t.value2());
            if (!p.value1()) continue;
            PetTagObject have = p.value2();
            if (real) {
                try { if (id.equals(have.getID())) return true; } catch (RuntimeException ignored) { }
            } else if (name.equals(have.getName().getString()) && Math.abs(have.getTotalPercent() - pet.getTotalPercent()) < 0.01f) {
                return true;
            }
        }
        return false;
    }

    /// The pets already handled (their ids), so none gets two lines.
    private final java.util.Set<String> handledPets = new java.util.LinkedHashSet<>();

    /// Whether this pet is new to us (and from now on it isn't).
    private boolean firstTime(PetTagObject pet) {
        String key;
        try {
            java.util.UUID id = pet.getID();
            key = id != null ? id.toString() : pet.getName().getString() + "|" + pet.getTotalPercent();
        } catch (RuntimeException e) {
            key = pet.getName().getString() + "|" + pet.getTotalPercent();
        }
        if (!handledPets.add(key)) return false;
        if (handledPets.size() > 200) handledPets.remove(handledPets.iterator().next());
        return true;
    }

    /// The server said you got a pet ("PET DROP!", or a contest, event or quest reward): the pets that came into
    /// your inventory in the last few seconds that weren't handled yet get their line and count now. So a pet is
    /// never missed when its catch wasn't found (that used to leave it without a line or a count).
    public void lookForNewPets() {
        if (minecraft.player == null) return;
        long now = System.currentTimeMillis();
        InventoryHandler.instance().getSnapshottedItems().stream()
                .filter(item -> now - item.value1() < 8_000L)
                .toList()
                .forEach(item -> {
                    Pair<Boolean, TagObject> t = ValidateItem.isType(item.value2());
                    if (t.value1() && ValidateItem.isPet(t.value2()).value1()) scanItem(item.value2(), item.value3());
                });
    }

    /// A pet fished up (its "PET DROP!" came): counted in your stats, with its PET PULLED! line.
    private void fished(PetTagObject pet) {
        PetSourceHandler.instance().used(PetSourceHandler.Source.FISHED);
        Pair<Pair<String, Integer>, Pair<String, Integer>> prevStats = StatsDataHandler.instance().setPet(pet);
        lastCaughtPet = pet;
        lastDataPet = prevStats;
    }

    private Pair<Boolean, FishTagObject> findFish() {
        FishTagObject inventoryFish = this.findFishInInventory();
        if(inventoryFish != null) return Pair.ofTrue(inventoryFish);

        FishTagObject worldFish = this.findFishInWorld();
        if(worldFish != null) return Pair.ofTrue(worldFish);

        return Pair.ofFalse(FishTagObject.empty());
    }

    private FishTagObject findFishInInventory() {
        AtomicReference<FishTagObject> foundItemStack = new AtomicReference<>();

        if(minecraft.player != null) {
            minecraft.player.getInventory().getNonEquipmentItems().forEach(itemStack -> {
                FishTagObject validatedFish = validateFish(itemStack);
                if(validatedFish != null && foundItemStack.get() == null) foundItemStack.set(validatedFish);
            });
        }
        return foundItemStack.get();
    }

    private FishTagObject findFishInWorld() {
        AtomicReference<FishTagObject> foundItemStack = new AtomicReference<>();

        if(minecraft.player != null
                && minecraft.level != null
        ) {
            ClientLevel world = minecraft.level;
            AABB searchBoundingBox = minecraft.player.getBoundingBox().inflate(10d);

            List<ItemEntity> itemEntities = world.getEntitiesOfClass(
                    ItemEntity.class,
                    searchBoundingBox,
                    itemEntity -> {
                        ItemStack itemStack = itemEntity.getItem();
                        FishTagObject validatedFish = validateFish(itemStack);
                        // never one you had before and dropped yourself
                        return validatedFish != null && CatchLedger.mayBeCatchOnGround(validatedFish.getID());
                    }
            );

            if(!itemEntities.isEmpty() && foundItemStack.get() == null) {
                foundItemStack.set(ValidateItem.isFish(itemEntities.getFirst().getItem()).value2());
            }
        }
        return foundItemStack.get();
    }

    private FishTagObject validateFish(ItemStack itemStack) {
        if(!itemStack.isEmpty()) {
            Pair<Boolean, FishTagObject> validatedFish = ValidateItem.isFish(itemStack);
            if(validatedFish.value1()
                    && validatedFish.value2().isOwn()
                    && !InventoryHandler.instance().getTrackedFish().contains(validatedFish.value2().getID())
                    && CatchLedger.mayBeCatch(validatedFish.value2().getID())
                    && sameFishName(fishNameToFind, itemStack.getHoverName().getString())
            ) {
                return validatedFish.value2();
            }
        }
        return null;
    }

    /// Whether the catch's name on screen (`shown`, with the server's badges) is this item's name (`item`): by their
    /// letters alone, either holding the other (a variant's item or title can carry "Albino" where the other
    /// doesn't, and missed the catch: no variant line, no dry streak). Package-private for tests.
    static boolean sameFishName(String shown, String item) {
        if (shown == null || item == null) return false;
        if (shown.contains(item)) return true;
        String a = letters(shown), b = letters(item);
        if (a.length() < 3 || b.length() < 3) return false;
        return a.contains(b) || b.contains(a);
    }

    /// A name's ordinary letters and spaces only (small capitals made plain), lower case, single spaces.
    static String letters(String s) {
        StringBuilder b = new StringBuilder();
        for (char c : s.toCharArray()) {
            char n = dannypx.foe.helper.TextHelper.normalLetter(c);
            if (n < 0x3000 && Character.isLetter(n)) b.append(Character.toLowerCase(n));
            else if (b.length() > 0 && b.charAt(b.length() - 1) != ' ') b.append(' ');
        }
        return b.toString().trim();
    }

    public void scanFishListener(Component title) {
        // (a title is sent to you alone; a catch summary can be anyone's near you)
        if (title.getString().length() == 1 && title.getString().charAt(0) > 0xE000 && title.getString().charAt(0) < 0xE999) SnappedFish.onCatch();
        if(scanDone
                && System.currentTimeMillis() - startScanTime > Configs.handlerConfig.catchingFishCheckWindow.get()
        ) {
            if(title.getString().length() != 1 || title.equals(Component.empty())) {
                return;
            }

            if(title.getString().charAt(0) > 0xE000 && title.getString().charAt(0) < 0xE999) {
                this.startScan();
                LoggerHandler._debug("Start finding fish [Title]");
            }
        } else if (!scanDone && title.getString().length() == 1 && title.getString().charAt(0) > 0xE000 && title.getString().charAt(0) < 0xE999) {
            // in the log, so a fish missing from the rarity counts can be traced to the catch it was
            LoggerHandler.info("catch title while the last catch was still being looked for (" + (System.currentTimeMillis() - startScanTime) + " ms in)");
        }
    }

    public void scanFishNameListener(Component subTitle) {
        if(subTitle.equals(Component.empty()) || subTitle.getString().isBlank()) {
            return;
        }

        if(subTitle.getString().charAt(0) > 0xF000 && subTitle.getString().charAt(0) < 0xF999) {
            fishNameToFind = subTitle.getString();
        }
    }

    public void scanFishListener(String fishNameToFind) {
        if(scanDone
                && System.currentTimeMillis() - startScanTime > Configs.handlerConfig.catchingFishCheckWindow.get()
        ) {
            this.scanFishNameListener(fishNameToFind);
            this.startScan();
            LoggerHandler._debug("Start finding fish [Fish Summary]");
        } else if (!scanDone && !fishNameToFind.equals(this.fishNameToFind)) {
            // another fish's catch summary while the last catch was still being looked for: in the log, so a fish
            // missing from the rarity counts can be traced to the catch it was
            LoggerHandler.info("catch summary while the last catch was still being looked for (" + (System.currentTimeMillis() - startScanTime) + " ms in)");
        }
    }

    public void scanFishNameListener(String fishNameToFind) {
        if(!fishNameToFind.isBlank()) {
            this.fishNameToFind = fishNameToFind;
        }
    }

    private void startScan() {
        startScanTime = System.currentTimeMillis();
        scanDone = false;
    }
    //endregion

    //region Dev
    /// Field, Pair<Value, Tooltip>
    protected Map<String, Pair<MutableComponent, MutableComponent>> _getFields() {
        return Map.of(
                "key", Pair.of(Component.literal("value"), Component.empty())
        );
    }
    //endregion
}
