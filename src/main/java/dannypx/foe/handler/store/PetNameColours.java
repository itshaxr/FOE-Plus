package dannypx.foe.handler.store;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import dannypx.foe.FishOnMCExtras;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.world.item.ItemStack;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * Each pet's name colour as the server shows it, learnt from the pets you hold, pull or carry (by name and rarity,
 * and by name alone), so pets kept from before FOE+ saved their colour still show in it. Kept in
 * config/fishonmcextras/pet_name_colours.json.
 */
public final class PetNameColours {
    private PetNameColours() {}

    private static final Gson GSON = new Gson();
    private static Map<String, Integer> colours;

    private static Path file() {
        return FabricLoader.getInstance().getConfigDir().resolve(FishOnMCExtras.MOD_ID).resolve("pet_name_colours.json");
    }

    private static synchronized Map<String, Integer> map() {
        if (colours == null) {
            colours = new HashMap<>();
            // every pet's colour as FOE+ comes with it (scanned in game), then any you've seen since
            Map<String, Integer> shipped = shipped("pet_name_colours.json", new TypeToken<Map<String, Integer>>() {});
            if (shipped != null) colours.putAll(shipped);
            try {
                if (Files.exists(file())) {
                    Map<String, Integer> read = GSON.fromJson(Files.readString(file()), new TypeToken<Map<String, Integer>>() {}.getType());
                    if (read != null) colours.putAll(read);
                }
            } catch (Exception ignored) {
            }
        }
        return colours;
    }

    /// One of the files FOE+ comes with (assets/fishonmcextras/pet_defaults), or null.
    private static <T> T shipped(String file, TypeToken<T> type) {
        try (var in = PetNameColours.class.getResourceAsStream("/assets/" + FishOnMCExtras.MOD_ID + "/pet_defaults/" + file)) {
            if (in == null) return null;
            return GSON.fromJson(new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8), type.getType());
        } catch (Exception e) {
            return null;
        }
    }

    //region Skins: never in FOE+'s pet lists (they can't be pulled or won)
    /// The pets there are (one per place, and the special ones FOE+ comes with): a name that isn't one of these but
    /// has one in it ("Vacation Koala", "Werewolf") is a skin.
    private static java.util.Set<String> baseKinds;

    static synchronized java.util.Set<String> baseKinds() {
        if (baseKinds == null) {
            baseKinds = new java.util.HashSet<>();
            for (var loc : dannypx.foe.helper.FoeLocations.Location.values()) if (loc.petName != null) baseKinds.add(key(loc.petName));
            Map<String, Integer> shipped = shipped("pet_name_colours.json", new TypeToken<Map<String, Integer>>() {});
            if (shipped != null) for (String k : shipped.keySet()) if (!k.contains("|")) baseKinds.add(k);
        }
        return baseKinds;
    }

    /// Skins seen in chat so far (none can be pulled or won), and any FOE+ has met on a pet since: a skin's name
    /// never shows in FOE+'s pet lists. (Only these: a new pet the server adds is never mistaken for one.)
    private static final java.util.Set<String> KNOWN_SKINS = java.util.Set.of("werewolf", "vacation koala", "scarface shark",
            "stormy sheep", "robot bullfrog", "bald eagle", "snow bear", "mallard duck", "arctic fox", "leatherback", "cherry blossom");
    private static final java.util.Set<String> skinsSeen = java.util.concurrent.ConcurrentHashMap.newKeySet();

    /// Whether a pet's name is a skin's.
    public static boolean isSkinName(String name) {
        if (name == null) return false;
        Boolean cached = skinNameCache.get(name);
        if (cached != null) return cached;
        String k = key(name);
        boolean skin = !k.isEmpty() && !baseKinds().contains(k) && (KNOWN_SKINS.contains(k) || skinsSeen.contains(k));
        if (skinNameCache.size() > 512) skinNameCache.clear();
        skinNameCache.put(name, skin);
        return skin;
    }

    /// isSkinName's answers (it's asked for every pet listed, every frame); cleared when a new skin is met.
    private static final Map<String, Boolean> skinNameCache = new java.util.concurrent.ConcurrentHashMap<>();

    /// Whether this pet wears a skin: its kind (the server's "pet" tag) is one of the place pets, but its name isn't
    /// that pet's (a Koala named "Vacation Koala"). A pet of a kind FOE+ doesn't know (a new one) is never a skin.
    public static boolean isSkin(dannypx.foe.item.PetTagObject pet) {
        if (pet == null) return false;
        String k = key(pet.getItemStack().getHoverName().getString());
        if (k.isEmpty() || baseKinds().contains(k)) return false;
        if (isSkinName(k)) return true;
        String species = pet.getString("pet");
        for (var loc : dannypx.foe.helper.FoeLocations.Location.values()) {
            if (loc.petId.equalsIgnoreCase(species) && !key(loc.petName).equals(k)) {
                if (skinsSeen.add(k)) skinNameCache.clear();
                return true;
            }
        }
        return false;
    }
    //endregion

    static String key(String name) {
        return name == null ? "" : name.trim().replaceFirst("(?i)\\s+pet$", "").toLowerCase(Locale.ROOT);
    }

    /// The first colour in a pet's name (0 when it has none).
    public static int colourOf(Component name) {
        final int[] found = {0};
        name.visit((style, text) -> {
            if (found[0] == 0 && !text.isBlank() && style.getColor() != null) found[0] = 0xFF000000 | style.getColor().getValue();
            return Optional.empty();
        }, Style.EMPTY);
        return found[0];
    }

    //region Heads: each pet kind's head picture, learnt the same way (pet_heads.json)
    private static Map<String, com.google.gson.JsonElement> heads;
    private static final Map<String, ItemStack> headStacks = new HashMap<>();

    private static Path headsFile() {
        return FabricLoader.getInstance().getConfigDir().resolve(FishOnMCExtras.MOD_ID).resolve("pet_heads.json");
    }

    private static synchronized Map<String, com.google.gson.JsonElement> heads() {
        if (heads == null) {
            heads = new HashMap<>();
            Map<String, com.google.gson.JsonElement> shipped = shipped("pet_heads.json", new TypeToken<Map<String, com.google.gson.JsonElement>>() {});
            if (shipped != null) heads.putAll(shipped);
            try {
                if (Files.exists(headsFile())) {
                    Map<String, com.google.gson.JsonElement> read = GSON.fromJson(Files.readString(headsFile()), new TypeToken<Map<String, com.google.gson.JsonElement>>() {}.getType());
                    if (read != null) heads.putAll(read);
                }
            } catch (Exception ignored) {
            }
        }
        return heads;
    }

    static void learnHead(ItemStack stack, String k) {
        if (k.isEmpty()) return;
        synchronized (PetNameColours.class) {
            if (heads().containsKey(k)) return;
        }
        ItemStack pic = dannypx.foe.helper.ItemIcons.pictureOf(stack);
        com.google.gson.JsonElement json = dannypx.foe.helper.ItemIcons.encode(pic);
        if (json == null) return;
        String out;
        synchronized (PetNameColours.class) {
            heads().put(k, json);
            headStacks.remove(k);
            out = GSON.toJson(heads());
        }
        try {
            Files.createDirectories(headsFile().getParent());
            dannypx.foe.helper.WholeFile.write(headsFile(), out);
        } catch (Exception ignored) {
        }
    }

    /// A pet kind's head (null: not seen yet).
    public static synchronized ItemStack head(String name) {
        String k = key(name);
        ItemStack s = headStacks.get(k);
        if (s != null) return s.isEmpty() ? null : s;
        com.google.gson.JsonElement json = heads().get(k);
        if (json == null) return null;
        ItemStack decoded = dannypx.foe.helper.Safe.get("pet head", () -> dannypx.foe.helper.ItemIcons.decode(json), ItemStack.EMPTY);
        headStacks.put(k, decoded == null ? ItemStack.EMPTY : decoded);
        return decoded == null || decoded.isEmpty() ? null : decoded;
    }
    //endregion

    /// Learns a pet item's name colour.
    public static void learn(ItemStack stack, String rarity) {
        if (stack == null || stack.isEmpty()) return;
        if (isSkinName(stack.getHoverName().getString())) return;      // a skin's colour and head aren't the pet's
        dannypx.foe.helper.Safe.run("pet head", () -> learnHead(stack, key(stack.getHoverName().getString())));
        Component name = stack.getHoverName();
        int c = colourOf(name);
        if (c == 0) return;
        String k = key(name.getString());
        if (k.isEmpty()) return;
        boolean changed;
        synchronized (PetNameColours.class) {
            Map<String, Integer> m = map();
            Integer b = m.put(k, c);
            changed = b == null || b != c;
        }
        if (changed) save();
    }

    /// Learns from every pet in your inventory (and the one you have out).
    public static void learnFromInventory() {
        var mc = net.minecraft.client.Minecraft.getInstance();
        if (mc.player == null) return;
        var inv = mc.player.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack s = inv.getItem(i);
            if (s.isEmpty()) continue;
            dannypx.foe.helper.Safe.run("pet name color", () -> {
                var pet = dannypx.foe.item.ValidateItem.isPet(s);
                if (pet.value1() && !isSkin(pet.value2())) {
                    learn(s, dannypx.foe.screens.element.hud.PetPanelElement.rarityOf(pet.value2()));
                    noteMax(pet.value2());
                }
            });
        }
        dannypx.foe.helper.Safe.run("pet name color", () -> {
            var cur = dannypx.foe.handler.logic.InventoryHandler.instance().getCurrentPet();
            if (cur != null && !isSkin(cur)) {
                learn(cur.getItemStack(), dannypx.foe.screens.element.hud.PetPanelElement.rarityOf(cur));
                noteMax(cur);
            }
        });
    }

    private static final java.util.regex.Pattern REWARD = java.util.regex.Pattern.compile("^\\s*\\+\\s+(.+?\\s+Pet)\\s*$");

    /// "+  Duck Pet" (a reward): the server's colour for that pet's name.
    public static void learnFromChat(Component message) {
        String text = net.minecraft.ChatFormatting.stripFormatting(message.getString());
        if (text == null) return;
        java.util.regex.Matcher m = REWARD.matcher(text);
        if (!m.matches()) return;
        String pet = m.group(1).trim();
        final int[] found = {0};
        message.visit((style, t) -> {
            if (found[0] == 0 && style.getColor() != null && t.contains(pet.substring(0, Math.min(3, pet.length()))))
                found[0] = 0xFF000000 | style.getColor().getValue();
            return Optional.empty();
        }, Style.EMPTY);
        if (found[0] == 0) return;
        boolean changed;
        synchronized (PetNameColours.class) {
            Integer old = map().put(key(pet), found[0]);
            changed = old == null || old != found[0];
        }
        if (changed) save();
    }

    private static int tickCount = 0;

    /// Once a second while a menu is open: the pets in it (your pets menu, a chest, a trade).
    public static void tick() {
        var mc = net.minecraft.client.Minecraft.getInstance();
        if (!(mc.gui.screen() instanceof net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?> screen)) return;
        if (++tickCount % 20 != 0) return;
        for (var slot : screen.getMenu().slots) {
            ItemStack s = slot.getItem();
            if (s.isEmpty()) continue;
            dannypx.foe.helper.Safe.run("pet name color", () -> {
                var pet = dannypx.foe.item.ValidateItem.isPet(s);
                if (pet.value1() && !isSkin(pet.value2())) {
                    learn(s, null);
                    noteMax(pet.value2());
                }
            });
        }
    }

    /// A pet you have at Max Luck / Max Scale: your saved pets that are it get the clover and scale.
    static void noteMax(dannypx.foe.item.PetTagObject pet) {
        if (isSkin(pet)) return;
        boolean luck = pet.getClimatePercentMaxLuck() >= 1.0f && pet.getLocationPercentMaxLuck() >= 1.0f;
        boolean scale = pet.getClimatePercentMaxScale() >= 1.0f && pet.getLocationPercentMaxScale() >= 1.0f;
        if (!luck && !scale) return;
        String name = pet.getItemStack().getHoverName().getString().trim();
        String rating = pet.getRatingComponent().getString().trim();
        float pct = pet.getTotalPercent() * 100f;
        java.util.UUID id;
        try { id = pet.getID(); } catch (RuntimeException e) { id = null; }
        boolean real = id != null && (id.getMostSignificantBits() != 0L || id.getLeastSignificantBits() != 0L);
        History.noteMax(name, rating, pct, luck, scale, real ? id.toString() : null);
    }

    /// A pet's learnt name colour (0: not known yet).
    public static synchronized int get(String name, String rarity) {
        String k = key(name);
        Integer c = map().get(k);
        return c == null ? 0 : c;
    }

    private static void save() {
        try {
            String json;
            synchronized (PetNameColours.class) { json = GSON.toJson(map()); }
            Files.createDirectories(file().getParent());
            dannypx.foe.helper.WholeFile.write(file(), json);
        } catch (Exception ignored) {
        }
    }
}
