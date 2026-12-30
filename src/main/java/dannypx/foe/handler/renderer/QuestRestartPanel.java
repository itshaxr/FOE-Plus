package dannypx.foe.handler.renderer;

import dannypx.foe.handler.logic.QuestQuickStart;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.inventory.Slot;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The Quest Restart panel beside the server's quest menu: a clean dark card with the location, what a right-click on
 * an empty quest starts, and buttons for the difficulty and rarity it starts there ({@link QuestQuickStart}). Default
 * on a row: the last quest started in this location, as without the panel. A small tab on the menu's right edge opens
 * and closes it. Its text lands on whole screen pixels at every GUI scale, so it stays sharp. Drawn just before the
 * menu's tooltip, so a tooltip goes over it.
 */
public final class QuestRestartPanel {
    private QuestRestartPanel() {}

    /// The panel's own size, in its own pixels (one font pixel each); on screen it's scaled by {@link Place#s}.
    static final int W = 140;
    /// The tab that opens and closes it, in GUI pixels.
    static final int TAB = 14;
    /// The menu's picture: from 45 above the top of its first quest's slot (the server's quest menu).
    static final int MENU_ABOVE_QUEST = 45;

    // the look: a neutral dark card, soft edges, the server's own colours only where they mean something
    static final int BG = 0xF0131518, EDGE = 0xFF2B3038, DIVIDER = 0xFF23272E, TITLE = 0xFFF2F4F7, SUB = 0xFF8B929C,
            KEY = 0xFF9AA1AB, BTN = 0xFF1C2026, BTN_HOT = 0xFF262B33, BTN_EDGE = 0xFF2E343D, BTN_TEXT = 0xFFC9CED6,
            BTN_TEXT_HOT = 0xFFF2F4F7, ACCENT = 0xFFE0B252, NEUTRAL_ON = 0xFFE6E9EE;

    // the rows (own pixels)
    static final int PAD = 7, BTN_H = 13, GAP = 3, LINE = 10;
    static final int TITLE_Y = 7, SUB_Y = 18, RULE1_Y = 30, STARTS_LABEL_Y = 35, ROW1_Y = 45, ROW2_Y = 56, RULE2_Y = 68,
            DIFF_LABEL_Y = 73, DIFF_Y = 83, KIND_LABEL_Y = DIFF_Y + 2 * BTN_H + GAP + 6, KIND_Y = KIND_LABEL_Y + 10,
            RULE3_Y = KIND_Y + 3 * BTN_H + 2 * GAP + 6, SLOT_Y = RULE3_Y + 6, RULE4_Y = SLOT_Y + 18, NOTE_Y = RULE4_Y + 5;

    /// The server's colours for each difficulty and kind, until FOE+ has seen them in its menus (then those:
    /// {@link QuestQuickStart#styleOf}).
    static int difficultyColour(String d) {
        return switch (d) {
            case "EASY" -> 0xFFFF55;
            case "MEDIUM" -> 0xFFAA00;
            case "HARD" -> 0xFF5555;
            default -> 0xE6E9EE;
        };
    }

    static int kindColour(String k) {
        return switch (k) {
            case "Adult" -> 0x24A0A4;
            case "Large" -> 0xFF9000;
            case "Rare" -> 0x3DACE2;
            case "Epic" -> 0x8FE35C;
            case "Legendary" -> 0xD4A04A;
            default -> 0xE6E9EE;
        };
    }

    /// The colour the server gives that difficulty or kind (`key`: "HARD", "Epic"); Default's: a soft white.
    static int colourOf(String key, boolean kind) {
        if (QuestQuickStart.DEFAULT.equals(key)) return NEUTRAL_ON & 0xFFFFFF;
        net.minecraft.network.chat.Style st = QuestQuickStart.styleOf(key);
        if (st != null && st.getColor() != null) return st.getColor().getValue() & 0xFFFFFF;
        return kind ? kindColour(key) : difficultyColour(key);
    }

    /// "HARD" → "Hard"; "DEFAULT" → "Default".
    static String word(String s) {
        return s.isEmpty() ? s : s.charAt(0) + s.substring(1).toLowerCase(Locale.ROOT);
    }

    /// A button, in the panel's own pixels, and what it picks.
    record Button(int x, int y, int w, int h, boolean kind, String value) {}

    /// Where the tab and the panel are on screen, and the panel's scale (GUI pixels per own pixel).
    record Place(int tabX, int tabY, float x, float y, float s, int h) {}

    /// The panel's scale: about three quarters of the GUI's, rounded so a font pixel is a whole number of screen
    /// pixels (sharp text at every GUI scale).
    static float sharpScale() {
        double gui = Minecraft.getInstance().getWindow().getGuiScale();
        return (float) (Math.max(1, Math.round(gui * 0.75)) / gui);
    }

    private static Place place(ContainerScreen c, Font font) {
        if (!QuestQuickStart.panelOn() || !QuestQuickStart.isQuestMenu(c)) return null;
        var pos = (dannypx.foe.mixin.accessor.ContainerScreenPosAccessor) c;
        int firstQuest = Integer.MAX_VALUE;
        for (Slot slot : c.getMenu().slots) {
            if (slot.container == c.getMenu().getContainer() && !slot.getItem().isEmpty()
                    && slot.getItem().getHoverName().getString().startsWith("Fishing Quest")) firstQuest = Math.min(firstQuest, slot.y);
        }
        if (firstQuest == Integer.MAX_VALUE) return null;    // the difficulty and rarity menus that follow: no panel
        int top = Math.max(2, pos.foe$topPos() + firstQuest - MENU_ABOVE_QUEST);
        int menuRight = pos.foe$leftPos() + pos.foe$imageWidth();
        int tabX = menuRight + 3, tabY = top + 4;
        int h = height(font);
        float x = tabX + TAB + 3, s = sharpScale();
        if (x + W * s > c.width - 2) s = Math.max(0.4f, (c.width - 2 - x) / W);
        float y = top;
        if (y + h * s > c.height - 2) y = Math.max(2, c.height - 2 - h * s);
        return new Place(tabX, tabY, x, y, s, h);
    }

    static final String NOTE = "Default uses the last quest you started here. Per slot: each slot restarts the quest it had.";

    private static List<FormattedCharSequence> note(Font font) {
        return font.split(Component.literal(NOTE), W - 2 * PAD);
    }

    static int height(Font font) {
        return NOTE_Y + note(font).size() * LINE + PAD - 2;
    }

    static List<Button> buttons() {
        List<Button> out = new ArrayList<>();
        int col = (W - 2 * PAD - GAP) / 2;
        List<String> d = new ArrayList<>();
        d.add(QuestQuickStart.DEFAULT);
        d.addAll(QuestQuickStart.difficulties());
        for (int i = 0; i < d.size(); i++)
            out.add(new Button(PAD + (i % 2) * (col + GAP), DIFF_Y + (i / 2) * (BTN_H + GAP), col, BTN_H, false, d.get(i)));
        List<String> k = new ArrayList<>();
        k.add(QuestQuickStart.DEFAULT);
        k.addAll(QuestQuickStart.kinds());
        for (int i = 0; i < k.size(); i++)
            out.add(new Button(PAD + (i % 2) * (col + GAP), KIND_Y + (i / 2) * (BTN_H + GAP), col, BTN_H, true, k.get(i)));
        return out;
    }

    private static boolean onTab(Place p, double mx, double my) {
        return mx >= p.tabX() && mx < p.tabX() + TAB && my >= p.tabY() && my < p.tabY() + TAB;
    }

    private static boolean onPanel(Place p, double mx, double my) {
        return QuestQuickStart.panelOpen() && mx >= p.x() && mx < p.x() + W * p.s() && my >= p.y() && my < p.y() + p.h() * p.s();
    }

    /// Whether the mouse is on the tab or the open panel (the menu's tooltip isn't shown there).
    public static boolean covers(Screen screen, double mx, double my) {
        if (!(screen instanceof ContainerScreen c)) return false;
        Place p = place(c, Minecraft.getInstance().font);
        return p != null && (onTab(p, mx, my) || onPanel(p, mx, my));
    }

    /// Drawn just before the menu's tooltip.
    public static void draw(Screen screen, GuiGraphicsExtractor g, int mouseX, int mouseY) {
        if (!(screen instanceof ContainerScreen c)) return;
        Font font = Minecraft.getInstance().font;
        Place p = place(c, font);
        if (p == null) return;
        boolean open = QuestQuickStart.panelOpen();
        boolean tabHot = onTab(p, mouseX, mouseY);
        drawTab(g, p.tabX(), p.tabY(), open, tabHot);
        if (tabHot) g.setTooltipForNextFrame(font, Component.literal(open ? "Hide Quest Restart" : "Show Quest Restart"), mouseX, mouseY);
        if (!open) return;

        double mx = (mouseX - p.x()) / p.s(), my = (mouseY - p.y()) / p.s();
        int h = p.h();
        String[] picked = QuestQuickStart.picked();
        String[] last = QuestQuickStart.lastChoice(c.getMenu());
        String[] start = startsNow(picked, last);

        g.pose().pushMatrix();
        g.pose().translate(p.x(), p.y());
        g.pose().scale(p.s(), p.s());

        // the card
        rounded(g, 0, 0, W, h, EDGE);
        rounded(g, 1, 1, W - 1, h - 1, BG);

        // the title, a short accent under it, and where you are
        g.text(font, "Quest Restart", PAD, TITLE_Y, TITLE, false);
        var loc = dannypx.foe.handler.logic.PetLocationHandler.currentLocation();
        Component where = loc == null ? Component.literal("Unknown location").withColor(SUB & 0xFFFFFF)
                : dannypx.foe.helper.FoeChat.place(dannypx.foe.helper.FoeLocations.displayName(loc));
        g.text(font, where, PAD, SUB_Y, 0xFFFFFFFF, false);
        g.fill(PAD, RULE1_Y, W - PAD, RULE1_Y + 1, DIVIDER);

        // what a right-click starts here
        label(g, font, "RIGHT-CLICK STARTS", PAD, STARTS_LABEL_Y);
        row(g, font, "Rarity", start == null ? null : start[1], true, ROW1_Y);
        row(g, font, "Difficulty", start == null ? null : start[0], false, ROW2_Y);
        g.fill(PAD, RULE2_Y, W - PAD, RULE2_Y + 1, DIVIDER);

        // the buttons
        label(g, font, "DIFFICULTY", PAD, DIFF_LABEL_Y);
        label(g, font, "RARITY", PAD, KIND_LABEL_Y);
        for (Button b : buttons()) {
            boolean on = (b.kind() ? picked[1] : picked[0]).equals(b.value());
            boolean hot = mx >= b.x() && mx < b.x() + b.w() && my >= b.y() && my < b.y() + b.h();
            int colour = colourOf(b.value(), b.kind());
            if (on) {
                // picked: edged in its colour, a tint of it inside, its name in it
                rounded(g, b.x(), b.y(), b.x() + b.w(), b.y() + b.h(), 0xFF000000 | colour);
                rounded(g, b.x() + 1, b.y() + 1, b.x() + b.w() - 1, b.y() + b.h() - 1, mix(BTN, colour, hot ? 0.30 : 0.22));
            } else {
                rounded(g, b.x(), b.y(), b.x() + b.w(), b.y() + b.h(), hot ? 0xFF3A414C : BTN_EDGE);
                rounded(g, b.x() + 1, b.y() + 1, b.x() + b.w() - 1, b.y() + b.h() - 1, hot ? BTN_HOT : BTN);
            }
            String t = word(b.value());
            int tc = on ? 0xFF000000 | brighter(colour) : hot ? BTN_TEXT_HOT : BTN_TEXT;
            g.text(font, t, b.x() + (b.w() - font.width(t) + 1) / 2, b.y() + 3, tc, false);
        }

        // per slot
        g.fill(PAD, RULE3_Y, W - PAD, RULE3_Y + 1, DIVIDER);
        boolean per = QuestQuickStart.perSlot();
        boolean slotHot = mx >= PAD && mx < W - PAD && my >= SLOT_Y && my < SLOT_Y + 14;
        g.text(font, "Per slot", PAD, SLOT_Y + 3, slotHot ? BTN_TEXT_HOT : KEY, false);
        dannypx.foe.screens.SoundsScreen.toggle(g, W - PAD - dannypx.foe.screens.SoundsScreen.TOGGLE_W, SLOT_Y + 1, per, "questPerSlot");

        // the note
        g.fill(PAD, RULE4_Y, W - PAD, RULE4_Y + 1, DIVIDER);
        int ny = NOTE_Y;
        for (FormattedCharSequence line : note(font)) {
            g.text(font, line, PAD, ny, SUB, false);
            ny += LINE;
        }
        g.pose().popMatrix();
    }

    /// One "Rarity      Legendary" row: the name on the left, the value on the right in its colour.
    private static void row(GuiGraphicsExtractor g, Font font, String key, String value, boolean kind, int y) {
        g.text(font, key, PAD, y, KEY, false);
        String v = value == null ? "Pick one" : kind ? value : word(value);
        int c = value == null ? SUB : 0xFF000000 | colourOf(value, kind);
        g.text(font, v, W - PAD - font.width(v) + 1, y, c, false);
    }

    /// A section label ("DIFFICULTY"): small capitals, muted.
    private static void label(GuiGraphicsExtractor g, Font font, String t, int x, int y) {
        g.text(font, dannypx.foe.helper.FoeChat.smallCapsWord(t), x, y, SUB, false);
    }

    /// A rectangle with its corners cut by a pixel (a soft, rounded look at this size).
    private static void rounded(GuiGraphicsExtractor g, int x0, int y0, int x1, int y1, int c) {
        g.fill(x0 + 1, y0, x1 - 1, y1, c);
        g.fill(x0, y0 + 1, x0 + 1, y1 - 1, c);
        g.fill(x1 - 1, y0 + 1, x1, y1 - 1, c);
    }

    /// The tab on the menu's edge: a small dark card with an arrow (pointing out to show, back in to hide).
    private static void drawTab(GuiGraphicsExtractor g, int x, int y, boolean open, boolean hot) {
        rounded(g, x, y, x + TAB, y + TAB, hot ? ACCENT : EDGE);
        rounded(g, x + 1, y + 1, x + TAB - 1, y + TAB - 1, hot ? BTN_HOT : BG);
        int c = hot || open ? ACCENT : BTN_TEXT;
        // a chevron 3 wide, 5 tall, in the middle
        int cx = x + TAB / 2 - 1, cy = y + TAB / 2 - 2;
        for (int i = 0; i < 3; i++) {
            int dx = open ? 2 - i : i;
            g.fill(cx + dx, cy + i, cx + dx + 1, cy + i + 1, c);
            g.fill(cx + dx, cy + 4 - i, cx + dx + 1, cy + 5 - i, c);
        }
    }

    /// `a` (ARGB) a fraction `t` of the way to `rgb`, opaque.
    static int mix(int a, int rgb, double t) {
        int r = (int) Math.round((a >> 16 & 255) + ((rgb >> 16 & 255) - (a >> 16 & 255)) * t);
        int gr = (int) Math.round((a >> 8 & 255) + ((rgb >> 8 & 255) - (a >> 8 & 255)) * t);
        int b = (int) Math.round((a & 255) + ((rgb & 255) - (a & 255)) * t);
        return 0xFF000000 | r << 16 | gr << 8 | b;
    }

    /// The colour a little lighter, so its name reads on its tint.
    static int brighter(int rgb) {
        return mix(0xFF000000 | rgb, 0xFFFFFF, 0.2) & 0xFFFFFF;
    }

    /// The difficulty and kind a right-click starts now, or null.
    static String[] startsNow(String[] picked, String[] last) {
        String d = !QuestQuickStart.DEFAULT.equals(picked[0]) ? picked[0] : last == null ? null : last[0];
        String k = !QuestQuickStart.DEFAULT.equals(picked[1]) ? picked[1] : last == null ? null : last[1];
        return d == null || k == null ? null : new String[]{d, k};
    }

    /// A click on the tab shows or hides the panel; on the panel, a button picks (the click is FOE+'s either way).
    public static boolean allowClick(Screen screen, MouseButtonEvent event) {
        if (!(screen instanceof ContainerScreen c)) return true;
        Minecraft mc = Minecraft.getInstance();
        Place p = place(c, mc.font);
        if (p == null) return true;
        if (onTab(p, event.x(), event.y())) {
            if (event.button() == 1) {
                QuestQuickStart.setPanelOpen(!QuestQuickStart.panelOpen());
                mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0f));
            }
            return false;
        }
        if (!onPanel(p, event.x(), event.y())) return true;
        if (event.button() != 1) return false;
        double mx = (event.x() - p.x()) / p.s(), my = (event.y() - p.y()) / p.s();
        if (mx >= PAD && mx < W - PAD && my >= SLOT_Y && my < SLOT_Y + 14) {
            QuestQuickStart.setPerSlot(!QuestQuickStart.perSlot());
            mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0f));
            return false;
        }
        for (Button b : buttons()) {
            if (mx >= b.x() && mx < b.x() + b.w() && my >= b.y() && my < b.y() + b.h()) {
                QuestQuickStart.pick(b.kind(), b.value());
                mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0f));
                break;
            }
        }
        return false;
    }
}
