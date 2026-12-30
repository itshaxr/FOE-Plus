package dannypx.foe.screens;

import dannypx.foe.config.Configs;
import me.fzzyhmstrs.fzzy_config.api.ConfigApiJava;
import me.fzzyhmstrs.fzzy_config.config.Config;
import me.fzzyhmstrs.fzzy_config.config.ConfigGroup;
import me.fzzyhmstrs.fzzy_config.util.Translatable;
import me.fzzyhmstrs.fzzy_config.validation.ValidatedField;
import me.fzzyhmstrs.fzzy_config.validation.misc.ValidatedBoolean;
import me.fzzyhmstrs.fzzy_config.validation.misc.ValidatedChoice;
import me.fzzyhmstrs.fzzy_config.validation.misc.ValidatedEnum;
import me.fzzyhmstrs.fzzy_config.validation.misc.ValidatedKeybind;
import me.fzzyhmstrs.fzzy_config.validation.misc.ValidatedString;
import me.fzzyhmstrs.fzzy_config.validation.number.ValidatedNumber;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * FOE+'s settings, in the O menu's window and look. Down the left: a search over all of them, and the topics (HUDs,
 * Catches, Chat...). A topic shows its pages as cards, a HUD's with its switch; a page shows its options under short
 * headings, with the HUD as it looks now beside them. Where each option sits and what it's called is written in
 * data/settings_map.txt ({@link SettingsMap}). The settings themselves are still FOE+'s Fzzy Config ones (read from them
 * as they are, saved the same way), so nothing is lost.
 */
public class FoeSettingsScreen extends Screen implements MenuScale.Fits {
    //region Model
    /// One option, or a group of them.
    static final class Node {
        final String name, desc;
        final Object entry;          // the setting (a ValidatedField), or null for a group
        final Config config;
        final String fieldName;
        final List<Node> children = new ArrayList<>();
        Node parent;

        Node(String name, String desc, Object entry, Config config, String fieldName) {
            this.name = name;
            this.desc = desc;
            this.entry = entry;
            this.config = config;
            this.fieldName = fieldName;
        }

        boolean group() {
            return entry == null;
        }

        /// Every option under it.
        void options(List<Node> out) {
            for (Node c : children) {
                if (c.group()) c.options(out);
                else out.add(c);
            }
        }
    }

    /// A page of the sidebar.
    record Category(String name, Node root, boolean list, boolean dev) {}

    static String clean(String s) {
        if (s == null) return "";
        String t = ChatFormatting.stripFormatting(s);
        if (t == null) t = s;
        t = t.replaceAll("§.", "").trim();
        if (t.startsWith("Dev: ")) t = t.substring(5);
        return t;
    }

    public static boolean devName(String raw) {
        return raw != null && clean(raw.replaceAll("§.", "")).length() != raw.replaceAll("§.", "").trim().length();
    }

    /// The options of a config as a tree, in the order they're written (a group runs until the option that closes it).
    static Node read(Config config, String title) {
        Node root = new Node(title, "", null, config, "");
        Node cur = root;
        for (Field f : config.getClass().getDeclaredFields()) {
            int m = f.getModifiers();
            if (Modifier.isStatic(m) || !Modifier.isPublic(m)) continue;
            Object value;
            try {
                value = f.get(config);
            } catch (IllegalAccessException e) {
                continue;
            }
            Translatable.Name n = f.getAnnotation(Translatable.Name.class);
            Translatable.Desc d = f.getAnnotation(Translatable.Desc.class);
            String rawName = n == null ? null : n.value();
            String desc = d == null ? "" : clean(d.value());
            if (value instanceof ConfigGroup) {
                Node g = new Node(rawName == null ? f.getName() : clean(rawName), desc, null, config, f.getName());
                g.parent = cur;
                cur.children.add(g);
                cur = g;
            } else if (value instanceof ValidatedField<?> && rawName != null && !HIDDEN.contains(f.getName())) {
                Node o = new Node(clean(rawName), desc, value, config, f.getName());
                o.parent = cur;
                if (devName(rawName)) o.parent = null;      // set aside below
                if (o.parent != null) cur.children.add(o);
                else DEV_MAIN.add(o);
            }
            int pops = f.getAnnotationsByType(ConfigGroup.Pop.class).length;
            for (int i = 0; i < pops && cur.parent != null; i++) cur = cur.parent;
        }
        return root;
    }

    /// Options no longer used (kept in the file so old settings load).
    public static final java.util.Set<String> HIDDEN = java.util.Set.of("petPriceSheetUrl", "maxLuckGreenClub",
            // no longer does anything
            "rarityCircleGradient",
            // moved to O → Settings → Sounds (only set what the sound started as)
            "inventoryWarningSoundType",
            // set with the dismiss key (default -) at each place, not typed in
            "gearWarningHiddenAt");
    /// The developer options from the general page.
    static final List<Node> DEV_MAIN = new ArrayList<>();

    static List<Category> categories() {
        DEV_MAIN.clear();
        List<Category> out = new ArrayList<>();
        out.add(new Category("General", read(Configs.mainConfig, "General"), false, false));
        out.add(new Category("HUD", read(Configs.hudConfig, "HUD"), true, false));
        out.add(new Category("Inventory", read(Configs.inventoryScreenConfig, "Inventory"), false, false));
        out.add(new Category("Visuals", read(Configs.rendererConfig, "Visuals"), false, false));
        out.add(new Category("Controls", read(Configs.keyBindConfig, "Controls"), false, false));
        out.add(new Category("Auto Tip", read(Configs.autotipConfig, "Auto Tip"), false, false));
        Node debug = read(Configs.debugConfig, "Debug");
        Node mixins = read(Configs.mixinConfig, "Mixins");
        Node handlers = read(Configs.handlerConfig, "Handlers");
        List<Node> devMain = new ArrayList<>(DEV_MAIN);
        for (int i = devMain.size() - 1; i >= 0; i--) {
            devMain.get(i).parent = debug;
            debug.children.addFirst(devMain.get(i));
        }
        out.add(new Category("Debug", debug, false, true));
        out.add(new Category("Mixins", mixins, false, true));
        out.add(new Category("Handlers", handlers, false, true));
        return out;
    }
    //endregion

    //region Reading and changing a setting
    @SuppressWarnings({"unchecked", "rawtypes"})
    static Object get(Object entry) {
        return ((ValidatedField) entry).get();
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    static void set(Node n, Object value) {
        try {
            ((ValidatedField) n.entry).accept(value);
            n.config.save();
        } catch (Throwable t) {
            dannypx.foe.handler.logic.LoggerHandler.error(String.valueOf(t));
        }
    }

    /// The same without saving (the colour wheel, many times a second while dragged; saved when it's closed).
    @SuppressWarnings({"unchecked", "rawtypes"})
    static void setQuiet(Node n, Object value) {
        try {
            ((ValidatedField) n.entry).accept(value);
        } catch (Throwable t) {
            dannypx.foe.handler.logic.LoggerHandler.error(String.valueOf(t));
        }
    }

    private static final Map<String, Method> METHODS = new HashMap<>();

    private static Object call(Class<?> owner, String method, Object on) {
        try {
            Method m = METHODS.computeIfAbsent(owner.getName() + "#" + method, k -> {
                try {
                    Method x = owner.getDeclaredMethod(method);
                    x.setAccessible(true);
                    return x;
                } catch (NoSuchMethodException e) {
                    return null;
                }
            });
            return m == null ? null : m.invoke(on);
        } catch (Throwable t) {
            return null;
        }
    }

    static Object defaultOf(Object entry) {
        return call(ValidatedField.class, "getDefaultValue", entry);
    }

    static double min(Object entry) {
        Object v = call(ValidatedNumber.class, "getMinValue", entry);
        return v instanceof Number n ? n.doubleValue() : Double.NaN;
    }

    static double max(Object entry) {
        Object v = call(ValidatedNumber.class, "getMaxValue", entry);
        return v instanceof Number n ? n.doubleValue() : Double.NaN;
    }

    static double step(Object entry) {
        Object v = call(entry.getClass(), "getIncrement", entry);
        if (v instanceof Number n && n.doubleValue() > 0) return n.doubleValue();
        Object cur = get(entry);
        return cur instanceof Float || cur instanceof Double ? 0.05 : 1;
    }

    @SuppressWarnings("unchecked")
    static List<Object> choices(Object entry) {
        if (entry instanceof ValidatedChoice<?>) {
            try {
                Field f = ValidatedChoice.class.getDeclaredField("choices");
                f.setAccessible(true);
                return new ArrayList<>((List<Object>) f.get(entry));
            } catch (Throwable ignored) {
                // below
            }
        }
        Object v = get(entry);
        if (v instanceof Enum<?> e) return new ArrayList<>(List.of(e.getDeclaringClass().getEnumConstants()));
        return List.of(v);
    }

    /// A choice as it reads: its translation when it has one, else its own name ("TOP_LEFT" → "Top left").
    static String choiceName(Object v) {
        if (v == null) return "";
        if (v instanceof me.fzzyhmstrs.fzzy_config.util.EnumTranslatable t && v instanceof Enum<?> e) {
            String key = t.prefix() + "." + e.name();
            if (net.minecraft.locale.Language.getInstance().has(key)) return I18n.get(key);
        }
        String s = v.toString();
        if (v instanceof Enum<?> e && s.equals(e.name())) {
            if (s.equals("FOE")) return s;
            String w = s.replace('_', ' ').toLowerCase(Locale.ROOT);
            return Character.toUpperCase(w.charAt(0)) + w.substring(1);
        }
        return s;
    }

    static String number(Object v, Node n) {
        String s;
        if (v instanceof Float || v instanceof Double) {
            s = String.format(Locale.ROOT, "%.2f", ((Number) v).doubleValue()).replaceAll("\\.?0+$", "");
        } else if (v instanceof Integer i && n.name.contains("(seconds ahead") && i > 0) {
            // "1:30" for 90 seconds
            s = String.format(Locale.ROOT, "%d:%02d", i / 60, i % 60);
        } else s = String.valueOf(v);
        // (a variant's own pulse strength at 0: as strong as the rest)
        if (n.fieldName.startsWith("variantPulse") && n.fieldName.endsWith("Strength") && s.equals("0")) return "Same";
        return n.name.contains("%") ? s + "%" : s;
    }

    enum Kind { TOGGLE, SLIDER, CYCLE, TEXT, KEY, OPEN, COLOR }

    /// The colour settings (every HUD setting kept as "#RRGGBB" text: XP bars, borders, boxes, the catch ring...),
    /// which get a colour wheel.
    private static java.util.Set<Object> colourEntries;

    static boolean colourEntry(Object entry) {
        var c = dannypx.foe.config.Configs.hudConfig;
        if (c == null || !(entry instanceof me.fzzyhmstrs.fzzy_config.validation.misc.ValidatedString)) return false;
        if (colourEntries == null) {
            java.util.Set<Object> found = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
            for (Object config : new Object[]{c, dannypx.foe.config.Configs.rendererConfig}) {
                if (config == null) continue;
                for (java.lang.reflect.Field f : config.getClass().getFields()) {
                    if (!f.getName().endsWith("Color") || f.getType() != me.fzzyhmstrs.fzzy_config.validation.misc.ValidatedString.class) continue;
                    try {
                        found.add(f.get(config));
                    } catch (IllegalAccessException ignored) {
                        // not one then
                    }
                }
            }
            colourEntries = found;
        }
        return colourEntries.contains(entry);
    }

    /// The colour a colour setting has when it's left at Default (the part's own).
    static int ownColour(Object entry) {
        var c = dannypx.foe.config.Configs.hudConfig;
        if (entry == c.catchPopupBorderColor) return 0xFFD866;
        if (entry == c.petPopupBorderColor) return 0xFFD866;
        if (entry == dannypx.foe.config.Configs.rendererConfig.petEquippedMarkerColor) return 0xF2B33D;
        if (entry == dannypx.foe.config.Configs.rendererConfig.equippedPetRingColor) return 0xFFAA00;
        if (entry == dannypx.foe.config.Configs.rendererConfig.fishingLineColor) return 0x000000;
        if (entry == c.catchRingComingColor) return 0x7CD8FF;
        if (entry == c.variantAlbinoColor) return dannypx.foe.handler.renderer.VariantPulse.Variant.ALBINO.rgb;
        if (entry == c.variantMelanisticColor) return dannypx.foe.handler.renderer.VariantPulse.Variant.MELANISTIC.rgb;
        if (entry == c.variantTrophyColor) return dannypx.foe.handler.renderer.VariantPulse.Variant.TROPHY.rgb;
        if (entry == c.variantFabledColor) return dannypx.foe.handler.renderer.VariantPulse.Variant.FABLED.rgb;
        if (entry == c.bigCatchFabledColor) return dannypx.foe.handler.renderer.BigCatchMoment.Kind.FABLED.colourIgnoringOwn();
        if (entry == c.bigCatchTrophyColor) return dannypx.foe.handler.renderer.BigCatchMoment.Kind.TROPHY.colourIgnoringOwn();
        if (entry == c.bigCatchAlbinoColor) return dannypx.foe.handler.renderer.BigCatchMoment.Kind.ALBINO.colourIgnoringOwn();
        if (entry == c.bigCatchMelanisticColor) return dannypx.foe.handler.renderer.BigCatchMoment.Kind.MELANISTIC.colourIgnoringOwn();
        if (entry == c.bigCatchMythicalColor) return dannypx.foe.handler.renderer.BigCatchMoment.Kind.MYTHICAL.rgb;
        if (entry == c.bigCatchGiganticColor) return dannypx.foe.handler.renderer.BigCatchMoment.Kind.GIGANTIC.rgb;
        if (entry == c.bigCatchLegendaryColor) return dannypx.foe.handler.renderer.BigCatchMoment.Kind.LEGENDARY.rgb;
        if (entry == c.catchRingReelColor) return 0x7CF07C;
        if (entry == c.profileElementBorderColor) return 0xE8B54A;
        var rc = dannypx.foe.config.Configs.rendererConfig;
        if (entry == c.petElementBorderColor) return 0x55FFFF;
        if (entry == c.locationElementBorderColor) return 0x55AAFF;
        if (entry == c.foeRHotbarBorderColor) return 0x6B4A2B;
        if (entry == c.profileElementBoxColor || entry == c.petElementBoxColor || entry == c.locationElementBoxColor
                || entry == c.foeRHotbarBoxColor) return 0x101418;
        if (dannypx.foe.screens.element.hud.GameXpBar.gameStyle()) return dannypx.foe.screens.element.hud.GameXpBar.FILL;
        return entry == c.profileElementXpBarColor ? 0xFFD866 : 0x7CF07C;
    }

    static Kind kind(Object entry) {
        if (entry instanceof ValidatedBoolean) return Kind.TOGGLE;
        if (colourEntry(entry)) return Kind.COLOR;
        if (entry instanceof ValidatedEnum<?> || entry instanceof ValidatedChoice<?>) return Kind.CYCLE;
        if (entry instanceof ValidatedKeybind) return Kind.KEY;
        if (entry instanceof ValidatedString) return Kind.TEXT;
        if (entry instanceof ValidatedNumber<?>) {
            Object v = get(entry);
            double lo = min(entry), hi = max(entry);
            if (v instanceof Long || Double.isNaN(lo) || Double.isNaN(hi)) return Kind.TEXT;
            if ((v instanceof Integer || v instanceof Short) && hi - lo > 1000) return Kind.TEXT;
            if (hi - lo > 100000) return Kind.TEXT;
            return Kind.SLIDER;
        }
        return Kind.OPEN;
    }
    //endregion

    //region Look (the O menu's)
    static final int RIM = 0xFF2B4E6E, SIDEBAR = 0xFF071220, RULE = 0xFF1D3650, ACCENT = 0xFF3FA9F5, TITLE = 0xFFEAF4FF,
            TEXT = 0xFFC9D7E6, SOFT = 0xFFB0C3D5, DIM = 0xFF8AA0B6, OFF = 0xFF55687B, PANEL = 0xFF101F32, HOT = 0xFF172C45,
            WELL = 0xFF0B1724, EDGE = 0xFF2D4C6A;
    private static final int GAP = FoeMainScreen.GAP, PAD = FoeMainScreen.PAD, SIDE_W = FoeMainScreen.SIDE_W, FOOT = FoeMainScreen.FOOT, HEADER = 44;

    /// The topics' banners, one under the other (drawn for this height): HUDs, catches, chat, items, world, money, keys, game.
    private static final net.minecraft.resources.Identifier SCENES = net.minecraft.resources.Identifier.fromNamespaceAndPath(dannypx.foe.FishOnMCExtras.MOD_ID, "textures/gui/settings_scenes.png");
    private static final int SCENE_W = 572, SCENE_ROWS = 8;

    static void box(GuiGraphicsExtractor g, int x, int y, int w, int h, int edge, int fill) {
        FoeMainScreen.box(g, x, y, w, h, edge, fill);
    }

    private static Component bold(String s) {
        return Component.literal(s).withStyle(ChatFormatting.BOLD);
    }
    //endregion

    private final Screen parent;
    private final SettingsMap map = new SettingsMap(categories());
    /// The topic open last, kept while the game runs.
    private static String lastTopic = "HUDs";
    private SettingsMap.Topic topic;
    /// The page open, or null: its topic's cards.
    private SettingsMap.Page page;
    /// Opened straight on a page (from another screen): Esc closes it, rather than going to its topic's cards.
    private boolean direct = false;
    private int scroll = 0;
    private String search = "";
    private EditBox find;
    /// Set to jump to (and flash) one option once laid out.
    private SettingsMap.Line jumpTo, flash;
    private long flashUntil = 0L;

    // the window, the rail, the right side (left edge, width) and its body
    private int wx, wy, ww, wh, rail, cx, cw, bodyY, bodyH, rowsW;
    private boolean narrow;

    /// A heading in the body. `to`: the page it opens (over what a search found on it).
    private record Head(String text, int x, int y, int w, int colour, List<String> cols, int[][] colAt, SettingsMap.Page to) {}

    /// A card: a page of the topic.
    private record Card(SettingsMap.Page page, int x, int y, int w, int h, boolean words) {}

    /// One line as laid out: where it is (y from the top of what scrolls), its words, and its controls' {x, w}.
    private record Cell(SettingsMap.Line line, int x, int y, int w, int h, boolean grid, List<FormattedCharSequence> words, int[][] at) {}

    private final List<Head> heads = new ArrayList<>();
    private final List<Card> cards = new ArrayList<>();
    private final List<Cell> cells = new ArrayList<>();
    /// The boxes behind a section's lines: {x, y, w, h}.
    private final List<int[]> panels = new ArrayList<>();
    /// The lines between columns: {x, y, h}.
    private final List<int[]> rules = new ArrayList<>();
    private int contentH = 0;
    private final Map<Node, EditBox> boxes = new HashMap<>();
    /// The slider being dragged, and where it is: {x, w}.
    private Node dragging;
    private int[] dragAt;
    /// The key setting waiting for you to press its key (clicked), or null.
    private Node listening;

    public FoeSettingsScreen(Screen parent) {
        super(Component.literal("FOE+ Settings"));
        this.parent = parent;
        topic = map.topic(lastTopic);
        if (topic == null) topic = map.topics.getFirst();
        settle();
    }

    //region Opening it somewhere
    /// The settings, opened on the option (or group) holding `entry`: a setting, a config, or null for the start.
    public static FoeSettingsScreen at(Screen parent, Object entry) {
        FoeSettingsScreen s = new FoeSettingsScreen(parent);
        if (entry != null) s.select(entry);
        return s;
    }

    /// The settings with this typed in their search.
    static FoeSettingsScreen searching(Screen parent, String text) {
        FoeSettingsScreen s = new FoeSettingsScreen(parent);
        s.search = text;
        return s;
    }

    public static void open(Object entry) {
        Minecraft mc = Minecraft.getInstance();
        mc.gui.setScreen(at(mc.gui.screen(), entry));
    }

    /// Opens on the topic `name` ("HUDs", "Items"...), or the first one.
    public static void openCategory(String name) {
        Minecraft mc = Minecraft.getInstance();
        FoeSettingsScreen s = new FoeSettingsScreen(mc.gui.screen());
        SettingsMap.Topic t = s.map.topic(name.equalsIgnoreCase("HUD") ? "HUDs" : name);
        s.topic = t == null ? s.map.topics.getFirst() : t;
        s.page = null;
        s.settle();
        mc.gui.setScreen(s);
    }

    /// Opens on the page with the group `fieldName` of `config` (a HUD's).
    public void group(Config config, String fieldName) {
        SettingsMap.Page p = map.pageOfGroup(fieldName);
        if (p != null) straight(p);
    }

    private void select(Object entry) {
        Object start = map.startOf(entry);
        if (start instanceof SettingsMap.Topic t) {
            topic = t;
            page = null;
            settle();
            return;
        }
        SettingsMap.Page p = start instanceof SettingsMap.Page q ? q : map.pageOf(entry);
        if (p == null) return;
        straight(p);
        jumpTo = SettingsMap.lineOf(p, entry);
    }

    private void straight(SettingsMap.Page p) {
        topic = p.topic;
        page = p;
        direct = true;
    }

    /// A topic with one page opens on it.
    private void settle() {
        if (page == null && topic.pages().size() == 1) page = topic.pages().getFirst();
        lastTopic = topic.name;
    }

    private void show(SettingsMap.Topic t, SettingsMap.Page p) {
        topic = t;
        page = p;
        direct = false;
        scroll = 0;
        listening = null;
        settle();
        clearSearch();
        setFocused(null);
        layout();
    }

    private void clearSearch() {
        search = "";
        if (find != null && !find.getValue().isEmpty()) find.setValue("");
    }

    private boolean alone() {
        return topic.pages().size() == 1;
    }
    //endregion

    private boolean searching() {
        return !search.isBlank();
    }

    @Override
    protected void init() {
        int[] win = FoeMainScreen.windowAt(width, height);
        wx = win[0]; wy = win[1]; ww = win[2]; wh = win[3];
        rail = ww < 420 ? 96 : 112;
        cx = wx + rail + PAD;
        cw = ww - rail - 2 * PAD;
        narrow = cw < 480;
        bodyY = wy + PAD + HEADER + PAD;
        bodyH = wy + wh - 6 - FOOT - PAD - bodyY;
        preview = null;
        previewId = null;

        int y = wy + 9 + (logoH() > 0 ? logoH() + 6 : 0);
        boolean typing = find != null && find.isFocused();
        find = new EditBox(font, wx + 22, y + 6, rail - 32, 10, Component.literal("Search"));
        find.setBordered(false);
        find.setMaxLength(60);
        find.setHint(Component.literal("Search").withColor(DIM));
        find.setTextColor(TITLE);
        find.setValue(search);
        find.setResponder(t -> {
            if (t.equals(search)) return;
            search = t;
            scroll = 0;
            listening = null;
            layout();
        });
        addRenderableWidget(find);
        if (typing) setFocused(find);
        layout();
    }

    private int logoH() {
        return wh >= 300 ? (rail - 20) * FoeMainScreen.LOGO_H / FoeMainScreen.LOGO_W : 0;
    }

    //region Layout
    private void layout() {
        int flows = flow(narrow ? cw : hasPreview() ? cw - SIDE_W - PAD : cw);
        // it doesn't all fit: again, with room for the scroll bar
        if (flows > bodyH) flow((narrow || !hasPreview() ? cw : cw - SIDE_W - PAD) - 7);
        if (jumpTo != null) {
            for (Cell c : cells) if (c.line() == jumpTo) {
                scroll = Math.max(0, c.y() - bodyH / 3);
                flash = jumpTo;
                flashUntil = System.currentTimeMillis() + 2600L;
            }
            jumpTo = null;
        }
        scroll = Math.max(0, Math.min(scroll, contentH - bodyH));
        placeBoxes();
    }

    private int flow(int w) {
        for (EditBox b : boxes.values()) removeWidget(b);
        boxes.clear();
        heads.clear();
        cards.clear();
        cells.clear();
        panels.clear();
        rules.clear();
        rowsW = w;
        int y = searching() ? found(w) : page == null ? cardsOf(w) : sections(page.sections, w, 0, null);
        contentH = Math.max(0, y);
        return contentH;
    }

    /// The topic's cards, under their headings.
    private int cardsOf(int w) {
        // the ones for the other HUD style stay out of the way (the search still finds them)
        List<Object> all = new ArrayList<>(topic.cards);
        if (!dannypx.foe.screens.element.hud.FoeRBoxes.on()) all.removeIf(o -> o instanceof SettingsMap.Page p && p.foeR);
        else all.removeIf(o -> o instanceof SettingsMap.Page p && (p.id.equals("pet") || p.id.equals("topbar")));   // (FOE-R has its own boxes for these)
        if (!dannypx.foe.handler.store.HudStylePopups.fishFloats()) all.removeIf(o -> o instanceof SettingsMap.Page p && p.id.equals("fishpopup"));
        if (!dannypx.foe.handler.store.HudStylePopups.petFloats()) all.removeIf(o -> o instanceof SettingsMap.Page p && p.id.equals("petpopup"));
        List<Object> show = new ArrayList<>();
        for (int i = 0; i < all.size(); i++) if (all.get(i) instanceof SettingsMap.Page || i + 1 < all.size() && all.get(i + 1) instanceof SettingsMap.Page) show.add(all.get(i));
        int pages = 0, titles = 0, rows = 0, run = 0;
        for (Object o : show) if (o instanceof SettingsMap.Page) pages++;
        boolean many = pages > 14;
        int cols = many || pages > 10 ? (w >= 500 ? 3 : 2) : w >= 340 ? 2 : 1;
        for (Object o : show) {
            if (o instanceof SettingsMap.Page) { if (run++ % cols == 0) rows++; }
            else { titles++; run = 0; }
        }
        int h = many ? 30 : Math.max(38, Math.min(62, (bodyH - titles * 18 + GAP) / Math.max(1, rows) - GAP));
        int cardW = (w - (cols - 1) * GAP) / cols, y = 0, at = 0;
        for (Object o : show) {
            if (o instanceof String s) {
                if (at % cols != 0) y += h + GAP;
                at = 0;
                if (y > 0) y += 2;
                heads.add(new Head(s, 0, y, w, topic.colour, null, null, null));
                y += 14;
                continue;
            }
            // (one on its own before the headings: all the way across)
            if (many && at == 0 && y == 0 && show.size() > 1 && show.get(1) instanceof String) {
                cards.add(new Card((SettingsMap.Page) o, 0, y, w, 34, true));
                y += 34 + GAP;
                continue;
            }
            cards.add(new Card((SettingsMap.Page) o, at % cols * (cardW + GAP), y, cardW, h, !many));
            if (++at % cols == 0) y += h + GAP;
        }
        if (at % cols != 0) y += h + GAP;
        return y - GAP;
    }

    /// What the search finds: the pages, then the options, each under the page it's on.
    private int found(int w) {
        String[] words = search.trim().toLowerCase(Locale.ROOT).replace("colour", "color").split("\\s+");   // (found by either spelling)
        List<SettingsMap.Page> pages = new ArrayList<>();
        for (int pass = 0; pass < 2; pass++) for (SettingsMap.Topic t : map.topics) for (SettingsMap.Page p : t.pages())
            if (!pages.contains(p) && (pass == 0 ? in(words, p.name) : in(words, p.name + " " + p.words + " " + p.blurb))) pages.add(p);
        // sections with a line named so first, then the ones only their words or page say it
        List<SettingsMap.Section> first = new ArrayList<>(), then = new ArrayList<>();
        java.util.Set<Object> seen = new java.util.HashSet<>();
        for (int pass = 0; pass < 2; pass++) for (SettingsMap.Topic t : map.topics) for (SettingsMap.Page p : t.pages()) for (SettingsMap.Section s : p.sections) {
            SettingsMap.Section some = new SettingsMap.Section();
            some.name = s.name;
            some.page = p;
            some.heads = s.heads;
            for (SettingsMap.Line l : s.lines) {
                StringBuilder all = new StringBuilder(l.name);
                if (pass == 1) {
                    all.append(' ').append(l.desc).append(' ').append(s.name).append(' ').append(p.name).append(' ').append(t.name);
                    for (Node n : l.all()) all.append(' ').append(n.name).append(' ').append(n.desc);
                }
                Object key = l.nodes.isEmpty() ? l.name : l.nodes.getFirst();
                if (in(words, all.toString()) && seen.add(key)) some.lines.add(s.cols > 1 ? under(l, s.name) : l);
            }
            if (some.lines.isEmpty()) continue;
            // more of a page that's there already: with it
            SettingsMap.Section same = null;
            for (SettingsMap.Section o : pass == 0 ? first : then) if (o.page == p && o.heads == null && some.heads == null) same = o;
            if (same != null) same.lines.addAll(some.lines);
            else (pass == 0 ? first : then).add(some);
        }
        first.addAll(then);
        foundLines = seen.size();
        int y = 0;
        if (!pages.isEmpty()) {
            int cols = w >= 500 ? 3 : 2, cardW = (w - (cols - 1) * GAP) / cols, n = Math.min(pages.size(), cols * 2);
            for (int i = 0; i < n; i++) cards.add(new Card(pages.get(i), i % cols * (cardW + GAP), i / cols * (30 + GAP), cardW, 30, false));
            y = (n + cols - 1) / cols * (30 + GAP) + 2;
        }
        // (a word found nearly everywhere: the first of them, the rest once more is typed)
        int room = 60;
        List<SettingsMap.Section> some = new ArrayList<>();
        for (SettingsMap.Section s : first) {
            if (room <= 0) break;
            some.add(s);
            room -= s.lines.size();
        }
        return sections(some, w, y, words);
    }

    /// A line as the search shows it, away from its heading ("Moon"): the heading under its name ("Timers").
    private static SettingsMap.Line under(SettingsMap.Line l, String heading) {
        if (heading.isEmpty()) return l;
        SettingsMap.Line out = new SettingsMap.Line();
        out.nodes.addAll(l.nodes);
        out.placeY = l.placeY;
        out.name = l.name;
        out.desc = heading;
        out.link = l.link;
        out.button = l.button;
        return out;
    }

    private int foundLines = 0;

    private static boolean in(String[] words, String text) {
        String t = text.toLowerCase(Locale.ROOT).replace("colour", "color");
        for (String w : words) if (!t.contains(w)) return false;
        return true;
    }

    private int sections(List<SettingsMap.Section> all, int w, int y, String[] words) {
        for (SettingsMap.Section s : all) {
            int cols = words != null || s.heads != null ? 1 : s.cols;
            // (a narrow window: fewer side by side)
            boolean switches = true;
            for (SettingsMap.Line l : s.lines) if (l.nodes.size() != 1 || kind(l.nodes.getFirst().entry) != Kind.TOGGLE) switches = false;
            if (cols > 1) cols = Math.max(1, Math.min(cols, w / (switches ? s.cols == 3 ? 112 : 140 : 172)));
            int[][] at = columns(s, w, cols > 1 ? w / cols : w);
            String name = words != null ? s.page.topic.name + "  ›  " + s.page.name : s.name;
            if (!name.isEmpty() || s.heads != null) {
                if (y > 0) y += 9;
                heads.add(new Head(name, 0, y, w, words != null ? s.page.topic.colour : topic.colour, s.heads, at, words != null ? s.page : null));
                y += 13;
            } else if (y > 0) y += 3;
            int from = y;
            if (cols > 1) {
                y += 3;
                int cellW = (w - 6) / cols, rowH = 20;
                // all switches: each before its name, so it's clear whose it is; else a line between the columns
                if (!switches) for (int i = 1; i < cols; i++) rules.add(new int[]{3 + i * cellW, y + 2, (s.lines.size() + cols - 1 - i) / cols * rowH - 4});
                for (int i = 0; i < s.lines.size(); i++) {
                    SettingsMap.Line l = s.lines.get(i);
                    int x = 3 + i % cols * cellW;
                    cells.add(cell(l, x, y + i / cols * rowH, cellW, rowH, true, List.of(), switches ? new int[][]{{x + 6, 24}} : columnsOf(l, x + cellW - 9, true, cellW)));
                }
                y += (s.lines.size() + cols - 1) / cols * rowH + 3;
            } else {
                for (SettingsMap.Line l : s.lines) {
                    int[][] mine = s.heads != null && l.link == null ? at : columnsOf(l, w - 8, false, w);
                    int left = w;
                    for (int[] c : mine) if (c != null) left = Math.min(left, c[0]);
                    // (side by side on a wider window: just the names here too, the rest when pointed at)
                    int room = Math.max(60, left - 8 - 22);
                    List<FormattedCharSequence> desc = l.desc.isEmpty() || words == null && s.cols > 1 ? List.of() : font.split(Component.literal(l.desc), room);
                    if (desc.size() > 2) desc = List.of(desc.getFirst(), Component.literal(fit(rest(desc, 1), room)).getVisualOrderText());
                    int h = desc.isEmpty() ? 22 : 21 + desc.size() * 10;
                    cells.add(cell(l, 0, y, w, h, false, desc, mine));
                    y += h;
                }
            }
            panels.add(new int[]{0, from, w, y - from});
        }
        return y;
    }

    /// The words of these lines from the `from`th on, as one.
    private static String rest(List<FormattedCharSequence> lines, int from) {
        StringBuilder b = new StringBuilder();
        for (int i = from; i < lines.size(); i++) {
            if (i > from && !b.isEmpty() && b.charAt(b.length() - 1) != ' ') b.append(' ');
            lines.get(i).accept((at, st, cp) -> { b.appendCodePoint(cp); return true; });
        }
        return b.toString();
    }

    private Cell cell(SettingsMap.Line l, int x, int y, int w, int h, boolean grid, List<FormattedCharSequence> words, int[][] at) {
        for (Node n : l.nodes) if (n != null && kind(n.entry) == Kind.TEXT && !boxes.containsKey(n)) {
            EditBox b = new EditBox(font, 0, 0, 60, 14, Component.literal(l.name));
            b.setMaxLength(4096);
            b.setBordered(false);
            Object v = get(n.entry);
            b.setValue(v == null ? "" : String.valueOf(v));
            b.moveCursorToStart(false);
            b.setResponder(t -> typed(n, b, t));
            boxes.put(n, b);
            addRenderableWidget(b);
        }
        return new Cell(l, x, y, w, h, grid, words, at);
    }

    /// How wide an option's control is.
    private int controlW(Node n, SettingsMap.Line l, boolean grid, int room) {
        return switch (kind(n.entry)) {
            case TOGGLE -> pulseVariant(n.entry) != null ? 40 : 24;
            case SLIDER -> l.placeY != null ? font.width("100%, 100%") + 52 : grid ? Math.min(104, room / 2 + 4) : l.nodes.size() > 1 ? (room < 340 ? 66 : 84) : 118;
            case CYCLE -> {
                int most = 40;
                for (Object c : choices(n.entry)) most = Math.max(most, font.width(choiceName(c)));
                yield Math.min(grid ? room / 2 : 150, most + 28);
            }
            case TEXT -> get(n.entry) instanceof Number ? 66 : 150;
            case KEY -> grid ? Math.min(110, room / 2) : 110;
            case COLOR -> grid || room < 340 ? 70 : 78;
            case OPEN -> 50;
        };
    }

    /// A line's controls from the right: each {x, w}, or null for a gap.
    private int[][] columnsOf(SettingsMap.Line l, int right, boolean grid, int room) {
        if (l.link != null) {
            int bw = Math.max(64, font.width(l.button) + 16);
            return new int[][]{{right - bw, bw}};
        }
        int[][] out = new int[l.nodes.size()][];
        for (int i = l.nodes.size() - 1; i >= 0; i--) {
            Node n = l.nodes.get(i);
            if (n == null) continue;
            int cwid = controlW(n, l, grid, room);
            out[i] = new int[]{right - cwid, cwid};
            right -= cwid + 10;
        }
        return out;
    }

    /// The columns of a section with headings: each as wide as its heading or widest control.
    private int[][] columns(SettingsMap.Section s, int w, int room) {
        if (s.heads == null) return null;
        int n = s.heads.size(), right = w - 8;
        int[][] out = new int[n][];
        for (int i = n - 1; i >= 0; i--) {
            int most = font.width(s.heads.get(i));
            for (SettingsMap.Line l : s.lines) if (i < l.nodes.size() && l.nodes.get(i) != null) most = Math.max(most, controlW(l.nodes.get(i), l, false, room));
            out[i] = new int[]{right - most, most};
            right -= most + 14;
        }
        return out;
    }

    private void typed(Node n, EditBox b, String t) {
        Object cur = get(n.entry);
        Object value = t;
        try {
            if (cur instanceof Long) value = Long.parseLong(t.trim().replace(",", ""));
            else if (cur instanceof Integer) value = Integer.parseInt(t.trim().replace(",", ""));
            else if (cur instanceof Float) value = Float.parseFloat(t.trim());
            else if (cur instanceof Double) value = Double.parseDouble(t.trim());
        } catch (NumberFormatException e) {
            b.setTextColor(0xFFFF6B6B);
            return;
        }
        if (n.entry instanceof ValidatedNumber<?>) {
            double lo = min(n.entry), hi = max(n.entry), d = ((Number) value).doubleValue();
            if ((!Double.isNaN(lo) && d < lo) || (!Double.isNaN(hi) && d > hi)) {
                b.setTextColor(0xFFFF6B6B);
                return;
            }
        }
        b.setTextColor(0xFFE0E0E0);
        set(n, value);
    }

    /// Puts each text box on its line (hidden when its line is scrolled out of view).
    private void placeBoxes() {
        for (Cell c : cells) for (int i = 0; i < c.line().nodes.size(); i++) {
            EditBox b = c.line().nodes.get(i) == null ? null : boxes.get(c.line().nodes.get(i));
            if (b == null) continue;
            int[] at = middle(c, i);
            int y = bodyY + c.y() - scroll + (c.h() - 14) / 2;
            // (its own words only: the box round them is drawn with the other controls)
            b.setX(cx + at[0] + 4);
            b.setY(y + 3);
            b.setWidth(at[1] - 8);
            b.setHeight(9);
            b.visible = y + 3 >= bodyY && y + 12 <= bodyY + bodyH;
        }
    }

    /// Where a control is in its column: in its middle, as wide as it wants.
    private int[] middle(Cell c, int i) {
        int[] at = c.at()[i];
        Node n = c.line().nodes.get(i);
        int w = Math.min(at[1], controlW(n, c.line(), c.grid(), c.w()));
        return new int[]{at[0] + (at[1] - w) / 2, w};
    }
    //endregion

    //region The HUD's own look, beside its options
    private dannypx.foe.screens.element.Element preview;
    private String previewId;

    private boolean hasPreview() {
        return !searching() && page != null && (page.id.equals("pulse") || element(page.id, true) != null);
    }

    /// A page's HUD, as the HUD Editor shows it (only `there`: whether it has one, without making it).
    private static dannypx.foe.screens.element.Element element(String id, boolean there) {
        java.util.function.Supplier<dannypx.foe.screens.element.Element> make = switch (id) {
            case "stats" -> () -> new dannypx.foe.screens.element.hud.StatsPanelElement(true);
            case "session" -> () -> new dannypx.foe.screens.element.hud.SessionStatsPanelElement(true);
            case "lastcaught" -> () -> new dannypx.foe.screens.element.hud.LastCaughtPanelElement(true);
            case "contest" -> () -> new dannypx.foe.screens.element.hud.ContestPanelElement(true);
            case "quests" -> () -> new dannypx.foe.screens.element.hud.QuestPanelElement(true);
            case "daily" -> () -> new dannypx.foe.screens.element.hud.DailyQuestPanelElement(true);
            case "pet" -> () -> new dannypx.foe.screens.element.hud.PetPanelElement(true);
            case "bait" -> () -> new dannypx.foe.screens.element.hud.BaitPanelElement(true);
            case "luck" -> () -> new dannypx.foe.screens.element.hud.LuckScalePanelElement(true);
            case "power" -> () -> new dannypx.foe.screens.element.hud.PowerPanelElement(true);
            case "events" -> () -> new dannypx.foe.screens.element.hud.EventsPanelElement(true);
            case "alerts" -> () -> new dannypx.foe.screens.element.hud.AlertPanelElement(true);
            case "timers" -> () -> new dannypx.foe.screens.element.hud.TimersPanelElement(true);
            case "christmas" -> () -> new dannypx.foe.screens.element.hud.SeasonEventPanelElement(true);
            case "candycanes" -> () -> new dannypx.foe.screens.element.hud.CandyCanePanelElement(true);
            case "minievent" -> () -> new dannypx.foe.screens.element.hud.MiniEventPanelElement(true);
            case "community" -> () -> new dannypx.foe.screens.element.hud.CommunityPanelElement(true);
            case "social" -> () -> new dannypx.foe.screens.element.hud.CrewPanelElement(true);
            case "chummer" -> () -> new dannypx.foe.screens.element.hud.ChummerPanelElement(true);
            case "fps" -> () -> new dannypx.foe.screens.element.hud.FpsPanelElement(true);
            case "instance" -> () -> new dannypx.foe.screens.element.hud.InstancePanelElement(true);
            case "gear" -> () -> new dannypx.foe.screens.element.hud.GearWarningPanelElement(true);
            case "invwarning" -> () -> new dannypx.foe.screens.element.hud.InventoryWarningPanelElement(true);
            case "notices" -> () -> new dannypx.foe.screens.element.hud.NotifierElement(true);
            case "fishpopup" -> () -> new dannypx.foe.screens.element.hud.CatchPopupElement(true);
            case "petpopup" -> () -> new dannypx.foe.screens.element.hud.PetPopupElement(true);
            default -> null;
        };
        if (make == null) return null;
        if (there) return NONE;
        try {
            return make.get();
        } catch (RuntimeException e) {
            dannypx.foe.handler.logic.LoggerHandler.info("Settings: no preview of " + id + ": " + e);
            return null;
        }
    }

    private static final dannypx.foe.screens.element.Element NONE = new dannypx.foe.screens.element.Element(0, 0, 0f, 0f, dannypx.foe.type.Alignment.TOP_LEFT, Component.empty(), true) {};

    private void drawPreview(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        int x = cx + cw - SIDE_W, w = SIDE_W, h = bodyH;
        g.fill(x, bodyY, x + w, bodyY + h, PANEL);
        g.fill(x, bodyY, x + w, bodyY + 2, topic.colour);
        g.text(font, bold("How it looks"), x + 9, bodyY + 9, TITLE, false);
        int ax = x + 6, ay = bodyY + 24, aw = w - 12, ah = h - 30;
        // a lake at dusk behind it, as it'd sit over the game
        g.enableScissor(ax, ay, ax + aw, ay + ah);
        g.fillGradient(ax, ay, ax + aw, ay + ah * 3 / 5, 0xFF2A4C72, 0xFF6F8FA0);
        g.fillGradient(ax, ay + ah * 3 / 5, ax + aw, ay + ah, 0xFF2C6377, 0xFF17384C);
        if (page.id.equals("pulse")) {
            var v = pulsed == null ? dannypx.foe.handler.renderer.VariantPulse.Variant.CANDY_CANE : pulsed;
            int ph = aw * 9 / 16;
            dannypx.foe.handler.renderer.VariantPulse.preview(g, v, ax, ay + 8, aw, ph);
            String name = switch (v) {
                case ALBINO -> "Albino"; case MELANISTIC -> "Melanistic"; case TROPHY -> "Trophy";
                case FABLED -> "Fabled"; case CANDY_CANE -> "Candy Cane";
            };
            g.centeredText(font, name + " · " + dannypx.foe.handler.renderer.VariantPulse.strength(v) + "%", ax + aw / 2, ay + ph + 16, TITLE);
            g.centeredText(font, "Point at another", ax + aw / 2, ay + ph + 30, SOFT);
            g.centeredText(font, "to see its pulse", ax + aw / 2, ay + ph + 40, SOFT);
            g.disableScissor();
            return;
        }
        if (!page.id.equals(previewId)) {
            previewId = page.id;
            preview = element(page.id, false);
        }
        boolean off = page.on != null && !Boolean.TRUE.equals(get(page.on.entry));
        int pw = 0;
        if (preview != null) try {
            preview.alignment = dannypx.foe.type.Alignment.TOP_LEFT;
            if (preview instanceof dannypx.foe.screens.element.hud.PanelElement p) p.showAlone = true;
            preview.xPos = 0;
            preview.yPos = 0;
            int ew = Math.max(1, preview.width), eh = Math.max(1, preview.height);
            float s = Math.min(1f, Math.min((aw - 6) / (float) ew, (ah - 6) / (float) eh));
            // (whole pixels where that isn't much smaller)
            float gui = (float) MenuScale.gui(), whole = (float) Math.floor(s * gui + 0.001f) / gui;
            if (whole >= s * 0.86f) s = whole;
            g.pose().pushMatrix();
            g.pose().translate(Math.round(ax + (aw - ew * s) / 2f), Math.round(ay + (ah - eh * s) / 2f));
            g.pose().scale(s, s);
            // (one that isn't there now doesn't say how big it is)
            boolean panel = preview instanceof dannypx.foe.screens.element.hud.PanelElement;
            if (panel) preview.width = 0;
            // (the pop-ups are drawn round their middle)
            if (page.id.endsWith("popup")) g.pose().translate(ew / 2f, 0);
            preview.render(g);
            g.pose().popMatrix();
            pw = preview.width;
            if (pw == 0) preview.width = ew;
        } catch (RuntimeException e) {
            dannypx.foe.handler.logic.LoggerHandler.info("Settings: couldn't draw " + page.id + ": " + e);
            preview = null;
        }
        if (off) {
            g.fill(ax, ay, ax + aw, ay + ah, 0xF0071220);
            g.centeredText(font, bold("It's off"), ax + aw / 2, ay + ah / 2 - 18, TITLE);
            int[] r = turnOnAt();
            boolean hot = over(mouseX, mouseY, r[0], r[1], r[2], r[3]);
            StudioScreen.paint(g, font, r[0], r[1], r[2], r[3], "Turn it on", false, true, true, hot);
        } else if (pw <= 0) {
            boolean in = page.id.equals("invwarning");
            g.centeredText(font, in ? "It shows in the" : "Nothing on it", ax + aw / 2, ay + ah / 2 - 9, SOFT);
            g.centeredText(font, in ? "Wrong Gear box now" : "right now", ax + aw / 2, ay + ah / 2 + 1, SOFT);
        }
        g.disableScissor();
    }

    /// The variant whose line the mouse is on, for the pulse's preview.
    private dannypx.foe.handler.renderer.VariantPulse.Variant pulsed;

    private static dannypx.foe.handler.renderer.VariantPulse.Variant pulseVariant(Object entry) {
        var c = dannypx.foe.config.Configs.hudConfig;
        if (entry == c.variantPulseAlbino) return dannypx.foe.handler.renderer.VariantPulse.Variant.ALBINO;
        if (entry == c.variantPulseMelanistic) return dannypx.foe.handler.renderer.VariantPulse.Variant.MELANISTIC;
        if (entry == c.variantPulseTrophy) return dannypx.foe.handler.renderer.VariantPulse.Variant.TROPHY;
        if (entry == c.variantPulseFabled) return dannypx.foe.handler.renderer.VariantPulse.Variant.FABLED;
        if (entry == c.variantPulseCandyCane) return dannypx.foe.handler.renderer.VariantPulse.Variant.CANDY_CANE;
        return null;
    }
    //endregion

    //region Drawing
    private boolean over(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    private boolean inBody(double mx, double my) {
        return over(mx, my, cx, bodyY, rowsW, bodyH);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        g.fill(0, 0, width, height, 0x50000000);
        for (int i = 1; i <= 5; i++) box(g, wx - 2 - i, wy - i, ww + 4 + 2 * i, wh + 4 + 2 * i, ((int) (0x30 * (1 - i / 6f))) << 24, 0);
        box(g, wx - 2, wy - 2, ww + 4, wh + 4, FoeMainScreen.EDGE, RIM);
        box(g, wx - 1, wy - 1, ww + 2, wh + 2, RIM, 0xFF0B1828);
        g.fill(wx, wy, wx + rail, wy + wh, SIDEBAR);
        drawRail(g, mouseX, mouseY);
        drawHeader(g, mouseX, mouseY);

        pulsed = null;
        tip = null;
        g.enableScissor(cx - 1, bodyY, cx + rowsW + 1, bodyY + bodyH);
        int off = bodyY - scroll;
        for (int[] p : panels) if (seen(p[1], p[3])) g.fill(cx + p[0], off + p[1], cx + p[0] + p[2], off + p[1] + p[3], PANEL);
        for (int[] p : rules) g.fill(cx + p[0], off + p[1], cx + p[0] + 1, off + p[1] + p[2], RULE);
        for (Head h : heads) if (seen(h.y(), 12)) drawHead(g, h, off + h.y(), mouseX, mouseY);
        for (Card c : cards) if (seen(c.y(), c.h())) drawCard(g, c, off + c.y(), mouseX, mouseY);
        for (Cell c : cells) if (seen(c.y(), c.h())) drawCell(g, c, off + c.y(), mouseX, mouseY);
        g.disableScissor();
        if (searching() && cards.isEmpty() && cells.isEmpty()) {
            g.centeredText(font, "Nothing here is called that", cx + cw / 2, bodyY + bodyH / 2 - 10, TEXT);
            g.centeredText(font, "Try one word, like moon, badge or tip", cx + cw / 2, bodyY + bodyH / 2 + 2, DIM);
        }
        if (contentH > bodyH) {
            int x = cx + rowsW + 4, th = Math.max(16, bodyH * bodyH / contentH), ty = bodyY + (bodyH - th) * scroll / (contentH - bodyH);
            g.fill(x, bodyY, x + 3, bodyY + bodyH, SIDEBAR);
            g.fill(x, ty, x + 3, ty + th, 0xFF3E6C94);
        }
        if (hasPreview() && !narrow) drawPreview(g, mouseX, mouseY);
        drawFooter(g, mouseX, mouseY);
        super.extractRenderState(g, mouseX, mouseY, delta);   // the search and text boxes
        // (once the mouse has rested on something, so words don't jump over what you're reading)
        long now = net.minecraft.util.Util.getMillis();
        if (Math.abs(mouseX - tipX) + Math.abs(mouseY - tipY) > 2) {
            tipX = mouseX;
            tipY = mouseY;
            tipFrom = now;
        }
        if (tip != null && now - tipFrom > 550) g.setTooltipForNextFrame(font, tip, mouseX, mouseY);
    }

    private List<FormattedCharSequence> tip;
    private int tipX, tipY;
    private long tipFrom = 0L;

    private void tip(String title, String text) {
        tip = new ArrayList<>();
        if (!title.isEmpty()) tip.add(bold(title).getVisualOrderText());
        if (!text.isEmpty()) tip.addAll(font.split(Component.literal(text), 230));
    }

    private boolean seen(int y, int h) {
        return y + h > scroll && y < scroll + bodyH;
    }

    private void drawRail(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        int lh = logoH(), y = wy + 9;
        if (lh > 0) {
            FoeMainScreen.logo(g, wx + 10, y, rail - 20, lh);
            y += lh + 6;
        }
        box(g, wx + 6, y, rail - 12, 20, find.isFocused() ? ACCENT : EDGE, 0xFF12263B);
        FoeMainScreen.lens(g, wx + 11, y + 6, DIM);
        if (wh >= 300) {
            g.text(font, "Settings", wx + 8, wy + wh - 14, DIM, false);
            String v = FoeMainScreen.version();
            g.text(font, v, wx + rail - 8 - font.width(v), wy + wh - 14, DIM, false);
        }
        for (int i = 0; i < map.topics.size(); i++) {
            SettingsMap.Topic t = map.topics.get(i);
            int[] r = tabAt(i);
            boolean on = t == topic && !searching(), hot = over(mouseX, mouseY, r[0], r[1], r[2], r[3]);
            if (on) {
                g.fill(r[0], r[1], r[0] + r[2], r[1] + r[3], t.dark);
                g.fill(r[0], r[1], r[0] + 2, r[1] + r[3], t.colour);
            } else if (hot) g.fill(r[0], r[1], r[0] + r[2], r[1] + r[3], 0xFF12263B);
            int room = Math.min(24, r[3] - 2);
            FoeMainScreen.picture(g, t.icon, r[0] + 5, r[1] + (r[3] - room) / 2, room);
            g.text(font, on ? bold(t.name) : Component.literal(t.name), r[0] + 10 + room, r[1] + (r[3] - 8) / 2 + 1, on ? 0xFFFFFFFF : hot ? TITLE : TEXT, false);
        }
    }

    /// A topic's tab: {x, y, w, h}.
    private int[] tabAt(int i) {
        int y = wy + 9 + (logoH() > 0 ? logoH() + 6 : 0) + 28, n = map.topics.size();
        int h = Math.max(14, Math.min(30, (wy + wh - (wh >= 300 ? 18 : 4) - y) / n - 3));
        return new int[]{wx + 6, y + i * (h + 3), rail - 12, h};
    }

    private boolean back() {
        return page != null && !searching() && !alone();
    }

    private void drawHeader(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        int y = wy + PAD;
        SettingsMap.Topic t = searching() ? null : topic;
        int colour = t == null ? ACCENT : t.colour;
        // (its right end, on a narrower window)
        g.blit(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED, SCENES, cx, y, SCENE_W - cw, (t == null ? SCENE_ROWS - 1 : t.scene) * HEADER, cw, HEADER, SCENE_W, SCENE_ROWS * HEADER);
        g.fill(cx, y + HEADER - 2, cx + cw, y + HEADER, colour);

        int tx = cx + 10, right = cx + cw - 10;
        if (back()) tx = cx + 32;
        String title = searching() ? "Search" : page != null ? page.name : topic.name;
        String blurb = searching() ? foundLines == 0 ? "No settings for \"" + search.trim() + "\"" : foundLines + (foundLines == 1 ? " setting for \"" : " settings for \"") + search.trim() + "\""
                : page != null ? page.blurb : topic.blurb;
        if (page != null && !searching()) {
            tx += 36;
        }
        Node sw = searching() || page == null ? null : page.on;
        if (sw != null) {
            int[] r = switchAt();
            right = r[0] - 8;
        }
        int room = right - tx;
        // the words keep left of the picture (its first 250 are left empty for them), on two lines when they need it
        int clear = Math.min(room, Math.max(190, cx + cw - SCENE_W + 250 - tx));
        List<FormattedCharSequence> says = font.split(Component.literal(blurb), clear);
        if (says.size() > 2) says = font.split(Component.literal(blurb), room);
        int wide = 0;
        for (FormattedCharSequence line : says) wide = Math.max(wide, font.width(line));
        // dark behind them, fading out after them
        int words = tx - cx + Math.min(room, Math.max(wide, font.width(bold(title)) * 2)) + 6;
        g.fill(cx, y, cx + words, y + HEADER - 2, 0xB0050D18);
        for (int i = 0; i < 80 && words + i < cw; i += 4) g.fill(cx + words + i, y, cx + Math.min(cw, words + i + 4), y + HEADER - 2, (int) (0xB0 * (1 - i / 80f)) << 24 | 0x050D18);
        if (page != null && !searching()) FoeMainScreen.picture(g, page.icon, tx - 36, y + 7, 28);
        if (back()) {
            boolean hot = over(mouseX, mouseY, cx, y, 24, HEADER - 2);
            g.fill(cx, y, cx + 24, y + HEADER - 2, hot ? 0xC03E6C94 : 0x90071220);
            for (int i = 0; i < 5; i++) for (int d = -1; d <= 1; d += 2) g.fill(cx + 9 + i, y + 20 + d * i, cx + 11 + i, y + 22 + d * i, hot ? 0xFFFEFEFE : TEXT);
            if (hot) tip("", "Back to " + topic.name);
        }
        if (sw != null) {
            int[] r = switchAt();
            boolean on = Boolean.TRUE.equals(get(sw.entry)), hot = over(mouseX, mouseY, r[0], r[1], r[2], r[3]);
            // a button of its own, so it stands out from the picture
            for (int i = 1; i <= 3; i++) g.fill(r[0] - i, r[1] - i, r[0] + r[2] + i, r[1] + r[3] + i, 0x50050D18);
            g.fill(r[0], r[1], r[0] + r[2], r[1] + r[3], hot ? 0xFFFEFEFE : on ? 0xFF4CC46A : 0xFFB9C8D8);
            g.fill(r[0] + 1, r[1] + 1, r[0] + r[2] - 1, r[1] + r[3] - 1, hot ? 0xFF1D3A5A : 0xFF0B1828);
            String word = on ? "On" : "Off";
            g.text(font, bold(word), r[0] + 9, r[1] + 8, on ? 0xFF8FF0A8 : TEXT, false);
            ToggleSwitch.draw(g, r[0] + r[2] - 36, r[1] + 5, 28, 14, on, "head:" + page.name);
        }
        boolean big = font.width(bold(title)) * 2 <= room;
        if (big) {
            g.pose().pushMatrix();
            g.pose().translate(tx, says.size() > 1 ? y + 3 : y + 6);
            g.pose().scale(2f, 2f);
            g.text(font, bold(title), 0, 0, 0xFFFFFFFF, true);
            g.pose().popMatrix();
        } else g.text(font, bold(font.plainSubstrByWidth(title, room - 10)), tx, says.size() > 1 ? y + 7 : y + 10, 0xFFFFFFFF, true);
        for (int i = 0; i < Math.min(2, says.size()); i++) {
            int ly = y + (says.size() > 1 ? 21 + i * 10 : 27);
            if (i == 1 && says.size() > 2) g.text(font, fit(rest(says, 1), room), tx, ly, TITLE, true);
            else g.text(font, says.get(i), tx, ly, TITLE, true);
        }
        if (says.size() > 2 && over(mouseX, mouseY, tx, y + 4, room, HEADER - 8)) tip("", blurb);
    }

    /// The button on the preview of a page that's switched off.
    private int[] turnOnAt() {
        int w = font.width("Turn it on") + 24, x = cx + cw - SIDE_W, h = bodyH;
        return new int[]{x + (SIDE_W - w) / 2, bodyY + 24 + (h - 30) / 2 - 4, w, 18};
    }

    private int[] switchAt() {
        int w = 74;
        return new int[]{cx + cw - 8 - w, wy + PAD + 9, w, 24};
    }

    private String fit(String s, int room) {
        return font.width(s) <= room ? s : font.plainSubstrByWidth(s, Math.max(0, room - font.width("…"))).stripTrailing() + "…";
    }

    private void drawHead(GuiGraphicsExtractor g, Head h, int y, int mouseX, int mouseY) {
        int x = cx + h.x();
        boolean hot = h.to() != null && over(mouseX, mouseY, x, y, font.width(bold(h.text())), 11) && inBody(mouseX, mouseY);
        int room = h.w();
        if (h.cols() != null) for (int i = 0; i < h.cols().size(); i++) {
            int[] at = h.colAt()[i];
            String s = h.cols().get(i);
            g.text(font, s, cx + at[0] + (at[1] - font.width(s)) / 2, y + 2, DIM, false);
            room = Math.min(room, at[0] - 6);
        }
        Component name = bold(h.text());
        if (font.width(name) > room) name = Component.literal(fit(h.text(), room));
        g.text(font, name, x, y + 2, hot ? 0xFFFFFFFF : h.colour(), false);
        if (hot) {
            g.fill(x, y + 11, x + font.width(name), y + 12, 0xFFFEFEFE);
            tip("", "Open this page");
        }
    }

    private void drawCard(GuiGraphicsExtractor g, Card c, int y, int mouseX, int mouseY) {
        SettingsMap.Page p = c.page();
        int x = cx + c.x(), w = c.w(), h = c.h(), colour = p.topic.colour;
        boolean hot = over(mouseX, mouseY, x, y, w, h) && inBody(mouseX, mouseY);
        boolean on = p.on == null || Boolean.TRUE.equals(get(p.on.entry));
        int[] sw = p.on == null ? null : cardSwitch(c, y);
        boolean overSwitch = sw != null && hot && over(mouseX, mouseY, sw[0] - 4, sw[1] - 5, sw[2] + 8, sw[3] + 10);
        box(g, x, y, w, h, hot && !overSwitch ? colour : 0xFF23425F, hot && !overSwitch ? 0xFF1B3450 : on ? 0xFF14283F : 0xFF0F1D2E);
        int well = h >= 48 ? 38 : h >= 38 ? 30 : 24, pic = h >= 48 ? 28 : 24, in = (h - well) / 2;
        if (h >= 38) {
            g.fill(x + in, y + in, x + in + well, y + in + well, p.topic.dark);
            g.fill(x + in, y + in + well - 2, x + in + well, y + in + well, colour);
        }
        FoeMainScreen.picture(g, p.icon, x + in + (well - pic) / 2, y + in + (well - (h >= 38 ? 2 : 0) - pic) / 2, pic);
        int tx = x + in + well + 7, room = (sw == null ? x + w - 6 : sw[0] - 6) - tx;
        Component name = bold(p.name);
        if (font.width(name) > room) name = Component.literal(fit(p.name, room));
        List<FormattedCharSequence> lines = c.words() ? font.split(Component.literal(p.blurb), room) : List.of();
        int fits = Math.min(lines.size(), Math.max(0, (h - 8 - 11) / 10));
        int ty = y + (h - 9 - fits * 10) / 2 + 1;
        g.text(font, name, tx, ty, on ? TITLE : DIM, false);
        for (int i = 0; i < fits; i++) {
            if (i == fits - 1 && fits < lines.size()) {
                // the last line there's room for, with more to come
                g.text(font, fit(rest(lines, i), room), tx, ty + 11 + i * 10, on ? SOFT : DIM, false);
            } else g.text(font, lines.get(i), tx, ty + 11 + i * 10, on ? SOFT : DIM, false);
        }
        if (sw != null) {
            ToggleSwitch.draw(g, sw[0], sw[1], sw[2], sw[3], on, "card:" + p.name);
            if (overSwitch) tip("", on ? "Click to turn it off" : "Click to turn it on");
        }
        if (hot && !overSwitch && fits < Math.max(1, lines.size())) tip(p.name, p.blurb);
    }

    private int[] cardSwitch(Card c, int y) {
        return new int[]{cx + c.x() + c.w() - 32, y + c.h() / 2 - 6, 24, 12};
    }

    private static final String[] RESET = {"..###..", ".#...##", "#....##", "#...###", "#......", ".#...#.", "..###.."};

    /// Whether anything on a line isn't what FOE+ starts with.
    private static boolean changed(SettingsMap.Line l) {
        for (Node n : l.all()) {
            Object d = defaultOf(n.entry);
            if (d != null && !d.equals(get(n.entry))) return true;
        }
        return false;
    }

    /// Where a line's put-back button is (left of its controls), or null: no room, or nothing to put back.
    private int[] resetAt(Cell c, int y) {
        if (c.line().link != null || !changed(c.line())) return null;
        int left = cx + c.x() + c.w();
        for (int i = 0; i < c.at().length; i++) if (c.at()[i] != null && i < c.line().nodes.size() && c.line().nodes.get(i) != null) left = Math.min(left, cx + middle(c, i)[0]);
        if (left - 14 < cx + c.x() + 8 + font.width(c.line().name)) return null;
        return new int[]{left - 14, y + c.h() / 2 - 5, 11, 11};
    }

    private void drawCell(GuiGraphicsExtractor g, Cell c, int y, int mouseX, int mouseY) {
        SettingsMap.Line l = c.line();
        int x = cx + c.x(), w = c.w(), h = c.h();
        boolean live = inBody(mouseX, mouseY), hot = live && over(mouseX, mouseY, x, y, w, h);
        if (!c.grid()) for (int[] p : panels) if (c.y() > p[1] && c.y() < p[1] + p[3]) g.fill(x + 6, y, x + w - 6, y + 1, RULE);
        if (hot) g.fill(x, y + (c.grid() ? 0 : 1), x + w, y + h, HOT);
        if (l == flash && System.currentTimeMillis() < flashUntil) box(g, x, y, w, h, 0xFFFFD23F, 0x30FFD23F);
        int left = x + w;
        for (int[] a : c.at()) if (a != null) left = Math.min(left, cx + a[0]);
        // (a switch before its name: the name after it)
        boolean first = c.grid() && c.at()[0] != null && c.at()[0][0] == c.x() + 6;
        int tx = first ? x + 37 : x + 8, room = first ? x + w - 4 - tx : left - 6 - tx;
        String name = fit(l.name, room);
        int ty = y + (h - 9 - c.words().size() * 10) / 2 + 1;
        g.text(font, name, tx, ty, TITLE, false);
        for (int i = 0; i < c.words().size(); i++) g.text(font, c.words().get(i), tx, ty + 11 + i * 10, DIM, false);

        if (hot) {
            for (Node n : l.all()) if (pulseVariant(n.entry) != null) pulsed = pulseVariant(n.entry);
            int[] r = resetAt(c, y);
            if (r != null) {
                boolean on = over(mouseX, mouseY, r[0], r[1], r[2], r[3]);
                for (int j = 0; j < RESET.length; j++) for (int i = 0; i < 7; i++)
                    if (RESET[j].charAt(i) == '#') g.fill(r[0] + 2 + i, r[1] + 2 + j, r[0] + 3 + i, r[1] + 3 + j, on ? 0xFFFEFEFE : 0xFF6F8AA5);
                if (on) tip("", "Reset it");
            }
            // what there's no room to say on the line
            if (first || mouseX < left - 16) {
                String more = c.grid() || narrow ? l.desc.length() >= l.more().length() ? l.desc : l.more() : l.more();
                if (!more.isEmpty() || !name.equals(l.name)) tip(name.equals(l.name) ? "" : l.name, more);
            }
        }
        if (l.link != null) {
            int[] at = c.at()[0];
            button(g, cx + at[0], y + h / 2 - 8, at[1], 16, l.button, live, mouseX, mouseY);
            return;
        }
        for (int i = 0; i < l.nodes.size(); i++) if (l.nodes.get(i) != null) {
            int[] at = middle(c, i);
            control(g, l, l.nodes.get(i), cx + at[0], y + h / 2, at[1], live, mouseX, mouseY);
        }
    }

    /// An option's control, `w` wide with its middle at `mid`.
    private void control(GuiGraphicsExtractor g, SettingsMap.Line l, Node n, int x, int mid, int w, boolean live, int mouseX, int mouseY) {
        Object v = get(n.entry);
        boolean hot = live && over(mouseX, mouseY, x, mid - 8, w, 16);
        if (l.placeY != null) {
            String at = v + "%, " + get(l.placeY.entry) + "%";
            g.text(font, at, x + w - 48 - font.width(at), mid - 4, DIM, false);
            button(g, x + w - 44, mid - 8, 44, 16, "Move", live, mouseX, mouseY);
            return;
        }
        switch (kind(n.entry)) {
            case TOGGLE -> ToggleSwitch.draw(g, x + (w - 24) / 2, mid - 6, 24, 12, Boolean.TRUE.equals(v), n.entry);
            case CYCLE -> {
                box(g, x, mid - 7, w, 14, hot ? ACCENT : EDGE, WELL);
                boolean back = hot && mouseX < x + w / 2;
                for (int i = 0; i < 3; i++) for (int d = -1; d <= 1; d += 2) {
                    g.fill(x + 5 + i, mid + d * i, x + 6 + i, mid + 1 + d * i, back ? 0xFFFEFEFE : SOFT);
                    g.fill(x + w - 6 - i, mid + d * i, x + w - 5 - i, mid + 1 + d * i, hot && !back ? 0xFFFEFEFE : SOFT);
                }
                g.centeredText(font, fit(choiceName(v), w - 24), x + w / 2, mid - 4, TITLE);
            }
            case SLIDER -> {
                double lo = min(n.entry), hi = max(n.entry), d = ((Number) v).doubleValue();
                float frac = hi > lo ? (float) Math.max(0, Math.min(1, (d - lo) / (hi - lo))) : 0f;
                int t = w - 32, k = Math.round(t * frac);
                g.fill(x, mid - 1, x + t, mid + 1, 0xFF34506C);
                g.fill(x, mid - 1, x + k, mid + 1, ACCENT);
                box(g, x + k - 3, mid - 5, 6, 10, hot || dragging == n ? 0xFFFEFEFE : 0xFF7CC8FF, 0xFF3A92D6);
                String s = number(v, n);
                g.text(font, s, x + w - font.width(s), mid - 4, TITLE, false);
            }
            case KEY -> {
                boolean waiting = listening == n;
                box(g, x, mid - 7, w, 14, waiting || hot ? ACCENT : EDGE, WELL);
                if (waiting) {
                    if ((net.minecraft.util.Util.getMillis() / 400) % 2 == 0) g.centeredText(font, Component.literal("> Press a key <").withStyle(ChatFormatting.YELLOW), x + w / 2, mid - 4, TITLE);
                } else {
                    boolean none = v instanceof me.fzzyhmstrs.fzzy_config.screen.context.FzzyKeybindUnbound;
                    String key = none ? "Not set" : v instanceof me.fzzyhmstrs.fzzy_config.screen.context.FzzyKeybind kb ? kb.keybind().getString() : "?";
                    g.centeredText(font, fit(key, w - 6), x + w / 2, mid - 4, none ? OFF : TITLE);
                }
            }
            case COLOR -> {
                int rgb = dannypx.foe.screens.element.hud.GameXpBar.parse(String.valueOf(v));
                boolean own = rgb < 0;
                if (own) rgb = ownColour(n.entry);
                boolean none = own && (n.entry == dannypx.foe.config.Configs.hudConfig.catchPopupBorderColor || n.entry == dannypx.foe.config.Configs.hudConfig.petPopupBorderColor);
                box(g, x, mid - 7, w, 14, hot ? ACCENT : EDGE, WELL);
                g.fill(x + 2, mid - 5, x + 18, mid + 5, none ? WELL : dannypx.foe.helper.Swatch.solid(rgb));
                g.text(font, fit(none ? "No box" : own ? "Default" : String.format(Locale.ROOT, "#%06X", rgb), w - 23), x + 22, mid - 4, own ? DIM : TITLE, false);
            }
            case TEXT -> box(g, x, mid - 7, w, 14, boxes.get(n) != null && boxes.get(n).isFocused() || hot ? ACCENT : EDGE, WELL);
            case OPEN -> button(g, x, mid - 8, w, 16, "Open", live, mouseX, mouseY);
            default -> { }
        }
    }

    private void button(GuiGraphicsExtractor g, int x, int y, int w, int h, String s, boolean live, int mouseX, int mouseY) {
        boolean hot = live && over(mouseX, mouseY, x, y, w, h);
        box(g, x, y, w, h, hot ? 0xFF7CC8FF : 0xFF33597D, hot ? 0xFF2D5984 : 0xFF1E3D5E);
        g.centeredText(font, s, x + w / 2, y + (h - 8) / 2 + 1, hot ? 0xFFFFFFFF : TITLE);
    }

    /// The buttons along the bottom: {name, x, w}, left to right (Done is on its own at the right).
    private List<Object[]> footer() {
        List<Object[]> out = new ArrayList<>();
        List<String> names = new ArrayList<>();
        if (!searching() && page != null) names.add("Reset this page");
        if (!searching() && topic.name.equals("HUDs")) {
            names.add("Move HUDs");
            if (cw >= 330 || page == null) names.add("HUD Editor");
        }
        int x = cx;
        for (String s : names) {
            int w = font.width(s) + 16;
            if (x + w > cx + cw - 70) break;
            out.add(new Object[]{s, x, w});
            x += w + GAP;
        }
        return out;
    }

    private void drawFooter(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        int y = wy + wh - 6 - FOOT;
        int x = cx;
        for (Object[] b : footer()) {
            button(g, (int) b[1], y, (int) b[2], FOOT, (String) b[0], true, mouseX, mouseY);
            x = (int) b[1] + (int) b[2] + 8;
        }
        String hint = searching() ? "Esc clears the search" : page != null ? "" : "Click a card to open it";
        if (!hint.isEmpty() && x + font.width(hint) < cx + cw - 70) g.text(font, hint, x, y + 6, DIM, false);
        boolean hot = over(mouseX, mouseY, cx + cw - 64, y, 64, FOOT);
        box(g, cx + cw - 64, y, 64, FOOT, hot ? 0xFF7CC8FF : ACCENT, hot ? 0xFF3A92D6 : 0xFF2A78B8);
        g.fill(cx + cw - 63, y + 1, cx + cw - 1, y + 2, 0x40FFFFFF);
        g.centeredText(font, "Done", cx + cw - 32, y + 6, 0xFFFFFFFF);
    }
    //endregion

    //region Input
    private void click() {
        net.minecraft.client.gui.components.AbstractWidget.playButtonClickSound(minecraft.getSoundManager());
    }

    private void flip(Node n) {
        click();
        // all of FOE+ off: asks first
        if (n.entry == dannypx.foe.config.Configs.mainConfig.enableMod && Boolean.TRUE.equals(get(n.entry))) {
            minecraft.gui.setScreen(new net.minecraft.client.gui.screens.ConfirmScreen(yes -> {
                if (yes) set(n, false);
                minecraft.gui.setScreen(this);
            }, Component.literal("Turn all of FOE+ off?"), Component.literal("Nothing of it works until you turn it back on here (/foe config)."),
                    Component.literal("Turn it off").withStyle(ChatFormatting.RED), Component.literal("Cancel")));
            return;
        }
        set(n, !Boolean.TRUE.equals(get(n.entry)));
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        double mx = event.x(), my = event.y();
        int button = dannypx.foe.compat.Mouse.old(event.button());
        // waiting for a key: a mouse side button is the key; any other click puts it down
        if (listening != null) {
            Node n = listening;
            listening = null;
            if (button >= 2) {
                set(n, new me.fzzyhmstrs.fzzy_config.screen.context.FzzyKeybindSimple(event.button(), me.fzzyhmstrs.fzzy_config.screen.context.ContextInput.MOUSE,
                        false, false, false));
                return true;
            }
        }
        // the text boxes and the search first
        if (super.mouseClicked(event, doubleClick)) return true;
        if (getFocused() instanceof EditBox e) e.setFocused(false);
        setFocused(null);
        for (int i = 0; i < map.topics.size(); i++) {
            int[] r = tabAt(i);
            if (over(mx, my, r[0], r[1], r[2], r[3])) {
                click();
                show(map.topics.get(i), null);
                return true;
            }
        }
        if (over(mx, my, wx + 6, tabAt(0)[1] - 28, rail - 12, 20)) {
            setFocused(find);
            return true;
        }
        // the header: back, and the page's switch
        int hy = wy + PAD;
        if (back() && over(mx, my, cx, hy, 24, HEADER)) {
            click();
            show(topic, null);
            return true;
        }
        if (!searching() && page != null && page.on != null) {
            int[] r = switchAt();
            if (over(mx, my, r[0], r[1], r[2], r[3])) {
                flip(page.on);
                return true;
            }
            int[] t = turnOnAt();
            if (hasPreview() && !narrow && !Boolean.TRUE.equals(get(page.on.entry)) && over(mx, my, t[0], t[1], t[2], t[3])) {
                flip(page.on);
                return true;
            }
        }
        // the footer
        int fy = wy + wh - 6 - FOOT;
        if (over(mx, my, cx + cw - 64, fy, 64, FOOT)) {
            click();
            onClose();
            return true;
        }
        for (Object[] b : footer()) if (over(mx, my, (int) b[1], fy, (int) b[2], FOOT)) {
            click();
            switch ((String) b[0]) {
                case "Move HUDs" -> minecraft.gui.setScreen(new MoveElementScreen(this));
                case "HUD Editor" -> minecraft.gui.setScreen(new HudEditorScreen(this));
                default -> confirmReset();
            }
            return true;
        }
        if (contentH > bodyH && over(mx, my, cx + rowsW + 1, bodyY, 9, bodyH)) {
            barDrag = true;
            barTo(my);
            return true;
        }
        if (!inBody(mx, my)) return false;
        int off = bodyY - scroll;
        for (Head h : heads) if (h.to() != null && over(mx, my, cx + h.x(), off + h.y(), font.width(bold(h.text())), 11)) {
            click();
            show(h.to().topic, h.to());
            return true;
        }
        for (Card c : cards) if (over(mx, my, cx + c.x(), off + c.y(), c.w(), c.h())) {
            int[] sw = cardSwitch(c, off + c.y());
            if (c.page().on != null && over(mx, my, sw[0] - 4, sw[1] - 5, sw[2] + 8, sw[3] + 10)) flip(c.page().on);
            else {
                click();
                show(c.page().topic, c.page());
            }
            return true;
        }
        for (Cell c : cells) if (over(mx, my, cx + c.x(), off + c.y(), c.w(), c.h())) return clickCell(c, off + c.y(), mx, my, button);
        return false;
    }

    private boolean clickCell(Cell c, int y, double mx, double my, int button) {
        SettingsMap.Line l = c.line();
        if (l.link != null) {
            int[] at = c.at()[0];
            if (mx >= cx + at[0]) {
                click();
                follow(l.link);
            }
            return true;
        }
        int[] r = resetAt(c, y);
        if (r != null && over(mx, my, r[0], r[1], r[2], r[3])) {
            click();
            putBack(l.all());
            return true;
        }
        // one switch: anywhere on its line
        if (l.nodes.size() == 1 && kind(l.nodes.getFirst().entry) == Kind.TOGGLE) {
            flip(l.nodes.getFirst());
            return true;
        }
        for (int i = 0; i < l.nodes.size(); i++) {
            Node n = l.nodes.get(i);
            if (n == null) continue;
            int[] at = middle(c, i), col = c.at()[i];
            int x = cx + at[0], w = at[1];
            if (l.placeY != null) {
                if (mx >= x + w - 44) {
                    click();
                    minecraft.gui.setScreen(new MoveElementScreen(this));
                }
                return true;
            }
            // (a switch: anywhere in its column)
            boolean on = kind(n.entry) == Kind.TOGGLE ? mx >= cx + col[0] - 4 && mx < cx + col[0] + col[1] + 4 : mx >= x - 4 && mx < x + w + 4;
            if (on) {
                use(n, l, x, w, mx, button);
                return true;
            }
        }
        return true;
    }

    private void use(Node n, SettingsMap.Line l, int x, int w, double mx, int button) {
        switch (kind(n.entry)) {
            case TOGGLE -> flip(n);
            case CYCLE -> {
                List<Object> all = choices(n.entry);
                if (all.isEmpty()) return;
                click();
                int i = Math.max(0, all.indexOf(get(n.entry)));
                boolean back = button == 1 || mx < x + w / 2.0;
                set(n, all.get(Math.floorMod(i + (back ? -1 : 1), all.size())));
            }
            case SLIDER -> {
                dragging = n;
                dragAt = new int[]{x, w - 32};
                slide(mx);
            }
            case KEY -> {
                // set right here: click, then press the key (Esc: never mind, Backspace: no key); right-click: no key
                click();
                if (button == 1) set(n, me.fzzyhmstrs.fzzy_config.screen.context.FzzyKeybindUnbound.INSTANCE);
                else listening = n;
            }
            case TEXT -> setFocused(boxes.get(n));
            case OPEN -> ConfigApiJava.INSTANCE.openScreen(n.config.translationKey());
            case COLOR -> {
                click();
                String of = searching() || page == null ? "" : page.name + ": ";
                minecraft.gui.setScreen(new ColorPickerScreen(this, of + l.name, String.valueOf(get(n.entry)), ownColour(n.entry), c -> setQuiet(n, c), () -> n.config.save()));
            }
            default -> { }
        }
    }

    /// A line's button: another screen, or another page here.
    private void follow(String to) {
        Screen s = switch (to) {
            case "movehuds" -> new MoveElementScreen(this);
            case "hudeditor" -> new HudEditorScreen(this);
            case "hudpresets" -> new HudPresetsScreen(this);
            case "customhuds" -> new CustomHudMakerScreen(this);
            case "sounds" -> new SoundsScreen(this);
            case "amuletstars" -> new AmuletStarsScreen(this);
            case "bobbermodel" -> BobberScreen.figures(this);
            case "bobber" -> new BobberScreen(this);
            case "rodeditor" -> new RodEditorScreen(this);
            case "hateditor" -> new PlayerHatEditorScreen(this);
            case "plus" -> new PlusColorScreen(this);
            case "nevertip" -> FoeMainScreen.atTips(this);
            case "baitprices" -> FoeMainScreen.atPrices(this);
            case "petprices" -> FoeMainScreen.atPets(this);
            case "pets3d" -> FoeMainScreen.atPets3D(this);
            case "share" -> new ShareSetupScreen(this);
            default -> null;
        };
        if (s != null) minecraft.gui.setScreen(s);
        else if (to.equals("classic")) ConfigApiJava.INSTANCE.openScreen(dannypx.foe.FishOnMCExtras.MOD_ID);
        else if (map.page(to) != null) show(map.page(to).topic, map.page(to));
    }

    private void slide(double mx) {
        double lo = min(dragging.entry), hi = max(dragging.entry);
        double frac = Math.max(0, Math.min(1, (mx - dragAt[0]) / Math.max(1, dragAt[1])));
        double step = step(dragging.entry);
        double v = lo + Math.round((hi - lo) * frac / step) * step;
        v = Math.max(lo, Math.min(hi, v));
        Object cur = get(dragging.entry);
        Object value;
        if (cur instanceof Integer) value = (int) Math.round(v);
        else if (cur instanceof Short) value = (short) Math.round(v);
        else if (cur instanceof Float) value = (float) (Math.round(v * 1000) / 1000.0);
        else value = Math.round(v * 1000) / 1000.0;
        if (!value.equals(cur)) setQuiet(dragging, value);
    }

    private boolean barDrag = false;

    private void barTo(double my) {
        int th = Math.max(16, bodyH * bodyH / contentH);
        scrollTo((int) ((my - bodyY - th / 2.0) / Math.max(1, bodyH - th) * (contentH - bodyH)));
    }

    private void scrollTo(int to) {
        scroll = Math.max(0, Math.min(to, contentH - bodyH));
        placeBoxes();
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        if (dragging != null) {
            slide(event.x());
            return true;
        }
        if (barDrag) {
            barTo(event.y());
            return true;
        }
        return super.mouseDragged(event, dx, dy);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        barDrag = false;
        if (dragging != null) {
            dragging.config.save();
            dragging = null;
            return true;
        }
        return super.mouseReleased(event);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double h, double v) {
        if (contentH > bodyH && dragging == null) scrollTo((int) (scroll - v * 28));
        return true;
    }

    private static boolean modifier(int key) {
        return key == dannypx.foe.compat.GLFW.GLFW_KEY_LEFT_SHIFT || key == dannypx.foe.compat.GLFW.GLFW_KEY_RIGHT_SHIFT
                || key == dannypx.foe.compat.GLFW.GLFW_KEY_LEFT_CONTROL || key == dannypx.foe.compat.GLFW.GLFW_KEY_RIGHT_CONTROL
                || key == dannypx.foe.compat.GLFW.GLFW_KEY_LEFT_ALT || key == dannypx.foe.compat.GLFW.GLFW_KEY_RIGHT_ALT;
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (listening != null) {
            Node n = listening;
            listening = null;
            int key = event.key();
            if (key == dannypx.foe.compat.GLFW.GLFW_KEY_ESCAPE) return true;
            if (key == dannypx.foe.compat.GLFW.GLFW_KEY_BACKSPACE || key == dannypx.foe.compat.GLFW.GLFW_KEY_DELETE) {
                set(n, me.fzzyhmstrs.fzzy_config.screen.context.FzzyKeybindUnbound.INSTANCE);
                return true;
            }
            // a key with Ctrl / Shift / Alt held needs them too; Shift on its own (the Inspect key) is a key itself
            boolean alone = modifier(key);
            set(n, new me.fzzyhmstrs.fzzy_config.screen.context.FzzyKeybindSimple(key, me.fzzyhmstrs.fzzy_config.screen.context.ContextInput.KEYBOARD,
                    !alone && event.hasControlDown(), !alone && event.hasShiftDown(), !alone && event.hasAltDown()));
            return true;
        }
        if (event.key() == dannypx.foe.compat.GLFW.GLFW_KEY_F && event.hasControlDown()) {
            setFocused(find);
            find.setFocused(true);
            return true;
        }
        // Esc steps back: out of the search, to the topic's cards, then out
        if (event.key() == dannypx.foe.compat.GLFW.GLFW_KEY_ESCAPE) {
            if (searching()) {
                clearSearch();
                scroll = 0;
                layout();
                return true;
            }
            if (back() && !direct) {
                show(topic, null);
                return true;
            }
        }
        return super.keyPressed(event);
    }

    /// Asks first (a window of its own, so it can't be clicked by mistake), then puts this page's settings back.
    private void confirmReset() {
        SettingsMap.Page p = page;
        minecraft.gui.setScreen(new net.minecraft.client.gui.screens.ConfirmScreen(yes -> {
            if (yes) {
                List<Node> all = new ArrayList<>();
                if (p.on != null) all.add(p.on);
                for (SettingsMap.Section s : p.sections) for (SettingsMap.Line l : s.lines) all.addAll(l.all());
                putBack(all);
            }
            minecraft.gui.setScreen(this);
        }, Component.literal("Reset " + p.name + "?"),
                Component.literal("Every setting on this page goes back to how FOE+ starts. It can't be undone."),
                Component.literal("Reset").withStyle(ChatFormatting.RED), Component.literal("Cancel")));
    }

    private void putBack(List<Node> nodes) {
        java.util.Set<Config> touched = new java.util.HashSet<>();
        for (Node n : nodes) {
            Object d = defaultOf(n.entry);
            if (d == null) continue;
            setQuiet(n, d);
            touched.add(n.config);
        }
        for (Config c : touched) c.save();
        layout();
    }

    @Override
    public void onClose() {
        minecraft.gui.setScreen(parent);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
    //endregion
}
