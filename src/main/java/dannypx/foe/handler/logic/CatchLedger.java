package dannypx.foe.handler.logic;

import dannypx.foe.item.FishTagObject;
import dannypx.foe.item.ValidateItem;
import dannypx.foe.type.tuple.Pair;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.world.item.ItemStack;

import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Every fish you catch counted once, and only once. Each fish item carries its own id: a fish is counted when its id
 * is first claimed, and never again (an instance switch, a second catch title, a summary that comes late).
 *
 * A catch is normally found from its title or catch summary. If those never reach FOE+, the fish still comes into
 * your inventory: a fish of yours that turns up while you're fishing (your bobber out or just reeled in), with no
 * chest, vault, shop or trade menu open, and that hasn't been counted a few seconds later, is counted then. With your
 * inventory full a catch drops on the ground at your feet: a fish of yours that turns up there just after you reeled
 * in counts the same way (and never again when you pick it up). A fish that comes in any other way (a vault, a trade, your inventory being sent again after a teleport) is yours already
 * and never counted.
 */
public final class CatchLedger {
    private CatchLedger() {}

    /// The fish counted this game (their ids).
    private static final Set<UUID> counted = new LinkedHashSet<>();
    /// Every fish of yours seen in your inventory: one seen before is never a new catch.
    private static final Set<UUID> seen = new HashSet<>();
    /// Every fish of yours seen lying on the ground near you.
    private static final Set<UUID> seenOnGround = new HashSet<>();
    /// New fish that came in while you were fishing and aren't counted yet: when each came, and a copy of it.
    private static final Map<UUID, Pair<Long, ItemStack>> waiting = new LinkedHashMap<>();

    /// How long a new fish waits for its title or catch summary before it's counted from your inventory.
    static final long WAIT_MS = 2_500L;
    /// A fish that comes in this long after your bobber was last out is from fishing.
    static final long BOBBER_MS = 6_000L;
    /// After a chest, vault, shop or trade menu closes, fish coming in are from it for this long.
    static final long MENU_MS = 2_000L;
    /// After joining (or an instance switch) your inventory is sent again: nothing coming in is a catch for this long.
    static final long JOIN_MS = 10_000L;

    private static long bobberAt = 0L, menuAt = 0L, joinedAt = 0L, reeledAt = 0L;
    private static boolean hadBobber = false;
    /// With your inventory full a catch drops at your feet: a fish of yours that turns up on the ground this long
    /// after you reeled in, with no free slot, is that catch.
    static final long GROUND_MS = 4_000L;
    /// How many fish of yours were in your inventory at the last look (-1: not looked yet).
    private static int lastFishCount = -1;
    private static int ticks = 0;

    /// Whether this fish has been counted already.
    public static synchronized boolean isCounted(UUID id) {
        return id != null && counted.contains(id);
    }

    /// Whether this fish could still be counted for a catch whose title or summary came: any fish not counted yet
    /// (which fish were yours before is kept by InventoryHandler's tracked fish, as it always was).
    public static synchronized boolean mayBeCatch(UUID id) {
        return id == null || !counted.contains(id);
    }

    /// Whether a fish of yours lying on the ground could be this catch: not counted, and not one you had before (one
    /// you dropped yourself).
    public static synchronized boolean mayBeCatchOnGround(UUID id) {
        return id == null || (!counted.contains(id) && !seen.contains(id));
    }

    /// Claims this fish for a catch: true the first time, false if it was counted already.
    public static synchronized boolean claim(UUID id) {
        if (id == null) return true;
        waiting.remove(id);
        seen.add(id);
        if (!counted.add(id)) return false;
        if (counted.size() > 20_000) {
            Iterator<UUID> it = counted.iterator();
            it.next();
            it.remove();
        }
        return true;
    }

    /// Joined the server or switched instance: your inventory is about to be sent again.
    public static synchronized void onJoin() {
        joinedAt = System.currentTimeMillis();
        waiting.clear();
        lastFishCount = -1;
    }

    public static void tick(Minecraft mc) {
        if (mc.player == null) return;
        long now = System.currentTimeMillis();
        if (mc.player.fishing != null) bobberAt = now;
        else if (hadBobber) reeledAt = now;
        hadBobber = mc.player.fishing != null;
        if (mc.gui.screen() instanceof AbstractContainerScreen<?> && !(mc.gui.screen() instanceof InventoryScreen)
                && !(mc.gui.screen() instanceof CreativeModeInventoryScreen)) menuAt = now;
        if (++ticks % 4 != 0) return;

        boolean fromFishing = now - bobberAt <= BOBBER_MS && now - menuAt > MENU_MS && now - joinedAt > JOIN_MS;
        synchronized (CatchLedger.class) {
            int fishNow = 0;
            java.util.List<Pair<UUID, ItemStack>> fresh = new java.util.ArrayList<>();
            for (ItemStack stack : mc.player.getInventory().getNonEquipmentItems()) {
                if (stack.isEmpty()) continue;
                Pair<Boolean, FishTagObject> fish = ValidateItem.isFish(stack);
                if (!fish.value1() || !fish.value2().isOwn()) continue;
                fishNow++;
                UUID id;
                try { id = fish.value2().getID(); } catch (RuntimeException e) { id = null; }
                if (id == null || !seen.add(id)) continue;
                // counted already, or picked up from the ground (where it would have been counted if it was a catch)
                if (counted.contains(id) || seenOnGround.contains(id)) continue;
                fresh.add(Pair.of(id, stack.copy()));
            }
            // only fish that came in: as many as your fish went up by (a fish the server swapped for another in the
            // same slot is no catch)
            int cameIn = lastFishCount < 0 ? 0 : fishNow - lastFishCount;
            lastFishCount = fishNow;
            if (fromFishing) for (int i = 0; i < Math.min(cameIn, fresh.size()); i++) waiting.put(fresh.get(i).value1(), Pair.of(now, fresh.get(i).value2()));

            // your inventory full: the catch drops on the ground by you
            boolean full = mc.player.getInventory().getFreeSlot() == -1;
            if (mc.level != null) {
                for (net.minecraft.world.entity.item.ItemEntity item : mc.level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,
                        mc.player.getBoundingBox().inflate(12d))) {
                    ItemStack stack = item.getItem();
                    if (stack.isEmpty()) continue;
                    Pair<Boolean, FishTagObject> fish = ValidateItem.isFish(stack);
                    if (!fish.value1() || !fish.value2().isOwn()) continue;
                    UUID id;
                    try { id = fish.value2().getID(); } catch (RuntimeException e) { id = null; }
                    if (id == null || seen.contains(id) || !seenOnGround.add(id)) continue;
                    if (counted.contains(id)) continue;
                    if (full && now - reeledAt <= GROUND_MS && now - menuAt > MENU_MS && now - joinedAt > JOIN_MS)
                        waiting.put(id, Pair.of(now, stack.copy()));
                }
            }
            if (seen.size() > 50_000) seen.clear();
            if (seenOnGround.size() > 50_000) seenOnGround.clear();
        }

        // a new fish whose title and summary never came: counted from your inventory
        Iterator<Map.Entry<UUID, Pair<Long, ItemStack>>> it;
        java.util.List<ItemStack> due = new java.util.ArrayList<>();
        synchronized (CatchLedger.class) {
            it = waiting.entrySet().iterator();
            while (it.hasNext()) {
                Map.Entry<UUID, Pair<Long, ItemStack>> e = it.next();
                if (counted.contains(e.getKey())) { it.remove(); continue; }
                if (now - e.getValue().value1() < WAIT_MS) continue;
                // still being looked for from its title or summary: give that a moment longer
                if (!CatchingHandler.instance().isScanDone() && now - e.getValue().value1() < WAIT_MS * 3) continue;
                it.remove();
                due.add(e.getValue().value2());
            }
        }
        for (ItemStack stack : due) {
            Pair<Boolean, FishTagObject> fish = ValidateItem.isFish(stack);
            if (fish.value1()) CatchingHandler.instance().countFromInventory(fish.value2());
        }
    }
}
