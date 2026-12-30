package dannypx.foe.handler.logic;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.platform.NativeImage;
import dannypx.foe.FishOnMCExtras;
import dannypx.foe.helper.FoeChat;
import dannypx.foe.helper.Safe;
import dannypx.foe.helper.WholeFile;
import dannypx.foe.item.ValidateItem;
import dannypx.foe.screens.BobberScreen;
import dannypx.foe.screens.FoeMainScreen;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackType;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;

/**
 * Whether FishOnMC has 3D bobbers or 3D pets of its own. FOE+'s are only there while it hasn't: once it has, FOE+'s are
 * off altogether (not drawn, not in the menus, no way to turn them back on), each of the two by itself. Any of these is
 * enough:
 * <ul>
 * <li>FOE+'s own switch: server-looks.json in its GitHub repository, set by hand, for everyone at once;</li>
 * <li>the server's resource pack has models for them that it hadn't when this was written;</li>
 * <li>the server shows one: something with a bobber's model on a fishing line, or a pet that isn't a player head.</li>
 * </ul>
 */
public final class ServerLooks {
    private ServerLooks() {}

    /// Which of the two.
    private static final int BOBBERS = 0, PETS = 1;
    private static final String[] KEYS = {"fishonmc_has_its_own_bobbers", "fishonmc_has_its_own_3d_pets"};
    private static final String SWITCH = "https://raw.githubusercontent.com/itshaxr/FOE-Plus/1.21.11/server-looks.json";
    private static final long AGAIN_MS = 10L * 60L * 1000L;

    /// What each of the three says. The switch is remembered between games, so it holds with no internet too.
    private static final boolean[] told = {false, false}, seen = {false, false};
    private static volatile boolean[] packed = {false, false};
    /// You've been told in chat that they're off.
    private static final boolean[] said = {false, false};
    private static volatile boolean bobbers = false, pets = false;

    /// FishOnMC has bobbers of its own, so FOE+'s are off.
    public static boolean bobbers() {
        return bobbers;
    }

    /// FishOnMC has 3D pets of its own, so FOE+'s are off.
    public static boolean pets() {
        return pets;
    }

    //region The switch
    private static final HttpClient HTTP = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NORMAL).connectTimeout(Duration.ofSeconds(10)).build();
    private static volatile boolean asking = false;
    private static volatile long askedAt = 0L;

    private static Path file() {
        return FabricLoader.getInstance().getConfigDir().resolve(FishOnMCExtras.MOD_ID).resolve("server_looks.json");
    }

    /// As the game starts: what was known last time, and what's true now.
    public static void init() {
        Safe.run("ServerLooks.init", () -> {
            if (!Files.exists(file())) return;
            try {
                JsonObject o = JsonParser.parseString(Files.readString(file())).getAsJsonObject();
                for (int i = 0; i < KEYS.length; i++) {
                    told[i] = yes(o, KEYS[i]);
                    said[i] = yes(o, KEYS[i] + "_said");
                }
            } catch (java.io.IOException e) {
                LoggerHandler.error(e);
            }
        });
        // (the game has no screens yet)
        bobbers = told[BOBBERS];
        pets = told[PETS];
        ask();
    }

    private static boolean yes(JsonObject o, String key) {
        return o.has(key) && o.get(key).isJsonPrimitive() && o.get(key).getAsJsonPrimitive().isBoolean() && o.get(key).getAsBoolean();
    }

    private static void ask() {
        long now = System.currentTimeMillis();
        if (asking || askedAt != 0L && now - askedAt < AGAIN_MS) return;
        asking = true;
        askedAt = now;
        HttpRequest to = HttpRequest.newBuilder(URI.create(SWITCH)).timeout(Duration.ofSeconds(15)).header("User-Agent", "FOE-Plus").GET().build();
        HTTP.sendAsync(to, HttpResponse.BodyHandlers.ofString()).whenComplete((answer, error) -> {
            asking = false;
            // (couldn't be reached, or isn't there: as it was)
            if (error == null && answer.statusCode() == 200) Minecraft.getInstance().execute(() -> Safe.run("ServerLooks.told", () -> told(answer.body())));
        });
    }

    /// What the switch says.
    public static void told(String json) {
        boolean[] was = told.clone();
        try {
            JsonObject o = JsonParser.parseString(json).getAsJsonObject();
            for (int i = 0; i < KEYS.length; i++) told[i] = yes(o, KEYS[i]);
        } catch (RuntimeException broken) {
            return;
        }
        if (was[BOBBERS] != told[BOBBERS] || was[PETS] != told[PETS]) save();
        settle();
    }

    private static void save() {
        JsonObject o = new JsonObject();
        for (int i = 0; i < KEYS.length; i++) {
            o.addProperty(KEYS[i], told[i]);
            o.addProperty(KEYS[i] + "_said", said[i]);
        }
        Safe.run("ServerLooks.save", () -> {
            try {
                Files.createDirectories(file().getParent());
                WholeFile.write(file(), o.toString());
            } catch (java.io.IOException e) {
                LoggerHandler.error(e);
            }
        });
    }
    //endregion

    //region The server's pack
    /// The packs it was last looked for in.
    private static String looked = "";
    private static boolean looking = false;

    /// The server's packs changed: look through them, off the game's own thread.
    private static void packs(Minecraft mc) {
        if (looking || mc.gui.overlay() != null) return;
        List<PackResources> theirs = mc.getResourceManager().listPacks().filter(p -> p.packId().startsWith("server/")).toList();
        StringBuilder names = new StringBuilder();
        for (PackResources p : theirs) names.append(p.packId()).append(' ').append(System.identityHashCode(p)).append(' ');
        String now = names.toString();
        if (now.equals(looked)) return;
        looking = true;
        CompletableFuture.supplyAsync(() -> in(theirs)).whenComplete((found, error) -> mc.execute(() -> {
            looking = false;
            looked = now;
            // (the packs were closed under it: they're looked through again once they're back)
            if (error != null) return;
            if (found[BOBBERS] || found[PETS]) LoggerHandler.info("Server looks: its pack has its own " + (found[BOBBERS] ? found[PETS] ? "bobbers and pets" : "bobbers" : "pets"));
            packed = found;
            settle();
        }));
    }

    /// What was in the server's pack already, on 2026-12-29, while FOE+'s bobbers and pets were the only 3D ones: one bobber
    /// nothing used yet, bobbers to put on a shelf, the pets' amulets, and animals that are no one's pet.
    private static final String BOBBER_BEFORE = "models/item/cosmetics/bobber/1.json";
    private static final Set<String> ANIMALS_BEFORE = Set.of("bull_shark", "nile_crocodile", "pool_float_duck", "poolfloat_cat", "poolfloat_fish", "poolfloat_zebra", "poolfloat_sogga");
    private static final Set<String> PET_FOLDERS = Set.of("pet", "pets", "pet_model", "pet_models", "petmodel", "petmodels", "pet_skin", "pet_skins", "petskin", "petskins");
    /// The pets' animals. A folder of one isn't a pet yet (it could be wildlife); this many different ones are.
    private static final Set<String> ANIMALS = Set.of("rabbit", "shark", "dolphin", "turtle", "hippo", "bear", "sheep", "capybara", "wolf", "fox", "lynx", "kangaroo", "koala", "bullfrog",
            "duck", "eagle", "pelican");
    private static final int ENOUGH = 5;

    /// Whether these packs have bobbers, and pets, of the server's own.
    public static boolean[] in(Iterable<PackResources> packs) {
        boolean[] found = {false, false};
        Set<String> animals = new HashSet<>();
        for (PackResources pack : packs) {
            for (String space : pack.getNamespaces(PackType.CLIENT_RESOURCES)) pack.listResources(PackType.CLIENT_RESOURCES, space, "models", (id, file) -> {
                String path = id.getPath();
                if (path.contains("furniture")) return;
                String[] at = path.split("/");
                // (in a folder of bobbers, or a cosmetic called one: a picture of a bobber on some item isn't one)
                String folders = path.substring(0, path.lastIndexOf('/') + 1), look = path.contains("cosmetic") ? path : folders;
                if ((look.contains("bobber") || look.contains("fishing_hook") || look.contains("fishinghook")) && !path.equals(BOBBER_BEFORE)) found[BOBBERS] = true;
                boolean engine = space.equals("modelengine");
                for (int i = 1; i < at.length - 1; i++) {
                    if (PET_FOLDERS.contains(at[i]) || engine && i == 1 && (at[i].startsWith("pet_") || at[i].startsWith("petmodel") || at[i].endsWith("_pet"))) found[PETS] = true;
                }
                if (engine && at.length > 2 && !at[1].startsWith("fishmodel") && !ANIMALS_BEFORE.contains(at[1])) for (String word : at[1].split("_")) if (ANIMALS.contains(word)) animals.add(word);
            });
            // the plain bobber made invisible: something else is shown in its place
            for (String hook : new String[]{"textures/entity/fishing_hook.png", "textures/entity/fishing/fishing_hook.png"}) {
                var file = pack.getResource(PackType.CLIENT_RESOURCES, Identifier.withDefaultNamespace(hook));
                if (file == null) continue;
                try (var in = file.get(); NativeImage image = NativeImage.read(in)) {
                    if (empty(image)) found[BOBBERS] = true;
                } catch (java.io.IOException unreadable) {
                    // (not a picture: nothing to tell from it)
                }
            }
        }
        if (animals.size() >= ENOUGH) found[PETS] = true;
        return found;
    }

    private static boolean empty(NativeImage image) {
        for (int y = 0; y < image.getHeight(); y++) for (int x = 0; x < image.getWidth(); x++) if (image.getPixel(x, y) >>> 24 > 8) return false;
        return true;
    }
    //endregion

    //region What it shows
    /// How many looks in a row found one: once could be anything.
    private static final int[] times = {0, 0};
    private static final int SURE = 3;

    /// Looks at the bobbers and pets around you, once a second.
    private static void around(Minecraft mc) {
        if (mc.level == null || mc.player == null || seen[BOBBERS] && seen[PETS]) return;
        boolean bobber = false, pet = false;
        for (Entity e : mc.level.entitiesForRendering()) {
            if (e.distanceToSqr(mc.player) > 48 * 48) continue;
            if (e instanceof FishingHook hook && !seen[BOBBERS] && !bobber) {
                for (Entity on : hook.getPassengers()) bobber |= isBobber(on);
                // (an armor stand holding it up is a good deal lower)
                for (Entity by : mc.level.getEntities(hook, hook.getBoundingBox().inflate(1.0, 2.2, 1.0))) bobber |= isBobber(by);
            } else if (!seen[PETS] && !pet) pet = isOwnPet(e);
        }
        if (bobber || pet) LoggerHandler._debug("Server looks: bobber " + bobber + ", pet " + pet);
        times[BOBBERS] = bobber ? times[BOBBERS] + 1 : 0;
        times[PETS] = pet ? times[PETS] + 1 : 0;
        for (int i = 0; i < times.length; i++) if (!seen[i] && times[i] >= SURE) {
            seen[i] = true;
            LoggerHandler.info("Server looks: it shows its own " + (i == BOBBERS ? "bobbers" : "pets"));
            settle();
        }
    }

    /// What it holds, wears or shows (a player's things are their own).
    private static List<ItemStack> shows(Entity e) {
        List<ItemStack> out = new ArrayList<>();
        if (e instanceof Display.ItemDisplay d) {
            var shown = d.itemRenderState();
            if (shown != null && !shown.itemStack().isEmpty()) out.add(shown.itemStack());
        } else if (e instanceof LivingEntity l && !(e instanceof Player))
            for (EquipmentSlot s : new EquipmentSlot[]{EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND, EquipmentSlot.HEAD}) if (!l.getItemBySlot(s).isEmpty()) out.add(l.getItemBySlot(s));
        return out;
    }

    /// Something with a bobber's model: named so, or as the server's pack has its bobbers (a magma cream with a number).
    private static boolean isBobber(Entity e) {
        for (ItemStack s : shows(e)) {
            Identifier model = s.get(DataComponents.ITEM_MODEL);
            if (model != null && model.getPath().contains("bobber")) return true;
            if (s.is(Items.MAGMA_CREAM) && s.get(DataComponents.CUSTOM_MODEL_DATA) != null) return true;
        }
        return false;
    }

    /// A pet shown as something other than the plain head they've always been.
    private static boolean isOwnPet(Entity e) {
        if (!(e instanceof ArmorStand) && !(e instanceof Display.ItemDisplay)) return false;
        List<ItemStack> all = shows(e);
        if (all.isEmpty()) return false;
        for (ItemStack s : all) if (!plainHead(s) && ValidateItem.isPet(s).value1()) return true;
        // (one that says it's someone's pet, with no head on it at all)
        String tag = e.getCustomName() == null ? "" : e.getCustomName().getString();
        return tag.contains("'s") && tag.contains("Pet") && all.stream().noneMatch(s -> s.is(Items.PLAYER_HEAD));
    }

    private static boolean plainHead(ItemStack s) {
        return s.is(Items.PLAYER_HEAD) && java.util.Objects.equals(s.get(DataComponents.ITEM_MODEL), Items.PLAYER_HEAD.components().get(DataComponents.ITEM_MODEL));
    }
    //endregion

    private static int ticks = 0;
    private static long joined = 0L;

    /// Every tick while you're on FishOnMC.
    public static void tick(Minecraft mc) {
        long now = System.currentTimeMillis();
        if (joined == 0L) joined = now;
        if (++ticks % 20 != 0) return;
        ask();
        packs(mc);
        around(mc);
        // said once, when you've been on for a moment
        if (now - joined > 6000L) for (int i = 0; i < said.length; i++) {
            boolean off = i == BOBBERS ? bobbers : pets;
            if (off == said[i]) continue;
            said[i] = off;
            save();
            if (off) FoeChat.send(FoeChat.prefix().append(FoeChat.text(i == BOBBERS ? "FishOnMC has its own bobbers now, so FOE+'s are turned off." : "FishOnMC has its own 3D pets now, so FOE+'s are turned off.")));
        }
    }

    public static void onLeave() {
        joined = 0L;
        times[BOBBERS] = times[PETS] = 0;
    }

    private static void settle() {
        boolean b = told[BOBBERS] || packed[BOBBERS] || seen[BOBBERS], p = told[PETS] || packed[PETS] || seen[PETS];
        if (b == bobbers && p == pets) return;
        bobbers = b;
        pets = p;
        // (their cards aren't in the menu any more)
        Minecraft mc = Minecraft.getInstance();
        if (mc != null && (mc.gui.screen() instanceof BobberScreen || mc.gui.screen() instanceof FoeMainScreen)) mc.gui.setScreen(null);
    }
}
