package dannypx.foe.helper;

import dannypx.foe.handler.fetch.BossEventHandler;
import dannypx.foe.item.FishingRodTagObject;
import dannypx.foe.item.TagObject;
import dannypx.foe.item.ValidateItem;
import net.minecraft.client.Minecraft;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Your size bonus right now: the size bonuses on your gear (the lure or bait on your rod, the rod, your armour),
 * added together as the game does ("any size bonuses from lures, armor rolls, or location rolls are added together",
 * wiki). A bonus under "While fishing Nile River" (or "Freshwater", or a climate) counts only there.
 */
public final class SizeBonus {
    private SizeBonus() {}

    /// "Sizes +1%", "Size: +2.5%", "+3% Size", "+3% Sizes".
    static final Pattern AFTER = Pattern.compile("(?i)\\bsizes?\\b\\s*:?\\s*([+-]\\s*\\d+(?:\\.\\d+)?)\\s*%");
    static final Pattern BEFORE = Pattern.compile("(?i)([+-]\\s*\\d+(?:\\.\\d+)?)\\s*%\\s*sizes?\\b");
    static final Pattern WHILE = Pattern.compile("(?i)^\\s*while fishing(?: in| at)?\\s+(.+?)\\s*:?\\s*$");

    /// The size bonus in percent from these lore lines, at a place described by `here` (its name, climate and water,
    /// in lower case). Package-private for tests.
    static float fromLore(List<String> lines, List<String> here) {
        float total = 0f;
        String when = null;
        for (String raw : lines) {
            String line = raw == null ? "" : raw.replaceAll("[\\uE000-\\uF8FF]", "").trim();
            if (line.isEmpty()) { when = null; continue; }
            Matcher w = WHILE.matcher(line);
            if (w.find()) { when = w.group(1).toLowerCase(Locale.ROOT); continue; }
            Matcher m = AFTER.matcher(line);
            if (!m.find()) {
                m = BEFORE.matcher(line);
                if (!m.find()) continue;
            }
            if (when != null && !applies(when, here)) continue;
            try {
                total += Float.parseFloat(m.group(1).replace(" ", ""));
            } catch (NumberFormatException ignored) {
                // not a number after all
            }
        }
        return total;
    }

    private static boolean applies(String when, List<String> here) {
        for (String h : here) if (!h.isEmpty() && (when.contains(h) || h.contains(when))) return true;
        return false;
    }

    /// The server's own size bonus (from its catch summary), remembered for the gear and place it was for. With
    /// Retro Titles on the server sends no summary, and FOE+'s count from your gear can't see every bonus (a lure's
    /// size, a location roll): the last one the server gave for this same gear and place is the real one.
    private static final java.util.Map<String, Float> SEEN = new java.util.HashMap<>();
    private static boolean loaded = false;

    private static java.nio.file.Path file() {
        return net.fabricmc.loader.api.FabricLoader.getInstance().getConfigDir().resolve("fishonmcextras").resolve("size_bonus.properties");
    }

    private static void load() {
        if (loaded) return;
        loaded = true;
        try {
            java.nio.file.Path f = file();
            if (!java.nio.file.Files.exists(f)) return;
            java.util.Properties pr = new java.util.Properties();
            try (var in = java.nio.file.Files.newBufferedReader(f)) { pr.load(in); }
            for (String k : pr.stringPropertyNames()) {
                try { SEEN.put(k, Float.parseFloat(pr.getProperty(k))); } catch (NumberFormatException ignored) { }
            }
        } catch (Exception ignored) {
            // nothing remembered
        }
    }

    /// The server said this catch's size bonus: remember it for the gear and place you have now.
    public static void serverSaid(float bonus) {
        load();
        String key = gearKey();
        if (key == null) return;
        Float old = SEEN.put(key, bonus);
        if (old != null && old == bonus) return;
        if (SEEN.size() > 200) SEEN.clear();
        try {
            java.util.Properties pr = new java.util.Properties();
            for (var e : SEEN.entrySet()) pr.setProperty(e.getKey(), String.valueOf(e.getValue()));
            java.nio.file.Files.createDirectories(file().getParent());
            try (var out = java.nio.file.Files.newBufferedWriter(file())) { pr.store(out, "FOE+: the server's size bonus per gear and place"); }
        } catch (Exception ignored) {
            // kept for this session only
        }
    }

    /// The server's size bonus for the gear and place you have now, if it has said one; else null.
    public static Float remembered() {
        load();
        String key = gearKey();
        return key == null ? null : SEEN.get(key);
    }

    /// Your rod, the lure or bait on it, your armour and where you are, as one key.
    private static String gearKey() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return null;
        StringBuilder b = new StringBuilder(BossEventHandler.instance().getLocation().getString().trim());
        List<ItemStack> gear = gear(mc);
        for (ItemStack st : gear) {
            b.append('|');
            if (st == null || st.isEmpty()) continue;
            b.append(st.getHoverName().getString());
            ItemLore lore = st.get(DataComponents.LORE);
            if (lore != null) for (Component c : lore.lines()) b.append('/').append(c.getString());
        }
        return Integer.toHexString(b.toString().hashCode()) + Integer.toHexString(b.reverse().toString().hashCode());
    }

    private static List<ItemStack> gear(Minecraft mc) {
        List<ItemStack> gear = new ArrayList<>();
        ItemStack rod = mc.player.getMainHandItem();
        gear.add(rod);
        try {
            var validated = ValidateItem.isFishingRod(rod);
            if (validated.value1() && validated.value2() != null) {
                FishingRodTagObject r = validated.value2();
                for (TagObject bait : r.getActiveBait()) gear.add(bait.getItemStack());
            }
        } catch (RuntimeException ignored) {
            // not a rod FOE+ knows
        }
        for (EquipmentSlot slot : new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
            gear.add(mc.player.getItemBySlot(slot));
        }
        return gear;
    }

    /// Your size bonus now (in percent), from the gear you have on.
    public static float current() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return 0f;
        List<String> here = new ArrayList<>();
        FoeLocations.Location place = FoeLocations.fromName(BossEventHandler.instance().getLocation().getString());
        if (place != null) {
            here.add(FoeLocations.displayName(place).toLowerCase(Locale.ROOT));
            here.add(place.climate.name.toLowerCase(Locale.ROOT));
            for (RodWater.Water water : RodWater.at(place)) here.add(water.label.toLowerCase(Locale.ROOT));
        }
        List<ItemStack> gear = new ArrayList<>();
        ItemStack rod = mc.player.getMainHandItem();
        gear.add(rod);
        try {
            var validated = ValidateItem.isFishingRod(rod);
            if (validated.value1() && validated.value2() != null) {
                FishingRodTagObject r = validated.value2();
                for (TagObject bait : r.getActiveBait()) gear.add(bait.getItemStack());
            }
        } catch (RuntimeException ignored) {
            // not a rod FOE+ knows
        }
        for (EquipmentSlot slot : new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
            gear.add(mc.player.getItemBySlot(slot));
        }
        float total = 0f;
        for (ItemStack stack : gear) {
            if (stack == null || stack.isEmpty()) continue;
            ItemLore lore = stack.get(DataComponents.LORE);
            if (lore == null) continue;
            List<String> lines = new ArrayList<>();
            for (Component c : lore.lines()) lines.add(c.getString());
            total += fromLore(lines, here);
        }
        return total;
    }
}
