package dannypx.foe.screens;

import com.mojang.blaze3d.platform.NativeImage;
import dannypx.foe.helper.Safe;
import dannypx.foe.type.BobberModel;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.DyedItemColor;

import java.util.HashMap;
import java.util.Map;

/**
 * The picture that stands for each section, tool and settings page: one you already know from the game, for what the
 * button is about. The server's own where its texture pack has a better one (drawn from the pack you have loaded, never
 * kept in FOE+), else a Minecraft item: that's also what shows without the pack. What has neither (your +, a candy cane,
 * the bobber) keeps FOE+'s picture.
 */
final class MenuItems {
    private MenuItems() {}

    private static final Map<String, Item> ITEMS = new HashMap<>();
    private static final Map<String, ItemStack> STACKS = new HashMap<>();

    static {
        // the sections
        put("home", Items.BED.red());
        put("fishing", Items.FISHING_ROD);
        put("money", Items.GOLD_INGOT);
        put("huds", Items.OAK_SIGN);
        put("look", Items.LEATHER_CHESTPLATE);
        put("stats", Items.EXPERIENCE_BOTTLE);
        put("settings", Items.COMMAND_BLOCK);
        // fishing and money
        put("variants", Items.TROPICAL_FISH);
        put("bait", Items.CARROT_ON_A_STICK);
        put("session", Items.SALMON_BUCKET);
        put("wiki", Items.BOOKSHELF);
        put("tip", Items.GOLD_NUGGET);
        put("petprices", Items.FOX_SPAWN_EGG);
        put("itemprices", Items.AMETHYST_SHARD);
        put("trades", Items.EMERALD);
        put("winners", Items.FIREWORK_ROCKET);
        put("tellchat", Items.FEATHER);
        // HUDs
        put("movehuds", Items.PISTON);
        put("hudeditor", Items.BRUSH);
        put("presets", Items.FILLED_MAP);
        put("customhuds", Items.CRAFTING_TABLE);
        put("topbar", Items.OAK_HANGING_SIGN);
        put("hudsettings", Items.OAK_SIGN);
        put("hudstyle", Items.PAINTING);
        put("ring", Items.TARGET);
        put("heads", Items.GOLDEN_HELMET);
        // my look
        put("line", Items.STRING);
        put("amuletstars", Items.NETHER_STAR);
        put("itemicons", Items.ITEM_FRAME);
        // friends and stats
        put("offline", Items.SKELETON_SKULL);
        put("editstats", Items.ANVIL);
        put("restore", Items.CHEST);
        put("otherprofiles", Items.ENDER_CHEST);
        put("importall", Items.CHEST_MINECART);
        put("importdry", Items.DEAD_BUSH);
        put("undo", Items.RECOVERY_COMPASS);
        put("timer", Items.CLOCK);
        // settings
        put("allsettings", Items.COMMAND_BLOCK);
        put("world", Items.GRASS_BLOCK);
        put("keybinds", Items.TRIAL_KEY);
        put("sounds", Items.MUSIC_DISC_CAT);
        put("reportbug", Items.SPIDER_SPAWN_EGG);
        put("suggest", Items.WRITABLE_BOOK);
        put("share", Items.WRITTEN_BOOK);
        put("triggers", Items.TRIPWIRE_HOOK);
        put("changelog", Items.PAPER);
        put("search", Items.SPYGLASS);
        put("inspect", Items.SPYGLASS);
        // the settings' pages
        put("lastcaught", Items.SALMON);
        put("quests", Items.WRITTEN_BOOK);
        put("daily", Items.SUNFLOWER);
        put("pet", Items.WOLF_SPAWN_EGG);
        put("equipment", Items.IRON_CHESTPLATE);
        put("luck", Items.RABBIT_FOOT);
        put("power", Items.BLAZE_POWDER);
        put("hotbar", Items.IRON_PICKAXE);
        put("events", Items.FIREWORK_ROCKET);
        put("alerts", Items.BELL);
        put("christmas", Items.SPRUCE_SAPLING);
        put("minievent", Items.CAKE);
        put("community", Items.CAMPFIRE);
        put("chummer", Items.BARREL);
        put("fps", Items.SUGAR);
        put("instance", Items.ENDER_EYE);
        put("warning", Items.BARRIER);
        put("backpack", Items.BUNDLE);
        put("map", Items.FILLED_MAP);
        put("catch", Items.COD);
        put("petpopup", Items.AXOLOTL_SPAWN_EGG);
        put("notices", Items.PAPER);
        put("bigcatch", Items.GLOWSTONE);
        put("pulse", Items.HEART_OF_THE_SEA);
        put("rings", Items.WATER_BUCKET);
        put("chatcatch", Items.COD);
        put("petmarks", Items.BONE);
        put("pets3d", Items.RABBIT_SPAWN_EGG);
        put("tooltips", Items.NAME_TAG);
        put("stacks", Items.COBBLESTONE);
        put("beside", Items.CRAFTING_TABLE);
        put("chests", Items.CHEST);
        put("baitsort", Items.HOPPER);
        put("slotlock", Items.OMINOUS_TRIAL_KEY);
        put("presetmenu", Items.ARMOR_STAND);
        put("rod", Items.FISHING_ROD);
        put("hat", Items.LEATHER_HELMET);
        put("tab", Items.LECTERN);
        put("start", Items.OAK_DOOR);
        put("packs", Items.GLAZED_TERRACOTTA.magenta());
        put("developer", Items.REPEATING_COMMAND_BLOCK);
    }

    //region The server's pictures
    /// A picture in the server's pack: the square of it that's drawn (u, v, size), and how big its file is.
    private record Pic(Identifier id, int u, int v, int size, int file) {}

    private static final Map<String, Pic> PACK = new HashMap<>();

    static {
        String menu = "item/customitems/menu/", pet = "item/customitems/pet_items/", sprite = "font/sprites/";
        pic(menu + "settings", 0, 0, 16, 16, "settings", "allsettings");
        pic(sprite + "fishmerchant", 0, 0, 24, 24, "money");
        pic("item/rotten_flesh/garbage/oil_rig_radar", 0, 0, 16, 16, "huds", "hudsettings");
        pic(sprite + "trophy", 0, 0, 16, 16, "stats");
        // fishing and money
        pic("item/fish/fabled/largemouthbass", 0, 0, 16, 16, "variants");
        pic("item/cooked_cod/crankbait_bluegill", 0, 0, 16, 16, "bait");
        pic(menu + "tacklebox", 0, 0, 16, 16, "session", "backpack", "baitsort");
        pic("item/book/menu", 0, 0, 16, 16, "wiki");
        pic(menu + "credits", 0, 0, 16, 16, "tip");
        pic(sprite + "petshop", 0, 0, 24, 24, "petprices", "pet", "petpopup", "petmarks");
        pic(menu + "shop", 0, 0, 16, 16, "itemprices");
        pic(sprite + "auctionhouse", 1, 1, 23, 24, "trades");
        pic(sprite + "gold_trophy", 0, 0, 16, 16, "winners", "bigcatch");
        pic("gui/sprites/icon/draft_report", 0, 0, 15, 15, "tellchat");
        // the rest
        pic(sprite + "left_mouse", 0, 0, 24, 24, "movehuds");
        pic("item/customitems/line/freshwateriii_line", 0, 0, 16, 16, "line");
        pic(pet + "cryptid_amulet", 0, 0, 16, 16, "amuletstars");
        pic(menu + "back_red", 0, 0, 16, 16, "undo");
        pic(sprite + "dailyreward", 4, 4, 16, 24, "timer", "daily");
        pic(sprite + "identifier", 2, 2, 20, 24, "search", "inspect");
        pic(pet + "23", 0, 0, 16, 16, "luck");
        pic(menu + "power", 0, 0, 16, 16, "power");
        pic(menu + "reindeer", 0, 0, 16, 16, "christmas");
        pic(sprite + "location", 0, 0, 24, 24, "instance");
        pic(sprite + "mappin", 0, 0, 16, 16, "map");
        pic(menu + "circle_info_yellow", 0, 0, 16, 16, "warning");
        pic(menu + "circle_info_green", 0, 0, 16, 16, "notices");
        pic(menu + "circle_quest_yellow", 0, 0, 16, 16, "quests");
        pic(pet + "blessed_pail", 0, 0, 16, 16, "chummer");
    }

    private static void pic(String path, int u, int v, int size, int file, String... names) {
        Pic p = new Pic(Identifier.withDefaultNamespace("textures/" + path + ".png"), u, v, size, file);
        for (String n : names) PACK.put(n, p);
    }

    /// Which of them the packs loaded now have, looked up again every couple of seconds (packs come and go).
    private static final Map<Identifier, Boolean> HAS = new HashMap<>();
    private static long lookedAt = 0L;

    private static Pic picOf(String name) {
        Pic p = PACK.get(name);
        if (p == null) return null;
        long now = System.currentTimeMillis();
        if (now - lookedAt > 2_000L) {
            HAS.clear();
            lookedAt = now;
        }
        return HAS.computeIfAbsent(p.id, id -> Minecraft.getInstance().getResourceManager().getResource(id).isPresent()) ? p : null;
    }
    //endregion

    private static void put(String name, Item item) {
        ITEMS.put(name, item);
    }

    /// Draws what stands for `name` in a square of `room`, its pixels whole. False when it has FOE+'s own picture.
    static boolean draw(GuiGraphicsExtractor g, String name, int x, int y, int room) {
        boolean friends = name.equals("friends") || name.equals("friendslist") || name.equals("social"), you = name.equals("profile");
        if (name.equals("bobbermodel") && figure(g, x, y, room)) return true;
        ItemStack item = of(name);
        if (!friends && !you && item == null && picOf(name) == null) return false;
        Pic pic = picOf(name);
        int wide = pic == null ? 16 : pic.size;
        double gui = MenuScale.gui();
        int px = Math.max(1, (int) Math.floor(room * gui / wide + 0.001));
        // (one bigger than its place even so, in a small window: shrunk to fit)
        boolean big = wide * px > room * gui + 0.01;
        float size = big ? (float) room / wide : (float) (px / gui), in = big ? 0f : (float) (Math.floor((room * gui - wide * px) / 2) / gui);
        g.pose().pushMatrix();
        g.pose().translate(x + in, y + in);
        g.pose().scale(size, size);
        if (pic != null) {
            g.blit(RenderPipelines.GUI_TEXTURED, pic.id, 0, 0, pic.u, pic.v, wide, wide, pic.file, pic.file);
        } else if (friends) {
            // two players, one before the other
            face(g, STEVE, 1, 1);
            g.fill(5, 5, 15, 15, 0xFF08121E);
            face(g, ALEX, 6, 6);
        } else if (you) {
            var player = Minecraft.getInstance().player;
            g.pose().translate(4, 4);
            g.pose().scale(1.5f, 1.5f);
            face(g, player == null ? STEVE : player.getSkin().body().texturePath(), -1, -1);
        } else if (name.equals("tip")) {
            // a little pile: one nugget is lost in its square
            g.item(item, -4, 2);
            g.item(item, 4, 2);
            g.item(item, 0, -3);
        } else g.item(item, 0, 0);
        g.pose().popMatrix();
        return true;
    }

    //region The bobber figure
    /// Your bobber figure's picture (the Penguin while you have none on), drawn again when you pick another one or the
    /// screen's size changes.
    private static BobberModel figure = null;
    /// Whether it could be drawn, by its size in the screen's pixels.
    private static final Map<Integer, Boolean> FIGURES = new HashMap<>();

    private static Identifier figureId(int size) {
        return Identifier.fromNamespaceAndPath(dannypx.foe.FishOnMCExtras.MOD_ID, "menu_figure/" + size);
    }

    private static boolean figure(GuiGraphicsExtractor g, int x, int y, int room) {
        BobberModel now = dannypx.foe.config.Configs.rendererConfig.bobberModel.get();
        if (now == BobberModel.OFF) now = BobberModel.PENGUIN;
        if (now != figure) {
            figure = now;
            FIGURES.clear();
        }
        int size = Math.max(16, (int) Math.round(room * MenuScale.gui()));
        if (!FIGURES.containsKey(size)) FIGURES.put(size, Safe.get("menu figure", () -> drawFigure(figure, size), false));
        if (!FIGURES.get(size)) return false;
        g.blit(RenderPipelines.GUI_TEXTURED, figureId(size), x, y, 0f, 0f, room, room, size, size, size, size);
        return true;
    }

    private static boolean drawFigure(BobberModel model, int size) {
        var mesh = dannypx.foe.handler.renderer.BobberModels.mesh(model);
        if (mesh == null) return false;
        int[] skin;
        int w, h;
        try (var in = Minecraft.getInstance().getResourceManager().open(model.texture()); NativeImage img = NativeImage.read(in)) {
            w = img.getWidth();
            h = img.getHeight();
            skin = new int[w * h];
            for (int j = 0, i = 0; j < h; j++) for (int k = 0; k < w; k++) skin[i++] = img.getPixel(k, j);
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
        // once to see how much of its square it takes up, then as big as fills it
        int big = size;
        int[] out = figurePixels(mesh, big, skin, w, h), in = bounds(out, big);
        if (in == null) return false;
        big = Math.min(size * 4, size * size / Math.max(in[2] - in[0], in[3] - in[1]));
        out = figurePixels(mesh, big, skin, w, h);
        in = bounds(out, big);
        if (in == null) return false;
        int left = (in[0] + in[2] - size) / 2, top = (in[1] + in[3] - size) / 2;
        NativeImage to = new NativeImage(size, size, true);
        for (int j = 0; j < size; j++) for (int k = 0; k < size; k++) {
            int fx = k + left, fy = j + top;
            to.setPixel(k, j, fx < 0 || fy < 0 || fx >= big || fy >= big ? 0 : out[fy * big + fx]);
        }
        // (the one before it is let go by the game when this takes its name)
        Minecraft.getInstance().getTextureManager().register(figureId(size), new DynamicTexture(() -> "FOE+ menu figure", to));
        return true;
    }

    private static int[] figurePixels(dannypx.foe.helper.BobberMesh mesh, int size, int[] skin, int w, int h) {
        int[] out = new int[size * size];
        mesh.draw(out, new float[size * size], size, 0.5f, 0.3f, skin, w, h);
        return out;
    }

    /// The left, top, right and bottom of what's drawn in a square, or null when there's nothing.
    private static int[] bounds(int[] px, int size) {
        int x0 = size, y0 = size, x1 = 0, y1 = 0;
        for (int j = 0, i = 0; j < size; j++) for (int k = 0; k < size; k++) if (px[i++] != 0) {
            x0 = Math.min(x0, k);
            y0 = Math.min(y0, j);
            x1 = Math.max(x1, k + 1);
            y1 = Math.max(y1, j + 1);
        }
        return x1 == 0 ? null : new int[]{x0, y0, x1, y1};
    }
    //endregion

    private static final Identifier STEVE = Identifier.withDefaultNamespace("textures/entity/player/wide/steve.png"),
            ALEX = Identifier.withDefaultNamespace("textures/entity/player/slim/alex.png");

    /// A skin's face from the front, 8 by 8, with what's over it.
    private static void face(GuiGraphicsExtractor g, Identifier skin, int x, int y) {
        g.blit(RenderPipelines.GUI_TEXTURED, skin, x, y, 8, 8, 8, 8, 64, 64);
        g.blit(RenderPipelines.GUI_TEXTURED, skin, x, y, 40, 8, 8, 8, 64, 64);
    }

    /// The item for `name`, or null when it has FOE+'s own picture.
    static ItemStack of(String name) {
        Item item = ITEMS.get(name);
        if (item == null) return null;
        return STACKS.computeIfAbsent(name, n -> {
            ItemStack stack = new ItemStack(item);
            // My look's tunic in its section's pink
            if (n.equals("look")) Safe.run("menu tunic", () -> stack.set(DataComponents.DYED_COLOR, new DyedItemColor(0xF07AD0)));
            return stack;
        });
    }
}
