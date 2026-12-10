package dannypx.foe.handler.fetch;

import dannypx.foe.config.Configs;
import dannypx.foe.handler.io.StatsSnapshots;
import dannypx.foe.handler.store.StatsDataHandler;
import dannypx.foe.handler.store.StatsDataHandler.Stat;
import dannypx.foe.item.FishTagObject;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.ItemStack;

import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The /collections menu holds the server's own counts: "All Fish Collection (99,107/100K)", one for each rarity
 * (Common … Mythical), Gigantic, and each variant (Albino, Melanistic, Trophy, Fabled). When it's open, the All-Time
 * stats take those (fish caught, rarities, Gigantic, variants), keeping every dry streak. Counts the mod missed (a
 * catch while it wasn't running, an import that read /stats wrong) come right this way.
 */
public final class CollectionsSync {
    private CollectionsSync() {}

    /// "(9,383/10K)": the first number is your count, exact.
    private static final Pattern COUNT = Pattern.compile("\\(([\\d,]+)\\s*/");

    private static final Map<String, String[]> WHERE = Map.ofEntries(
            Map.entry("Common", new String[]{FishTagObject.RARITY, "common"}),
            Map.entry("Rare", new String[]{FishTagObject.RARITY, "rare"}),
            Map.entry("Epic", new String[]{FishTagObject.RARITY, "epic"}),
            Map.entry("Legendary", new String[]{FishTagObject.RARITY, "legendary"}),
            Map.entry("Mythical", new String[]{FishTagObject.RARITY, "mythical"}),
            Map.entry("Gigantic", new String[]{FishTagObject.FISH_SIZE, "gigantic"}),
            Map.entry("Albino", new String[]{FishTagObject.VARIANT, "albino"}),
            Map.entry("Melanistic", new String[]{FishTagObject.VARIANT, "melanistic"}),
            Map.entry("Trophy", new String[]{FishTagObject.VARIANT, "trophy"}),
            Map.entry("Fabled", new String[]{FishTagObject.VARIANT, "fabled"}));

    private static long lastAt = 0L;

    /// The collection counts on this menu (name without " Collection" → count); empty when it isn't /collections.
    static Map<String, Integer> read(ChestMenu menu) {
        Map<String, Integer> out = new LinkedHashMap<>();
        int slots = menu.getRowCount() * 9;
        for (int i = 0; i < slots; i++) {
            ItemStack st = menu.getSlot(i).getItem();
            if (st.isEmpty()) continue;
            String name = st.getHoverName().getString().trim();
            if (!name.endsWith(" Collection")) continue;
            var lore = st.get(DataComponents.LORE);
            if (lore == null) continue;
            for (Component line : lore.lines()) {
                Matcher m = COUNT.matcher(line.getString());
                if (m.find()) {
                    try {
                        out.put(name.substring(0, name.length() - " Collection".length()), Integer.parseInt(m.group(1).replace(",", "")));
                    } catch (NumberFormatException ignored) {}
                    break;
                }
            }
        }
        return out;
    }

    /// Called a moment after a "핒" menu opens.
    public static void check(ChestMenu menu) {
        if (!Configs.hudConfig.statsFromCollections.get()) return;
        Map<String, Integer> counts = read(menu);
        Integer all = counts.get("All Fish");
        if (all == null || all <= 0) return;
        long now = System.currentTimeMillis();
        if (now - lastAt < 3_000L) return;      // a page flip, not a new look
        lastAt = now;

        java.util.Map<String, java.util.Map<String, Integer>> byCat = new LinkedHashMap<>();
        for (var e : WHERE.entrySet()) {
            Integer n = counts.get(e.getKey());
            if (n != null) byCat.computeIfAbsent(e.getValue()[0], k -> new LinkedHashMap<>()).put(e.getValue()[1], n);
        }
        StatsSnapshots.take(StatsSnapshots.BEFORE_COLLECTIONS);
        // what you typed in yourself is asked about, the rest put in (keeping every dry streak)
        List<String> changed = dannypx.foe.handler.store.StatsOverride.offer("/collections", all, byCat);
        if (changed.isEmpty()) return;

        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null) {
            String shown = String.join(", ", changed.subList(0, Math.min(4, changed.size())))
                    + (changed.size() > 4 ? " and " + (changed.size() - 4) + " more" : "");
            mc.player.displayClientMessage(dannypx.foe.helper.FoeChat.line("STATS", dannypx.foe.helper.FoeChat.AQUA)
                    .append(Component.literal("Updated from /collections: ").withStyle(ChatFormatting.GREEN))
                    .append(Component.literal(shown).withStyle(ChatFormatting.GRAY)), false);
        }
    }
}
