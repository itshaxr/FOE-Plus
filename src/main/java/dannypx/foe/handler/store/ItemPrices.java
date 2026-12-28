package dannypx.foe.handler.store;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import dannypx.foe.FishOnMCExtras;
import dannypx.foe.handler.logic.LoggerHandler;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.core.HolderLookup;
import net.minecraft.resources.RegistryOps;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * The items priced in Bait & Item Prices besides baits: climate and variant shards, amulets and the cryptids' items. None has a set
 * price: yours, kept with the bait prices ({@link BaitPriceOverrides}). Their pictures are the server's own items,
 * learned from your inventory and menus as you come across them (config/fishonmcextras/item_pictures.json).
 */
public final class ItemPrices {
    private ItemPrices() {}

    public enum Kind { SHARD, VARIANT_SHARD, AMULET, CRYPTID }

    public record Item(String name, Kind kind, int color) {}

    /// Every one, in the order the list shows them.
    public static final List<Item> ALL = build();

    private static List<Item> build() {
        List<Item> out = new ArrayList<>();
        for (var c : dannypx.foe.helper.FoeLocations.Climate.values()) out.add(new Item(c.name + " Shard", Kind.SHARD, c.colour()));
        // the variant shards (from albino, melanistic, trophy and fabled fish)
        out.add(new Item("Albino Shard", Kind.VARIANT_SHARD, 0xF2F2F2));
        out.add(new Item("Melanistic Shard", Kind.VARIANT_SHARD, 0x8A8AA0));
        out.add(new Item("Trophy Shard", Kind.VARIANT_SHARD, 0xFFC93C));
        out.add(new Item("Fabled Shard", Kind.VARIANT_SHARD, 0xFC3E35));
        int gold = 0xF2C230;
        for (String a : List.of("Wade's Amulet", "Prospecting Amulet", "Midas Amulet", "Onyx Amulet", "Ivory Amulet", "Fabled Amulet",
                "Bigfoot's Amulet", "Bigfoot's Necklace", "Moon Amulet", "Cryptid Amulet", "Titan's Graceful Necklace"))
            out.add(new Item(a, Kind.AMULET, gold));
        out.add(new Item("Bigfoot Tooth", Kind.CRYPTID, 0xE09A5B));
        out.add(new Item("Bigfoot Fur", Kind.CRYPTID, 0xE09A5B));
        out.add(new Item("Titan's Fang", Kind.CRYPTID, 0x7CD67C));
        out.add(new Item("Rougarou Blood", Kind.CRYPTID, 0xB7A2EC));
        out.add(new Item("Rougarou Claw", Kind.CRYPTID, 0xB7A2EC));
        out.add(new Item("Wizard's Vile Concoction", Kind.CRYPTID, 0xD6A2EC));
        out.add(new Item("Wizard's Purifying Essence", Kind.CRYPTID, 0xD6A2EC));
        out.add(new Item("Wizard's Blessed Infusion", Kind.CRYPTID, 0xD6A2EC));
        out.add(new Item("Wizard's Sickly Infusion", Kind.CRYPTID, 0xD6A2EC));
        out.add(new Item("Silver Scale", Kind.CRYPTID, 0x7FC4F0));
        return List.copyOf(out);
    }

    /// Package-private for tests: a name as matched ("Bigfoot Amulet" and "Bigfoot's Amulet" are the same one).
    static String key(String name) {
        if (name == null) return "";
        String t = ChatFormatting.stripFormatting(name);
        if (t == null) return "";
        // "Wizard's Vile Concoction" may be just "Vile Concoction" on the item: the same one
        return t.replaceAll("[\\uE000-\\uF8FF\\uAC00-\\uD7AF]", " ").toLowerCase(Locale.ROOT)
                .replace("'s ", " ").replaceAll("[^a-z0-9]+", " ").trim().replaceFirst("^wizard ", "");
    }

    /// The item a name is, or null.
    public static Item of(String name) {
        String k = key(name);
        if (k.isEmpty()) return null;
        for (Item i : ALL) if (key(i.name()).equals(k)) return i;
        return null;
    }

    /// The prices they start with (the rest have none until you put one in).
    static final Map<String, Long> DEFAULTS = Map.of("Subtropical Shard", 5_000L);

    /// What one starts at (null: no price until you put one in).
    public static Long startPrice(Item item) {
        return item == null ? null : DEFAULTS.get(item.name());
    }

    /// Your price for one (or what it starts at), or null when it has none.
    public static Long price(Item item) {
        if (item == null) return null;
        Long own = BaitPriceOverrides.get(item.name());
        return own != null ? own : startPrice(item);
    }

    /// What a stack is worth at your prices: a shard, an amulet, a cryptid item or a chummer. -1 when it isn't one of
    /// these or has no price.
    public static long stackValue(ItemStack st) {
        if (st == null || st.isEmpty()) return -1;
        String name = st.getHoverName().getString();
        Long each = price(of(name));
        if (each == null && name.toLowerCase(Locale.ROOT).contains("chummer")) {
            // a chummer: by its rarity (the server's badge, in its tooltip)
            String rarity = dannypx.foe.screens.element.hud.PetPanelElement.rarityFromText(name);
            var lore = st.get(net.minecraft.core.component.DataComponents.LORE);
            if (lore != null) for (var l : lore.lines()) {
                if (!rarity.isEmpty() && !rarity.equals("special")) break;
                rarity = dannypx.foe.screens.element.hud.PetPanelElement.rarityFromText(l.getString());
            }
            if (!rarity.isEmpty() && !rarity.equals("special"))
                each = BaitPriceOverrides.get(Character.toUpperCase(rarity.charAt(0)) + rarity.substring(1) + " Chummer");
        }
        return each == null ? -1 : each * Math.max(1, dannypx.foe.handler.logic.BaitboxHandler.countOf(st));
    }

    //region Pictures
    private static final Map<String, JsonElement> saved = new HashMap<>();
    private static final Map<String, ItemStack> stacks = new HashMap<>();
    private static boolean loaded = false, dirty = false;
    /// Pictures already taken this session (the server's item can change: the newest one is kept).
    private static final java.util.Set<String> seenThisSession = new java.util.HashSet<>();
    private static long savedAt = 0L;
    private static int ticks = 0;

    private static Path file() {
        return FabricLoader.getInstance().getConfigDir().resolve(FishOnMCExtras.MOD_ID).resolve("item_pictures.json");
    }

    private static HolderLookup.Provider registries() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != null) return mc.level.registryAccess();
        return mc.getConnection() != null ? mc.getConnection().registryAccess() : null;
    }

    /// How the server's pack draws the amulets and the cryptids' items: a slime ball or a stick with this model number
    /// (its items/slime_ball.json and items/stick.json).
    static final Map<String, Integer> SLIME_BALL = Map.ofEntries(Map.entry("wade amulet", 1), Map.entry("prospecting amulet", 2),
            Map.entry("midas amulet", 3), Map.entry("fabled amulet", 4), Map.entry("ivory amulet", 5), Map.entry("onyx amulet", 6),
            Map.entry("bigfoot necklace", 7), Map.entry("bigfoot amulet", 8), Map.entry("titan graceful necklace", 9),
            Map.entry("moon amulet", 10), Map.entry("cryptid amulet", 11));
    static final Map<String, Integer> STICK = Map.ofEntries(Map.entry("bigfoot tooth", 2), Map.entry("bigfoot fur", 3),
            Map.entry("vile concoction", 4), Map.entry("purifying essence", 5), Map.entry("rougarou blood", 6),
            Map.entry("rougarou claw", 7), Map.entry("silver scale", 8), Map.entry("titan fang", 10),
            Map.entry("blessed infusion", 11), Map.entry("sickly infusion", 12));

    /// The pack's own picture for an amulet or a cryptid item (empty for the rest).
    private static ItemStack fromPack(String k) {
        Integer n = SLIME_BALL.get(k);
        net.minecraft.world.item.Item base = net.minecraft.world.item.Items.SLIME_BALL;
        if (n == null) { n = STICK.get(k); base = net.minecraft.world.item.Items.STICK; }
        if (n == null) return ItemStack.EMPTY;
        ItemStack s = new ItemStack(base);
        s.set(net.minecraft.core.component.DataComponents.CUSTOM_MODEL_DATA,
                new net.minecraft.world.item.component.CustomModelData(List.of((float) n), List.of(), List.of(), List.of()));
        return s;
    }

    /// The item's picture as the server draws it: the item itself (built in, or as you last had it), else the
    /// server pack's model for it; empty when neither is known.
    public static ItemStack picture(Item item) {
        load();
        String k = key(item.name());
        ItemStack s = stacks.get(k);
        if (s != null) return s;
        JsonElement json = saved.get(k);
        HolderLookup.Provider regs = registries();
        if (json == null || regs == null) {
            ItemStack pack = fromPack(k);
            if (!pack.isEmpty()) stacks.put(k, pack);
            return pack;
        }
        try {
            s = ItemStack.CODEC.parse(RegistryOps.create(JsonOps.INSTANCE, regs), json).result().orElse(ItemStack.EMPTY);
        } catch (RuntimeException e) {
            s = ItemStack.EMPTY;
        }
        stacks.put(k, s);
        return s;
    }

    /// Looks over your inventory and any open menu now and then for these items' pictures.
    public static void tick(Minecraft mc) {
        if (mc.player == null || ++ticks % 40 != 0) return;
        load();
        for (int i = 0; i < mc.player.getInventory().getContainerSize(); i++) learn(mc.player.getInventory().getItem(i));
        if (mc.player.containerMenu != null && mc.player.containerMenu != mc.player.inventoryMenu)
            for (Slot slot : mc.player.containerMenu.slots) learn(slot.getItem());
        if (dirty && System.currentTimeMillis() - savedAt > 10_000L) save();
    }

    /// The chummer's picture: the server's own chummer item (built in, or as you last had it), or empty.
    public static ItemStack chummerPicture() {
        return picture(new Item("chummer", Kind.CRYPTID, 0));
    }

    private static boolean isChummer(ItemStack stack) {
        var data = stack.get(net.minecraft.core.component.DataComponents.CUSTOM_DATA);
        return data != null && data.copyTag().getStringOr("type", "").equals("chummer");
    }

    private static void learn(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return;
        Item item = isChummer(stack) ? new Item("chummer", Kind.CRYPTID, 0) : of(stack.getHoverName().getString());
        if (item == null) return;
        String k = key(item.name());
        if (seenThisSession.contains(k)) return;
        HolderLookup.Provider regs = registries();
        if (regs == null) return;
        ItemStack look = stack.copyWithCount(1);
        look.remove(net.minecraft.core.component.DataComponents.CUSTOM_DATA);
        try {
            JsonElement json = ItemStack.CODEC.encodeStart(RegistryOps.create(JsonOps.INSTANCE, regs), look).result().orElse(null);
            if (json == null) return;
            seenThisSession.add(k);
            if (json.equals(saved.get(k))) return;
            saved.put(k, json);
            stacks.put(k, look);
            dirty = true;
        } catch (RuntimeException e) {
            LoggerHandler.error(e);
        }
    }

    private static void load() {
        if (loaded) return;
        loaded = true;
        // FOE+'s own (each item's picture as the server draws it), then the ones your game has seen
        try (var in = ItemPrices.class.getResourceAsStream("/assets/" + FishOnMCExtras.MOD_ID + "/item_pictures.json")) {
            if (in != null) {
                JsonElement root = JsonParser.parseString(new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8));
                if (root.isJsonObject()) for (var e : root.getAsJsonObject().entrySet()) saved.put(e.getKey(), e.getValue());
            }
        } catch (Exception e) {
            LoggerHandler.error(e);
        }
        try {
            Path f = file();
            if (!Files.exists(f)) return;
            JsonElement root = JsonParser.parseString(Files.readString(f));
            if (root.isJsonObject()) for (var e : root.getAsJsonObject().entrySet()) saved.put(e.getKey(), e.getValue());
        } catch (Exception e) {
            LoggerHandler.error(e);
        }
    }

    private static void save() {
        dirty = false;
        savedAt = System.currentTimeMillis();
        try {
            JsonObject root = new JsonObject();
            saved.forEach(root::add);
            Path f = file();
            Files.createDirectories(f.getParent());
            dannypx.foe.helper.WholeFile.write(f, root.toString());
        } catch (Exception e) {
            LoggerHandler.error(e);
        }
    }
    //endregion
}
