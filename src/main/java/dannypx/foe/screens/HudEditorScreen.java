package dannypx.foe.screens;

import dannypx.foe.config.Configs;
import dannypx.foe.handler.store.HudImages;
import dannypx.foe.handler.store.HudLooks;
import dannypx.foe.helper.Swatch;
import dannypx.foe.screens.element.hud.*;
import dannypx.foe.type.Alignment;
import dannypx.foe.type.TextAlign;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;

/**
 * The HUD Editor, a studio like the Bobber screen's. On the left the HUD you're on, over the lake at dusk: its title, its
 * lines and its box can be clicked there. On the right first every HUD, as a picture of how it looks now with its
 * switch; then, for the one picked, its look, title, lines, picture, corners and the HUDs inside it, picked from
 * pictures wherever there's something to see. Each change is saved straight away.
 */
public class HudEditorScreen extends StudioScreen {
    /// The panels that can be edited (FOE+'s own), each made as a preview copy.
    static List<PanelElement> panels() {
        List<PanelElement> all = new ArrayList<>(List.of(new ContestPanelElement(true), new QuestPanelElement(true), new DailyQuestPanelElement(true),
                new StatsPanelElement(true), new SessionStatsPanelElement(true), new TimersPanelElement(true),
                new dannypx.foe.screens.element.hud.CommunityPanelElement(true), new dannypx.foe.screens.element.hud.CrewPanelElement(true),
                new EventsPanelElement(true), new LuckScalePanelElement(true), new dannypx.foe.screens.element.hud.PowerPanelElement(true), new AlertPanelElement(true),
                new MiniEventPanelElement(true), new dannypx.foe.screens.element.hud.SeasonEventPanelElement(true), new dannypx.foe.screens.element.hud.CandyCanePanelElement(true), new PetPanelElement(true), new BaitPanelElement(true),
                new GearWarningPanelElement(true), new dannypx.foe.screens.element.hud.InventoryWarningPanelElement(true),
                new dannypx.foe.screens.element.hud.ChummerPanelElement(true), new dannypx.foe.screens.element.hud.FpsPanelElement(true),
                new dannypx.foe.screens.element.hud.InstancePanelElement(true), new dannypx.foe.screens.element.hud.LastCaughtPanelElement(true)));
        // FOE-R has its own pet box in place of the Pet HUD
        if (dannypx.foe.screens.element.hud.FoeRBoxes.on()) all.removeIf(p -> p instanceof PetPanelElement);
        return List.copyOf(all);
    }

    static final int[] BOX_COLORS = {0x000000, 0x0B1A33, 0x0E2A1A, 0x2E0E0E, 0x25103A, 0x0A2C2E, 0x2A2A2A, 0x2E2010};
    static final int[] BORDER_COLORS = {0xFFFFFF, 0xF2B33D, 0x55FFFF, 0xFF7AD9, 0x6BE36B, 0xFF5555, 0xB98CFF, 0x9A9A9A};
    static final int[] TITLE_COLORS = {-1, 0xFFFFFF, 0xF2B33D, 0x55FFFF, 0xFF7AD9, 0x6BE36B, 0xFFFF55, 0xFF5555};
    static final Item[] PICTURES = {Items.AIR, Items.COD, Items.SALMON, Items.TROPICAL_FISH, Items.PUFFERFISH, Items.FISHING_ROD,
            Items.CLOCK, Items.COMPASS, Items.MAP, Items.GOLD_INGOT, Items.EMERALD, Items.DIAMOND, Items.NETHER_STAR,
            Items.EXPERIENCE_BOTTLE, Items.HEART_OF_THE_SEA, Items.NAUTILUS_SHELL, Items.TRIDENT, Items.BOOK, Items.BELL,
            Items.LANTERN, Items.AMETHYST_SHARD, Items.PRISMARINE_CRYSTALS, Items.TURTLE_SCUTE, Items.BONE};

    /// What's on the right.
    enum Part { ALL("All HUDs"), LOOK("Look"), TITLE("Title"), LINES("Lines"), PICTURE("Picture"), CORNERS("Corners"), COMBINE("Combine");
        final String word;
        Part(String word) { this.word = word; }
    }

    private final List<PanelElement> panels = panels();
    /// The HUD picked (the two popups come after the HUDs), and the part of it on the right.
    private static int selected = 0;
    private static Part part = Part.ALL;
    private final HudInk ink = new HudInk();
    private EditBox name;
    /// How far what's on the right is scrolled, and where it's going; how high all of it is.
    private float scroll, scrollTo;
    private int contentH;
    private boolean barDrag;
    private long lastFrame;
    /// Said on the lake until a part of the HUD has been clicked once.
    private static boolean knowsHow = false;
    /// The lake's top and height; the right side's top and height, under the tabs.
    private int stageY, stageH, bodyY, bodyH;
    /// Every line of the HUD picked and of those inside it: its label (null: a HUD's name), its text and its HUD.
    private final List<String> lineKeys = new ArrayList<>();
    private final List<Component> lineTexts = new ArrayList<>();
    private final List<String> lineOwners = new ArrayList<>();

    public HudEditorScreen(Screen parent) {
        super(parent, "HUD Editor");
        // (the one picked last isn't part of this HUD Style)
        if (rows().stream().noneMatch(r -> r.index == selected)) selected = 0;
    }

    /// Opens it on one HUD (Move HUDs' "Look").
    static HudEditorScreen on(Screen parent, String lookId) {
        HudEditorScreen s = new HudEditorScreen(parent);
        s.edit(lookId);
        return s;
    }

    /// At a HUD's look.
    void edit(String lookId) {
        pick(lookId);
        show(Part.LOOK);
    }

    /// Package-private for tests: a HUD's name in the editor ("TPS & Ping Panel" → "TPS & Ping").
    static String nameOf(String message) {
        String n = message == null ? "" : message.trim();
        return n.endsWith(" Panel") ? n.substring(0, n.length() - " Panel".length()) : n;
    }

    static String nameOf(PanelElement p) {
        return nameOf(p.message == null ? "" : p.message.getString());
    }

    private boolean popup() {
        return selected >= panels.size();
    }

    private PanelElement panel() {
        return panels.get(Math.floorMod(selected, panels.size()));
    }

    private HudLooks.Look look() {
        return HudLooks.edit(panel().lookId());
    }

    /// Picks the title's colour, for every title in the box (each can be given its own again after).
    private void titleColor(HudLooks.Look l, int c) {
        l.titleColor = c;
        List<String> in = new ArrayList<>(HudCombine.members(panel().lookId()));
        for (String side : HudCombine.besideOf(panel().lookId())) {
            in.add(side);
            in.addAll(HudCombine.members(side));
        }
        for (String m : in) if (HudLooks.get(m).titleColor >= 0) HudLooks.edit(m).titleColor = -1;
        changed();
    }

    private void changed() {
        HudLooks.save();
    }

    private void select(int i) {
        selected = i;
        if (name != null) fillName();
    }

    void pick(String lookId) {
        for (int i = 0; i < panels.size(); i++) if (panels.get(i).lookId().equals(lookId)) select(i);
    }

    /// To Move HUDs with this one picked: back to it, when that's where this was opened from.
    private void move(String id, boolean popups) {
        if (parent instanceof MoveElementScreen m) {
            m.at(id, popups);
            minecraft.setScreen(m);
        } else minecraft.setScreen(MoveElementScreen.on(this, id, popups));
    }

    private void show(Part p) {
        if (part != p) scroll = scrollTo = 0f;
        part = p;
        if (name != null) name.setFocused(false);
        setFocused(null);
    }

    @Override
    protected void init() {
        super.init();
        if (ww < 560) {
            // a small screen: a narrower lake, so the tabs fit
            lw = Math.min(lw, 134);
            rx = lx + lw + PAD;
            rw = wx + ww - PAD - rx;
        }
        stageY = wy + PAD;
        stageH = wy + wh - PAD - 20 - 8 - 30 - stageY;
        bodyY = wy + PAD + 22 + 8;
        bodyH = wy + wh - PAD - 20 - 8 - bodyY;
        name = new EditBox(font, 0, 0, 100, 10, Component.literal("Title"));
        name.setBordered(false);
        name.setMaxLength(32);
        name.setTextColor(TITLE);
        fillName();
        addRenderableWidget(name);
    }

    /// The HUD's own words in the name box, without the box saving them back.
    private void fillName() {
        name.setResponder(t -> {});
        name.setValue(popup() || look().title == null ? "" : look().title);
        name.setResponder(t -> { if (!popup()) { look().title = t.strip(); changed(); } });
    }

    //region The HUDs
    /// A HUD (its place in the panels), and the one it's inside of, or null.
    private record Row(int index, String in) {}

    private List<Row> rows() {
        List<Row> out = new ArrayList<>();
        for (int i = 0; i < panels.size(); i++) {
            String id = panels.get(i).lookId();
            if (HudCombine.hostOf(id) != null || HudCombine.besideHost(id) != null) continue;
            out.add(new Row(i, null));
            List<String> in = new ArrayList<>(HudCombine.members(id));
            for (String s : HudCombine.besideOf(id)) {
                in.add(s);
                in.addAll(HudCombine.members(s));
            }
            for (String m : in) for (int j = 0; j < panels.size(); j++) if (panels.get(j).lookId().equals(m)) out.add(new Row(j, id));
        }
        // (none lost, should one be inside a HUD that isn't in the list)
        for (int i = 0; i < panels.size(); i++) {
            int n = i;
            if (out.stream().noneMatch(r -> r.index == n)) out.add(new Row(i, null));
        }
        // (the words that float up: not while a catch shows as a notification box, as in FOE-R)
        if (dannypx.foe.handler.store.HudStylePopups.fishFloats()) out.add(new Row(panels.size(), null));
        if (dannypx.foe.handler.store.HudStylePopups.petFloats()) out.add(new Row(panels.size() + 1, null));
        return out;
    }

    private String nameAt(int i) {
        return i < panels.size() ? nameOf(panels.get(i)) : i == panels.size() ? "Catch popup" : "Pet popup";
    }

    private me.fzzyhmstrs.fzzy_config.validation.misc.ValidatedBoolean switchOf(int i) {
        return i < panels.size() ? showSetting(panels.get(i).lookId()) : i == panels.size() ? Configs.hudConfig.showCatchPopup : Configs.hudConfig.showPetPopup;
    }

    private static void flip(me.fzzyhmstrs.fzzy_config.validation.misc.ValidatedBoolean b) {
        b.accept(!b.get());
        Configs.hudConfig.save();
    }

    private static final String INVENTORY = "InventoryWarningPanelElement";

    /// Whether the HUD with this look is switched on. The inventory warning has two switches: the warning's own, and
    /// whether it has a box of its own (else it's a line in the Wrong Gear box, or big words at the top).
    static boolean isOn(String lookId) {
        if (INVENTORY.equals(lookId)) return HudCombine.on(lookId);
        var show = showSetting(lookId);
        return show == null || show.get();
    }

    /// Switches it on or off, with everything it needs for that.
    static void turn(String lookId) {
        if (!INVENTORY.equals(lookId)) {
            flip(showSetting(lookId));
            return;
        }
        boolean on = !isOn(lookId);
        Configs.hudConfig.showInventoryWarning.accept(on);
        if (on) {
            Configs.hudConfig.showInventoryWarningPanel.accept(true);
            Configs.hudConfig.inventoryWarningBig.accept(false);
        }
        Configs.hudConfig.save();
    }

    private boolean isOn(int i) {
        return i < panels.size() ? isOn(panels.get(i).lookId()) : switchOf(i).get();
    }

    private void turn(int i) {
        if (i < panels.size()) turn(panels.get(i).lookId()); else flip(switchOf(i));
    }

    /// Screen pixels per pixel of its letters as HUD `p` is drawn at 1.
    private float grain(PanelElement p) {
        return (float) (Math.max(0.1f, p.drawnScale()) * MenuScale.gui());
    }

    /// Draws a HUD on its own at (x, y), `k` times its size.
    private void drawAt(PanelElement p, float x, float y, float k) {
        GuiGraphics g = ink.g;
        p.showAlone = true;
        p.alignment = Alignment.TOP_LEFT;
        p.xPos = 0;
        p.yPos = 0;
        g.pose().pushMatrix();
        g.pose().translate(x, y);
        g.pose().scale(k, k);
        p.render(g);
        g.pose().popMatrix();
    }

    /// How the HUDs are laid out so that all of them are there at once: how many side by side, how wide and how high one
    /// is, the room between two, and whether there's room for pictures (else just its name and its switch).
    record Grid(int cols, int w, int h, int gap, boolean pictures) {}

    /// Package-private for tests: the cards for `n` HUDs in `w` by `h`, their pictures as big as they get.
    static Grid grid(int n, int w, int h) {
        Grid best = null;
        for (int cols = 2; cols <= 8; cols++) {
            int rows = (n + cols - 1) / cols, cw = (w - (cols - 1) * 4) / cols, ch = Math.min(96, (h - (rows - 1) * 4) / rows);
            if (cw < 84 || ch < 46) continue;
            if (best == null || Math.min(cw, 120) * (ch - 15) > Math.min(best.w, 120) * (best.h - 15)) best = new Grid(cols, cw, ch, 4, true);
        }
        if (best != null) return best;
        // (a small window: names only, in as few columns as they fit in)
        for (int cols = 2; cols <= 4; cols++) {
            int rows = (n + cols - 1) / cols, cw = (w - (cols - 1) * 4) / cols, ch = (h - (rows - 1) * 2) / rows;
            if (cw < 74) break;
            best = new Grid(cols, cw, Math.max(14, Math.min(22, ch)), 2, false);
            if (ch >= 14) break;
        }
        return best != null ? best : new Grid(1, w, 18, 2, false);
    }

    /// Every HUD, as a card with a picture of it.
    private void all(int x, int w) {
        List<Row> rows = rows();
        Grid c = grid(rows.size(), w, bodyH);
        int strip = c.pictures ? 15 : c.h;
        for (int i = 0; i < rows.size(); i++) {
            Row r = rows.get(i);
            int col = i % c.cols, cx = x + col * (c.w + c.gap), cy = y + i / c.cols * (c.h + c.gap), cw = col == c.cols - 1 ? x + w - cx : c.w, ch = c.h;
            if (cy + ch < bodyY || cy > bodyY + bodyH) continue;
            var show = switchOf(r.index);
            boolean on = isOn(r.index), sel = r.index == selected;
            String n = nameAt(r.index);
            int room = c.w - (show == null ? 8 : 25), ty = cy + ch - (strip + 8) / 2 + 1;
            String called = shorter(n, room);
            boolean cut = !called.equals(n);
            String in = r.in == null ? null : "It's in the " + nameOf(panels.get(indexOf(r.in))) + " box", tip = !cut ? in : in == null ? n : n + ": " + in.toLowerCase(java.util.Locale.ROOT);
            boolean o = ink.card(cx, cy, cw, ch, null, sel, tip, () -> { select(r.index); show(Part.LOOK); });
            if (c.pictures) {
                thumb(r.index, cx + 1, cy + 1, cw - 2, ch - strip - 1, on);
                ink.strip(cx, cy, cw, ch, strip, sel, o);
            }
            // its name and its switch
            ink.text(called, cx + 4, ty, sel || o ? HudInk.WHITE : on ? TEXT : DIM);
            if (show != null) {
                ink.hot(cx + cw - 21, cy + ch - strip, 21, strip, on ? "Turn it off" : "Turn it on", () -> turn(r.index));
                ToggleSwitch.draw(ink.g, cx + cw - 19, cy + ch - (strip + 8) / 2, 15, 8, on, "editor:" + n);
            }
        }
        y += (rows.size() + c.cols - 1) / c.cols * (c.h + c.gap) - c.gap;
    }

    /// A HUD's name in `room`: without its last word when it's too long ("Inventory Warning" → "Inventory").
    private String shorter(String n, int room) {
        // (a letter's last pixel is the gap to the next one)
        int gap = n.lastIndexOf(' ');
        return font.width(n) - 1 <= room ? n : gap > 0 ? shorter(n.substring(0, gap).replaceFirst(" &$", ""), room) : ink.fit(n, room);
    }

    private int indexOf(String lookId) {
        for (int i = 0; i < panels.size(); i++) if (panels.get(i).lookId().equals(lookId)) return i;
        return 0;
    }

    /// A HUD in a card, its letters on whole pixels: of one that's bigger than the card, as much as fits, fading out.
    private void thumb(int index, int x, int y, int w, int h, boolean on) {
        GuiGraphics g = ink.g;
        g.enableScissor(x, y, x + w, y + h);
        boolean tall = false, before = false, after = false;
        if (index >= panels.size()) {
            // (only its first three lines: the next ones would be cut through)
            if (h < 56) g.enableScissor(x, y, x + w, y + 34);
            CatchPopupElement.drawPreview(g, index > panels.size(), x + w / 2f, y + 4, 0.5f);
            if (h < 56) g.disableScissor();
            else tall = true;
        } else {
            PanelElement p = panels.get(index);
            double gui = MenuScale.gui();
            float k = Math.max(1, Math.round(gui / 2)) / grain(p);
            p.noteSpots = false;
            float pw = p.width * k, ph = p.height * k, left = x + (w - pw) / 2;
            tall = ph > h + 6;
            if (pw > w + 6) {
                // too wide: where its lines start, or its middle when they're centred
                before = p.centred();
                after = true;
                if (!before) left = x + 1 - p.frameInset() * k;
            }
            drawAt(p, Math.round(left * gui) / (float) gui, tall ? y + 3 : Math.round((y + (h - ph) / 2) * gui) / (float) gui, k);
        }
        if (tall) g.fillGradient(x, y + h - h / 3, x + w, y + h, 0x00101F32, 0xFF101F32);
        for (int i = 0; i < 14; i++) {
            int c = (255 - i * 18) << 24 | 0x15293F;
            if (before) g.fill(x + i, y, x + i + 1, y + h, c);
            if (after) g.fill(x + w - 1 - i, y, x + w - i, y + h, c);
        }
        if (!on) g.fill(x, y, x + w, y + h, 0xB0101F32);
        g.disableScissor();
    }
    //endregion

    //region Drawing
    /// What's drawn next goes here: its left edge, its width, and how far down it is.
    private int y;

    @Override
    void draw(GuiGraphics g, int mouseX, int mouseY, float delta) {
        long now = net.minecraft.util.Util.getMillis();
        float dt = lastFrame == 0L ? 0f : Math.min(0.1f, (now - lastFrame) / 1000f);
        lastFrame = now;
        scroll += (scrollTo - scroll) * Math.min(1f, dt * 16f);
        if (Math.abs(scroll - scrollTo) < 0.5f) scroll = scrollTo;
        ink.begin(g, mouseX, mouseY);
        if (popup() && part != Part.ALL) part = Part.LOOK;

        water();
        under();
        tabs();

        // the right side, scrolling when it's longer than there's room for
        int w = rw - (contentH > bodyH ? 9 : 0);
        ink.clip(bodyY, bodyY + bodyH);
        g.enableScissor(rx - 2, bodyY - 2, rx + rw + 2, bodyY + bodyH + 2);
        int from = bodyY - Math.round(scroll);
        y = from;
        name.visible = false;
        if (part == Part.ALL) all(rx, w);
        else if (popup()) popupLines(rx, w);
        else switch (part) {
            case LOOK -> looks(rx, w);
            case TITLE -> title(rx, w);
            case LINES -> lines(rx, w);
            case PICTURE -> picture(rx, w);
            case CORNERS -> corners(rx, w);
            default -> combine(rx, w);
        }
        g.disableScissor();
        ink.clip(-10000, 10000);
        contentH = y - from;
        scrollTo = Math.max(0, Math.min(contentH - bodyH, scrollTo));
        if (contentH > bodyH) {
            int[] b = bar();
            g.fill(rx + rw - 4, bodyY, rx + rw, bodyY + bodyH, 0xFF071220);
            g.fill(rx + rw - 4, b[0], rx + rw, b[0] + b[1], barDrag ? 0xFF7CC8FF : 0xFF3E6C94);
        }
        ink.btn(wx + ww - PAD - 64, wy + wh - PAD - 20, 64, 20, "Done", false, true, true, null, this::onClose);
        if (part == Part.ALL) ink.text(ink.fit("Click one to change how it looks", rw - 76), rx, wy + wh - PAD - 14, DIM);
        else if (!popup()) ink.text(ink.fit("Changes are saved as you make them", rw - 76), rx, wy + wh - PAD - 14, DIM);
        if (ink.hint != null) tip(ink.hint);
    }

    /// The scrollbar's top and height.
    private int[] bar() {
        int bh = Math.max(20, bodyH * bodyH / contentH);
        return new int[]{bodyY + Math.round((bodyH - bh) * scroll / Math.max(1, contentH - bodyH)), bh};
    }

    private void tabs() {
        Part[] all = popup() ? new Part[]{Part.ALL, Part.LOOK} : Part.values();
        String[] words = new String[all.length];
        int sum = 0;
        for (int i = 0; i < all.length; i++) {
            words[i] = popup() && i == 1 ? "What it shows" : all[i].word;
            sum += font.width(words[i]);
        }
        int gap = 3;
        if (sum + all.length * 7 + (all.length - 1) * gap > rw) {
            // (a very small window)
            sum += font.width("All") - font.width(words[0]);
            words[0] = "All";
            gap = 1;
        }
        int each = popup() ? 24 : Math.max(4, (rw - gap * (all.length - 1) - sum) / all.length), x = rx;
        for (int i = 0; i < all.length; i++) {
            Part p = all[i];
            int w = !popup() && i == all.length - 1 ? rx + rw - x : font.width(words[i]) + each;
            ink.btn(x, wy + PAD, w, 22, words[i], part == p, false, true, null, () -> show(p));
            x += w + gap;
        }
    }

    /// The lake, with the HUD over it as big as it reads well; its parts light up under the mouse, and can be clicked.
    private void water() {
        GuiGraphics g = ink.g;
        g.enableScissor(lx, stageY, lx + lw, stageY + stageH);
        stage(g, false, lx, stageY, lw, stageH, 0.36f);
        String say = null;
        if (popup()) CatchPopupElement.drawPreview(g, selected == panels.size() + 1, lx + lw / 2f, stageY + stageH / 2f - 56, Math.min(1f, Math.min(stageH / 170f, lw / 200f)));
        else {
            PanelElement p = panel();
            // one inside another: shown inside it, with its own look there
            String hostId = HudCombine.hostOf(p.lookId());
            if (hostId != null && HudCombine.movesWithHost(p.lookId())) p = panels.get(indexOf(hostId));
            double gui = MenuScale.gui();
            // (the empty room round its border can go off the lake)
            int in = 2 * p.frameInset();
            float most = Math.min((lw - 10f) / Math.max(1, p.width - in), (stageH - 14f) / Math.max(1, p.height - in)), grain = grain(p);
            int px = (int) Math.min(most * grain, Math.max(1, gui));
            float k = px >= 1 ? px / grain : most;
            p.noteSpots = true;
            float x0 = Math.round((lx + (lw - p.width * k) / 2) * gui) / (float) gui, y0 = Math.round((stageY + (stageH - p.height * k) / 2) * gui) / (float) gui;
            drawAt(p, x0, y0, k);
            if (p.width > 0 && p.height > 0) say = parts(p, x0, y0, k);
            else ink.centre("Nothing to show yet", lx + lw / 2, stageY + stageH / 2 - 4, HudInk.WHITE);
        }
        g.disableScissor();
        frame(g, lx, stageY, lw, stageH);
        if (say == null && !knowsHow && !popup() && part != Part.ALL) say = font.width("Click a part to change it") <= lw - 18 ? "Click a part to change it" : "Click a part of it";
        if (say != null) {
            int w = Math.min(lw - 12, font.width(say) + 14);
            box(g, lx + (lw - w) / 2, stageY + stageH - 23, w, 17, 0xFF4B2E6A, 0xE0071220);
            ink.centre(ink.fit(say, w - 6), lx + lw / 2, stageY + stageH - 18, TEXT);
        }
    }

    /// The parts of the HUD on the lake; what a click on the one under the mouse does, or null.
    private String parts(PanelElement p, float x0, float y0, float k) {
        GuiGraphics g = ink.g;
        String id = p.lookId(), say = null;
        float in = p.frameInset() * k;
        int bx = Math.round(x0 + in) - 1, by = Math.round(y0 + in) - 1, bw = Math.round(p.width * k - 2 * in) + 2, bh = Math.round(p.height * k - 2 * in) + 2;
        if (ink.hot(bx, by, bw, bh, null, () -> { knowsHow = true; pick(id); show(Part.LOOK); })) say = "Change its look";
        boolean finer = false;
        for (PanelElement.Spot s : List.copyOf(p.spots)) {
            int sx = Math.round(x0 + s.x() * k), sy = Math.round(y0 + s.y() * k), sw = Math.round(s.w() * k), sh = Math.round(s.h() * k);
            String key = keyOf(s);
            if (ink.hot(sx, sy, sw, sh, null, () -> {
                knowsHow = true;
                if (key != null) { HudLooks.edit(s.owner()).hidden.add(key); changed(); }
                show(Part.LINES);
            })) {
                g.fill(sx - 2, sy, sx + sw + 2, sy + sh, 0x407CC8FF);
                say = key == null ? "Change its lines" : "Hide this line";
                finer = true;
            }
        }
        for (PanelElement.Section s : List.copyOf(p.sections)) {
            int sx = Math.round(x0 + s.x() * k), sy = Math.round(y0 + s.y() * k), sw = Math.round(s.w() * k), sh = Math.round(s.h() * k);
            if (ink.hot(sx, sy, sw, sh, null, () -> { knowsHow = true; pick(s.id()); show(Part.TITLE); })) {
                g.renderOutline(sx, sy, sw, sh, HudInk.LIGHT);
                say = "Change its title";
                finer = true;
            }
        }
        if (say != null && !finer) g.renderOutline(bx, by, bw, bh, HudInk.LIGHT);
        // the one picked is inside it: its part of the box
        if (!id.equals(panel().lookId())) for (int i = 0; i < p.sections.size(); i++) {
            PanelElement.Section s = p.sections.get(i);
            if (!s.id().equals(panel().lookId())) continue;
            int top = Math.round(y0 + s.y() * k) - 1, end = i + 1 < p.sections.size() ? Math.round(y0 + p.sections.get(i + 1).y() * k) - 2 : by + bh - 3;
            int sx = Math.round(x0 + s.x() * k) - 3, sw = Math.round(s.w() * k) + 6;
            g.renderOutline(sx, top, sw, end - top, ACCENT);
        }
        return say;
    }

    /// Under the lake: which HUD it is, its switch, and the ones before and after; to move it, and back to its own look.
    private void under() {
        GuiGraphics g = ink.g;
        int ty = stageY + stageH + 7, bottom = wy + wh - PAD;
        var show = switchOf(selected);
        ink.arrow(lx, ty, 17, "before", false, true, "The one before", () -> step(-1));
        ink.arrow(lx + 19, ty, 17, "after", false, true, "The next one", () -> step(1));
        int room = lw - 42 - (show == null ? 0 : 30);
        String n = nameAt(selected), in = popup() ? null : HudCombine.hostOf(panel().lookId());
        if (in == null && !popup()) in = HudCombine.besideHost(panel().lookId());
        String box = in;
        if (panels.stream().noneMatch(p -> p.lookId().equals(box))) in = null;   // (its box isn't part of this HUD Style)
        g.drawString(font, bold(fit(n, room - Math.min(n.length(), room / 7))), lx + 42, in == null ? ty + 5 : ty, HudInk.WHITE, true);
        if (in != null) ink.text(fit("in " + nameOf(panels.get(indexOf(in))), room), lx + 42, ty + 11, DIM);
        if (show != null) ink.toggle(lx + lw - 24, ty + 2, isOn(selected), "editor:under" + selected, isOn(selected) ? "Turn it off" : "Turn it on", () -> turn(selected));
        String id = popup() ? null : panel().lookId();
        int half = popup() ? lw : (lw - 4) / 2;
        ink.btn(lx, bottom - 20, half, 20, "Move it", false, false, true, "Drag it to where you want it", () -> move(id, popup()));
        if (!popup()) ink.btn(lx + half + 4, bottom - 20, lw - half - 4, 20, "Reset it", false, false, true, "Back to how it looked before you changed it",
                () -> ConfirmReset.restore(this, "this HUD's look (everything you set for it here)", () -> { HudLooks.reset(id); fillName(); }));
    }

    private void step(int by) {
        List<Row> rows = rows();
        int at = 0;
        for (int i = 0; i < rows.size(); i++) if (rows.get(i).index == selected) at = i;
        select(rows.get(Math.floorMod(at + by, rows.size())).index);
    }

    /// The label a line drawn on the HUD is hidden by, or null when it can't be told (two lines side by side).
    private String keyOf(PanelElement.Spot s) {
        PanelElement p = null;
        for (PanelElement q : panels) if (q.lookId().equals(s.owner())) p = q;
        if (p == null) return null;
        List<String> hidden = HudLooks.get(s.owner()).hidden;
        List<String> texts = p.allLinesForEditor().stream().map(Component::getString).toList();
        List<String> keys = HudLooks.keys(texts);
        String t = HudLooks.key(s.line().getString());
        // (its label, not its words: its numbers can have changed since)
        for (int i = 0; i < texts.size(); i++) if (keys.get(i) != null && !hidden.contains(keys.get(i)) && texts.get(i).equals(s.line().getString())) return keys.get(i);
        for (String k : keys) if (k != null && !hidden.contains(k) && k.equals(t)) return k;
        return null;
    }
    //endregion

    //region The parts, on the right
    /// A setting's row on its panel: its name, and (dimmer) what it does. Returns where its control starts.
    private int row(int x, int w, int h, String label, String what) {
        ink.panel(x, y, w, h);
        ink.text(label, x + 8, what == null ? y + (h - 8) / 2 + 1 : y + 5, TITLE);
        if (what != null) ink.text(fit(what, w - 60), x + 8, y + 15, DIM);
        return x + 78;
    }

    /// Ready-made colours: a name, and the border, box and title they come to.
    private record Ready(String name, int border, int box, int title) {}

    private static final List<Ready> READY = List.of(new Ready("Classic", 0xFFFFFF, 0x000000, -1), new Ready("Ocean", 0x55FFFF, 0x0B1A33, 0x55FFFF),
            new Ready("Forest", 0x6BE36B, 0x0E2A1A, 0x6BE36B), new Ready("Gold", 0xF2B33D, 0x2E2010, 0xF2B33D), new Ready("Cherry", 0xFF5555, 0x2E0E0E, 0xFF5555),
            new Ready("Bubblegum", 0xFF7AD9, 0x25103A, 0xFF7AD9), new Ready("Royal", 0xB98CFF, 0x25103A, 0xB98CFF), new Ready("Stone", 0x9A9A9A, 0x2A2A2A, 0xFFFFFF));

    /// The HUD whose box this one is in (inside it, or at its side) while that one shows, or null.
    private String joined() {
        String id = panel().lookId();
        String top = HudCombine.hostOf(id) == null || HudCombine.movesWithHost(id) ? HudCombine.topOf(id) : id;
        return top.equals(id) ? null : top;
    }

    /// In another's box it has no box of its own to put `what` on: says so, with the way to that one.
    private boolean joinedNote(int x, int w, String what) {
        String host = joined();
        if (host == null) return false;
        row(x, w, 30, "It's in the " + HudCombine.name(host) + " box", "So it shows that one's " + what);
        String go = "Go to " + HudCombine.name(host);
        int bw = font.width(go) + 16;
        ink.btn(x + w - bw - 6, y + 5, bw, 20, go, false, false, true, null, () -> pick(host));
        y += 30;
        return true;
    }

    private void looks(int x, int w) {
        HudLooks.Look l = look();
        boolean alone = joined() == null;
        ink.head("Colors", x, y);
        y += 13;
        int cols = w >= 380 ? 4 : 3, gap = 5, cw = (w - (cols - 1) * gap) / cols, ch = 48;
        for (int i = 0; i < READY.size(); i++) {
            Ready r = READY.get(i);
            int cx = x + i % cols * (cw + gap), cy = y + i / cols * (ch + gap);
            boolean on = l.borderColor == r.border && l.boxColor == r.box && l.titleColor == r.title;
            ink.card(cx, cy, cw, ch, r.name, on, null, () -> { l.borderColor = r.border; l.boxColor = r.box; titleColor(l, r.title); });
            little(cx + cw / 2 - 31, cy + 8, 62, 23, r.border, r.box, r.title < 0 ? 0xFFFFFF : r.title, 0);
        }
        y += (READY.size() + cols - 1) / cols * (ch + gap) + 3;

        // or each on its own
        ink.panel(x, y, w, 64);
        String[] names = {"Border", "Box", "Title"};
        for (int i = 0; i < 3; i++) {
            int n = i, ry = y + 6 + i * 19;
            ink.text(names[i], x + 8, ry + 3, TITLE);
            ink.colours(x + 78, ry, w - 88, i == 0 ? BORDER_COLORS : i == 1 ? BOX_COLORS : TITLE_COLORS, i == 0 ? l.borderColor : i == 1 ? l.boxColor : l.titleColor, "Its own color",
                    c -> { if (n == 0) l.borderColor = c; else if (n == 1) l.boxColor = c; else titleColor(l, c); changed(); }, () -> pickColour(n == 0 ? 1 : n == 1 ? 0 : 2));
        }
        y += 64 + 9;

        if (!alone) {
            // the rest is the box's it's in
            joinedNote(x, w, "frame and opacity");
            return;
        }
        ink.head("Frame", x, y);
        y += 13;
        boolean foeR = Configs.hudConfig.hudStyle.get() == dannypx.foe.type.HudStyle.FOE_R, bare = Configs.hudConfig.panelTheme.get() == dannypx.foe.type.PanelTheme.OFF;
        String f = l.frameMode();
        int now = "OFF".equals(f) ? 3 : "FOE_R".equals(l.style) ? 2 : "FOE_PLUS".equals(l.style) || "ON".equals(f) ? 1 : 0;
        String[] frames = {"Default", "FOE+", "FOE-R", "No border"};
        int fw = (w - 3 * gap) / 4;
        for (int i = 0; i < 4; i++) {
            int n = i, cx = x + i * (fw + gap);
            ink.card(cx, y, fw, ch, frames[i], now == i, i == 0 ? "The same as your other HUDs (Settings has it)" : null, () -> {
                l.style = n == 2 ? "FOE_R" : n == 1 ? "FOE_PLUS" : "DEFAULT";
                l.frame = n == 0 ? "DEFAULT" : n == 3 ? "OFF" : "ON";
                l.border = n != 3;
                changed();
            });
            int sw = Math.min(62, fw - 14);
            little(cx + (fw - sw) / 2, y + 8, sw, 23, l.borderColor, l.boxColor, l.titleColor < 0 ? 0xFFFFFF : l.titleColor, i == 0 ? foeR ? 2 : bare ? 3 : 0 : i == 1 ? 0 : i);
        }
        y += ch + 9;

        ink.panel(x, y, w, 40);
        ink.text("Opacity", x + 8, y + 7, TITLE);
        ink.slider(x + 82, y + 7, w - 92, 0, 100, l.opacity >= 0 ? l.opacity : panel().defaultOpacity(), "%", "How solid the box is behind the words", v -> { l.opacity = v; changed(); });
        ink.text("Padding", x + 8, y + 25, TITLE);
        ink.slider(x + 82, y + 25, w - 92, 0, 10, l.padding, "", "Room between the words and the border", v -> { l.padding = v; changed(); });
        y += 40;
    }

    /// A little HUD in these colours. `kind`: 0 FOE+'s border, 2 FOE-R's bars, 3 no border.
    private void little(int x, int y, int w, int h, int border, int box, int title, int kind) {
        GuiGraphics g = ink.g;
        int edge = Swatch.solid(border), fill = 0xE0000000 | box, words = Swatch.solid(title);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, fill);
        int tw = w / 3, tx = x + (w - tw) / 2;
        if (kind == 0) {
            box(g, x - 1, y - 1, w + 2, h + 2, 0xFF05080C, 0);
            box(g, x, y, w, h, edge, 0);
            box(g, tx - 4, y - 4, tw + 8, 8, edge, 0xFF05080C);
            g.fill(tx, y - 1, tx + tw, y + 1, words);
        } else if (kind == 2) {
            int bar = (border & 0xFFFFFF) == 0xFFFFFF ? 0xFF6B4A32 : edge;
            g.fill(x - 2, y - 1, x + w + 2, y + 2, bar);
            g.fill(x - 2, y + h - 2, x + w + 2, y + h + 1, bar);
            g.fill(tx, y + 4, tx + tw, y + 6, words);
        } else g.fill(tx, y + 3, tx + tw, y + 5, words);
        int from = kind == 0 ? 8 : 10;
        int[][] lines = {{16, 9}, {22, 12}, {13, 7}};
        for (int i = 0; i < 3; i++) {
            int ly = y + from + i * 4;
            g.fill(x + 6, ly, x + 6 + lines[i][0], ly + 2, 0xFF8A949E);
            g.fill(x + w - 6 - lines[i][1], ly, x + w - 6, ly + 2, 0xFFEDEFF1);
        }
    }

    private void title(int x, int w) {
        HudLooks.Look l = look();
        row(x, w, 28, "Show the title", null);
        ink.toggle(x + w - 32, y + 8, !l.noTitle, "editor:title" + selected, null, () -> { l.noTitle = !l.noTitle; changed(); });
        y += 28;
        if (l.noTitle) return;
        ink.g.fill(x + 8, y, x + w - 8, y + 1, FoeSettingsScreen.RULE);
        int fx = row(x, w, 26, "Name", null);
        name.visible = y >= bodyY - 4 && y + 20 <= bodyY + bodyH + 4;
        box(ink.g, fx, y + 5, w - 86, 16, name.isFocused() ? ACCENT : EDGE, WELL);
        name.setX(fx + 5);
        name.setY(y + 9);
        name.setWidth(w - 96);
        name.setHint(Component.literal(nameOf(panel())).withColor(DIM));
        y += 26;
        int cx = row(x, w, 26, "Color", null);
        ink.colours(cx, y + 6, w - 88, TITLE_COLORS, l.titleColor, joined() != null ? "The same as the box it's in" : "Its own color", c -> titleColor(l, c), () -> pickColour(2));
        y += 26;
        // (one inside another HUD, or with no border, has no room for one)
        if (!panel().titlePicture()) return;
        y += 9;
        ink.head("A picture beside it", x, y);
        y += 13;
        int cell = 30, n = Math.max(4, (w + 4) / (cell + 4));
        cell = (w - (n - 1) * 4) / n;
        for (int i = 0; i < PICTURES.length; i++) {
            Item item = PICTURES[i];
            String id = item == Items.AIR ? "" : BuiltInRegistries.ITEM.getKey(item).toString();
            int sx = x + i % n * (cell + 4), sy = y + i / n * 34;
            boolean on = id.equals(l.picture == null ? "" : l.picture);
            ink.card(sx, sy, cell, 30, null, on, item == Items.AIR ? "No picture" : new ItemStack(item).getHoverName().getString(), () -> { l.picture = id; changed(); });
            if (item == Items.AIR) ink.centre("None", sx + cell / 2 + 1, sy + 11, on ? HudInk.WHITE : SOFT);
            else ink.g.renderItem(new ItemStack(item), sx + cell / 2 - 8, sy + 7);
        }
        y += (PICTURES.length + n - 1) / n * 34 - 4;
    }

    private void lines(int x, int w) {
        HudLooks.Look l = look();
        TextAlign[] ways = {TextAlign.AUTO, TextAlign.LEFT, TextAlign.CENTER, TextAlign.RIGHT};
        boolean badges = panel().badgesHere();
        // (Pet and Bait: their pictures' place in place of two columns, which made them very long)
        String id = panel().lookId();
        boolean pictures = panel().hasIcons() && HudCombine.hostOf(id) == null, joined = !HudCombine.membersOn(id).isEmpty();
        ink.panel(x, y, w, 70 + (badges ? 22 : 0) + (pictures ? 22 : 0));
        int cx = x + 82, room = w - 90, ry = y + 6;
        ink.text("Text", x + 8, ry + 5, TITLE);
        ink.pick(cx, ry, room, 17, new String[]{"Auto", "Left", "Center", "Right"}, java.util.Arrays.asList(ways).indexOf(l.textAlign()),
                new String[]{"To the side of the screen it's on", null, null, null}, i -> { l.align = ways[i].name(); l.side = ""; changed(); });
        ry += 22;
        ink.text("Layout", x + 8, ry + 5, TITLE);
        ink.pick(cx, ry, room, 17, panel().hasIcons() && !l.twoColumns ? new String[]{"Plain", "Table"} : new String[]{"Plain", "Table", "Side by side"}, l.twoColumns ? 2 : l.columns ? 1 : 0,
                new String[]{"One line after another", "Names on the left, numbers lined up on the right", "Its lines in two columns, for lots of short ones"},
                i -> { l.columns = i == 1; l.twoColumns = i == 2; changed(); });
        ry += 22;
        if (pictures) {
            ink.text("Pictures", x + 8, ry + 5, TITLE);
            ink.pick(cx, ry, room, 17, new String[]{"Beside its text", "Under its title"}, HudLooks.narrow(id, joined) ? 1 : 0,
                    new String[]{"Wide", "Narrow"}, i -> { HudLooks.setNarrow(id, joined, i == 1); changed(); });
            ry += 22;
        }
        if (badges) {
            String own = panel().badges() == null ? "DEFAULT" : panel().badges();
            ink.text("Badges", x + 8, ry + 5, TITLE);
            ink.pick(cx, ry, room, 17, new String[]{"Default", "Short", "Full"}, "SHORT".equals(own) ? 1 : "FULL".equals(own) ? 2 : 0,
                    new String[]{"As Short rarity badges in Settings says", "Only their first letter", null}, i -> { panel().setBadges(i == 0 ? "DEFAULT" : i == 1 ? "SHORT" : "FULL"); changed(); });
            ry += 22;
        }
        ink.text("Spacing", x + 8, ry + 5, TITLE);
        ink.slider(cx + 4, ry + 5, room - 4, 0, 8, l.lineSpacing, "", "Room between the lines", v -> { l.lineSpacing = v; changed(); });
        y += 70 + (badges ? 22 : 0) + (pictures ? 22 : 0) + 9;

        gatherLines();
        int cols = w >= 380 ? 2 : 1, gap = 5, lineW = (w - (cols - 1) * gap) / cols, h = 17;
        for (int i = 0; i < lineKeys.size(); ) {
            // a HUD's name, then its lines
            String head = lineKeys.get(i) == null ? lineTexts.get(i++).getString() : lineKeys.size() == i ? "" : "Which lines show";
            int to = i;
            while (to < lineKeys.size() && lineKeys.get(to) != null) to++;
            ink.head(head, x, y);
            y += 13;
            int n = to - i, each = (n + cols - 1) / cols;
            for (int c = 0; c < cols && n > c * each; c++) ink.panel(x + c * (lineW + gap), y, lineW, Math.min(each, n - c * each) * h);
            for (int k = 0; k < n; k++) line(i + k, x + k / each * (lineW + gap), y + k % each * h, lineW, h, k % each > 0);
            y += each * h + 9;
            i = to;
        }
        y -= 9;
    }

    private void line(int at, int x, int ly, int w, int h, boolean ruled) {
        if (ly + h < bodyY || ly > bodyY + bodyH) return;
        String k = lineKeys.get(at);
        List<String> hidden = HudLooks.edit(lineOwners.get(at)).hidden;
        boolean off = hidden.contains(k);
        Runnable flip = () -> { if (!hidden.remove(k)) hidden.add(k); changed(); };
        if (ink.hot(x, ly, w, h, null, flip)) ink.g.fill(x, ly, x + w, ly + h, FoeSettingsScreen.HOT);
        if (ruled) ink.g.fill(x + 6, ly, x + w - 6, ly + 1, FoeSettingsScreen.RULE);
        Component text = lineTexts.get(at);
        ink.g.enableScissor(x + 7, ly, x + w - 32, ly + h);
        if (off) ink.text(text.getString(), x + 8, ly + 5, HudInk.OFF);
        else PanelElement.drawLine(ink.g, font, text, x + 8, ly + 5);
        ink.g.disableScissor();
        ToggleSwitch.draw(ink.g, x + w - 26, ly + 4, 20, 10, !off, "editor:line" + lineOwners.get(at) + k);
    }

    private void picture(int x, int w) {
        if (joinedNote(x, w, "picture")) return;
        HudLooks.Look l = look();
        String now = l.image == null ? "" : l.image;
        int bw = Math.min(130, (w - 5) / 2);
        ink.btn(x, y, bw, 20, "Add a picture", false, false, true, "Any PNG or GIF on your computer", this::choosePicture);
        ink.btn(x + bw + 5, y, bw, 20, "Open the folder", false, false, true, "Where FOE+ keeps the pictures you've added", () -> {
            try {
                java.nio.file.Files.createDirectories(HudImages.folder());
                net.minecraft.util.Util.getPlatform().openPath(HudImages.folder());
            } catch (Exception ignored) {
            }
        });
        y += 28;
        if (!now.isEmpty()) {
            int h = l.imageFill ? 70 : 124, cx = x + 82, room = w - 90, ry = y + 6;
            ink.panel(x, y, w, h);
            ink.text("Size", x + 8, ry + 5, TITLE);
            ink.pick(cx, ry, room, 17, new String[]{"A part of it", "The whole box"}, l.imageFill ? 1 : 0, null, i -> { l.imageFill = i == 1; changed(); });
            ry += 22;
            ink.text("Words", x + 8, ry + 5, TITLE);
            ink.pick(cx, ry, room, 17, new String[]{"Over the picture", "Behind it"}, l.imageInFront ? 1 : 0, null, i -> { l.imageInFront = i == 1; changed(); });
            ry += 26;
            ink.text("Opacity", x + 8, ry, TITLE);
            ink.slider(cx + 4, ry, room - 4, 0, 100, l.imageOpacity, "%", "How solid the picture is", v -> { l.imageOpacity = v; changed(); });
            if (!l.imageFill) {
                ry += 18;
                ink.text("How big", x + 8, ry, TITLE);
                ink.slider(cx + 4, ry, room - 4, 5, 100, l.imageSize, "%", null, v -> { l.imageSize = v; changed(); });
                ry += 18;
                ink.text("Across", x + 8, ry, TITLE);
                ink.slider(cx + 4, ry, room - 4, 0, 100, l.imageX, "%", "How far to the right it sits", v -> { l.imageX = v; changed(); });
                ry += 18;
                ink.text("Down", x + 8, ry, TITLE);
                ink.slider(cx + 4, ry, room - 4, 0, 100, l.imageY, "%", "How far down it sits", v -> { l.imageY = v; changed(); });
            }
            y += h + 9;
        }
        List<String> files = new ArrayList<>();
        files.add("");
        files.addAll(HudImages.files());
        if (files.size() == 1) {
            row(x, w, 30, "No pictures yet", "Add a PNG or a GIF to put it in this HUD");
            y += 30;
            return;
        }
        ink.head("Your pictures", x, y);
        y += 13;
        int cols = w >= 380 ? 4 : 3, gap = 5, cw = (w - (cols - 1) * gap) / cols, ch = 68;
        for (int i = 0; i < files.size(); i++) {
            String f = files.get(i);
            int cx = x + i % cols * (cw + gap), cy = y + i / cols * (ch + gap);
            if (cy + ch < bodyY || cy > bodyY + bodyH) continue;
            ink.card(cx, cy, cw, ch, f.isEmpty() ? "None" : f.replaceFirst("\\.[A-Za-z]+$", ""), f.equals(now), null, () -> { l.image = f; changed(); });
            HudImages.Loaded img = f.isEmpty() ? null : HudImages.get(f);
            if (img == null) continue;
            float k = Math.min((cw - 10f) / img.width(), (ch - 22f) / img.height());
            int iw = Math.max(1, Math.round(img.width() * k)), ih = Math.max(1, Math.round(img.height() * k));
            ink.g.blit(RenderPipelines.GUI_TEXTURED, img.frameAt(System.currentTimeMillis()), cx + (cw - iw) / 2, cy + 4 + (ch - 22 - ih) / 2, 0f, 0f, iw, ih,
                    img.width(), img.height(), img.width(), img.height());
        }
        y += (files.size() + cols - 1) / cols * (ch + gap) - gap;
    }

    private void corners(int x, int w) {
        HudLooks.Look l = look();
        if (joinedNote(x, w, "corner pictures")) return;
        int gui = (int) MenuScale.gui();
        for (HudFlair.Corner c : HudFlair.Corner.values()) {
            String now = switch (c) { case TOP_LEFT -> l.flairTopLeft; case TOP_RIGHT -> l.flairTopRight; case BOTTOM_LEFT -> l.flairBottomLeft; case BOTTOM_RIGHT -> l.flairBottomRight; };
            ink.head(c.displayName, x, y);
            y += 12;
            List<HudFlair.Option> all = HudFlair.options(c);
            int gap = 4, n = Math.max(5, Math.min(10, (w + gap) / 44)), cw = (w - (n - 1) * gap) / n, ch = 40;
            for (int i = 0; i < all.size(); i++) {
                HudFlair.Option o = all.get(i);
                int cx = x + i % n * (cw + gap), cy = y + i / n * (ch + gap);
                boolean on = o.id().equals(now == null ? "" : now);
                ink.card(cx, cy, cw, ch, null, on, o.name(), () -> {
                    switch (c) { case TOP_LEFT -> l.flairTopLeft = o.id(); case TOP_RIGHT -> l.flairTopRight = o.id(); case BOTTOM_LEFT -> l.flairBottomLeft = o.id(); case BOTTOM_RIGHT -> l.flairBottomRight = o.id(); }
                    changed();
                });
                if (o.id().isEmpty()) ink.centre("None", cx + cw / 2 + 1, cy + 16, on ? HudInk.WHITE : SOFT);
                else {
                    ink.g.enableScissor(cx + 1, cy + 1, cx + cw - 1, cy + ch - 1);
                    // as big as fits with its pixels whole, in the middle of its card
                    int[] b = HudFlair.bounds(c, o.id());
                    int px = Math.max(1, Math.min(gui, (int) Math.min((cw - 4f) * gui / b[2], (ch - 4f) * gui / b[3])));
                    float k = px / (float) gui;
                    ink.g.pose().pushMatrix();
                    ink.g.pose().translate(Math.round((cx + cw / 2f - (b[0] + b[2] / 2f) * k) * gui) / (float) gui, Math.round((cy + ch / 2f - (b[1] + b[3] / 2f) * k) * gui) / (float) gui);
                    ink.g.pose().scale(k, k);
                    ink.g.blitSprite(RenderPipelines.GUI_TEXTURED, Identifier.fromNamespaceAndPath(dannypx.foe.FishOnMCExtras.MOD_ID, "flair/" + c.folder + "/" + o.id()), 0, 0, 64, 64);
                    ink.g.pose().popMatrix();
                    ink.g.disableScissor();
                }
            }
            y += (all.size() + n - 1) / n * (ch + gap) + 5;
        }
        y -= 9;
    }

    private static final List<String> CAN_GO_IN = List.of("TimersPanelElement", "CommunityPanelElement", "EventsPanelElement", "CrewPanelElement", "ContestPanelElement",
            "QuestPanelElement", "DailyQuestPanelElement", "StatsPanelElement", "SessionStatsPanelElement", "MiniEventPanelElement",
            "FpsPanelElement", "InstancePanelElement", "LastCaughtPanelElement", "SeasonEventPanelElement", "CandyCanePanelElement");

    private void combine(int x, int w) {
        String id = panel().lookId();
        if (!HudCombine.combinable(id)) {
            row(x, w, 30, "This one stays on its own", "Its pictures and bars wouldn't fit in another box");
            y += 30;
            return;
        }
        String host = HudCombine.hostOf(id), whole = HudCombine.topOf(id);
        // stacked with another at a HUD's side: that whole box is the one to go to
        if (host != null && HudCombine.besideHost(host) != null && !whole.equals(host) && !whole.equals(id)) {
            row(x, w, 30, "It's at the side of " + HudCombine.name(whole) + ", with " + HudCombine.name(host), "They share one box and move together");
            ink.btn(x + w - 78, y + 5, 72, 20, "Take it out", false, false, true, "On its own again", () -> MoveElementScreen.takeOut(this, id));
            y += 38;
            ink.btn(x, y, Math.min(w, 170), 20, "Go to " + HudCombine.name(whole), false, false, true, null, () -> pick(whole));
            y += 20;
            return;
        }
        if (host != null) {
            row(x, w, 30, "It's inside " + HudCombine.name(host), "They share one box and move together");
            ink.btn(x + w - 78, y + 5, 72, 20, "Take it out", false, false, true, "On its own again", () -> MoveElementScreen.takeOut(this, id));
            y += 38;
            ink.btn(x, y, Math.min(w, 170), 20, "Go to " + HudCombine.name(host), false, false, true, null, () -> pick(host));
            y += 20;
            return;
        }
        String side = HudCombine.besideHost(id);
        if (side != null) {
            row(x, w, 30, "It's at the side of " + HudCombine.name(side), "They share one box and move together");
            ink.btn(x + w - 78, y + 5, 72, 20, "Take it out", false, false, true, "On its own again", () -> MoveElementScreen.takeOut(this, id));
            y += 38;
            ink.btn(x, y, Math.min(w, 170), 20, "Go to " + HudCombine.name(side), false, false, true, null, () -> pick(side));
            y += 20;
            return;
        }
        List<String> order = new ArrayList<>();
        order.add(id);
        order.addAll(HudCombine.members(id));
        ink.head(order.size() > 1 ? "In this box, from the top" : "In this box", x, y);
        y += 13;
        for (int i = 0; i < order.size(); i++) {
            String m = order.get(i);
            row(x, w, 24, HudCombine.name(m), null);
            if (i > 0) ink.g.fill(x + 8, y, x + w - 8, y + 1, FoeSettingsScreen.RULE);
            int bx = x + w - 6;
            if (HudCombine.box(id).size() > 1) {
                ink.btn(bx - 62, y + 4, 62, 17, "Take out", false, false, true, "On its own again", () -> {
                    String rest = m.equals(id) ? HudCombine.box(id).get(1) : id;
                    MoveElementScreen.takeOut(this, m);
                    pick(rest);
                });
            }
            if (order.size() > 1) {
                ink.arrow(bx - 62 - 4 - 17, y + 4, 17, "down", false, i < order.size() - 1, "Move it down", () -> { HudCombine.down(m); follow(m, id); });
                ink.arrow(bx - 62 - 4 - 36, y + 4, 17, "up", false, i > 0, "Move it up", () -> { HudCombine.up(m); follow(m, id); });
            }
            y += 24;
        }
        for (String s : HudCombine.besideOf(id)) {
            // (with the ones stacked at that side, from the top)
            List<String> stack = new ArrayList<>(HudCombine.members(s));
            stack.addFirst(s);
            for (int i = 0; i < stack.size(); i++) {
                String m = stack.get(i);
                row(x, w, 24, HudCombine.name(m), null);
                ink.g.fill(x + 8, y, x + w - 8, y + 1, FoeSettingsScreen.RULE);
                if (stack.size() > 1) {
                    ink.arrow(x + w - 68 - 4 - 17, y + 4, 17, "down", false, i < stack.size() - 1, "Move it down", () -> HudCombine.down(m));
                    ink.arrow(x + w - 68 - 4 - 36, y + 4, 17, "up", false, i > 0, "Move it up", () -> HudCombine.up(m));
                }
                ink.right("at its " + (HudCombine.besideLeft(s) ? "left" : "right"), x + w - (stack.size() > 1 ? 114 : 76), y + 8, DIM);
                ink.btn(x + w - 68, y + 4, 62, 17, "Take out", false, false, true, "On its own again", () -> MoveElementScreen.takeOut(this, m));
                y += 24;
            }
        }
        y += 9;
        List<String> can = new ArrayList<>();
        for (String other : CAN_GO_IN) if (HudCombine.canCombine(id, other)) can.add(other);
        if (can.isEmpty()) return;
        ink.head("Put another one in it", x, y);
        y += 13;
        int cols = w >= 380 ? 3 : 2, gap = 4, bw = (w - (cols - 1) * gap) / cols;
        for (int i = 0; i < can.size(); i++) {
            String other = can.get(i);
            ink.btn(x + i % cols * (bw + gap), y + i / cols * 24, bw, 20, HudCombine.name(other), false, false, true, "It moves in here and leaves its own place on screen", () -> HudCombine.combine(id, other));
        }
        y += (can.size() + cols - 1) / cols * 24 - 4;
    }

    /// After a move: the HUD now holding the others is the one picked.
    private void follow(String moved, String was) {
        String now = HudCombine.hostOf(moved);
        pick(now != null ? now : moved);
    }

    /// What the catch popup or the pet popup shows.
    private void popupLines(int x, int w) {
        List<PopupLines.Toggle> all = selected == panels.size() ? PopupLines.fish() : PopupLines.pet();
        int cols = w >= 380 ? 2 : 1, gap = 5, each = (all.size() + cols - 1) / cols, cw = (w - (cols - 1) * gap) / cols, h = 22;
        for (int c = 0; c < cols; c++) ink.panel(x + c * (cw + gap), y, cw, each * h);
        for (int i = 0; i < all.size(); i++) {
            PopupLines.Toggle t = all.get(i);
            int tx = x + i / each * (cw + gap), ty = y + i % each * h;
            if (ink.hot(tx, ty, cw, h, null, () -> flip(t.entry()))) ink.g.fill(tx, ty, tx + cw, ty + h, FoeSettingsScreen.HOT);
            if (i % each > 0) ink.g.fill(tx + 8, ty, tx + cw - 8, ty + 1, FoeSettingsScreen.RULE);
            ink.text(ink.fit(t.label(), cw - 46), tx + 8, ty + 7, TITLE);
            ToggleSwitch.draw(ink.g, tx + cw - 32, ty + 5, 24, 12, t.entry().get(), "editor:popup" + selected + t.label());
        }
        y += each * h + 9;
        if (selected != panels.size()) return;
        var units = Configs.hudConfig.catchPopupUnits;
        var kinds = units.get().getDeclaringClass().getEnumConstants();
        String[] words = new String[kinds.length];
        for (int i = 0; i < kinds.length; i++) words[i] = kinds[i].displayName();
        row(x, w, 28, "Units", null);
        ink.pick(x + 82, y + 5, w - 90, 18, words, units.get().ordinal(), null, i -> { units.accept(kinds[i]); Configs.hudConfig.save(); });
        y += 28;
    }
    //endregion

    /// One HUD's lines in the Lines tab (under its name when it's one inside the HUD being edited).
    private void addLinesOf(PanelElement p, boolean under) {
        String id = p.lookId();
        List<String> hidden = HudLooks.edit(id).hidden;
        List<Component> lines = p.allLinesForEditor();
        List<String> keys = HudLooks.keys(lines.stream().map(Component::getString).toList());
        LinkedHashSet<String> seen = new LinkedHashSet<>();
        if (under) {
            lineKeys.add(null);
            lineTexts.add(Component.literal(dannypx.foe.screens.element.hud.HudCombine.name(id)).withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
            lineOwners.add(id);
        }
        for (int i = 0; i < lines.size(); i++) {
            String k = keys.get(i);
            if (k == null || !seen.add(k)) continue;
            // a line with a part at the right edge ("11.19K / 100.00K ⇥ 11.2%"): the two parts with a gap
            Component[] tab = PanelElement.tabParts(lines.get(i));
            lineKeys.add(k); lineTexts.add(tab == null ? lines.get(i) : PanelElement.joinTab(tab)); lineOwners.add(id);
        }
        for (String k : hidden) if (seen.add(k)) { lineKeys.add(k); lineTexts.add(Component.literal(k)); lineOwners.add(id); }
    }

    private void gatherLines() {
        lineKeys.clear();
        lineTexts.clear();
        lineOwners.clear();
        addLinesOf(panel(), false);
        // the HUDs inside this one: their lines too, under their names, each hidden in its own HUD
        for (String id : dannypx.foe.screens.element.hud.HudCombine.members(panel().lookId())) {
            PanelElement part = dannypx.foe.screens.element.hud.HudCombine.part(id, true);
            if (part != null) addLinesOf(part, true);
        }
    }

    /// Opens your computer's own file window (PNG and GIF), then copies the picture you pick into FOE+'s pictures
    /// folder (so it keeps working wherever the original goes) and puts it in this HUD.
    private void choosePicture() {
        String panelId = panel().lookId();
        Thread t = new Thread(() -> {
            String picked;
            try (org.lwjgl.system.MemoryStack stack = org.lwjgl.system.MemoryStack.stackPush()) {
                org.lwjgl.PointerBuffer filters = stack.mallocPointer(4);
                filters.put(stack.UTF8("*.png")).put(stack.UTF8("*.gif")).put(stack.UTF8("*.PNG")).put(stack.UTF8("*.GIF")).flip();
                picked = org.lwjgl.util.tinyfd.TinyFileDialogs.tinyfd_openFileDialog("Choose a picture or GIF for the HUD", null, filters, "Pictures (PNG, GIF)", false);
            } catch (Throwable e) {
                picked = null;
            }
            if (picked == null || picked.isBlank()) return;
            String name;
            try {
                name = dannypx.foe.handler.store.HudImages.copyIn(java.nio.file.Path.of(picked));
            } catch (Exception e) {
                dannypx.foe.handler.logic.LoggerHandler.error(e);
                return;
            }
            String chosen = name;
            net.minecraft.client.Minecraft.getInstance().execute(() -> {
                HudLooks.Look look = HudLooks.edit(panelId);
                look.image = chosen;
                HudLooks.save();
            });
        }, "FOE+ picture chooser");
        t.setDaemon(true);
        t.start();
    }

    /// The on/off setting of the HUD with this look ("ContestPanelElement" → showContestPanel), or null.
    /// Package-private for tests.
    static me.fzzyhmstrs.fzzy_config.validation.misc.ValidatedBoolean showSetting(String lookId) {
        String name = "GearWarningPanelElement".equals(lookId) ? "showGearWarning" : "CandyCanePanelElement".equals(lookId) ? "seasonEventCandyOwnPanel"
                : "show" + lookId.replaceFirst("Element$", "");
        try {
            Object f = dannypx.foe.config.Configs.hudConfig.getClass().getField(name).get(dannypx.foe.config.Configs.hudConfig);
            return f instanceof me.fzzyhmstrs.fzzy_config.validation.misc.ValidatedBoolean v ? v : null;
        } catch (ReflectiveOperationException e) {
            return null;
        }
    }

    private static int rowValue(HudLooks.Look l, int row) {
        return row == 0 ? l.boxColor : row == 1 ? l.borderColor : l.titleColor;
    }

    /// The colour wheel for the box, border or title colour (Default: the box black, the border's and title's own).
    private void pickColour(int row) {
        HudLooks.Look l = look();
        int own = row == 0 ? 0x000000 : 0xFFFFFF;
        int cur = rowValue(l, row);
        String what = nameOf(panel()) + ": " + (row == 0 ? "Box color" : row == 1 ? "Border color" : "Title color");
        minecraft.setScreen(new ColorPickerScreen(this, what, cur < 0 || (row == 1 && cur == 0xFFFFFF) ? "" : String.format(java.util.Locale.ROOT, "#%06X", cur & 0xFFFFFF), own,
                hex -> {
                    int c = dannypx.foe.screens.element.hud.GameXpBar.parse(hex);
                    if (row == 0) l.boxColor = c < 0 ? 0x000000 : c;
                    else if (row == 1) l.borderColor = c < 0 ? 0xFFFFFF : c;
                    else titleColor(l, c);
                }, this::changed));
    }

    //region Mouse and keys
    @Override
    public boolean mouseClicked(MouseButtonEvent e, boolean twice) {
        if (name.visible && name.isMouseOver(e.x(), e.y())) return super.mouseClicked(e, twice);
        name.setFocused(false);
        setFocused(null);
        if (e.button() != 0) return false;
        if (contentH > bodyH && over(e.x(), e.y(), rx + rw - 6, bodyY, 8, bodyH)) {
            barDrag = true;
            drag(e.y());
            return true;
        }
        return ink.click(e.x(), e.y());
    }

    private void drag(double my) {
        int bh = bar()[1];
        scroll = scrollTo = (float) Math.max(0, Math.min(contentH - bodyH, (my - bodyY - bh / 2.0) / Math.max(1, bodyH - bh) * (contentH - bodyH)));
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent e, double dx, double dy) {
        if (barDrag) {
            drag(e.y());
            return true;
        }
        return ink.drag(e.x()) || super.mouseDragged(e, dx, dy);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent e) {
        barDrag = false;
        return ink.letGo() | super.mouseReleased(e);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double dx, double dy) {
        if (mx < rx) return super.mouseScrolled(mx, my, dx, dy);
        scrollTo = (float) Math.max(0, Math.min(contentH - bodyH, scrollTo - dy * 40));
        return true;
    }

    @Override
    public void onClose() {
        HudLooks.save();
        super.onClose();
    }
    //endregion
}
