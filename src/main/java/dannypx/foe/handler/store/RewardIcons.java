package dannypx.foe.handler.store;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.reflect.TypeToken;
import dannypx.foe.FishOnMCExtras;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * The pictures of what contests give you (a Standard Bait Package, say), for the contest pages: learnt from your
 * inventory and any open menu when one of those items is there (config/fishonmcextras/reward_icons.json). Only items a
 * contest of yours has given are kept, one picture each.
 */
public final class RewardIcons {
    private RewardIcons() {}

    private static final Gson GSON = new Gson();
    private static Map<String, JsonElement> saved;
    private static final Map<String, ItemStack> stacks = new HashMap<>();
    private static final Map<String, Long> missAt = new HashMap<>();
    private static Set<String> wanted;
    private static long wantedAt;
    private static int ticks;

    private static Path file() {
        return FabricLoader.getInstance().getConfigDir().resolve(FishOnMCExtras.MOD_ID).resolve("reward_icons.json");
    }

    static String key(String name) {
        return name == null ? "" : net.minecraft.ChatFormatting.stripFormatting(name).toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", " ").trim();
    }

    private static synchronized Map<String, JsonElement> saved() {
        if (saved == null) {
            saved = new HashMap<>();
            try {
                if (Files.exists(file())) {
                    Map<String, JsonElement> r = GSON.fromJson(Files.readString(file()), new TypeToken<Map<String, JsonElement>>() {}.getType());
                    if (r != null) saved.putAll(r);
                }
            } catch (Exception ignored) {
            }
        }
        return saved;
    }

    /// The items your contests have given (refreshed now and then).
    private static Set<String> wanted() {
        long now = System.currentTimeMillis();
        if (wanted == null || now - wantedAt > 60_000L) {
            Set<String> w = new HashSet<>();
            for (var c : History.contests()) if (c.items != null) for (String n : c.items.keySet()) if (!n.endsWith(" Pet")) w.add(key(n));
            wanted = w;
            wantedAt = now;
        }
        return wanted;
    }

    /// Every two seconds: a contest reward in your inventory or an open menu that has no picture yet gets one.
    public static void tick(Minecraft mc) {
        if (mc.player == null || ++ticks % 40 != 0) return;
        Set<String> w = wanted();
        if (w.isEmpty()) return;
        for (int i = 0; i < mc.player.getInventory().getContainerSize(); i++) learn(mc.player.getInventory().getItem(i), w);
        if (mc.player.containerMenu != null && mc.player.containerMenu != mc.player.inventoryMenu)
            for (Slot slot : mc.player.containerMenu.slots) learn(slot.getItem(), w);
    }

    private static void learn(ItemStack st, Set<String> w) {
        if (st == null || st.isEmpty()) return;
        String k = key(st.getHoverName().getString());
        if (!w.contains(k) || saved().containsKey(k)) return;
        JsonElement json = dannypx.foe.helper.ItemIcons.encode(dannypx.foe.helper.ItemIcons.pictureOf(st));
        if (json == null) return;
        String out;
        synchronized (RewardIcons.class) {
            saved().put(k, json);
            out = GSON.toJson(saved());
        }
        try {
            Files.createDirectories(file().getParent());
            dannypx.foe.helper.WholeFile.write(file(), out);
        } catch (Exception ignored) {
        }
    }

    /// A reward's picture: a shard or cryptid item as the server draws it, else one learnt here; null when unknown.
    public static synchronized ItemStack picture(String name) {
        String k = key(name);
        ItemStack s = stacks.get(k);
        if (s != null) return s.isEmpty() ? null : s;
        Long missed = missAt.get(k);
        if (missed != null && System.currentTimeMillis() - missed < 10_000L) return null;
        ItemStack found = ItemStack.EMPTY;
        // a bait package: the server pack's own picture of it
        ItemStack pack = dannypx.foe.helper.Safe.get("reward package picture", () -> dannypx.foe.screens.PricePage.packageNamed(name), null);
        if (pack != null && !pack.isEmpty()) { stacks.put(k, pack); return pack; }
        var item = ItemPrices.of(name);
        if (item != null) found = dannypx.foe.helper.Safe.get("reward picture", () -> ItemPrices.picture(item), ItemStack.EMPTY);
        if ((found == null || found.isEmpty()) && saved().containsKey(k)) {
            ItemStack d = dannypx.foe.helper.Safe.get("reward picture", () -> dannypx.foe.helper.ItemIcons.decode(saved().get(k)), null);
            if (d != null) found = d;
        }
        if (found == null) found = ItemStack.EMPTY;
        // not known yet: asked again in a while (once it may have been seen), not every frame
        if (!found.isEmpty()) stacks.put(k, found);
        else {
            Long tried = missAt.get(k);
            long now = System.currentTimeMillis();
            if (tried != null && now - tried < 10_000L) return null;
            missAt.put(k, now);
        }
        return found.isEmpty() ? null : found;
    }
}
