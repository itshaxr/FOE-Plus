package dannypx.foe.screens;

import dannypx.foe.FishOnMCExtras;
import dannypx.foe.config.Configs;
import dannypx.foe.handler.logic.FindHandler;
import dannypx.foe.handler.logic.FriendsHandler;
import dannypx.foe.handler.logic.LoggerHandler;
import dannypx.foe.helper.KeyBindHelper;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import java.util.function.IntConsumer;
import java.util.function.Supplier;

/**
 * The FOE+ menu (opened with O). Down the left: the logo, a search over everything in it, and the sections, each with its
 * own colour. On the right the open section: its banner and name on top, its tools as cards (click one to open it, its star
 * to keep it on Home), and beside them the switches and numbers that go with it. Home holds the cards you starred.
 * A narrow window has no room for the panel beside the cards: the switches are cards there. The section last open is the
 * one that opens next time.
 */
public class FoeMainScreen extends Screen implements MenuScale.Fits {
    private static final Identifier LOGO = Identifier.fromNamespaceAndPath(FishOnMCExtras.MOD_ID, "textures/gui/menu_logo.png");
    /// The banner on top of every section and settings page: a plain blue fade, made in Canva.
    private static final Identifier BANNER = Identifier.fromNamespaceAndPath(FishOnMCExtras.MOD_ID, "textures/gui/menu_banner.png");
    private static final int BANNER_W = 1144, BANNER_H = 128;
    /// FOE+'s own pictures for the sections, tools and switches: 24 by 24 each, eight to a row, in this order.
    private static final Identifier PICTURES = Identifier.fromNamespaceAndPath(FishOnMCExtras.MOD_ID, "textures/gui/menu_icons.png");
    private static final int PIC = 24, PICS_A_ROW = 8;
    private static final List<String> PICTURE = List.of(
            "home", "fishing", "money", "huds", "look", "friends", "stats", "settings", "variants", "bait", "session", "wiki",
            "tip", "petprices", "itemprices", "trades", "movehuds", "hudeditor", "presets", "customhuds", "topbar", "hudsettings",
            "bobbermodel", "bobber", "line", "plus", "amuletstars", "amuletcolours", "friendslist", "editstats", "restore",
            "importall", "importdry", "undo", "timer", "allsettings", "general", "visuals", "keybinds", "sounds", "share",
            "triggers", "changelog", "search", "hudstyle", "ring", "social", "inspect", "heads", "itemicons", "amuleticons",
            "offline", "winners", "tellchat",
            // the settings' pages
            "lastcaught", "quests", "daily", "pet", "equipment", "luck", "power", "hotbar", "events", "alerts", "christmas",
            "candycane", "minievent", "community", "chummer", "fps", "instance", "warning", "backpack", "profile", "map", "catch",
            "petpopup", "notices", "bigcatch", "pulse", "rings", "chatcatch", "petmarks", "tooltips", "stacks", "beside", "chests",
            "baitsort", "presetmenu", "world", "rod", "hat", "holding", "tab", "start", "packs", "developer", "slotlock");
    /// The room it gets (as wide as the search under it), and its own size in pixels.
    static final int LOGO_W = 440, LOGO_H = 132, LOGO_PW = 86, LOGO_PH = 27;

    // Colours: deep slate, with the logo's blue for what is chosen (FOE+'s other screens use these too).
    static final int EDGE = 0xFF050B12, RIM = 0xFF2B4E6E, RIM_LIGHT = 0xFF3E6C94, SIDEBAR = 0xC0081320, RULE = 0xFF1E3550,
            ACCENT = 0xFF3FA9F5, ACCENT_DIM = 0xFF2A6E9E, TILE = 0xFF14263A, TILE_EDGE = 0xFF22405E, TILE_HOT = 0xFF1B3450,
            TITLE = 0xFFEAF4FF, TEXT = 0xFFC9D7E6, DIM = 0xFF7F95AB, OFF = 0xFF55687B;
    private static final int SOFT = 0xFFB0C3D5, GREEN = 0xFF6BE37A;

    static final int GAP = 6, PAD = 8, SIDE_W = 176, FOOT = 20;

    /// The sections, in order down the left: name, icon, what's in it, its colour, and that colour dark (behind its icons).
    public enum Section {
        HOME("Home", "home", "Your favorites and the switches you flip most.", 0xFF3FA9F5, 0xFF12406A),
        FISHING("Fishing", "fishing", "What to catch, and which bait to use.", 0xFF35C9B4, 0xFF0F4F52),
        MONEY("Money", "money", "What things are worth, your trades and your tips.", 0xFFF5B82E, 0xFF5C3F0C),
        HUDS("HUDs", "huds", "Where your panels sit, and how they look.", 0xFF5B95FF, 0xFF1D3A7D),
        LOOK("My look", "look", "Your bobber, pets, line, + and item icons.", 0xFFF07AD0, 0xFF5A2460),
        FRIENDS("Friends", "friends", "Who's on, and where they are.", 0xFF6FD97A, 0xFF1C5437),
        STATS("My stats", "stats", "Fix, import and back up your numbers.", 0xFFFF9446, 0xFF6B2F14),
        SETTINGS("Settings", "settings", "Everything else, in one place.", 0xFFA9C2DA, 0xFF34495F);

        final String name, icon, blurb; final int colour, dark;
        Section(String name, String icon, String blurb, int colour, int dark) {
            this.name = name; this.icon = icon; this.blurb = blurb; this.colour = colour; this.dark = dark;
        }

        /// What's in it now (no bobbers or 3D pets once FishOnMC has its own).
        String about() {
            if (this != LOOK || !dannypx.foe.handler.logic.ServerLooks.bobbers() && !dannypx.foe.handler.logic.ServerLooks.pets()) return blurb;
            return dannypx.foe.handler.logic.ServerLooks.bobbers() ? dannypx.foe.handler.logic.ServerLooks.pets() ? "Your line, + and item icons." : "Your pets, line, + and item icons." : "Your bobber, line, + and item icons.";
        }
    }

    /// The section shown, kept while the game runs.
    public static Section section = Section.HOME;

    private final Screen parent;
    private int wx, wy, ww, wh, rail;
    /// The right side: its left edge and width, the scene's height, and the body under it.
    private int cx, cw, sceneH, bodyY, bodyH, cardsW;
    private boolean side;
    private EditBox find;
    private String query = "";
    /// How many rows of cards are scrolled past, and there are to scroll.
    private int scroll = 0, maxScroll = 0, cardRows = 0, seenRows = 0;
    /// Whether the cards' names are bold: not where one of them wouldn't fit.
    private boolean bold = true;
    /// The cards and switches of what's shown now (the logo, search, sections and Done stay).
    private final List<GuiEventListener> shown = new ArrayList<>();

    public FoeMainScreen(Screen parent) {
        super(Component.literal("FOE+"));
        this.parent = parent;
    }

    //region What's in it
    /// A tool: its section, name, icon, what it does, other words it's found by, what it's set to now (or null), and what
    /// a click does. `starred` false: it can't go on Home (a switch drawn as a card, a search's last card).
    record Entry(Section at, String name, String icon, String desc, String words, Supplier<Component> value, Runnable open, boolean star) {}

    /// A switch beside the cards: on or off (`on`), or a choice (`on` null) whose arrows step through it.
    record Switch(String name, String icon, String desc, String words, BooleanSupplier on, Supplier<String> value, IntConsumer step) {}

    private static Entry tool(Section at, String name, String icon, String desc, String words, Runnable open) {
        return new Entry(at, name, icon, desc, words, null, open, true);
    }

    private static Entry tool(Section at, String name, String icon, String desc, String words, Supplier<Component> value, Runnable open) {
        return new Entry(at, name, icon, desc, words, value, open, true);
    }

    private static void to(Screen s) {
        Minecraft.getInstance().gui.setScreen(s);
    }

    /// Every tool, section by section.
    private List<Entry> tools() {
        List<Entry> out = new ArrayList<>();
        Section s = Section.FISHING;
        out.add(tool(s, "Variant Tracker", "variants", "Every variant you've caught, by location, and what's missing.", "albino melanistic trophy fabled candy cane", () -> open(tracker, Section.FISHING)));
        out.add(tool(s, "Bait Abuse", "bait", "The best baits at each place, best first: yours to edit.", "luck lure", () -> open(baits, Section.FISHING)));
        out.add(tool(s, "Session Summary", "session", "This session at a glance: fish, pets, money and your best catch.", "stats", () -> open(session, Section.FISHING)));
        out.add(tool(s, "Wiki", "wiki", "The FishOnMC wiki, right here in game.", "help guide", () -> to(new WikiScreen(this))));

        s = Section.MONEY;
        out.add(tool(s, "Auto Tip", "tip", "Tip reaction winners and chummers for you.", "pay never tip", () -> open(tips, Section.MONEY)));
        out.add(tool(s, "Pet Prices", "petprices", "What pets sell for, and yours to edit.", "worth value sell", () -> open(pets, Section.MONEY)));
        out.add(tool(s, "Bait & Item Prices", "itemprices", "Baits, shards, amulets and cryptid items.", "worth value sell", () -> open(prices, Section.MONEY)));
        out.add(tool(s, "Trade History", "trades", "Every trade you finished, and whether it was fair.", "trades", () -> open(trades, Section.MONEY)));

        s = Section.HUDS;
        out.add(tool(s, "Move HUDs", "movehuds", "Drag, anchor and resize your panels.", "position scale elements", () -> to(new MoveElementScreen(this))));
        out.add(tool(s, "HUD Editor", "hudeditor", "Spacing, colors, pictures and lines of each HUD.", "color", () -> to(new HudEditorScreen(this))));
        out.add(tool(s, "HUD Presets", "presets", "Save your layout under a name, and switch between them.", "layout", () -> to(new HudPresetsScreen(this))));
        out.add(tool(s, "Custom HUDs", "customhuds", "Make your own HUD text and icons.", "creator maker", () -> to(new CustomHudMakerScreen(this))));
        // (FOE-R has boxes of its own in the top bar's place)
        if (dannypx.foe.screens.element.hud.FoeRBoxes.on()) out.add(tool(s, "Top Boxes", "topbar", "FOE-R's boxes at the top: you, your pet and where you are.", "top bar profile level balance", () -> openConfig("hud_config.profileElementGroup")));
        else out.add(tool(s, "Top Bar", "topbar", "What's on it, and where: level, spot, weather, balance...", "tps ping time credits fps instance clock real order arrange move", () -> open(topBar, Section.HUDS)));
        out.add(tool(s, "All HUD Settings", "hudsettings", "Which panels show, and what's on them.", "options config", () -> openConfig("hud_config")));

        s = Section.LOOK;
        // (once FishOnMC has its own of these, FOE+'s are gone)
        if (!dannypx.foe.handler.logic.ServerLooks.bobbers()) out.add(tool(s, "Bobber Model", "bobbermodel", "A figure in place of your bobber.", "tralalero tung penguin sleepy",
                () -> Component.literal(Configs.rendererConfig.bobberModel.get().displayName()), () -> to(BobberScreen.figures(this))));
        if (!dannypx.foe.handler.logic.ServerLooks.bobbers()) out.add(tool(s, "Bobber", "bobber", "Your 3D bobber's colors.", "color shape",
                () -> Component.literal(Configs.rendererConfig.bobberStyle.get().displayName()), () -> to(new BobberScreen(this))));
        if (!dannypx.foe.handler.logic.ServerLooks.pets()) out.add(tool(s, "3D Pets", "pets3d", "The pets that follow you, in 3D.", "pet model whole animal head skin rabbit",
                () -> Component.literal(Configs.rendererConfig.pets3d.get().displayName()), () -> open(pets3d, Section.LOOK)));
        out.add(tool(s, "Line", "line", "Your line's color. Only you see it.", "color fishing", FoeMainScreen::lineValue,
                () -> to(new ColorPickerScreen(this, "Fishing line", Configs.rendererConfig.fishingLineColor.get(), 0x000000,
                        v -> Configs.rendererConfig.fishingLineColor.accept(v), () -> Configs.rendererConfig.save()))));
        out.add(tool(s, "+ Color", "plus", "The + after your name.", "plus color name", this::plusValue, () -> to(new PlusColorScreen(this))));
        out.add(tool(s, "Amulet Stars", "amuletstars", "The star on a pet holding an amulet: a color for each.", "color pet", () -> to(new AmuletStarsScreen(this))));

        s = Section.FRIENDS;
        out.add(tool(s, "Friends List", "friendslist", "Add, remove, message and join your friends.", "social crew", FoeMainScreen::friendsValue, () -> open(Section.FRIENDS)));

        s = Section.STATS;
        out.add(tool(s, "Edit Stats", "editstats", "Any count or dry streak, by hand.", "drystreak fix", () -> to(new EditStatsScreen(this))));
        out.add(tool(s, "Restore a Backup", "restore", "Your stats from a copy saved as you play.", "foe+ stats", () -> to(new StatsRestoreScreen(this))));
        out.add(tool(s, "Import All Stats", "importall", "From FOE or FOE-R (Shift: pick a folder).", "transfer", this::importStats));
        out.add(tool(s, "Import Dry Streaks", "importdry", "From your newest FOE or FOE-R install.", "drystreak transfer", this::importStreaks));
        out.add(tool(s, "Undo Last Import", "undo", "Your stats as they were just before it.", "revert", this::undoImport));
        out.add(tool(s, "Reset Fish Timer", "timer", "Start fish/hour from zero. Asks first.", "session time", () -> ConfirmReset.ask(this, "Reset the fish timer?",
                "Fish/hour and fish time start again from zero. It can't be undone.", "Reset",
                () -> dannypx.foe.handler.logic.FishSessionHandler.instance().reset())));

        s = Section.SETTINGS;
        out.add(tool(s, "All Settings", "allsettings", "Every FOE+ option, sorted by what it's for.", "options config", () -> to(new FoeSettingsScreen(this))));
        out.add(tool(s, "Items & Menus", "itemicons", "Marks on items, and what's added to the server's menus.", "options config inventory chests vault trades travel map presets", () -> openConfig("inventory_config")));
        out.add(tool(s, "World & Players", "world", "Bobbers, lines, pets, name plates and hats.", "options config visuals renderer rods", () -> openConfig("renderer_config")));
        out.add(tool(s, "Keybinds", "keybinds", "Every key FOE+ listens to.", "keys controls", () -> openConfig("keybinding_config")));
        out.add(tool(s, "Sounds", "sounds", "Every FOE+ sound, and your own.", "alerts volume music", () -> to(new SoundsScreen(this))));
        out.add(tool(s, "Share Setup", "share", "Copy your setup as a code, or use someone else's.", "export import code", () -> open(share, Section.SETTINGS)));
        out.add(tool(s, "Other Profiles", "otherprofiles", "Your setup and stats from another profile.", "transfer copy move version import 1.21.11 26 instance fresh reset", () -> open(profiles, Section.SETTINGS)));
        out.add(tool(s, "Triggers", "triggers", "Chat triggers, timers, notifications, snippets.", "more tools tracker event", () -> to(new MainScreen(this))));
        out.add(tool(s, "Changelog", "changelog", "What's new in each version.", "update news", () -> to(new ChangelogScreen(this))));
        return out;
    }

    private static Switch onOff(String name, String icon, String desc, String words, me.fzzyhmstrs.fzzy_config.validation.misc.ValidatedBoolean v, boolean flipped, Runnable save) {
        return new Switch(name, icon, desc, words, () -> v.get() != flipped, null, d -> { v.accept(!v.get()); save.run(); });
    }

    /// The switches beside a section's cards.
    static List<Switch> switches(Section s) {
        Switch style = new Switch("HUD Style", "hudstyle", "FOE+ or FOE-R", "look theme panels", null, () -> Configs.hudConfig.hudStyle.get().displayName(), d -> {
            // (two of them: next is also back)
            Configs.hudConfig.hudStyle.accept(Configs.hudConfig.hudStyle.get().next());
            Configs.hudConfig.save();
            // each style keeps its own layout: the HUDs go back where you had them in this style
            // (the first time in FOE-R, the panels in the top corners move down below its boxes)
            dannypx.foe.handler.store.HudStyleLayouts.tick();
        });
        Switch popups = new Switch("Catch Popups", "petpopup", "Fish and pets", "pop-ups popup fish pet notification foe-r foe+ floating box both", null,
                () -> dannypx.foe.handler.store.HudStylePopups.now().toString(),
                d -> dannypx.foe.handler.store.HudStylePopups.next(d));
        Switch ring = onOff("Catch Ring", "ring", "Fills as you reel in", "reel minigame", Configs.hudConfig.catchRingOn, false, () -> Configs.hudConfig.save());
        Switch social = onOff("Social HUD", "social", "Friends on screen", "crew friends panel", Configs.hudConfig.showCrewPanel, false, () -> Configs.hudConfig.save());
        Switch inspect = new Switch("Inspect", "inspect", "Item details", "pet armor fish shift", null, FoeMainScreen::inspectValue, d -> {
            for (int i = d < 0 ? dannypx.foe.type.InspectAlways.values().length - 1 : 1; i > 0; i--) dannypx.foe.handler.logic.KeyBindHandler.cycleInspectAlways();
        });
        return switch (s) {
            case HOME -> List.of(style, popups, ring, social, inspect);
            case MONEY -> List.of(
                    onOff("Auto Tip", "tip", "On or off", "pay", Configs.autotipConfig.enabled, false, () -> Configs.autotipConfig.save()),
                    onOff("Reaction winners", "winners", "Tip who wins", "auto tip", Configs.autotipConfig.tipReactions, false, () -> Configs.autotipConfig.save()),
                    onOff("Tell me in chat", "tellchat", "After each tip", "auto tip message", Configs.autotipConfig.announceTips, false, () -> Configs.autotipConfig.save()));
            case HUDS -> List.of(style, popups, ring, social,
                    onOff("Contest Heads", "heads", "By the top three", "medal player face", Configs.hudConfig.contestHeads, false, () -> Configs.hudConfig.save()));
            case LOOK -> List.of(
                    new Switch("Item Icons", "itemicons", "Markers on items", "rarity circles squares", null, () -> ICONS[icons()], d -> setIcons(Math.floorMod(icons() + d, ICONS.length))));
            case FRIENDS -> List.of(social,
                    onOff("Hide offline", "offline", "On the HUD and inventory", "friends social crew", Configs.inventoryScreenConfig.timersOffline, true, () -> Configs.inventoryScreenConfig.save()));
            case SETTINGS -> List.of(inspect);
            default -> List.of();
        };
    }

    /// A switch as a card, for a window with no room for the panel and for the search.
    private static Entry asCard(Section at, Switch w) {
        return new Entry(at, w.name(), w.icon(), w.desc(), w.words(), () -> w.on() == null ? Component.literal(w.value().get())
                : Component.literal(w.on().getAsBoolean() ? "On" : "Off").withColor(w.on().getAsBoolean() ? GREEN : 0xFFFF7B7B), () -> w.step().accept(1), false);
    }

    /// The cards shown now: Home's favourites, a section's, or what the search finds.
    private List<Entry> cards() {
        List<Entry> all = tools(), out = new ArrayList<>();
        String q = query.trim().toLowerCase(Locale.ROOT).replace("colour", "color");   // (found by either spelling)
        if (!q.isEmpty()) {
            Set<String> seen = new LinkedHashSet<>();
            // named so first, then what they do and the other words for them
            for (int pass = 0; pass < 2; pass++) {
                for (Entry e : all) if (found(e.name(), e.desc() + " " + e.words() + " " + e.at().name, q, pass) && seen.add(e.name())) out.add(e);
                for (Section s : Section.values()) if (s != Section.HOME) for (Switch w : switches(s))
                    if (found(w.name(), w.desc() + " " + w.words(), q, pass) && seen.add(w.name())) out.add(asCard(s, w));
            }
            for (boolean bug : new boolean[]{true, false}) {
                Entry e = new Entry(Section.HOME, bug ? "Report a bug" : "Suggest a feature", bug ? "reportbug" : "suggest", bug ? "Tell the FOE+ team what went wrong." : "Tell the FOE+ team what you'd like.", bug ? "issue problem broken crash feedback help screenshot log" : "idea feedback wish request", null, () -> open(new ReportPage(bug), Section.HOME), false);
                if (found(e.name(), e.desc() + " " + e.words(), q, 1)) out.add(e);
            }
            out.add(new Entry(Section.SETTINGS, "Look in every setting", "search", "Search all of FOE+'s options for \"" + query.trim() + "\".", "", null,
                    () -> to(FoeSettingsScreen.searching(this, query.trim())), false));
            return out;
        }
        if (section == Section.HOME) for (String f : favourites()) for (Entry e : all) if (e.name().equals(f)) out.add(e);
        if (section != Section.HOME) for (Entry e : all) if (e.at() == section) out.add(e);
        if (!side) for (Switch w : switches(section)) out.add(asCard(section, w));
        return out;
    }

    /// Package-private for tests: whether a search finds this: by its name (pass 0), then by its other words (pass 1).
    /// Every word typed has to be in there.
    static boolean found(String name, String words, String q, int pass) {
        String in = (pass == 0 ? name : name + " " + words).toLowerCase(Locale.ROOT).replace("colour", "color");
        for (String w : q.split("\\s+")) if (!in.contains(w)) return false;
        return true;
    }
    //endregion

    //region Favourites (Home)
    private static final List<String> FIRST = List.of("Variant Tracker", "Move HUDs", "Bait Abuse", "Auto Tip", "Bobber Model", "Friends List");
    private static List<String> favourites = null;

    private static Path favouritesFile() {
        return net.fabricmc.loader.api.FabricLoader.getInstance().getConfigDir().resolve(FishOnMCExtras.MOD_ID).resolve("menu_favourites.txt");
    }

    /// The names of the cards on Home, in the order you starred them (config/fishonmcextras/menu_favourites.txt, one a line).
    private static List<String> favourites() {
        if (favourites != null) return favourites;
        favourites = new ArrayList<>(FIRST);
        try {
            if (Files.exists(favouritesFile())) {
                favourites.clear();
                for (String l : Files.readAllLines(favouritesFile())) {
                    // (starred before "+ Colour" was called "+ Color")
                    String name = l.trim().equals("+ Colour") ? "+ Color" : l.trim();
                    if (!name.isEmpty() && !favourites.contains(name)) favourites.add(name);
                }
            }
        } catch (Exception e) {
            LoggerHandler.info("Menu: couldn't read your favourites: " + e);
        }
        return favourites;
    }

    private static void star(String name) {
        List<String> f = favourites();
        if (!f.remove(name)) f.add(name);
        try {
            Files.createDirectories(favouritesFile().getParent());
            Files.write(favouritesFile(), f);
        } catch (Exception e) {
            LoggerHandler.info("Menu: couldn't save your favourites: " + e);
        }
    }
    //endregion

    //region Layout
    /// Package-private for tests: the window {x, y, w, h}, as big as fits up to 700 by 380.
    static int[] windowAt(int screenW, int screenH) {
        return windowAt(screenW, screenH, null);
    }

    /// The same for a page that wants more room, {w, h} at most (null: the menu's own size).
    static int[] windowAt(int screenW, int screenH, int[] most) {
        int w = Math.min(most == null ? 700 : most[0], screenW - 12), h = Math.min(most == null ? 380 : most[1], screenH - 12);
        return new int[]{(screenW - w) / 2, (screenH - h) / 2, w, h};
    }

    /// Package-private for tests: a row of cards' height and how many rows show, for `rows` of them in `room` pixels.
    static int[] rowsAt(int rows, int room, int least) {
        int see = Math.max(1, Math.min(rows, (room + GAP) / (least + GAP)));
        return new int[]{(room - (see - 1) * GAP) / see, see};
    }

    private int logoH() {
        return wh >= 300 ? (rail - 20) * LOGO_H / LOGO_W : 0;
    }

    @Override
    protected void init() {
        int[] win = windowAt(width, height, page == null ? null : page.most());
        wx = win[0]; wy = win[1]; ww = win[2]; wh = win[3];
        rail = ww < 420 ? 96 : 112;
        cx = wx + rail + PAD;
        cw = ww - rail - 2 * PAD;
        sceneH = wh >= 300 ? 64 : 40;
        bodyY = wy + PAD + sceneH + PAD;
        bodyH = wy + wh - 6 - FOOT - PAD - bodyY;
        side = cw >= 480;
        cardsW = side ? cw - SIDE_W - PAD : cw;
        shown.clear();

        // the search, under the logo
        int y = wy + 9 + (logoH() > 0 ? logoH() + 6 : 0);
        boolean typing = find != null && find.isFocused();
        find = new EditBox(font, wx + 22, y + 6, rail - 32, 10, Component.literal("Search"));
        find.setBordered(false);
        find.setMaxLength(40);
        find.setHint(Component.literal("Search").withColor(DIM));
        find.setTextColor(TITLE);
        find.setValue(query);
        find.setResponder(t -> {
            if (t.equals(query)) return;
            query = t;
            scroll = 0;
            refresh();
        });
        addRenderableWidget(find);
        if (typing) setFocused(find);

        // the sections
        y += 28;
        int n = Section.values().length, h = Math.max(14, Math.min(30, (wy + wh - (wh >= 300 ? 18 : 4) - y) / n - 3));
        for (Section s : Section.values()) {
            addRenderableWidget(new Tab(wx + 6, y, rail - 12, h, s));
            y += h + 3;
        }
        addRenderableWidget(new FlatButton(cx + cw - 64, wy + wh - 6 - FOOT, 64, FOOT, Component.literal("Done"), b -> onClose()));
        refresh();
    }

    /// The open section, or what the search found: its cards, switches and rows.
    private void refresh() {
        for (GuiEventListener w : shown) removeWidget(w);
        shown.clear();
        if (page() != null) {
            maxScroll = 0;
            for (EditBox b : page().place(font, cx, bodyY, cw, bodyH, wy + wh - 6 - FOOT)) shown.add(addRenderableWidget(b));
            for (net.minecraft.client.gui.components.AbstractWidget more : page().more()) shown.add(addRenderableWidget(more));
            return;
        }
        tellUs();
        if (showsFriends()) {
            maxScroll = 0;
            shown.add(addRenderableWidget(friends.place(font, cx, bodyY, cw, bodyH)));
            return;
        }
        boolean searching = !query.isBlank();
        List<Entry> cards = cards();
        int w = side && searching ? cw : cardsW;
        int cols = cards.size() == 1 || w < 260 ? 1 : searching && w >= 500 ? 3 : 2;
        int cardW = (w - (cols - 1) * GAP) / cols;
        cardRows = (cards.size() + cols - 1) / cols;
        int room = bodyH;
        int[] at = rowsAt(cardRows, room, 38);
        int cardH = searching ? Math.min(at[0], 52) : cardRows == 1 ? Math.min(at[0], 126) : at[0];
        seenRows = searching ? Math.max(1, Math.min(cardRows, (room + GAP) / (cardH + GAP))) : at[1];
        maxScroll = Math.max(0, cardRows - seenRows);
        scroll = Math.max(0, Math.min(scroll, maxScroll));
        if (maxScroll > 0) cardW = (w - 6 - (cols - 1) * GAP) / cols;   // room for the scrollbar
        bold = true;
        if (cardH < 104) for (Entry e : cards)
            if (font.width(Component.literal(e.name()).withStyle(ChatFormatting.BOLD)) > cardW - (cardH >= 48 ? 60 : 51) - (e.star() ? 10 : 0)) bold = false;
        for (int i = scroll * cols; i < cards.size() && i < (scroll + seenRows) * cols; i++) {
            Entry e = cards.get(i);
            int x = cx + i % cols * (cardW + GAP), y = bodyY + (i / cols - scroll) * (cardH + GAP);
            // the star first, so a click on it isn't the card's
            Star star = e.star() ? new Star(x + cardW - 16, y + 2, e.name()) : null;
            if (star != null) shown.add(addWidget(star));
            shown.add(addRenderableWidget(new Card(x, y, cardW, cardH, e, star)));
        }
        if (!side || searching) return;

        // the switches beside them, each as tall as there's room for
        List<Switch> switches = switches(section);
        int sx = cx + cardsW + PAD, top = bodyY + 24, rowH = switches.isEmpty() ? 0 : Math.min(35, (bodyH - 24) / switches.size());
        for (Switch s : switches) {
            shown.add(addRenderableWidget(new Row(sx + 9, top, SIDE_W - 18, rowH, s)));
            top += rowH;
        }
        if (section == Section.HOME && bodyY + bodyH - 20 >= top)
            shown.add(addRenderableWidget(new Link(sx + 9, bodyY + bodyH - 18, SIDE_W - 18, 12, "What's new in " + version(), () -> to(new ChangelogScreen(this)))));
        if (section == Section.FISHING) variants = variantTotals();
    }

    /// How wide the buttons beside Done are together (0: a page has the foot to itself).
    private int tellW = 0;

    /// Report a bug and Suggest a feature, beside Done on every section. Shorter words in a narrow window.
    private void tellUs() {
        String bug = "Report a bug", idea = "Suggest a feature";
        if (cw < 440) { bug = "Bug"; idea = "Idea"; }
        int iw = font.width(idea) + 31, bw = font.width(bug) + 31, x = cx + cw - 64 - 6 - iw, y = wy + wh - 6 - FOOT;
        shown.add(addRenderableWidget(new TellUs(x, y, iw, idea, "suggest", () -> open(new ReportPage(false), Section.HOME))));
        shown.add(addRenderableWidget(new TellUs(x - 6 - bw, y, bw, bug, "reportbug", () -> open(new ReportPage(true), Section.HOME))));
        tellW = iw + bw + 18;
    }

    static String version() {
        return "v" + FishOnMCExtras.VERSION.replaceFirst("\\+.*$", "");
    }

    private void open(Section s) {
        section = s;
        page = null;
        pageFrom = null;
        scroll = 0;
        if (!query.isEmpty()) {
            query = "";
            find.setValue("");
        }
        setFocused(null);
        resize();
    }

    /// What's open, in a window of the size it wants.
    private void resize() {
        int[] win = windowAt(width, height, page == null ? null : page.most());
        if (win[2] != ww || win[3] != wh) rebuildWidgets();
        else refresh();
    }
    //endregion

    //region The tools with a page here
    /// The tools with a page of their own here: like the Friends page, it has the whole of the right side under the scene.
    private final BaitPage baits = new BaitPage();
    private final TipPage tips = new TipPage();
    private final PetPage pets = new PetPage();
    private final PricePage prices = new PricePage();
    private final TradePage trades = new TradePage();
    private final Pet3DPage pets3d = new Pet3DPage();
    private final TopBarPage topBar = new TopBarPage();
    private final SharePage share = new SharePage();
    private final TrackerPage tracker = new TrackerPage();
    private final SessionPage session = new SessionPage();
    private final ProfilePage profiles = new ProfilePage();
    /// The one open, or null; and the section its card was in (Home's, or its own), or null: opened by its key.
    private MenuPage page = null;
    private Section pageFrom = null;

    /// The menu, open at one of them.
    public static FoeMainScreen atBaits(Screen parent) {
        FoeMainScreen s = new FoeMainScreen(parent);
        return s.at(s.baits, Section.FISHING);
    }

    public static FoeMainScreen atTips(Screen parent) {
        FoeMainScreen s = new FoeMainScreen(parent);
        return s.at(s.tips, Section.MONEY);
    }

    public static FoeMainScreen atPets(Screen parent) {
        FoeMainScreen s = new FoeMainScreen(parent);
        return s.at(s.pets, Section.MONEY);
    }

    public static FoeMainScreen atPrices(Screen parent) {
        FoeMainScreen s = new FoeMainScreen(parent);
        return s.at(s.prices, Section.MONEY);
    }

    public static FoeMainScreen atTrades(Screen parent) {
        FoeMainScreen s = new FoeMainScreen(parent);
        return s.at(s.trades, Section.MONEY);
    }

    public static FoeMainScreen atTracker(Screen parent) {
        FoeMainScreen s = new FoeMainScreen(parent);
        return s.at(s.tracker, Section.FISHING);
    }

    /// The Session Summary: this session, or your last one.
    public static FoeMainScreen atSession(Screen parent, boolean last) {
        return atSession(parent, last ? SessionPage.LAST : SessionPage.NOW, SessionPage.SUMMARY, null);
    }

    /// Its Events, this session's or your last one's.
    public static FoeMainScreen atSessionEvents(Screen parent, boolean last) {
        return atSession(parent, last ? SessionPage.LAST : SessionPage.NOW, SessionPage.EVENTS, null);
    }

    /// One event's own page there, among all of them.
    public static FoeMainScreen atSessionEvent(Screen parent, dannypx.foe.handler.logic.SessionSummary.EventLine e) {
        return atSession(parent, SessionPage.ALL, SessionPage.EVENTS, e);
    }

    private static FoeMainScreen atSession(Screen parent, int period, int view, dannypx.foe.handler.logic.SessionSummary.EventLine e) {
        FoeMainScreen s = new FoeMainScreen(parent);
        s.at(s.session, Section.FISHING);
        s.session.at(period, view, e);
        return s;
    }

    /// Where the scene starts.
    int sceneTop() { return wy + PAD; }

    public static FoeMainScreen atPets3D(Screen parent) {
        FoeMainScreen s = new FoeMainScreen(parent);
        return s.at(s.pets3d, Section.LOOK);
    }

    /// Share Setup; with someone's code (not null), open at it.
    public static FoeMainScreen atShare(Screen parent, String code) {
        FoeMainScreen s = new FoeMainScreen(parent);
        s.at(s.share, Section.SETTINGS);
        if (code != null) s.share.take(code);
        return s;
    }

    public static FoeMainScreen atTopBar(Screen parent) {
        FoeMainScreen s = new FoeMainScreen(parent);
        return s.at(s.topBar, Section.HUDS);
    }

    /// Report a bug, or Suggest a feature.
    public static FoeMainScreen atReport(Screen parent, boolean bug) {
        FoeMainScreen s = new FoeMainScreen(parent);
        return s.at(new ReportPage(bug), Section.HOME);
    }

    /// Whether that's what's shown now.
    boolean showsReport(boolean bug) {
        return page() instanceof ReportPage r && r.isBug() == bug;
    }

    private FoeMainScreen at(MenuPage p, Section in) {
        section = in;
        page = p;
        p.opened();
        return this;
    }

    private void open(MenuPage p, Section in) {
        Section from = section;
        open(in);
        pageFrom = from;
        page = p;
        p.opened();
        resize();
    }

    /// The page that's shown now, or null (none, or you're searching the menu).
    private MenuPage page() {
        return query.isBlank() ? page : null;
    }
    //endregion

    //region Friends
    /// The Friends page: it has the whole of the right side under the scene.
    private final FriendsPage friends = new FriendsPage();

    /// The menu, open at your friends.
    public static FoeMainScreen atFriends(Screen parent) {
        section = Section.FRIENDS;
        return new FoeMainScreen(parent);
    }

    /// Whether the Friends page is what's shown now.
    public boolean showsFriends() {
        return section == Section.FRIENDS && query.isBlank();
    }
    //endregion

    //region Numbers beside the cards
    private List<int[]> variants = List.of();
    private final VariantBook book = new VariantBook();

    /// {caught, there are} for each of the tracker's variants, as its tabs show them.
    private List<int[]> variantTotals() {
        List<int[]> out = new ArrayList<>();
        try {
            for (var v : VariantBook.VARIANTS) out.add(book.totals(v));
        } catch (RuntimeException e) {
            LoggerHandler.info("Menu: couldn't count your variants: " + e);
            out.clear();
        }
        return out;
    }

    /// Your all-time numbers: a badge or name, and how many.
    private static List<Map.Entry<Component, Integer>> allTime() {
        List<Map.Entry<Component, Integer>> out = new ArrayList<>();
        var data = dannypx.foe.handler.store.StatsDataHandler.instance().getStatsData();
        var constants = dannypx.foe.handler.store.ConstantDataHandler.instance().getConstantData();
        out.add(Map.entry(Component.literal("Fish caught").withColor(SOFT), data.fishTotal));
        var size = data.fishData.getOrDefault(dannypx.foe.item.FishTagObject.FISH_SIZE, Map.of()).get("gigantic");
        out.add(Map.entry(dannypx.foe.screens.element.hud.StatsPanelElement.GIGANTIC_BADGE, size == null || size.amount() == null ? 0 : size.amount()));
        var variants = data.fishData.getOrDefault(dannypx.foe.item.FishTagObject.VARIANT, Map.of());
        for (String v : new String[]{"candycane", "albino", "melanistic", "trophy", "fabled"}) {
            var st = variants.get(v);
            Component badge = v.equals("candycane") ? dannypx.foe.handler.store.ConstantDataHandler.knownBadge(v)
                    : dannypx.foe.handler.renderer.InventoryStatsTab.badge(constants.fishData, dannypx.foe.item.FishTagObject.VARIANT, v);
            out.add(Map.entry(badge, st == null || st.amount() == null ? 0 : st.amount()));
        }
        return out;
    }
    //endregion

    //region What a few of them do
    private void importStreaks() {
        // it writes over your dry streaks here: asked first, so a stray click changes nothing
        to(new ConfirmScreen(yes -> {
            to(this);
            if (yes) dannypx.foe.handler.io.DryStreakImporter.importNow();
        }, Component.literal("Import dry streaks?").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD),
                Component.literal("Your FOE+ dry streaks are set to the ones from your newest FOE or FOE-R install (only the ones FOE+ has seen something newer for are kept). Your streaks now are saved first: Undo Last Import puts them back."),
                Component.literal("Import").withStyle(ChatFormatting.RED), Component.literal("Cancel")));
    }

    /// One button for both: FOE's dry streaks, fish time and fish/hour, and FOE-R's stats (if it has more fish).
    private void importStats() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.hasShiftDown() && mc.player != null) {
            dannypx.foe.handler.io.FoerStatsImporter.chooseFolder(mc.player.getUUID());
            return;
        }
        // it can write over your stats here: asked first, so a stray click changes nothing
        to(new ConfirmScreen(yes -> {
            to(this);
            if (!yes) return;
            // FOE's when it has a file; FOE-R's always (it says what it found, and offers the folder
            // window when neither turns up)
            boolean foe = dannypx.foe.handler.io.FoeStatsImporter.available();
            if (foe) dannypx.foe.handler.io.FoeStatsImporter.importNow(false);
            dannypx.foe.handler.io.FoerStatsImporter.importNow(!foe);
        }, Component.literal("Import your FOE / FOE-R stats?").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD),
                Component.literal("Your FOE+ stats are filled in from FOE and FOE-R (FOE-R's replace them when it has more fish). Your stats now are saved first: Undo Last Import puts them back."),
                Component.literal("Import").withStyle(ChatFormatting.RED), Component.literal("Cancel")));
    }

    private void undoImport() {
        var last = dannypx.foe.handler.io.StatsSnapshots.lastImport();
        if (last == null) {
            StatsRestoreScreen.message(Component.literal("There's no import to undo.").withStyle(ChatFormatting.GRAY));
            return;
        }
        to(new ConfirmScreen(yes -> {
            if (yes) StatsRestoreScreen.message(dannypx.foe.handler.io.StatsSnapshots.undoLastImport()
                    ? Component.literal("Undid the import: your stats are back to how they were on " + StatsRestoreScreen.when(last.at()) + ".").withStyle(ChatFormatting.GREEN)
                    : Component.literal("Couldn't undo the import; nothing was changed.").withStyle(ChatFormatting.RED));
            to(this);
        }, Component.literal("Undo the last import?").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD),
                Component.literal("Your FOE+ stats and dry streaks go back to how they were just before the import on "
                        + StatsRestoreScreen.when(last.at()) + ". Anything caught since then is lost from the counts."),
                Component.literal("Undo").withStyle(ChatFormatting.GOLD), Component.literal("Cancel")));
    }

    /// One part of the settings, opened straight to it (all of them if that can't be done).
    static void openConfig(String part) {
        Minecraft mc = Minecraft.getInstance();
        Object config = switch (part.contains(".") ? part.substring(0, part.indexOf('.')) : part) {
            case "hud_config" -> Configs.hudConfig;
            case "renderer_config" -> Configs.rendererConfig;
            case "keybinding_config" -> Configs.keyBindConfig;
            case "inventory_config" -> Configs.inventoryScreenConfig;
            case "autotip_config" -> Configs.autotipConfig;
            default -> Configs.mainConfig;
        };
        FoeSettingsScreen s = FoeSettingsScreen.at(mc.gui.screen(), config);
        if (part.contains(".")) s.group((me.fzzyhmstrs.fzzy_config.config.Config) config, part.substring(part.indexOf('.') + 1));
        mc.gui.setScreen(s);
    }

    //endregion

    //region What a setting is now
    private static final String[] ICONS = {"FOE+", "FOE", "Circles", "Squares"};

    /// Item Icons: FOE+'s markers, FOE's, or rarity circles or squares behind items (in place of either's rarity mark).
    private static int icons() {
        var r = Configs.rendererConfig;
        if (r.rarityCircles.get()) return r.rarityCircleShape.get() == dannypx.foe.type.RarityLook.SQUARE ? 3 : 2;
        return r.iconStyle.get() == dannypx.foe.type.IconStyle.FOE ? 1 : 0;
    }

    private static void setIcons(int to) {
        var r = Configs.rendererConfig;
        r.rarityCircles.accept(to >= 2);
        r.rarityCircleShape.accept(to == 3 ? dannypx.foe.type.RarityLook.SQUARE : dannypx.foe.type.RarityLook.CIRCLE);
        r.iconStyle.accept(to == 0 ? dannypx.foe.type.IconStyle.FOE_PLUS : dannypx.foe.type.IconStyle.FOE);
        r.save();
    }

    private static Component friendsValue() {
        var all = FriendsHandler.instance().all();
        long on = all.keySet().stream().filter(FriendsHandler::isOnline).count();
        return Component.literal(on + " of " + all.size() + " on").withColor(on > 0 ? GREEN : DIM);
    }

    private static String inspectValue() {
        dannypx.foe.type.InspectAlways mode = dannypx.foe.handler.logic.KeyBindHandler.inspectAlways();
        if (mode != dannypx.foe.type.InspectAlways.OFF) return mode.toString();
        return "Hold " + capitalize(KeyBindHelper.getKeyString(Configs.keyBindConfig.inspectKeybind).replaceFirst("(?i)^(left|right) ", ""));
    }

    private static Component lineValue() {
        int c = dannypx.foe.screens.element.hud.GameXpBar.parse(Configs.rendererConfig.fishingLineColor.get());
        return c < 0 ? Component.literal("Default").withStyle(ChatFormatting.GRAY)
                // the square in the line's colour, its code in the tiles' own colour (a near-black code in its own
                // colour, with its black shadow, couldn't be read)
                : Component.literal("\u25A0").withColor(dannypx.foe.helper.NameTagMarker.textSafe(c))
                        .append(Component.literal(" " + Configs.rendererConfig.fishingLineColor.get().toUpperCase(java.util.Locale.ROOT)).withStyle(ChatFormatting.AQUA));
    }

    /// "+ Gold" with the + in your colour (Rainbow / Green for the developer and beta testers until they
    /// pick a normal colour).
    private Component plusValue() {
        java.util.UUID me = this.minecraft != null && this.minecraft.player != null ? this.minecraft.player.getUUID() : null;
        boolean dev = dannypx.foe.handler.logic.TextDisplayHandler.rainbow(me);   // the rainbow + (the developer and anyone given it)
        boolean beta = me != null && dannypx.foe.handler.logic.TextDisplayHandler.BETA_TESTERS.contains(me);
        int value = Configs.rendererConfig.foePlusColor.get();
        Component sign;
        String name;
        int custom = dannypx.foe.screens.element.hud.GameXpBar.parse(Configs.rendererConfig.foePlusCustomColor.get());
        if (custom >= 0) {
            sign = dannypx.foe.helper.NameTagMarker.rgbMarker(custom);
            name = "Custom";
        } else if (dannypx.foe.helper.NameTagMarker.isListColor(value) || (!dev && !beta)) {
            sign = dannypx.foe.helper.NameTagMarker.colorMarker(value);
            name = dannypx.foe.helper.NameTagMarker.plusColor(value).name();
        } else if (dev) {
            sign = dannypx.foe.handler.logic.TextDisplayHandler.specialMarker(me, System.currentTimeMillis());
            name = dannypx.foe.handler.logic.TextDisplayHandler.specialName(me);
        } else {
            sign = dannypx.foe.helper.NameTagMarker.BETA_MARKER;
            name = "Green";
        }
        return Component.empty().append(sign).append(Component.literal(" " + name).withStyle(ChatFormatting.AQUA));
    }

    private static String capitalize(String text) {
        StringBuilder out = new StringBuilder();
        for (String word : text.split(" ")) {
            if (word.isEmpty()) continue;
            if (!out.isEmpty()) out.append(' ');
            out.append(Character.toUpperCase(word.charAt(0))).append(word.substring(1));
        }
        return out.toString();
    }
    //endregion

    //region Drawing
    /// How many screen pixels each of a picture's takes, for it to fit `room` on this GUI scale with every one whole.
    static int pictureScale(int room, double gui) {
        return Math.max(1, (int) Math.floor(room * gui / PIC + 0.001));
    }

    /// One of FOE+'s pictures, as big as fits `room` by `room` with its pixels whole, in the middle of it.
    static void picture(GuiGraphicsExtractor g, String name, int x, int y, int room) {
        if (MenuItems.draw(g, name, x, y, room)) return;
        int at = PICTURE.indexOf(name);
        if (at < 0) return;
        double gui = MenuScale.gui();
        int k = pictureScale(room, gui);
        float scale = (float) (k / gui), off = (float) (Math.floor((room * gui - PIC * k) / 2) / gui);
        g.pose().pushMatrix();
        g.pose().translate(x + off, y + off);
        g.pose().scale(scale, scale);
        g.blit(RenderPipelines.GUI_TEXTURED, PICTURES, 0, 0, at % PICS_A_ROW * PIC, at / PICS_A_ROW * PIC, PIC, PIC,
                PICS_A_ROW * PIC, (PICTURE.size() + PICS_A_ROW - 1) / PICS_A_ROW * PIC);
        g.pose().popMatrix();
    }

    /// A scene's picture: its right end and lower part, `w` by `h` of it.
    static void banner(GuiGraphicsExtractor g, int x, int y, int w, int h) {
        g.blit(RenderPipelines.GUI_TEXTURED, BANNER, x, y, 0, 0, w, h, BANNER_W, BANNER_H, BANNER_W, BANNER_H);
    }

    static void logo(GuiGraphicsExtractor g, int x, int y, int w, int h) {
        // its pixels whole, in the middle
        double gui = MenuScale.gui();
        double most = Math.min(w * gui / LOGO_PW, h * gui / LOGO_PH), k = most >= 1 ? Math.floor(most + 0.001) : most;
        float scale = (float) (k / gui);
        g.pose().pushMatrix();
        g.pose().translate((float) (x + Math.floor((w * gui - LOGO_PW * k) / 2) / gui), (float) (y + Math.floor((h * gui - LOGO_PH * k) / 2) / gui));
        g.pose().scale(scale, scale);
        g.blit(RenderPipelines.GUI_TEXTURED, LOGO, 0, 0, 0, 0, LOGO_PW, LOGO_PH, LOGO_PW, LOGO_PH);
        g.pose().popMatrix();
    }

    /// A little looking glass, 7 across.
    static void lens(GuiGraphicsExtractor g, int x, int y, int c) {
        g.fill(x + 1, y, x + 4, y + 1, c); g.fill(x + 1, y + 4, x + 4, y + 5, c);
        g.fill(x, y + 1, x + 1, y + 4, c); g.fill(x + 4, y + 1, x + 5, y + 4, c);
        g.fill(x + 5, y + 5, x + 6, y + 6, c); g.fill(x + 6, y + 6, x + 7, y + 7, c);
    }

    /// The banner with the section's name and what's in it.
    private void scene(GuiGraphicsExtractor g, Section s, String title, String blurb) {
        int y = wy + PAD;
        banner(g, cx, y, cw, sceneH);
        g.fill(cx, y + sceneH - 2, cx + cw, y + sceneH, s.colour);

        int ty = y + (sceneH - 32) / 2;
        g.pose().pushMatrix();
        // (a long title on a tiny window: as big as fits whole)
        Component big = Component.literal(title).withStyle(ChatFormatting.BOLD);
        float size = Math.max(1f, Math.min(2f, (cw - 20) / (float) Math.max(1, font.width(big))));
        g.pose().translate(cx + 12, ty + (2f - size) * 4);
        g.pose().scale(size, size);
        g.text(font, big, 0, 0, 0xFFFFFFFF, true);
        g.pose().popMatrix();
        // (whole words of it, where it doesn't all fit)
        var lines = font.split(Component.literal(blurb), cw - 20);
        if (!lines.isEmpty()) g.text(font, lines.getFirst(), cx + 12, ty + 22, TITLE, true);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        // Over the blurred game: a soft shadow round the window, then the window.
        g.fill(0, 0, width, height, 0x50000000);
        for (int i = 1; i <= 5; i++) box(g, wx - 2 - i, wy - i, ww + 4 + 2 * i, wh + 4 + 2 * i, ((int) (0x30 * (1 - i / 6f))) << 24, 0);
        box(g, wx - 2, wy - 2, ww + 4, wh + 4, EDGE, RIM);
        box(g, wx - 1, wy - 1, ww + 2, wh + 2, RIM, 0xFF0B1828);
        g.fill(wx, wy, wx + rail, wy + wh, 0xFF071220);

        // the logo, the search's box, and at the foot who you are and the version
        int lh = logoH(), y = wy + 9;
        if (lh > 0) {
            logo(g, wx + 10, y, rail - 20, lh);
            y += lh + 6;
        }
        boolean typing = find.isFocused();
        box(g, wx + 6, y, rail - 12, 20, typing ? ACCENT : 0xFF2D4C6A, 0xFF12263B);
        lens(g, wx + 11, y + 6, DIM);
        if (wh >= 300) {
            String ver = version();
            g.text(font, ver, wx + rail - 8 - font.width(ver), wy + wh - 14, DIM, false);
            g.text(font, font.plainSubstrByWidth(name(), rail - 22 - font.width(ver)), wx + 8, wy + wh - 14, DIM, false);
        }

        boolean searching = !query.isBlank();
        String title = searching ? "Search" : section == Section.HOME ? "Welcome back, " + name() : section.name;
        int found = searching ? cards().size() - 1 : 0;
        // a long name on a narrow window: just the section's
        if (font.width(title) * 2 + title.length() * 2 > cw - 24) title = searching ? "Search" : section.name;
        MenuPage p = page();
        if (p != null) title = p.title();
        scene(g, searching ? Section.HOME : section, title, p != null ? p.blurb() : !searching ? section.about()
                : (found == 0 ? "Nothing in the menu for" : found + (found == 1 ? " match for" : " matches for")) + " \"" + query.trim() + "\"");

        if (!searching && section == Section.HOME && cardRows == 0) {
            g.centeredText(font, "Nothing on Home yet", cx + cardsW / 2, bodyY + bodyH / 2 - 12, TEXT);
            g.centeredText(font, "Click the star on any card to put it here", cx + cardsW / 2, bodyY + bodyH / 2, DIM);
        }
        if (p != null) p.draw(g, mouseX, mouseY);
        else if (showsFriends()) friends.draw(g, mouseX, mouseY);
        else if (side && !searching) {
            panel(g);
        }
        if (maxScroll > 0) {
            int right = cx + (side && !searching ? cardsW : cw), h = bodyH, th = Math.max(12, h * seenRows / cardRows);
            g.fill(right - 3, bodyY, right, bodyY + h, 0xFF071220);
            int ty = bodyY + (h - th) * scroll / maxScroll;
            g.fill(right - 3, ty, right, ty + th, 0xFF34506C);
        }
        String hint = searching ? "Enter opens the first one, Esc clears the search"
                : section == Section.HOME ? "Click a star to take a card off Home" : "Click a star to put a card on Home";
        Component says = p != null ? p.hint() : showsFriends() ? friends.hint() : Component.literal(hint).withColor(DIM);
        int color = says.getStyle().getColor() == null ? DIM : 0xFF000000 | says.getStyle().getColor().getValue();
        int footRoom = p != null ? p.footRoom() : cw - 72 - tellW;
        // (beside the two buttons only when all of it fits)
        if (p != null || font.width(says) <= footRoom) g.text(font, font.plainSubstrByWidth(says.getString(), footRoom), cx, wy + wh - 6 - FOOT + 6, color, false);
        super.extractRenderState(g, mouseX, mouseY, delta);
    }

    private String name() {
        return minecraft.player != null ? minecraft.player.getName().getString() : minecraft.getUser().getName();
    }

    /// The panel beside the cards: its switches are widgets; the numbers, keys and words are drawn here.
    private void panel(GuiGraphicsExtractor g) {
        int x = cx + cardsW + PAD, w = SIDE_W, l = x + 9, r = x + w - 9, y = bodyY + 24, end = bodyY + bodyH - 6;
        g.fill(x, bodyY, x + w, bodyY + bodyH, 0xFF101F32);
        g.fill(x, bodyY, x + w, bodyY + 2, section.colour);
        String head = switch (section) {
            case FISHING -> "Species caught";
            case MONEY -> "Auto Tip";
            case STATS -> "All time";
            case SETTINGS -> "Handy keys";
            default -> "Quick switches";
        };
        g.text(font, Component.literal(head).withStyle(ChatFormatting.BOLD), l, bodyY + 10, TITLE, false);
        int rows = switches(section).size();
        if (rows > 0) y += rows * Math.min(35, (bodyH - 24) / rows);

        if (section == Section.FISHING && !variants.isEmpty()) {
            // each variant's badge, how many species you have in it, and a bar of how far that is
            int step = Math.min(34, (end - y) / variants.size());
            for (int i = 0; i < variants.size(); i++, y += step) {
                var v = VariantBook.VARIANTS.get(i);
                int[] t = variants.get(i);
                g.fill(l, y, r, y + 1, 0xFF1D3650);
                book.badge(g, v, l + book.badgeWidth(v) / 2, y + 7, 0xFFFFFFFF);
                String n = t[0] + " of " + (t[1] < 0 ? "?" : t[1]);
                g.text(font, n, r - font.width(n), y + 7, TITLE, false);
                if (step < 28) continue;
                g.fill(l, y + 21, r, y + 25, 0xFF071220);
                if (t[1] > 0 && t[0] > 0) g.fill(l, y + 21, l + Math.max(2, (r - l) * t[0] / t[1]), y + 25, v.colour());
            }
        }
        if (section == Section.STATS) {
            var all = allTime();
            int step = Math.min(26, (end - y) / all.size());
            for (var e : all) {
                g.fill(l, y, r, y + 1, 0xFF1D3650);
                int ty = y + (step - 7) / 2;
                dannypx.foe.screens.element.hud.PanelElement.drawLine(g, font, e.getKey(), l, ty);
                String n = String.format(Locale.ROOT, "%,d", e.getValue());
                g.text(font, n, r - font.width(n), ty, TITLE, false);
                y += step;
            }
        }
        if (section == Section.SETTINGS) {
            var k = Configs.keyBindConfig;
            var keys = List.of(Map.entry("Open this menu", k.openMainKeybind), Map.entry("Auto Tip", k.openAutotipKeybind),
                    Map.entry("Pet Prices", k.openPetPricesKeybind), Map.entry("Variant Tracker", k.openVariantTrackerKeybind), Map.entry("Sort your baits", k.sortBaitsKeybind));
            for (var e : keys) {
                if (y + 22 > end) break;
                g.fill(l, y, r, y + 1, 0xFF1D3650);
                String key = capitalize(KeyBindHelper.getKeyString(e.getValue()));
                boolean none = key.equals("Not Bound");
                g.text(font, e.getKey(), l, y + 8, SOFT, false);
                g.text(font, none ? "Not set" : key, r - font.width(none ? "Not set" : key), y + 8, none ? OFF : TITLE, false);
                y += 23;
            }
        }
        String note = switch (section) {
            case MONEY -> "Which chummers to tip, how much, and who to never tip: on the Auto Tip card.";
            case LOOK -> "What each one is set to now shows on its card.";
            case SETTINGS -> "FOE+ is a fan-made mod, made with the help of AI. It is not affiliated with FishOnMC.";
            default -> null;
        };
        if (note != null) {
            List<FormattedCharSequence> lines = font.split(Component.literal(note), r - l);
            int ny = end - lines.size() * 10;
            if (ny > y + 6) for (var line : lines) { g.text(font, line, l, ny, DIM, false); ny += 10; }
        }
    }

    /// A box with its corners cut one pixel in, so it reads softly rounded: an edge colour, then the fill.
    static void box(GuiGraphicsExtractor g, int x, int y, int w, int h, int edge, int fill) {
        // (pure white doesn't draw everywhere: Swatch)
        if (edge == -1) edge = 0xFFFEFEFE;
        if (fill == -1) fill = 0xFFFEFEFE;
        g.fill(x + 1, y, x + w - 1, y + 1, edge);
        g.fill(x + 1, y + h - 1, x + w - 1, y + h, edge);
        g.fill(x, y + 1, x + 1, y + h - 1, edge);
        g.fill(x + w - 1, y + 1, x + w, y + h - 1, edge);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, fill);
    }

    //endregion

    //region Keys and the wheel
    @Override
    public boolean mouseClicked(MouseButtonEvent e, boolean twice) {
        // (a box a page took the cursor out of, Enter say: forgotten here too, or a click on it again does nothing)
        if (getFocused() instanceof EditBox b && !b.isFocused()) setFocused(null);
        if (e.button() == 1 && page() != null && page().click(e.x(), e.y())) {
            // (one it wants typed in: ready for it)
            EditBox type = null;
            for (GuiEventListener w : shown) if (w instanceof EditBox b && b.isFocused()) type = b;
            setFocused(null);
            if (type != null) setFocused(type);
            return true;
        }
        if (e.button() == 1 && showsFriends() && friends.click(e.x(), e.y(), twice)) return true;
        return super.mouseClicked(e, twice);
    }

    @Override
    public void onFilesDrop(List<Path> files) {
        if (page() instanceof ReportPage r) r.add(files);
        if (page() instanceof SharePage p) p.add(files);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent e, double dx, double dy) {
        return page() != null && page().drag(e.x(), e.y()) || super.mouseDragged(e, dx, dy);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent e) {
        boolean moved = page() != null && page().letGo(e.x(), e.y());
        return super.mouseReleased(e) || moved;
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double dx, double dy) {
        if (page() != null) return page().scrolled(mx, my, dy) || super.mouseScrolled(mx, my, dx, dy);
        if (showsFriends() && friends.scrolled(mx, dy)) return true;
        int to = Math.max(0, Math.min(maxScroll, scroll - (int) Math.signum(dy)));
        if (to == scroll) return super.mouseScrolled(mx, my, dx, dy);
        scroll = to;
        refresh();
        return true;
    }

    @Override
    public boolean keyPressed(KeyEvent e) {
        if (page() != null && !find.isFocused() && page().key(e)) return true;
        if (showsFriends() && !find.isFocused() && friends.key(e)) return true;
        if (!query.isEmpty() && e.key() == dannypx.foe.compat.GLFW.GLFW_KEY_ESCAPE) {
            find.setValue("");
            return true;
        }
        if (find.isFocused() && !query.isBlank() && (e.key() == dannypx.foe.compat.GLFW.GLFW_KEY_ENTER || e.key() == dannypx.foe.compat.GLFW.GLFW_KEY_KP_ENTER)) {
            List<Entry> c = cards();
            net.minecraft.client.gui.components.AbstractWidget.playButtonClickSound(minecraft.getSoundManager());
            c.getFirst().open().run();
            // (a switch flips and stays here: its card shows what it is now)
            return true;
        }
        return super.keyPressed(e);
    }
    //endregion

    //region Widgets
    /// A section, down the left: its icon and name; the open one in its colour.
    private final class Tab extends Button {
        final Section s;

        Tab(int x, int y, int w, int h, Section s) {
            super(x, y, w, h, Component.literal(s.name), b -> FoeMainScreen.this.open(s), DEFAULT_NARRATION);
            this.s = s;
        }

        @Override
        protected void extractContents(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
            boolean on = s == section && query.isBlank(), hot = isHoveredOrFocused();
            if (on) {
                g.fill(getX(), getY(), getX() + width, getY() + height, s.dark);
                g.fill(getX(), getY(), getX() + 2, getY() + height, s.colour);
            } else if (hot) g.fill(getX(), getY(), getX() + width, getY() + height, 0xFF12263B);
            int room = Math.min(24, height - 2);
            picture(g, s.icon, getX() + 5, getY() + (height - room) / 2, room);
            Component name = on ? Component.literal(s.name).withStyle(ChatFormatting.BOLD) : getMessage();
            g.text(font, name, getX() + 10 + room, getY() + (height - 8) / 2 + 1, on ? 0xFFFFFFFF : hot ? TITLE : TEXT, false);
        }
    }

    /// A tool: its icon on its section's colour, its name, what it's set to, and what it does.
    private final class Card extends Button {
        final Entry e;
        final Star star;

        Card(int x, int y, int w, int h, Entry e, Star star) {
            super(x, y, w, h, Component.literal(e.name()), b -> e.open().run(), DEFAULT_NARRATION);
            this.e = e;
            this.star = star;
        }

        @Override
        protected void extractContents(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
            boolean hot = isHoveredOrFocused();
            int x = getX(), y = getY(), w = width, h = height;
            box(g, x, y, w, h, hot ? e.at().colour : 0xFF23425F, hot ? 0xFF1B3450 : 0xFF14283F);
            Component value = e.value() == null ? null : e.value().get();
            // tall: a big icon with the words under it; else the icon with the words beside it
            boolean tall = h >= 104 && w >= 120;
            int well = tall ? 56 : h >= 48 ? 38 : 32, pic = tall ? 40 : h >= 48 ? 28 : 24, tx, tw, ty, room;
            List<FormattedCharSequence> lines;
            int ix, iy, starW = star == null ? 0 : 12;
            if (tall) {
                tx = x + 14;
                tw = w - 28;
                lines = font.split(Component.literal(e.desc()), tw);
                room = Math.min(lines.size(), Math.max(0, (h - 12 - well - 8 - 11 - (value == null ? 0 : 11)) / 10));
                int all = well + 8 + 11 + (value == null ? 0 : 11) + room * 10;
                iy = y + (h - all) / 2;
                ix = tx;
                ty = iy + well + 8;
            } else {
                ix = x + (h >= 48 ? 8 : 5);
                iy = y + (h - well) / 2;
                tx = ix + well + 8;
                tw = x + w - 6 - tx;
                lines = font.split(Component.literal(e.desc()), tw);
                room = Math.min(lines.size(), Math.max(0, (h - 8 - 11 - (value == null ? 0 : 11)) / 10));
                int all = 11 + (value == null ? 0 : 11) + room * 10;
                ty = y + (h - all) / 2 + 1;
            }
            g.fill(ix, iy, ix + well, iy + well, e.at().dark);
            g.fill(ix, iy + well - 2, ix + well, iy + well, e.at().colour);
            // (in the middle of the square above its line, with room round it)
            picture(g, e.icon(), ix + (well - pic) / 2, iy + (well - 2 - pic) / 2, pic);

            Component name = bold ? Component.literal(e.name()).withStyle(ChatFormatting.BOLD) : Component.literal(e.name());
            int nameW = tall ? tw : tw - starW + 2;
            boolean cut = font.width(name) > nameW || room < lines.size();
            if (font.width(name) > nameW) name = Component.literal(font.plainSubstrByWidth(e.name(), nameW - 6) + "…");
            g.text(font, name, tx, ty, TITLE, false);
            ty += 11;
            if (value != null) {
                g.text(font, value.getStyle().getColor() == null && value.getSiblings().isEmpty() ? value.copy().withColor(e.at().colour) : value, tx, ty, TITLE, false);
                ty += 11;
            }
            for (int i = 0; i < room; i++) {
                // the last line there's room for, with more to come
                if (i == room - 1 && room < lines.size()) {
                    StringBuilder b = new StringBuilder();
                    lines.get(i).accept((at, st, cp) -> { b.appendCodePoint(cp); return true; });
                    g.text(font, font.plainSubstrByWidth(b.toString().stripTrailing(), tw - 6) + "…", tx, ty, SOFT, false);
                } else g.text(font, lines.get(i), tx, ty, SOFT, false);
                ty += 10;
            }
            if (star != null) star.draw(g, mouseX, mouseY);
            if (cut && isHovered() && (star == null || !star.has(mouseX, mouseY))) {
                List<FormattedCharSequence> tip = new ArrayList<>();
                tip.add(Component.literal(e.name()).withStyle(ChatFormatting.BOLD).getVisualOrderText());
                tip.addAll(font.split(Component.literal(e.desc()), 220));
                g.setTooltipForNextFrame(font, tip, mouseX, mouseY);
            }
        }
    }

    /// A card's star: on Home or not.
    private final class Star extends Button {
        private static final String[] SHAPE = {"...#...", "...#...", "#######", ".#####.", "..###..", ".##.##.", ".#...#."};
        final String tool;

        Star(int x, int y, String tool) {
            super(x, y, 14, 14, Component.literal("Favorite: " + tool), b -> {
                star(tool);
                refresh();
            }, DEFAULT_NARRATION);
            this.tool = tool;
        }

        boolean has(double mx, double my) {
            return mx >= getX() && mx < getX() + width && my >= getY() && my < getY() + height;
        }

        /// (Drawn by its card, over it.)
        void draw(GuiGraphicsExtractor g, int mouseX, int mouseY) {
            boolean on = favourites().contains(tool), hot = has(mouseX, mouseY) || isFocused();
            int c = on ? (hot ? 0xFFFFF0A0 : 0xFFFFD23F) : hot ? 0xFFEAF4FF : 0xFF4D6B88;
            for (int r = 0; r < SHAPE.length; r++) for (int i = 0; i < 7; i++)
                if (SHAPE[r].charAt(i) == '#') g.fill(getX() + 3 + i, getY() + 3 + r, getX() + 4 + i, getY() + 4 + r, c);
            if (has(mouseX, mouseY)) g.setTooltipForNextFrame(font, Component.literal(on ? "On Home: click to take it off" : "Put it on Home"), mouseX, mouseY);
        }

        @Override
        protected void extractContents(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {}
    }

    /// A switch in the panel: click anywhere on it. A choice steps on, or back when its left arrow is clicked.
    private final class Row extends Button {
        final Switch s;

        Row(int x, int y, int w, int h, Switch s) {
            super(x, y, w, h, Component.literal(s.name()), b -> {}, DEFAULT_NARRATION);
            this.s = s;
        }

        private int choiceW() {
            return font.width(s.value().get()) + 26;
        }

        @Override
        public void onClick(MouseButtonEvent event, boolean twice) {
            boolean back = s.on() == null && event.x() >= getX() + width - choiceW() && event.x() < getX() + width - choiceW() + 12;
            s.step().accept(back ? -1 : 1);
            refresh();
        }

        @Override
        public void onPress(net.minecraft.client.input.InputWithModifiers by) {
            s.step().accept(1);
            refresh();
        }

        @Override
        protected void extractContents(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
            boolean hot = isHoveredOrFocused();
            int x = getX(), y = getY(), r = x + width, mid = y + height / 2 + 1;
            g.fill(x, y, r, y + 1, 0xFF1D3650);
            if (hot) g.fill(x - 5, y + 1, r + 5, y + height, 0xFF152A42);
            int cw = s.on() == null ? choiceW() : 32;
            boolean two = height >= 28;
            g.text(font, font.plainSubstrByWidth(s.name(), width - cw - 4), x, two ? mid - 10 : mid - 4, TITLE, false);
            if (two) g.text(font, font.plainSubstrByWidth(s.desc(), width - cw - 4), x, mid + 1, DIM, false);
            if (s.on() != null) {
                boolean on = s.on().getAsBoolean();
                ToggleSwitch.draw(g, r - 30, mid - 8, 30, 15, on, "o:" + s.name());
                return;
            }
            g.fill(r - cw, mid - 8, r, mid + 8, hot ? 0xFF2D5984 : 0xFF24486C);
            boolean back = hot && mouseX >= r - cw && mouseX < r - cw + 12;
            for (int i = 0; i < 3; i++) for (int d = -1; d <= 1; d += 2) {
                g.fill(r - cw + 5 + i, mid - 1 + d * i, r - cw + 6 + i, mid + d * i, back ? 0xFFFEFEFE : 0xFFB0C3D5);
                g.fill(r - 6 - i, mid - 1 + d * i, r - 5 - i, mid + d * i, hot && !back ? 0xFFFEFEFE : 0xFFB0C3D5);
            }
            g.text(font, s.value().get(), r - cw + 13, mid - 4, TITLE, false);
        }
    }

    /// A line of words you can click.
    private final class Link extends Button {
        Link(int x, int y, int w, int h, String text, Runnable open) {
            super(x, y, w, h, Component.literal(text), b -> open.run(), DEFAULT_NARRATION);
        }

        @Override
        protected void extractContents(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
            boolean hot = isHoveredOrFocused();
            g.text(font, getMessage(), getX(), getY() + 2, hot ? 0xFFFFFFFF : ACCENT, false);
            if (hot) g.fill(getX(), getY() + 11, getX() + font.width(getMessage()), getY() + 12, 0xFFFEFEFE);
        }
    }

    /// A way to tell the FOE+ team something: its picture and its words.
    private static final class TellUs extends Button {
        private final String icon;

        TellUs(int x, int y, int w, String text, String icon, Runnable open) {
            super(x, y, w, FOOT, Component.literal(text), b -> open.run(), DEFAULT_NARRATION);
            this.icon = icon;
        }

        @Override
        protected void extractContents(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
            boolean hot = isHoveredOrFocused();
            box(g, getX(), getY(), width, height, hot ? ACCENT : 0xFF2D4C6A, hot ? 0xFF1B3450 : 0xFF14283F);
            picture(g, icon, getX() + 4, getY() + 2, 16);
            g.text(Minecraft.getInstance().font, getMessage(), getX() + 24, getY() + 7, hot ? 0xFFFEFEFE : TITLE, false);
        }
    }

    /// A plain flat button in the window's colours.
    private static final class FlatButton extends Button {
        FlatButton(int x, int y, int w, int h, Component msg, OnPress press) {
            super(x, y, w, h, msg, press, DEFAULT_NARRATION);
        }

        @Override
        protected void extractContents(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
            boolean hot = isHovered();
            box(g, getX(), getY(), width, height, hot ? 0xFF7CC8FF : ACCENT, hot ? 0xFF3A92D6 : 0xFF2A78B8);
            g.fill(getX() + 1, getY() + 1, getX() + width - 1, getY() + 2, 0x40FFFFFF);
            g.centeredText(Minecraft.getInstance().font, getMessage(), getX() + width / 2, getY() + (height - 8) / 2 + 1, 0xFFFFFFFF);
        }
    }
    //endregion

    @Override
    public void onClose() {
        // a page opened from its card: back to where that card is
        if (page != null && pageFrom != null && query.isBlank()) {
            open(pageFrom);
            return;
        }
        this.minecraft.gui.setScreen(this.parent);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
