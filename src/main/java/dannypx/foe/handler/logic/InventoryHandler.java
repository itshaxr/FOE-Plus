package dannypx.foe.handler.logic;

import dannypx.foe.config.Configs;
import dannypx.foe.handler.Handler;
import dannypx.foe.handler.fetch.NetworkHandler;
import dannypx.foe.handler.store.ProfileDataHandler;
import dannypx.foe.helper.ItemStackHelper;
import dannypx.foe.helper.TextHelper;
import dannypx.foe.item.*;
import dannypx.foe.type.tuple.Pair;
import dannypx.foe.type.tuple.Triplet;
import dannypx.foe.type.placeholder.PlaceholderValue;
import dannypx.foe.type.placeholder.StringValue;
import dannypx.foe.type.placeholder.ComponentValue;
import org.jetbrains.annotations.Nullable;

import java.util.*;
import java.util.regex.Pattern;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;

public class InventoryHandler extends Handler {
    private static InventoryHandler INSTANCE = new InventoryHandler();

    public static InventoryHandler instance() {
        if (INSTANCE == null) {
            INSTANCE = new InventoryHandler();
        }
        return INSTANCE;
    }

    //region Fields
    /// The fish you have, by their ids: a set, so checking a catch against them stays quick however many there are.
    private final java.util.Set<UUID> trackedFish = new java.util.LinkedHashSet<>();
    private NonNullList<ItemStack> snapshotInventory = NonNullList.createWithCapacity(0);
    private List<Triplet<Long, ItemStack, Integer>> snapshottedItems = new ArrayList<>();
    private List<Triplet<Long, ItemStack, Integer>> snapshottedRemovedItems = new ArrayList<>();
    private FishingRodTagObject currentFishingRod = FishingRodTagObject.empty();
    private PetTagObject currentPet = PetTagObject.empty();

    private boolean currentlyLoading = false;

    private int currentEmptySlots = 27;

    public java.util.Set<UUID> getTrackedFish() {
        return trackedFish;
    }

    public NonNullList<ItemStack> getSnapshotInventory() {
        return snapshotInventory.isEmpty() ? NonNullList.createWithCapacity(0) : snapshotInventory;
    }

    public List<Triplet<Long, ItemStack, Integer>> getSnapshottedItems() {
        return snapshottedItems;
    }

    public List<ItemStack> getSnapshottedItemstacks() {
        return this.snapshottedItems.stream().map(Triplet::value2).toList();
    }

    protected void setCurrentFishingRod(FishingRodTagObject currentFishingRod) {
        this.currentFishingRod = currentFishingRod;
    }

    public FishingRodTagObject getCurrentFishingRod() {
        return this.currentFishingRod;
    }

    protected  void setCurrentPet(PetTagObject currentPet) {
        this.currentPet = currentPet;
    }

    public PetTagObject getCurrentPet() {
        return this.currentPet;
    }

    public boolean hasPet() {
        return this.currentPet.getItemStack() != ItemStack.EMPTY;
    }

    public int getCurrentEmptySlots() {
        return currentEmptySlots;
    }
    //endregion

    //region Methods
    public void tick() {
        if(minecraft.player != null) {
            this.tickInventory();
            this.snapshotFishingRod();
            this.snapshotPet();
            this.snapshotEmptySlots();
            this.checkSnapshottedItems();
        }
    }

    private void tickInventory() {
        if(!snapshotInventory.isEmpty()) {
            NonNullList<ItemStack> oldInventory = snapshotInventory;
            NonNullList<ItemStack> newInventory = minecraft.player.getInventory().getNonEquipmentItems();

            for(int i = 0; i < newInventory.size(); i++) {
                ItemStack oldStack = oldInventory.get(i);
                ItemStack newStack = newInventory.get(i);

                // New item in slot
                if ((oldStack.isEmpty() && !newStack.isEmpty())
                        || (newStack.isEmpty() && !oldStack.isEmpty())
                ) {
                    this.snapshotInventory();
                    int finalI = i;
                    if(!newStack.isEmpty() &&
                            snapshottedRemovedItems.stream()
                                    .noneMatch(
                                            removedItem -> removedItem.value3() == finalI
                                            && ItemStack.isSameItemSameComponents(removedItem.value2(), newStack)
                                    )
                    ) this.addToSnapshotItems(newStack, newStack.getCount());
                    if(newStack.isEmpty()) this.addToRemovedSnapshotItems(oldStack, i);
                }

                // Same item, stack size changed
                if (!newStack.isEmpty()
                        && !oldStack.isEmpty()
                        && oldStack.getCount() != newStack.getCount()) {
                    this.snapshotInventory();
                    this.addToSnapshotItems(newStack, newStack.getCount() - oldStack.getCount());
                }
            }
        } else {
            if(!currentlyLoading) {
                currentlyLoading = true;
                CodeExecuterHandler.runLater(100, this::snapshotInventory);
            }
        }
    }

    public void onLeave() {
        this.reset();
    }

    public void reset() {
        this.currentlyLoading = false;
        this.snapshotInventory.clear();
        this.snapshottedItems.clear();
        this.snapshottedRemovedItems.clear();
    }

    /// How long a new item is remembered: longer than the longest window the catch and quest
    /// checks look back (catching cooldown up to 60 s plus the check window up to 1 s).
    private static final long KEEP_NEW_ITEMS_MS = 90_000L;

    /// Forgets old entries. This used to compare the wrong way round ("newer than the future"),
    /// so nothing was ever removed: every item that entered or left the inventory stayed in
    /// memory for the whole session, and each inventory change compared against all of them,
    /// which slowed the game down over time and could run it out of memory.
    private void checkSnapshottedItems() {
        long now = System.currentTimeMillis();
        long removedWindow = 60L + Math.max(0, Math.min(NetworkHandler.instance().getPing(), 2000));
        snapshottedItems.removeIf(item -> now - item.value1() > KEEP_NEW_ITEMS_MS);
        snapshottedRemovedItems.removeIf(item -> now - item.value1() > removedWindow);
    }

    private static boolean petLookQueued = false;

    private void addToSnapshotItems(ItemStack newStack, int count) {
        LoggerHandler._debug("Snapshotted Item: " + newStack.getHoverName().getString() + " at " + System.currentTimeMillis());
        snapshottedItems.add(Triplet.of(System.currentTimeMillis(), newStack, count));
        // a new pet: looked at straight away (its line comes the moment its "PET DROP!" or reward line is in), not
        // only after the catch's own check
        boolean pet = dannypx.foe.helper.Safe.get("new pet check", () -> {
            var t = dannypx.foe.item.ValidateItem.isType(newStack);
            return t.value1() && dannypx.foe.item.ValidateItem.isPet(t.value2()).value1();
        }, false);
        // a pet taken out of your vault or a chest, or got in a trade, is yours already: never a new pet
        if (pet && dannypx.foe.helper.Safe.get("pet from storage", dannypx.foe.handler.renderer.ContainerBoxes::storageOpen, false)) {
            CatchingHandler.instance().markOwned(newStack);
            return;
        }
        // looked at straight away only when the server has just said you got one (its "PET DROP!" or reward line)
        if (pet && !petLookQueued && PetSourceHandler.instance().sourceOfNewPet() != PetSourceHandler.Source.UNKNOWN) {
            // one look for however many pets came in this tick
            petLookQueued = true;
            CodeExecuterHandler.runLater(1, () -> {
                petLookQueued = false;
                dannypx.foe.helper.Safe.run("new pet", () -> CatchingHandler.instance().lookForNewPets());
            });
        }
    }

    private void addToRemovedSnapshotItems(ItemStack oldStack, int slot) {
        snapshottedRemovedItems.add(Triplet.of(System.currentTimeMillis(), oldStack, slot));
    }

    private void snapshotEmptySlots() {
        int empty = 0;

        for (ItemStack stack : minecraft.player.getInventory().getNonEquipmentItems()) {
            if (stack.isEmpty()) {
                empty++;
            }
        }

        if(currentEmptySlots != empty) {
            currentEmptySlots = empty;
            NotifierHandler.instance().notifyEmptySlots(currentEmptySlots);

            //Event Trigger
            if(currentEmptySlots <= Configs.hudConfig.showNotificationAtEmptySlots.get()) {
                if(currentEmptySlots == 0) {
                    EventHandler.instance().onFullInventory();
                } else {
                    EventHandler.instance().onNearFullInventory();
                }
            }
        }
    }

    private void snapshotPet() {
        if(ProfileDataHandler.instance().getProfileData().activePetSlot != -1) {
            ItemStack pet = minecraft.player.getInventory().getNonEquipmentItems().get(ProfileDataHandler.instance().getProfileData().activePetSlot);
            if(!pet.isEmpty() && !ItemStack.isSameItemSameComponents(currentPet.getItemStack(), pet)) {
                Pair<Boolean, @Nullable PetTagObject> validatedPet = ValidateItem.isPet(pet);
                if(validatedPet.value1()) {
                    // the same pet (same id) going from below level 100 to 100: its sound
                    PetTagObject was = currentPet, now = validatedPet.value2();
                    try {
                        if (was.getItemStack() != ItemStack.EMPTY && was.getID() != null && was.getID().equals(now.getID())
                                && was.getName().getString().equals(now.getName().getString())
                                && was.getLevel() > 0 && was.getLevel() < 100 && now.getLevel() >= 100)
                            dannypx.foe.handler.store.NotifySounds.play("pet_level_100");
                    } catch (RuntimeException ignored) {
                        // no id on one of them: nothing to compare
                    }
                    this.setCurrentPet(now);
                }
            }
        } else if(ProfileDataHandler.instance().getProfileData().activePetSlot == -1
                && currentPet.getItemStack() != ItemStack.EMPTY
        ) {
            currentPet = PetTagObject.empty();
        }
    }

    private void snapshotFishingRod() {
        ItemStack fishingRod = minecraft.player.getInventory().getNonEquipmentItems().getFirst();
        if(!fishingRod.isEmpty() && !ItemStack.isSameItemSameComponents(currentFishingRod.getItemStack(), fishingRod)) {
            Pair<Boolean, @Nullable FishingRodTagObject> validatedFishingRod = ValidateItem.isFishingRod(fishingRod);
            if(validatedFishingRod.value1()) {
                this.setCurrentFishingRod(validatedFishingRod.value2());
            }
        }
    }

    public void trackFishOffSide() {
        if(minecraft.player != null
                && CatchingHandler.instance().isScanDone()
        ) {
            this.trackAllFish();
        }
    }

    public void snapshotInventory() {
        if(minecraft.player != null) {
            snapshotInventory = ItemStackHelper.deepCopy(
                    minecraft.player.getInventory().getNonEquipmentItems(),
                    ItemStack.EMPTY,
                    stack -> stack.isEmpty() ? ItemStack.EMPTY : stack.copy()
            );
        }
    }

    public void addToTrackedFish(UUID uuid) {
        trackedFish.add(uuid);
    }

    public boolean trackAllFish() {
        if(minecraft.player != null) {
            trackedFish.clear();
            minecraft.player.getInventory().getNonEquipmentItems().forEach(itemStack -> {
                Pair<Boolean, FishTagObject> validatedItem = ValidateItem.isFish(itemStack);
                if(validatedItem.value1() && validatedItem.value2().isOwn()) {
                    this.addToTrackedFish(validatedItem.value2().getID());
                }
            });
            LoggerHandler._debug("Tracked Fish: " + trackedFish.size());
            return true;
        }
        return false;
    }

    public TagObject getCurrentHeldItem() {
        if(minecraft.player != null) {
            ItemStack heldItem = minecraft.player.getMainHandItem();
            Pair<Boolean, TagObject> validatedItem = ValidateItem.isServerItem(heldItem, true);
            if(validatedItem.value1()) {
                return validatedItem.value2();
            }
        }
        return TagObject.empty();
    }
    //endregion

    //region Dev
    /// Field, Pair<Value, Tooltip>
    protected Map<String, Pair<MutableComponent, MutableComponent>> _getFields() {
        return Map.of(
                "trackedFish", Pair.of(Component.literal("[trackedFish]"), TextHelper.literal(new ArrayList<>(getTrackedFish()))),
                "snapshotInventory", Pair.of(Component.literal("[snapshotInventory]"), TextHelper.literal(
                        ItemStackHelper.itemStackListToJson(getSnapshotInventory())
                )),
                "currentFishingRod", Pair.of(Component.literal("[currentFishingRod]"), TextHelper.literal(getCurrentFishingRod().getItemStack())),
                "currentPet", Pair.of(Component.literal("[currentPet]"), TextHelper.literal(getCurrentPet().getItemStack())),
                "currentHeldItem", Pair.of(Component.literal("[currentHeldItem]"), TextHelper.literal(getCurrentHeldItem())),
                "snapshottedItems", Pair.of(Component.literal("[snapshottedItems]"), TextHelper.literal(getSnapshottedItemstacks()))
        );
    }
    //endregion
}
